import { SELF } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { parseListForm } from "../src/lists";
import { BASE, auth, get, newDevice, postForm, sessionFor, type Dev } from "./helpers";

const form = (o: Record<string, string>) => {
  const f = new FormData();
  for (const [k, v] of Object.entries(o)) f.set(k, v);
  return f;
};

async function getLists(d: Dev) {
  const r = await SELF.fetch(`${BASE}/v1/lists`, { headers: auth(d) });
  return r.json<{ version: number; lists: Array<Record<string, unknown>> }>();
}

async function setup() {
  const d = await newDevice();
  const c = await sessionFor(d);
  return { d, c };
}

const XTREAM = { kind: "XTREAM", name: "Maison", url: "http://p.example:8080", username: "u", password: "s3cret", epgUrl: "" };

describe("parseListForm", () => {
  it("valide une liste Xtream et donne un nom par défaut", () => {
    expect(parseListForm(form({ ...XTREAM, name: "" }))).toEqual({
      kind: "XTREAM", name: "Xtream", secret: { url: "http://p.example:8080", username: "u", password: "s3cret", mac: "", epgUrl: "" },
    });
  });
  it("refuse une adresse non http(s), un Xtream sans identifiants, un type inconnu, un guide invalide", () => {
    expect(parseListForm(form({ ...XTREAM, url: "ftp://x" }))).toHaveProperty("error");
    expect(parseListForm(form({ ...XTREAM, password: "" }))).toHaveProperty("error");
    expect(parseListForm(form({ ...XTREAM, kind: "AUTRE" }))).toHaveProperty("error");
    expect(parseListForm(form({ ...XTREAM, epgUrl: "javascript:alert(1)" }))).toHaveProperty("error");
  });
  it("Stalker : MAC invalide refusée, MAC valide mise en majuscules", () => {
    expect(parseListForm(form({ kind: "STALKER", url: "http://portal.example/c/", mac: "00:1A:79:zz:00:01" }))).toHaveProperty("error");
    expect(parseListForm(form({ kind: "STALKER", url: "http://portal.example/c/", mac: "00:1a:79:ab:cd:ef" }))).toMatchObject({
      kind: "STALKER", name: "Stalker", secret: { mac: "00:1A:79:AB:CD:EF" },
    });
  });
  it("M3U : seule l'adresse est requise", () => {
    expect(parseListForm(form({ kind: "M3U", url: "https://x.example/l.m3u" }))).toMatchObject({ kind: "M3U", name: "M3U" });
  });
  it("modification : mot de passe vide = celui d'avant", () => {
    const prev = { url: "http://p.example:8080", username: "u", password: "ancien", mac: "", epgUrl: "" };
    expect(parseListForm(form({ ...XTREAM, password: "" }), prev)).toMatchObject({ secret: { password: "ancien" } });
  });
  it("un nom trop long est coupé à 200 caractères", () => {
    const r = parseListForm(form({ ...XTREAM, name: "é".repeat(300) }));
    expect("name" in r && r.name.length).toBe(200);
  });
});

describe("listes en ligne", () => {
  it("ajoute une liste Xtream chiffrée ; la télé la reçoit", async () => {
    const { d, c } = await setup();
    const r = await postForm("/listes/ajouter", XTREAM, c);
    expect(r.status).toBe(303);
    expect(r.headers.get("location")).toBe("/listes");
    const row = await env.DB.prepare("SELECT blob, name, kind FROM lists").first<{ blob: string; name: string; kind: string }>();
    expect(row?.blob).not.toContain("s3cret");
    expect(row?.blob).not.toContain("p.example");
    const v = await getLists(d);
    expect(v.version).toBe(1);
    expect(v.lists).toHaveLength(1);
    expect(v.lists[0]).toMatchObject({ kind: "XTREAM", name: "Maison", url: "http://p.example:8080", username: "u", password: "s3cret", position: 0 });
  });

  it("la page des listes montre nom et type, jamais les identifiants ; vide → message", async () => {
    const { c } = await setup();
    expect(await (await get("/listes", c)).text()).toContain("Aucune liste pour cette télé. Ajoutez-en une.");
    await postForm("/listes/ajouter", XTREAM, c);
    const t = await (await get("/listes", c)).text();
    expect(t).toContain("Maison");
    expect(t).toContain("Xtream");
    expect(t).not.toContain("s3cret");
    expect(t).not.toContain("p.example");
  });

  it("modifier sans mot de passe garde l'ancien ; le formulaire ne réaffiche jamais le mot de passe", async () => {
    const { d, c } = await setup();
    await postForm("/listes/ajouter", XTREAM, c);
    const id = (await getLists(d)).lists[0].id as string;
    const page = await (await get(`/listes/${id}/modifier`, c)).text();
    expect(page).not.toContain("s3cret");
    expect(page).toContain('value="http://p.example:8080"');
    expect(page).toContain("Laisser vide pour garder l");
    const r = await postForm(`/listes/${id}/modifier`, { ...XTREAM, name: "Salon", password: "" }, c);
    expect(r.status).toBe(303);
    const v = await getLists(d);
    expect(v.version).toBe(2);
    expect(v.lists[0]).toMatchObject({ name: "Salon", password: "s3cret" });
  });

  it("formulaire invalide → 400 avec message, rien n'est enregistré", async () => {
    const { d, c } = await setup();
    const r = await postForm("/listes/ajouter", { ...XTREAM, url: "pas une adresse" }, c);
    expect(r.status).toBe(400);
    expect(await r.text()).toContain("adresse");
    expect((await getLists(d)).lists).toHaveLength(0);
  });

  it("nom avec balise affiché échappé", async () => {
    const { c } = await setup();
    await postForm("/listes/ajouter", { ...XTREAM, name: `<script>alert(1)</script> Télé "Salon"` }, c);
    const t = await (await get("/listes", c)).text();
    expect(t).not.toContain("<script>alert(1)");
    expect(t).toContain("&lt;script&gt;alert(1)&lt;/script&gt; Télé &quot;Salon&quot;");
  });

  it("POST depuis une autre origine → 403, même avec le cookie", async () => {
    const { d, c } = await setup();
    const r = await postForm("/listes/ajouter", XTREAM, c, "198.51.100.7", "https://evil.example");
    expect(r.status).toBe(403);
    expect((await getLists(d)).lists).toHaveLength(0);
  });

  it("une liste d'une autre télé → 404", async () => {
    const a = await setup();
    const b = { d: await newDevice("198.51.100.4") };
    const cb = await sessionFor(b.d);
    await postForm("/listes/ajouter", XTREAM, a.c);
    const id = (await getLists(a.d)).lists[0].id as string;
    expect((await get(`/listes/${id}/modifier`, cb)).status).toBe(404);
    expect((await postForm(`/listes/${id}/supprimer`, {}, cb)).status).toBe(404);
    expect((await getLists(a.d)).lists).toHaveLength(1);
  });

  it("supprimer une liste", async () => {
    const { d, c } = await setup();
    await postForm("/listes/ajouter", XTREAM, c);
    const id = (await getLists(d)).lists[0].id as string;
    expect((await postForm(`/listes/${id}/supprimer`, {}, c)).status).toBe(303);
    const v = await getLists(d);
    expect(v.lists).toHaveLength(0);
    expect(v.version).toBe(2);
  });

  it("20 listes au plus", async () => {
    const { d, c } = await setup();
    for (let i = 0; i < 20; i++) await postForm("/listes/ajouter", { kind: "M3U", name: `L${i}`, url: `https://x.example/${i}.m3u` }, c);
    const r = await postForm("/listes/ajouter", { kind: "M3U", name: "L21", url: "https://x.example/21.m3u" }, c);
    expect(r.status).toBe(400);
    expect(await r.text()).toContain("20 listes au plus par télé.");
    expect((await getLists(d)).lists).toHaveLength(20);
  });

  it("monter / descendre réordonne, sans effet aux extrémités", async () => {
    const { d, c } = await setup();
    for (const n of ["A", "B", "C"]) await postForm("/listes/ajouter", { kind: "M3U", name: n, url: `https://x.example/${n}.m3u` }, c);
    const ids = (await getLists(d)).lists.map((l) => l.id as string);
    await postForm(`/listes/${ids[2]}/monter`, {}, c);
    expect((await getLists(d)).lists.map((l) => l.name)).toEqual(["A", "C", "B"]);
    await postForm(`/listes/${ids[0]}/monter`, {}, c);
    await postForm(`/listes/${ids[1]}/descendre`, {}, c);
    expect((await getLists(d)).lists.map((l) => [l.name, l.position])).toEqual([["A", 0], ["C", 1], ["B", 2]]);
  });

  it("les pages de listes exigent une session", async () => {
    for (const p of ["/listes/ajouter", "/listes/abc/modifier"]) {
      const r = await get(p);
      expect(r.status).toBe(303);
      expect(r.headers.get("location")).toBe("/");
    }
  });
});

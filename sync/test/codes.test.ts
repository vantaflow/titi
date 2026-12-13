import { SELF } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { BASE, auth, cookieOf, get, newCode, newDevice, postForm, sessionFor, statusOf } from "./helpers";

describe("code télé", () => {
  it("POST /v1/code rend un code de 6 caractères valable 10 min ; la base ne garde que son empreinte", async () => {
    const d = await newDevice();
    const before = Date.now();
    const { code, expiresAt } = await newCode(d);
    expect(code).toMatch(/^[2-9A-HJ-NP-Z]{6}$/);
    expect(expiresAt).toBeGreaterThanOrEqual(before + 600_000 - 1000);
    expect(expiresAt).toBeLessThanOrEqual(Date.now() + 600_000);
    const rows = (await env.DB.prepare("SELECT code_hash FROM codes").all<{ code_hash: string }>()).results;
    expect(rows).toHaveLength(1);
    expect(rows[0].code_hash).not.toContain(code);
    expect(await statusOf(d, code)).toEqual({ used: false, expired: false, listsVersion: 0 });
  });

  it("un nouveau code invalide le précédent non utilisé", async () => {
    const d = await newDevice();
    const a = await newCode(d);
    await newCode(d);
    const r = await postForm("/session", { code: a.code });
    expect(r.status).toBe(400);
    expect(await r.text()).toContain("Ce code n&#39;existe pas");
  });

  it("POST /v1/code sans authentification → 401", async () => {
    expect((await SELF.fetch(`${BASE}/v1/code`, { method: "POST" })).status).toBe(401);
  });

  it("le statut d'un code d'une autre télé n'est pas lisible", async () => {
    const a = await newDevice();
    const b = await newDevice("198.51.100.2");
    const { code } = await newCode(a);
    const r = await SELF.fetch(`${BASE}/v1/code/status?code=${code}`, { headers: auth(b) });
    expect(r.status).toBe(404);
  });
});

describe("session de gestion", () => {
  it("la page d'accueil demande le code", async () => {
    const r = await get("/");
    expect(r.status).toBe(200);
    const t = await r.text();
    expect(t).toContain("Entrez le code affiché sur votre télé");
    expect(t).toContain('name="code"');
  });

  it("la page préremplit le code passé par le QR (?c=)", async () => {
    const t = await (await get("/?c=ab2cd3")).text();
    expect(t).toContain('value="AB2CD3"');
  });

  it("code valide saisi en minuscules avec tiret → session sur cette télé, code marqué utilisé", async () => {
    const d = await newDevice();
    const { code } = await newCode(d);
    const typed = `${code.slice(0, 3).toLowerCase()}-${code.slice(3).toLowerCase()} `;
    const r = await postForm("/session", { code: typed });
    expect(r.status).toBe(303);
    expect(r.headers.get("location")).toBe("/listes");
    expect(r.headers.get("set-cookie")).toMatch(/^titi_s=[^;]+;.*HttpOnly.*Secure.*SameSite=Strict/i);
    expect((await statusOf(d, code)).used).toBe(true);
    expect((await get("/listes", cookieOf(r))).status).toBe(200);
  });

  it("code réutilisé → « Ce code a déjà servi »", async () => {
    const d = await newDevice();
    const { code } = await newCode(d);
    await postForm("/session", { code });
    const r = await postForm("/session", { code });
    expect(r.status).toBe(400);
    expect(await r.text()).toContain("Ce code a déjà servi. Affichez-en un nouveau sur la télé.");
  });

  it("code expiré → « Ce code a expiré »", async () => {
    const d = await newDevice();
    const { code } = await newCode(d);
    await env.DB.prepare("UPDATE codes SET expires_at = ?").bind(Date.now() - 1).run();
    const r = await postForm("/session", { code });
    expect(r.status).toBe(400);
    expect(await r.text()).toContain("Ce code a expiré. Affichez-en un nouveau sur la télé.");
    expect((await statusOf(d, code)).expired).toBe(true);
  });

  it("10 codes faux dans l'heure → 400, le 11e → 429", async () => {
    for (let i = 0; i < 10; i++) expect((await postForm("/session", { code: "ZZZZZZ" }, "", "192.0.2.50")).status).toBe(400);
    const r = await postForm("/session", { code: "ZZZZZZ" }, "", "192.0.2.50");
    expect(r.status).toBe(429);
    expect(await r.text()).toContain("Trop d&#39;essais. Réessayez dans une heure.");
  });

  it("code mal formé → « Ce code n'existe pas »", async () => {
    const r = await postForm("/session", { code: "12" });
    expect(r.status).toBe(400);
  });

  it("le code de la télé B remplace la session de la télé A", async () => {
    const a = await newDevice();
    const b = await newDevice("198.51.100.3");
    const ca = await sessionFor(a);
    const cb = await sessionFor(b, ca);
    expect(cb).not.toBe(ca);
    const rows = await env.DB.prepare("SELECT device_id FROM codes WHERE used_at IS NOT NULL ORDER BY used_at").all<{ device_id: string }>();
    expect(rows.results.map((x) => x.device_id)).toEqual([a.deviceId, b.deviceId]);
  });

  it("cookie absent, falsifié ou expiré → redirection vers /", async () => {
    const d = await newDevice();
    const c = await sessionFor(d);
    const forged = `${c.slice(0, -2)}${c.endsWith("aa") ? "bb" : "aa"}`;
    for (const k of ["", forged, "titi_s=abc.def"]) {
      const r = await get("/listes", k);
      expect(r.status).toBe(303);
      expect(r.headers.get("location")).toBe("/");
    }
  });

  it("POST /deconnexion efface le cookie", async () => {
    const d = await newDevice();
    const c = await sessionFor(d);
    const r = await postForm("/deconnexion", {}, c);
    expect(r.status).toBe(303);
    expect(r.headers.get("set-cookie")).toMatch(/titi_s=;.*Max-Age=0/);
  });
});

import { describe, expect, it } from "vitest";
import { get, newDevice, sessionFor } from "./helpers";

describe("apparence des pages", () => {
  it("chaque page est faite pour le téléphone et porte le nom TITI", async () => {
    const c = await sessionFor(await newDevice());
    for (const [path, cookie] of [["/", ""], ["/listes", c], ["/listes/ajouter", c]] as const) {
      const t = await (await get(path, cookie)).text();
      expect(t).toContain('<meta name="viewport" content="width=device-width, initial-scale=1">');
      expect(t).toMatch(/<title>[^<]*TITI<\/title>/);
      expect(t).not.toMatch(/<(script|link)\b/); // aucune ressource externe, aucun script
    }
  });

  it("le champ du code est pensé pour un téléphone", async () => {
    const t = await (await get("/")).text();
    expect(t).toContain('autocomplete="one-time-code"');
    expect(t).toContain('inputmode="text"');
    expect(t).toContain('autocapitalize="characters"');
  });

  it("les boutons à icône ont un nom lisible par les lecteurs d'écran", async () => {
    const d = await newDevice();
    const c = await sessionFor(d);
    const { postForm } = await import("./helpers");
    await postForm("/listes/ajouter", { kind: "M3U", name: "L", url: "https://x.example/l.m3u" }, c);
    const t = await (await get("/listes", c)).text();
    for (const label of ["Monter", "Descendre", "Supprimer"]) expect(t).toContain(`aria-label="${label}"`);
  });
});

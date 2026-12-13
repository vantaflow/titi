import { SELF } from "cloudflare:test";
import { expect, it } from "vitest";

it("route inconnue → 404 JSON avec en-têtes de sécurité", async () => {
  const r = await SELF.fetch("https://titi.test/nope");
  expect(r.status).toBe(404);
  expect(await r.json()).toEqual({ error: "not_found" });
  expect(r.headers.get("x-content-type-options")).toBe("nosniff");
  expect(r.headers.get("referrer-policy")).toBe("no-referrer");
});

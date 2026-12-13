import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { randomCode, seal, unseal } from "../src/crypto";

describe("crypto", () => {
  it("seal puis unseal rend la valeur", async () => {
    const b = await seal(env, { password: "p@ss" }, "list:d1:l1");
    expect(b).not.toContain("p@ss");
    expect(await unseal(env, b, "list:d1:l1")).toEqual({ password: "p@ss" });
  });
  it("unseal refuse une autre AAD", async () => {
    const b = await seal(env, { x: 1 }, "list:d1:l1");
    await expect(unseal(env, b, "list:d2:l1")).rejects.toThrow();
  });
  it("randomCode n'utilise que l'alphabet", () => {
    for (let i = 0; i < 50; i++) expect(randomCode(6)).toMatch(/^[2-9A-HJ-NP-Z]{6}$/);
  });
});

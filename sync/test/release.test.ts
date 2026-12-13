import { SELF } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { BASE } from "./helpers";

const TOKEN = "jeton-de-publication-de-test";
const GOOD = {
  versionCode: 100,
  versionName: "0.1.0",
  url: "https://github.com/vantaflow/titi/releases/download/v0.1.0/titi-0.1.0.apk",
  sha256: "a".repeat(64),
};

function publish(body: unknown, token = TOKEN) {
  return SELF.fetch(`${BASE}/v1/app/release`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

describe("canal de mise à jour", () => {
  it("rien de publié → 404", async () => {
    expect((await SELF.fetch(`${BASE}/v1/app/latest`)).status).toBe(404);
  });

  it("publication puis lecture de la dernière version (avec son sha256)", async () => {
    expect((await publish(GOOD)).status).toBe(204);
    const r = await SELF.fetch(`${BASE}/v1/app/latest`);
    expect(r.status).toBe(200);
    expect(await r.json()).toEqual(GOOD);
  });

  it("mauvais jeton → 401", async () => {
    expect((await publish(GOOD, "faux")).status).toBe(401);
  });

  it("adresse hors du dépôt, sha256 ou version invalides → 400", async () => {
    expect((await publish({ ...GOOD, url: "https://evil.example/titi.apk" })).status).toBe(400);
    expect((await publish({ ...GOOD, sha256: "xyz" })).status).toBe(400);
    expect((await publish({ ...GOOD, versionCode: -1 })).status).toBe(400);
    expect((await publish("pas un objet")).status).toBe(400);
  });

  it("version plus ancienne ou égale → 409", async () => {
    await publish(GOOD);
    expect((await publish({ ...GOOD, versionCode: 100 })).status).toBe(409);
    expect((await publish({ ...GOOD, versionCode: 99 })).status).toBe(409);
    expect((await publish({ ...GOOD, versionCode: 101, versionName: "0.1.1" })).status).toBe(204);
  });
});

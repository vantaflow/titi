import { SELF } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { describe, expect, it, vi } from "vitest";
import { BASE, auth, newDevice } from "./helpers";

describe("appareils", () => {
  it("crée un appareil, ne garde que l'empreinte de la clé et l'authentifie", async () => {
    const d = await newDevice();
    expect(d.deviceId).toMatch(/^[0-9a-f]{16}$/);
    expect(d.deviceKey.length).toBeGreaterThanOrEqual(43);
    const row = await env.DB.prepare("SELECT key_hash FROM devices WHERE device_id = ?").bind(d.deviceId).first<{ key_hash: string }>();
    expect(row?.key_hash).toMatch(/^[0-9a-f]{64}$/);
    expect(row?.key_hash).not.toContain(d.deviceKey);
    const r = await SELF.fetch(`${BASE}/v1/lists`, { headers: auth(d) });
    expect(r.status).toBe(200);
    expect(await r.json()).toEqual({ version: 0, lists: [] });
  });

  it("mauvaise clé, appareil inconnu ou en-tête absent → 401", async () => {
    const d = await newDevice();
    const cases: Record<string, string>[] = [
      { Authorization: `Device ${d.deviceId}.${d.deviceKey}x` },
      { Authorization: `Device 0000000000000000.${d.deviceKey}` },
      { Authorization: "Bearer abc" },
      {},
    ];
    for (const h of cases) {
      const r = await SELF.fetch(`${BASE}/v1/lists`, { headers: h });
      expect(r.status).toBe(401);
    }
  });

  it("6e création depuis la même IP dans l'heure → 429, une autre IP passe", async () => {
    for (let i = 0; i < 5; i++) await newDevice("203.0.113.9");
    const r = await SELF.fetch(`${BASE}/v1/devices`, { method: "POST", headers: { "CF-Connecting-IP": "203.0.113.9" } });
    expect(r.status).toBe(429);
    await expect(newDevice("203.0.113.10")).resolves.toBeTruthy();
  });

  it("GET /v1/devices → 405", async () => {
    expect((await SELF.fetch(`${BASE}/v1/devices`)).status).toBe(405);
  });

  it("aucun secret dans les journaux", async () => {
    const out: string[] = [];
    const spies = (["log", "info", "warn", "error", "debug"] as const).map((m) =>
      vi.spyOn(console, m).mockImplementation((...a: unknown[]) => void out.push(a.map(String).join(" "))),
    );
    const d = await newDevice();
    await SELF.fetch(`${BASE}/v1/lists`, { headers: auth(d) });
    await SELF.fetch(`${BASE}/v1/lists`, { headers: { Authorization: `Device ${d.deviceId}.mauvaise` } });
    spies.forEach((s) => s.mockRestore());
    expect(out.join("\n")).not.toContain(d.deviceKey);
  });
});

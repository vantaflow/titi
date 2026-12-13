import { SELF } from "cloudflare:test";

export const BASE = "https://titi.test";
export type Dev = { deviceId: string; deviceKey: string };

export async function newDevice(ip = "198.51.100.1"): Promise<Dev> {
  const r = await SELF.fetch(`${BASE}/v1/devices`, { method: "POST", headers: { "CF-Connecting-IP": ip } });
  if (r.status !== 201) throw new Error(`création d'appareil : ${r.status}`);
  return r.json();
}

export const auth = (d: Dev) => ({ Authorization: `Device ${d.deviceId}.${d.deviceKey}` });

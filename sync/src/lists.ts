// Listes d'une télé. S-01 : lecture par la télé (vide tant que S-05 n'est pas livrée).
import type { Env } from "./env";
import { json } from "./http";

export async function deviceListsRoute(env: Env, deviceId: string): Promise<Response> {
  const dev = await env.DB.prepare("SELECT lists_version FROM devices WHERE device_id = ?").bind(deviceId).first<{ lists_version: number }>();
  return json({ version: dev?.lists_version ?? 0, lists: [] });
}

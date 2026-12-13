// Télés : création (identifiant + clé rendue une seule fois) et authentification par « Authorization: Device <id>.<clé> ».
import { hmacHex, randomHex, randomToken, timingSafeEqual } from "./crypto";
import type { Env } from "./env";
import { clientIp, json } from "./http";
import { HOUR, hit } from "./limits";

export const DEVICES_PER_IP_PER_HOUR = 5;

export async function createDeviceRoute(req: Request, env: Env, now: number): Promise<Response> {
  if ((await hit(env, `dev:${clientIp(req)}`, HOUR, now)) > DEVICES_PER_IP_PER_HOUR) return json({ error: "too_many_requests" }, 429);
  const deviceId = randomHex(8);
  const deviceKey = randomToken();
  await env.DB.prepare("INSERT INTO devices (device_id, key_hash, created_at, last_seen) VALUES (?, ?, ?, ?)")
    .bind(deviceId, await hmacHex(env.PEPPER, deviceKey), now, now)
    .run();
  return json({ deviceId, deviceKey }, 201);
}

const AUTH_RE = /^Device ([0-9a-f]{16})\.([A-Za-z0-9_-]{20,100})$/;

export async function authDevice(req: Request, env: Env, now: number): Promise<{ deviceId: string } | null> {
  const m = AUTH_RE.exec(req.headers.get("Authorization") ?? "");
  if (!m) return null;
  const [, deviceId, key] = m;
  const row = await env.DB.prepare("SELECT key_hash FROM devices WHERE device_id = ?").bind(deviceId).first<{ key_hash: string }>();
  if (!row || !timingSafeEqual(row.key_hash, await hmacHex(env.PEPPER, key))) return null;
  await env.DB.prepare("UPDATE devices SET last_seen = ? WHERE device_id = ?").bind(now, deviceId).run();
  return { deviceId };
}

// Session de gestion d'une seule télé : cookie titi_s = base64url("<appareil>.<expiration>") + "." + HMAC.
import { b64u, fromB64u, hmacHex, timingSafeEqual } from "./crypto";
import type { Env } from "./env";

export const SESSION_MS = 30 * 60_000;
const NAME = "titi_s";

export async function sessionCookie(env: Env, deviceId: string, now: number): Promise<string> {
  const payload = b64u(new TextEncoder().encode(`${deviceId}.${now + SESSION_MS}`));
  const sig = await hmacHex(env.SESSION_SECRET, payload);
  return `${NAME}=${payload}.${sig}; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=${SESSION_MS / 1000}`;
}

export const clearSessionCookie = () => `${NAME}=; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=0`;

function cookieValue(req: Request): string | null {
  for (const part of (req.headers.get("Cookie") ?? "").split(";")) {
    const [k, ...v] = part.trim().split("=");
    if (k === NAME) return v.join("=");
  }
  return null;
}

export async function readSession(req: Request, env: Env, now: number): Promise<{ deviceId: string } | null> {
  const raw = cookieValue(req);
  const dot = raw?.lastIndexOf(".") ?? -1;
  if (!raw || dot < 1) return null;
  const payload = raw.slice(0, dot);
  if (!timingSafeEqual(raw.slice(dot + 1), await hmacHex(env.SESSION_SECRET, payload))) return null;
  let text: string;
  try {
    text = new TextDecoder().decode(fromB64u(payload));
  } catch {
    return null;
  }
  const [deviceId, exp] = text.split(".");
  if (!/^[0-9a-f]{16}$/.test(deviceId) || !(Number(exp) > now)) return null;
  return { deviceId };
}

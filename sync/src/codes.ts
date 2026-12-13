// Code télé : la télé en demande un (POST /v1/code), le navigateur l'échange contre une session (POST /session).
import { CODE_ALPHABET, hmacHex, randomCode } from "./crypto";
import type { Env } from "./env";
import { clientIp, json } from "./http";
import { HOUR, hit, hitsOf } from "./limits";
import { codePage } from "./pages";
import { sessionCookie } from "./session";

export const CODE_LEN = 6;
export const CODE_TTL_MS = 600_000;
export const BAD_CODES_PER_IP_PER_HOUR = 10;

export const MSG_UNKNOWN = "Ce code n'existe pas. Vérifiez-le sur la télé.";
export const MSG_EXPIRED = "Ce code a expiré. Affichez-en un nouveau sur la télé.";
export const MSG_USED = "Ce code a déjà servi. Affichez-en un nouveau sur la télé.";
export const MSG_TOO_MANY = "Trop d'essais. Réessayez dans une heure.";

/** « ab2-cd3 » → « AB2CD3 » ; null si la longueur ou l'alphabet ne conviennent pas. */
export function normalizeCode(raw: unknown): string | null {
  const c = (typeof raw === "string" ? raw : "").toUpperCase().replaceAll(/[\s-]/g, "");
  return c.length === CODE_LEN && [...c].every((ch) => CODE_ALPHABET.includes(ch)) ? c : null;
}

const codeHash = (env: Env, code: string) => hmacHex(env.PEPPER, `code:${code}`);

type CodeRow = { device_id: string; expires_at: number; used_at: number | null };

export async function newCodeRoute(env: Env, deviceId: string, now: number): Promise<Response> {
  const code = randomCode(CODE_LEN);
  const expiresAt = now + CODE_TTL_MS;
  await env.DB.batch([
    env.DB.prepare("DELETE FROM codes WHERE device_id = ? AND (used_at IS NULL OR expires_at < ?)").bind(deviceId, now - HOUR),
    env.DB.prepare("INSERT INTO codes (code_hash, device_id, expires_at) VALUES (?, ?, ?)").bind(await codeHash(env, code), deviceId, expiresAt),
  ]);
  return json({ code, expiresAt });
}

export async function codeStatusRoute(req: Request, env: Env, deviceId: string, now: number): Promise<Response> {
  const code = normalizeCode(new URL(req.url).searchParams.get("code"));
  const row = code
    ? await env.DB.prepare("SELECT device_id, expires_at, used_at FROM codes WHERE code_hash = ?").bind(await codeHash(env, code)).first<CodeRow>()
    : null;
  if (row?.device_id !== deviceId) return json({ error: "not_found" }, 404);
  const dev = await env.DB.prepare("SELECT lists_version FROM devices WHERE device_id = ?").bind(deviceId).first<{ lists_version: number }>();
  return json({ used: row.used_at !== null, expired: row.used_at === null && row.expires_at <= now, listsVersion: dev?.lists_version ?? 0 });
}

export async function openSessionRoute(req: Request, env: Env, now: number): Promise<Response> {
  const ipKey = `code:${clientIp(req)}`;
  if ((await hitsOf(env, ipKey, HOUR, now)) >= BAD_CODES_PER_IP_PER_HOUR) return codePage({ error: MSG_TOO_MANY, status: 429 });
  const form = await req.formData();
  const typed = form.get("code");
  const code = normalizeCode(typed);
  const fail = async (msg: string) => {
    await hit(env, ipKey, HOUR, now);
    return codePage({ error: msg, code: typeof typed === "string" ? typed.slice(0, 12) : "", status: 400 });
  };
  if (!code) return fail(MSG_UNKNOWN);
  const hash = await codeHash(env, code);
  const row = await env.DB.prepare("SELECT device_id, expires_at, used_at FROM codes WHERE code_hash = ?").bind(hash).first<CodeRow>();
  if (!row) return fail(MSG_UNKNOWN);
  if (row.used_at !== null) return fail(MSG_USED);
  if (row.expires_at <= now) return fail(MSG_EXPIRED);
  // Usage unique, même en cas de double envoi simultané : seule la première mise à jour change la ligne.
  const upd = await env.DB.prepare("UPDATE codes SET used_at = ? WHERE code_hash = ? AND used_at IS NULL").bind(now, hash).run();
  if (!upd.meta.changes) return fail(MSG_USED);
  return new Response(null, { status: 303, headers: { Location: "/listes", "Set-Cookie": await sessionCookie(env, row.device_id, now) } });
}

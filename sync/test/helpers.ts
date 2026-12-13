import { SELF, env, runInDurableObject } from "cloudflare:test";
import { SqlDb, type Db, type Statement } from "../src/db";

export const BASE = "https://titi.test";
export type Dev = { deviceId: string; deviceKey: string };

export async function newDevice(ip = "198.51.100.1"): Promise<Dev> {
  const r = await SELF.fetch(`${BASE}/v1/devices`, { method: "POST", headers: { "CF-Connecting-IP": ip } });
  if (r.status !== 201) throw new Error(`création d'appareil : ${r.status}`);
  return r.json();
}

export const auth = (d: Dev) => ({ Authorization: `Device ${d.deviceId}.${d.deviceKey}` });

export async function newCode(d: Dev): Promise<{ code: string; expiresAt: number }> {
  const r = await SELF.fetch(`${BASE}/v1/code`, { method: "POST", headers: auth(d) });
  if (r.status !== 200) throw new Error(`code : ${r.status}`);
  return r.json();
}

export async function statusOf(d: Dev, code: string): Promise<{ used: boolean; expired: boolean; listsVersion: number }> {
  const r = await SELF.fetch(`${BASE}/v1/code/status?code=${encodeURIComponent(code)}`, { headers: auth(d) });
  return r.json();
}

/** POST de formulaire depuis le site lui-même (Origin = BASE). */
export function postForm(path: string, fields: Record<string, string>, cookie = "", ip = "198.51.100.7", origin = BASE): Promise<Response> {
  const headers: Record<string, string> = { "Content-Type": "application/x-www-form-urlencoded", Origin: origin, "CF-Connecting-IP": ip };
  if (cookie) headers.Cookie = cookie;
  return SELF.fetch(`${BASE}${path}`, { method: "POST", body: new URLSearchParams(fields), headers, redirect: "manual" });
}

export function get(path: string, cookie = ""): Promise<Response> {
  return SELF.fetch(`${BASE}${path}`, { headers: cookie ? { Cookie: cookie } : {}, redirect: "manual" });
}

/** « titi_s=…; HttpOnly; … » → « titi_s=… ». */
export const cookieOf = (r: Response) => (r.headers.get("set-cookie") ?? "").split(";")[0];

export async function sessionFor(d: Dev, previousCookie = ""): Promise<string> {
  const { code } = await newCode(d);
  const r = await postForm("/session", { code }, previousCookie);
  if (r.status !== 303) throw new Error(`session : ${r.status}`);
  return cookieOf(r);
}

// ---------- Accès direct à la base pour les vérifications des tests ----------
// Les données vivent dans le Durable Object « main » : chaque requête des tests s'y exécute (runInDurableObject),
// avec le même adaptateur que le site.

type Pending = { query: string; values: unknown[] };

function inStore<T>(fn: (db: SqlDb) => Promise<T>): Promise<T> {
  const stub = env.TITI_STORE.get(env.TITI_STORE.idFromName("main"));
  return runInDurableObject(stub, (_instance, state) => fn(new SqlDb(state.storage.sql, state.storage)));
}

function statement(query: string, values: unknown[] = []): Statement & Pending {
  return {
    query,
    values,
    bind: (...v: unknown[]) => statement(query, v),
    first: <T>() => inStore((db) => db.prepare(query).bind(...values).first<T>()),
    all: <T>() => inStore((db) => db.prepare(query).bind(...values).all<T>()),
    run: () => inStore((db) => db.prepare(query).bind(...values).run()),
  };
}

/** La base du site, vue depuis les tests. */
export const DB: Db = {
  prepare: (query) => statement(query),
  batch: (statements) => inStore((db) => db.batch((statements as (Statement & Pending)[]).map((s) => db.prepare(s.query).bind(...s.values)))),
};

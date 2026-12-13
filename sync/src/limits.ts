// Limitation par clé (ex. « dev:<ip> ») sur une fenêtre glissante, stockée dans D1.
import type { Env } from "./env";

export const HOUR = 3_600_000;

/** Enregistre un coup et rend le nombre de coups dans la fenêtre (celui-ci compris). Purge les coups expirés de cette clé. */
export async function hit(env: Env, key: string, windowMs: number, now: number): Promise<number> {
  const since = now - windowMs;
  const [, , count] = await env.DB.batch([
    env.DB.prepare("DELETE FROM hits WHERE key = ? AND at <= ?").bind(key, since),
    env.DB.prepare("INSERT INTO hits (key, at) VALUES (?, ?)").bind(key, now),
    env.DB.prepare("SELECT COUNT(*) AS n FROM hits WHERE key = ? AND at > ?").bind(key, since),
  ]);
  return (count.results[0] as { n: number }).n;
}

/** Nombre de coups dans la fenêtre, sans en ajouter. */
export async function hitsOf(env: Env, key: string, windowMs: number, now: number): Promise<number> {
  const r = await env.DB.prepare("SELECT COUNT(*) AS n FROM hits WHERE key = ? AND at > ?").bind(key, now - windowMs).first<{ n: number }>();
  return r?.n ?? 0;
}

// Canal de mise à jour de l'appli TITI : la CI annonce chaque nouvelle version, la télé demande la dernière.
import { timingSafeEqual } from "./crypto";
import type { Env } from "./env";
import { json } from "./http";

/** Seuls les APK publiés en release du dépôt TITI peuvent être annoncés. */
const ALLOWED_PREFIX = "https://github.com/vantaflow/titi/releases/download/";

type Release = { versionCode: number; versionName: string; url: string; sha256: string };

/** Vérifie le corps envoyé par la CI ; rend la version, ou null si un champ ne convient pas. */
function parseRelease(body: unknown): Release | null {
  if (typeof body !== "object" || body === null) return null;
  const { versionCode, versionName, url, sha256 } = body as Record<string, unknown>;
  const ok =
    Number.isInteger(versionCode) && (versionCode as number) > 0 &&
    typeof versionName === "string" && /^\d+\.\d+\.\d+$/.test(versionName) &&
    typeof url === "string" && url.startsWith(ALLOWED_PREFIX) &&
    typeof sha256 === "string" && /^[0-9a-f]{64}$/.test(sha256);
  return ok ? { versionCode: versionCode as number, versionName: versionName as string, url: url as string, sha256: sha256 as string } : null;
}

/** POST /v1/app/release (Authorization: Bearer <RELEASE_TOKEN>) : annonce une version plus récente que l'actuelle. */
export async function publishReleaseRoute(req: Request, env: Env, now: number): Promise<Response> {
  const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer /, "");
  if (!env.RELEASE_TOKEN || !timingSafeEqual(token, env.RELEASE_TOKEN)) return json({ error: "unauthorized" }, 401);
  const release = parseRelease(await req.json().catch(() => null));
  if (!release) return json({ error: "invalid" }, 400);
  const current = await env.DB.prepare("SELECT version_code FROM app_release WHERE id = 1").first<{ version_code: number }>();
  if (current && release.versionCode <= current.version_code) return json({ error: "not_newer" }, 409);
  await env.DB.prepare(
    `INSERT INTO app_release (id, version_code, version_name, url, sha256, published_at) VALUES (1, ?, ?, ?, ?, ?)
     ON CONFLICT (id) DO UPDATE SET version_code = excluded.version_code, version_name = excluded.version_name,
       url = excluded.url, sha256 = excluded.sha256, published_at = excluded.published_at`,
  ).bind(release.versionCode, release.versionName, release.url, release.sha256, now).run();
  return new Response(null, { status: 204 });
}

/** GET /v1/app/latest : la dernière version annoncée, ou 404 si aucune. */
export async function latestReleaseRoute(env: Env): Promise<Response> {
  const r = await env.DB.prepare("SELECT version_code, version_name, url, sha256 FROM app_release WHERE id = 1")
    .first<{ version_code: number; version_name: string; url: string; sha256: string }>();
  if (!r) return json({ error: "not_found" }, 404);
  return json({ versionCode: r.version_code, versionName: r.version_name, url: r.url, sha256: r.sha256 });
}

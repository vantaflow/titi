// titi.ipitivi.com : synchronisation des listes de TITI (télés, code télé, listes chiffrées, version de l'appli).
import { codeStatusRoute, newCodeRoute, normalizeCode, openSessionRoute } from "./codes";
import { authDevice, createDeviceRoute } from "./devices";
import type { Env } from "./env";
import { json, withSecurity } from "./http";
import { deviceListsRoute } from "./lists";
import { codePage } from "./pages";
import { clearSessionCookie, readSession } from "./session";
import { listsSiteRoute } from "./site-lists";
import { latestReleaseRoute, publishReleaseRoute } from "./release";

const notAllowed = () => json({ error: "method_not_allowed" }, 405);
const unauthorized = () => json({ error: "unauthorized" }, 401);
const seeOther = (location: string, cookie?: string) =>
  new Response(null, { status: 303, headers: cookie ? { Location: location, "Set-Cookie": cookie } : { Location: location } });

/** Un POST du navigateur doit venir du site lui-même (protection CSRF, en plus de SameSite=Strict). */
const sameOrigin = (req: Request) => req.headers.get("Origin") === new URL(req.url).origin;

async function deviceRoute(req: Request, env: Env, now: number, p: string, m: string): Promise<Response> {
  if (p === "/v1/devices") return m === "POST" ? createDeviceRoute(req, env, now) : notAllowed();
  if (p === "/v1/app/latest") return m === "GET" ? latestReleaseRoute(env) : notAllowed();
  if (p === "/v1/app/release") return m === "POST" ? publishReleaseRoute(req, env, now) : notAllowed();
  const expected: Record<string, string> = { "/v1/lists": "GET", "/v1/code": "POST", "/v1/code/status": "GET" };
  if (!(p in expected)) return json({ error: "not_found" }, 404);
  if (m !== expected[p]) return notAllowed();
  const dev = await authDevice(req, env, now);
  if (!dev) return unauthorized();
  if (p === "/v1/lists") return deviceListsRoute(env, dev.deviceId);
  if (p === "/v1/code") return newCodeRoute(env, dev.deviceId, now);
  return codeStatusRoute(req, env, dev.deviceId, now);
}

async function siteRoute(req: Request, env: Env, now: number, p: string, m: string): Promise<Response> {
  if (m === "POST" && !sameOrigin(req)) return json({ error: "forbidden" }, 403);
  if (p === "/") return m === "GET" || m === "HEAD" ? codePage({ code: normalizeCode(new URL(req.url).searchParams.get("c")) ?? "" }) : notAllowed();
  if (p === "/session") return m === "POST" ? openSessionRoute(req, env, now) : notAllowed();
  if (p === "/deconnexion") return m === "POST" ? seeOther("/", clearSessionCookie()) : notAllowed();
  if (p === "/listes" || p.startsWith("/listes/")) {
    const s = await readSession(req, env, now);
    return s ? listsSiteRoute(req, env, s.deviceId, p, now) : seeOther("/");
  }
  return json({ error: "not_found" }, 404);
}

async function route(req: Request, env: Env): Promise<Response> {
  const now = Date.now();
  const { pathname: p } = new URL(req.url);
  return p.startsWith("/v1/") ? deviceRoute(req, env, now, p, req.method) : siteRoute(req, env, now, p, req.method);
}

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    return withSecurity(await route(req, env));
  },
} satisfies ExportedHandler<Env>;

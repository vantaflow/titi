// titi.ipitivi.com : synchronisation des listes de TITI (télés, code télé, listes chiffrées, version de l'appli).
import { authDevice, createDeviceRoute } from "./devices";
import type { Env } from "./env";
import { json, withSecurity } from "./http";
import { deviceListsRoute } from "./lists";

const notAllowed = () => json({ error: "method_not_allowed" }, 405);
const unauthorized = () => json({ error: "unauthorized" }, 401);

async function route(req: Request, env: Env): Promise<Response> {
  const now = Date.now();
  const { pathname: p } = new URL(req.url);
  const m = req.method;

  if (p === "/v1/devices") return m === "POST" ? createDeviceRoute(req, env, now) : notAllowed();
  if (p === "/v1/lists") {
    if (m !== "GET") return notAllowed();
    const dev = await authDevice(req, env, now);
    return dev ? deviceListsRoute(env, dev.deviceId) : unauthorized();
  }
  return json({ error: "not_found" }, 404);
}

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    return withSecurity(await route(req, env));
  },
} satisfies ExportedHandler<Env>;

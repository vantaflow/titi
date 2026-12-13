// titi.ipitivi.com : synchronisation des listes de TITI (télés, code télé, listes chiffrées, version de l'appli).
import type { Env } from "./env";
import { json, withSecurity } from "./http";

async function route(req: Request, env: Env): Promise<Response> {
  void req;
  void env;
  return json({ error: "not_found" }, 404);
}

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    return withSecurity(await route(req, env));
  },
} satisfies ExportedHandler<Env>;

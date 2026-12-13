// titi.ipitivi.com : synchronisation des listes de TITI (télés, code télé, listes chiffrées, version de l'appli).
// Le Worker ne fait que passer chaque requête à l'unique Durable Object qui garde les données, puis ajoute les
// en-têtes de sécurité à la réponse.
import { withSecurity } from "./http";

export { TitiStore } from "./store";

export default {
  async fetch(req: Request, env: Cloudflare.Env): Promise<Response> {
    const store = env.TITI_STORE.get(env.TITI_STORE.idFromName("main"));
    return withSecurity(await store.fetch(req));
  },
} satisfies ExportedHandler<Cloudflare.Env>;

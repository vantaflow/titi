// Le Durable Object qui fait tourner le site. Une seule instance (« main ») reçoit toutes les requêtes :
// les données restent cohérentes (un code télé ne peut servir qu'une fois, même avec deux envois simultanés).
import { DurableObject } from "cloudflare:workers";
import { SqlDb } from "./db";
import { route } from "./routes";
import { migrate } from "./schema";

export class TitiStore extends DurableObject<Cloudflare.Env> {
  private readonly db: SqlDb;

  constructor(ctx: DurableObjectState, env: Cloudflare.Env) {
    super(ctx, env);
    migrate(ctx.storage.sql);
    this.db = new SqlDb(ctx.storage.sql, ctx.storage);
  }

  override async fetch(req: Request): Promise<Response> {
    const { TITI_STORE: _store, ...secrets } = this.env;
    return route(req, { ...secrets, DB: this.db });
  }
}

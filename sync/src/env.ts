import type { Db } from "./db";

/** Ce que voient les routes du site : les secrets du Worker et la base (SQLite du Durable Object). */
export type Env = Omit<Cloudflare.Env, "TITI_STORE"> & { DB: Db };

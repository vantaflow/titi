import { beforeEach } from "vitest";
import { DB } from "./helpers";

// Chaque test repart d'une base vide (les tables sont créées par le Durable Object lui-même).
beforeEach(async () => {
  await DB.batch(["devices", "codes", "lists", "hits", "app_release"].map((t) => DB.prepare(`DELETE FROM ${t}`)));
});

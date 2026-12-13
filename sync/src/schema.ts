// Tables du site. Créées au premier démarrage du Durable Object ; la table `schema_version` retient les étapes
// déjà faites (ajouter une étape à MIGRATIONS, jamais modifier une étape déjà déployée).
// Le SQLite des Durable Objects refuse PRAGMA user_version, d'où cette petite table.

const V1 = `
CREATE TABLE IF NOT EXISTS devices (
  device_id     TEXT PRIMARY KEY,
  key_hash      TEXT NOT NULL,
  lists_version INTEGER NOT NULL DEFAULT 0,
  created_at    INTEGER NOT NULL,
  last_seen     INTEGER
);
CREATE TABLE IF NOT EXISTS codes (
  code_hash  TEXT PRIMARY KEY,
  device_id  TEXT NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at    INTEGER
);
CREATE INDEX IF NOT EXISTS idx_codes_device ON codes(device_id);
CREATE TABLE IF NOT EXISTS lists (
  id         TEXT PRIMARY KEY,
  device_id  TEXT NOT NULL,
  kind       TEXT NOT NULL,
  name       TEXT NOT NULL,
  position   INTEGER NOT NULL,
  blob       TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_lists_device ON lists(device_id, position);
CREATE TABLE IF NOT EXISTS hits (key TEXT NOT NULL, at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS idx_hits_key ON hits(key, at);
CREATE TABLE IF NOT EXISTS app_release (
  id           INTEGER PRIMARY KEY CHECK (id = 1),
  version_code INTEGER NOT NULL,
  version_name TEXT NOT NULL,
  url          TEXT NOT NULL,
  sha256       TEXT NOT NULL,
  published_at INTEGER NOT NULL
);`;

/** Étapes de création de la base, dans l'ordre. L'étape n porte la base à la version n + 1. */
const MIGRATIONS = [V1];

/** Applique les étapes pas encore faites. */
export function migrate(sql: SqlStorage): void {
  sql.exec("CREATE TABLE IF NOT EXISTS schema_version (id INTEGER PRIMARY KEY CHECK (id = 1), version INTEGER NOT NULL)");
  const row = sql.exec("SELECT version FROM schema_version WHERE id = 1").toArray()[0];
  const current = (row?.version as number | undefined) ?? 0;
  for (let v = current; v < MIGRATIONS.length; v++) {
    sql.exec(MIGRATIONS[v]);
    sql.exec("INSERT INTO schema_version (id, version) VALUES (1, ?) ON CONFLICT (id) DO UPDATE SET version = excluded.version", v + 1);
  }
}

-- Base de titi.ipitivi.com : télés, codes télé, listes chiffrées, limitation, version publiée de l'appli.
CREATE TABLE devices (
  device_id     TEXT PRIMARY KEY,
  key_hash      TEXT NOT NULL,              -- HMAC-SHA-256 (PEPPER) de la clé d'appareil, jamais la clé
  lists_version INTEGER NOT NULL DEFAULT 0, -- augmentée à chaque changement de liste
  created_at    INTEGER NOT NULL,
  last_seen     INTEGER
);

CREATE TABLE codes (
  code_hash  TEXT PRIMARY KEY,              -- HMAC-SHA-256 (PEPPER) du code, jamais le code
  device_id  TEXT NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at    INTEGER
);
CREATE INDEX idx_codes_device ON codes(device_id);

CREATE TABLE lists (
  id         TEXT PRIMARY KEY,
  device_id  TEXT NOT NULL,
  kind       TEXT NOT NULL,                 -- M3U, XTREAM, STALKER
  name       TEXT NOT NULL,
  position   INTEGER NOT NULL,
  blob       TEXT NOT NULL,                 -- secrets chiffrés AES-256-GCM, AAD list:<appareil>:<liste>
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX idx_lists_device ON lists(device_id, position);

CREATE TABLE hits (
  key TEXT NOT NULL,
  at  INTEGER NOT NULL
);
CREATE INDEX idx_hits_key ON hits(key, at);

CREATE TABLE app_release (
  id           INTEGER PRIMARY KEY CHECK (id = 1),
  version_code INTEGER NOT NULL,
  version_name TEXT NOT NULL,
  url          TEXT NOT NULL,
  sha256       TEXT NOT NULL,
  published_at INTEGER NOT NULL
);

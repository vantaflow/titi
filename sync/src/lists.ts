// Listes IPTV d'une télé.
//
// Une liste a un nom et un type lisibles (M3U, Xtream, Stalker) et des « secrets » (adresse, utilisateur,
// mot de passe, MAC du portail, lien du guide) qui sont chiffrés en base. Seule la télé les reçoit en clair,
// par GET /v1/lists. Chaque changement augmente `devices.lists_version` : la télé sait ainsi qu'il faut recharger.
import { randomHex, seal, unseal } from "./crypto";
import type { Env } from "./env";
import { json } from "./http";

export const MAX_LISTS = 20;
export const KINDS = ["M3U", "XTREAM", "STALKER"] as const;
export type ListKind = (typeof KINDS)[number];

/** Nom affiché d'un type, aussi utilisé comme nom par défaut d'une liste. */
export const KIND_LABEL: Record<ListKind, string> = { M3U: "M3U", XTREAM: "Xtream", STALKER: "Stalker" };

/** Ce qui est chiffré en base. Les champs inutiles pour un type restent vides. */
export type ListSecret = { url: string; username: string; password: string; mac: string; epgUrl: string };

/** Une ligne de la table `lists`. */
export type ListRow = { id: string; kind: ListKind; name: string; position: number; blob: string };

/** Résultat de la lecture d'un formulaire : une liste valide, ou un message d'erreur pour la personne. */
export type ParsedList = { kind: ListKind; name: string; secret: ListSecret } | { error: string };

const MAC_RE = /^[0-9A-F]{2}(:[0-9A-F]{2}){5}$/;

/** Vrai pour une adresse http:// ou https:// bien formée. */
function isHttpUrl(s: string): boolean {
  try {
    const u = new URL(s);
    return u.protocol === "http:" || u.protocol === "https:";
  } catch {
    return false;
  }
}

/** Lit un champ texte du formulaire, sans espaces autour, coupé à `max` caractères. */
function field(f: FormData, name: string, max: number): string {
  const v = f.get(name);
  return (typeof v === "string" ? v.trim() : "").slice(0, max);
}

/**
 * Lit et vérifie le formulaire d'une liste.
 * En modification, `previous` donne les secrets actuels : un mot de passe laissé vide garde l'ancien.
 */
export function parseListForm(f: FormData, previous?: ListSecret): ParsedList {
  const kindRaw = field(f, "kind", 20).toUpperCase();
  if (!(KINDS as readonly string[]).includes(kindRaw)) return { error: "Choisissez un type de liste." };
  const kind = kindRaw as ListKind;

  const secret: ListSecret = {
    url: field(f, "url", 2048),
    username: field(f, "username", 512),
    // Le mot de passe n'est pas « trimé » : un espace peut en faire partie.
    password: (typeof f.get("password") === "string" ? (f.get("password") as string) : "").slice(0, 512) || previous?.password || "",
    mac: field(f, "mac", 40).toUpperCase(),
    epgUrl: field(f, "epgUrl", 2048),
  };

  if (!isHttpUrl(secret.url)) return { error: "L'adresse doit commencer par http:// ou https://." };
  if (secret.epgUrl && !isHttpUrl(secret.epgUrl)) return { error: "Le lien du guide doit commencer par http:// ou https://." };
  if (kind === "XTREAM" && (!secret.username || !secret.password)) return { error: "Une liste Xtream demande un utilisateur et un mot de passe." };
  if (kind === "STALKER" && !MAC_RE.test(secret.mac)) return { error: "La MAC doit être de la forme 00:1A:79:12:34:56." };

  // On ne garde que les champs utiles au type choisi.
  if (kind !== "XTREAM") {
    secret.username = "";
    secret.password = "";
  }
  if (kind !== "STALKER") secret.mac = "";

  return { kind, name: field(f, "name", 200) || KIND_LABEL[kind], secret };
}

/** Données associées au chiffrement : un chiffré ne peut pas être recopié sur une autre liste ou une autre télé. */
const aad = (deviceId: string, listId: string) => `list:${deviceId}:${listId}`;

/** Les listes d'une télé, dans l'ordre choisi. */
export async function listsOf(env: Env, deviceId: string): Promise<ListRow[]> {
  const r = await env.DB.prepare("SELECT id, kind, name, position, blob FROM lists WHERE device_id = ? ORDER BY position").bind(deviceId).all<ListRow>();
  return r.results;
}

/** Une liste de cette télé, ou null (liste inconnue ou d'une autre télé). */
export async function findList(env: Env, deviceId: string, listId: string): Promise<ListRow | null> {
  return env.DB.prepare("SELECT id, kind, name, position, blob FROM lists WHERE id = ? AND device_id = ?").bind(listId, deviceId).first<ListRow>();
}

export const secretOf = (env: Env, deviceId: string, row: ListRow) => unseal<ListSecret>(env, row.blob, aad(deviceId, row.id));

/** Requête qui signale à la télé que ses listes ont changé. */
const bumpVersion = (env: Env, deviceId: string) => env.DB.prepare("UPDATE devices SET lists_version = lists_version + 1 WHERE device_id = ?").bind(deviceId);

/** Ajoute une liste à la fin. Rend false si la télé a déjà MAX_LISTS listes. */
export async function addList(env: Env, deviceId: string, list: { kind: ListKind; name: string; secret: ListSecret }, now: number): Promise<boolean> {
  const id = randomHex(8);
  const blob = await seal(env, list.secret, aad(deviceId, id));
  // Le contrôle du nombre et l'insertion se font dans la même requête : deux ajouts simultanés ne dépassent pas la limite.
  const insert = env.DB.prepare(
    `INSERT INTO lists (id, device_id, kind, name, position, blob, created_at, updated_at)
     SELECT ?, ?, ?, ?, (SELECT COALESCE(MAX(position) + 1, 0) FROM lists WHERE device_id = ?), ?, ?, ?
     WHERE (SELECT COUNT(*) FROM lists WHERE device_id = ?) < ${MAX_LISTS}`,
  ).bind(id, deviceId, list.kind, list.name, deviceId, blob, now, now, deviceId);
  const [res] = await env.DB.batch([insert]);
  if (!res.meta.changes) return false;
  await bumpVersion(env, deviceId).run();
  return true;
}

/** Remplace le type, le nom et les secrets d'une liste existante. */
export async function updateList(env: Env, deviceId: string, listId: string, list: { kind: ListKind; name: string; secret: ListSecret }, now: number): Promise<void> {
  const blob = await seal(env, list.secret, aad(deviceId, listId));
  await env.DB.batch([
    env.DB.prepare("UPDATE lists SET kind = ?, name = ?, blob = ?, updated_at = ? WHERE id = ? AND device_id = ?").bind(list.kind, list.name, blob, now, listId, deviceId),
    bumpVersion(env, deviceId),
  ]);
}

export async function deleteList(env: Env, deviceId: string, listId: string): Promise<void> {
  await env.DB.batch([env.DB.prepare("DELETE FROM lists WHERE id = ? AND device_id = ?").bind(listId, deviceId), bumpVersion(env, deviceId)]);
}

/**
 * Échange la place d'une liste avec sa voisine du dessus (-1) ou du dessous (+1).
 * Sans voisine (déjà en haut ou en bas), rien ne change.
 */
export async function moveList(env: Env, deviceId: string, listId: string, direction: -1 | 1): Promise<void> {
  const lists = await listsOf(env, deviceId);
  const i = lists.findIndex((l) => l.id === listId);
  const j = i + direction;
  if (i < 0 || j < 0 || j >= lists.length) return;
  // Les positions sont renumérotées 0, 1, 2… dans le nouvel ordre : elles restent ainsi toujours continues.
  [lists[i], lists[j]] = [lists[j], lists[i]];
  await env.DB.batch([
    ...lists.map((l, pos) => env.DB.prepare("UPDATE lists SET position = ? WHERE id = ?").bind(pos, l.id)),
    bumpVersion(env, deviceId),
  ]);
}

/** GET /v1/lists : la télé reçoit ses listes avec leurs secrets, et le numéro de version. */
export async function deviceListsRoute(env: Env, deviceId: string): Promise<Response> {
  const dev = await env.DB.prepare("SELECT lists_version FROM devices WHERE device_id = ?").bind(deviceId).first<{ lists_version: number }>();
  const rows = await listsOf(env, deviceId);
  const lists = await Promise.all(
    rows.map(async (r) => ({ id: r.id, kind: r.kind, name: r.name, position: r.position, ...(await secretOf(env, deviceId, r)) })),
  );
  return json({ version: dev?.lists_version ?? 0, lists });
}

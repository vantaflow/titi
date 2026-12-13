// Pages de gestion des listes (/listes…), réservées à la télé de la session ouverte par le code.
import type { Env } from "./env";
import { json } from "./http";
import { MAX_LISTS, addList, deleteList, findList, listsOf, moveList, parseListForm, secretOf, updateList } from "./lists";
import { listFormPage, listsPage } from "./pages";

const backToLists = () => new Response(null, { status: 303, headers: { Location: "/listes" } });
const notFound = () => json({ error: "not_found" }, 404);

/**
 * Traite /listes et ses sous-pages pour la télé `deviceId`.
 * Adresses : /listes, /listes/ajouter, /listes/<id>/modifier, /listes/<id>/supprimer, /listes/<id>/monter, /listes/<id>/descendre.
 */
export async function listsSiteRoute(req: Request, env: Env, deviceId: string, path: string, now: number): Promise<Response> {
  const isPost = req.method === "POST";
  if (path === "/listes") return listsPage(await listsOf(env, deviceId));
  if (path === "/listes/ajouter") return isPost ? addRoute(req, env, deviceId, now) : listFormPage({});

  const m = /^\/listes\/([0-9a-f]{16})\/(modifier|supprimer|monter|descendre)$/.exec(path);
  const row = m ? await findList(env, deviceId, m[1]) : null;
  if (!m || !row) return notFound();
  const [, id, action] = m;

  if (action === "modifier") return isPost ? editRoute(req, env, deviceId, id, now) : editFormRoute(env, deviceId, id);
  if (!isPost) return json({ error: "method_not_allowed" }, 405);
  if (action === "supprimer") await deleteList(env, deviceId, id);
  else await moveList(env, deviceId, id, action === "monter" ? -1 : 1);
  return backToLists();
}

async function addRoute(req: Request, env: Env, deviceId: string, now: number): Promise<Response> {
  const parsed = parseListForm(await req.formData());
  if ("error" in parsed) return listFormPage({ error: parsed.error, status: 400 });
  if (!(await addList(env, deviceId, parsed, now))) return listFormPage({ error: `${MAX_LISTS} listes au plus par télé.`, status: 400 });
  return backToLists();
}

async function editFormRoute(env: Env, deviceId: string, id: string): Promise<Response> {
  const row = await findList(env, deviceId, id);
  if (!row) return notFound();
  // Le mot de passe est retiré avant l'affichage : il ne quitte jamais le serveur vers un navigateur.
  const { password: _hidden, ...shown } = await secretOf(env, deviceId, row);
  return listFormPage({ id, values: { kind: row.kind, name: row.name, secret: shown } });
}

async function editRoute(req: Request, env: Env, deviceId: string, id: string, now: number): Promise<Response> {
  const row = await findList(env, deviceId, id);
  if (!row) return notFound();
  const parsed = parseListForm(await req.formData(), await secretOf(env, deviceId, row));
  if ("error" in parsed) return listFormPage({ id, error: parsed.error, status: 400 });
  await updateList(env, deviceId, id, parsed, now);
  return backToLists();
}

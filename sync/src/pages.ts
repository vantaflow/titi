// Pages HTML du site (rendu serveur, sans script). L'apparence définitive arrive avec S-06 (maquettes).
// Tout texte venant de la personne passe par esc() avant d'être placé dans la page.
import { esc, html } from "./http";
import { KIND_LABEL, KINDS, type ListKind, type ListSecret } from "./lists";

function layout(title: string, body: string): string {
  return `<!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)} – TITI</title><meta name="robots" content="noindex"></head><body><main>${body}</main></body></html>`;
}

export function codePage(opts: { error?: string; code?: string; status?: number } = {}): Response {
  const err = opts.error ? `<p class="erreur" role="alert">${esc(opts.error)}</p>` : "";
  const body = `<h1>TITI</h1>
<form method="post" action="/session">
<label for="code">Entrez le code affiché sur votre télé</label>
<input id="code" name="code" value="${esc(opts.code ?? "")}" maxlength="12" required autocomplete="one-time-code" inputmode="text" autocapitalize="characters" spellcheck="false">
${err}
<button type="submit">Continuer</button>
</form>`;
  return html(layout("Code de la télé", body), opts.status ?? 200);
}

/** Un petit formulaire avec un seul bouton (les actions qui modifient passent toujours par POST). */
const actionButton = (action: string, label: string) => `<form method="post" action="${esc(action)}"><button>${esc(label)}</button></form>`;

/** Une ligne de la page des listes : nom, type et boutons d'action. */
function listItem(l: { id: string; kind: ListKind; name: string }): string {
  const buttons = [
    actionButton(`/listes/${l.id}/monter`, "▲"),
    actionButton(`/listes/${l.id}/descendre`, "▼"),
    actionButton(`/listes/${l.id}/supprimer`, "Supprimer"),
  ].join("");
  const editLink = `<a href="/listes/${esc(l.id)}/modifier">Modifier</a>`;
  return `<li><span class="nom">${esc(l.name)}</span> <span class="type">${esc(KIND_LABEL[l.kind])}</span>\n${editLink}\n${buttons}</li>`;
}

/** Page « Listes de cette télé » : nom et type de chaque liste, jamais ses identifiants. */
export function listsPage(lists: { id: string; kind: ListKind; name: string }[]): Response {
  const items = lists.length ? `<ul>${lists.map(listItem).join("")}</ul>` : `<p>Aucune liste pour cette télé. Ajoutez-en une.</p>`;
  const body = `<h1>Listes de cette télé</h1>${items}
<p><a href="/listes/ajouter">Ajouter une liste</a></p>
<p>La télé reçoit les changements toute seule.</p>
${actionButton("/deconnexion", "Terminer")}`;
  return html(layout("Listes", body));
}

/** Valeurs affichées dans le formulaire. Le mot de passe n'y figure jamais. */
export type ListFormValues = { kind: ListKind; name: string; secret: Omit<ListSecret, "password"> };

/**
 * Formulaire d'ajout (sans `id`) ou de modification (avec `id`).
 * En modification, adresse, utilisateur, MAC et guide sont réaffichés pour corriger une faute ; le mot de passe non.
 */
export function listFormPage(opts: { id?: string; values?: ListFormValues; error?: string; status?: number }): Response {
  const v = opts.values;
  const input = (name: string, label: string, value = "", type = "text") =>
    `<label for="${name}">${label}</label><input id="${name}" name="${name}" type="${type}" value="${esc(value)}" autocomplete="off" spellcheck="false">`;
  const options = KINDS.map((k) => `<option value="${k}"${v?.kind === k ? " selected" : ""}>${KIND_LABEL[k]}</option>`).join("");
  const err = opts.error ? `<p class="erreur" role="alert">${esc(opts.error)}</p>` : "";
  const action = opts.id ? `/listes/${opts.id}/modifier` : "/listes/ajouter";
  const passwordHint = opts.id ? `<small>Laisser vide pour garder l'actuel.</small>` : "";
  const body = `<h1>${opts.id ? "Modifier la liste" : "Ajouter une liste"}</h1>
<form method="post" action="${esc(action)}">
<label for="kind">Type</label><select id="kind" name="kind">${options}</select>
${input("name", "Nom (facultatif)", v?.name)}
${input("url", "Adresse (lien M3U, serveur Xtream ou portail Stalker)", v?.secret.url, "url")}
${input("username", "Utilisateur (Xtream)", v?.secret.username)}
${input("password", "Mot de passe (Xtream)", "", "password")}${passwordHint}
${input("mac", "MAC (Stalker)", v?.secret.mac)}
${input("epgUrl", "Lien du guide TV (facultatif)", v?.secret.epgUrl, "url")}
${err}
<button type="submit">Enregistrer</button> <a href="/listes">Annuler</a>
</form>`;
  return html(layout(opts.id ? "Modifier la liste" : "Ajouter une liste", body), opts.status ?? 200);
}

// Pages HTML du site (rendu serveur, sans script). L'apparence définitive arrive avec S-06 (maquettes).
// Tout texte venant de la personne passe par esc() avant d'être placé dans la page.
import { esc, html } from "./http";
import { KIND_LABEL, KINDS, type ListKind, type ListSecret } from "./lists";

/** Apparence commune, d'après les maquettes validées : fond sombre, accent ambre, lisible sur téléphone. */
const CSS = `
:root{--fond:#0E1116;--carte:#171B22;--bord:#2A313C;--texte:#F2F4F7;--doux:#A9B1BD;--accent:#FFB000;--accent-fond:#2A2410}
*{box-sizing:border-box}
body{margin:0;background:var(--fond);color:var(--texte);font:16px/1.5 Inter,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
main{max-width:440px;margin:0 auto;padding:48px 24px 32px;display:flex;flex-direction:column;gap:24px}
.marque{display:flex;align-items:center;gap:10px;font-weight:700;letter-spacing:.04em;font-size:20px}
.logo{width:36px;height:36px;border-radius:9px;background:var(--accent);color:var(--fond);display:flex;align-items:center;justify-content:center;font-size:20px}
h1{margin:0;font-size:28px;line-height:1.2}
p{margin:0}.doux{color:var(--doux);font-size:15px}
label{font-size:14px;font-weight:600;color:#D5DAE1}
form{display:flex;flex-direction:column;gap:14px}
input,select{width:100%;height:52px;padding:0 14px;border-radius:12px;border:1px solid var(--bord);background:var(--carte);color:var(--texte);font-size:16px}
input:focus,select:focus,button:focus,a:focus{outline:2px solid var(--accent);outline-offset:2px}
input.code{height:64px;font-size:30px;letter-spacing:.3em;text-align:center;text-transform:uppercase;font-weight:700}
button,.bouton{height:52px;border:0;border-radius:14px;background:var(--accent);color:var(--fond);font-size:17px;font-weight:600;cursor:pointer;display:flex;align-items:center;justify-content:center;text-decoration:none;padding:0 16px}
.secondaire{background:transparent;border:1px solid var(--bord);color:#D5DAE1;height:44px;font-size:15px;font-weight:500}
.contour{background:transparent;border:1px solid var(--accent);color:var(--accent)}
.erreur{padding:12px 14px;border-radius:12px;background:#3A1D1D;color:#FFB4A8;font-size:14px}
.encart{padding:16px;border-radius:14px;background:var(--carte)}
ul{list-style:none;margin:0;padding:0;display:flex;flex-direction:column;gap:12px}
li{padding:16px;border-radius:16px;background:var(--carte);display:flex;flex-direction:column;gap:14px}
.ligne{display:flex;align-items:center;justify-content:space-between;gap:12px}
.nom{font-size:17px;font-weight:600;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.type{flex:none;padding:4px 10px;border-radius:999px;background:var(--accent-fond);color:#FFC94D;font-size:13px;font-weight:600}
.actions{display:flex;gap:8px}.actions form{display:contents}
.actions a,.actions button{height:44px;border-radius:12px;background:#232934;color:var(--texte);font-size:15px;font-weight:500}
.actions a{flex:1}.actions button{width:44px;padding:0}
.danger{color:#FF9A8A!important}
.vide{padding:40px 24px;border-radius:18px;border:1px dashed #333B47;text-align:center;display:flex;flex-direction:column;gap:10px}
small{font-size:13px;color:var(--doux)}
.pied{font-size:12px;color:#8A93A0;text-align:center}
`;

function layout(title: string, body: string): string {
  return `<!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)} – TITI</title><meta name="robots" content="noindex"><style>${CSS}</style></head>
<body><main><div class="marque"><span class="logo" aria-hidden="true">T</span>TITI</div>${body}</main></body></html>`;
}

export function codePage(opts: { error?: string; code?: string; status?: number } = {}): Response {
  const err = opts.error ? `<p class="erreur" role="alert">${esc(opts.error)}</p>` : "";
  const body = `<h1>Ajoutez vos listes sur votre télé</h1>
<p class="doux">Ouvrez TITI sur la télé : un code s'affiche. Tapez-le ici pour gérer les listes de cette télé.</p>
<form method="post" action="/session">
<label for="code">Entrez le code affiché sur votre télé</label>
<input id="code" class="code" name="code" value="${esc(opts.code ?? "")}" maxlength="12" required placeholder="AB2-CD3" autocomplete="one-time-code" inputmode="text" autocapitalize="characters" spellcheck="false">
${err}
<button type="submit">Continuer</button>
</form>
<div class="encart"><p><strong>Plus simple : scannez le QR code</strong></p><p class="doux">Le QR code affiché sur la télé ouvre cette page avec le code déjà rempli.</p></div>
<p class="pied">Le code sert 10 minutes, une seule fois.</p>`;
  return html(layout("Code de la télé", body), opts.status ?? 200);
}

/** Un petit formulaire avec un seul bouton (les actions qui modifient passent toujours par POST). */
const actionButton = (action: string, label: string, opts: { aria?: string; cls?: string } = {}) =>
  `<form method="post" action="${esc(action)}"><button${opts.cls ? ` class="${opts.cls}"` : ""}${opts.aria ? ` aria-label="${esc(opts.aria)}"` : ""}>${esc(label)}</button></form>`;

/** Une ligne de la page des listes : nom, type et boutons d'action. */
function listItem(l: { id: string; kind: ListKind; name: string }): string {
  const buttons = [
    actionButton(`/listes/${l.id}/monter`, "▲", { aria: "Monter" }),
    actionButton(`/listes/${l.id}/descendre`, "▼", { aria: "Descendre" }),
    actionButton(`/listes/${l.id}/supprimer`, "✕", { aria: "Supprimer", cls: "danger" }),
  ].join("");
  const editLink = `<a href="/listes/${esc(l.id)}/modifier">Modifier</a>`;
  const head = `<div class="ligne"><span class="nom">${esc(l.name)}</span><span class="type">${esc(KIND_LABEL[l.kind])}</span></div>`;
  return `<li>${head}<div class="actions">${editLink}${buttons}</div></li>`;
}

/** Page « Listes de cette télé » : nom et type de chaque liste, jamais ses identifiants. */
export function listsPage(lists: { id: string; kind: ListKind; name: string }[]): Response {
  const items = lists.length
    ? `<ul>${lists.map(listItem).join("")}</ul>`
    : `<div class="vide"><p><strong>Aucune liste pour cette télé. Ajoutez-en une.</strong></p><p class="doux">Un lien M3U, un compte Xtream ou un portail Stalker. La télé la reçoit toute seule.</p></div>`;
  const addClass = lists.length ? "bouton contour" : "bouton";
  const body = `<div class="ligne"><h1>Listes de cette télé</h1>${actionButton("/deconnexion", "Terminer", { cls: "secondaire" })}</div>
<p class="doux">La télé reçoit les changements toute seule.</p>
${items}
<a class="${addClass}" href="/listes/ajouter">+ Ajouter une liste</a>`;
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
  const passwordHint = opts.id ? `<small>Laisser vide pour garder l'actuel. Il n'est jamais réaffiché.</small>` : "";
  const body = `<a class="doux" href="/listes">‹ Listes</a>
<h1>${opts.id ? "Modifier la liste" : "Ajouter une liste"}</h1>
<form method="post" action="${esc(action)}">
<label for="kind">Type</label><select id="kind" name="kind">${options}</select>
${input("name", "Nom (facultatif)", v?.name)}
${input("url", "Adresse (lien M3U, serveur Xtream ou portail Stalker)", v?.secret.url, "url")}
${input("username", "Utilisateur (Xtream)", v?.secret.username)}
${input("password", "Mot de passe (Xtream)", "", "password")}${passwordHint}
${input("mac", "MAC (Stalker)", v?.secret.mac)}
${input("epgUrl", "Lien du guide TV (facultatif)", v?.secret.epgUrl, "url")}
${err}
<button type="submit">Enregistrer</button>
<a class="bouton secondaire" href="/listes">Annuler</a>
</form>`;
  return html(layout(opts.id ? "Modifier la liste" : "Ajouter une liste", body), opts.status ?? 200);
}

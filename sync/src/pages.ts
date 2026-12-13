// Pages HTML du site (rendu serveur). L'apparence définitive arrive avec S-06 (maquettes).
import { esc, html } from "./http";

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

export function listsPlaceholderPage(): Response {
  return html(layout("Listes", `<h1>Listes de cette télé</h1><form method="post" action="/deconnexion"><button>Terminer</button></form>`));
}

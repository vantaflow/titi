package com.titi.core.parse

/**
 * Identifiants d'une liste. Sert à ne jamais stocker une adresse de chaîne avec l'utilisateur et le mot de passe
 * en clair : `mask` les remplace par {u} et {p} avant l'enregistrement, `unmask` les remet au moment de lire le flux.
 * Seuls les segments de chemin et les valeurs de paramètres ÉGAUX à l'identifiant sont remplacés (« jeanne » reste
 * intact si l'utilisateur est « jean »).
 */
data class Credentials(val username: String, val password: String) {
    fun mask(url: String): String {
        if (username.isEmpty() && password.isEmpty()) return url
        val queryStart = url.indexOf('?')
        val path = if (queryStart >= 0) url.substring(0, queryStart) else url
        val query = if (queryStart >= 0) url.substring(queryStart + 1) else null
        val maskedPath = path.split('/').joinToString("/") { replaceExact(it) }
        val maskedQuery = query?.split('&')?.joinToString("&") { param ->
            val eq = param.indexOf('=')
            if (eq < 0) param else param.substring(0, eq + 1) + replaceExact(param.substring(eq + 1))
        }
        return if (maskedQuery == null) maskedPath else "$maskedPath?$maskedQuery"
    }

    fun unmask(url: String): String = url.replace(USER, username).replace(PASS, password)

    private fun replaceExact(part: String) = when {
        password.isNotEmpty() && part == password -> PASS
        username.isNotEmpty() && part == username -> USER
        else -> part
    }

    private companion object {
        const val USER = "{u}"
        const val PASS = "{p}"
    }
}

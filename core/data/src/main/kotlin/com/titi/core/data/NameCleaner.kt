package com.titi.core.data

/**
 * Retire des noms de chaînes les préfixes et suffixes choisis pour une liste (listes séparées par des virgules,
 * par exemple « US:, UK: » et « | HD, | FHD »), sans tenir compte des majuscules. Un nom qui deviendrait vide
 * garde son nom d'origine.
 */
class NameCleaner(prefixes: String, suffixes: String) : (String) -> String {
    private val pre = prefixes.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    private val suf = suffixes.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    override fun invoke(name: String): String {
        var n = name.trim()
        pre.firstOrNull { n.startsWith(it, ignoreCase = true) }?.let { n = n.substring(it.length).trim() }
        suf.firstOrNull { n.endsWith(it, ignoreCase = true) }?.let { n = n.substring(0, n.length - it.length).trim() }
        return n.ifEmpty { name }
    }
}

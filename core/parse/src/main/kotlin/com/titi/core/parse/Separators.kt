package com.titi.core.parse

/**
 * Beaucoup de fournisseurs glissent dans leurs listes des « chaînes » qui ne sont que des titres de rubrique,
 * par exemple « ##### 4K UHD ##### » ou « ===== FRANCE ===== ». Elles ne mènent à aucune vidéo : on les ignore.
 */
object Separators {
    private val DECORATION = Regex("^[#=*~\\-_|•▬]{3,}.*[#=*~\\-_|•▬]{3,}$|^[#=*~\\-_|•▬\\s]+$")

    fun isSeparator(name: String): Boolean = DECORATION.matches(name.trim())
}

package com.titi.core.player

/** Touches de la télécommande réglables (appui court, et appui long pour OK, Retour, Menu, Lecture). */
enum class RemoteKey(val label: String) {
    UP("Haut"), DOWN("Bas"), LEFT("Gauche"), RIGHT("Droite"), OK("OK"), OK_LONG("OK (appui long)"),
    MENU("Menu"), MENU_LONG("Menu (appui long)"), INFO("Info"), GUIDE("Guide"), CH_UP("Ch+ / Pg+"), CH_DOWN("Ch− / Pg−"),
    PLAY_PAUSE("Lecture / Pause"), PLAY_PAUSE_LONG("Lecture / Pause (appui long)"), STOP("Stop"), FF("Avance rapide (FF)"),
    RW("Retour rapide (RW)"), RECORD("Enregistrement"), RED("Rouge"), GREEN("Vert"), YELLOW("Jaune"), BLUE("Bleu"),
}

/** Ce qu'une touche peut faire dans le lecteur. */
enum class RemoteAction(val label: String) {
    NOTHING("Rien"), NEXT_CHANNEL("Chaîne suivante"), PREVIOUS_CHANNEL("Chaîne précédente"), LAST_CHANNEL("Dernière chaîne regardée"),
    CHANNEL_LIST("Liste des chaînes"), GUIDE("Guide TV"), INFO("Panneau d'infos"), TILES("Panneau et tuiles"), OPTIONS("Options du lecteur"),
    FAVORITE("Ajouter / retirer des favoris"), PLAY_PAUSE("Lecture / pause"), STOP("Arrêter la lecture"), REWIND("Reculer (replay)"),
    FORWARD("Avancer (replay)"), RESTART_PROGRAM("Redémarrer le programme"), GO_LIVE("Revenir au direct"), RECORD("Démarrer / arrêter l'enregistrement"),
    MULTIVIEW("Multi-vue"), PIP("Image dans l'image"), SEARCH("Recherche"), EXTERNAL_PLAYER("Lecteur externe"), HOME("Écran principal"),
}

/**
 * Affectation des touches. Seules les touches changées sont gardées en plus des valeurs d'origine (`DEFAULTS`) ;
 * texte « TOUCHE=ACTION;… » pour les préférences.
 */
data class RemoteMap(val custom: Map<RemoteKey, RemoteAction> = emptyMap()) {
    fun actionFor(key: RemoteKey): RemoteAction = custom[key] ?: DEFAULTS[key] ?: RemoteAction.NOTHING
    fun with(key: RemoteKey, action: RemoteAction) = RemoteMap(if (DEFAULTS[key] == action) custom - key else custom + (key to action))
    fun restored() = RemoteMap()
    fun encode(): String = custom.entries.joinToString(";") { "${it.key.name}=${it.value.name}" }

    companion object {
        val DEFAULTS: Map<RemoteKey, RemoteAction> = mapOf(
            RemoteKey.UP to RemoteAction.NEXT_CHANNEL, RemoteKey.DOWN to RemoteAction.TILES, RemoteKey.LEFT to RemoteAction.GUIDE,
            RemoteKey.RIGHT to RemoteAction.NOTHING, RemoteKey.OK to RemoteAction.CHANNEL_LIST, RemoteKey.OK_LONG to RemoteAction.OPTIONS,
            RemoteKey.MENU to RemoteAction.OPTIONS, RemoteKey.MENU_LONG to RemoteAction.HOME, RemoteKey.INFO to RemoteAction.INFO,
            RemoteKey.GUIDE to RemoteAction.GUIDE, RemoteKey.CH_UP to RemoteAction.NEXT_CHANNEL, RemoteKey.CH_DOWN to RemoteAction.PREVIOUS_CHANNEL,
            RemoteKey.PLAY_PAUSE to RemoteAction.PLAY_PAUSE, RemoteKey.PLAY_PAUSE_LONG to RemoteAction.RESTART_PROGRAM, RemoteKey.STOP to RemoteAction.STOP,
            RemoteKey.FF to RemoteAction.FORWARD, RemoteKey.RW to RemoteAction.REWIND, RemoteKey.RECORD to RemoteAction.RECORD,
            RemoteKey.RED to RemoteAction.FAVORITE, RemoteKey.GREEN to RemoteAction.LAST_CHANNEL, RemoteKey.YELLOW to RemoteAction.RESTART_PROGRAM,
            RemoteKey.BLUE to RemoteAction.MULTIVIEW,
        )

        fun decode(text: String?): RemoteMap = RemoteMap(
            text.orEmpty().split(';').mapNotNull { pair ->
                val (k, v) = pair.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                val key = RemoteKey.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val action = RemoteAction.entries.firstOrNull { it.name == v } ?: return@mapNotNull null
                key to action
            }.toMap().filter { (k, v) -> DEFAULTS[k] != v },
        )
    }
}

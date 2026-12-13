package com.titi.tv.ui.settings

/** Sauvegarde, restauration et mise à jour, fournies par l'activité. Chaque action rend un message d'une ligne. */
class GeneralSettings(
    val backup: suspend () -> String = { "" },
    val backups: () -> List<String> = { emptyList() },
    val restore: suspend (String) -> String = { "" },
    val checkUpdate: suspend () -> String = { "" },
)

/** Bibliothèques libres utilisées par TITI (écran À propos). */
internal const val LICENCES =
    "AndroidX, Jetpack Compose, Media3 ExoPlayer, Room, OkHttp, Coil, kotlinx (Apache 2.0) · ZXing (Apache 2.0) · smbj (Apache 2.0) · BouncyCastle (MIT)"

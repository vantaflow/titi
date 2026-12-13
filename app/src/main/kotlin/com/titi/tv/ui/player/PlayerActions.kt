package com.titi.tv.ui.player

import com.titi.core.data.ChannelEntity
import com.titi.core.player.AspectMode
import com.titi.core.player.PlayerSettings

/**
 * Ce que le plein écran peut demander à l'hôte (MainActivity), au-delà du zapping :
 * replay, format d'image, minuterie, lecteur externe, favoris. Les valeurs par défaut ne font rien (tests, aperçus).
 */
class PlayerActions(
    /** Instant de départ du replay en cours (ms), ou null en direct. */
    val replayStart: Long? = null,
    /** Instant regardé en ce moment (ms) : maintenant en direct, plus tôt en replay. */
    val watchedAt: () -> Long = { System.currentTimeMillis() },
    /** La chaîne permet-elle de revoir un programme commencé à cet instant ? */
    val canReplay: (ChannelEntity, Long) -> Boolean = { _, _ -> false },
    /** Lance le replay de la chaîne à partir d'un instant. */
    val replay: (ChannelEntity, Long) -> Unit = { _, _ -> },
    /** Recule (négatif) ou avance dans le temps ; rattrape le direct au bout. */
    val seekBy: (Long) -> Unit = {},
    /** Revient au direct. */
    val goLive: () -> Unit = {},
    val settings: PlayerSettings = PlayerSettings(),
    val aspectOf: (ChannelEntity) -> AspectMode = { AspectMode.NORMAL },
    /** Format d'image pour une chaîne, ou pour toutes (`channel` null). */
    val setAspect: (ChannelEntity?, AspectMode) -> Unit = { _, _ -> },
    /** Minuterie de sommeil en minutes (0 = arrêt) et minutes restantes (null = arrêtée). */
    val sleepIn: (Int) -> Unit = {},
    val sleepLeft: () -> Int? = { null },
    /** Ouvre le flux en cours dans un autre lecteur installé. */
    val openExternal: () -> Unit = {},
    val isFavorite: (ChannelEntity) -> Boolean = { false },
    val toggleFavorite: (ChannelEntity) -> Unit = {},
    /** Enregistre la chaîne : 1 h, ou jusqu'à la fin du programme (`programEnd`). */
    val recordNow: (ChannelEntity, programEnd: Long?, title: String) -> Unit = { _, _, _ -> },
    val isRecording: (ChannelEntity) -> Boolean = { false },
    val stopRecording: (ChannelEntity) -> Unit = {},
    /** Ouvre la multi-vue avec la chaîne en cours. */
    val openMultiview: () -> Unit = {},
    /** Passe en image dans l'image (la vidéo continue en petit). */
    val pictureInPicture: () -> Unit = {},
    /** Affectation des touches (Réglages › Télécommande). */
    val remote: com.titi.core.player.RemoteMap = com.titi.core.player.RemoteMap(),
    /** Revient à la chaîne regardée juste avant. */
    val lastChannel: () -> Unit = {},
    val openSearch: () -> Unit = {},
    /** Ordre et boutons cachés du panneau d'options (Réglages › Télécommande). */
    val panelOrder: List<String> = emptyList(),
    val panelHidden: Set<String> = emptySet(),
)

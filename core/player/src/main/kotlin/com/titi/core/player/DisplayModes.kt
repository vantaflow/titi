package com.titi.core.player

import kotlin.math.abs
import kotlin.math.roundToInt

/** Un mode d'affichage de l'écran (copie simple de android.view.Display.Mode, pour les tests). */
data class ScreenMode(val id: Int, val width: Int, val height: Int, val refreshRate: Float)

/**
 * Fréquence d'images automatique (AFR) : choisit le mode d'écran dont la fréquence est un multiple entier de celle
 * de la vidéo (25 i/s → 50 Hz, 23,976 → 24 Hz). `switchResolution` permet aussi de changer de résolution pour coller
 * à la hauteur de la vidéo ; `only5060` limite aux vidéos à 25, 30, 50 ou 60 i/s. Rend null s'il n'y a rien à changer.
 */
object DisplayModes {
    fun best(modes: List<ScreenMode>, current: ScreenMode, videoFps: Float, videoHeight: Int, switchResolution: Boolean, only5060: Boolean): ScreenMode? {
        if (videoFps <= 1f) return null
        if (only5060 && listOf(25f, 30f, 50f, 60f).none { abs(it - videoFps) < 0.6f }) return null
        val height = if (switchResolution) modes.map { it.height }.filter { it >= videoHeight }.minOrNull() ?: current.height else current.height
        val candidates = modes.filter { it.height == height && matches(it.refreshRate, videoFps) }
        val chosen = candidates.minByOrNull { it.refreshRate } ?: return null
        return chosen.takeIf { it.id != current.id }
    }

    /** Vrai si la fréquence de l'écran est un multiple entier (à 1 % près) de celle de la vidéo. */
    private fun matches(rate: Float, fps: Float): Boolean {
        val ratio = rate / fps
        return ratio.roundToInt() >= 1 && abs(ratio - ratio.roundToInt()) < 0.01f * ratio.roundToInt()
    }
}

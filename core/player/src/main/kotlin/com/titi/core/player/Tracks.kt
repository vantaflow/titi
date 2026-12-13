package com.titi.core.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride

/** Une piste proposée dans le panneau : son nom, si elle est choisie, et de quoi la sélectionner. */
data class TrackOption(val label: String, val selected: Boolean, internal val group: Int, internal val track: Int)

/** Pistes audio, vidéo et sous-titres du flux en cours, et leur sélection (Media3). */
object Tracks {
    fun options(player: Player, type: Int): List<TrackOption> {
        val out = mutableListOf<TrackOption>()
        player.currentTracks.groups.forEachIndexed { g, group ->
            if (group.type != type) return@forEachIndexed
            for (t in 0 until group.length) {
                if (!group.isTrackSupported(t)) continue
                val f = group.getTrackFormat(t)
                val label = when (type) {
                    C.TRACK_TYPE_AUDIO -> TrackLabels.audio(f.language, f.channelCount, f.label, out.size)
                    C.TRACK_TYPE_TEXT -> TrackLabels.subtitle(f.language, f.label, out.size)
                    else -> TrackLabels.video(f.height, out.size)
                }
                out += TrackOption(label, group.isTrackSelected(t), g, t)
            }
        }
        return out
    }

    fun select(player: Player, type: Int, option: TrackOption) {
        val group = player.currentTracks.groups.getOrNull(option.group) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.track))
            .build()
    }

    /** Coupe (ou rétablit) les sous-titres. */
    fun setSubtitlesOff(player: Player, off: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, off).build()
    }
}

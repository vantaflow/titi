package com.titi.core.player

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

/**
 * Fabrique les pièces d'ExoPlayer selon les réglages du lecteur :
 * - décodeur logiciel : les décodeurs logiciels d'Android passent en premier (vidéo et / ou audio) ;
 * - passthrough : le son AC3 / DTS est envoyé tel quel à l'ampli ; sans lui, Android le décode en PCM ;
 * - tunnel : la vidéo et le son passent directement au matériel (certaines box en ont besoin) ;
 * - piste surround préférée : AC3 / E-AC3 choisies d'abord quand le flux en propose.
 */
object PlayerFactory {
    fun renderers(context: Context, s: PlayerSettings): DefaultRenderersFactory =
        object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink {
                if (s.passthrough) return super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)!!
                @Suppress("DEPRECATION")
                return DefaultAudioSink.Builder(context)
                    .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                    .setEnableFloatOutput(enableFloatOutput)
                    .build()
            }
        }.apply {
            setEnableDecoderFallback(true)
            setMediaCodecSelector(selector(s))
        }

    fun trackSelector(context: Context, s: PlayerSettings): DefaultTrackSelector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setTunnelingEnabled(s.tunneling)
                .apply { if (s.preferSurround) setPreferredAudioMimeTypes(MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_AC3, MimeTypes.AUDIO_DTS) },
                // Sous-titres pour toutes les chaînes : choisis d'office dans la langue du système, s'il y en a.
                .apply { if (s.subtitlesAll) setPreferredTextLanguage(java.util.Locale.getDefault().language).setSelectUndeterminedTextLanguage(true) },
        )
    }

    /** Décodeurs logiciels d'abord pour les types demandés, matériels sinon. */
    private fun selector(s: PlayerSettings) = MediaCodecSelector { mime, secure, tunneling ->
        val all = MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
        val software = (MimeTypes.isVideo(mime) && s.softwareVideo) || (MimeTypes.isAudio(mime) && s.softwareAudio)
        if (software) all.sortedByDescending { it.softwareOnly } else all
    }
}

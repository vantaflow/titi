package com.titi.core.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.OutputStream
import kotlin.coroutines.coroutineContext

/**
 * Enregistre un flux dans un fichier, sans le réencoder :
 * - flux continu (MPEG-TS) : les octets sont copiés tels quels ;
 * - flux HLS (.m3u8) : la liste des segments est relue régulièrement et chaque nouveau segment est ajouté au bout.
 * S'arrête à `until` (heure de fin, horloge `clock`), à la fin du flux, ou quand la coroutine est annulée.
 * Rend le nombre d'octets écrits.
 */
class StreamRecorder(private val http: OkHttpClient) {
    suspend fun record(url: String, out: OutputStream, until: Long, clock: () -> Long = System::currentTimeMillis): Long = withContext(Dispatchers.IO) {
        if (url.substringBefore('?').endsWith(".m3u8")) recordHls(url, out, until, clock) else copy(url, out, until, clock)
    }

    private suspend fun copy(url: String, out: OutputStream, until: Long, clock: () -> Long): Long {
        var written = 0L
        val call = http.newCall(Request.Builder().url(url).build())
        // Annuler l'enregistrement coupe la connexion (sinon une lecture bloquée attendrait jusqu'au délai réseau).
        val stop = coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { if (it != null) call.cancel() }
        call.execute().use { response ->
            check(response.isSuccessful) { "le serveur a répondu ${response.code}" }
            val input = response.body.byteStream()
            val buffer = ByteArray(64 * 1024)
            while (clock() < until) {
                coroutineContext.ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                written += n
            }
        }
        stop?.dispose()
        out.flush()
        return written
    }

    private suspend fun recordHls(url: String, out: OutputStream, until: Long, clock: () -> Long): Long {
        val seen = HashSet<String>()
        var written = 0L
        var playlistUrl = url
        while (clock() < until) {
            coroutineContext.ensureActive()
            val text = get(playlistUrl).decodeToString()
            val lines = text.lines().map { it.trim() }
            // Liste principale (plusieurs qualités) : on suit la première variante.
            lines.firstOrNull { !it.startsWith("#") && it.isNotEmpty() && it.substringBefore('?').endsWith(".m3u8") }?.let {
                playlistUrl = resolve(playlistUrl, it); continue
            }
            val segments = lines.filter { it.isNotEmpty() && !it.startsWith("#") }
            // Segments repérés par leur numéro de séquence (l'adresse peut changer d'un rechargement à l'autre).
            val firstSequence = lines.firstOrNull { it.startsWith("#EXT-X-MEDIA-SEQUENCE:") }?.substringAfter(':')?.trim()?.toLongOrNull()
            segments.forEachIndexed { i, s ->
                if (clock() >= until) return@forEachIndexed
                val key = firstSequence?.let { (it + i).toString() } ?: resolve(playlistUrl, s)
                if (seen.add(key)) {
                    // Un segment qui ne vient pas est sauté : le reste de l'enregistrement continue.
                    runCatching { get(resolve(playlistUrl, s)) }.onSuccess { bytes -> out.write(bytes); written += bytes.size }
                }
            }
            out.flush()
            if (lines.any { it.startsWith("#EXT-X-ENDLIST") }) break
            val target = lines.firstOrNull { it.startsWith("#EXT-X-TARGETDURATION:") }?.substringAfter(':')?.toLongOrNull() ?: 4
            delay(target * 1_000 / 2)
        }
        return written
    }

    private fun get(url: String): ByteArray = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
        check(r.isSuccessful) { "le serveur a répondu ${r.code}" }
        r.body.bytes()
    }

    private fun resolve(base: String, ref: String): String = base.toHttpUrl().resolve(ref)?.toString() ?: ref
}

package com.titi.tv.app

import com.titi.core.data.ChannelEntity
import com.titi.core.data.PlaylistEntity
import com.titi.core.parse.Credentials
import com.titi.tv.cloud.SecretBox
import org.json.JSONObject

/**
 * Reconstitue l'adresse complète d'une chaîne au moment de la lire : les identifiants de sa liste sont déchiffrés
 * (Keystore) et remis à la place de {u} et {p}. Ils ne restent qu'en mémoire.
 */
class StreamUrls(private val box: SecretBox) {
    private val cache = HashMap<String, Credentials>()

    fun urlOf(channel: ChannelEntity, playlist: PlaylistEntity): String =
        credentialsOf(playlist).unmask(channel.urlTemplate)

    /** Adresse complète d'un modèle d'adresse ({u}/{p}) de la liste : film, épisode… */
    fun urlOf(template: String, playlist: PlaylistEntity): String = credentialsOf(playlist).unmask(template)

    private val stalker = HashMap<String, com.titi.core.parse.StalkerClient>()

    /**
     * Adresse prête à lire : celle de `urlOf`, sauf pour une chaîne de portail Stalker (« stalker:<cmd> ») dont le
     * lien, souvent temporaire, est demandé au portail à ce moment-là (réseau : hors du fil principal).
     */
    suspend fun playable(channel: ChannelEntity, playlist: PlaylistEntity, http: okhttp3.OkHttpClient): String {
        val url = urlOf(channel, playlist)
        if (!url.startsWith(com.titi.core.data.Importer.STALKER_PREFIX)) return url
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val client = synchronized(stalker) {
                stalker.getOrPut(playlist.id) {
                    val secret = JSONObject(String(box.open(playlist.sealedSecret)))
                    com.titi.core.parse.StalkerClient(secret.optString("url"), secret.optString("mac"), http)
                }
            }
            client.createLink(url.removePrefix(com.titi.core.data.Importer.STALKER_PREFIX))
        }
    }

    /** Identifiants de la liste, en mémoire seulement (pour interroger le fournisseur : fiches, épisodes). */
    fun credentials(playlist: PlaylistEntity): Credentials = credentialsOf(playlist)

    private fun credentialsOf(playlist: PlaylistEntity): Credentials = cache.getOrPut(playlist.id) {
        val secret = JSONObject(String(box.open(playlist.sealedSecret)))
        if (playlist.kind == "XTREAM") Credentials(secret.optString("username"), secret.optString("password"))
        else ListsLoader.credentialsInUrl(secret.optString("url"))
    }
}

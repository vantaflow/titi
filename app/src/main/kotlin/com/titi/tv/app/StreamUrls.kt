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

    private fun credentialsOf(playlist: PlaylistEntity): Credentials = cache.getOrPut(playlist.id) {
        val secret = JSONObject(String(box.open(playlist.sealedSecret)))
        if (playlist.kind == "XTREAM") Credentials(secret.optString("username"), secret.optString("password"))
        else ListsLoader.credentialsInUrl(secret.optString("url"))
    }
}

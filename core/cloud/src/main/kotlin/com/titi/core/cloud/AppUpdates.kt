package com.titi.core.cloud

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/** Dernière version de TITI annoncée par le site (/v1/app/latest). */
@Serializable
data class AppRelease(val versionCode: Int, val versionName: String, val url: String, val sha256: String)

/**
 * Mises à jour de TITI : demande la dernière version au site, télécharge l'APK et vérifie son empreinte SHA-256
 * avant toute installation (un fichier abîmé ou modifié est refusé et effacé). Appels bloquants (Dispatchers.IO).
 */
class AppUpdates(private val baseUrl: String, private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    fun latest(): AppRelease = http.newCall(Request.Builder().url("$baseUrl/v1/app/latest").build()).execute().use {
        check(it.isSuccessful) { "site : ${it.code}" }
        json.decodeFromString(it.body.string())
    }

    /** La dernière version si elle est plus récente que `currentCode`, sinon null. */
    fun newerThan(currentCode: Int): AppRelease? = latest().takeIf { it.versionCode > currentCode }

    /** Télécharge l'APK dans `out` ; rend vrai seulement si son empreinte est la bonne. */
    fun download(release: AppRelease, out: File): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        http.newCall(Request.Builder().url(release.url).build()).execute().use { r ->
            check(r.isSuccessful) { "téléchargement : ${r.code}" }
            out.outputStream().use { o ->
                val input = r.body.byteStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                    o.write(buffer, 0, n)
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(release.sha256, ignoreCase = true)) { out.delete(); return false }
        return true
    }
}

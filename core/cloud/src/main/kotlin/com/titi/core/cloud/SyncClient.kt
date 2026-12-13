package com.titi.core.cloud

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** Ce dont le premier lancement a besoin auprès du site (remplacé par un faux dans les tests). */
interface PairingApi {
    fun register(): Device
    fun newCode(device: Device): TvCode
    fun codeStatus(device: Device, code: String): CodeStatus
}

/**
 * Client du site titi.ipitivi.com. Appels bloquants : à lancer hors du fil principal (Dispatchers.IO).
 * Chaque appel authentifié envoie « Authorization: Device <id>.<clé> ».
 */
class SyncClient(private val baseUrl: String, private val http: OkHttpClient) : PairingApi {
    // ignoreUnknownKeys : un champ ajouté plus tard par le site ne doit pas casser les anciennes versions de l'appli.
    private val json = Json { ignoreUnknownKeys = true }

    override fun register(): Device {
        val r = json.decodeFromString<Registered>(call(post("/v1/devices")))
        return Device(r.deviceId, r.deviceKey)
    }

    override fun newCode(device: Device): TvCode = json.decodeFromString(call(post("/v1/code", device)))

    override fun codeStatus(device: Device, code: String): CodeStatus =
        json.decodeFromString(call(get("/v1/code/status?code=$code", device)))

    fun lists(device: Device): RemoteLists = json.decodeFromString(call(get("/v1/lists", device)))

    @kotlinx.serialization.Serializable
    private data class Registered(val deviceId: String, val deviceKey: String)

    private fun get(path: String, device: Device) = request(path, device).get().build()

    private fun post(path: String, device: Device? = null) = request(path, device).post(ByteArray(0).toRequestBody()).build()

    private fun request(path: String, device: Device?) = Request.Builder().url(baseUrl + path).apply {
        if (device != null) header("Authorization", "Device ${device.id}.${device.key}")
    }

    /** Exécute la requête et rend le corps ; traduit les erreurs en SyncException. */
    private fun call(request: Request): String {
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw SyncException.Offline()
        }
        response.use {
            if (it.code == 401) throw SyncException.Unauthorized()
            if (!it.isSuccessful) throw SyncException.Server(it.code)
            return it.body.string()
        }
    }
}

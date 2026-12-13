package com.titi.tv.cloud

import android.content.SharedPreferences
import android.util.Base64
import com.titi.core.cloud.Device
import com.titi.core.cloud.DeviceStore

/** Chiffre et déchiffre de petites valeurs. Sur Android : clé du Keystore (KeystoreSecretBox). */
interface SecretBox {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
}

/**
 * Garde l'identité de la télé (identifiant + clé du site) dans les préférences, chiffrée par `box`.
 * Si la valeur ne se déchiffre plus (appli restaurée sur une autre box, clé du Keystore perdue), `load()` rend null :
 * la télé se réenregistre simplement auprès du site.
 */
class EncryptedDeviceStore(private val prefs: SharedPreferences, private val box: SecretBox) : DeviceStore {
    override fun load(): Device? = try {
        prefs.getString(KEY, null)?.let { stored ->
            val (id, key) = String(box.open(Base64.decode(stored, Base64.NO_WRAP)), Charsets.UTF_8).split('\n', limit = 2)
            Device(id, key)
        }
    } catch (e: Exception) {
        null
    }

    override fun save(device: Device) {
        val sealed = box.seal("${device.id}\n${device.key}".toByteArray(Charsets.UTF_8))
        prefs.edit().putString(KEY, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    private companion object {
        const val KEY = "device"
    }
}

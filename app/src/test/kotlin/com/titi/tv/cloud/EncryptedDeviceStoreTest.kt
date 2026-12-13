package com.titi.tv.cloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.cloud.Device
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Faux coffre pour les tests : inverse les octets (le vrai utilise une clé du Keystore Android). */
private class ReversingBox : SecretBox {
    override fun seal(plain: ByteArray) = plain.reversedArray()
    override fun open(sealed: ByteArray) = sealed.reversedArray()
}

@RunWith(AndroidJUnit4::class)
class EncryptedDeviceStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("test-device", Context.MODE_PRIVATE)

    @Test fun `rien d'enregistré au départ`() {
        assertNull(EncryptedDeviceStore(prefs, ReversingBox()).load())
    }

    @Test fun `l'identité revient après enregistrement, et la clé n'est jamais stockée en clair`() {
        val device = Device("0123456789abcdef", "cle-secrete-de-la-tele")
        EncryptedDeviceStore(prefs, ReversingBox()).save(device)
        assertEquals(device, EncryptedDeviceStore(prefs, ReversingBox()).load())
        assertFalse(prefs.all.values.joinToString().contains("cle-secrete-de-la-tele"))
    }

    @Test fun `une valeur illisible est ignorée (la télé se réenregistre)`() {
        prefs.edit().putString("device", "pas-du-base64-%%%").commit()
        assertNull(EncryptedDeviceStore(prefs, ReversingBox()).load())
    }
}

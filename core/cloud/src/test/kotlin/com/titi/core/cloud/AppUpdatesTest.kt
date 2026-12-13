package com.titi.core.cloud

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

class AppUpdatesTest {
    private val server = MockWebServer()
    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun `une version plus récente est proposée`() {
        server.enqueue(MockResponse.Builder().body("""{"versionCode":601,"versionName":"0.6.1","url":"https://x/titi.apk","sha256":"ab"}""").build())
        val u = AppUpdates(server.url("").toString().trimEnd('/'), OkHttpClient())
        assertEquals("0.6.1", u.newerThan(600)?.versionName)
    }

    @Test fun `la même version n'est pas proposée`() {
        server.enqueue(MockResponse.Builder().body("""{"versionCode":600,"versionName":"0.6.0","url":"u","sha256":"ab"}""").build())
        assertNull(AppUpdates(server.url("").toString().trimEnd('/'), OkHttpClient()).newerThan(600))
    }

    @Test fun `un fichier téléchargé intact est accepté`() {
        val apk = "contenu de l'apk".toByteArray()
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(apk)).build())
        val out = java.io.File.createTempFile("titi", ".apk")
        val ok = AppUpdates("http://inutile", OkHttpClient()).download(AppRelease(1, "1", server.url("/titi.apk").toString(), sha(apk)), out)
        assertTrue(ok)
    }

    @Test fun `un fichier corrompu est refusé et effacé`() {
        server.enqueue(MockResponse.Builder().body("abîmé").build())
        val out = java.io.File.createTempFile("titi", ".apk")
        val ok = AppUpdates("http://inutile", OkHttpClient()).download(AppRelease(1, "1", server.url("/titi.apk").toString(), sha("autre".toByteArray())), out)
        assertFalse(ok)
        assertFalse(out.exists())
    }
}

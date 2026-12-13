package com.titi.core.parse

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StalkerClientTest {
    private val server = MockWebServer()
    private val seen = mutableListOf<RecordedRequest>()

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                val url = request.url
                val body = when (url.queryParameter("action")) {
                    "handshake" -> """{"js":{"token":"JETON"}}"""
                    "get_profile" -> """{"js":{"id":1}}"""
                    "get_genres" -> """{"js":[{"id":"*","title":"Tous"},{"id":"5","title":"Sport"}]}"""
                    "get_all_channels" -> """{"js":{"data":[{"id":"9","name":"Canal Sport","number":"12","cmd":"ffrt http://localhost/ch/9","logo":"http://l/9.png","tv_genre_id":"5","tv_archive":"1","tv_archive_duration":"72"}]}}"""
                    "create_link" -> """{"js":{"cmd":"ffmpeg http://flux.example/9.ts?token=abc"}}"""
                    else -> "{}"
                }
                return MockResponse.Builder().body(body).build()
            }
        }
        server.start()
    }

    @After fun stop() = server.close()

    private fun client() = StalkerClient(server.url("/c/").toString(), "00:1A:79:12:34:56", OkHttpClient())

    @Test fun `les chaînes arrivent avec leur genre, leur numéro et leur archive`() {
        val channels = client().channels()
        assertEquals(1, channels.size)
        val c = channels.first()
        assertEquals("Canal Sport", c.name)
        assertEquals("Sport", c.genre)
        assertEquals(12, c.number)
        assertEquals(3, c.archiveDays)
    }

    @Test fun `la lecture obtient le lien du flux sans le préfixe du lecteur`() {
        assertEquals("http://flux.example/9.ts?token=abc", client().createLink("ffrt http://localhost/ch/9"))
    }

    @Test fun `chaque appel envoie la MAC et le jeton`() {
        client().channels()
        val last = seen.last()
        assertTrue(last.headers["Cookie"].orEmpty().contains("mac=00:1A:79:12:34:56"))
        assertEquals("Bearer JETON", last.headers["Authorization"])
    }
}

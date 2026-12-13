package com.titi.core.player

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream

class StreamRecorderTest {
    private val server = MockWebServer()

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    @Test fun `un flux TS est copié tel quel jusqu'à sa fin`() = runTest {
        server.enqueue(MockResponse.Builder().body("ABCDEFGH").build())
        val out = ByteArrayOutputStream()
        val written = StreamRecorder(OkHttpClient()).record(server.url("/live/1.ts").toString(), out, until = Long.MAX_VALUE, clock = { 0 })
        assertEquals("ABCDEFGH", out.toString())
        assertEquals(8L, written)
    }

    @Test fun `un flux HLS est enregistré segment par segment`() = runTest {
        server.enqueue(MockResponse.Builder().body("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXTINF:2,\nseg1.ts\n#EXTINF:2,\nseg2.ts\n#EXT-X-ENDLIST\n").build())
        server.enqueue(MockResponse.Builder().body("AAA").build())
        server.enqueue(MockResponse.Builder().body("BBB").build())
        val out = ByteArrayOutputStream()
        StreamRecorder(OkHttpClient()).record(server.url("/live/index.m3u8").toString(), out, until = Long.MAX_VALUE, clock = { 0 })
        assertEquals("AAABBB", out.toString())
    }

    @Test fun `l'enregistrement s'arrête à l'heure de fin`() = runTest {
        server.enqueue(MockResponse.Builder().body("X".repeat(100_000)).build())
        val out = ByteArrayOutputStream()
        var t = 0L
        // Chaque lecture fait avancer l'horloge : la fin est atteinte après le premier bloc.
        StreamRecorder(OkHttpClient()).record(server.url("/live/1.ts").toString(), out, until = 1, clock = { t++ })
        assertEquals(true, out.size() in 1 until 100_000)
    }
}

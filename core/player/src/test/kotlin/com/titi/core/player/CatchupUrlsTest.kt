package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class CatchupUrlsTest {
    private val start = Instant.parse("2026-12-13T20:00:00Z").toEpochMilli()
    private val end = Instant.parse("2026-12-13T21:30:00Z").toEpochMilli()
    private val now = Instant.parse("2026-12-13T22:00:00Z").toEpochMilli()

    private fun url(mode: String?, live: String, source: String? = null) =
        CatchupUrls.build(CatchupRequest(mode, live, source, start, end, now))

    @Test fun `Xtream - adresse timeshift avec durée en minutes et heure de début`() {
        assertEquals(
            "http://h:8080/timeshift/jean/pw/90/2026-12-13:20-00/42.ts",
            url("xc", "http://h:8080/live/jean/pw/42.ts"),
        )
    }

    @Test fun `default - modèle de la liste avec ses marqueurs`() {
        assertEquals(
            "http://h/replay/42?start=1797192000&end=1797197400&dur=5400&d=20261213-200000",
            url("default", "http://h/live/42.ts", "http://h/replay/42?start={utc}&end={utcend}&dur={duration}&d={Y}{m}{d}-{H}{M}{S}"),
        )
        assertEquals("http://h/r?t=1797192000", url("default", "http://h/live/42.ts", "http://h/r?t=\${start}"))
    }

    @Test fun `append - le modèle est ajouté à l'adresse du direct`() {
        assertEquals("http://h/live/42.ts?utc=1797192000&lutc=1797199200", url("append", "http://h/live/42.ts", "?utc={utc}&lutc={lutc}"))
    }

    @Test fun `shift - paramètres utc et lutc ajoutés`() {
        assertEquals("http://h/live/42.ts?utc=1797192000&lutc=1797199200", url("shift", "http://h/live/42.ts"))
        assertEquals("http://h/live/42.ts?a=1&utc=1797192000&lutc=1797199200", url("shift", "http://h/live/42.ts?a=1"))
    }

    @Test fun `flussonic - HLS et MPEG-TS`() {
        assertEquals("http://h/ch/index-1797192000-5400.m3u8", url("flussonic", "http://h/ch/index.m3u8"))
        assertEquals("http://h/ch/timeshift_abs-1797192000.ts", url("flussonic", "http://h/ch/mpegts"))
    }

    @Test fun `sans mode de replay, ou mode inconnu, pas d'adresse`() {
        assertNull(url(null, "http://h/live/42.ts"))
        assertNull(url("inconnu", "http://h/live/42.ts"))
        assertNull(url("xc", "http://h/pas-xtream/42.ts"))
    }
}

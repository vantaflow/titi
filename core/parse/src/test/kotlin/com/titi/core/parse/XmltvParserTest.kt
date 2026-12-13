package com.titi.core.parse

import com.titi.core.testing.FakeCatalog
import com.titi.core.testing.FakeProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.OffsetDateTime

class XmltvParserTest {
    private fun parse(xml: String): Pair<List<XmltvChannel>, List<XmltvProgram>> {
        val channels = mutableListOf<XmltvChannel>()
        val programs = mutableListOf<XmltvProgram>()
        XmltvParser.parse(xml.byteInputStream(), onChannel = { channels += it }, onProgram = { programs += it })
        return channels to programs
    }

    private fun millis(iso: String) = OffsetDateTime.parse(iso).toInstant().toEpochMilli()

    @Test fun `chaînes et programmes avec leurs heures, titres et descriptions`() {
        val (channels, programs) = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <tv><channel id="un.fr"><display-name>Un</display-name><icon src="http://l/1.png"/></channel>
            <programme start="20261213200000 +0100" stop="20261213213000 +0100" channel="un.fr">
              <title lang="fr">Journal &amp; météo</title><desc>Les infos.</desc><category>Info</category>
            </programme></tv>""",
        )
        assertEquals(XmltvChannel("un.fr", "Un", "http://l/1.png"), channels.single())
        val p = programs.single()
        assertEquals("un.fr", p.channelId)
        assertEquals(millis("2026-12-13T20:00:00+01:00"), p.start)
        assertEquals(millis("2026-12-13T21:30:00+01:00"), p.stop)
        assertEquals("Journal & météo", p.title)
        assertEquals("Les infos.", p.description)
    }

    @Test fun `heure sans fuseau lue en UTC, description absente, programme sans fin ignoré`() {
        val (_, programs) = parse(
            """<tv><programme start="20261213100000" stop="20261213110000" channel="a"><title>A</title></programme>
            <programme start="20261213110000" channel="a"><title>Sans fin</title></programme></tv>""",
        )
        assertEquals(1, programs.size)
        assertEquals(millis("2026-12-13T10:00:00Z"), programs[0].start)
        assertNull(programs[0].description)
    }

    @Test fun `guide du faux fournisseur - 50 chaînes, 24 programmes chacune`() {
        FakeProvider(FakeCatalog(channels = 50)).use { p ->
            p.start()
            val body = OkHttpClient().newCall(Request.Builder().url(p.url("/xmltv.php?username=user&password=pass")).build()).execute().body
            var channels = 0
            var programs = 0
            XmltvParser.parse(body.byteStream(), onChannel = { channels++ }, onProgram = { programs++ })
            assertEquals(50, channels)
            assertEquals(50 * 24, programs)
        }
    }
}

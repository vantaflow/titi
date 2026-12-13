package com.titi.core.parse

import com.titi.core.testing.FakeCatalog
import com.titi.core.testing.FakeProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test

class M3uParserTest {
    private fun parse(text: String): List<M3uEntry> = buildList { M3uParser.parse(Buffer().writeUtf8(text)) { add(it) } }

    @Test fun `lit les attributs, le nom et l'adresse`() {
        val e = parse(
            "#EXTM3U\n#EXTINF:-1 tvg-id=\"tf1.fr\" tvg-name=\"TF 1\" tvg-logo=\"http://l/1.png\" group-title=\"Généraliste\" catchup=\"xc\" catchup-days=\"7\",Chaîne Un\nhttp://s/1.ts\n",
        ).single()
        assertEquals("Chaîne Un", e.name)
        assertEquals("http://s/1.ts", e.url)
        assertEquals("tf1.fr", e.tvgId)
        assertEquals("http://l/1.png", e.logo)
        assertEquals("Généraliste", e.group)
        assertEquals("xc", e.attributes["catchup"])
        assertEquals("7", e.attributes["catchup-days"])
    }

    @Test fun `virgule dans le nom, BOM, fins de ligne Windows, lignes vides et commentaires`() {
        val entries = parse("﻿#EXTM3U\r\n\r\n#EXTINF:-1 group-title=\"A, B\",Info, la chaîne\r\n#EXTVLCOPT:http-user-agent=x\r\nhttp://s/2.ts\r\n")
        assertEquals(1, entries.size)
        assertEquals("Info, la chaîne", entries[0].name)
        assertEquals("A, B", entries[0].group)
        assertEquals("http://s/2.ts", entries[0].url)
    }

    @Test fun `#EXTGRP donne le groupe quand group-title manque`() {
        assertEquals("Sport", parse("#EXTM3U\n#EXTINF:-1,X\n#EXTGRP:Sport\nhttp://s/3.ts\n").single().group)
    }

    @Test fun `sans nom, le nom vient de tvg-name ; une adresse sans EXTINF est gardée`() {
        val entries = parse("#EXTM3U\n#EXTINF:-1 tvg-name=\"Nom TVG\",\nhttp://s/4.ts\nhttp://s/5.ts\n")
        assertEquals(listOf("Nom TVG", "http://s/5.ts"), entries.map { it.name })
    }

    @Test fun `liste vide ou sans en-tête`() {
        assertEquals(0, parse("").size)
        assertEquals(1, parse("#EXTINF:-1,Sans en-tête\nhttp://s/6.ts\n").size)
    }

    @Test fun `10 000 chaînes du faux fournisseur, lues une par une`() {
        FakeProvider(FakeCatalog(channels = 10_000, groups = 40)).use { p ->
            p.start()
            val body = OkHttpClient().newCall(Request.Builder().url(p.url("/get.php?username=user&password=pass&type=m3u_plus")).build()).execute().body
            var count = 0
            M3uParser.parse(body.source()) { count++ }
            assertEquals(10_000, count)
        }
    }
}

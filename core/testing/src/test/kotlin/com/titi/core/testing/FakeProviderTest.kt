package com.titi.core.testing

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeProviderTest {
    private val catalog = FakeCatalog(channels = 50, groups = 5, movies = 10, series = 3)
    private lateinit var provider: FakeProvider
    private val http = OkHttpClient()

    @Before fun start() { provider = FakeProvider(catalog).also { it.start() } }
    @After fun stop() = provider.close()

    private fun get(path: String, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        val req = Request.Builder().url(provider.url(path)).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        http.newCall(req).execute().use { return it.code to it.body.string() }
    }

    @Test fun `le catalogue est le même pour une même graine`() {
        assertEquals(FakeCatalog(channels = 50, groups = 5).channels, FakeCatalog(channels = 50, groups = 5).channels)
        assertEquals(50, catalog.channels.size)
        assertEquals(5, catalog.channels.map { it.group }.distinct().size)
    }

    @Test fun `M3U complète avec groupes, logos, tvg-id et replay`() {
        val (code, body) = get("/get.php?username=user&password=pass&type=m3u_plus")
        assertEquals(200, code)
        assertTrue(body.startsWith("#EXTM3U"))
        val entries = body.lines().filter { it.startsWith("#EXTINF") }
        assertEquals(50, entries.size)
        assertTrue(entries.all { "group-title=\"" in it && "tvg-id=\"" in it && "tvg-logo=\"" in it })
        assertTrue(entries.any { "catchup=\"xc\"" in it && "catchup-days=\"" in it })
    }

    @Test fun `Xtream : connexion, catégories, chaînes, films, séries`() {
        val base = "/player_api.php?username=user&password=pass"
        assertTrue(get(base).second.contains("\"auth\":1"))
        assertTrue(get("$base&action=get_live_categories").second.contains("\"category_name\""))
        val streams = get("$base&action=get_live_streams").second
        assertEquals(50, Regex("\"stream_id\"").findAll(streams).count())
        assertTrue(streams.contains("\"tv_archive\":1"))
        assertEquals(10, Regex("\"stream_id\"").findAll(get("$base&action=get_vod_streams").second).count())
        assertEquals(3, Regex("\"series_id\"").findAll(get("$base&action=get_series").second).count())
        assertTrue(get("$base&action=get_series_info&series_id=1").second.contains("\"episodes\""))
    }

    @Test fun `Xtream : mauvais identifiants refusés comme un vrai serveur`() {
        assertTrue(get("/player_api.php?username=user&password=faux").second.contains("\"auth\":0"))
        assertEquals(401, get("/get.php?username=user&password=faux&type=m3u_plus").first)
    }

    @Test fun `guide XMLTV`() {
        val (code, body) = get("/xmltv.php?username=user&password=pass")
        assertEquals(200, code)
        assertTrue(body.contains("<tv"))
        assertEquals(50, Regex("<channel id=").findAll(body).count())
        assertTrue(Regex("<programme ").findAll(body).count() >= 50 * 24)
    }

    @Test fun `flux direct et replay répondent`() {
        assertEquals(200, get("/live/user/pass/1.ts").first)
        assertEquals(200, get("/timeshift/user/pass/60/2026-12-13:10-00/1.ts").first)
        assertEquals(401, get("/live/user/faux/1.ts").first)
    }

    @Test fun `le flux est du MPEG-TS (octet de synchronisation 0x47 tous les 188 octets)`() {
        val bytes = http.newCall(Request.Builder().url(provider.url("/live/user/pass/1.ts")).build()).execute().use { it.body.bytes() }
        assertTrue(bytes.size >= 188 * 2)
        assertEquals(0x47.toByte(), bytes[0])
        assertEquals(0x47.toByte(), bytes[188])
    }

    @Test fun `Stalker : poignée de main, jeton exigé, chaînes, lien, archive, VOD`() {
        val load = "/stalker_portal/server/load.php"
        val mac = mapOf("Cookie" to "mac=${provider.mac}")
        val token = Regex("\"token\":\"([^\"]+)\"").find(get("$load?type=stb&action=handshake", mac).second)!!.groupValues[1]
        val auth = mac + ("Authorization" to "Bearer $token")
        assertEquals(401, get("$load?type=itv&action=get_all_channels", mac).first)
        assertTrue(get("$load?type=stb&action=get_profile", auth).second.contains("\"js\""))
        assertTrue(get("$load?type=itv&action=get_genres", auth).second.contains("\"title\""))
        assertEquals(50, Regex("\"cmd\"").findAll(get("$load?type=itv&action=get_all_channels", auth).second).count())
        assertTrue(get("$load?type=itv&action=create_link&cmd=ffrt%20http://x/1", auth).second.contains("/live/"))
        assertTrue(get("$load?type=tv_archive&action=create_link&cmd=1", auth).second.contains("/timeshift/"))
        assertTrue(get("$load?type=vod&action=get_ordered_list", auth).second.contains("\"name\""))
    }
}

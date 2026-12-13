package com.titi.core.parse

import com.titi.core.testing.FakeCatalog
import com.titi.core.testing.FakeProvider
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class XtreamClientTest {
    private val provider = FakeProvider(FakeCatalog(channels = 30, groups = 3))
    private val http = OkHttpClient()

    @Before fun start() = provider.start()
    @After fun stop() = provider.close()

    private fun client(password: String = "pass") =
        XtreamClient(provider.url("/").trimEnd('/'), Credentials("user", password), http)

    @Test fun `connexion acceptée et nombre de connexions`() {
        val account = client().account()
        assertTrue(account.authorized)
        assertEquals(2, account.maxConnections)
    }

    @Test fun `mauvais mot de passe refusé`() {
        assertFalse(client("faux").account().authorized)
    }

    @Test fun `catégories et chaînes du direct, lues en flux`() {
        assertEquals(listOf("Groupe 1", "Groupe 2", "Groupe 3"), client().liveCategories().map { it.name })
        val streams = mutableListOf<XtreamChannel>()
        client().liveStreams { streams += it }
        assertEquals(30, streams.size)
        val third = streams.first { it.streamId == "3" }
        assertEquals("Chaîne 3", third.name)
        assertEquals("chaine3.fake", third.epgId)
        assertTrue(third.archiveDays > 0)
    }

    @Test fun `l'adresse de lecture stockée ne contient pas les identifiants`() {
        val stored = client().liveUrlTemplate("12")
        assertEquals("${provider.url("/").trimEnd('/')}/live/{u}/{p}/12.ts", stored)
        assertEquals("${provider.url("/").trimEnd('/')}/live/user/pass/12.ts", Credentials("user", "pass").unmask(stored))
    }

    @Test fun `nombres envoyés comme texte ou comme nombre, et champs manquants`() {
        val parsed = XtreamClient.parseChannel("""{"name":"X","stream_id":"7","num":"7","tv_archive":"1","tv_archive_duration":"3"}""")
        assertEquals("7", parsed.streamId)
        assertEquals(3, parsed.archiveDays)
        assertEquals(0, XtreamClient.parseChannel("""{"name":"Y","stream_id":8}""").archiveDays)
    }
}

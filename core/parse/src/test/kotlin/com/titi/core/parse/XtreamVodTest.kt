package com.titi.core.parse

import com.titi.core.testing.FakeCatalog
import com.titi.core.testing.FakeProvider
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class XtreamVodTest {
    private val provider = FakeProvider(FakeCatalog(channels = 1, movies = 12, series = 2))
    private lateinit var client: XtreamClient

    @Before fun start() {
        provider.start()
        client = XtreamClient(provider.url("/").trimEnd('/'), Credentials("user", "pass"), OkHttpClient())
    }

    @After fun stop() = provider.close()

    @Test fun `films - catégories, liste, affiche, note, adresse sans identifiants`() {
        assertEquals(3, client.vodCategories().size)
        val movies = client.movieSequence().toList()
        assertEquals(12, movies.size)
        assertEquals("https://affiches.fake/1.jpg", movies[0].poster)
        assertEquals(7.5, movies[0].rating)
        assertEquals("${provider.url("/").trimEnd('/')}/movie/{u}/{p}/1.mp4", client.movieUrlTemplate(movies[0].streamId, movies[0].extension))
    }

    @Test fun `fiche d'un film`() {
        val d = client.movieDetails("1")
        assertEquals("Résumé du Film 1.", d.plot)
        assertEquals("Acteur Un, Actrice Deux", d.cast)
        assertEquals("Réalisatrice", d.director)
        assertEquals("abc123", d.trailerYoutubeId)
    }

    @Test fun `séries - liste, fiche et épisodes rangés par saison`() {
        val series = client.seriesSequence().toList()
        assertEquals(2, series.size)
        val (details, episodes) = client.seriesDetails(series[0].seriesId)
        assertEquals("Résumé de Série 1.", details.plot)
        assertEquals(episodes.sortedWith(compareBy({ it.season }, { it.number })), episodes)
        assertEquals(4, episodes.count { it.season == 1 })
    }

    @Test fun `fiche absente - champs vides, pas d'erreur`() {
        assertEquals(XtreamDetails(null, null, null, null), client.movieDetails("999"))
    }
}

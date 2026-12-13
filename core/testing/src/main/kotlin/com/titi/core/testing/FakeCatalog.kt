package com.titi.core.testing

import kotlin.random.Random

/** Une chaîne du faux catalogue. `catchupDays` = 0 : pas de replay. */
data class FakeChannel(val id: Int, val name: String, val group: String, val tvgId: String, val logo: String, val catchupDays: Int)

data class FakeMovie(val id: Int, val name: String, val category: String, val year: Int)

data class FakeSeries(val id: Int, val name: String, val category: String, val seasons: Int, val episodesPerSeason: Int)

/**
 * Catalogue inventé, toujours le même pour une même graine : les tests sont reproductibles.
 * Les noms sont génériques (« Chaîne 12 », « Film 3 ») : aucune donnée réelle.
 */
class FakeCatalog(channels: Int, groups: Int = 20, movies: Int = 0, series: Int = 0, seed: Long = 1) {
    private val random = Random(seed)

    val groupNames: List<String> = List(groups) { "Groupe ${it + 1}" }

    val channels: List<FakeChannel> = List(channels) { i ->
        val id = i + 1
        // Une chaîne sur trois a du replay, sur 1 à 7 jours.
        val catchup = if (id % 3 == 0) 1 + random.nextInt(7) else 0
        FakeChannel(id, "Chaîne $id", groupNames[i % groups], "chaine$id.fake", "https://logos.fake/$id.png", catchup)
    }

    val movies: List<FakeMovie> = List(movies) { i -> FakeMovie(i + 1, "Film ${i + 1}", "Films ${i % 3 + 1}", 1990 + random.nextInt(36)) }

    val series: List<FakeSeries> = List(series) { i -> FakeSeries(i + 1, "Série ${i + 1}", "Séries ${i % 2 + 1}", 1 + random.nextInt(3), 4) }
}

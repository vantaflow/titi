package com.titi.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelCatalogTest {
    private fun ch(id: Long, name: String, group: String, pos: Int) =
        ChannelEntity(rowId = id, playlistId = "p", generation = 1, position = pos, name = name, groupName = group, number = null,
            urlTemplate = "u", tvgId = null, logo = null, catchupMode = null, catchupDays = 0)

    private val a = ch(1, "Bravo", "Sport", 0)
    private val b = ch(2, "Alpha", "Sport", 1)
    private val c = ch(3, "Charlie", "Info", 2)
    private val all = listOf(a, b, c)

    private fun catalog(
        channelPrefs: List<ChannelPrefEntity> = emptyList(),
        groupPrefs: List<GroupPrefEntity> = emptyList(),
        favorites: List<ChannelEntity> = emptyList(),
        custom: List<Pair<CustomGroupEntity, List<ChannelEntity>>> = emptyList(),
        sort: ChannelSort = ChannelSort.PLAYLIST,
    ) = ChannelCatalog(all, channelPrefs, groupPrefs, emptyList(), favorites, custom, sort)

    @Test fun `les groupes commencent par Toutes les chaînes puis Favoris quand il y en a`() {
        val keys = catalog(favorites = listOf(c)).groups().map { it.label }
        assertEquals(listOf("Toutes les chaînes", "Favoris", "Sport", "Info"), keys)
    }

    @Test fun `sans favoris la catégorie Favoris n'apparaît pas`() {
        assertFalse(catalog().groups().any { it.kind == CatalogKind.FAVORITES })
    }

    @Test fun `une chaîne masquée disparaît mais revient en mode visibilité`() {
        val cat = catalog(channelPrefs = listOf(ChannelPrefEntity("p", "Alpha", hidden = true)))
        val sport = cat.groups().first { it.label == "Sport" }
        assertEquals(listOf(a), cat.channelsIn(sport))
        assertEquals(listOf(a, b), cat.channelsIn(sport, includeHidden = true))
    }

    @Test fun `un groupe masqué disparaît de la liste des groupes`() {
        val cat = catalog(groupPrefs = listOf(GroupPrefEntity("p", "Info", hidden = true)))
        assertFalse(cat.groups().any { it.label == "Info" })
        assertTrue(cat.groups(includeHidden = true).any { it.label == "Info" && it.hidden })
    }

    @Test fun `un nom choisi remplace le nom d'origine et le tri par nom le suit`() {
        val cat = catalog(channelPrefs = listOf(ChannelPrefEntity("p", "Bravo", customName = "Aaa")), sort = ChannelSort.NAME)
        assertEquals("Aaa", cat.nameOf(a))
        assertEquals(listOf(a, b), cat.channelsIn(cat.groups().first { it.label == "Sport" }))
    }

    @Test fun `un groupe renommé garde sa clé d'origine`() {
        val g = catalog(groupPrefs = listOf(GroupPrefEntity("p", "Sport", customName = "Foot"))).groups().first { it.label == "Foot" }
        assertEquals("Sport", g.name)
    }

    @Test fun `l'ordre manuel passe avant l'ordre de la liste`() {
        val cat = catalog(channelPrefs = listOf(ChannelPrefEntity("p", "Alpha", manualPosition = 0)), sort = ChannelSort.MANUAL)
        assertEquals(listOf(b, a), cat.channelsIn(cat.groups().first { it.label == "Sport" }))
    }

    @Test fun `un groupe personnalisé montre ses chaînes après les favoris`() {
        val group = CustomGroupEntity("g1", "Mes sports", position = 0)
        val cat = catalog(favorites = listOf(c), custom = listOf(group to listOf(b)))
        val labels = cat.groups().map { it.label }
        assertEquals(listOf("Toutes les chaînes", "Favoris", "Mes sports", "Sport", "Info"), labels)
        assertEquals(listOf(b), cat.channelsIn(cat.groups().first { it.label == "Mes sports" }))
    }

    @Test fun `Toutes les chaînes ne montre pas les chaînes des groupes masqués`() {
        val cat = catalog(groupPrefs = listOf(GroupPrefEntity("p", "Info", hidden = true)))
        assertEquals(listOf(a, b), cat.channelsIn(cat.groups().first()))
    }
}

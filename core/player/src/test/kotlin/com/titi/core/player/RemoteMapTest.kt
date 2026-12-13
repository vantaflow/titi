package com.titi.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteMapTest {
    @Test fun `par défaut Haut passe à la chaîne suivante et OK ouvre la liste`() {
        val m = RemoteMap()
        assertEquals(RemoteAction.NEXT_CHANNEL, m.actionFor(RemoteKey.UP))
        assertEquals(RemoteAction.CHANNEL_LIST, m.actionFor(RemoteKey.OK))
    }

    @Test fun `une touche réaffectée fait la nouvelle action`() {
        val m = RemoteMap().with(RemoteKey.RED, RemoteAction.FAVORITE)
        assertEquals(RemoteAction.FAVORITE, m.actionFor(RemoteKey.RED))
    }

    @Test fun `l'affectation se relit telle qu'elle a été écrite`() {
        val m = RemoteMap().with(RemoteKey.OK_LONG, RemoteAction.OPTIONS).with(RemoteKey.GREEN, RemoteAction.LAST_CHANNEL)
        assertEquals(m, RemoteMap.decode(m.encode()))
    }

    @Test fun `restaurer rend les touches d'origine`() {
        assertEquals(RemoteMap(), RemoteMap().with(RemoteKey.UP, RemoteAction.NOTHING).restored())
    }

    @Test fun `un texte illisible garde les touches d'origine`() {
        assertEquals(RemoteMap(), RemoteMap.decode("x=y;;"))
    }
}

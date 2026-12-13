package com.titi.core.player

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ZapperTest {
    private val channels = listOf(ZapChannel("a", 1), ZapChannel("b", 2), ZapChannel("c", 3), ZapChannel("d", 12))

    private fun TestScope.zapper(confirmSecondPress: Boolean = false) =
        Zapper(channels, startId = "a", scope = backgroundScope, confirmSecondPress = confirmSecondPress)

    @Test fun `suivante et précédente, en boucle`() = runTest {
        val z = zapper()
        z.next(); assertEquals("b", z.current.value)
        z.previous(); z.previous(); assertEquals("d", z.current.value)
        z.next(); assertEquals("a", z.current.value)
    }

    @Test fun `un numéro tapé est validé après 2 secondes sans touche`() = runTest {
        val z = zapper()
        z.digit(1); z.digit(2)
        assertEquals("12", z.typedNumber.value)
        advanceTimeBy(Zapper.NUMBER_TIMEOUT_MS - 1); runCurrent()
        assertEquals("a", z.current.value)
        advanceTimeBy(2); runCurrent()
        assertEquals("d", z.current.value)
        assertNull(z.typedNumber.value)
    }

    @Test fun `un numéro inconnu ne change pas de chaîne`() = runTest {
        val z = zapper()
        z.digit(9); advanceTimeBy(Zapper.NUMBER_TIMEOUT_MS + 1); runCurrent()
        assertEquals("a", z.current.value)
    }

    @Test fun `dernière chaîne - aller-retour entre les deux dernières`() = runTest {
        val z = zapper()
        z.next(); z.next() // a → b → c
        z.lastChannel(); assertEquals("b", z.current.value)
        z.lastChannel(); assertEquals("c", z.current.value)
    }

    @Test fun `appuyer à nouveau pour changer - le premier appui montre, le second change`() = runTest {
        val z = zapper(confirmSecondPress = true)
        z.next()
        assertEquals("a", z.current.value)
        assertEquals("b", z.preview.value)
        z.next()
        assertEquals("c", z.preview.value)
        z.confirm()
        assertEquals("c", z.current.value)
        assertNull(z.preview.value)
    }

    @Test fun `la liste des chaînes peut changer (mise à jour) sans perdre la chaîne en cours`() = runTest {
        val z = zapper()
        z.next() // b
        z.setChannels(listOf(ZapChannel("x", 5), ZapChannel("b", 6)))
        assertEquals("b", z.current.value)
        z.next(); assertEquals("x", z.current.value)
    }
}

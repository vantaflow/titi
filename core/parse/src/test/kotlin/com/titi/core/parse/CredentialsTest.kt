package com.titi.core.parse

import org.junit.Assert.assertEquals
import org.junit.Test

class CredentialsTest {
    private val creds = Credentials("jean", "s3cr3t")

    @Test fun `masque l'utilisateur et le mot de passe dans le chemin et les paramètres`() {
        assertEquals("http://h:8080/live/{u}/{p}/12.ts", creds.mask("http://h:8080/live/jean/s3cr3t/12.ts"))
        assertEquals("http://h/get.php?username={u}&password={p}&type=m3u", creds.mask("http://h/get.php?username=jean&password=s3cr3t&type=m3u"))
    }

    @Test fun `reconstitue l'adresse d'origine`() {
        val url = "http://h:8080/live/jean/s3cr3t/12.ts"
        assertEquals(url, creds.unmask(creds.mask(url)))
    }

    @Test fun `ne touche ni une adresse sans identifiants, ni un mot contenant l'utilisateur`() {
        assertEquals("http://h/jeanne/12.ts", creds.mask("http://h/jeanne/12.ts"))
        assertEquals("http://h/a.ts", Credentials("", "").mask("http://h/a.ts"))
    }
}

package com.titi.tv.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.parse.Credentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListsLoaderTest {
    @Test fun `une liste get-php de serveur Xtream est reconnue`() {
        assertEquals(
            "https://h.example:8080" to Credentials("jean", "pw"),
            ListsLoader.xtreamOf("https://h.example:8080/get.php?username=jean&password=pw&type=m3u_plus&output=ts"),
        )
    }

    @Test fun `une liste M3U ordinaire n'est pas prise pour du Xtream`() {
        assertNull(ListsLoader.xtreamOf("https://h.example/ma-liste.m3u"))
        assertNull(ListsLoader.xtreamOf("https://h.example/get.php?username=jean"))
        assertNull(ListsLoader.xtreamOf("pas une adresse"))
    }

    @Test fun `identifiants lus dans l'adresse d'une liste M3U`() {
        assertEquals(Credentials("jean", "pw"), ListsLoader.credentialsInUrl("http://h/get.php?username=jean&password=pw"))
        assertEquals(Credentials("", ""), ListsLoader.credentialsInUrl("http://h/liste.m3u"))
    }
}

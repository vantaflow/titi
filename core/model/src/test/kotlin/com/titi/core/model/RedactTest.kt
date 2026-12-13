package com.titi.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RedactTest {
    @Test fun `toute adresse est masquée dans un message de journal`() {
        assertEquals(
            "échec de lecture de http://*** puis de https://***",
            Redact.urls("échec de lecture de http://h:8080/live/jean/s3cr3t/1.ts puis de https://x.example/get.php?username=jean&password=s3cr3t"),
        )
    }

    @Test fun `un message sans adresse reste tel quel`() {
        assertEquals("liste mise à jour (12 chaînes)", Redact.urls("liste mise à jour (12 chaînes)"))
    }

    @Test fun `les autres schémas de flux sont masqués aussi`() {
        assertEquals("rtmp://*** et udp://***", Redact.urls("rtmp://h/app/clé et udp://239.0.0.1:1234"))
    }
}

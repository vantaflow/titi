package com.titi.core.cloud

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class SyncClientTest {
    private val server = MockWebServer()
    private lateinit var client: SyncClient
    private val device = Device("0123456789abcdef", "cle-de-test-cle-de-test-cle-de-test-cle")

    @Before fun start() {
        server.start()
        client = SyncClient(server.url("/").toString().trimEnd('/'), OkHttpClient.Builder().callTimeout(2, TimeUnit.SECONDS).build())
    }

    @After fun stop() = server.close()

    private fun reply(code: Int, body: String = "") = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test fun `enregistrement d'une télé`() {
        reply(201, """{"deviceId":"0123456789abcdef","deviceKey":"k"}""")
        assertEquals(Device("0123456789abcdef", "k"), client.register())
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/v1/devices", req.url.encodedPath)
    }

    @Test fun `demande de code authentifiée par la clé de l'appareil`() {
        reply(200, """{"code":"AB2CD3","expiresAt":1797170000000}""")
        assertEquals(TvCode("AB2CD3", 1797170000000), client.newCode(device))
        val req = server.takeRequest()
        assertEquals("/v1/code", req.url.encodedPath)
        assertEquals("Device ${device.id}.${device.key}", req.headers["Authorization"])
    }

    @Test fun `statut du code`() {
        reply(200, """{"used":true,"expired":false,"listsVersion":3}""")
        assertEquals(CodeStatus(used = true, expired = false, listsVersion = 3), client.codeStatus(device, "AB2CD3"))
        assertEquals("AB2CD3", server.takeRequest().url.queryParameter("code"))
    }

    @Test fun `listes reçues avec leurs secrets`() {
        reply(200, """{"version":2,"lists":[{"id":"aaaaaaaaaaaaaaaa","kind":"XTREAM","name":"Maison","position":0,
            "url":"http://p.example:8080","username":"u","password":"p","mac":"","epgUrl":""}]}""")
        val r = client.lists(device)
        assertEquals(2, r.version)
        assertEquals(RemoteList("aaaaaaaaaaaaaaaa", ListKind.XTREAM, "Maison", 0, "http://p.example:8080", "u", "p", "", ""), r.lists.single())
    }

    @Test fun `clé refusée, erreur serveur, réseau coupé`() {
        reply(401)
        assertThrows(SyncException.Unauthorized::class.java) { client.lists(device) }
        reply(500)
        assertThrows(SyncException.Server::class.java) { client.lists(device) }
        server.close()
        assertThrows(SyncException.Offline::class.java) { client.lists(device) }
    }

    @Test fun `un champ inconnu du site ne casse pas l'appli`() {
        reply(200, """{"code":"AB2CD3","expiresAt":1,"nouveauChamp":true}""")
        assertEquals("AB2CD3", client.newCode(device).code)
    }
}

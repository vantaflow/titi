package com.titi.core.cloud

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Faux site : on règle ses réponses depuis le test. */
private class FakeApi : PairingApi {
    var registrations = 0
    var codes = 0
    var listsVersion = 0
    var offline = false
    var now = 0L

    override fun register(): Device { if (offline) throw SyncException.Offline(); registrations++; return Device("0123456789abcdef", "k") }
    override fun newCode(device: Device): TvCode { if (offline) throw SyncException.Offline(); codes++; return TvCode("CODE0$codes", now + 600_000) }
    override fun codeStatus(device: Device, code: String) = if (offline) throw SyncException.Offline() else CodeStatus(false, false, listsVersion)
}

private class MemoryStore : DeviceStore {
    var device: Device? = null
    override fun load() = device
    override fun save(device: Device) { this.device = device }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PairingFlowTest {
    @Test fun `enregistre la télé une seule fois puis affiche un code`() = runTest {
        val api = FakeApi(); val store = MemoryStore()
        val flow = PairingFlow(api, store, clock = { api.now })
        val job = launch { flow.run() }
        runCurrent()
        assertEquals(PairingState.ShowingCode("CODE01", 600_000), flow.state.value)
        assertEquals(1, api.registrations)
        job.cancel()
        PairingFlow(api, store, clock = { api.now }).let { second -> val j = launch { second.run() }; runCurrent(); j.cancel() }
        assertEquals(1, api.registrations)
    }

    @Test fun `une liste enregistrée sur le site est vue en moins de 10 secondes`() = runTest {
        val api = FakeApi(); val flow = PairingFlow(api, MemoryStore(), clock = { api.now })
        val job = launch { flow.run() }
        runCurrent()
        api.listsVersion = 1
        advanceTimeBy(PairingFlow.POLL_MS + 1)
        assertEquals(PairingState.ListsReady(1), flow.state.value)
        assertTrue(PairingFlow.POLL_MS <= 3_000)
        job.cancel()
    }

    @Test fun `un nouveau code s'affiche quand le précédent a expiré`() = runTest {
        val api = FakeApi(); val flow = PairingFlow(api, MemoryStore(), clock = { api.now })
        val job = launch { flow.run() }
        runCurrent()
        api.now = 600_001
        advanceTimeBy(PairingFlow.POLL_MS + 1)
        assertEquals("CODE02", (flow.state.value as PairingState.ShowingCode).code)
        job.cancel()
    }

    @Test fun `sans réseau, un message puis Réessayer repart`() = runTest {
        val api = FakeApi().apply { offline = true }; val flow = PairingFlow(api, MemoryStore(), clock = { api.now })
        val job = launch { flow.run() }
        runCurrent()
        assertEquals(PairingState.Offline, flow.state.value)
        api.offline = false
        flow.retry()
        runCurrent()
        assertTrue(flow.state.value is PairingState.ShowingCode)
        job.cancel()
    }
}

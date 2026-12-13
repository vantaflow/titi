package com.titi.core.cloud

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Où l'on garde l'identité de la télé (chiffrée sur Android, en mémoire dans les tests). */
interface DeviceStore {
    fun load(): Device?
    fun save(device: Device)
}

/** Ce que l'écran du premier lancement affiche. */
sealed interface PairingState {
    /** Premier contact avec le site en cours. */
    data object Starting : PairingState

    /** Le code à taper sur titi.ipitivi.com, valable jusqu'à `expiresAt`. */
    data class ShowingCode(val code: String, val expiresAt: Long) : PairingState

    /** Des listes ont été enregistrées sur le site : l'appli peut les charger. */
    data class ListsReady(val version: Int) : PairingState

    /** Pas de réseau : message et bouton Réessayer. */
    data object Offline : PairingState
}

/**
 * Premier lancement d'une télé sans liste :
 * 1. elle s'enregistre auprès du site une seule fois (l'identité est gardée par `store`) ;
 * 2. elle affiche un code ;
 * 3. elle demande au site toutes les POLL_MS si des listes sont arrivées, et prend un nouveau code quand il expire.
 * Les appels au site sont bloquants : lancer `run()` dans une coroutine sur Dispatchers.IO.
 */
class PairingFlow(
    private val api: PairingApi,
    private val store: DeviceStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow<PairingState>(PairingState.Starting)
    val state: StateFlow<PairingState> = _state.asStateFlow()

    private val retries = Channel<Unit>(Channel.CONFLATED)

    /** Bouton « Réessayer » de l'écran hors ligne. */
    fun retry() {
        retries.trySend(Unit)
    }

    /** Tourne jusqu'à l'arrivée des listes (état ListsReady). */
    suspend fun run() {
        while (true) {
            try {
                if (waitForLists()) return
            } catch (e: SyncException.Offline) {
                _state.value = PairingState.Offline
                retries.receive()
                _state.value = PairingState.Starting
            }
        }
    }

    /** Une boucle complète « code → attente » ; rend true quand les listes sont là. */
    private suspend fun waitForLists(): Boolean {
        val device = store.load() ?: api.register().also(store::save)
        var code = showNewCode(device)
        while (true) {
            delay(POLL_MS)
            if (clock() >= code.expiresAt) {
                code = showNewCode(device)
                continue
            }
            val status = api.codeStatus(device, code.code)
            if (status.listsVersion > 0) {
                _state.value = PairingState.ListsReady(status.listsVersion)
                return true
            }
        }
    }

    private fun showNewCode(device: Device): TvCode =
        api.newCode(device).also { _state.value = PairingState.ShowingCode(it.code, it.expiresAt) }

    companion object {
        /** Intervalle entre deux questions au site : une liste enregistrée est vue en moins de 10 s. */
        const val POLL_MS = 3_000L
    }
}

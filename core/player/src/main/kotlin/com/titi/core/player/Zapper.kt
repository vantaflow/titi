package com.titi.core.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Ce que le zapping doit savoir d'une chaîne : son identifiant et son numéro. */
data class ZapChannel(val id: String, val number: Int)

/**
 * Logique du zapping, sans rien d'affiché : l'écran observe `current`, `preview` et `typedNumber`.
 *
 * - `next()` / `previous()` : chaîne suivante ou précédente, en boucle.
 * - `digit()` : saisie d'un numéro ; validé quand aucune touche n'a été pressée pendant NUMBER_TIMEOUT_MS.
 * - `lastChannel()` : retour à la chaîne regardée juste avant (deux appuis = aller-retour).
 * - Avec `confirmSecondPress`, Haut / Bas ne change pas tout de suite : la chaîne visée est montrée (`preview`)
 *   et `confirm()` (second appui sur OK) la lance.
 */
class Zapper(
    channels: List<ZapChannel>,
    startId: String?,
    private val scope: CoroutineScope,
    private val confirmSecondPress: Boolean = false,
) {
    private var list = channels
    private var previousId: String? = null
    private var numberJob: Job? = null

    private val _current = MutableStateFlow(startId ?: channels.firstOrNull()?.id)
    val current: StateFlow<String?> = _current.asStateFlow()

    private val _preview = MutableStateFlow<String?>(null)
    val preview: StateFlow<String?> = _preview.asStateFlow()

    private val _typedNumber = MutableStateFlow<String?>(null)
    val typedNumber: StateFlow<String?> = _typedNumber.asStateFlow()

    fun next() = step(+1)

    fun previous() = step(-1)

    fun confirm() {
        _preview.value?.let(::switchTo)
        _preview.value = null
    }

    fun lastChannel() {
        previousId?.let(::switchTo)
    }

    /** Va directement sur une chaîne (choisie dans la liste ou le guide). */
    fun select(id: String) {
        _preview.value = null
        switchTo(id)
    }

    fun digit(d: Int) {
        require(d in 0..9)
        _typedNumber.value = (_typedNumber.value.orEmpty() + d).takeLast(MAX_DIGITS)
        numberJob?.cancel()
        numberJob = scope.launch {
            delay(NUMBER_TIMEOUT_MS)
            val number = _typedNumber.value?.toIntOrNull()
            _typedNumber.value = null
            list.firstOrNull { it.number == number }?.let { select(it.id) }
        }
    }

    /** Nouvelle liste de chaînes (mise à jour, autre groupe) : la chaîne en cours est gardée si elle y est encore. */
    fun setChannels(channels: List<ZapChannel>) {
        list = channels
        if (channels.none { it.id == _current.value }) _current.value = channels.firstOrNull()?.id
    }

    private fun step(direction: Int) {
        if (list.isEmpty()) return
        val from = _preview.value ?: _current.value
        val index = list.indexOfFirst { it.id == from }
        val target = list[Math.floorMod(index + direction, list.size)].id
        if (confirmSecondPress) _preview.value = target else switchTo(target)
    }

    private fun switchTo(id: String) {
        if (id == _current.value) return
        previousId = _current.value
        _current.value = id
    }

    companion object {
        const val NUMBER_TIMEOUT_MS = 2_000L
        private const val MAX_DIGITS = 5
    }
}

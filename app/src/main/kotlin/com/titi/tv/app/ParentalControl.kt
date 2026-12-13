package com.titi.tv.app

import android.content.SharedPreferences
import com.titi.core.data.CatalogGroup
import com.titi.core.data.ChannelEntity
import com.titi.core.player.ParentalLock
import com.titi.core.player.Pin
import com.titi.core.player.UnlockDuration

/**
 * Contrôle parental de la télé (préférences « titi-parental ») : empreinte du PIN, chaînes et groupes bloqués
 * (rangés par liste + nom, donc gardés après une mise à jour), durée du déblocage, PIN pour les réglages,
 * et le verrou de la session en cours. 5 PIN faux de suite bloquent les essais 30 s.
 */
class ParentalControl(private val prefs: SharedPreferences) {
    val lock = ParentalLock(duration)
    private var wrong = 0
    private var waitUntil = 0L

    val hasPin: Boolean get() = prefs.getString("pin", null) != null
    var duration: UnlockDuration
        get() = UnlockDuration.entries.firstOrNull { it.name == prefs.getString("duration", null) } ?: UnlockDuration.MIN_10
        set(v) { prefs.edit().putString("duration", v.name).apply(); lock.duration = v }
    var pinForSettings: Boolean
        get() = prefs.getBoolean("settingsPin", false)
        set(v) = prefs.edit().putBoolean("settingsPin", v).apply()

    private val blocked: Set<String> get() = prefs.getStringSet("blocked", emptySet()).orEmpty()
    val blockedCount: Int get() = blocked.size

    fun setPin(pin: String?) {
        prefs.edit().apply { if (pin == null) { remove("pin"); remove("blocked") } else putString("pin", Pin.hash(pin)) }.apply()
        lock.lock()
    }

    /** Vérifie un PIN ; rend un message d'erreur, ou null s'il est bon (et débloque la session). */
    fun tryPin(pin: String, now: Long = System.currentTimeMillis()): String? {
        if (now < waitUntil) return "Trop d'essais : réessayez dans ${(waitUntil - now) / 1000 + 1} s"
        if (Pin.matches(pin, prefs.getString("pin", null))) { wrong = 0; lock.unlocked(now); return null }
        wrong++
        if (wrong >= 5) { wrong = 0; waitUntil = now + 30_000; return "5 codes faux : réessayez dans 30 s" }
        return "Code PIN incorrect"
    }

    fun checkPin(pin: String): Boolean = Pin.matches(pin, prefs.getString("pin", null))

    fun isBlocked(c: ChannelEntity): Boolean = "c:${c.playlistId}|${c.name}" in blocked || "g:${c.playlistId}|${c.groupName}" in blocked
    fun isGroupBlocked(g: CatalogGroup): Boolean = g.playlistId != null && "g:${g.playlistId}|${g.name}" in blocked

    fun toggle(c: ChannelEntity) = toggleKey("c:${c.playlistId}|${c.name}")
    fun toggle(g: CatalogGroup) { if (g.playlistId != null) toggleKey("g:${g.playlistId}|${g.name}") }

    private fun toggleKey(k: String) {
        val now = blocked.toMutableSet()
        if (!now.add(k)) now.remove(k)
        prefs.edit().putStringSet("blocked", now).apply()
    }

    /** La chaîne demande-t-elle le PIN maintenant ? (à appeler à chaque chaîne regardée) */
    fun needsPin(c: ChannelEntity, now: Long = System.currentTimeMillis()): Boolean {
        val b = hasPin && isBlocked(c)
        lock.watched(b)
        return lock.needsPin(b, now)
    }
}

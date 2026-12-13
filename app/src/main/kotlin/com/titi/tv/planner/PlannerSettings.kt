package com.titi.tv.planner

import android.content.SharedPreferences

/** Partage réseau SMB pour les enregistrements (vide = stockage de la box). */
data class SmbShare(val server: String = "", val share: String = "", val folder: String = "", val user: String = "", val password: String = "") {
    val configured: Boolean get() = server.isNotBlank() && share.isNotBlank()
    val label: String get() = if (configured) "\\\\$server\\$share" + (if (folder.isNotBlank()) "\\$folder" else "") else "Stockage de la box"
}

/**
 * Réglages des enregistrements et rappels (préférences « titi-planner ») :
 * marges, minutes d'avance des rappels, délai de la fenêtre, action par défaut, réveil de la box, partage SMB.
 * Le mot de passe SMB reste sur la télé, dans les préférences privées de l'appli.
 */
data class PlannerSettings(
    val marginBeforeMin: Int = 2,
    val marginAfterMin: Int = 5,
    val remindBeforeMin: Int = 2,
    val popupSec: Int = 30,
    val watchByDefault: Boolean = true,
    val wakeUp: Boolean = true,
    val smb: SmbShare = SmbShare(),
) {
    fun save(p: SharedPreferences) = p.edit()
        .putInt("before", marginBeforeMin).putInt("after", marginAfterMin).putInt("remind", remindBeforeMin).putInt("popup", popupSec)
        .putBoolean("watch", watchByDefault).putBoolean("wake", wakeUp)
        .putString("smbServer", smb.server).putString("smbShare", smb.share).putString("smbFolder", smb.folder)
        .putString("smbUser", smb.user).putString("smbPassword", smb.password)
        .apply()

    companion object {
        fun load(p: SharedPreferences) = PlannerSettings(
            marginBeforeMin = p.getInt("before", 2), marginAfterMin = p.getInt("after", 5), remindBeforeMin = p.getInt("remind", 2),
            popupSec = p.getInt("popup", 30), watchByDefault = p.getBoolean("watch", true), wakeUp = p.getBoolean("wake", true),
            smb = SmbShare(
                p.getString("smbServer", "").orEmpty(), p.getString("smbShare", "").orEmpty(), p.getString("smbFolder", "").orEmpty(),
                p.getString("smbUser", "").orEmpty(), p.getString("smbPassword", "").orEmpty(),
            ),
        )
    }
}

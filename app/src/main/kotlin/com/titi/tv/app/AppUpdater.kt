package com.titi.tv.app

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.titi.core.cloud.AppRelease
import com.titi.core.cloud.AppUpdates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File

/**
 * Mise à jour de TITI depuis l'appli : la version annoncée par titi.ipitivi.com est téléchargée, son empreinte
 * SHA-256 vérifiée, puis l'installateur d'Android est ouvert (la personne confirme l'installation).
 */
class AppUpdater(private val context: Context, siteUrl: String, http: OkHttpClient) {
    private val updates = AppUpdates(siteUrl, http)

    suspend fun newer(currentCode: Int): AppRelease? = withContext(Dispatchers.IO) { runCatching { updates.newerThan(currentCode) }.getOrNull() }

    /** Télécharge, vérifie et lance l'installation ; rend un message d'une ligne. */
    suspend fun install(release: AppRelease): String = withContext(Dispatchers.IO) {
        val file = File(File(context.cacheDir, "mises-a-jour").apply { mkdirs() }, "titi-${release.versionName}.apk")
        val ok = runCatching { updates.download(release, file) }.getOrDefault(false)
        if (!ok) return@withContext "Téléchargement refusé : fichier abîmé ou incomplet (empreinte différente)"
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fichiers", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(intent) }
        "Installation de la version ${release.versionName}…"
    }
}

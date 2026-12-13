package com.titi.tv.planner

import android.content.Context
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** Fichier ouvert pour un enregistrement : où il est écrit (affiché) et son flux d'écriture. */
class RecordingTarget(val location: String, val out: OutputStream, private val onClose: () -> Unit = {}, val note: String? = null) : Closeable {
    override fun close() { runCatching { out.close() }; runCatching(onClose) }
}

/**
 * Où écrire un enregistrement : sur le partage SMB s'il est réglé et joignable, sinon dans le dossier
 * « Enregistrements » de l'appli sur la box (avec une note qui explique la bascule).
 */
object RecordingStorage {
    fun localDir(context: Context): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "Enregistrements").apply { mkdirs() }

    fun open(context: Context, smb: SmbShare, fileName: String): RecordingTarget {
        if (smb.configured) {
            try {
                return openSmb(smb, fileName)
            } catch (e: Exception) {
                return openLocal(context, fileName, note = "Partage ${smb.label} injoignable (${e.javaClass.simpleName}) : enregistré sur la box")
            }
        }
        return openLocal(context, fileName, note = null)
    }

    private fun openLocal(context: Context, fileName: String, note: String?): RecordingTarget {
        val file = File(localDir(context), fileName)
        return RecordingTarget(file.absolutePath, FileOutputStream(file), note = note)
    }

    private fun openSmb(smb: SmbShare, fileName: String): RecordingTarget {
        val client = SMBClient()
        // En cas d'échec à mi-chemin (identifiants, partage, fichier), la connexion ouverte est refermée.
        val (share, session, file, path) = try {
            val connection = client.connect(smb.server)
            val session = connection.authenticate(AuthenticationContext(smb.user, smb.password.toCharArray(), null))
            val share = session.connectShare(smb.share) as DiskShare
            val folder = smb.folder.trim('\\', '/').replace('/', '\\')
            if (folder.isNotEmpty() && !share.folderExists(folder)) share.mkdir(folder)
            val path = if (folder.isEmpty()) fileName else "$folder\\$fileName"
            SmbOpen(share, session, share.openFile(path, setOf(AccessMask.GENERIC_WRITE), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OVERWRITE_IF, null), path)
        } catch (e: Exception) {
            runCatching { client.close() }
            throw e
        }
        return RecordingTarget("smb://${smb.server}/${smb.share}/${path.replace('\\', '/')}", file.outputStream, onClose = {
            runCatching { file.close() }; runCatching { share.close() }; runCatching { session.close() }; runCatching { client.close() }
        })
    }

    /** Supprime le fichier d'un enregistrement s'il est sur la box (un fichier du partage reste en place). */
    fun delete(location: String?) {
        if (location != null && !location.startsWith("smb://")) File(location).delete()
    }
}

/** Ce qu'il faut garder ouvert pendant l'écriture sur le partage. */
private data class SmbOpen(val share: DiskShare, val session: com.hierynomus.smbj.session.Session, val file: com.hierynomus.smbj.share.File, val path: String)

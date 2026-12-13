package com.titi.tv.app

import android.content.Context
import androidx.room.withTransaction
import com.titi.core.data.ChannelPrefEntity
import com.titi.core.data.CustomGroupEntity
import com.titi.core.data.CustomGroupMemberEntity
import com.titi.core.data.FavoriteEntity
import com.titi.core.data.GroupPrefEntity
import com.titi.core.data.TitiDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sauvegarde et restauration de ce que la personne a réglé sur la télé : favoris, groupes personnalisés, noms,
 * masquages, ordres, et les préférences (apparence, lecture, tris, formats, télécommande, contrôle parental,
 * enregistrements sans le mot de passe du partage). Les listes elles-mêmes ne sont pas dedans : elles restent sur
 * titi.ipitivi.com. Fichier JSON dans le dossier « Sauvegardes » de l'appli sur la box.
 */
class BackupManager(private val context: Context, private val db: TitiDatabase) {
    private val prefsNames = listOf("titi-look", "titi-player", "titi-sorts", "titi-aspect", "titi-remote", "titi-parental", "titi-planner")

    fun dir(): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "Sauvegardes").apply { mkdirs() }

    fun list(): List<String> = dir().listFiles { f -> f.name.endsWith(".json") }.orEmpty().map { it.name }.sortedDescending()

    suspend fun backup(): File {
        val root = JSONObject().put("format", 1).put("app", "TITI")
        val prefs = JSONObject()
        for (name in prefsNames) {
            val o = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                if (name == "titi-planner" && k == "smbPassword") return@forEach
                o.put(k, JSONObject().put("t", typeOf(v)).put("v", if (v is Set<*>) JSONArray(v.toList()) else v))
            }
            prefs.put(name, o)
        }
        root.put("prefs", prefs)
        val organize = db.organize()
        val library = db.library()
        root.put("channelPrefs", JSONArray(organize.allChannelPrefs().map { JSONObject().put("p", it.playlistId).put("n", it.channelName).put("h", it.hidden).put("c", it.customName).put("m", it.manualPosition) }))
        root.put("groupPrefs", JSONArray(organize.allGroupPrefs().map { JSONObject().put("p", it.playlistId).put("n", it.groupName).put("h", it.hidden).put("c", it.customName).put("m", it.manualPosition) }))
        root.put("favorites", JSONArray(library.allFavorites().map { JSONObject().put("p", it.playlistId).put("n", it.channelName).put("a", it.addedAt) }))
        root.put("groups", JSONArray(library.groups().map { JSONObject().put("id", it.id).put("n", it.name).put("pos", it.position).put("l", it.playlistIds) }))
        root.put("members", JSONArray(library.allMembers().map { JSONObject().put("g", it.groupId).put("p", it.playlistId).put("n", it.channelName).put("pos", it.position) }))
        val file = File(dir(), "titi-sauvegarde-" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.FRANCE).format(Date()) + ".json")
        file.writeText(root.toString(2))
        return file
    }

    /** Restaure un fichier de sauvegarde ; rend le nombre de favoris remis. Lève une erreur si le fichier est illisible. */
    suspend fun restore(name: String): Int {
        val root = JSONObject(File(dir(), name).readText())
        require(root.optString("app") == "TITI") { "ce fichier n'est pas une sauvegarde de TITI" }
        val prefs = root.getJSONObject("prefs")
        for (pname in prefs.keys()) {
            if (pname !in prefsNames) continue
            val o = prefs.getJSONObject(pname)
            val edit = context.getSharedPreferences(pname, Context.MODE_PRIVATE).edit()
            if (pname != "titi-planner") edit.clear()
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                when (e.getString("t")) {
                    "b" -> edit.putBoolean(k, e.getBoolean("v"))
                    "i" -> edit.putInt(k, e.getInt("v"))
                    "l" -> edit.putLong(k, e.getLong("v"))
                    "f" -> edit.putFloat(k, e.getDouble("v").toFloat())
                    "set" -> edit.putStringSet(k, e.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() })
                    else -> edit.putString(k, e.getString("v"))
                }
            }
            edit.apply()
        }
        val favorites = root.getJSONArray("favorites")
        db.withTransaction {
            root.getJSONArray("channelPrefs").forEachObject { db.organize().upsertChannelPref(ChannelPrefEntity(it.getString("p"), it.getString("n"), it.optBoolean("h"), it.optStringOrNull("c"), it.optIntOrNull("m"))) }
            root.getJSONArray("groupPrefs").forEachObject { db.organize().upsertGroupPref(GroupPrefEntity(it.getString("p"), it.getString("n"), it.optBoolean("h"), it.optStringOrNull("c"), it.optIntOrNull("m"))) }
            favorites.forEachObject { db.library().addFavorite(FavoriteEntity(it.getString("p"), it.getString("n"), it.optLong("a"))) }
            root.getJSONArray("groups").forEachObject { db.library().upsertGroup(CustomGroupEntity(it.getString("id"), it.getString("n"), it.optInt("pos"), it.optString("l"))) }
            root.getJSONArray("members").forEachObject { db.library().addMember(CustomGroupMemberEntity(it.getString("g"), it.getString("p"), it.getString("n"), it.optInt("pos"))) }
        }
        return favorites.length()
    }

    private fun typeOf(v: Any?) = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is Set<*> -> "set"; else -> "s" }

    private inline fun JSONArray.forEachObject(block: (JSONObject) -> Unit) { for (i in 0 until length()) block(getJSONObject(i)) }
    private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else getString(k)
    private fun JSONObject.optIntOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else getInt(k)
}

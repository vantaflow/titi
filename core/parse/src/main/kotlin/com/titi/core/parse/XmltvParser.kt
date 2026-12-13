package com.titi.core.parse

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Un élément du guide : une chaîne ou un programme. */
sealed interface XmltvItem

/** Une chaîne déclarée dans le guide. */
data class XmltvChannel(val id: String, val name: String?, val icon: String?) : XmltvItem

/** Un programme : heures en millisecondes depuis 1970 (UTC). */
data class XmltvProgram(val channelId: String, val start: Long, val stop: Long, val title: String, val description: String?) : XmltvItem

/**
 * Lecteur du guide des programmes au format XMLTV, en flux : un guide de plusieurs centaines de Mo est lu
 * élément par élément, sans être chargé en mémoire.
 *
 *   <tv>
 *     <channel id="…"><display-name>…</display-name><icon src="…"/></channel>
 *     <programme start="20261213200000 +0100" stop="…" channel="…"><title>…</title><desc>…</desc></programme>
 *   </tv>
 */
object XmltvParser {
    private val DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    fun parse(input: InputStream, onChannel: (XmltvChannel) -> Unit, onProgram: (XmltvProgram) -> Unit) =
        items(input).forEach { item ->
            when (item) {
                is XmltvChannel -> onChannel(item)
                is XmltvProgram -> onProgram(item)
            }
        }

    /** Les éléments du guide en séquence paresseuse : chacun est lu au moment où on le demande. */
    fun items(input: InputStream): Sequence<XmltvItem> = sequence {
        val xml = XmlPullParserFactory.newInstance().newPullParser()
        xml.setInput(input, null) // null : encodage lu dans l'en-tête XML
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            val item = when (xml.name) {
                "channel" -> readChannel(xml)
                "programme" -> readProgram(xml)
                else -> null
            }
            if (item != null) yield(item)
        }
    }

    private fun readChannel(xml: XmlPullParser): XmltvChannel? {
        val id = xml.getAttributeValue(null, "id") ?: return null
        var name: String? = null
        var icon: String? = null
        forEachChild(xml) { tag ->
            when (tag) {
                "display-name" -> name = name ?: xml.nextText().trim()
                "icon" -> icon = xml.getAttributeValue(null, "src")
            }
        }
        return XmltvChannel(id, name, icon)
    }

    private fun readProgram(xml: XmlPullParser): XmltvProgram? {
        val channel = xml.getAttributeValue(null, "channel")
        val start = time(xml.getAttributeValue(null, "start"))
        val stop = time(xml.getAttributeValue(null, "stop"))
        var title: String? = null
        var desc: String? = null
        forEachChild(xml) { tag ->
            when (tag) {
                "title" -> title = title ?: xml.nextText().trim()
                "desc" -> desc = desc ?: xml.nextText().trim()
            }
        }
        // Sans chaîne, sans heures ou sans titre, le programme n'est pas affichable : on l'ignore.
        if (channel == null || start == null || stop == null || title.isNullOrEmpty()) return null
        return XmltvProgram(channel, start, stop, title!!, desc?.takeIf { it.isNotEmpty() })
    }

    /** Parcourt les éléments enfants de l'élément courant ; `onTag` peut lire le texte d'un enfant (nextText). */
    private inline fun forEachChild(xml: XmlPullParser, onTag: (String) -> Unit) {
        val depth = xml.depth
        while (true) {
            val event = xml.next()
            if (event == XmlPullParser.END_DOCUMENT || (event == XmlPullParser.END_TAG && xml.depth == depth)) return
            if (event == XmlPullParser.START_TAG && xml.depth == depth + 1) onTag(xml.name)
        }
    }

    /** « 20261213200000 +0100 » → millisecondes UTC. Sans fuseau, l'heure est prise en UTC. */
    private fun time(value: String?): Long? {
        val v = value?.trim() ?: return null
        if (v.length < 14) return null
        return runCatching {
            val local = LocalDateTime.parse(v.substring(0, 14), DATE)
            val offset = v.substring(14).trim().takeIf { it.isNotEmpty() }?.let { ZoneOffset.of(it.substring(0, 3) + ":" + it.substring(3, 5)) }
            local.toInstant(offset ?: ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()
    }
}

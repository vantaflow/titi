package com.titi.feature.epg

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.KeyEvent
import android.view.View

/** Une ligne du guide : numéro et nom de la chaîne. */
data class EpgRow(val number: String, val name: String)

/**
 * Guide TV en grille, dessiné directement sur le Canvas (aucune vue par case) pour rester fluide
 * avec des milliers de chaînes : seules les lignes et cases visibles sont dessinées, avec des pinceaux créés une seule
 * fois (seuls les textes raccourcis « … » créent de petits objets à chaque dessin).
 *
 * Données : `rows` (chaînes) et `programsOf(ligne)` (programmes triés). Les flèches déplacent la case visée
 * (voir EpgLayout) ; OK appelle `onPick(ligne, programme ou null)`.
 */
class EpgGridView(context: Context) : View(context) {
    var rows: List<EpgRow> = emptyList()
        set(value) { field = value; focus = focus.copy(row = focus.row.coerceIn(0, (value.size - 1).coerceAtLeast(0))); invalidate() }
    var programsOf: (Int) -> List<EpgCell> = { emptyList() }
        set(value) { field = value; layout = newLayout(); invalidate() }
    var now: () -> Long = System::currentTimeMillis
    var onPick: (row: Int, cell: EpgCell?) -> Unit = { _, _ -> }
    /** Retour : fermer le guide. */
    var onBack: () -> Unit = {}
    /**
     * Gauche alors que la case visée est déjà le programme en cours (ou un programme passé) : on sort du guide vers
     * ce qui est à sa gauche (la colonne des groupes de l'écran principal). Null : Gauche recule toujours dans le temps.
     */
    var onExitLeft: (() -> Unit)? = null
    /** Appelé à chaque déplacement de la case visée (l'écran affiche le programme choisi en entier, en haut). */
    var onFocusMoved: (row: Int, cell: EpgCell?) -> Unit = { _, _ -> }
    /** Logo d'une ligne (chargé à part), ou null tant qu'il n'est pas arrivé. */
    var logoOf: (row: Int) -> android.graphics.Bitmap? = { null }
    /** Ligne de la chaîne en cours de lecture (marquée d'un ▶), ou -1. */
    var playingRow: Int = -1
        set(value) { field = value; invalidate() }
    /** Couleur d'accent choisie dans les réglages (case visée, barre de l'heure, ▶). */
    var accentColor: Int = Color.parseColor("#4A90E2")
        set(value) { field = value; focusPaint.color = value; nowPaint.color = value; playingText.color = value; invalidate() }

    private val density = resources.displayMetrics.density
    private val channelColumn = 200 * density
    private val headerHeight = 34 * density
    private var layout = newLayout()

    /** Case visée ; au départ, la première chaîne à l'heure actuelle. */
    var focus = EpgFocus(0, System.currentTimeMillis())
        private set

    /** Heure du bord gauche de la grille (fait défiler le temps quand la case visée sort de l'écran). */
    private var origin = alignToHalfHour(System.currentTimeMillis())

    /** Première ligne affichée (défilement vertical). */
    private var firstRow = 0

    // Couleurs de TITI, et pinceaux créés une seule fois.
    private val background = Paint().apply { color = Color.parseColor("#101215") }
    private val cellPaint = Paint().apply { color = Color.parseColor("#22262D") }
    private val pastPaint = Paint().apply { color = Color.parseColor("#181B20") }
    private val focusPaint = Paint().apply { color = Color.parseColor("#4A90E2") }
    private val nowPaint = Paint().apply { color = Color.parseColor("#4A90E2"); strokeWidth = 2 * density }
    private val focusRowPaint = Paint().apply { color = Color.parseColor("#262A31") }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F2F4F7"); textSize = 13 * density }
    private val textOnFocus = TextPaint(text).apply { color = Color.WHITE }
    private val muted = TextPaint(text).apply { color = Color.parseColor("#9AA3AF"); textSize = 12 * density }
    private val playingText = TextPaint(text).apply { color = Color.parseColor("#4A90E2") }
    private val dateText = TextPaint(text).apply { color = Color.parseColor("#4A90E2"); textSize = 13 * density }
    private val rect = RectF()
    private val logoRect = RectF()
    private val logoPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private fun newLayout() = EpgLayout(pixelsPerMinute = 5 * density, rowHeight = 34 * density, programsOf = programsOf)

    /** Place la case visée sur une chaîne, à l'heure actuelle (ouverture du guide depuis le lecteur). */
    fun focusOn(row: Int) {
        val t = now()
        focus = EpgFocus(row.coerceIn(0, (rows.size - 1).coerceAtLeast(0)), t)
        origin = alignToHalfHour(t)
        firstRow = (focus.row - visibleRows() / 2).coerceAtLeast(0)
        post { onFocusMoved(focus.row, layout.cellAt(focus.row, focus.time)) }
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val move = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> EpgMove.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> EpgMove.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> EpgMove.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> EpgMove.DOWN
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                onPick(focus.row, layout.cellAt(focus.row, focus.time)); return true
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        if (rows.isEmpty()) return true
        val exit = onExitLeft
        if (move == EpgMove.LEFT && exit != null && focus.time <= now()) {
            exit()
            return true
        }
        focus = layout.move(focus, move, rows.size)
        keepFocusVisible()
        onFocusMoved(focus.row, layout.cellAt(focus.row, focus.time))
        invalidate()
        return true
    }

    /** Fait défiler la grille pour que la case visée reste à l'écran. */
    private fun keepFocusVisible() {
        val visible = visibleRows()
        if (focus.row < firstRow) firstRow = focus.row
        if (focus.row >= firstRow + visible) firstRow = focus.row - visible + 1
        val gridWidth = width - channelColumn
        val x = layout.xOf(focus.time, origin)
        if (x < 0) origin = alignToHalfHour(focus.time)
        if (x > gridWidth * 0.8f) origin = alignToHalfHour(focus.time) - 30 * 60_000L
    }

    private fun visibleRows() = ((height - headerHeight) / layout.rowHeight).toInt().coerceAtLeast(1)

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), background)
        drawTimeHeader(canvas)
        val last = (firstRow + visibleRows()).coerceAtMost(rows.size)
        for (row in firstRow until last) drawRow(canvas, row, headerHeight + (row - firstRow) * layout.rowHeight)
        drawNowLine(canvas)
    }

    private fun drawTimeHeader(canvas: Canvas) {
        // Date et heure actuelles au-dessus de la colonne des chaînes (« sam. 13 déc., 19:52 »).
        canvas.drawText(android.text.format.DateFormat.format("EEE d MMM, HH:mm", now()).toString(), 12 * density, headerHeight * 0.65f, dateText)
        var t = origin
        while (layout.xOf(t, origin) < width - channelColumn) {
            canvas.drawText(clock(t), channelColumn + layout.xOf(t, origin) + 6 * density, headerHeight * 0.65f, muted)
            t += 30 * 60_000L
        }
    }

    private fun drawRow(canvas: Canvas, row: Int, top: Float) {
        val bottom = top + layout.rowHeight - 2 * density
        val r = rows[row]
        // La chaîne visée est toujours surlignée, même quand elle n'a aucun programme dans le guide.
        if (row == focus.row) {
            rect.set(0f, top, channelColumn - 4 * density, bottom)
            canvas.drawRoundRect(rect, 6 * density, 6 * density, focusRowPaint)
        }
        val playing = row == playingRow
        canvas.drawText(r.number, 8 * density, top + layout.rowHeight * 0.62f, if (playing) playingText else muted)
        // Logo de la chaîne dans une petite case (gardant ses proportions), puis le nom.
        logoOf(row)?.let { bmp ->
            val boxW = 40 * density
            val boxH = layout.rowHeight - 10 * density
            val scale = minOf(boxW / bmp.width, boxH / bmp.height)
            val w = bmp.width * scale
            val h = bmp.height * scale
            val left = 44 * density + (boxW - w) / 2
            val t = top + (layout.rowHeight - 2 * density - h) / 2
            logoRect.set(left, t, left + w, t + h)
            canvas.drawBitmap(bmp, null, logoRect, logoPaint)
        }
        canvas.drawText(ellipsize(r.name, if (playing) playingText else text, channelColumn - 112 * density), 90 * density, top + layout.rowHeight * 0.62f, if (playing) playingText else text)
        if (playing) canvas.drawText("▶", channelColumn - 20 * density, top + layout.rowHeight * 0.62f, playingText)
        val nowMs = now()
        val cells = programsOf(row)
        // Chaîne visée sans programme à l'heure visée : une case vide « Pas d'information » montre où l'on est.
        if (row == focus.row && layout.cellAt(row, focus.time) == null) {
            val left = channelColumn + layout.xOf(focus.time - focus.time % (30 * 60_000L), origin)
            rect.set(maxOf(left, channelColumn) + 1 * density, top, minOf(left + 30 * layout.pixelsPerMinute, width.toFloat()) - 1 * density, bottom)
            canvas.drawRoundRect(rect, 6 * density, 6 * density, focusPaint)
            canvas.drawText(ellipsize("Pas d'information", textOnFocus, rect.width() - 16 * density), rect.left + 8 * density, top + layout.rowHeight * 0.62f, textOnFocus)
        }
        for (cell in cells) {
            val left = channelColumn + layout.xOf(cell.start, origin)
            val right = left + layout.widthOf(cell)
            if (right < channelColumn || left > width) continue
            val focused = row == focus.row && focus.time >= cell.start && focus.time < cell.end
            rect.set(maxOf(left, channelColumn) + 1 * density, top, right - 1 * density, bottom)
            canvas.drawRoundRect(rect, 6 * density, 6 * density, if (focused) focusPaint else if (cell.end <= nowMs) pastPaint else cellPaint)
            val paint = if (focused) textOnFocus else if (cell.end <= nowMs) muted else text
            canvas.drawText(ellipsize(cell.title, paint, rect.width() - 16 * density), rect.left + 8 * density, top + layout.rowHeight * 0.62f, paint)
        }
    }

    private fun drawNowLine(canvas: Canvas) {
        val x = channelColumn + layout.xOf(now(), origin)
        if (x >= channelColumn && x <= width) canvas.drawLine(x, headerHeight, x, height.toFloat(), nowPaint)
    }

    /** Texte raccourci par « … » pour tenir dans `width` pixels. */
    private fun ellipsize(s: String, paint: TextPaint, width: Float): String =
        if (width <= 0) "" else TextUtils.ellipsize(s, paint, width, TextUtils.TruncateAt.END).toString()

    private fun clock(t: Long): String = android.text.format.DateFormat.format("HH:mm", t).toString()

    private companion object {
        fun alignToHalfHour(t: Long) = t - t % (30 * 60_000L)
    }
}

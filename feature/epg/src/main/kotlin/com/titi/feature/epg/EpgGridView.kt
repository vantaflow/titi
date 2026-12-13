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
    /** OK long : menu de la chaîne (favoris, masquer, renommer, groupes…). */
    var onLongPick: (row: Int, cell: EpgCell?) -> Unit = { _, _ -> }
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
        set(value) { field = value; nowPaint.color = value; playingText.color = value; dateText.color = value; invalidate() }

    private val density = resources.displayMetrics.density
    private val channelColumn = 250 * density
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
    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#22262D") }
    private val pastPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A1D22") }
    // Case choisie : blanche avec texte foncé ; l'accent ne sert qu'à l'heure, à la date et à la chaîne en cours.
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F2F4F7") }
    private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2A2E35") }
    private val linePaint = Paint().apply { color = Color.parseColor("#30353D"); strokeWidth = 1 * density }
    private val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4A90E2"); strokeWidth = 2 * density }
    private val focusRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2E333B") }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F2F4F7"); textSize = 15 * density }
    private val textOnFocus = TextPaint(text).apply { color = Color.parseColor("#111317") }
    private val muted = TextPaint(text).apply { color = Color.parseColor("#8A929E"); textSize = 14 * density }
    private val playingText = TextPaint(text).apply { color = Color.parseColor("#4A90E2") }
    private val dateText = TextPaint(text).apply { color = Color.parseColor("#4A90E2"); textSize = 13 * density }
    private val rect = RectF()
    private val logoRect = RectF()
    private val logoPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private fun newLayout() = EpgLayout(pixelsPerMinute = 5 * density, rowHeight = 40 * density, programsOf = programsOf)

    /** Place la case visée sur une chaîne, à l'heure actuelle (ouverture du guide depuis le lecteur). */
    fun focusOn(row: Int) {
        val t = now()
        focus = EpgFocus(row.coerceIn(0, (rows.size - 1).coerceAtLeast(0)), t)
        origin = alignToHalfHour(t)
        firstRow = (focus.row - visibleRows() / 2).coerceAtLeast(0)
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val move = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> EpgMove.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> EpgMove.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> EpgMove.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> EpgMove.DOWN
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                // OK se décide au relâchement : appui court = regarder, appui long = menu de la chaîne.
                centerDown = true; event.startTracking(); return true
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        if (rows.isEmpty()) return true
        val exit = onExitLeft
        // Gauche à l'heure actuelle sort vers les groupes ; Gauche maintenu remonte vers les programmes passés (replay).
        if (move == EpgMove.LEFT && exit != null && focus.time <= now() && event.repeatCount == 0) {
            exit()
            return true
        }
        focus = layout.move(focus, move, rows.size)
        keepFocusVisible()
        invalidate()
        return true
    }

    /** Vrai entre l'appui et le relâchement de OK sur le guide (un relâchement venu d'ailleurs est ignoré). */
    private var centerDown = false

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER) return super.onKeyLongPress(keyCode, event)
        if (rows.isNotEmpty()) onLongPick(focus.row, layout.cellAt(focus.row, focus.time))
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER) return super.onKeyUp(keyCode, event)
        // Un appui long a déjà ouvert le menu (événement marqué « annulé ») : rien de plus.
        val wasDown = centerDown
        centerDown = false
        if (wasDown && !event.isCanceled && event.flags and KeyEvent.FLAG_CANCELED_LONG_PRESS == 0 && rows.isNotEmpty()) {
            onPick(focus.row, layout.cellAt(focus.row, focus.time))
        }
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
        // La ligne de l'heure passe sous les cases (le texte des programmes reste lisible).
        drawNowLine(canvas)
        for (row in firstRow until last) drawRow(canvas, row, headerHeight + (row - firstRow) * layout.rowHeight)
        reportFocusIfChanged()
    }

    /** Signale la case visée quand elle change, y compris quand ses programmes arrivent après coup. */
    private var lastReported: Pair<Int, Long?>? = null
    private fun reportFocusIfChanged() {
        if (rows.isEmpty()) return
        val cell = layout.cellAt(focus.row, focus.time)
        val key = focus.row to cell?.start
        if (key != lastReported) {
            lastReported = key
            post { onFocusMoved(focus.row, cell) }
        }
    }

    private fun drawTimeHeader(canvas: Canvas) {
        // Date et heure actuelles au-dessus de la colonne des chaînes (« sam. 13 déc., 19:52 »), en couleur d'accent.
        canvas.drawText(android.text.format.DateFormat.format("EEE d MMM, HH:mm", now()).toString(), 12 * density, headerHeight * 0.65f, dateText)
        var t = origin
        while (layout.xOf(t, origin) < width - channelColumn) {
            canvas.drawText(clock(t), channelColumn + layout.xOf(t, origin) + 6 * density, headerHeight * 0.65f, muted)
            t += 30 * 60_000L
        }
        canvas.drawLine(channelColumn, headerHeight - 1 * density, width.toFloat(), headerHeight - 1 * density, linePaint)
    }

    private fun drawRow(canvas: Canvas, row: Int, top: Float) {
        val bottom = top + layout.rowHeight - 4 * density
        val baseline = top + (layout.rowHeight - 4 * density) * 0.5f + text.textSize * 0.35f
        val r = rows[row]
        val playing = row == playingRow
        val rowFocused = row == focus.row
        // Ligne visée : colonne de la chaîne légèrement éclaircie.
        if (rowFocused) {
            rect.set(0f, top, channelColumn - 6 * density, bottom)
            canvas.drawRoundRect(rect, 6 * density, 6 * density, focusRowPaint)
        }
        val nameColor = if (playing) playingText else text
        canvas.drawText(r.number, 10 * density, baseline, if (playing) playingText else muted)
        // Logo dans une case sombre arrondie (proportions gardées), puis le nom de la chaîne.
        val tileLeft = 44 * density
        val tileW = 60 * density
        rect.set(tileLeft, top + 2 * density, tileLeft + tileW, bottom - 2 * density)
        canvas.drawRoundRect(rect, 5 * density, 5 * density, tilePaint)
        logoOf(row)?.let { bmp ->
            val boxW = tileW - 8 * density
            val boxH = rect.height() - 6 * density
            val scale = minOf(boxW / bmp.width, boxH / bmp.height)
            val w = bmp.width * scale
            val h = bmp.height * scale
            val left = tileLeft + (tileW - w) / 2
            val t = rect.top + (rect.height() - h) / 2
            logoRect.set(left, t, left + w, t + h)
            canvas.drawBitmap(bmp, null, logoRect, logoPaint)
        }
        val nameLeft = tileLeft + tileW + 10 * density
        canvas.drawText(ellipsize(r.name, nameColor, channelColumn - nameLeft - 28 * density), nameLeft, baseline, nameColor)
        if (playing) canvas.drawText("▶", channelColumn - 24 * density, baseline, playingText)

        val nowMs = now()
        val cells = programsOf(row).filter { cell ->
            val left = channelColumn + layout.xOf(cell.start, origin)
            left + layout.widthOf(cell) >= channelColumn && left <= width
        }
        // Aucune information pour cette chaîne : une seule case « Pas d'information » sur toute la largeur,
        // ou, sur la ligne visée, une case d'une demi-heure à l'heure visée (blanche, comme toute case choisie).
        if (cells.isEmpty() || (rowFocused && layout.cellAt(row, focus.time) == null)) {
            if (rowFocused) {
                val left = channelColumn + layout.xOf(focus.time - focus.time % (30 * 60_000L), origin)
                rect.set(maxOf(left, channelColumn) + 2 * density, top, minOf(left + 30 * layout.pixelsPerMinute, width.toFloat()) - 2 * density, bottom)
                canvas.drawRoundRect(rect, 6 * density, 6 * density, focusPaint)
                canvas.drawText(ellipsize("Pas d'information", textOnFocus, rect.width() - 20 * density), rect.left + 10 * density, baseline, textOnFocus)
            } else {
                rect.set(channelColumn + 2 * density, top, width.toFloat() - 2 * density, bottom)
                canvas.drawRoundRect(rect, 6 * density, 6 * density, pastPaint)
                canvas.drawText("Pas d'information", rect.left + 10 * density, baseline, muted)
            }
        }
        for (cell in cells) {
            val left = channelColumn + layout.xOf(cell.start, origin)
            val right = left + layout.widthOf(cell)
            val focused = rowFocused && focus.time >= cell.start && focus.time < cell.end
            rect.set(maxOf(left, channelColumn) + 2 * density, top, right - 2 * density, bottom)
            val fill = when {
                focused -> focusPaint
                cell.end <= nowMs -> pastPaint
                rowFocused -> focusRowPaint
                else -> cellPaint
            }
            canvas.drawRoundRect(rect, 6 * density, 6 * density, fill)
            val paint = if (focused) textOnFocus else if (cell.end <= nowMs) muted else text
            canvas.drawText(ellipsize(cell.title, paint, rect.width() - 20 * density), rect.left + 10 * density, baseline, paint)
        }
    }

    private fun drawNowLine(canvas: Canvas) {
        val x = channelColumn + layout.xOf(now(), origin)
        if (x < channelColumn || x > width) return
        canvas.drawLine(x, headerHeight - 4 * density, x, height.toFloat(), nowPaint)
        canvas.drawCircle(x, headerHeight - 4 * density, 3 * density, nowPaint)
    }

    /** Texte raccourci par « … » pour tenir dans `width` pixels. */
    private fun ellipsize(s: String, paint: TextPaint, width: Float): String =
        if (width <= 0) "" else TextUtils.ellipsize(s, paint, width, TextUtils.TruncateAt.END).toString()

    private fun clock(t: Long): String = android.text.format.DateFormat.format("HH:mm", t).toString()

    private companion object {
        fun alignToHalfHour(t: Long) = t - t % (30 * 60_000L)
    }
}

package com.cersat.akeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.abs

/** Строка панели (буфер обмена). */
class PanelItem(val text: String, val pinned: Boolean) {
	/** Начало текста в одну строку: в строку панели всё равно больше не влезет. */
	val line: String = text.take(300).replace('\n', ' ')
}

class KeyboardView(context: Context, private val prefs: Prefs) : View(context) {

	interface Listener {
		fun onText(text: String)
		fun onAction(kind: KeyKind)
		fun onLongAction(kind: KeyKind)
		fun onSuggestion(word: String)

		/** Свайп по буквам: trail — буквы клавиш по пути пальца. */
		fun onSwipe(trail: List<String>)

		/** Свайп по пробелу: dir = 1 вперёд, -1 назад. */
		fun onSwipeLang(dir: Int)

		/** Сдвиг курсора: dx и dy в шагах (-1, 0 или 1). */
		fun onCursor(dx: Int, dy: Int)

		fun onPanelPick(index: Int)
		fun onPanelPin(index: Int)
		fun onPanelDelete(index: Int)
		fun onPanelClear()
		fun onPanelClose()
	}

	private class Cell(val key: Key, val rect: RectF, val row: Int)

	private class Ptr(var cell: Cell, val startX: Float) {
		var longShown = false
		var consumed = false
		var alts: List<String> = emptyList()
		var sel = 0
		var popupLeft = 0f
		var popupCellW = 0f
		var popupCellH = 0f
		var popupTop = 0f
		var popupCols = 1
		var popupRows = 1
		var longRunnable: Runnable? = null
		var repeatRunnable: Runnable? = null

		var trailValid = false
		val trail = ArrayList<String>()
		var swiping = false
		val pts = ArrayList<Float>()
		var spaceX = startX
		var cursorMode = false
		var curX = 0f
		var curY = 0f
		var lastX = startX
		var lastY = 0f
		var langDone = false
	}

	var listener: Listener? = null

	var layout: LayoutDef = Layouts.all.first()
	var page = 0
	var shiftState = 0 // 0 выкл, 1 одна буква, 2 caps
	var enterLabel: String? = null

	private var theme = Theme.of(prefs)
	private var rows: List<Row> = emptyList()
	private val cells = ArrayList<Cell>()
	private val barCells = ArrayList<Cell>()
	private var suggestions: List<String> = emptyList()
	private val pointers = HashMap<Int, Ptr>()
	private val handler = Handler(Looper.getMainLooper())
	private var navInset = 0

	private val d = resources.displayMetrics.density
	// размеры берутся из настроек в loadDims()
	private var barH = 44f * d
	private var gap = 1.5f * d
	private var radius = 6f * d
	private var padSide = 3f * d
	private var padBottom = 6f * d
	private val toggleW = 38f * d
	private var barButtons = 0

	private fun loadDims() {
		barH = if (prefs.showBar) prefs.barHeight * d else 0f
		gap = prefs.keyGap / 10f * d
		radius = prefs.keyRadius * d
		padSide = prefs.sidePadding * d
		padBottom = prefs.bottomPadding * d
	}

	private val rectBg = RectF()
	private val tmp = RectF()
	private val path = Path()

	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
	private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
	private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeCap = Paint.Cap.ROUND
		strokeJoin = Paint.Join.ROUND
	}

	private var vibrator: Vibrator? = null
	private val sounds = KeySounds(context)
	private var face: Typeface = Typeface.DEFAULT
	/** Шрифт букв на клавишах (может быть жирным). */
	private var keyFace: Typeface = Typeface.DEFAULT
	private var keyFakeBold = false
	private var geoFace: Typeface? = null

	// ---------- панель (буфер обмена) ----------

	private var panelItems: List<PanelItem>? = null
	private var panelTitle = ""
	private var panelScroll = 0f
	private var panelBar = false
	private var pActive = false
	private var pDownX = 0f
	private var pDownY = 0f
	private var pLastY = 0f
	private var pScrolled = false
	private val headerH = 40f * d
	private val rowH = 44f * d
	private val abcRect = RectF()
	private val clearRect = RectF()

	val panelOpen: Boolean get() = panelItems != null

	fun showPanel(title: String, items: List<PanelItem>) {
		closeEmoji()
		panelTitle = title
		panelItems = items
		panelScroll = 0f
		invalidate()
	}

	fun setPanelItems(items: List<PanelItem>) {
		panelItems = items
		panelScroll = panelScroll.coerceIn(0f, maxScroll())
		invalidate()
	}

	fun hidePanel() {
		panelItems = null
		closeEmoji()
		invalidate()
	}

	private fun panelBottom() = height - navInset - padBottom
	private fun listTop() = barH + headerH
	private fun maxScroll(): Float {
		val n = panelItems?.size ?: 0
		return maxOf(0f, n * rowH - (panelBottom() - listTop()))
	}

	init {
		rebuild()
	}

	private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

	private fun keyHeight() = 48f * d * prefs.height / 100f

	fun setSuggestions(list: List<String>) {
		if (list == suggestions) return
		suggestions = list
		layoutBar()
		invalidate()
	}

	fun rebuild() {
		theme = Theme.of(prefs)
		loadDims()
		val o = BuildOptions(
			numberRow = prefs.numberRow,
			showHardSign = prefs.showHardSign,
			langButton = prefs.langButton,
			longSymbols = prefs.longPressSymbols,
			numRowHf = prefs.numRowHeight / 100f,
			bottomHf = prefs.bottomRowHeight / 100f,
			commaKey = prefs.commaKey,
			periodKey = prefs.periodKey,
			spaceScale = prefs.spaceWidth / 100f,
			emojiKey = prefs.emojiKey,
		)
		face = faceFor(layout)
		val geo = layout.id == "ka"
		keyFace = if (prefs.boldKeys && !geo) Typeface.create(face, Typeface.BOLD) else face
		// грузинский шрифт без жирного начертания: жирность рисуем сами
		keyFakeBold = prefs.boldKeys && geo
		rows = KeyboardBuilder.build(layout, page, o)
		layoutCells()
		requestLayout()
		invalidate()
	}

	/** Для грузинской раскладки берём обычное начертание Noto Sans Georgian: системный запасной шрифт рисует жирно. */
	private fun faceFor(l: LayoutDef): Typeface {
		if (l.id != "ka") return when (prefs.font) {
			"condensed" -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
			"serif" -> Typeface.SERIF
			"mono" -> Typeface.MONOSPACE
			else -> Typeface.DEFAULT
		}
		var g = geoFace
		if (g == null) {
			g = try {
				if (Build.VERSION.SDK_INT >= 26) {
					Typeface.Builder(context.assets, "fonts/NotoSansGeorgian.ttf")
						.setFontVariationSettings("'wght' 400")
						.build()
				} else {
					Typeface.createFromAsset(context.assets, "fonts/NotoSansGeorgian.ttf")
				}
			} catch (e: Exception) {
				null
			}
			geoFace = g
		}
		return g ?: Typeface.DEFAULT
	}

	override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
		@Suppress("DEPRECATION")
		val b = insets.systemWindowInsetBottom
		if (b != navInset) {
			navInset = b
			requestLayout()
		}
		return insets
	}

	override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
		val w = MeasureSpec.getSize(widthMeasureSpec)
		val h = barH + rows.sumOf { it.hf.toDouble() }.toFloat() * keyHeight() + padBottom + navInset
		setMeasuredDimension(w, h.toInt())
	}

	override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
		layoutCells()
	}

	private fun layoutCells() {
		cells.clear()
		val w = width.toFloat()
		if (w <= 0f) return
		val kh = keyHeight()
		val usable = w - 2 * padSide
		var y = barH
		for ((r, row) in rows.withIndex()) {
			val rh = kh * row.hf
			val total = row.keys.sumOf { it.weight.toDouble() }.toFloat()
			var x = padSide
			for (k in row.keys) {
				val kw = usable * k.weight / total
				cells.add(Cell(k, RectF(x, y, x + kw, y + rh), r))
				x += kw
			}
			y += rh
		}
		layoutBar()
		emojiDirty = true
	}

	private fun layoutBar() {
		barCells.clear()
		val w = width.toFloat()
		if (w <= 0f) return
		barButtons = 0
		if (barH <= 0f) return
		var x = w - padSide
		val buttons = listOfNotNull(
			KeyKind.CLOSE.takeIf { prefs.barClose },
			KeyKind.SETTINGS.takeIf { prefs.barSettings },
			KeyKind.CLIP.takeIf { prefs.barClip },
		)
		for (kind in buttons) {
			barCells.add(Cell(Key(kind), RectF(x - toggleW, 0f, x, barH), -1))
			x -= toggleW
		}
		barButtons = buttons.size
		val left = padSide
		val area = x - left
		if (suggestions.isNotEmpty()) {
			val cw = area / suggestions.size
			for ((i, s) in suggestions.withIndex()) {
				barCells.add(Cell(Key(KeyKind.SUGGEST, s), RectF(left + i * cw, 0f, left + (i + 1) * cw, barH), -1))
			}
		}
	}

	// ---------- отрисовка ----------

	override fun onDraw(canvas: Canvas) {
		canvas.drawColor(theme.bg)
		textPaint.typeface = face
		textPaint.isFakeBoldText = false
		drawBar(canvas)
		if (emojiOpen) {
			drawEmoji(canvas)
			return
		}
		if (panelItems != null) {
			drawPanel(canvas)
			return
		}

		val down = pointers.values.map { it.cell }
		for (c in cells) {
			if (c.key.kind == KeyKind.SPACER) continue
			tmp.set(c.rect.left + gap, c.rect.top + gap, c.rect.right - gap, c.rect.bottom - gap)
			val isFn = c.key.kind != KeyKind.CHAR && c.key.kind != KeyKind.SPACE
			val pressed = down.any { it === c }
			paint.color = when {
				pressed -> theme.pressed
				c.key.kind == KeyKind.ENTER -> theme.accent
				isFn -> theme.fn
				else -> theme.key
			}
			canvas.drawRoundRect(tmp, radius, radius, paint)
			drawKeyContent(canvas, c, tmp)
		}

		for (p in pointers.values) {
			if (p.swiping) {
				if (prefs.swipeTrail) drawTrail(canvas, p)
			}
			else if (p.longShown) drawAltPopup(canvas, p)
			else if (prefs.preview && p.cell.row >= 0 && p.cell.key.kind == KeyKind.CHAR) drawPreview(canvas, p.cell)
		}
	}

	private fun drawBar(canvas: Canvas) {
		if (barH <= 0f) return
		val pressed = pointers.values.map { it.cell.key }
		if (suggestions.isEmpty() && prefs.barLabel) {
			textPaint.color = theme.dim
			textPaint.textSize = sp(13f) * prefs.barTextSize / 100f
			textPaint.textAlign = Paint.Align.LEFT
			textPaint.typeface = face
			canvas.drawText(layout.name, padSide + 8f * d, barH / 2f + textPaint.textSize / 3f, textPaint)
			textPaint.textAlign = Paint.Align.CENTER
		}
		for ((i, c) in barCells.withIndex()) {
			val k = c.key
			val isPressed = pressed.any { it === k }
			when (k.kind) {
				KeyKind.SUGGEST -> {
					if (isPressed) {
						tmp.set(c.rect.left + gap, c.rect.top + 4f * d, c.rect.right - gap, c.rect.bottom - 4f * d)
						paint.color = theme.pressed
						canvas.drawRoundRect(tmp, radius, radius, paint)
					}
					textPaint.color = if (i == barButtons) theme.text else theme.dim
					textPaint.textSize = sp(16f) * prefs.barTextSize / 100f
					textPaint.typeface = face
					canvas.drawText(fit(k.label, c.rect.width() - 8f * d), c.rect.centerX(), barH / 2f + textPaint.textSize * 0.35f, textPaint)
					textPaint.typeface = face
					if (i > barButtons) {
						stroke.color = theme.dim
						stroke.strokeWidth = 1f * d
						canvas.drawLine(c.rect.left, barH * 0.28f, c.rect.left, barH * 0.72f, stroke)
					}
				}
				KeyKind.CLIP -> drawClip(canvas, c.rect.centerX(), c.rect.centerY(), 7f * d, if (panelOpen) theme.accent else if (isPressed) theme.text else theme.dim)
				KeyKind.CLOSE -> drawClose(canvas, c.rect.centerX(), c.rect.centerY(), 7f * d, if (isPressed) theme.text else theme.dim)
				KeyKind.SETTINGS -> drawGear(canvas, c.rect.centerX(), c.rect.centerY(), 8f * d, if (isPressed) theme.text else theme.dim)
				else -> Unit
			}
		}
	}

	private fun fit(s: String, maxW: Float): String {
		if (textPaint.measureText(s) <= maxW) return s
		val n = textPaint.breakText(s, true, maxW - textPaint.measureText("…"), null)
		return s.substring(0, n.coerceIn(1, s.length)) + "…"
	}

	private fun label(k: Key): String =
		if (k.letter && page == 0 && shiftState != 0) layout.shifted(k.label) else k.label

	private fun drawKeyContent(canvas: Canvas, c: Cell, r: RectF) {
		val k = c.key
		val cx = r.centerX()
		val cy = r.centerY()
		val icon = minOf(r.width(), r.height()) * 0.22f
		val ts = prefs.keyTextSize / 100f
		when (k.kind) {
			KeyKind.CHAR -> {
				textPaint.color = theme.text
				textPaint.textSize = sp(if (k.letter || k.label.length == 1) 22f else 18f) * ts
				textPaint.typeface = keyFace
				textPaint.isFakeBoldText = keyFakeBold
				canvas.drawText(label(k), cx, cy + textPaint.textSize * 0.35f, textPaint)
				textPaint.typeface = face
				textPaint.isFakeBoldText = false
				if (prefs.hints && k.alts.isNotEmpty() && r.height() > 30f * d) {
					textPaint.color = theme.dim
					textPaint.textSize = sp(10f) * prefs.hintTextSize / 100f
					val h = k.hint ?: k.alts[0]
					val hint = if (k.letter && shiftState != 0) layout.shifted(h) else h
					canvas.drawText(hint, r.right - 9f * d, r.top + 13f * d, textPaint)
				}
			}
			KeyKind.SPACE -> if (prefs.spaceLabel) {
				textPaint.color = theme.dim
				textPaint.textSize = sp(12f) * ts
				canvas.drawText(layout.name, cx, cy + textPaint.textSize * 0.35f, textPaint)
			}
			KeyKind.SYMBOLS, KeyKind.PAGE -> {
				textPaint.color = theme.text
				textPaint.textSize = sp(15f) * ts
				canvas.drawText(k.label, cx, cy + textPaint.textSize * 0.35f, textPaint)
			}
			KeyKind.SHIFT -> drawShift(canvas, cx, cy, icon, shiftState)
			KeyKind.DEL -> drawBackspace(canvas, cx, cy, icon)
			KeyKind.LANG -> drawGlobe(canvas, cx, cy, icon * 0.95f)
			KeyKind.EMOJI -> drawSmiley(canvas, cx, cy, icon * 0.95f, theme.text)
			KeyKind.ENTER -> {
				val t = enterLabel
				if (t != null) {
					textPaint.color = theme.onAccent
					textPaint.textSize = sp(14f) * ts
					canvas.drawText(t, cx, cy + textPaint.textSize * 0.35f, textPaint)
				} else drawEnter(canvas, cx, cy, icon)
			}
			else -> Unit
		}
	}

	private fun drawTrail(canvas: Canvas, p: Ptr) {
		if (p.pts.size < 4) return
		path.reset()
		path.moveTo(p.pts[0], p.pts[1])
		var i = 2
		while (i + 1 < p.pts.size) {
			path.lineTo(p.pts[i], p.pts[i + 1])
			i += 2
		}
		stroke.color = theme.accent
		stroke.strokeWidth = prefs.trailWidth * d
		stroke.alpha = (prefs.trailOpacity.coerceIn(10, 100) * 255 / 100)
		canvas.drawPath(path, stroke)
		stroke.alpha = 255
	}

	private fun drawPreview(canvas: Canvas, c: Cell) {
		val ps = prefs.previewSize / 100f
		val w = c.rect.width() * 1.25f * ps
		val h = keyHeight() * 1.15f * ps
		var left = c.rect.centerX() - w / 2f
		left = maxOf(2f * d, minOf(left, width - w - 2f * d))
		val top = maxOf(0f, c.rect.top - h - 2f * d)
		tmp.set(left, top, left + w, top + h)
		paint.color = theme.popup
		canvas.drawRoundRect(tmp, radius * 1.5f, radius * 1.5f, paint)
		textPaint.color = theme.text
		textPaint.textSize = sp(30f) * ps
		textPaint.typeface = keyFace
		textPaint.isFakeBoldText = keyFakeBold
		canvas.drawText(label(c.key), tmp.centerX(), tmp.centerY() + textPaint.textSize * 0.35f, textPaint)
		textPaint.typeface = face
		textPaint.isFakeBoldText = false
	}

	private fun drawAltPopup(canvas: Canvas, p: Ptr) {
		val cw = p.popupCellW
		val ch = p.popupCellH
		rectBg.set(p.popupLeft, p.popupTop, p.popupLeft + cw * p.popupCols, p.popupTop + ch * p.popupRows)
		paint.color = theme.popup
		canvas.drawRoundRect(rectBg, radius * 1.5f, radius * 1.5f, paint)
		for ((i, a) in p.alts.withIndex()) {
			val col = i % p.popupCols
			val row = i / p.popupCols
			val l = p.popupLeft + col * cw
			val t = p.popupTop + row * ch
			if (i == p.sel) {
				tmp.set(l + 3f * d, t + 3f * d, l + cw - 3f * d, t + ch - 3f * d)
				paint.color = theme.accent
				canvas.drawRoundRect(tmp, radius, radius, paint)
			}
			textPaint.color = if (i == p.sel) theme.onAccent else theme.text
			textPaint.textSize = sp(if (p.popupRows > 1) 20f else 24f) * prefs.altPopupSize / 100f
			canvas.drawText(a, l + cw / 2f, t + ch / 2f + textPaint.textSize * 0.35f, textPaint)
		}
	}

	// ---------- иконки ----------

	private fun prep(color: Int, width: Float) {
		stroke.color = color
		stroke.strokeWidth = width
		stroke.alpha = 255
	}

	private fun drawShift(canvas: Canvas, cx: Float, cy: Float, s: Float, state: Int) {
		path.reset()
		path.moveTo(cx, cy - s)
		path.lineTo(cx + s, cy)
		path.lineTo(cx + s * 0.45f, cy)
		path.lineTo(cx + s * 0.45f, cy + s * 0.9f)
		path.lineTo(cx - s * 0.45f, cy + s * 0.9f)
		path.lineTo(cx - s * 0.45f, cy)
		path.lineTo(cx - s, cy)
		path.close()
		if (state != 0) {
			paint.color = theme.accent
			canvas.drawPath(path, paint)
		} else {
			prep(theme.text, 2f * d)
			canvas.drawPath(path, stroke)
		}
		if (state == 2) {
			prep(theme.accent, 2.5f * d)
			canvas.drawLine(cx - s * 0.6f, cy + s * 1.3f, cx + s * 0.6f, cy + s * 1.3f, stroke)
		}
	}

	private fun drawBackspace(canvas: Canvas, cx: Float, cy: Float, s: Float) {
		prep(theme.text, 2f * d)
		path.reset()
		path.moveTo(cx - s * 1.2f, cy)
		path.lineTo(cx - s * 0.5f, cy - s * 0.8f)
		path.lineTo(cx + s * 1.2f, cy - s * 0.8f)
		path.lineTo(cx + s * 1.2f, cy + s * 0.8f)
		path.lineTo(cx - s * 0.5f, cy + s * 0.8f)
		path.close()
		canvas.drawPath(path, stroke)
		canvas.drawLine(cx - s * 0.1f, cy - s * 0.35f, cx + s * 0.7f, cy + s * 0.35f, stroke)
		canvas.drawLine(cx - s * 0.1f, cy + s * 0.35f, cx + s * 0.7f, cy - s * 0.35f, stroke)
	}

	private fun drawEnter(canvas: Canvas, cx: Float, cy: Float, s: Float) {
		prep(theme.onAccent, 2.2f * d)
		path.reset()
		path.moveTo(cx + s, cy - s * 0.8f)
		path.lineTo(cx + s, cy + s * 0.2f)
		path.lineTo(cx - s, cy + s * 0.2f)
		canvas.drawPath(path, stroke)
		path.reset()
		path.moveTo(cx - s * 0.45f, cy - s * 0.35f)
		path.lineTo(cx - s, cy + s * 0.2f)
		path.lineTo(cx - s * 0.45f, cy + s * 0.75f)
		canvas.drawPath(path, stroke)
	}

	private fun drawGlobe(canvas: Canvas, cx: Float, cy: Float, s: Float) {
		prep(theme.text, 1.8f * d)
		canvas.drawCircle(cx, cy, s, stroke)
		canvas.drawLine(cx - s, cy, cx + s, cy, stroke)
		tmp.set(cx - s * 0.45f, cy - s, cx + s * 0.45f, cy + s)
		canvas.drawOval(tmp, stroke)
	}

	private fun drawPanel(canvas: Canvas) {
		val items = panelItems ?: return
		val top = barH
		val bottom = panelBottom()
		textPaint.color = theme.dim
		textPaint.textSize = sp(13f)
		textPaint.textAlign = Paint.Align.LEFT
		canvas.drawText(panelTitle, padSide + 8f * d, top + headerH / 2f + textPaint.textSize / 3f, textPaint)
		textPaint.textAlign = Paint.Align.CENTER
		abcRect.set(width - padSide - 64f * d, top + 4f * d, width - padSide, top + headerH - 4f * d)
		clearRect.set(abcRect.left - 100f * d, top + 4f * d, abcRect.left - 6f * d, top + headerH - 4f * d)
		for ((r, name) in listOf(abcRect to "ABC", clearRect to "Очистить")) {
			paint.color = theme.fn
			canvas.drawRoundRect(r, radius, radius, paint)
			textPaint.color = theme.text
			textPaint.textSize = sp(13f)
			canvas.drawText(name, r.centerX(), r.centerY() + textPaint.textSize * 0.35f, textPaint)
		}
		canvas.save()
		canvas.clipRect(0f, listTop(), width.toFloat(), bottom)
		if (items.isEmpty()) {
			textPaint.color = theme.dim
			textPaint.textSize = sp(14f)
			canvas.drawText("Пока пусто", width / 2f, listTop() + 40f * d, textPaint)
		}
		for ((i, item) in items.withIndex()) {
			val y = listTop() + i * rowH - panelScroll
			if (y + rowH < listTop() || y > bottom) continue
			tmp.set(padSide, y + gap, width - padSide, y + rowH - gap)
			paint.color = theme.key
			canvas.drawRoundRect(tmp, radius, radius, paint)
			val cy = tmp.centerY()
			val px = padSide + 22f * d
			if (item.pinned) {
				paint.color = theme.accent
				canvas.drawCircle(px, cy, 6f * d, paint)
			} else {
				prep(theme.dim, 1.6f * d)
				canvas.drawCircle(px, cy, 6f * d, stroke)
			}
			textPaint.color = theme.text
			textPaint.textSize = sp(15f)
			textPaint.textAlign = Paint.Align.LEFT
			canvas.drawText(fit(item.line, width - 2 * padSide - 100f * d), padSide + 44f * d, cy + textPaint.textSize * 0.35f, textPaint)
			textPaint.textAlign = Paint.Align.CENTER
			prep(theme.dim, 2f * d)
			val xx = width - padSide - 22f * d
			val s = 5f * d
			canvas.drawLine(xx - s, cy - s, xx + s, cy + s, stroke)
			canvas.drawLine(xx - s, cy + s, xx + s, cy - s, stroke)
		}
		canvas.restore()
	}

	private fun panelTouch(e: MotionEvent): Boolean {
		when (e.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				pActive = true
				pDownX = e.x
				pDownY = e.y
				pLastY = e.y
				pScrolled = false
			}
			MotionEvent.ACTION_MOVE -> if (pActive) {
				// дрожание пальца при нажатии не считается прокруткой, а без прокрутки нечего и отменять
				if (!pScrolled && maxScroll() > 0f && abs(e.y - pDownY) > 16f * d) {
					pScrolled = true
					pLastY = e.y
				}
				if (pScrolled) {
					panelScroll = (panelScroll - (e.y - pLastY)).coerceIn(0f, maxScroll())
					invalidate()
				}
				pLastY = e.y
			}
			MotionEvent.ACTION_UP -> {
				// нажатие считается по точке касания, а не отпускания: палец мог съехать на соседнюю строку
				if (pActive && !pScrolled) panelTap(pDownX, pDownY)
				pActive = false
			}
			MotionEvent.ACTION_CANCEL -> pActive = false
		}
		return true
	}

	private fun panelTap(x: Float, y: Float) {
		if (y < listTop()) {
			if (abcRect.contains(x, y)) listener?.onPanelClose()
			else if (clearRect.contains(x, y)) listener?.onPanelClear()
			return
		}
		val idx = ((y - listTop() + panelScroll) / rowH).toInt()
		val n = panelItems?.size ?: 0
		if (idx !in 0 until n) return
		feedback(KeyKind.CHAR)
		when {
			x < padSide + 44f * d -> listener?.onPanelPin(idx)
			x > width - padSide - 56f * d -> listener?.onPanelDelete(idx)
			else -> listener?.onPanelPick(idx)
		}
	}

	private fun drawClip(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
		prep(color, 2f * d)
		tmp.set(cx - s * 0.85f, cy - s * 0.8f, cx + s * 0.85f, cy + s * 1.15f)
		canvas.drawRoundRect(tmp, 3f * d, 3f * d, stroke)
		paint.color = color
		tmp.set(cx - s * 0.4f, cy - s * 1.15f, cx + s * 0.4f, cy - s * 0.5f)
		canvas.drawRoundRect(tmp, 2f * d, 2f * d, paint)
	}

	private fun enterCursor(p: Ptr, x: Float, y: Float) {
		p.cursorMode = true
		p.consumed = true
		p.curX = x
		p.curY = y
		feedback(KeyKind.SPACE)
		invalidate()
	}

	private fun spaceMove(p: Ptr, x: Float, y: Float) {
		p.lastX = x
		p.lastY = y
		if (p.cursorMode) {
			val sx = prefs.cursorStepX * d
			val sy = prefs.cursorStepY * d
			while (x - p.curX >= sx) { listener?.onCursor(1, 0); p.curX += sx }
			while (p.curX - x >= sx) { listener?.onCursor(-1, 0); p.curX -= sx }
			while (y - p.curY >= sy) { listener?.onCursor(0, 1); p.curY += sy }
			while (p.curY - y >= sy) { listener?.onCursor(0, -1); p.curY -= sy }
			return
		}
		val dx = x - p.spaceX
		if (abs(dx) > 10f * d) {
			if (prefs.langSwipe) {
				p.longRunnable?.let { handler.removeCallbacks(it) }
				p.longRunnable = null
				if (!p.langDone && abs(dx) > prefs.langSwipeDistance * d) {
					p.consumed = true
					p.langDone = true
					listener?.onSwipeLang(if (dx > 0) 1 else -1)
					feedback(KeyKind.SPACE)
					invalidate()
				}
			} else if (prefs.cursorSwipe) {
				enterCursor(p, x, y)
			}
		}
	}

	private fun drawClose(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
		prep(color, 2.2f * d)
		path.reset()
		path.moveTo(cx - s, cy - s * 0.45f)
		path.lineTo(cx, cy + s * 0.55f)
		path.lineTo(cx + s, cy - s * 0.45f)
		canvas.drawPath(path, stroke)
		canvas.drawLine(cx - s, cy + s * 1.1f, cx + s, cy + s * 1.1f, stroke)
	}

	private fun drawGear(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
		prep(color, 2f * d)
		canvas.drawCircle(cx, cy, s * 0.55f, stroke)
		for (i in 0 until 8) {
			val a = Math.toRadians(i * 45.0)
			val c = Math.cos(a).toFloat()
			val sn = Math.sin(a).toFloat()
			canvas.drawLine(cx + c * s * 0.8f, cy + sn * s * 0.8f, cx + c * s * 1.2f, cy + sn * s * 1.2f, stroke)
		}
	}

	// ---------- панель эмодзи ----------

	private class EmojiCell(val text: String, val x: Float, val y: Float)

	private var emojiOpen = false
	private var emojiDirty = true
	/** Категория 0 — недавние, дальше категории из EmojiData. */
	private var emojiGroups: List<List<String>> = emptyList()
	private val emojiCells = ArrayList<EmojiCell>()
	private val emojiHeaders = ArrayList<Pair<String, Float>>()
	private var sectionTop = FloatArray(0)
	private var emojiContentH = 0f
	private var emojiCellW = 0f
	private var emojiCellH = 0f
	private var emojiScroll = 0f
	private var eActive = false
	private var eDownY = 0f
	private var eLastY = 0f
	private var eScrolled = false
	private var eDelRepeat: Runnable? = null
	private val tabH = 44f * d
	private val sectionH = 26f * d
	private val stripSideW = 56f * d
	private val recentMax = 32

	fun showEmoji() {
		panelItems = null
		val recent = prefs.emojiRecent.split('\n').filter { it.isNotEmpty() }
		emojiGroups = listOf(recent) + EmojiData.groups(context)
		emojiOpen = true
		emojiDirty = true
		emojiScroll = 0f
		invalidate()
	}

	private fun closeEmoji() {
		if (!emojiOpen) return
		emojiOpen = false
		eActive = false
		stopEmojiDel()
	}

	private fun gridBottom() = panelBottom() - tabH

	private fun emojiMaxScroll() = maxOf(0f, emojiContentH - (gridBottom() - barH))

	private fun emojiLayout() {
		emojiDirty = false
		emojiCells.clear()
		emojiHeaders.clear()
		sectionTop = FloatArray(emojiGroups.size)
		val usable = width - 2 * padSide
		if (usable <= 0f) return
		val cols = maxOf(6, (usable / (44f * d)).toInt())
		emojiCellW = usable / cols
		emojiCellH = emojiCellW.coerceIn(40f * d, 54f * d)
		var y = 0f
		for ((g, list) in emojiGroups.withIndex()) {
			sectionTop[g] = y
			if (list.isEmpty()) continue
			emojiHeaders.add((if (g == 0) "Недавние" else EmojiData.NAMES[g - 1]) to y)
			y += sectionH
			for ((i, e) in list.withIndex()) {
				emojiCells.add(EmojiCell(e, padSide + (i % cols) * emojiCellW, y + (i / cols) * emojiCellH))
			}
			y += ((list.size + cols - 1) / cols) * emojiCellH
		}
		emojiContentH = y
		emojiScroll = emojiScroll.coerceIn(0f, emojiMaxScroll())
	}

	/** Категория, которая сейчас вверху списка. */
	private fun currentSection(): Int {
		var cur = 0
		for (g in sectionTop.indices) if (emojiGroups[g].isNotEmpty() && sectionTop[g] <= emojiScroll + 1f) cur = g
		if (emojiScroll >= emojiMaxScroll() - 1f) {
			// в самом низу подсвечиваем последнюю непустую
			for (g in sectionTop.indices.reversed()) if (emojiGroups[g].isNotEmpty() && sectionTop[g] >= emojiScroll) return g
		}
		return cur
	}

	private fun drawEmoji(canvas: Canvas) {
		if (emojiDirty) emojiLayout()
		val top = barH
		val bottom = gridBottom()
		canvas.save()
		canvas.clipRect(0f, top, width.toFloat(), bottom)
		textPaint.typeface = Typeface.DEFAULT
		textPaint.textAlign = Paint.Align.LEFT
		textPaint.color = theme.dim
		textPaint.textSize = sp(12f)
		for ((name, hy) in emojiHeaders) {
			val y = top + hy - emojiScroll
			if (y + sectionH < top || y > bottom) continue
			canvas.drawText(name, padSide + 8f * d, y + sectionH * 0.7f, textPaint)
		}
		textPaint.textAlign = Paint.Align.CENTER
		textPaint.color = theme.text
		textPaint.textSize = emojiCellH * 0.55f
		for (c in emojiCells) {
			val y = top + c.y - emojiScroll
			if (y + emojiCellH < top || y > bottom) continue
			canvas.drawText(c.text, c.x + emojiCellW / 2f, y + emojiCellH / 2f + textPaint.textSize * 0.35f, textPaint)
		}
		canvas.restore()
		textPaint.typeface = face

		// нижняя полоса: ABC, категории, стереть
		val sy = bottom
		tmp.set(padSide + gap, sy + 4f * d, padSide + stripSideW - gap, sy + tabH - 4f * d)
		paint.color = theme.fn
		canvas.drawRoundRect(tmp, radius, radius, paint)
		textPaint.color = theme.text
		textPaint.textSize = sp(13f)
		canvas.drawText("ABC", tmp.centerX(), tmp.centerY() + textPaint.textSize * 0.35f, textPaint)
		tmp.set(width - padSide - stripSideW + gap, sy + 4f * d, width - padSide - gap, sy + tabH - 4f * d)
		paint.color = if (eDelRepeat != null) theme.pressed else theme.fn
		canvas.drawRoundRect(tmp, radius, radius, paint)
		drawBackspace(canvas, tmp.centerX(), tmp.centerY(), 7f * d)
		val n = emojiGroups.size
		if (n == 0) return
		val tl = padSide + stripSideW
		val tw = (width - 2 * padSide - 2 * stripSideW) / n
		val cur = currentSection()
		for (g in 0 until n) {
			val cx = tl + tw * (g + 0.5f)
			val cy = sy + tabH / 2f
			val col = if (g == cur) theme.accent else theme.dim
			if (g == cur) {
				prep(theme.accent, 2f * d)
				canvas.drawLine(cx - tw * 0.3f, sy + tabH - 3f * d, cx + tw * 0.3f, sy + tabH - 3f * d, stroke)
			}
			drawCategory(canvas, g, cx, cy, minOf(tw * 0.3f, 9f * d), col)
		}
	}

	private fun emojiTouch(e: MotionEvent): Boolean {
		val bottom = gridBottom()
		when (e.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				eActive = true
				eDownY = e.y
				eLastY = e.y
				eScrolled = false
				if (e.y >= bottom && e.x > width - padSide - stripSideW) {
					eActive = false
					feedback(KeyKind.DEL)
					listener?.onAction(KeyKind.DEL)
					val r = object : Runnable {
						override fun run() {
							listener?.onAction(KeyKind.DEL)
							feedback(KeyKind.DEL, prefs.delRepeatSound, prefs.delRepeatVibration)
							handler.postDelayed(this, prefs.delRepeatInterval.toLong())
						}
					}
					eDelRepeat = r
					handler.postDelayed(r, prefs.delRepeatDelay.toLong())
					invalidate()
				}
			}
			MotionEvent.ACTION_MOVE -> if (eActive && eDownY < bottom) {
				if (abs(e.y - eDownY) > 8f * d) eScrolled = true
				if (eScrolled) {
					emojiScroll = (emojiScroll - (e.y - eLastY)).coerceIn(0f, emojiMaxScroll())
					invalidate()
				}
				eLastY = e.y
			}
			MotionEvent.ACTION_UP -> {
				if (eActive && !eScrolled) emojiTap(e.x, e.y)
				eActive = false
				stopEmojiDel()
			}
			MotionEvent.ACTION_CANCEL -> {
				eActive = false
				stopEmojiDel()
			}
		}
		return true
	}

	private fun stopEmojiDel() {
		eDelRepeat?.let { handler.removeCallbacks(it) }
		if (eDelRepeat != null) invalidate()
		eDelRepeat = null
	}

	private fun emojiTap(x: Float, y: Float) {
		if (emojiDirty) emojiLayout()
		val bottom = gridBottom()
		if (y >= bottom) {
			if (x < padSide + stripSideW) {
				feedback(KeyKind.CHAR)
				listener?.onPanelClose()
				return
			}
			val n = emojiGroups.size
			if (n == 0) return
			val tw = (width - 2 * padSide - 2 * stripSideW) / n
			val g = ((x - padSide - stripSideW) / tw).toInt()
			if (g !in 0 until n) return
			feedback(KeyKind.CHAR)
			emojiScroll = sectionTop[g].coerceIn(0f, emojiMaxScroll())
			invalidate()
			return
		}
		val cy = y - barH + emojiScroll
		val c = emojiCells.firstOrNull { x >= it.x && x < it.x + emojiCellW && cy >= it.y && cy < it.y + emojiCellH } ?: return
		feedback(KeyKind.CHAR)
		// недавние обновляются в памяти сразу, а на экране - при следующем открытии, чтобы сетка не прыгала
		val recent = prefs.emojiRecent.split('\n').filter { it.isNotEmpty() && it != c.text }
		prefs.emojiRecent = (listOf(c.text) + recent).take(recentMax).joinToString("\n")
		listener?.onText(c.text)
	}

	// ---------- иконки эмодзи ----------

	private fun drawSmiley(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
		prep(color, 1.8f * d)
		canvas.drawCircle(cx, cy, s, stroke)
		paint.color = color
		canvas.drawCircle(cx - s * 0.35f, cy - s * 0.25f, s * 0.13f, paint)
		canvas.drawCircle(cx + s * 0.35f, cy - s * 0.25f, s * 0.13f, paint)
		tmp.set(cx - s * 0.5f, cy - s * 0.35f, cx + s * 0.5f, cy + s * 0.55f)
		canvas.drawArc(tmp, 25f, 130f, false, stroke)
	}

	/** Значок категории: 0 недавние, дальше по EmojiData.NAMES. */
	private fun drawCategory(canvas: Canvas, g: Int, cx: Float, cy: Float, s: Float, color: Int) {
		prep(color, 1.7f * d)
		paint.color = color
		when (g) {
			0 -> { // часы
				canvas.drawCircle(cx, cy, s, stroke)
				canvas.drawLine(cx, cy, cx, cy - s * 0.6f, stroke)
				canvas.drawLine(cx, cy, cx + s * 0.45f, cy + s * 0.2f, stroke)
			}
			1 -> drawSmiley(canvas, cx, cy, s, color)
			2 -> { // человек
				canvas.drawCircle(cx, cy - s * 0.45f, s * 0.38f, stroke)
				tmp.set(cx - s * 0.8f, cy + s * 0.15f, cx + s * 0.8f, cy + s * 1.6f)
				canvas.drawArc(tmp, 180f, 180f, false, stroke)
			}
			3 -> { // лист
				path.reset()
				path.moveTo(cx - s * 0.8f, cy + s * 0.8f)
				path.quadTo(cx - s * 0.9f, cy - s * 0.9f, cx + s * 0.85f, cy - s * 0.85f)
				path.quadTo(cx + s * 0.9f, cy + s * 0.9f, cx - s * 0.8f, cy + s * 0.8f)
				canvas.drawPath(path, stroke)
				canvas.drawLine(cx - s * 0.8f, cy + s * 0.8f, cx + s * 0.2f, cy - s * 0.2f, stroke)
			}
			4 -> { // чашка
				path.reset()
				path.moveTo(cx - s * 0.8f, cy - s * 0.4f)
				path.lineTo(cx - s * 0.65f, cy + s * 0.8f)
				path.lineTo(cx + s * 0.45f, cy + s * 0.8f)
				path.lineTo(cx + s * 0.6f, cy - s * 0.4f)
				path.close()
				canvas.drawPath(path, stroke)
				tmp.set(cx + s * 0.35f, cy - s * 0.25f, cx + s * 1.0f, cy + s * 0.45f)
				canvas.drawArc(tmp, -90f, 180f, false, stroke)
				canvas.drawLine(cx - s * 0.3f, cy - s * 0.95f, cx - s * 0.3f, cy - s * 0.65f, stroke)
				canvas.drawLine(cx + s * 0.1f, cy - s * 0.95f, cx + s * 0.1f, cy - s * 0.65f, stroke)
			}
			5 -> { // дом
				path.reset()
				path.moveTo(cx - s, cy - s * 0.05f)
				path.lineTo(cx, cy - s * 0.95f)
				path.lineTo(cx + s, cy - s * 0.05f)
				canvas.drawPath(path, stroke)
				tmp.set(cx - s * 0.7f, cy - s * 0.3f, cx + s * 0.7f, cy + s * 0.85f)
				canvas.drawRect(tmp, stroke)
			}
			6 -> { // мяч
				canvas.drawCircle(cx, cy, s, stroke)
				canvas.drawLine(cx - s, cy, cx + s, cy, stroke)
				tmp.set(cx - s * 0.5f, cy - s, cx + s * 0.5f, cy + s)
				canvas.drawOval(tmp, stroke)
			}
			7 -> { // лампочка
				canvas.drawCircle(cx, cy - s * 0.25f, s * 0.65f, stroke)
				canvas.drawLine(cx - s * 0.3f, cy + s * 0.65f, cx + s * 0.3f, cy + s * 0.65f, stroke)
				canvas.drawLine(cx - s * 0.2f, cy + s * 0.95f, cx + s * 0.2f, cy + s * 0.95f, stroke)
			}
			8 -> { // сердце
				path.reset()
				path.moveTo(cx, cy + s * 0.85f)
				path.cubicTo(cx - s * 1.4f, cy - s * 0.1f, cx - s * 0.6f, cy - s * 1.2f, cx, cy - s * 0.4f)
				path.cubicTo(cx + s * 0.6f, cy - s * 1.2f, cx + s * 1.4f, cy - s * 0.1f, cx, cy + s * 0.85f)
				canvas.drawPath(path, stroke)
			}
			else -> { // флаг
				canvas.drawLine(cx - s * 0.7f, cy - s, cx - s * 0.7f, cy + s, stroke)
				path.reset()
				path.moveTo(cx - s * 0.7f, cy - s * 0.9f)
				path.quadTo(cx, cy - s * 1.2f, cx + s * 0.8f, cy - s * 0.75f)
				path.lineTo(cx + s * 0.8f, cy + s * 0.05f)
				path.quadTo(cx, cy - s * 0.4f, cx - s * 0.7f, cy - s * 0.1f)
				canvas.drawPath(path, stroke)
			}
		}
	}

	// ---------- касания ----------

	private fun hit(x: Float, y: Float, allowBar: Boolean): Cell? {
		if (cells.isEmpty()) return null
		if (y < barH) {
			if (!allowBar) return null
			return barCells.firstOrNull { it.rect.contains(x, y) }
		}
		val cy = y.coerceIn(barH + 1f, height.toFloat() - navInset - padBottom - 1f)
		val cx = x.coerceIn(1f, width - 1f)
		var best: Cell? = null
		var bestDx = Float.MAX_VALUE
		for (c in cells) {
			if (c.key.kind == KeyKind.SPACER) continue
			if (cy < c.rect.top || cy >= c.rect.bottom) continue
			val dx = when {
				cx < c.rect.left -> c.rect.left - cx
				cx > c.rect.right -> cx - c.rect.right
				else -> 0f
			}
			if (dx < bestDx) {
				bestDx = dx
				best = c
			}
		}
		return best
	}

	override fun onTouchEvent(e: MotionEvent): Boolean {
		if (panelItems != null || emojiOpen) {
			if (e.actionMasked == MotionEvent.ACTION_DOWN) panelBar = e.y < barH
			if (!panelBar) return if (emojiOpen) emojiTouch(e) else panelTouch(e)
		}
		when (e.actionMasked) {
			MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
				val i = e.actionIndex
				onDown(e.getPointerId(i), e.getX(i), e.getY(i))
			}
			MotionEvent.ACTION_MOVE -> {
				for (i in 0 until e.pointerCount) {
					val id = e.getPointerId(i)
					for (h in 0 until e.historySize) onMove(id, e.getHistoricalX(i, h), e.getHistoricalY(i, h))
					onMove(id, e.getX(i), e.getY(i))
				}
			}
			MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
				val i = e.actionIndex
				onUp(e.getPointerId(i))
			}
			MotionEvent.ACTION_CANCEL -> cancelAll()
		}
		return true
	}

	private fun isLetterKey(c: Cell) = c.key.kind == KeyKind.CHAR && c.key.letter

	private fun onDown(id: Int, x: Float, y: Float) {
		val c = hit(x, y, true) ?: return
		val p = Ptr(c, x)
		p.lastY = y
		pointers[id] = p
		if (page == 0 && prefs.swipeTyping && isLetterKey(c)) {
			p.trailValid = true
			p.trail.add(c.key.label.lowercase())
		}
		p.pts.add(x)
		p.pts.add(y)
		feedback(c.key.kind)
		if (c.key.kind == KeyKind.DEL) {
			listener?.onAction(KeyKind.DEL)
			scheduleRepeat(p)
		} else scheduleLong(p)
		invalidate()
	}

	private fun onMove(id: Int, x: Float, y: Float) {
		val p = pointers[id] ?: return
		if (p.longShown) {
			if (p.alts.isNotEmpty()) {
				val col = ((x - p.popupLeft) / p.popupCellW).toInt().coerceIn(0, p.popupCols - 1)
				val row = ((y - p.popupTop) / p.popupCellH).toInt().coerceIn(0, p.popupRows - 1)
				val i = (row * p.popupCols + col).coerceAtMost(p.alts.size - 1)
				if (i != p.sel) {
					p.sel = i
					invalidate()
				}
			}
			return
		}
		if (p.cell.row < 0) return

		// пробел: свайп меняет язык, зажатие и движение двигает курсор
		if (p.cell.key.kind == KeyKind.SPACE && (prefs.langSwipe || prefs.cursorSwipe)) {
			spaceMove(p, x, y)
			return
		}

		val n = hit(x, y, false) ?: return
		if (p.trailValid) {
			p.pts.add(x)
			p.pts.add(y)
			if (p.pts.size > 800) {
				p.pts.removeAt(0)
				p.pts.removeAt(0)
			}
		}
		if (n !== p.cell) {
			cancelCallbacks(p)
			p.cell = n
			if (p.trailValid) {
				if (isLetterKey(n)) {
					val l = n.key.label.lowercase()
					if (p.trail.last() != l) p.trail.add(l)
					if (p.trail.size >= prefs.swipeMinKeys) p.swiping = true
				} else {
					p.trailValid = false
					p.swiping = false
				}
			}
			if (!p.swiping && n.key.kind != KeyKind.DEL) scheduleLong(p)
			invalidate()
		} else if (p.swiping) invalidate()
	}

	private fun onUp(id: Int) {
		val p = pointers.remove(id) ?: return
		cancelCallbacks(p)
		val k = p.cell.key
		if (!p.consumed) {
			if (p.swiping && p.trailValid) {
				listener?.onSwipe(p.trail.toList())
			} else if (p.longShown && p.alts.isNotEmpty()) {
				if (p.sel >= 0) listener?.onText(p.alts[p.sel])
			} else when (k.kind) {
				KeyKind.CHAR -> listener?.onText(label(k))
				KeyKind.DEL -> Unit
				KeyKind.SUGGEST -> listener?.onSuggestion(k.label)
				else -> listener?.onAction(k.kind)
			}
		}
		invalidate()
	}

	private fun cancelAll() {
		for (p in pointers.values) cancelCallbacks(p)
		pointers.clear()
		invalidate()
	}

	private fun cancelCallbacks(p: Ptr) {
		p.longRunnable?.let { handler.removeCallbacks(it) }
		p.repeatRunnable?.let { handler.removeCallbacks(it) }
		p.longRunnable = null
		p.repeatRunnable = null
	}

	private fun scheduleRepeat(p: Ptr) {
		val r = object : Runnable {
			override fun run() {
				listener?.onAction(KeyKind.DEL)
				feedback(KeyKind.DEL, prefs.delRepeatSound, prefs.delRepeatVibration)
				handler.postDelayed(this, prefs.delRepeatInterval.toLong())
			}
		}
		p.repeatRunnable = r
		handler.postDelayed(r, prefs.delRepeatDelay.toLong())
	}

	private fun scheduleLong(p: Ptr) {
		val k = p.cell.key
		val wants = (k.kind == KeyKind.CHAR && k.alts.isNotEmpty()) || k.kind == KeyKind.LANG || k.kind == KeyKind.SETTINGS ||
			(k.kind == KeyKind.SPACE && prefs.cursorSwipe && prefs.langSwipe)
		if (!wants) return
		val r = Runnable {
			if (k.kind == KeyKind.SPACE) {
				enterCursor(p, p.lastX, p.lastY)
			} else if (k.kind == KeyKind.LANG || k.kind == KeyKind.SETTINGS) {
				p.consumed = true
				listener?.onLongAction(k.kind)
			} else {
				val shifted = k.letter && shiftState != 0
				p.alts = k.alts.map { if (shifted) layout.shifted(it) else it }
				if (k.grid) {
					p.popupCols = (p.alts.size + 1) / 2
					p.popupRows = 2
					p.popupCellW = (width - 8f * d) / p.popupCols
					p.popupCellH = keyHeight() * 0.85f * prefs.altPopupSize / 100f
					p.sel = -1
				} else {
					p.popupCols = p.alts.size
					p.popupRows = 1
					p.popupCellW = minOf(p.cell.rect.width() * 1.05f * prefs.altPopupSize / 100f, width / maxOf(p.alts.size, 1).toFloat())
					p.popupCellH = keyHeight() * 1.1f * prefs.altPopupSize / 100f
					p.sel = 0
				}
				val total = p.popupCellW * p.popupCols
				p.popupLeft = maxOf(2f * d, minOf(p.cell.rect.centerX() - total / 2f, width - total - 2f * d))
				p.popupTop = maxOf(0f, p.cell.rect.top - p.popupCellH * p.popupRows - 2f * d)
				p.longShown = true
				feedback(KeyKind.CHAR, vib = prefs.longPressVibration)
			}
			invalidate()
		}
		p.longRunnable = r
		handler.postDelayed(r, prefs.longPressDelay.toLong())
	}

	// ---------- отклик ----------

	private fun feedback(kind: KeyKind, sound: Boolean = true, vib: Boolean = true) {
		val ms = prefs.vibration
		if (ms > 0 && vib) vibrate(ms)
		if (prefs.sound && (sound || kind != KeyKind.DEL)) sounds.play(kind, prefs.soundVolume, prefs.soundStyle)
	}

	private fun vibrate(ms: Int) {
		val v: Vibrator = vibrator ?: (
			if (Build.VERSION.SDK_INT >= 31) {
				(context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
			} else {
				@Suppress("DEPRECATION")
				context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
			}
			).also { vibrator = it }
		if (Build.VERSION.SDK_INT >= 26) {
			val s = prefs.vibStrength
			val amp = if (s in 1..255 && v.hasAmplitudeControl()) s else VibrationEffect.DEFAULT_AMPLITUDE
			v.vibrate(VibrationEffect.createOneShot(ms.toLong(), amp))
		} else {
			@Suppress("DEPRECATION")
			v.vibrate(ms.toLong())
		}
	}

	override fun onDetachedFromWindow() {
		super.onDetachedFromWindow()
		cancelAll()
		stopEmojiDel()
		sounds.release()
	}
}

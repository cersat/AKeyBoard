package com.cersat.akeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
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

class KeyboardView(context: Context, private val prefs: Prefs) : View(context) {

	interface Listener {
		fun onText(text: String)
		fun onAction(kind: KeyKind)
		fun onLongAction(kind: KeyKind)
	}

	private class Cell(val key: Key, val rect: RectF, val row: Int)

	private class Ptr(var cell: Cell) {
		var longShown = false
		var consumed = false
		var alts: List<String> = emptyList()
		var sel = 0
		var popupLeft = 0f
		var popupCellW = 0f
		var longRunnable: Runnable? = null
		var repeatRunnable: Runnable? = null
	}

	var listener: Listener? = null

	var layout: LayoutDef = Layouts.all.first()
	var page = 0
	var shiftState = 0 // 0 выкл, 1 одна буква, 2 caps
	var enterLabel: String? = null

	private var theme = Theme.of(prefs.theme)
	private var rows: List<List<Key>> = emptyList()
	private val cells = ArrayList<Cell>()
	private val pointers = HashMap<Int, Ptr>()
	private val handler = Handler(Looper.getMainLooper())
	private var navInset = 0

	private val d = resources.displayMetrics.density
	private val barH = 40f * d
	private val gap = 1.5f * d
	private val radius = 6f * d
	private val padSide = 3f * d
	private val padBottom = 6f * d

	private val gearCell: Cell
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
	private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

	init {
		gearCell = Cell(Key(KeyKind.SETTINGS), RectF(), -1)
		rebuild()
	}

	private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

	private fun keyHeight() = 48f * d * prefs.height / 100f

	fun rebuild() {
		theme = Theme.of(prefs.theme)
		rows = KeyboardBuilder.build(layout, page, prefs.numberRow)
		layoutCells()
		requestLayout()
		invalidate()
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
		val h = barH + rows.size * keyHeight() + padBottom + navInset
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
		for ((r, row) in rows.withIndex()) {
			val total = row.sumOf { it.weight.toDouble() }.toFloat()
			var x = padSide
			val y = barH + r * kh
			for (k in row) {
				val kw = usable * k.weight / total
				cells.add(Cell(k, RectF(x, y, x + kw, y + kh), r))
				x += kw
			}
		}
		val g = 40f * d
		gearCell.rect.set(w - g - padSide, 0f, w - padSide, barH)
	}

	// ---------- отрисовка ----------

	override fun onDraw(canvas: Canvas) {
		canvas.drawColor(theme.bg)

		// верхняя полоса: название раскладки и шестерёнка
		textPaint.color = theme.dim
		textPaint.textSize = sp(13f)
		textPaint.textAlign = Paint.Align.LEFT
		canvas.drawText(layout.name, padSide + 8f * d, barH / 2f + textPaint.textSize / 3f, textPaint)
		textPaint.textAlign = Paint.Align.CENTER
		drawGear(canvas, gearCell.rect.centerX(), gearCell.rect.centerY(), 8f * d, theme.dim)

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
			if (p.longShown) drawAltPopup(canvas, p)
			else if (prefs.preview && p.cell.key.kind == KeyKind.CHAR) drawPreview(canvas, p.cell)
		}
	}

	private fun label(k: Key): String =
		if (k.letter && page == 0 && shiftState != 0) layout.shifted(k.label) else k.label

	private fun drawKeyContent(canvas: Canvas, c: Cell, r: RectF) {
		val k = c.key
		val cx = r.centerX()
		val cy = r.centerY()
		val icon = minOf(r.width(), r.height()) * 0.22f
		when (k.kind) {
			KeyKind.CHAR -> {
				textPaint.color = theme.text
				textPaint.textSize = sp(if (k.letter || k.label.length == 1) 22f else 18f)
				canvas.drawText(label(k), cx, cy + textPaint.textSize * 0.35f, textPaint)
				if (prefs.hints && k.alts.isNotEmpty() && c.row >= 0) {
					textPaint.color = theme.dim
					textPaint.textSize = sp(10f)
					val hint = if (k.letter && shiftState != 0) layout.shifted(k.alts[0]) else k.alts[0]
					canvas.drawText(hint, r.right - 9f * d, r.top + 13f * d, textPaint)
				}
			}
			KeyKind.SPACE -> {
				textPaint.color = theme.dim
				textPaint.textSize = sp(12f)
				canvas.drawText(layout.name, cx, cy + textPaint.textSize * 0.35f, textPaint)
			}
			KeyKind.SYMBOLS, KeyKind.PAGE -> {
				textPaint.color = theme.text
				textPaint.textSize = sp(15f)
				canvas.drawText(k.label, cx, cy + textPaint.textSize * 0.35f, textPaint)
			}
			KeyKind.SHIFT -> drawShift(canvas, cx, cy, icon, shiftState)
			KeyKind.DEL -> drawBackspace(canvas, cx, cy, icon)
			KeyKind.LANG -> drawGlobe(canvas, cx, cy, icon * 0.95f)
			KeyKind.ENTER -> {
				val t = enterLabel
				if (t != null) {
					textPaint.color = 0xFFFFFFFF.toInt()
					textPaint.textSize = sp(14f)
					canvas.drawText(t, cx, cy + textPaint.textSize * 0.35f, textPaint)
				} else drawEnter(canvas, cx, cy, icon)
			}
			else -> Unit
		}
	}

	private fun drawPreview(canvas: Canvas, c: Cell) {
		val w = c.rect.width() * 1.25f
		val h = keyHeight() * 1.15f
		var left = c.rect.centerX() - w / 2f
		left = left.coerceIn(2f * d, width - w - 2f * d)
		val top = maxOf(0f, c.rect.top - h - 2f * d)
		tmp.set(left, top, left + w, top + h)
		paint.color = theme.popup
		canvas.drawRoundRect(tmp, radius * 1.5f, radius * 1.5f, paint)
		textPaint.color = theme.text
		textPaint.textSize = sp(30f)
		canvas.drawText(label(c.key), tmp.centerX(), tmp.centerY() + textPaint.textSize * 0.35f, textPaint)
	}

	private fun drawAltPopup(canvas: Canvas, p: Ptr) {
		val cw = p.popupCellW
		val h = keyHeight() * 1.1f
		val top = maxOf(0f, p.cell.rect.top - h - 2f * d)
		rectBg.set(p.popupLeft, top, p.popupLeft + cw * p.alts.size, top + h)
		paint.color = theme.popup
		canvas.drawRoundRect(rectBg, radius * 1.5f, radius * 1.5f, paint)
		for ((i, a) in p.alts.withIndex()) {
			if (i == p.sel) {
				tmp.set(p.popupLeft + i * cw + 3f * d, top + 3f * d, p.popupLeft + (i + 1) * cw - 3f * d, top + h - 3f * d)
				paint.color = theme.accent
				canvas.drawRoundRect(tmp, radius, radius, paint)
			}
			textPaint.color = if (i == p.sel) 0xFFFFFFFF.toInt() else theme.text
			textPaint.textSize = sp(24f)
			canvas.drawText(a, p.popupLeft + i * cw + cw / 2f, top + h / 2f + textPaint.textSize * 0.35f, textPaint)
		}
	}

	// ---------- иконки ----------

	private fun prep(color: Int, width: Float) {
		stroke.color = color
		stroke.strokeWidth = width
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
		prep(0xFFFFFFFF.toInt(), 2.2f * d)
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

	// ---------- касания ----------

	private fun hit(x: Float, y: Float, allowBar: Boolean): Cell? {
		if (cells.isEmpty()) return null
		if (y < barH) {
			if (allowBar && gearCell.rect.contains(x, y)) return gearCell
			if (allowBar) return null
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
		when (e.actionMasked) {
			MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
				val i = e.actionIndex
				onDown(e.getPointerId(i), e.getX(i), e.getY(i))
			}
			MotionEvent.ACTION_MOVE -> {
				for (i in 0 until e.pointerCount) onMove(e.getPointerId(i), e.getX(i), e.getY(i))
			}
			MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
				val i = e.actionIndex
				onUp(e.getPointerId(i))
			}
			MotionEvent.ACTION_CANCEL -> cancelAll()
		}
		return true
	}

	private fun onDown(id: Int, x: Float, y: Float) {
		val c = hit(x, y, true) ?: return
		val p = Ptr(c)
		pointers[id] = p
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
				val i = ((x - p.popupLeft) / p.popupCellW).toInt().coerceIn(0, p.alts.size - 1)
				if (i != p.sel) {
					p.sel = i
					invalidate()
				}
			}
			return
		}
		if (p.cell.key.kind == KeyKind.SETTINGS) return
		val n = hit(x, y, false) ?: return
		if (n !== p.cell) {
			cancelCallbacks(p)
			p.cell = n
			if (n.key.kind != KeyKind.DEL) scheduleLong(p)
			invalidate()
		}
	}

	private fun onUp(id: Int) {
		val p = pointers.remove(id) ?: return
		cancelCallbacks(p)
		val k = p.cell.key
		if (!p.consumed) {
			if (p.longShown && p.alts.isNotEmpty()) {
				listener?.onText(p.alts[p.sel])
			} else when (k.kind) {
				KeyKind.CHAR -> listener?.onText(label(k))
				KeyKind.DEL -> Unit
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
				feedback(KeyKind.DEL)
				handler.postDelayed(this, 45)
			}
		}
		p.repeatRunnable = r
		handler.postDelayed(r, 400)
	}

	private fun scheduleLong(p: Ptr) {
		val k = p.cell.key
		val wants = k.alts.isNotEmpty() || k.kind == KeyKind.LANG || k.kind == KeyKind.SETTINGS
		if (!wants) return
		val r = Runnable {
			if (k.kind == KeyKind.LANG || k.kind == KeyKind.SETTINGS) {
				p.consumed = true
				listener?.onLongAction(k.kind)
			} else {
				val shifted = k.letter && shiftState != 0
				p.alts = k.alts.map { if (shifted) layout.shifted(it) else it }
				p.sel = 0
				p.popupCellW = minOf(p.cell.rect.width() * 1.05f, width / maxOf(p.alts.size, 1).toFloat())
				val total = p.popupCellW * p.alts.size
				p.popupLeft = (p.cell.rect.centerX() - p.popupCellW / 2f).coerceIn(2f * d, width - total - 2f * d)
				p.longShown = true
				feedback(KeyKind.CHAR)
			}
			invalidate()
		}
		p.longRunnable = r
		handler.postDelayed(r, prefs.longPressDelay.toLong())
	}

	// ---------- отклик ----------

	private fun feedback(kind: KeyKind) {
		val ms = prefs.vibration
		if (ms > 0) vibrate(ms)
		if (prefs.sound) {
			val fx = when (kind) {
				KeyKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
				KeyKind.DEL -> AudioManager.FX_KEYPRESS_DELETE
				KeyKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
				else -> AudioManager.FX_KEYPRESS_STANDARD
			}
			audio.playSoundEffect(fx)
		}
	}

	private fun vibrate(ms: Int) {
		var v = vibrator
		if (v == null) {
			v = if (Build.VERSION.SDK_INT >= 31) {
				(context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
			} else {
				@Suppress("DEPRECATION")
				context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
			}
			vibrator = v
		}
		if (Build.VERSION.SDK_INT >= 26) {
			v.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
		} else {
			@Suppress("DEPRECATION")
			v.vibrate(ms.toLong())
		}
	}

	override fun onDetachedFromWindow() {
		super.onDetachedFromWindow()
		cancelAll()
	}
}

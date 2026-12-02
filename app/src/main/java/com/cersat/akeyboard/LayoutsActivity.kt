package com.cersat.akeyboard

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Меню раскладок: включённые идут первыми в выбранном порядке, остальные ниже. */
class LayoutsActivity : Activity() {

	private val bg = 0xFF121214.toInt()
	private val fg = 0xFFECECF1.toInt()
	private val dim = 0xFF8A8DA0.toInt()
	private lateinit var prefs: Prefs
	private lateinit var box: LinearLayout
	private var d = 1f
	private val order = ArrayList<String>()
	private val enabled = LinkedHashSet<String>()

	private fun dp(v: Int) = (v * d).toInt()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		prefs = Prefs(this)
		d = resources.displayMetrics.density
		window.statusBarColor = bg
		window.navigationBarColor = bg

		enabled.addAll(prefs.enabledLayouts)
		order.addAll(prefs.enabledLayouts)
		order.addAll(Layouts.all.map { it.id }.filter { it !in enabled })

		val root = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(16), dp(16), dp(16), dp(32))
		}
		root.addView(
			TextView(this).apply {
				text = "Раскладки"
				setTextColor(fg)
				setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
			},
		)
		root.addView(
			TextView(this).apply {
				text = "Отмеченные раскладки переключаются на клавиатуре по кругу в том порядке, в котором стоят здесь. Стрелки двигают раскладку."
				setTextColor(dim)
				setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
				setPadding(0, 0, 0, dp(8))
			},
		)
		box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
		root.addView(box)
		render()

		setContentView(
			ScrollView(this).apply {
				setBackgroundColor(bg)
				fitsSystemWindows = true
				addView(root)
			},
		)
	}

	private fun save() {
		prefs.enabledLayouts = order.filter { it in enabled }
	}

	/** Включённые собираются вверху, порядок среди них сохраняется. */
	private fun regroup() {
		val on = order.filter { it in enabled }
		val off = order.filter { it !in enabled }
		order.clear()
		order.addAll(on)
		order.addAll(off)
	}

	private fun render() {
		box.removeAllViews()
		for ((i, id) in order.withIndex()) {
			val l = Layouts.byId(id) ?: continue
			val row = LinearLayout(this).apply {
				orientation = LinearLayout.HORIZONTAL
				gravity = Gravity.CENTER_VERTICAL
			}
			val cb = CheckBox(this).apply {
				text = "${l.name}  (${l.id})"
				setTextColor(fg)
				isChecked = id in enabled
				buttonTintList = ColorStateList.valueOf(prefs.accentColor)
			}
			cb.setOnCheckedChangeListener { b, on ->
				if (on) enabled.add(id) else enabled.remove(id)
				if (enabled.isEmpty()) {
					enabled.add(id)
					b.isChecked = true
				}
				regroup()
				save()
				render()
			}
			row.addView(cb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
			if (id in enabled) {
				val firstOn = i == 0
				val lastOn = i == order.indexOfLast { it in enabled }
				row.addView(arrow("вверх", !firstOn) { move(i, -1) })
				row.addView(arrow("вниз", !lastOn) { move(i, 1) })
			}
			box.addView(row)
		}
	}

	private fun arrow(s: String, active: Boolean, onClick: () -> Unit) = TextView(this).apply {
		text = s
		gravity = Gravity.CENTER
		setTextColor(if (active) prefs.accentColor else 0xFF3A3A44.toInt())
		setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
		setPadding(dp(8), 0, dp(8), 0)
		minWidth = dp(44)
		minHeight = dp(44)
		if (active) setOnClickListener { onClick() }
	}

	private fun move(i: Int, dir: Int) {
		val j = i + dir
		if (j !in order.indices || order[j] !in enabled) return
		val t = order[i]
		order[i] = order[j]
		order[j] = t
		save()
		render()
	}
}

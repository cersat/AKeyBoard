package com.cersat.akeyboard

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Отдельное меню выбора раскладок. */
class LayoutsActivity : Activity() {

	private val bg = 0xFF121214.toInt()
	private val fg = 0xFFECECF1.toInt()
	private val dim = 0xFF8A8DA0.toInt()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		val prefs = Prefs(this)
		window.statusBarColor = bg
		window.navigationBarColor = bg
		val d = resources.displayMetrics.density

		val root = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (32 * d).toInt())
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
				text = "Отмеченные раскладки переключаются на клавиатуре по кругу."
				setTextColor(dim)
				setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
				setPadding(0, 0, 0, (8 * d).toInt())
			},
		)

		val enabled = prefs.enabledLayouts.toMutableSet()
		for (l in Layouts.all) {
			val cb = CheckBox(this).apply {
				text = "${l.name}  (${l.id})"
				setTextColor(fg)
				isChecked = l.id in enabled
				buttonTintList = ColorStateList.valueOf(prefs.accentColor)
			}
			cb.setOnCheckedChangeListener { b, on ->
				if (on) enabled.add(l.id) else enabled.remove(l.id)
				if (enabled.isEmpty()) {
					enabled.add(l.id)
					b.isChecked = true
				}
				prefs.enabledLayouts = Layouts.all.map { it.id }.filter { it in enabled }
			}
			root.addView(cb)
		}

		setContentView(
			ScrollView(this).apply {
				setBackgroundColor(bg)
				fitsSystemWindows = true
				addView(root)
			},
		)
	}
}

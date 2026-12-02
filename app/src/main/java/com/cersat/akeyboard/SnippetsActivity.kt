package com.cersat.akeyboard

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Редактор текстовых сокращений. */
class SnippetsActivity : Activity() {

	private val bg = 0xFF121214.toInt()
	private val fg = 0xFFECECF1.toInt()
	private val dim = 0xFF8A8DA0.toInt()
	private val field = 0xFF24242A.toInt()
	private var accent = 0
	private var d = 1f
	private lateinit var store: SnippetStore
	private lateinit var list: LinearLayout
	private lateinit var trigger: EditText
	private lateinit var text: EditText

	private fun dp(v: Int) = (v * d).toInt()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		accent = Prefs(this).accentColor
		d = resources.displayMetrics.density
		store = SnippetStore(this)
		window.statusBarColor = bg
		window.navigationBarColor = bg

		val root = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(16), dp(16), dp(16), dp(32))
		}
		root.addView(label("Сокращения", 26f, fg))
		root.addView(label("Набери слово-сокращение и нажми пробел: оно заменится текстом.", 13f, dim))

		trigger = edit("Сокращение (одно слово)")
		text = edit("Текст")
		root.addView(trigger)
		root.addView(text)
		root.addView(
			button("Добавить") {
				val ok = store.add(trigger.text.toString(), text.text.toString())
				if (ok) {
					trigger.setText("")
					text.setText("")
					refresh()
				} else {
					trigger.error = "Нужно слово без пробелов и непустой текст"
				}
			},
		)
		list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
		root.addView(list)
		refresh()

		setContentView(
			ScrollView(this).apply {
				setBackgroundColor(bg)
				fitsSystemWindows = true
				addView(root)
			},
		)
	}

	private fun label(s: String, size: Float, color: Int) = TextView(this).apply {
		text = s
		setTextColor(color)
		setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
		setPadding(0, 0, 0, dp(8))
	}

	private fun edit(hintText: String) = EditText(this).apply {
		hint = hintText
		setHintTextColor(dim)
		setTextColor(fg)
		inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
		background = GradientDrawable().apply {
			cornerRadius = dp(10).toFloat()
			setColor(field)
		}
		setPadding(dp(12), dp(10), dp(12), dp(10))
		layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
			.apply { topMargin = dp(8) }
	}

	private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
		text = s
		isAllCaps = false
		setTextColor(Color.WHITE)
		background = GradientDrawable().apply {
			cornerRadius = dp(10).toFloat()
			setColor(accent)
		}
		setOnClickListener { onClick() }
		layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
			.apply { topMargin = dp(8) }
	}

	private fun refresh() {
		list.removeAllViews()
		val items = store.list()
		if (items.isEmpty()) {
			list.addView(label("Пока пусто", 14f, dim).apply { setPadding(0, dp(16), 0, 0) })
			return
		}
		for (s in items) {
			val row = LinearLayout(this).apply {
				orientation = LinearLayout.HORIZONTAL
				setPadding(0, dp(10), 0, dp(10))
			}
			row.addView(
				TextView(this).apply {
					text = s.trigger + "  ->  " + s.text.replace('\n', ' ')
					setTextColor(fg)
					setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
					maxLines = 3
				},
				LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
			)
			row.addView(
				TextView(this).apply {
					text = "Удалить"
					setTextColor(accent)
					setPadding(dp(12), 0, 0, 0)
					setOnClickListener {
						store.remove(s)
						refresh()
					}
				},
			)
			list.addView(row)
		}
	}
}

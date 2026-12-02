package com.cersat.akeyboard

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {

	private lateinit var prefs: Prefs
	private lateinit var root: LinearLayout

	private val bg = 0xFF121214.toInt()
	private val fg = 0xFFECECF1.toInt()
	private val dim = 0xFF8A8DA0.toInt()
	private val accent: Int get() = prefs.accentColor
	private val previewSounds by lazy { KeySounds(this) }

	private val d get() = resources.displayMetrics.density

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		prefs = Prefs(this)
		window.statusBarColor = bg
		window.navigationBarColor = bg

		root = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(16), dp(16), dp(16), dp(32))
		}
		val scroll = ScrollView(this).apply {
			setBackgroundColor(bg)
			fitsSystemWindows = true
			addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
		}
		setContentView(scroll)

		title("AKeyBoard")
		button("1. Включить клавиатуру в системе") {
			startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
		}
		button("2. Выбрать AKeyBoard для ввода") {
			(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
		}

		section("Раскладки и язык")
		button("Выбрать раскладки") { startActivity(Intent(this, LayoutsActivity::class.java)) }
		lateinit var swButton: Switch
		lateinit var swSwipe: Switch
		swButton = toggle("Менять раскладку кнопкой-глобусом", prefs.langButton) { on ->
			prefs.langButton = on
			if (!on && !prefs.langSwipe) swSwipe.isChecked = true
		}
		swSwipe = toggle("Менять раскладку свайпом по пробелу (за один свайп на одну раскладку)", prefs.langSwipe) { on ->
			prefs.langSwipe = on
			if (!on && !prefs.langButton) swButton.isChecked = true
		}
		note("Включена хотя бы одна из двух возможностей. Можно обе сразу. Долгое нажатие на глобус открывает системный выбор клавиатуры.")

		section("Обновления")
		updateSection()

		section("Вид")
		val themes = listOf(
			"dark" to "Тёмная",
			"amoled" to "AMOLED (чёрная)",
			"light" to "Светлая",
			"color" to "Цветная (цвет ниже)",
		)
		val group = RadioGroup(this)
		val radios = HashMap<String, RadioButton>()
		for ((id, name) in themes) {
			val rb = RadioButton(this).apply {
				text = name
				setTextColor(fg)
				tag = id
			}
			tint(rb)
			group.addView(rb)
			radios[id] = rb
			if (prefs.theme == id) rb.isChecked = true
		}
		group.setOnCheckedChangeListener { g, checked ->
			prefs.theme = g.findViewById<RadioButton>(checked).tag as String
		}
		root.addView(group)

		note("Цвет для цветной темы:")
		val palette = intArrayOf(
			0xFF6C9BFF.toInt(), 0xFF2EC4B6.toInt(), 0xFF4CAF50.toInt(), 0xFFFFB300.toInt(), 0xFFFF7043.toInt(),
			0xFFE53935.toInt(), 0xFFEC407A.toInt(), 0xFFAB47BC.toInt(), 0xFF7E57C2.toInt(), 0xFF8D6E63.toInt(),
		)
		val hex = EditText(this).apply {
			hint = "#RRGGBB"
			setHintTextColor(dim)
			setTextColor(fg)
			inputType = InputType.TYPE_CLASS_TEXT
			setText(String.format("#%06X", prefs.accentColor and 0xFFFFFF))
		}
		val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
		for (c in palette) {
			val chip = View(this).apply {
				background = GradientDrawable().apply {
					cornerRadius = dp(8).toFloat()
					setColor(c)
				}
				setOnClickListener {
					prefs.accentColor = c
					prefs.theme = "color"
					radios["color"]?.isChecked = true
					hex.setText(String.format("#%06X", c and 0xFFFFFF))
					recreate()
				}
			}
			val lp = LinearLayout.LayoutParams(dp(34), dp(34))
			lp.rightMargin = dp(8)
			chips.addView(chip, lp)
		}
		root.addView(HorizontalScrollView(this).apply { addView(chips) })
		root.addView(hex)
		button("Применить свой цвет") {
			try {
				val c = Color.parseColor(hex.text.toString().trim())
				prefs.accentColor = c or 0xFF000000.toInt()
				prefs.theme = "color"
				radios["color"]?.isChecked = true
				recreate()
			} catch (e: IllegalArgumentException) {
				hex.error = "Нужен формат #RRGGBB"
			}
		}

		seek("Высота клавиш", 60, 140, prefs.height, "%") { prefs.height = it }
		toggle("Панель цифр (ряд цифр сверху)", prefs.numberRow) { prefs.numberRow = it }
		toggle("Подсказки на клавишах (доп. символы)", prefs.hints) { prefs.hints = it }
		toggle("Увеличенный символ при нажатии", prefs.preview) { prefs.preview = it }

		section("Ввод")
		toggle("Заглавная буква в начале предложения", prefs.autoCaps) { prefs.autoCaps = it }
		toggle("Двойной пробел ставит точку", prefs.doubleSpacePeriod) { prefs.doubleSpacePeriod = it }
		toggle("Ставить пробел после запятой", prefs.spaceAfterComma) { prefs.spaceAfterComma = it }
		toggle("Курсор: зажать пробел и вести пальцем", prefs.cursorSwipe) { prefs.cursorSwipe = it }
		toggle("История буфера обмена (кнопка на верхней панели)", prefs.clipHistory) { prefs.clipHistory = it }
		toggle("Текстовые сокращения (разворот по пробелу)", prefs.snippetsOn) { prefs.snippetsOn = it }
		button("Сокращения") { startActivity(Intent(this, SnippetsActivity::class.java)) }
		toggle("Подсказки слов (автодополнение)", prefs.suggestions) { prefs.suggestions = it }
		toggle("Свайп по буквам для набора слова", prefs.swipeTyping) { prefs.swipeTyping = it }
		toggle("Показывать клавишу твёрдого знака (ъ)", prefs.showHardSign) { prefs.showHardSign = it }
		toggle("Выбор символов при зажатии клавиш", prefs.longPressSymbols) { prefs.longPressSymbols = it }
		seek("Задержка долгого нажатия", 150, 800, prefs.longPressDelay, " мс") { prefs.longPressDelay = it }

		section("Отклик")
		seek("Вибрация (0 = выкл.)", 0, 40, prefs.vibration, " мс") { prefs.vibration = it }
		toggle("Звук нажатий", prefs.sound) { prefs.sound = it }
		note("Звук нажатий (нажми, чтобы послушать):")
		val sg = RadioGroup(this)
		for ((id, name) in KeySounds.STYLES) {
			val rb = RadioButton(this).apply {
				text = name
				setTextColor(fg)
				tag = id
			}
			tint(rb)
			sg.addView(rb)
			if (prefs.soundStyle == id) rb.isChecked = true
		}
		sg.setOnCheckedChangeListener { g, checked ->
			val id = g.findViewById<RadioButton>(checked).tag as String
			prefs.soundStyle = id
			previewSounds.play(KeyKind.CHAR, prefs.soundVolume, id)
		}
		root.addView(sg)
		toggle("Повторять звук при зажатии клавиши стирания", prefs.delRepeatSound) { prefs.delRepeatSound = it }
		seek("Громкость звука", 5, 100, prefs.soundVolume, "%") { prefs.soundVolume = it }

		section("Проверка")
		note("Настройки применяются, когда клавиатура открывается заново.")
		root.addView(
			EditText(this).apply {
				hint = "Попробуй напечатать здесь"
				setHintTextColor(dim)
				setTextColor(fg)
				inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
				minLines = 3
				gravity = Gravity.TOP
			},
		)
	}

	private fun dp(v: Int) = (v * d).toInt()

	/** Красит переключатели, флажки, радиокнопки и ползунки в акцентный цвет. */
	private fun tint(v: View) {
		val c = ColorStateList.valueOf(accent)
		val track = ColorStateList.valueOf((accent and 0x00FFFFFF) or 0x66000000)
		when (v) {
			is Switch -> {
				v.thumbTintList = c
				v.trackTintList = track
			}
			is CompoundButton -> v.buttonTintList = c
			is SeekBar -> {
				v.progressTintList = c
				v.thumbTintList = c
			}
		}
	}

	private fun title(s: String) {
		root.addView(
			TextView(this).apply {
				text = s
				setTextColor(fg)
				setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
				setPadding(0, 0, 0, dp(12))
			},
		)
	}

	private fun section(s: String) {
		root.addView(
			TextView(this).apply {
				text = s
				setTextColor(accent)
				setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
				setPadding(0, dp(24), 0, dp(6))
			},
		)
	}

	private fun note(s: String) {
		root.addView(
			TextView(this).apply {
				text = s
				setTextColor(dim)
				setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
				setPadding(0, 0, 0, dp(8))
			},
		)
	}

	private fun button(s: String, onClick: () -> Unit) {
		val b = Button(this).apply {
			text = s
			isAllCaps = false
			setTextColor(Color.WHITE)
			background = GradientDrawable().apply {
				cornerRadius = dp(10).toFloat()
				setColor(accent)
			}
			setOnClickListener { onClick() }
		}
		val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
		lp.topMargin = dp(8)
		root.addView(b, lp)
	}

	private fun toggle(s: String, value: Boolean, onChange: (Boolean) -> Unit): Switch {
		val sw = Switch(this).apply {
			text = s
			setTextColor(fg)
			isChecked = value
			setPadding(0, dp(8), 0, dp(8))
			setOnCheckedChangeListener { _, on -> onChange(on) }
		}
		tint(sw)
		root.addView(sw)
		return sw
	}

	private fun seek(s: String, min: Int, max: Int, value: Int, unit: String, onChange: (Int) -> Unit) {
		val label = TextView(this).apply {
			setTextColor(fg)
			text = "$s: $value$unit"
			setPadding(0, dp(10), 0, 0)
		}
		val bar = SeekBar(this).apply {
			this.max = max - min
			progress = (value - min).coerceIn(0, max - min)
			setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
				override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
					label.text = "$s: ${p + min}$unit"
					if (fromUser) onChange(p + min)
				}

				override fun onStartTrackingTouch(sb: SeekBar) = Unit
				override fun onStopTrackingTouch(sb: SeekBar) = Unit
			})
		}
		tint(bar)
		root.addView(label)
		root.addView(bar)
	}

	override fun onDestroy() {
		previewSounds.release()
		super.onDestroy()
	}

	// ---------- обновления ----------

	private lateinit var updateStatus: TextView
	private var updateButton: Button? = null
	private var found: Updater.Info? = null

	private fun updateSection() {
		val cur = Updater.currentVersion(this)
		updateStatus = TextView(this).apply {
			setTextColor(dim)
			setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
			text = "Текущая версия: $cur"
			setPadding(0, 0, 0, dp(4))
		}
		root.addView(updateStatus)
		toggle("Проверять обновления при открытии настроек", prefs.autoUpdate) { prefs.autoUpdate = it }
		button("Проверить обновления") { checkUpdates(true) }
		val b = Button(this).apply {
			isAllCaps = false
			setTextColor(Color.WHITE)
			visibility = View.GONE
			background = GradientDrawable().apply {
				cornerRadius = dp(10).toFloat()
				setColor(accent)
			}
			setOnClickListener { startUpdate() }
		}
		val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
		lp.topMargin = dp(8)
		root.addView(b, lp)
		updateButton = b
		if (prefs.autoUpdate && System.currentTimeMillis() - prefs.lastUpdateCheck > 6 * 3600 * 1000L) {
			checkUpdates(false)
		}
	}

	private fun checkUpdates(manual: Boolean) {
		if (manual) updateStatus.text = "Проверяю..."
		Thread {
			val r = Updater.check()
			runOnUiThread {
				if (r.error != null) {
					if (manual) updateStatus.text = "Не удалось проверить: ${r.error}"
					return@runOnUiThread
				}
				prefs.lastUpdateCheck = System.currentTimeMillis()
				val cur = Updater.currentVersion(this)
				val info = r.info
				if (info != null && Updater.isNewer(info.version, cur)) {
					found = info
					updateStatus.text = "Доступна версия ${info.version} (у тебя $cur)"
					updateButton?.apply {
						text = "Скачать и установить ${info.version}"
						visibility = View.VISIBLE
					}
				} else if (manual) {
					updateStatus.text = "Установлена последняя версия: $cur"
				}
			}
		}.start()
	}

	private fun startUpdate() {
		val info = found ?: return
		if (!Updater.canInstall(this)) {
			updateStatus.text = "Разреши установку из этого приложения и нажми кнопку ещё раз"
			Updater.openInstallPermission(this)
			return
		}
		updateStatus.text = "Скачиваю..."
		Updater.download(this, info) { msg, done ->
			runOnUiThread {
				updateStatus.text = msg
				if (done) updateButton?.visibility = View.GONE
			}
		}
	}
}

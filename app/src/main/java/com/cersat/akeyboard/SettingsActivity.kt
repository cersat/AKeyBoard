package com.cersat.akeyboard

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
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
		seek("Длина свайпа по пробелу для смены раскладки", 20, 120, prefs.langSwipeDistance, " dp") { prefs.langSwipeDistance = it }

		section("Обновления")
		updateSection()

		section("Тема")
		val themes = listOf(
			"dark" to "Тёмная",
			"amoled" to "AMOLED (чёрная)",
			"light" to "Светлая",
			"color" to "Цветная (цвет ниже)",
			"custom" to "Своя (все цвета ниже)",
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

		note("Своя тема: каждый цвет отдельно (#RRGGBB). Изменение цвета включает свою тему.")
		button("Взять цвета из выбранной темы") {
			val t = Theme.of(prefs)
			for ((name, _) in Theme.COLORS) prefs.setCustomColor(name, t.get(name))
			prefs.theme = "custom"
			recreate()
		}
		val custom = Theme.custom(prefs)
		for ((name, label) in Theme.COLORS) colorRow(label, custom.get(name)) { c ->
			prefs.setCustomColor(name, c)
			radios["custom"]?.isChecked = true
		}

		section("Размеры")
		seek("Высота клавиш", 60, 140, prefs.height, "%") { prefs.height = it }
		seek("Высота ряда цифр", 50, 130, prefs.numRowHeight, "%") { prefs.numRowHeight = it }
		seek("Высота нижнего ряда (пробел)", 60, 140, prefs.bottomRowHeight, "%") { prefs.bottomRowHeight = it }
		seek("Ширина пробела", 50, 200, prefs.spaceWidth, "%") { prefs.spaceWidth = it }
		seek("Зазор между клавишами", 0, 60, prefs.keyGap, "", { String.format("%.1f dp", it / 10f) }) { prefs.keyGap = it }
		seek("Скругление клавиш", 0, 24, prefs.keyRadius, " dp") { prefs.keyRadius = it }
		seek("Отступ по бокам", 0, 24, prefs.sidePadding, " dp") { prefs.sidePadding = it }
		seek("Отступ снизу", 0, 48, prefs.bottomPadding, " dp") { prefs.bottomPadding = it }

		section("Текст на клавишах")
		choice(
			listOf("default" to "Системный", "condensed" to "Узкий", "serif" to "С засечками", "mono" to "Моноширинный"),
			prefs.font,
		) { prefs.font = it }
		toggle("Жирные буквы", prefs.boldKeys) { prefs.boldKeys = it }
		seek("Размер текста на клавишах", 60, 160, prefs.keyTextSize, "%") { prefs.keyTextSize = it }
		toggle("Подсказки на клавишах (доп. символы)", prefs.hints) { prefs.hints = it }
		seek("Размер подсказок в углу клавиш", 50, 200, prefs.hintTextSize, "%") { prefs.hintTextSize = it }
		toggle("Название раскладки на пробеле", prefs.spaceLabel) { prefs.spaceLabel = it }
		toggle("Надпись действия на Enter («Готово», «Поиск»), иначе всегда стрелка", prefs.enterActionLabel) { prefs.enterActionLabel = it }

		section("Клавиши")
		toggle("Панель цифр (ряд цифр сверху)", prefs.numberRow) { prefs.numberRow = it }
		toggle("Клавиша эмодзи рядом с ?123", prefs.emojiKey) { prefs.emojiKey = it }
		toggle("Клавиша запятой рядом с пробелом", prefs.commaKey) { prefs.commaKey = it }
		toggle("Клавиша точки рядом с пробелом", prefs.periodKey) { prefs.periodKey = it }
		toggle("Показывать клавишу твёрдого знака (ъ)", prefs.showHardSign) { prefs.showHardSign = it }
		toggle("Двойное нажатие Shift включает Caps Lock", prefs.capsLockDouble) { prefs.capsLockDouble = it }
		toggle("В полях для чисел сразу открывать цифры", prefs.autoNumPage) { prefs.autoNumPage = it }

		section("Всплывающие окна")
		toggle("Увеличенный символ при нажатии", prefs.preview) { prefs.preview = it }
		seek("Размер увеличенного символа", 60, 200, prefs.previewSize, "%") { prefs.previewSize = it }
		toggle("Выбор символов при зажатии клавиш", prefs.longPressSymbols) { prefs.longPressSymbols = it }
		seek("Размер окна выбора символов", 60, 160, prefs.altPopupSize, "%") { prefs.altPopupSize = it }
		seek("Задержка долгого нажатия", 150, 800, prefs.longPressDelay, " мс") { prefs.longPressDelay = it }

		section("Верхняя панель")
		toggle("Показывать верхнюю панель (подсказки и кнопки)", prefs.showBar) { prefs.showBar = it }
		seek("Высота верхней панели", 30, 64, prefs.barHeight, " dp") { prefs.barHeight = it }
		seek("Размер текста на панели", 60, 160, prefs.barTextSize, "%") { prefs.barTextSize = it }
		toggle("Название раскладки, когда нет подсказок", prefs.barLabel) { prefs.barLabel = it }
		toggle("Кнопка буфера обмена", prefs.barClip) { prefs.barClip = it }
		toggle("Кнопка настроек", prefs.barSettings) { prefs.barSettings = it }
		toggle("Кнопка «Скрыть клавиатуру»", prefs.barClose) { prefs.barClose = it }
		note("Без кнопки настроек их можно открыть из списка приложений.")

		section("Ввод")
		toggle("Заглавная буква в начале предложения", prefs.autoCaps) { prefs.autoCaps = it }
		toggle("Двойной пробел ставит точку", prefs.doubleSpacePeriod) { prefs.doubleSpacePeriod = it }
		toggle("Ставить пробел после запятой", prefs.spaceAfterComma) { prefs.spaceAfterComma = it }
		seek("Окно двойного нажатия (Shift, пробел)", 150, 800, prefs.doubleTapWindow, " мс") { prefs.doubleTapWindow = it }
		seek("Пауза перед повтором стирания", 150, 1000, prefs.delRepeatDelay, " мс") { prefs.delRepeatDelay = it }
		seek("Скорость повтора стирания (интервал)", 15, 200, prefs.delRepeatInterval, " мс") { prefs.delRepeatInterval = it }
		toggle("Текстовые сокращения (разворот по пробелу)", prefs.snippetsOn) { prefs.snippetsOn = it }
		button("Сокращения") { startActivity(Intent(this, SnippetsActivity::class.java)) }

		section("Подсказки слов")
		toggle("Подсказки слов (автодополнение)", prefs.suggestions) { prefs.suggestions = it }
		seek("Сколько подсказок показывать", 1, 5, prefs.suggestCount, "") { prefs.suggestCount = it }
		toggle("Запоминать новые слова", prefs.learnWords) { prefs.learnWords = it }
		toggle("Пробел после выбранной подсказки", prefs.spaceAfterSuggestion) { prefs.spaceAfterSuggestion = it }

		section("Свайп по буквам")
		toggle("Свайп по буквам для набора слова", prefs.swipeTyping) { prefs.swipeTyping = it }
		seek("Сколько букв пройти, чтобы начался свайп", 2, 5, prefs.swipeMinKeys, "") { prefs.swipeMinKeys = it }
		toggle("Пробел после слова из свайпа", prefs.spaceAfterSwipe) { prefs.spaceAfterSwipe = it }
		toggle("Показывать след пальца", prefs.swipeTrail) { prefs.swipeTrail = it }
		seek("Толщина следа", 1, 12, prefs.trailWidth, " dp") { prefs.trailWidth = it }
		seek("Непрозрачность следа", 10, 100, prefs.trailOpacity, "%") { prefs.trailOpacity = it }

		section("Курсор")
		toggle("Курсор: зажать пробел и вести пальцем", prefs.cursorSwipe) { prefs.cursorSwipe = it }
		seek("Шаг курсора по горизонтали (меньше = быстрее)", 6, 40, prefs.cursorStepX, " dp") { prefs.cursorStepX = it }
		seek("Шаг курсора по вертикали", 15, 60, prefs.cursorStepY, " dp") { prefs.cursorStepY = it }

		section("Буфер обмена")
		toggle("История буфера обмена (кнопка на верхней панели)", prefs.clipHistory) { prefs.clipHistory = it }
		seek("Сколько записей хранить (кроме закреплённых)", 10, 200, prefs.clipLimit, "") { prefs.clipLimit = it }

		section("Отклик")
		seek("Вибрация (0 = выкл.)", 0, 40, prefs.vibration, " мс") { prefs.vibration = it }
		seek("Сила вибрации (0 = стандартная)", 0, 255, prefs.vibStrength, "") { prefs.vibStrength = it }
		toggle("Вибрация при повторе стирания", prefs.delRepeatVibration) { prefs.delRepeatVibration = it }
		toggle("Вибрация при открытии окна символов", prefs.longPressVibration) { prefs.longPressVibration = it }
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

	private fun seek(
		s: String,
		min: Int,
		max: Int,
		value: Int,
		unit: String,
		fmt: (Int) -> String = { "$it$unit" },
		onChange: (Int) -> Unit,
	) {
		val label = TextView(this).apply {
			setTextColor(fg)
			text = "$s: ${fmt(value)}"
			setPadding(0, dp(10), 0, 0)
		}
		val bar = SeekBar(this).apply {
			this.max = max - min
			progress = (value - min).coerceIn(0, max - min)
			setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
				override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
					label.text = "$s: ${fmt(p + min)}"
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

	/** Выбор одного варианта из списка (id to подпись). */
	private fun choice(options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
		val g = RadioGroup(this)
		for ((id, name) in options) {
			val rb = RadioButton(this).apply {
				text = name
				setTextColor(fg)
				tag = id
			}
			tint(rb)
			g.addView(rb)
			if (current == id) rb.isChecked = true
		}
		g.setOnCheckedChangeListener { gr, checked ->
			onPick(gr.findViewById<RadioButton>(checked).tag as String)
		}
		root.addView(g)
	}

	private val hexRegex = Regex("#?[0-9A-Fa-f]{6}")

	/** Строка цвета: образец, подпись и поле #RRGGBB. Верный цвет сохраняется сразу. */
	private fun colorRow(label: String, value: Int, onColor: (Int) -> Unit) {
		val swatch = View(this)
		fun paint(c: Int) {
			swatch.background = GradientDrawable().apply {
				cornerRadius = dp(6).toFloat()
				setColor(c)
				setStroke(dp(1), dim)
			}
		}
		paint(value)
		val name = TextView(this).apply {
			text = label
			setTextColor(fg)
			setPadding(dp(12), 0, dp(8), 0)
		}
		val edit = EditText(this).apply {
			setText(String.format("#%06X", value and 0xFFFFFF))
			setTextColor(fg)
			setHintTextColor(dim)
			hint = "#RRGGBB"
			inputType = InputType.TYPE_CLASS_TEXT
			setSingleLine()
		}
		edit.addTextChangedListener(object : TextWatcher {
			override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
			override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
			override fun afterTextChanged(e: Editable?) {
				val t = e?.toString()?.trim() ?: return
				if (!hexRegex.matches(t)) return
				val c = Color.parseColor(if (t.startsWith("#")) t else "#$t") or 0xFF000000.toInt()
				paint(c)
				onColor(c)
			}
		})
		val row = LinearLayout(this).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(0, dp(4), 0, dp(4))
		}
		row.addView(swatch, LinearLayout.LayoutParams(dp(28), dp(28)))
		row.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
		row.addView(edit, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT))
		root.addView(row)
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

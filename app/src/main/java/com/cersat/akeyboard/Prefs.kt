package com.cersat.akeyboard

import android.content.Context
import android.content.SharedPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class Prefs(context: Context) {
	private val sp: SharedPreferences =
		context.applicationContext.getSharedPreferences("akeyboard", Context.MODE_PRIVATE)

	private fun int(key: String, def: Int) = object : ReadWriteProperty<Prefs, Int> {
		override fun getValue(thisRef: Prefs, property: KProperty<*>) = sp.getInt(key, def)
		override fun setValue(thisRef: Prefs, property: KProperty<*>, value: Int) = sp.edit().putInt(key, value).apply()
	}

	private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Prefs, Boolean> {
		override fun getValue(thisRef: Prefs, property: KProperty<*>) = sp.getBoolean(key, def)
		override fun setValue(thisRef: Prefs, property: KProperty<*>, value: Boolean) = sp.edit().putBoolean(key, value).apply()
	}

	private fun str(key: String, def: String) = object : ReadWriteProperty<Prefs, String> {
		override fun getValue(thisRef: Prefs, property: KProperty<*>) = sp.getString(key, def) ?: def
		override fun setValue(thisRef: Prefs, property: KProperty<*>, value: String) = sp.edit().putString(key, value).apply()
	}

	var enabledLayouts: List<String>
		get() {
			val ids = sp.getString("layouts", "en,ru")!!.split(",").filter { id -> Layouts.byId(id) != null }
			return ids.ifEmpty { listOf("en") }
		}
		set(v) = sp.edit().putString("layouts", v.joinToString(",")).apply()

	var currentLayout: String
		get() = sp.getString("current", "en")!!
		set(v) = sp.edit().putString("current", v).apply()

	var theme: String
		get() = sp.getString("theme", "dark")!!
		set(v) = sp.edit().putString("theme", v).apply()

	/** Высота клавиш в процентах от стандартной. */
	var height: Int
		get() = sp.getInt("height", 100)
		set(v) = sp.edit().putInt("height", v).apply()

	/** Длительность вибрации в мс, 0 = выключено. */
	var vibration: Int
		get() = sp.getInt("vib", 12)
		set(v) = sp.edit().putInt("vib", v).apply()

	var longPressDelay: Int
		get() = sp.getInt("lp", 350)
		set(v) = sp.edit().putInt("lp", v).apply()

	/** Стиль звука: click, soft, wood, tick, system. */
	var soundStyle: String
		get() = sp.getString("soundstyle", "click")!!
		set(v) = sp.edit().putString("soundstyle", v).apply()

	/** Повторять звук, пока зажата клавиша стирания. */
	var delRepeatSound: Boolean
		get() = sp.getBoolean("delrepeatsound", true)
		set(v) = sp.edit().putBoolean("delrepeatsound", v).apply()

	var spaceAfterComma: Boolean
		get() = sp.getBoolean("spaceaftercomma", false)
		set(v) = sp.edit().putBoolean("spaceaftercomma", v).apply()

	var sound: Boolean
		get() = sp.getBoolean("sound", false)
		set(v) = sp.edit().putBoolean("sound", v).apply()

	var preview: Boolean
		get() = sp.getBoolean("preview", true)
		set(v) = sp.edit().putBoolean("preview", v).apply()

	var numberRow: Boolean
		get() = sp.getBoolean("numrow", true)
		set(v) = sp.edit().putBoolean("numrow", v).apply()

	var autoCaps: Boolean
		get() = sp.getBoolean("autocaps", true)
		set(v) = sp.edit().putBoolean("autocaps", v).apply()

	var doubleSpacePeriod: Boolean
		get() = sp.getBoolean("dblspace", true)
		set(v) = sp.edit().putBoolean("dblspace", v).apply()

	var hints: Boolean
		get() = sp.getBoolean("hints", true)
		set(v) = sp.edit().putBoolean("hints", v).apply()

	/** Громкость звука нажатий, 5..100. */
	var soundVolume: Int
		get() = sp.getInt("soundvol", 60)
		set(v) = sp.edit().putInt("soundvol", v).apply()

	var showHardSign: Boolean
		get() = sp.getBoolean("hardsign", true)
		set(v) = sp.edit().putBoolean("hardsign", v).apply()

	var suggestions: Boolean
		get() = sp.getBoolean("suggest", true)
		set(v) = sp.edit().putBoolean("suggest", v).apply()

	var swipeTyping: Boolean
		get() = sp.getBoolean("swipe", true)
		set(v) = sp.edit().putBoolean("swipe", v).apply()

	var longPressSymbols: Boolean
		get() = sp.getBoolean("lpsymbols", true)
		set(v) = sp.edit().putBoolean("lpsymbols", v).apply()

	/** Кнопка-глобус на клавиатуре. */
	var langButton: Boolean
		get() = sp.getBoolean("langbutton", true)
		set(v) = sp.edit().putBoolean("langbutton", v).apply()

	/** Свайп по пробелу меняет раскладку. */
	var langSwipe: Boolean
		get() = sp.getBoolean("langswipe", true)
		set(v) = sp.edit().putBoolean("langswipe", v).apply()

	/** Запоминать историю буфера обмена. */
	var clipHistory: Boolean
		get() = sp.getBoolean("cliphistory", true)
		set(v) = sp.edit().putBoolean("cliphistory", v).apply()

	/** Последний текст, уже взятый из системного буфера: открытие панели не добавляет его снова. */
	var clipSeen by str("clipseen", "")

	var snippetsOn: Boolean
		get() = sp.getBoolean("snippets", true)
		set(v) = sp.edit().putBoolean("snippets", v).apply()

	/** Курсор: зажать пробел и вести пальцем. */
	var cursorSwipe: Boolean
		get() = sp.getBoolean("cursorswipe", true)
		set(v) = sp.edit().putBoolean("cursorswipe", v).apply()

	var autoUpdate: Boolean
		get() = sp.getBoolean("autoupdate", true)
		set(v) = sp.edit().putBoolean("autoupdate", v).apply()

	var lastUpdateCheck: Long
		get() = sp.getLong("lastupdate", 0L)
		set(v) = sp.edit().putLong("lastupdate", v).apply()

	/** Акцентный цвет для цветной темы. */
	var accentColor: Int
		get() = sp.getInt("accent", 0xFF6C9BFF.toInt())
		set(v) = sp.edit().putInt("accent", v).apply()

	// ---------- размеры ----------

	/** Высота ряда цифр, % от высоты клавиши. */
	var numRowHeight by int("numrowh", 90)

	/** Высота нижнего ряда (пробел), % от высоты клавиши. */
	var bottomRowHeight by int("bottomrowh", 100)

	/** Высота верхней панели, dp. */
	var barHeight by int("barh", 44)

	/** Зазор между клавишами, десятые доли dp. */
	var keyGap by int("keygap", 15)

	/** Скругление клавиш, dp. */
	var keyRadius by int("keyradius", 6)

	/** Отступ клавиатуры по бокам, dp. */
	var sidePadding by int("padside", 3)

	/** Отступ снизу, dp. */
	var bottomPadding by int("padbottom", 6)

	/** Ширина пробела, % от стандартной. */
	var spaceWidth by int("spacew", 100)

	// ---------- текст ----------

	/** Шрифт: default, condensed, serif, mono. */
	var font by str("font", "default")
	var boldKeys by bool("boldkeys", false)

	/** Размер текста на клавишах, %. */
	var keyTextSize by int("keytext", 100)

	/** Размер подсказок в углу клавиш, %. */
	var hintTextSize by int("hinttext", 100)

	/** Размер текста подсказок слов на панели, %. */
	var barTextSize by int("bartext", 100)

	/** Название раскладки на пробеле. */
	var spaceLabel by bool("spacelabel", true)

	/** Название раскладки на пустой верхней панели. */
	var barLabel by bool("barlabel", true)

	/** На Enter надпись действия поля («Готово», «Поиск»), иначе всегда стрелка. */
	var enterActionLabel by bool("enterlabel", true)

	// ---------- всплывающие окна ----------

	/** Размер увеличенного символа при нажатии, %. */
	var previewSize by int("previewsize", 100)

	/** Размер окна выбора символов при зажатии, %. */
	var altPopupSize by int("altsize", 100)

	// ---------- клавиши ----------

	var commaKey by bool("commakey", true)
	var periodKey by bool("periodkey", true)

	/** Двойное нажатие Shift включает Caps Lock. */
	var capsLockDouble by bool("capsdouble", true)

	/** Числовые поля сразу открывают цифры. */
	var autoNumPage by bool("autonum", true)

	// ---------- задержки ----------

	/** Пауза перед повтором стирания, мс. */
	var delRepeatDelay by int("delrepdelay", 400)

	/** Интервал повтора стирания, мс. */
	var delRepeatInterval by int("delrepint", 45)

	/** Окно для двойного нажатия (Shift, двойной пробел), мс. */
	var doubleTapWindow by int("dbltap", 400)

	// ---------- отклик ----------

	/** Сила вибрации 1..255, 0 = как в системе. */
	var vibStrength by int("vibstrength", 0)

	/** Вибрация при повторе стирания. */
	var delRepeatVibration by bool("delrepvib", true)

	/** Вибрация при открытии окна символов. */
	var longPressVibration by bool("lpvib", true)

	// ---------- свайп и курсор ----------

	var swipeTrail by bool("trail", true)

	/** Толщина следа свайпа, dp. */
	var trailWidth by int("trailw", 5)

	/** Прозрачность следа, 10..100 %. */
	var trailOpacity by int("trailop", 67)

	/** Сколько букв пройти, чтобы начался свайп. */
	var swipeMinKeys by int("swipemin", 3)

	/** Шаг курсора по горизонтали, dp. */
	var cursorStepX by int("cursorx", 14)

	/** Шаг курсора по вертикали, dp. */
	var cursorStepY by int("cursory", 30)

	/** Длина свайпа по пробелу для смены раскладки, dp. */
	var langSwipeDistance by int("langswipe_dist", 56)

	// ---------- подсказки слов ----------

	var suggestCount by int("suggestcount", 3)
	var learnWords by bool("learnwords", true)
	var spaceAfterSuggestion by bool("spaceaftersug", true)
	var spaceAfterSwipe by bool("spaceafterswipe", true)

	// ---------- верхняя панель ----------

	var showBar by bool("showbar", true)
	var barClip by bool("barclip", true)
	var barSettings by bool("barsettings", true)
	var barClose by bool("barclose", true)

	// ---------- эмодзи ----------

	/** Клавиша эмодзи в нижнем ряду. */
	var emojiKey by bool("emojikey", true)

	/** Недавние эмодзи, по одному на строку, новые сверху. */
	var emojiRecent by str("emojirecent", "")

	// ---------- буфер обмена ----------

	/** Сколько незакреплённых записей хранить. */
	var clipLimit by int("cliplimit", 40)

	// ---------- своя тема ----------

	fun customColor(name: String, def: Int) = sp.getInt("c_$name", def)
	fun setCustomColor(name: String, value: Int) = sp.edit().putInt("c_$name", value).apply()
}

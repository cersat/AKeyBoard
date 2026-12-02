package com.cersat.akeyboard

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
	private val sp: SharedPreferences =
		context.applicationContext.getSharedPreferences("akeyboard", Context.MODE_PRIVATE)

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
}

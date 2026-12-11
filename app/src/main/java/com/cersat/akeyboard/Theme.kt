package com.cersat.akeyboard

import android.graphics.Color

class Theme(
	val bg: Int,
	val key: Int,
	val fn: Int,
	val pressed: Int,
	val text: Int,
	val dim: Int,
	val accent: Int,
	val popup: Int,
	/** Текст и значки на акцентном цвете (Enter, выбранный символ). */
	val onAccent: Int = 0xFFFFFFFF.toInt(),
) {
	/** Цвета по именам: для своей темы. */
	fun get(name: String): Int = when (name) {
		"bg" -> bg
		"key" -> key
		"fn" -> fn
		"pressed" -> pressed
		"text" -> text
		"dim" -> dim
		"accent" -> accent
		"popup" -> popup
		else -> onAccent
	}

	companion object {
		val DARK = Theme(
			bg = 0xFF1B1B1F.toInt(),
			key = 0xFF2E2F36.toInt(),
			fn = 0xFF25262C.toInt(),
			pressed = 0xFF4A5068.toInt(),
			text = 0xFFECECF1.toInt(),
			dim = 0xFF8A8DA0.toInt(),
			accent = 0xFF6C9BFF.toInt(),
			popup = 0xFF3A3C48.toInt(),
		)
		val AMOLED = Theme(
			bg = 0xFF000000.toInt(),
			key = 0xFF17171B.toInt(),
			fn = 0xFF0F0F12.toInt(),
			pressed = 0xFF3A3F55.toInt(),
			text = 0xFFECECF1.toInt(),
			dim = 0xFF7C7F90.toInt(),
			accent = 0xFF6C9BFF.toInt(),
			popup = 0xFF2A2B33.toInt(),
		)
		val LIGHT = Theme(
			bg = 0xFFE8EAEF.toInt(),
			key = 0xFFFFFFFF.toInt(),
			fn = 0xFFCDD1DA.toInt(),
			pressed = 0xFFB5BCCB.toInt(),
			text = 0xFF1B1B1F.toInt(),
			dim = 0xFF6A6E7C.toInt(),
			accent = 0xFF2F6BFF.toInt(),
			popup = 0xFFFFFFFF.toInt(),
		)

		private fun mix(a: Int, b: Int, t: Float): Int {
			val r = (Color.red(a) * (1 - t) + Color.red(b) * t).toInt()
			val g = (Color.green(a) * (1 - t) + Color.green(b) * t).toInt()
			val bl = (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt()
			return Color.rgb(r, g, bl)
		}

		/** Цветная тема: фон и клавиши подкрашены акцентным цветом. */
		fun colored(accent: Int): Theme {
			val base = 0xFF101014.toInt()
			val white = 0xFFFFFFFF.toInt()
			return Theme(
				bg = mix(base, accent, 0.22f),
				key = mix(base, accent, 0.40f),
				fn = mix(base, accent, 0.30f),
				pressed = mix(base, accent, 0.65f),
				text = 0xFFFFFFFF.toInt(),
				dim = mix(white, accent, 0.45f),
				accent = mix(accent, white, 0.12f),
				popup = mix(base, accent, 0.50f),
			)
		}

		/** Имена цветов своей темы и подписи для настроек. */
		val COLORS = listOf(
			"bg" to "Фон",
			"key" to "Клавиши",
			"fn" to "Служебные клавиши",
			"pressed" to "Нажатая клавиша",
			"text" to "Текст",
			"dim" to "Второстепенный текст",
			"accent" to "Акцент (Enter, Shift)",
			"popup" to "Всплывающие окна",
			"onAccent" to "Текст на акценте",
		)

		fun base(id: String, accent: Int): Theme = when (id) {
			"amoled" -> AMOLED
			"light" -> LIGHT
			"color" -> colored(accent)
			else -> DARK
		}

		fun custom(p: Prefs): Theme {
			fun c(n: String) = p.customColor(n, DARK.get(n))
			return Theme(c("bg"), c("key"), c("fn"), c("pressed"), c("text"), c("dim"), c("accent"), c("popup"), c("onAccent"))
		}

		fun of(p: Prefs): Theme = if (p.theme == "custom") custom(p) else base(p.theme, p.accentColor)
	}
}

package com.cersat.akeyboard

class Theme(
	val bg: Int,
	val key: Int,
	val fn: Int,
	val pressed: Int,
	val text: Int,
	val dim: Int,
	val accent: Int,
	val popup: Int,
) {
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

		fun of(id: String): Theme = when (id) {
			"amoled" -> AMOLED
			"light" -> LIGHT
			else -> DARK
		}
	}
}

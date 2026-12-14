package com.cersat.akeyboard

import android.content.Context
import android.graphics.Paint

/** Набор эмодзи из assets/emoji.txt: одна строка на категорию, эмодзи через пробел. */
object EmojiData {
	/** Названия категорий в порядке строк файла. */
	val NAMES = listOf("Смайлы", "Люди", "Природа", "Еда", "Места", "Занятия", "Предметы", "Символы", "Флаги")

	private var cache: List<List<String>>? = null

	/** Категории без эмодзи, которых нет в шрифте телефона (иначе были бы пустые квадраты). */
	fun groups(context: Context): List<List<String>> {
		cache?.let { return it }
		val p = Paint()
		val lines = try {
			context.assets.open("emoji.txt").bufferedReader(Charsets.UTF_8).use { it.readLines() }
		} catch (e: Exception) {
			emptyList()
		}
		val g = NAMES.indices.map { i ->
			lines.getOrNull(i).orEmpty().split(' ').filter { it.isNotEmpty() && p.hasGlyph(it) }
		}
		cache = g
		return g
	}
}

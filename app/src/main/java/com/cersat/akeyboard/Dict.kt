package com.cersat.akeyboard

import android.content.Context
import java.io.File

/** Словарь одного языка: частотный список из assets + выученные слова. */
class Dict(private val context: Context, val lang: String) {

	private val words: List<String> = try {
		context.assets.open("dict/$lang.txt").bufferedReader(Charsets.UTF_8).useLines { it.toList() }
	} catch (e: Exception) {
		emptyList()
	}

	private val learned = HashMap<String, Int>()
	private var dirty = 0
	private val file get() = File(context.filesDir, "learned_$lang.txt")

	init {
		try {
			if (file.exists()) {
				for (line in file.readLines()) {
					val i = line.lastIndexOf(' ')
					if (i > 0) learned[line.substring(0, i)] = line.substring(i + 1).toIntOrNull() ?: 1
				}
			}
		} catch (e: Exception) {
			// битый файл выученных слов не страшен
		}
	}

	fun learn(word: String) {
		val w = word.lowercase()
		if (w.length < 2) return
		learned[w] = (learned[w] ?: 0) + 1
		dirty++
		if (dirty >= 20) save()
	}

	fun save() {
		if (dirty == 0) return
		dirty = 0
		try {
			val top = learned.entries.sortedByDescending { it.value }.take(3000)
			file.writeText(top.joinToString("\n") { "${it.key} ${it.value}" })
		} catch (e: Exception) {
			// не удалось сохранить, повторим позже
		}
	}

	/** Подсказки по началу слова: сначала выученные, потом частотные. */
	fun suggest(prefix: String, limit: Int = 3): List<String> {
		val p = prefix.lowercase()
		if (p.isEmpty()) return emptyList()
		val out = ArrayList<String>()
		learned.entries
			.filter { it.key.startsWith(p) && it.key != p }
			.sortedByDescending { it.value }
			.take(2)
			.forEach { out.add(it.key) }
		for (w in words) {
			if (out.size >= limit) break
			if (w.length > p.length && w.startsWith(p) && w !in out) out.add(w)
		}
		return out.take(limit).map { match(prefix, it) }
	}

	/** Слова для свайп-набора: trail — буквы клавиш по пути пальца (в нижнем регистре). */
	fun swipe(trail: List<String>, limit: Int = 3): List<String> {
		if (trail.size < 2) return emptyList()
		val first = trail.first()
		val last = trail.last()
		val scored = ArrayList<Pair<Int, String>>()
		fun consider(w: String, rank: Int) {
			if (w.length < 2 || !w.startsWith(first) || !w.endsWith(last)) return
			val comp = StringBuilder()
			var prev = ""
			var i = 0
			while (i < w.length) {
				val cp = w.codePointAt(i)
				val s = String(Character.toChars(cp))
				if (s != prev) comp.append(s)
				prev = s
				i += Character.charCount(cp)
			}
			val letters = ArrayList<String>()
			var j = 0
			while (j < comp.length) {
				val cp = comp.codePointAt(j)
				letters.add(String(Character.toChars(cp)))
				j += Character.charCount(cp)
			}
			var t = 0
			for (l in letters) {
				while (t < trail.size && trail[t] != l) t++
				if (t >= trail.size) return
				t++
			}
			val extra = trail.size - letters.size
			scored.add(Pair(rank + extra * 150, w))
		}
		for ((i, w) in words.withIndex()) consider(w, i)
		for ((w, c) in learned) consider(w, -minOf(c * 20, 500))
		return scored.sortedBy { it.first }.map { it.second }.distinct().take(limit)
	}

	companion object {
		/** Сохраняет регистр введённого начала слова. */
		fun match(prefix: String, word: String): String = when {
			prefix.length > 1 && prefix == prefix.uppercase() && prefix != prefix.lowercase() -> word.uppercase()
			prefix.isNotEmpty() && prefix[0].isUpperCase() -> word.replaceFirstChar { it.uppercase() }
			else -> word
		}

		fun langOf(layoutId: String): String = when (layoutId) {
			"en-dvorak", "en-colemak" -> "en"
			"nb" -> "no"
			else -> layoutId
		}
	}
}

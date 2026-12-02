package com.cersat.akeyboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Текстовые сокращения: слово-триггер разворачивается в текст по пробелу. */
class SnippetStore(private val context: Context) {

	class Snippet(val trigger: String, val text: String)

	private val items = ArrayList<Snippet>()
	private val file get() = File(context.filesDir, "snippets.json")

	init {
		try {
			if (file.exists()) {
				val a = JSONArray(file.readText())
				for (i in 0 until a.length()) {
					val o = a.getJSONObject(i)
					items.add(Snippet(o.getString("k"), o.getString("t")))
				}
			}
		} catch (e: Exception) {
			items.clear()
		}
	}

	private fun save() {
		try {
			val a = JSONArray()
			for (s in items) a.put(JSONObject().put("k", s.trigger).put("t", s.text))
			file.writeText(a.toString())
		} catch (e: Exception) {
			// не удалось сохранить
		}
	}

	fun list(): List<Snippet> = items.toList()

	fun find(word: String): Snippet? = items.firstOrNull { it.trigger.equals(word, ignoreCase = true) }

	/** Возвращает false, если триггер пустой или с пробелами. */
	fun add(trigger: String, text: String): Boolean {
		val k = trigger.trim()
		if (k.isEmpty() || text.isEmpty() || k.any { it.isWhitespace() }) return false
		items.removeAll { it.trigger.equals(k, ignoreCase = true) }
		items.add(Snippet(k, text))
		save()
		return true
	}

	fun remove(s: Snippet) {
		items.remove(s)
		save()
	}
}

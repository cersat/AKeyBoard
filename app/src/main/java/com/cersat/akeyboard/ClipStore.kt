package com.cersat.akeyboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** История буфера обмена: новые сверху, закреплённые всегда выше остальных. */
class ClipStore(private val context: Context) {

	class Clip(val text: String, var pinned: Boolean)

	private val items = ArrayList<Clip>()
	private val file get() = File(context.filesDir, "clips.json")

	init {
		try {
			if (file.exists()) {
				val a = JSONArray(file.readText())
				for (i in 0 until a.length()) {
					val o = a.getJSONObject(i)
					items.add(Clip(o.getString("t"), o.optBoolean("p", false)))
				}
			}
		} catch (e: Exception) {
			items.clear()
		}
	}

	private fun save() {
		try {
			val a = JSONArray()
			for (c in items) a.put(JSONObject().put("t", c.text).put("p", c.pinned))
			file.writeText(a.toString())
		} catch (e: Exception) {
			// не удалось сохранить, история останется в памяти
		}
	}

	/** Закреплённые, затем остальные: порядок для показа в панели. */
	fun list(): List<Clip> = items.filter { it.pinned } + items.filter { !it.pinned }

	fun add(text: String, limit: Int = 40) {
		val old = items.firstOrNull { it.text == text }
		val pinned = old?.pinned ?: false
		if (old != null) items.remove(old)
		items.add(0, Clip(text, pinned))
		while (items.count { !it.pinned } > limit) {
			items.remove(items.last { !it.pinned })
		}
		save()
	}

	fun togglePin(c: Clip) {
		c.pinned = !c.pinned
		save()
	}

	fun remove(c: Clip) {
		items.remove(c)
		save()
	}

	fun clearUnpinned() {
		items.removeAll { !it.pinned }
		save()
	}

	fun clearAll() {
		items.clear()
		save()
	}
}

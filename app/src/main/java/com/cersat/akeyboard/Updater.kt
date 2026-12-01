package com.cersat.akeyboard

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Проверка и установка обновлений из GitHub Releases. */
object Updater {
	private const val API = "https://api.github.com/repos/cersat/AKeyBoard/releases/latest"

	class Info(val version: String, val url: String)
	class Result(val info: Info?, val error: String?)

	fun currentVersion(ctx: Context): String = try {
		ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
	} catch (e: Exception) {
		"0"
	}

	fun check(): Result {
		return try {
			val c = URL(API).openConnection() as HttpURLConnection
			c.connectTimeout = 10000
			c.readTimeout = 10000
			c.setRequestProperty("Accept", "application/vnd.github+json")
			if (c.responseCode != 200) return Result(null, "ответ ${c.responseCode}")
			val j = JSONObject(c.inputStream.bufferedReader().readText())
			val tag = j.getString("tag_name").removePrefix("v")
			val assets = j.getJSONArray("assets")
			var url: String? = null
			for (i in 0 until assets.length()) {
				val a = assets.getJSONObject(i)
				if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
			}
			if (url == null) Result(null, "в релизе нет APK") else Result(Info(tag, url), null)
		} catch (e: Exception) {
			Result(null, e.message ?: "ошибка сети")
		}
	}

	fun isNewer(remote: String, local: String): Boolean {
		val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
		val l = local.split(".").map { it.toIntOrNull() ?: 0 }
		for (i in 0 until maxOf(r.size, l.size)) {
			val a = r.getOrElse(i) { 0 }
			val b = l.getOrElse(i) { 0 }
			if (a != b) return a > b
		}
		return false
	}

	fun canInstall(ctx: Context): Boolean =
		Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

	fun openInstallPermission(ctx: Context) {
		val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
		ctx.startActivity(i)
	}

	/** Скачивает APK через DownloadManager и открывает установщик. progress: (текст, закончено). */
	fun download(ctx: Context, info: Info, progress: (String, Boolean) -> Unit) {
		val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
		val req = DownloadManager.Request(Uri.parse(info.url))
			.setTitle("AKeyBoard ${info.version}")
			.setMimeType("application/vnd.android.package-archive")
			.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
			.setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, "AKeyBoard-${info.version}.apk")
		val id = dm.enqueue(req)
		val handler = Handler(Looper.getMainLooper())
		val poll = object : Runnable {
			override fun run() {
				val q = dm.query(DownloadManager.Query().setFilterById(id))
				var next = true
				q.use { c ->
					if (!c.moveToFirst()) {
						progress("Загрузка пропала", true)
						next = false
						return@use
					}
					when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
						DownloadManager.STATUS_SUCCESSFUL -> {
							next = false
							val uri = dm.getUriForDownloadedFile(id)
							if (uri == null) {
								progress("Не удалось открыть скачанный файл", true)
							} else {
								progress("Открываю установщик", true)
								val i = Intent(Intent.ACTION_VIEW)
									.setDataAndType(uri, "application/vnd.android.package-archive")
									.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
								ctx.startActivity(i)
							}
						}
						DownloadManager.STATUS_FAILED -> {
							next = false
							progress("Не удалось скачать", true)
						}
						else -> {
							val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
							val got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
							val pct = if (total > 0) (got * 100 / total).toInt() else 0
							progress("Скачиваю: $pct%", false)
						}
					}
				}
				if (next) handler.postDelayed(this, 500)
			}
		}
		handler.post(poll)
	}
}

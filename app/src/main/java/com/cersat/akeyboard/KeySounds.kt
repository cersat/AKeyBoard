package com.cersat.akeyboard

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Собственный звук нажатий: короткий щелчок, сгенерированный в коде.
 * Не зависит от системной настройки «звуки при касании».
 */
class KeySounds {
	private class Click(val track: AudioTrack)

	private val rate = 44100
	private val clicks = HashMap<KeyKind, Click>()
	private var volume = -1

	private fun make(freq: Double, ms: Int, vol: Float): Click {
		val n = rate * ms / 1000
		val data = ShortArray(n)
		for (i in 0 until n) {
			val t = i.toDouble() / rate
			val env = exp(-t * 180.0)
			data[i] = (sin(2 * PI * freq * t) * env * 32000 * vol).toInt().toShort()
		}
		val track = AudioTrack.Builder()
			.setAudioAttributes(
				AudioAttributes.Builder()
					.setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
					.setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
					.build(),
			)
			.setAudioFormat(
				AudioFormat.Builder()
					.setEncoding(AudioFormat.ENCODING_PCM_16BIT)
					.setSampleRate(rate)
					.setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
					.build(),
			)
			.setBufferSizeInBytes(n * 2)
			.setTransferMode(AudioTrack.MODE_STATIC)
			.build()
		track.write(data, 0, n)
		return Click(track)
	}

	private fun ensure(percent: Int) {
		if (volume == percent && clicks.isNotEmpty()) return
		release()
		volume = percent
		val v = percent.coerceIn(5, 100) / 100f
		clicks[KeyKind.CHAR] = make(1800.0, 28, v)
		clicks[KeyKind.SPACE] = make(1200.0, 34, v)
		clicks[KeyKind.DEL] = make(1000.0, 34, v)
		clicks[KeyKind.ENTER] = make(1500.0, 40, v)
	}

	fun play(kind: KeyKind, percent: Int) {
		try {
			ensure(percent)
			val c = clicks[kind] ?: clicks[KeyKind.CHAR] ?: return
			c.track.stop()
			c.track.reloadStaticData()
			c.track.play()
		} catch (e: Exception) {
			// звук не критичен
		}
	}

	fun release() {
		for (c in clicks.values) {
			try {
				c.track.release()
			} catch (e: Exception) {
				// уже освобождён
			}
		}
		clicks.clear()
	}
}

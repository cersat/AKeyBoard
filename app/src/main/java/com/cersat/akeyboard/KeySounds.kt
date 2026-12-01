package com.cersat.akeyboard

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Собственные звуки нажатий, сгенерированные в коде. Не зависят от системной
 * настройки «звуки при касании» (кроме стиля «system»).
 */
class KeySounds(context: Context) {

	companion object {
		val STYLES = listOf(
			"click" to "Щелчок",
			"soft" to "Мягкий",
			"wood" to "Деревянный",
			"tick" to "Тик",
			"system" to "Системный",
		)
	}

	private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
	private val rate = 44100
	private val tracks = HashMap<KeyKind, AudioTrack>()
	private var builtStyle = ""
	private var builtVolume = -1

	/** Параметры стиля: базовая частота, длина мс, затухание, вторая гармоника. */
	private class Spec(val freq: Double, val ms: Int, val decay: Double, val overtone: Double, val gain: Float)

	private fun spec(style: String, kind: KeyKind): Spec {
		val k = when (kind) {
			KeyKind.SPACE -> 0.65
			KeyKind.DEL -> 0.55
			KeyKind.ENTER -> 0.85
			else -> 1.0
		}
		return when (style) {
			"soft" -> Spec(600.0 * k, 50, 80.0, 0.0, 0.9f)
			"wood" -> Spec(900.0 * k, 32, 220.0, 0.55, 1f)
			"tick" -> Spec(3000.0 * k, 14, 420.0, 0.0, 0.8f)
			else -> Spec(1800.0 * k, 28, 180.0, 0.0, 1f)
		}
	}

	private fun make(sp: Spec, vol: Float): AudioTrack {
		val n = rate * sp.ms / 1000
		val data = ShortArray(n)
		for (i in 0 until n) {
			val t = i.toDouble() / rate
			val env = exp(-t * sp.decay)
			val v = sin(2 * PI * sp.freq * t) + sp.overtone * sin(2 * PI * sp.freq * 1.9 * t)
			data[i] = (v / (1.0 + sp.overtone) * env * 32000 * vol * sp.gain).toInt().toShort()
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
		return track
	}

	private fun ensure(style: String, percent: Int) {
		if (builtStyle == style && builtVolume == percent && tracks.isNotEmpty()) return
		release()
		builtStyle = style
		builtVolume = percent
		val v = percent.coerceIn(5, 100) / 100f
		for (k in listOf(KeyKind.CHAR, KeyKind.SPACE, KeyKind.DEL, KeyKind.ENTER)) {
			tracks[k] = make(spec(style, k), v)
		}
	}

	fun play(kind: KeyKind, percent: Int, style: String) {
		try {
			if (style == "system") {
				val fx = when (kind) {
					KeyKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
					KeyKind.DEL -> AudioManager.FX_KEYPRESS_DELETE
					KeyKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
					else -> AudioManager.FX_KEYPRESS_STANDARD
				}
				audio.playSoundEffect(fx, percent / 100f)
				return
			}
			ensure(style, percent)
			val t = tracks[kind] ?: tracks[KeyKind.CHAR] ?: return
			t.stop()
			t.reloadStaticData()
			t.play()
		} catch (e: Exception) {
			// звук не критичен
		}
	}

	fun release() {
		for (t in tracks.values) {
			try {
				t.release()
			} catch (e: Exception) {
				// уже освобождён
			}
		}
		tracks.clear()
		builtStyle = ""
		builtVolume = -1
	}
}

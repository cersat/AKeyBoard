package com.cersat.akeyboard

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

class AKeyboardService : InputMethodService(), KeyboardView.Listener {

	private lateinit var prefs: Prefs
	private var view: KeyboardView? = null
	private var enabled: List<LayoutDef> = emptyList()
	private var idx = 0
	private var lastShiftTap = 0L
	private var lastSpaceTap = 0L

	override fun onCreate() {
		super.onCreate()
		prefs = Prefs(this)
		loadLayouts()
	}

	private fun loadLayouts() {
		enabled = prefs.enabledLayouts.mapNotNull { Layouts.byId(it) }.ifEmpty { listOf(Layouts.all.first()) }
		idx = enabled.indexOfFirst { it.id == prefs.currentLayout }.coerceAtLeast(0)
	}

	override fun onEvaluateFullscreenMode() = false

	override fun onCreateInputView(): View {
		val v = KeyboardView(this, prefs)
		v.listener = this
		view = v
		applyState()
		return v
	}

	override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
		super.onStartInputView(info, restarting)
		loadLayouts()
		val cls = info.inputType and InputType.TYPE_MASK_CLASS
		val v = view ?: return
		v.page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE ||
			cls == InputType.TYPE_CLASS_DATETIME
		) 1 else 0
		v.shiftState = 0
		updateEnterLabel(info)
		updateAutoCaps()
		applyState()
	}

	private fun applyState() {
		val v = view ?: return
		v.layout = enabled[idx]
		v.rebuild()
	}

	private fun updateEnterLabel(info: EditorInfo) {
		val multiline = (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
		val noAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
		view?.enterLabel = if (multiline || noAction) null else when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
			EditorInfo.IME_ACTION_GO -> "Вперёд"
			EditorInfo.IME_ACTION_SEARCH -> "Поиск"
			EditorInfo.IME_ACTION_SEND -> "Отпр."
			EditorInfo.IME_ACTION_NEXT -> "Далее"
			EditorInfo.IME_ACTION_DONE -> "Готово"
			else -> null
		}
	}

	private fun updateAutoCaps() {
		val v = view ?: return
		val info = currentInputEditorInfo ?: return
		if (!prefs.autoCaps || v.shiftState == 2) return
		if ((info.inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return
		val caps = currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0
		v.shiftState = if (caps != 0) 1 else 0
	}

	// ---------- события клавиатуры ----------

	override fun onText(text: String) {
		val ic = currentInputConnection ?: return
		val v = view ?: return
		ic.commitText(text, 1)
		if (v.shiftState == 1) v.shiftState = 0
		updateAutoCaps()
		v.invalidate()
	}

	override fun onAction(kind: KeyKind) {
		val ic = currentInputConnection
		val v = view ?: return
		when (kind) {
			KeyKind.DEL -> {
				sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
				updateAutoCaps()
			}
			KeyKind.ENTER -> {
				val info = currentInputEditorInfo
				val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
				val noAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
				val multiline = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
				if (!multiline && !noAction && action != EditorInfo.IME_ACTION_NONE &&
					action != EditorInfo.IME_ACTION_UNSPECIFIED
				) ic?.performEditorAction(action)
				else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
				updateAutoCaps()
			}
			KeyKind.SPACE -> {
				val now = SystemClock.uptimeMillis()
				var done = false
				if (prefs.doubleSpacePeriod && ic != null && now - lastSpaceTap < 400) {
					val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
					if (before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
						ic.deleteSurroundingText(1, 0)
						ic.commitText(". ", 1)
						done = true
					}
				}
				if (!done) ic?.commitText(" ", 1)
				lastSpaceTap = if (done) 0 else now
				if (v.shiftState == 1) v.shiftState = 0
				updateAutoCaps()
			}
			KeyKind.SHIFT -> {
				val now = SystemClock.uptimeMillis()
				v.shiftState = when (v.shiftState) {
					0 -> 1
					1 -> if (now - lastShiftTap < 400) 2 else 0
					else -> 0
				}
				lastShiftTap = now
			}
			KeyKind.SYMBOLS -> {
				v.page = if (v.page == 0) 1 else 0
				v.rebuild()
			}
			KeyKind.PAGE -> {
				v.page = if (v.page == 1) 2 else 1
				v.rebuild()
			}
			KeyKind.LANG -> {
				idx = (idx + 1) % enabled.size
				prefs.currentLayout = enabled[idx].id
				v.page = 0
				v.layout = enabled[idx]
				v.rebuild()
			}
			KeyKind.SETTINGS -> openSettings()
			else -> Unit
		}
		v.invalidate()
	}

	override fun onLongAction(kind: KeyKind) {
		when (kind) {
			KeyKind.LANG -> (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
			KeyKind.SETTINGS -> openSettings()
			else -> Unit
		}
	}

	private fun openSettings() {
		val i = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
		startActivity(i)
	}
}

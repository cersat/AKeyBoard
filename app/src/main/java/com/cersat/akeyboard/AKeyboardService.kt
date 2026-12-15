package com.cersat.akeyboard

import android.content.ClipboardManager
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import java.util.concurrent.Executors

class AKeyboardService : InputMethodService(), KeyboardView.Listener {

	private lateinit var prefs: Prefs
	private var view: KeyboardView? = null
	private var enabled: List<LayoutDef> = emptyList()
	private var idx = 0
	private var lastShiftTap = 0L
	private var lastSpaceTap = 0L
	private val dicts = HashMap<String, Dict>()
	private lateinit var clips: ClipStore
	private lateinit var snippets: SnippetStore
	private var shownClips: List<ClipStore.Clip> = emptyList()
	private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClip(true) }
	/** Чтение буфера идёт в фоне: система может долго отдавать текст (ссылки на файлы, большие тексты). */
	private val clipReader = Executors.newSingleThreadExecutor()
	private val mainHandler = Handler(Looper.getMainLooper())

	/** Варианты последнего свайп-слова: по нажатию на подсказку оно заменяется. */
	private var swipeAlts: List<String>? = null
	private var lastSwipeWord = ""

	/** Что свайп вставил последним: слово и, если включено, пробел после него. */
	private var swipeTail = ""

	private val capsRegex = Regex("(?s)(.*[.!?…]\\s+|.*\\n|)")
	private val wordRegex = Regex("\\p{L}+$")

	override fun onCreate() {
		super.onCreate()
		prefs = Prefs(this)
		clips = ClipStore(this)
		snippets = SnippetStore(this)
		loadLayouts()
		(getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).addPrimaryClipChangedListener(clipListener)
	}

	override fun onDestroy() {
		(getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).removePrimaryClipChangedListener(clipListener)
		dicts.values.forEach { it.save() }
		super.onDestroy()
	}

	private fun loadLayouts() {
		enabled = prefs.enabledLayouts.mapNotNull { Layouts.byId(it) }.ifEmpty { listOf(Layouts.all.first()) }
		idx = enabled.indexOfFirst { it.id == prefs.currentLayout }.coerceAtLeast(0)
	}

	private fun dict(): Dict {
		val lang = Dict.langOf(enabled[idx].id)
		return dicts.getOrPut(lang) { Dict(this, lang) }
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
		v.page = if (prefs.autoNumPage && (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE ||
			cls == InputType.TYPE_CLASS_DATETIME)
		) 1 else 0
		v.shiftState = 0
		swipeAlts = null
		v.hidePanel()
		updateEnterLabel(info)
		applyState()
		updateAutoCaps()
		refreshSuggestions()
	}

	override fun onFinishInput() {
		dicts.values.forEach { it.save() }
		super.onFinishInput()
	}

	override fun onUpdateSelection(
		oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
		candidatesStart: Int, candidatesEnd: Int,
	) {
		super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
		if (swipeAlts != null) {
			val b = currentInputConnection?.getTextBeforeCursor(swipeTail.length, 0)?.toString()
			if (b != null && b != swipeTail) swipeAlts = null
		}
		updateAutoCaps()
		refreshSuggestions()
		view?.invalidate()
	}

	private fun applyState() {
		val v = view ?: return
		v.layout = enabled[idx]
		v.rebuild()
	}

	private fun updateEnterLabel(info: EditorInfo) {
		val multiline = (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
		val noAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
		view?.enterLabel = if (multiline || noAction || !prefs.enterActionLabel) null else when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
			EditorInfo.IME_ACTION_GO -> "Вперёд"
			EditorInfo.IME_ACTION_SEARCH -> "Поиск"
			EditorInfo.IME_ACTION_SEND -> "Отпр."
			EditorInfo.IME_ACTION_NEXT -> "Далее"
			EditorInfo.IME_ACTION_DONE -> "Готово"
			else -> null
		}
	}

	/** Обычное текстовое поле: не пароль, не email и не адрес. */
	private fun isPlainText(info: EditorInfo?): Boolean {
		if (info == null) return false
		if ((info.inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false
		return when (info.inputType and InputType.TYPE_MASK_VARIATION) {
			InputType.TYPE_TEXT_VARIATION_PASSWORD,
			InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
			InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
			InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
			InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
			InputType.TYPE_TEXT_VARIATION_URI,
			-> false
			else -> true
		}
	}

	/** Заглавная в начале поля, после «. », «! », «? » и новой строки. */
	private fun updateAutoCaps() {
		val v = view ?: return
		val info = currentInputEditorInfo
		if (!prefs.autoCaps || v.shiftState == 2 || !isPlainText(info)) return
		val ic = currentInputConnection ?: return
		val before = ic.getTextBeforeCursor(12, 0)?.toString() ?: return
		val want = capsRegex.matches(before)
		val state = if (want) 1 else 0
		if (v.shiftState != state) {
			v.shiftState = state
			v.invalidate()
		}
	}

	private fun refreshSuggestions() {
		val v = view ?: return
		val info = currentInputEditorInfo
		if (swipeAlts != null) return
		if (!prefs.suggestions || !isPlainText(info) ||
			(info!!.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
		) {
			v.setSuggestions(emptyList())
			return
		}
		val ic = currentInputConnection
		if (ic == null || !ic.getSelectedText(0).isNullOrEmpty()) {
			v.setSuggestions(emptyList())
			return
		}
		val before = ic.getTextBeforeCursor(30, 0)?.toString() ?: ""
		val prefix = wordRegex.find(before)?.value ?: ""
		v.setSuggestions(if (prefix.isEmpty()) emptyList() else dict().suggest(prefix, prefs.suggestCount))
	}

	private fun learnLastWord() {
		if (!prefs.suggestions || !prefs.learnWords || !isPlainText(currentInputEditorInfo)) return
		val before = currentInputConnection?.getTextBeforeCursor(30, 0)?.toString() ?: return
		val w = wordRegex.find(before)?.value ?: return
		if (w.length >= 2) dict().learn(w)
	}

	// ---------- события клавиатуры ----------

	override fun onText(text: String) {
		val ic = currentInputConnection ?: return
		val v = view ?: return
		swipeAlts = null
		if (text.isNotEmpty() && !text[0].isLetter()) learnLastWord()
		ic.commitText(if (text == "," && prefs.spaceAfterComma) ", " else text, 1)
		if (v.shiftState == 1) v.shiftState = 0
		updateAutoCaps()
		refreshSuggestions()
		v.invalidate()
	}

	override fun onSuggestion(word: String) {
		val ic = currentInputConnection ?: return
		val v = view ?: return
		val alts = swipeAlts
		val tail = ic.getTextBeforeCursor(swipeTail.length, 0)?.toString()
		if (alts != null && word in alts && tail == swipeTail) {
			ic.deleteSurroundingText(swipeTail.length, 0)
			ic.commitText(if (prefs.spaceAfterSwipe) "$word " else word, 1)
			swipeAlts = null
			lastSwipeWord = ""
			swipeTail = ""
			if (prefs.learnWords) dict().learn(word)
		} else {
			val before = ic.getTextBeforeCursor(30, 0)?.toString() ?: ""
			val prefix = wordRegex.find(before)?.value ?: ""
			// подсказка могла устареть: чужой текст не стираем
			if (prefix.isNotEmpty() && word.startsWith(prefix, ignoreCase = true)) ic.deleteSurroundingText(prefix.length, 0)
			ic.commitText(if (prefs.spaceAfterSuggestion) "$word " else word, 1)
			if (prefs.learnWords) dict().learn(word)
		}
		if (v.shiftState == 1) v.shiftState = 0
		updateAutoCaps()
		refreshSuggestions()
		v.invalidate()
	}

	override fun onSwipe(trail: List<String>) {
		val ic = currentInputConnection ?: return
		val v = view ?: return
		val words = dict().swipe(trail, prefs.suggestCount)
		if (words.isEmpty()) return
		fun cased(w: String) = when (v.shiftState) {
			1 -> w.replaceFirstChar { it.uppercase() }
			2 -> w.uppercase()
			else -> w
		}
		val shown = words.map { cased(it) }
		val prev = ic.getTextBeforeCursor(1, 0)?.toString() ?: ""
		if (prev.isNotEmpty() && !prev[0].isWhitespace() && prev[0] !in "([{«\"'") ic.commitText(" ", 1)
		lastSwipeWord = shown[0]
		swipeTail = if (prefs.spaceAfterSwipe) shown[0] + " " else shown[0]
		ic.commitText(swipeTail, 1)
		swipeAlts = shown
		v.setSuggestions(shown)
		if (v.shiftState == 1) v.shiftState = 0
		updateAutoCaps()
		v.invalidate()
	}

	override fun onSwipeLang(dir: Int) {
		val v = view ?: return
		idx = ((idx + dir) % enabled.size + enabled.size) % enabled.size
		prefs.currentLayout = enabled[idx].id
		swipeAlts = null
		v.page = 0
		v.layout = enabled[idx]
		v.rebuild()
		refreshSuggestions()
	}

	override fun onAction(kind: KeyKind) {
		val ic = currentInputConnection
		val v = view ?: return
		if (kind != KeyKind.SHIFT) swipeAlts = null
		when (kind) {
			KeyKind.DEL -> {
				sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
				updateAutoCaps()
				refreshSuggestions()
			}
			KeyKind.ENTER -> {
				learnLastWord()
				val info = currentInputEditorInfo
				val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
				val noAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
				val multiline = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
				if (!multiline && !noAction && action != EditorInfo.IME_ACTION_NONE &&
					action != EditorInfo.IME_ACTION_UNSPECIFIED
				) ic?.performEditorAction(action)
				else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
				updateAutoCaps()
				refreshSuggestions()
			}
			KeyKind.SPACE -> {
				if (expandSnippet()) {
					updateAutoCaps()
					refreshSuggestions()
					v.invalidate()
					return
				}
				learnLastWord()
				val now = SystemClock.uptimeMillis()
				var done = false
				if (prefs.doubleSpacePeriod && ic != null && now - lastSpaceTap < prefs.doubleTapWindow) {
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
				refreshSuggestions()
			}
			KeyKind.SHIFT -> {
				val now = SystemClock.uptimeMillis()
				v.shiftState = when (v.shiftState) {
					0 -> 1
					1 -> if (prefs.capsLockDouble && now - lastShiftTap < prefs.doubleTapWindow) 2 else 0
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
			KeyKind.LANG -> onSwipeLang(1)
			KeyKind.SETTINGS -> openSettings()
			KeyKind.CLOSE -> requestHideSelf(0)
			KeyKind.CLIP -> toggleClipPanel()
			KeyKind.EMOJI -> v.showEmoji()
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

	// ---------- сокращения ----------

	private val triggerRegex = Regex("[\\p{L}\\p{N}_]+$")

	/** Если слово перед курсором - сокращение, заменяет его текстом. */
	private fun expandSnippet(): Boolean {
		if (!prefs.snippetsOn || !isPlainText(currentInputEditorInfo)) return false
		val ic = currentInputConnection ?: return false
		val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: return false
		val word = triggerRegex.find(before)?.value ?: return false
		val sn = snippets.find(word) ?: return false
		ic.deleteSurroundingText(word.length, 0)
		ic.commitText(sn.text + " ", 1)
		swipeAlts = null
		return true
	}

	// ---------- буфер обмена ----------

	/**
	 * Читает системный буфер и добавляет текст в историю.
	 * changed = true: буфер только что изменился (новое копирование), текст добавляется всегда.
	 * changed = false: проверка при открытии панели, текст добавляется, только если его ещё не брали,
	 * иначе удалённая крестиком запись, которая всё ещё лежит в системном буфере, возвращалась бы.
	 */
	private fun captureClip(changed: Boolean) {
		if (!prefs.clipHistory) return
		val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
		clipReader.execute {
			val t = try {
				val sensitive = cm.primaryClipDescription?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) ?: false
				if (sensitive) null else cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
			} catch (e: Exception) {
				// доступ к буферу может быть закрыт системой
				null
			}
			if (!t.isNullOrBlank() && t.length <= 5000) mainHandler.post {
				if (!changed && t == prefs.clipSeen) return@post
				prefs.clipSeen = t
				clips.add(t, prefs.clipLimit)
				if (view?.panelOpen == true) refreshClipPanel()
			}
		}
	}

	private fun clipItems(): List<PanelItem> = shownClips.map { PanelItem(it.text, it.pinned) }

	private fun toggleClipPanel() {
		val v = view ?: return
		if (v.panelOpen) {
			v.hidePanel()
			return
		}
		shownClips = clips.list()
		captureClip(false)
		v.showPanel("Буфер обмена (точка слева закрепляет)", clipItems())
	}

	private fun refreshClipPanel() {
		shownClips = clips.list()
		view?.setPanelItems(clipItems())
	}

	override fun onPanelPick(index: Int) {
		val c = shownClips.getOrNull(index) ?: return
		currentInputConnection?.commitText(c.text, 1)
		swipeAlts = null
		view?.hidePanel()
		updateAutoCaps()
		refreshSuggestions()
	}

	override fun onPanelPin(index: Int) {
		val c = shownClips.getOrNull(index) ?: return
		clips.togglePin(c)
		refreshClipPanel()
	}

	override fun onPanelDelete(index: Int) {
		val c = shownClips.getOrNull(index) ?: return
		clips.remove(c)
		refreshClipPanel()
	}

	override fun onPanelClear() {
		clips.clearUnpinned()
		refreshClipPanel()
	}

	override fun onPanelClose() {
		view?.hidePanel()
	}

	// ---------- курсор ----------

	override fun onCursor(dx: Int, dy: Int) {
		if (dx > 0) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
		if (dx < 0) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
		if (dy > 0) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)
		if (dy < 0) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)
	}

	private fun openSettings() {
		val i = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
		startActivity(i)
	}
}

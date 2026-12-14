package com.cersat.akeyboard

enum class KeyKind { CHAR, SHIFT, DEL, ENTER, SPACE, LANG, SYMBOLS, PAGE, SPACER, SETTINGS, SUGGEST, CLOSE, CLIP, EMOJI }

/** Ряд клавиш; hf — высота ряда относительно обычной. */
class Row(val keys: List<Key>, val hf: Float = 1f)

class Key(
	val kind: KeyKind,
	val label: String = "",
	val weight: Float = 1f,
	val alts: List<String> = emptyList(),
	/** Буква: реагирует на Shift. */
	val letter: Boolean = false,
	/** Маленький символ в углу клавиши (по умолчанию первый из alts). */
	val hint: String? = null,
	/** Зажатие открывает панель знаков в два ряда, а не одну строку. */
	val grid: Boolean = false,
)

class LayoutDef(
	val id: String,
	val name: String,
	val r1: List<String>,
	val r2: List<String>,
	val r3: List<String>,
	val alts: Map<String, List<String>> = emptyMap(),
	/** Особые верхние регистры (иначе uppercase()). */
	val shiftMap: Map<String, String> = emptyMap(),
	/** Письменность без регистра: Shift меняет только то, что есть в shiftMap. */
	val caseless: Boolean = false,
) {
	fun shifted(s: String): String {
		shiftMap[s]?.let { return it }
		if (caseless) return s
		val up = s.uppercase()
		return if (up.codePointCount(0, up.length) == s.codePointCount(0, s.length)) up else s
	}
}

object Layouts {
	private fun keys(s: String) = s.split(" ").filter { it.isNotEmpty() }

	private fun alts(s: String): Map<String, List<String>> {
		val m = HashMap<String, List<String>>()
		for (part in s.trim().split(Regex("\\s+"))) {
			if (part.isEmpty()) continue
			val i = part.indexOf(':')
			val v = part.substring(i + 1)
			val list = ArrayList<String>()
			var j = 0
			while (j < v.length) {
				val c = v.codePointAt(j)
				list.add(String(Character.toChars(c)))
				j += Character.charCount(c)
			}
			m[part.substring(0, i)] = list
		}
		return m
	}

	private fun def(
		id: String,
		name: String,
		a: String,
		b: String,
		c: String,
		altStr: String = "",
		shift: Map<String, String> = emptyMap(),
		caseless: Boolean = false,
	) = LayoutDef(id, name, keys(a), keys(b), keys(c), alts(altStr), shift, caseless)

	private const val QWERTY_1 = "q w e r t y u i o p"
	private const val QWERTY_2 = "a s d f g h j k l"
	private const val QWERTY_3 = "z x c v b n m"

	val all: List<LayoutDef> = listOf(
		def(
			"en", "English", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:àáâãäåæā c:çćč e:éèêëēę i:ìíîïī l:ł n:ñń o:òóôõöøœō s:ßśš u:ùúûüū y:ýÿ z:žźż",
		),
		def(
			"ru", "Русский", "й ц у к е н г ш щ з х ъ", "ф ы в а п р о л д ж э", "я ч с м и т ь б ю",
			"е:ё ь:ъ",
		),
		def(
			"uk", "Українська", "й ц у к е н г ш щ з х ї", "ф і в а п р о л д ж є", "я ч с м и т ь б ю",
			"г:ґ ь:'",
		),
		def(
			"be", "Беларуская", "й ц у к е н г ш ў з х '", "ф ы в а п р о л д ж э", "я ч с м і т ь б ю",
			"е:ё",
		),
		def(
			"kk", "Қазақша", "й ц у к е н г ш щ з х ъ", "ф ы в а п р о л д ж э", "я ч с м и т ь б ю",
			"а:ә н:ң г:ғ у:үұ к:қ о:ө х:һ и:і ы:і ь:ъ",
		),
		def(
			"sr", "Српски", "љ њ е р т з у и о п ш ђ", "а с д ф г х ј к л ч ћ ж", "ѕ џ ц в б н м",
		),
		def(
			"de", "Deutsch", "q w e r t z u i o p ü", "a s d f g h j k l ö ä", "y x c v b n m",
			"s:ß e:€ a:àáâ o:óòô u:úùû",
		),
		def(
			"fr", "Français", "a z e r t y u i o p", "q s d f g h j k l m", "w x c v b n",
			"a:àâæáä e:éèêëę i:îïìí o:ôœòó u:ùûüú c:ç y:ÿ",
		),
		def(
			"es", "Español", QWERTY_1, "a s d f g h j k l ñ", QWERTY_3,
			"a:áà e:éè i:íï o:óò u:úü n:ñ",
		),
		def(
			"it", "Italiano", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:àá e:èé i:ìí o:òó u:ùú",
		),
		def(
			"pt", "Português", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:áàâãä c:ç e:éêè i:í o:óôõ u:úü",
		),
		def(
			"pl", "Polski", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:ą c:ć e:ę l:ł n:ń o:ó s:ś z:żź",
		),
		def(
			"cs", "Čeština", "q w e r t z u i o p", QWERTY_2, "y x c v b n m",
			"a:á c:č d:ď e:éě i:í n:ň o:ó r:ř s:š t:ť u:úů y:ý z:ž",
		),
		def(
			"ro", "Română", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:ăâ i:î s:ș t:ț",
		),
		def(
			"nl", "Nederlands", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:áä c:ç e:éèëê i:ïí n:ñ o:öó u:üú",
		),
		def(
			"sv", "Svenska", "q w e r t y u i o p å", "a s d f g h j k l ö ä", QWERTY_3,
			"e:é a:àá u:ü",
		),
		def(
			"tr", "Türkçe", "q w e r t y u ı o p ğ ü", "a s d f g h j k l ş i", "z x c v b n m ö ç",
			"e:éê a:âá u:ûú",
			shift = mapOf("i" to "İ", "ı" to "I"),
		),
		def(
			"az", "Azərbaycan", "q ü e r t y u i o p ö ğ", "a s d f g h j k l ı ə", "z x c v b n m ç ş",
			shift = mapOf("i" to "İ", "ı" to "I"),
		),
		def(
			"ka", "ქართული", "ქ წ ე რ ტ ყ უ ი ო პ", "ა ს დ ფ გ ჰ ჯ კ ლ", "ზ ხ ც ვ ბ ნ მ",
			shift = mapOf(
				"წ" to "ჭ", "რ" to "ღ", "ტ" to "თ", "ს" to "შ", "ჯ" to "ჟ", "ზ" to "ძ", "ც" to "ჩ",
			),
			caseless = true,
		),
		def(
			"el", "Ελληνικά", "ς ε ρ τ υ θ ι ο π", "α σ δ φ γ η ξ κ λ", "ζ χ ψ ω β ν μ",
			"α:ά ε:έ η:ή ι:ίϊ ο:ό υ:ύϋ ω:ώ",
		),
		def(
			"he", "עברית", "ק ר א ט ו ן ם פ", "ש ד ג כ ע י ח ל ך ף", "ז ס ב ה נ מ צ ת ץ",
			caseless = true,
		),
		def(
			"ar", "العربية", "ض ص ث ق ف غ ع ه خ ح ج د", "ش س ي ب ل ا ت ن م ك ط", "ئ ء ؤ ر ى ة و ز ظ ذ",
			"ا:أإآ و:ؤ ي:ئى ه:ة",
			caseless = true,
		),
		def(
			"bg", "Български", ", у е и ш щ к с д з ц", "ь я а о ж г т н в м ч", "ю й ъ э ф х п р л б",
		),
		def(
			"fi", "Suomi", "q w e r t y u i o p å", "a s d f g h j k l ö ä", QWERTY_3,
			"a:á o:ó s:š z:ž",
		),
		def(
			"da", "Dansk", "q w e r t y u i o p å", "a s d f g h j k l æ ø", QWERTY_3,
			"a:á e:é o:ó u:ü",
		),
		def(
			"nb", "Norsk", "q w e r t y u i o p å", "a s d f g h j k l ø æ", QWERTY_3,
			"e:éè o:óòô a:á u:ü",
		),
		def(
			"hu", "Magyar", "q w e r t z u i o p ő ú", "a s d f g h j k l é á ű", "í y x c v b n m ö ü ó",
		),
		def(
			"hr", "Hrvatski", "q w e r t z u i o p š đ", "a s d f g h j k l č ć ž", "y x c v b n m",
			"c:čć d:đ s:š z:ž",
		),
		def(
			"sk", "Slovenčina", "q w e r t z u i o p ú ä", "a s d f g h j k l ô ň", "y x c v b n m",
			"a:áä c:č d:ď e:é i:í l:ĺľ n:ň o:óô r:ŕ s:š t:ť u:ú y:ý z:ž",
		),
		def(
			"sl", "Slovenščina", "q w e r t z u i o p š đ", "a s d f g h j k l č ć ž", "y x c v b n m",
			"c:čć s:š z:ž d:đ",
		),
		def(
			"lt", "Lietuvių", "q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m",
			"a:ą c:č e:ęė i:į s:š u:ųū z:ž",
		),
		def(
			"lv", "Latviešu", "q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m",
			"a:ā c:č e:ē g:ģ i:ī k:ķ l:ļ n:ņ s:š u:ū z:ž",
		),
		def(
			"ca", "Català", QWERTY_1, QWERTY_2, QWERTY_3,
			"a:àá c:ç e:éè i:íï l:ŀ n:ñ o:òó u:úü",
		),
		def(
			"id", "Bahasa Indonesia", QWERTY_1, QWERTY_2, QWERTY_3,
		),
		def(
			"et", "Eesti", "q w e r t y u i o p ü õ", "a s d f g h j k l ö ä", QWERTY_3,
			"s:š z:ž",
		),
		def(
			"is", "Íslenska", "q w e r t y u i o p ð", "a s d f g h j k l æ ö", "z x c v b n m þ",
			"a:á e:é i:í o:ó u:ú y:ý",
		),
		def(
			"mk", "Македонски", "љ њ е р т ѕ у и о п ш ѓ", "а с д ф г х ј к л ч ќ ж", "з џ ц в б н м",
		),
		def(
			"en-dvorak", "English (Dvorak)", "' , . p y f g c r l", "a o e u i d h t n s", "; q j k x b m w v z",
			"a:àáâãäåæā e:éèêëēę i:ìíîïī o:òóôõöøœō u:ùúûüū",
		),
		def(
			"en-colemak", "English (Colemak)", "q w f p g j l u y ;", "a r s t d h n e i o", "z x c v b k m",
			"a:àáâãäåæā e:éèêëēę i:ìíîïī o:òóôõöøœō u:ùúûüū",
		),
	)

	fun byId(id: String): LayoutDef? = all.firstOrNull { it.id == id }
}

class BuildOptions(
	val numberRow: Boolean,
	val showHardSign: Boolean,
	val langButton: Boolean,
	val longSymbols: Boolean,
	/** Высота ряда цифр и нижнего ряда относительно обычной. */
	val numRowHf: Float = 0.9f,
	val bottomHf: Float = 1f,
	val commaKey: Boolean = true,
	val periodKey: Boolean = true,
	/** Множитель ширины пробела. */
	val spaceScale: Float = 1f,
	/** Клавиша эмодзи рядом с ?123. */
	val emojiKey: Boolean = true,
)

object KeyboardBuilder {
	private val SYM1 = Triple(
		keysOf("@ # $ % & - + ( ) /"),
		keysOf("* \" ' : ; ! ? ^ _ ="),
		keysOf("< > { } [ ] | \\"),
	)
	private val SYM2 = Triple(
		keysOf("~ ` | • √ π ÷ × ¶ ∆"),
		keysOf("£ € ¢ ¥ ° © ® ™ ✓ §"),
		keysOf("« » “ ” … ¿ ¡"),
	)

	/** Панель знаков (зажатие точки или запятой): два ряда по 10. */
	private val SIGN_PANEL = listOf(
		"_", ":", ";", "'", "\"", "-", "(", ")", "/", "@",
		"#", "&", "%", "*", "+", "=", "?", ",", "!", "\u2026",
	)

	/** Символы по позициям букв: зажатие любой буквенной клавиши даёт минимум один символ. */
	// "" - у этой позиции своего символа нет (запасной даётся только клавише без вариантов)
	private val ROW1_SYMS = listOf("!", "@", "#", "$", "", "^", "&", "*", "(", ")", "_", "+", "=")
	private val ROW2_SYMS = listOf("-", "%", "=", "+", "[", "]", "{", "}", ";", ":", "'", "\"", "|")
	private val ROW3_SYMS = listOf("<", ">", "/", "\\", "|", "?", "", "~", "`", "^", ",", ".")
	private val SPARE_SYMS = listOf("\u00A7", "\u00B0", "~", "`", "\u00D7", "\u00F7")

	private val DIGIT_ALTS = mapOf(
		"1" to listOf("¹", "½", "⅓", "¼", "₁"),
		"2" to listOf("²", "⅔", "₂"),
		"3" to listOf("³", "¾", "₃"),
		"4" to listOf("⁴", "₄"),
		"5" to listOf("⁵", "₅"),
		"6" to listOf("⁶", "₆"),
		"7" to listOf("⁷", "₇"),
		"8" to listOf("⁸", "∞", "₈"),
		"9" to listOf("⁹", "₉"),
		"0" to listOf("⁰", "°", "∅", "₀"),
	)

	private val SYMBOL_ALTS = mapOf(
		"-" to listOf("–", "—", "•", "_"),
		"\"" to listOf("«", "»", "“", "”", "„"),
		"'" to listOf("‘", "’", "‚", "`"),
		"!" to listOf("¡"),
		"?" to listOf("¿"),
		"$" to listOf("€", "£", "¥", "¢", "₽", "₾"),
		"%" to listOf("‰", "‱"),
		"&" to listOf("§"),
		"=" to listOf("≠", "≈", "±", "≤", "≥"),
		"+" to listOf("±", "×"),
		"(" to listOf("[", "{", "<"),
		")" to listOf("]", "}", ">"),
		"/" to listOf("\\", "|"),
		"*" to listOf("†", "‡", "★"),
		"#" to listOf("№"),
		"@" to listOf("&", "©"),
		":" to listOf(";"),
		";" to listOf(":", ","),
		"<" to listOf("«", "‹", "≤"),
		">" to listOf("»", "›", "≥"),
		"~" to listOf("\u2248", "\u223C"),
		"`" to listOf("\u00B4", "\u00A8"),
		"|" to listOf("\u00A6", "\u2016"),
		"\u2022" to listOf("\u25E6", "\u00B7", "\u25AA"),
		"\u221A" to listOf("\u221B", "\u221C"),
		"\u03C0" to listOf("\u03A0", "\u220F"),
		"\u00F7" to listOf("\u2215"),
		"\u00D7" to listOf("\u2715", "\u22C5"),
		"\u00B6" to listOf("\u00A4"),
		"\u2206" to listOf("\u2207", "\u2202"),
		"\u00A3" to listOf("\u20A4"),
		"\u20AC" to listOf("\u20A0"),
		"\u00A2" to listOf("\u00A4"),
		"\u00A5" to listOf("\u20A9", "\u20B9"),
		"\u00B0" to listOf("\u2032", "\u2033"),
		"\u00A9" to listOf("\u2117"),
		"\u00AE" to listOf("\u2120"),
		"\u2122" to listOf("\u2120"),
		"\u2713" to listOf("\u2714", "\u2717"),
		"\u00A7" to listOf("\u00B6"),
		"\u00AB" to listOf("\u2039"),
		"\u00BB" to listOf("\u203A"),
		"\u201C" to listOf("\u2018", "\u201E"),
		"\u201D" to listOf("\u2019", "\u201E"),
		"\u2026" to listOf("\u22EF", "\u2025"),
		"\u00BF" to listOf("\u00A1"),
		"\u00A1" to listOf("\u00BF"),
		"^" to listOf("\u02C6", "\u00A8"),
		"_" to listOf("\u00AF", "\u2017"),
		"{" to listOf("[", "("),
		"}" to listOf("]", ")"),
		"[" to listOf("{", "("),
		"]" to listOf("}", ")"),
		"\\" to listOf("/", "|"),
		"," to SIGN_PANEL,
		"." to SIGN_PANEL,
	)

	private fun keysOf(s: String) = s.split(" ").filter { it.isNotEmpty() }

	/** page: 0 = буквы, 1 = символы 1, 2 = символы 2. */
	fun build(def: LayoutDef, page: Int, o: BuildOptions): List<Row> {
		var r1: List<String>
		val r2: List<String>
		val r3: List<String>
		when (page) {
			1 -> { r1 = SYM1.first; r2 = SYM1.second; r3 = SYM1.third }
			2 -> { r1 = SYM2.first; r2 = SYM2.second; r3 = SYM2.third }
			else -> { r1 = def.r1; r2 = def.r2; r3 = def.r3 }
		}
		val letters = page == 0
		if (letters && !o.showHardSign && (def.id == "ru" || def.id == "kk")) r1 = r1.filter { it != "ъ" }
		val units = maxOf(r1.size.toFloat(), r2.size.toFloat(), r3.size + 2.6f, 10f)
		val rows = ArrayList<Row>()

		fun al(l: List<String>) = if (o.longSymbols) l else emptyList()

		if (o.numberRow) {
			val w = units / 10f
			rows.add(
				Row("1 2 3 4 5 6 7 8 9 0".split(" ").map { Key(KeyKind.CHAR, it, w, al(DIGIT_ALTS[it].orEmpty())) }, o.numRowHf),
			)
		}
		rows.add(Row(keyRow(r1, units, def, letters, o, 1)))
		rows.add(Row(keyRow(r2, units, def, letters, o, 2)))

		val side = (units - r3.size) / 2f
		val third = ArrayList<Key>()
		if (letters) third.add(Key(KeyKind.SHIFT, weight = side))
		else third.add(Key(KeyKind.PAGE, if (page == 1) "1/2" else "2/2", side))
		for ((i, k) in r3.withIndex()) third.add(charKey(k, def, letters, o, 3, i))
		third.add(Key(KeyKind.DEL, weight = side))
		rows.add(Row(third))

		val bottom = ArrayList<Key>()
		bottom.add(Key(KeyKind.SYMBOLS, if (page == 0) "?123" else "ABC", 1.5f))
		// ?123 и Enter занимают 3 единицы, остальное зависит от включённых клавиш
		val rest = 3f + listOf(o.emojiKey, o.langButton, o.commaKey, o.periodKey).count { it }
		if (o.emojiKey) bottom.add(Key(KeyKind.EMOJI, weight = 1f))
		if (o.langButton) bottom.add(Key(KeyKind.LANG, weight = 1f))
		if (o.commaKey) bottom.add(Key(KeyKind.CHAR, ",", 1f, al(SIGN_PANEL), hint = "?", grid = true))
		bottom.add(Key(KeyKind.SPACE, weight = (units - rest) * o.spaceScale))
		if (o.periodKey) bottom.add(Key(KeyKind.CHAR, ".", 1f, al(SIGN_PANEL), hint = "?", grid = true))
		bottom.add(Key(KeyKind.ENTER, weight = 1.5f))
		rows.add(Row(bottom, o.bottomHf))
		return rows
	}

	/** rowNo: 1..3 - ряд букв, 0 - символьные страницы; i - позиция в ряду. */
	private fun charKey(label: String, def: LayoutDef, letter: Boolean, o: BuildOptions, rowNo: Int, i: Int): Key {
		if (!letter) return Key(KeyKind.CHAR, label, 1f, if (o.longSymbols) SYMBOL_ALTS[label].orEmpty() else emptyList())
		val accents = def.alts[label].orEmpty()
		val pool = when (rowNo) {
			1 -> ROW1_SYMS
			2 -> ROW2_SYMS
			else -> ROW3_SYMS
		}
		val sym = pool[i % pool.size]
		val digit = if (rowNo == 1 && !o.numberRow && i < 10) ((i + 1) % 10).toString() else null
		var all = (accents + listOfNotNull(digit, sym.ifEmpty { null })).distinct().filter { it != label }
		var hint = digit ?: sym.ifEmpty { null }
		if (all.isEmpty()) {
			val spare = SPARE_SYMS[(rowNo * 3 + i) % SPARE_SYMS.size]
			all = listOf(spare)
			hint = spare
		}
		return Key(KeyKind.CHAR, label, 1f, if (o.longSymbols) all else emptyList(), true, hint)
	}

	private fun keyRow(
		labels: List<String>,
		units: Float,
		def: LayoutDef,
		letter: Boolean,
		o: BuildOptions,
		rowNo: Int,
	): List<Key> {
		val pad = (units - labels.size) / 2f
		val row = ArrayList<Key>()
		if (pad > 0.01f) row.add(Key(KeyKind.SPACER, weight = pad))
		for ((i, l) in labels.withIndex()) row.add(charKey(l, def, letter, o, if (letter) rowNo else 0, i))
		if (pad > 0.01f) row.add(Key(KeyKind.SPACER, weight = pad))
		return row
	}
}

package com.cersat.akeyboard

enum class KeyKind { CHAR, SHIFT, DEL, ENTER, SPACE, LANG, SYMBOLS, PAGE, SPACER, SETTINGS }

class Key(
	val kind: KeyKind,
	val label: String = "",
	val weight: Float = 1f,
	val alts: List<String> = emptyList(),
	/** Буква: реагирует на Shift. */
	val letter: Boolean = false,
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
			"а:ә н:ң г:ғ у:үұ к:қ о:ө х:һ и:і ы:і",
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

	private val PERIOD_ALTS = listOf("?", "!", ":", ";", "'", "\"", "-", "(", ")", "/", "@")
	private val COMMA_ALTS = listOf("@", "#", ";", ":", "&")

	private fun keysOf(s: String) = s.split(" ").filter { it.isNotEmpty() }

	/** page: 0 = буквы, 1 = символы 1, 2 = символы 2. */
	fun build(def: LayoutDef, page: Int, numberRow: Boolean): List<List<Key>> {
		val r1: List<String>
		val r2: List<String>
		val r3: List<String>
		when (page) {
			1 -> { r1 = SYM1.first; r2 = SYM1.second; r3 = SYM1.third }
			2 -> { r1 = SYM2.first; r2 = SYM2.second; r3 = SYM2.third }
			else -> { r1 = def.r1; r2 = def.r2; r3 = def.r3 }
		}
		val letters = page == 0
		val units = maxOf(r1.size.toFloat(), r2.size.toFloat(), r3.size + 2.6f, 10f)
		val rows = ArrayList<List<Key>>()

		if (numberRow) {
			val w = units / 10f
			rows.add("1 2 3 4 5 6 7 8 9 0".split(" ").map { Key(KeyKind.CHAR, it, w) })
		}
		rows.add(keyRow(r1, units, def, letters))
		rows.add(keyRow(r2, units, def, letters))

		val side = (units - r3.size) / 2f
		val third = ArrayList<Key>()
		if (letters) third.add(Key(KeyKind.SHIFT, weight = side))
		else third.add(Key(KeyKind.PAGE, if (page == 1) "1/2" else "2/2", side))
		for (k in r3) third.add(charKey(k, def, letters))
		third.add(Key(KeyKind.DEL, weight = side))
		rows.add(third)

		rows.add(
			listOf(
				Key(KeyKind.SYMBOLS, if (page == 0) "?123" else "ABC", 1.5f),
				Key(KeyKind.LANG, weight = 1f),
				Key(KeyKind.CHAR, ",", 1f, COMMA_ALTS),
				Key(KeyKind.SPACE, weight = units - 6f),
				Key(KeyKind.CHAR, ".", 1f, PERIOD_ALTS),
				Key(KeyKind.ENTER, weight = 1.5f),
			),
		)
		return rows
	}

	private fun charKey(label: String, def: LayoutDef, letter: Boolean): Key =
		Key(KeyKind.CHAR, label, 1f, if (letter) def.alts[label].orEmpty() else emptyList(), letter)

	private fun keyRow(labels: List<String>, units: Float, def: LayoutDef, letter: Boolean): List<Key> {
		val pad = (units - labels.size) / 2f
		val row = ArrayList<Key>()
		if (pad > 0.01f) row.add(Key(KeyKind.SPACER, weight = pad))
		for (l in labels) row.add(charKey(l, def, letter))
		if (pad > 0.01f) row.add(Key(KeyKind.SPACER, weight = pad))
		return row
	}
}

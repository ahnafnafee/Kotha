package dev.patrickgold.florisboard.ime.nlp.wm

import java.text.Normalizer

/** Pure string rules shared by the keyboard and the offline lexicon builder. */
internal object BengaliRules {
    fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

    private val vowels = mapOf(
        "a" to "আা", "A" to "আা", "i" to "ইি", "I" to "ঈী", "ee" to "ঈী",
        "u" to "উু", "U" to "ঊূ", "e" to "এে", "E" to "এে", "O" to "ওো",
        "OI" to "ঐৈ", "OU" to "ঔৌ", "rri" to "ঋৃ", "o" to "অ",
    )
    private val letters = mapOf(
        "kkh" to "ক্ষ", "kx" to "ক্ষ", "gg" to "জ্ঞ", "nj" to "ঞ্জ",
        "kh" to "খ", "gh" to "ঘ", "Ng" to "ঙ", "NG" to "ঞ", "ch" to "ছ", "jh" to "ঝ",
        "Th" to "ঠ", "Dh" to "ঢ", "th" to "থ", "dh" to "ধ", "ph" to "ফ", "bh" to "ভ",
        "sh" to "শ", "Sh" to "ষ", "Rh" to "ঢ়", "ng" to "ং", "TH" to "ৎ", "HH" to "ঃ",
        "qq" to "ঁ", "cb" to "ঁ", "k" to "ক", "q" to "ক", "g" to "গ", "c" to "চ",
        "j" to "জ", "T" to "ট", "D" to "ড", "N" to "ণ", "t" to "ত", "d" to "দ",
        "n" to "ন", "p" to "প", "f" to "ফ", "b" to "ব", "v" to "ভ", "m" to "ম",
        "z" to "য", "r" to "র", "l" to "ল", "S" to "শ", "s" to "স", "h" to "হ",
        "J" to "জ়", "R" to "ড়", "x" to "ক্স", "y" to "য়", "Y" to "য়", "Z" to "য",
        "w" to "ও", "hs" to "্", ",," to "্", "^" to "ঁ", ":" to "ঃ", "$" to "৳",
        "." to "।", ".." to ".", "..." to "...",
    )
    private val tokens = (vowels.keys + letters.keys).sortedByDescending { it.length }.groupBy { it[0] }

    // A following consonant normally starts another syllable. Join only productive clusters.
    private val clusters = mapOf(
        'ক' to "কটতলষস", 'গ' to "ণধনমল", 'ঘ' to "ন", 'ঙ' to "কখগঘমষ",
        'চ' to "চছঞ", 'জ' to "জঝঞ", 'ঞ' to "চছজঝ", 'ট' to "টম", 'ড' to "ড",
        'ণ' to "টঠডঢণনম", 'ত' to "তথনম", 'দ' to "গঘদধভম", 'ধ' to "নম",
        'ন' to "টঠডতথদধনমস", 'প' to "টতনপলস", 'ফ' to "ল", 'ব' to "জদধবল",
        'ভ' to "ল", 'ম' to "থনপফবভমল", 'ল' to "কগটডধপবভমল", 'শ' to "চছতনমল",
        'ষ' to "কটঠণপফম", 'স' to "কখটতথনপফমল", 'হ' to "ণনমল", 'ড়' to "গ",
    )

    /** A capital with no separate phonetic value inherits its lowercase token. */
    private fun token(word: String, at: Int): String? {
        val c = word[at]
        val exact = tokens[c]?.firstOrNull { word.startsWith(it, at) }
        if (exact != null || !c.isUpperCase()) return exact
        return tokens[c.lowercaseChar()]?.firstOrNull { word.startsWith(it, at, ignoreCase = true) }
    }

    fun transliterate(word: String): String {
        val out = StringBuilder()
        var consonant = false
        var soundedVowel = false
        var i = 0
        while (i < word.length) {
            val c = word[i]
            if (c == '`') {
                if (out.lastOrNull() == 'ত') out[out.lastIndex] = 'ৎ'
                consonant = false
                soundedVowel = false
                i++
                continue
            }
            if (word.startsWith("rr", i) && i + 2 < word.length && !word.startsWith("rri", i) &&
                token(word, i + 2) in letters
            ) {
                out.append("র্")
                consonant = false
                soundedVowel = false
                i += 2
                continue
            }
            val key = if (!consonant && word.startsWith("hs", i)) "h" else token(word, i)
            i += key?.length ?: 1
            val vowel = vowels[key]
            if (vowel != null) {
                if (key == "o") {
                    if (!consonant && (out.lastOrNull() ?: ' ') !in "ংঁঃ") out.append(if (soundedVowel) 'ও' else 'অ')
                    soundedVowel = false
                } else {
                    if (soundedVowel && key == "a") out.append("য়া")
                    else out.append(vowel[if (consonant) 1 else 0])
                    soundedVowel = true
                }
                consonant = false
                continue
            }
            var text = letters[key] ?: (if (c in '0'..'9') ('০' + (c - '0')) else c).toString()
            if (key == "x" && out.isEmpty()) text = "এক্স"
            if (key == "y" && out.isEmpty()) text = "ইয়"
            if ((consonant || out.lastOrNull() == '্') && key == "y") text = "য"
            if (consonant && key == "w") text = "ব"
            if (consonant && out.lastOrNull() == 'ন') {
                when (text.first()) {
                    in "কখগঘ" -> out[out.lastIndex] = 'ঙ'
                    in "চছজঝ" -> out[out.lastIndex] = 'ঞ'
                }
            }
            val prev = out.lastOrNull()
            if (consonant && (text.first() in clusters[prev].orEmpty() || key == "y" || key == "Z" || key == "w" ||
                    (key == "r" && prev != 'র'))
            ) {
                if (prev == 'র' && text == "য") out.append('\u200D')
                out.append('্')
            }
            out.append(text)
            consonant = text.first() in 'ক'..'হ' || text.first() in "ড়ঢ়য়" || key == "y"
            soundedVowel = text == "ও"
        }
        if (out.endsWith("ত্")) out.replace(out.length - 2, out.length, "ৎ")
        return normalize(out.toString())
    }

    private val latin = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng", 'চ' to "ch", 'ছ' to "chh",
        'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n", 'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh",
        'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n", 'প' to "p",
        'ফ' to "f", 'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "j", 'র' to "r", 'ল' to "l",
        'শ' to "sh", 'ষ' to "sh", 'স' to "s", 'হ' to "h", 'ড়' to "r", 'ঢ়' to "rh", 'য়' to "y",
    )
    private val signs = mapOf(
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u", 'ঋ' to "ri",
        'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou", 'া' to "a", 'ি' to "i", 'ী' to "i",
        'ু' to "u", 'ূ' to "u", 'ৃ' to "ri", 'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou",
        'ং' to "ng", 'ঁ' to "n", 'ৎ' to "t", 'ঃ' to "h", '্' to "", '।' to ".",
    )

    fun romanize(word: String): String {
        val s = normalize(word).replace("ড়", "ড়").replace("ঢ়", "ঢ়").replace("য়", "য়")
            .replace("\u200D", "").replace("\u200C", "")
        val out = StringBuilder()
        for ((i, c) in s.withIndex()) {
            val prev = s.getOrNull(i - 1)
            val next = s.getOrNull(i + 1)
            val letter = latin[c]
            if (letter == null) {
                out.append(signs[c] ?: (if (c in '০'..'৯') '0' + (c - '০') else c).toString())
                continue
            }
            val joined = prev == '্'
            out.append(when {
                joined && c == 'য' -> "y"
                joined && c == 'ব' && s.getOrNull(i - 2) == 'স' -> "w"
                c == 'চ' && s.startsWith("চ্ছ", i) -> "c"
                c == 'ঙ' && next == '্' && s.getOrNull(i + 2) == 'গ' -> "n"
                else -> letter
            })
            val inherent = when {
                c == 'য়' || next == '্' -> false
                next == null -> joined || c in "ভহড়ঢ়"
                next in latin -> joined || i == 0 || s.getOrNull(i + 2) !in signs
                else -> next == 'ও' || next == 'ই'
            }
            if (inherent) out.append('o')
        }
        return out.toString()
    }

    /** Retain the vowel skeleton but accept common aspiration and spelling differences. */
    fun fold(key: String): String = key.replace("chh", "s").replace("ch", "s").replace("sh", "s")
        .replace("bh", "b").replace('v', 'b').replace("ph", "f").replace("ee", "i")
        .replace("oo", "u").replace("kh", "k").replace("gh", "g").replace("dh", "d")
        .replace("th", "t").replace('c', 's').replace('z', 'j')
}

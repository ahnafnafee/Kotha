package dev.patrickgold.florisboard.ime.nlp.wm

import android.content.Context
import java.io.IOException
import java.io.InputStream

/** Latin spelling stays in the editor until the keyboard accepts a Bengali candidate. */
internal object BengaliPhonetic {
    private const val ASSET = "ime/bangla/phonetic.tsv"

    // Common speech forms also work while the dictionary is warming up.
    private val common = mapOf(
        "ami" to "আমি", "amar" to "আমার", "amake" to "আমাকে", "amk" to "আমাকে",
        "tumi" to "তুমি", "tomar" to "তোমার", "tmr" to "তোমার", "tomake" to "তোমাকে",
        "bhalo" to "ভালো", "valo" to "ভালো", "achhi" to "আছি", "achi" to "আছি", "asi" to "আছি",
        "dhormo" to "ধর্ম", "porjonto" to "পর্যন্ত", "tarpor" to "তারপর", "trpr" to "তারপর",
        "boltiso" to "বলতিছো", "plz" to "প্লিজ", "taka" to "টাকা", "tk" to "টাকা",
        "ekhon" to "এখন", "akon" to "এখন", "bashay" to "বাসায়", "jacchi" to "যাচ্ছি",
        "jabo" to "যাবো", "te" to "তে", "kalke" to "কালকে", "ajke" to "আজকে",
        "thakbo" to "থাকবো", "ki" to "কি", "koro" to "করো", "kemon" to "কেমন",
        "ache" to "আছে", "achhe" to "আছে", "korcho" to "করছো", "chhilo" to "ছিল",
        "apni" to "আপনি", "bangla" to "বাংলা", "bangladesh" to "বাংলাদেশ", "dhaka" to "ঢাকা",
        "bhai" to "ভাই", "amra" to "আমরা", "ekta" to "একটা", "boi" to "বই",
        "bhalobashi" to "ভালোবাসি", "valobashi" to "ভালোবাসি", "kothay" to "কোথায়",
        "korchi" to "করছি", "korbo" to "করবো", "korso" to "করছো", "kichu" to "কিছু",
        "amader" to "আমাদের", "bhabi" to "ভাবি", "khabar" to "খাবার", "onek" to "অনেক",
        "dhonnobad" to "ধন্যবাদ", "bhalobasha" to "ভালোবাসা", "bhalobasa" to "ভালোবাসা",
        "bari" to "বাড়ি", "barite" to "বাড়িতে", "kal" to "কাল", "basha" to "বাসা",
    ).mapValues { BengaliRules.normalize(it.value) }
    private val preferred = common.entries.reversed().associate { it.value to it.key }
    private val endings = mapOf(
        "gulote" to "গুলোতে", "gulor" to "গুলোর", "gulo" to "গুলো", "guli" to "গুলি",
        "gula" to "গুলা", "derke" to "দেরকে", "der" to "দের", "tar" to "টার",
        "take" to "টাকে", "ta" to "টা", "ti" to "টি", "ra" to "রা", "ke" to "কে",
        "te" to "তে", "er" to "ের", "r" to "র", "e" to "ে",
    )
    @Volatile private var lexicon: BengaliLexicon? = null

    @Synchronized
    fun preload(context: Context) {
        if (lexicon != null) return
        try {
            context.assets.open(ASSET).use { load(it) }
        } catch (_: IOException) {
            // Keep the independent phonetic rules usable if the optional data cannot be read.
        }
    }

    internal fun load(stream: InputStream) {
        lexicon = BengaliLexicon(stream)
    }

    private fun attach(base: String, suffix: String): String {
        val vowel = base.last() in "ািীুূৃেৈোৌঅআইঈউঊএঐওঔ"
        val join = when {
            base.endsWith('ই') && suffix in listOf("ের", "র") -> "য়ের"
            base.endsWith('ই') && suffix == "ে" -> "য়ে"
            vowel && suffix == "ের" -> "র"
            vowel && suffix == "ে" -> "য়"
            !vowel && suffix == "র" -> "ের"
            else -> suffix
        }
        val stem = if (base.endsWith('ৎ')) base.dropLast(1) + 'ত' else base
        return stem + join
    }

    /** Find one known stem, preferring longer endings. Never split a lone ambiguous letter. */
    private fun inflection(key: String): String? {
        for ((ending, suffix) in endings) {
            if (key.length < ending.length + 2 || !key.endsWith(ending)) continue
            val stem = key.dropLast(ending.length)
            val base = common[stem] ?: lexicon?.lookup("a$stem")?.substringBefore('\t') ?: continue
            return attach(base, suffix)
        }
        return null
    }

    fun recognizes(word: String): Boolean {
        if (word.length !in 2..48) return false
        val key = word.lowercase()
        if (key in common) return true
        val data = lexicon ?: return false
        return data.lookup("a$key") != null || (key.length >= 4 && data.lookup("x$key") == null && inflection(key) != null)
    }

    fun candidates(word: String): List<String> {
        if (word.isBlank() || word.length > 64) return emptyList()
        val data = lexicon
        val key = word.lowercase()
        val forms = linkedSetOf<String>()
        val raw = BengaliRules.transliterate(word)
        // Explicit case, signs and join controls let a typist override the spelling map.
        if (word.drop(1).any(Char::isUpperCase) || word.length == 1 || word.any { it in "`^:" }) forms.add(raw)
        common[key]?.let(forms::add)
        val exact = data?.lookup("a$key") ?: data?.lookup("x$key")
        exact?.splitToSequence('\t')?.forEach(forms::add)
        if (key.length > 2) inflection(key)?.let(forms::add)
        forms.add(raw)
        if (key.length >= 3) data?.lookup("f" + BengaliRules.fold(key))?.splitToSequence('\t')?.forEach(forms::add)
        if (forms.size < 3 && data != null) {
            for (ending in completions(key)) {
                data.lookup("a$ending")?.substringBefore('\t')?.let(forms::add)
                if (forms.size == 3) break
            }
        }
        return forms.filter(String::isNotEmpty).take(8)
    }

    fun romanize(word: String): String {
        val normalized = BengaliRules.normalize(word)
        return preferred[normalized] ?: BengaliRules.romanize(normalized)
    }

    fun completions(prefix: String): List<String> {
        if (prefix.length !in 1..48) return emptyList()
        val key = prefix.lowercase()
        val ranked = lexicon?.lookup("p$key")?.split('\t')
        return ranked ?: common.keys.filter { it.length > key.length && it.startsWith(key) }.take(8)
    }
}

/** Binary search the pre-ranked UTF-8 table without allocating a map of every spelling. */
private class BengaliLexicon(stream: InputStream) {
    private val bytes = stream.readBytes()
    private val starts = IntArray(bytes.count { it == 10.toByte() } + 1).also { index ->
        var line = 0
        for (i in bytes.indices) if (bytes[i] == 10.toByte()) index[++line] = i + 1
    }

    fun lookup(key: String): String? {
        if (key.any { it !in 'a'..'z' }) return null
        var low = 0
        var high = starts.size - 1
        while (low < high) {
            val mid = (low + high) ushr 1
            val start = starts[mid]
            var i = 0
            while (i < key.length && bytes[start + i].toInt() == key[i].code) i++
            val difference = bytes[start + i].toInt() - (key.getOrNull(i)?.code ?: 9)
            when {
                difference < 0 -> low = mid + 1
                difference > 0 -> high = mid
                else -> return bytes.decodeToString(start + i + 1, starts[mid + 1] - 1)
            }
        }
        return null
    }
}

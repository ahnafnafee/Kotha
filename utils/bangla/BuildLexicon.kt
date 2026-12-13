package dev.patrickgold.florisboard.ime.nlp.wm

import java.io.File

/** Offline only. The generated rows have ASCII keys for cheap direct lookup on Android. */
fun main(args: Array<String>) {
    val app = File(args[0], "app")
    val dic = app.resolve("src/main/assets/dictionaries")
    val frequencies = mutableMapOf<String, Int>()
    val forms = mutableMapOf<String, MutableSet<String>>()
    val folded = mutableMapOf<String, MutableSet<String>>()
    val prefix = mutableMapOf<String, MutableList<String>>()
    val excluded = mutableSetOf<String>()
    val priority = mutableMapOf<String, Int>()
    val output = sortedMapOf<String, String>()

    fun add(key: String, word: String, rank: Int) {
        if (key.length !in 1..48 || key.any { it !in 'a'..'z' } || word.none { it in 'অ'..'হ' }) return
        // Leave Latin product abbreviations with an unpronounceable final cluster alone.
        if (key.endsWith("tgpt")) return
        forms.getOrPut(key, ::linkedSetOf).add(word)
        priority[key] = maxOf(rank, priority[key] ?: 0)
        folded.getOrPut(BengaliRules.fold(key), ::linkedSetOf).add(word)
    }
    app.resolve("dictionaries-src/en.txt").forEachLine { excluded.add(it.substringBefore(' ').lowercase()) }
    app.resolve("dictionaries-src/bn.txt").forEachLine { line ->
        val count = line.substringAfterLast(' ').toIntOrNull()
        if (!line.startsWith('#') && count != null) {
            val word = BengaliRules.normalize(line.substringBefore(' '))
            frequencies[word] = maxOf(frequencies[word] ?: 0, count)
        }
    }
    for (name in listOf("en_bn.tsv", "bn_rom.tsv")) {
        var imported = false
        var order = 0
        dic.resolve(name).forEachLine { line ->
            if (line.startsWith("# --- Imported")) imported = true
            if (!line.startsWith('#') && '\t' in line) {
                val key = line.substringBefore('\t').lowercase()
                val word = BengaliRules.normalize(line.substringAfter('\t').substringBefore('\t').trim())
                if (name == "en_bn.tsv" && !imported) excluded.add(key)
                val rank = if (name == "bn_rom.tsv") 20000 - order++ else 10
                add(key, word, rank)
            }
        }
    }
    frequencies.entries.sortedByDescending { it.value }.forEach { (word, count) ->
        val spelling = BengaliRules.romanize(word)
        add(spelling, word, count)
    }
    for ((key, names) in forms.entries.sortedByDescending { priority[it.key] }) {
        val eligible = key !in excluded && key.length >= 2
        val namespace = if (eligible) "a" else "x"
        output[namespace + key] = names.take(5).joinToString("\t")
        if (!eligible) continue
        for (n in 1 until key.length) {
            val group = prefix.getOrPut(key.take(n), ::mutableListOf)
            if (group.size < 8) group.add(key)
        }
    }
    for ((key, names) in folded) {
        val best = names.sortedByDescending { frequencies[it] ?: 0 }.take(5)
        if (key.length >= 2 && (names.size > 1 || key !in forms)) output["f$key"] = best.joinToString("\t")
    }
    for ((key, names) in prefix) output["p$key"] = names.joinToString("\t")
    val asset = File("app/src/main/assets/ime/bangla/phonetic.tsv")
    asset.parentFile?.mkdirs()
    asset.bufferedWriter().use { writer ->
        for ((key, row) in output) writer.write("$key\t$row\n")
    }
    println("${forms.size} spellings, ${frequencies.size} words, ${prefix.size} prefixes, ${asset.length()} bytes")
}

package dev.patrickgold.florisboard.ime.editor

/** Extend older ICU boundaries that stop inside a Bengali consonant conjunct. */
internal object BengaliCluster {
    private const val VIRAMA = '\u09cd'
    private const val NUKTA = '\u09bc'
    private const val ZWJ = '\u200d'

    private fun Char.consonant() = this in '\u0995'..'\u09b9' || this in "ড়ঢ়য়ৎৰৱ"

    private fun Char.mark() = this in '\u0981'..'\u0983' || this in '\u09be'..'\u09c4' ||
        this in '\u09c7'..'\u09c8' || this in '\u09cb'..'\u09cd' || this == NUKTA ||
        this == '\u09d7' || this in '\u09e2'..'\u09e3'

    fun deleteLength(before: String, measured: Int): Int {
        val last = before.lastOrNull() ?: return measured
        if (last !in '\u0980'..'\u09ff' && last != ZWJ) return measured
        var start = before.lastIndex
        if (last == ZWJ && before.getOrNull(start - 1) == VIRAMA) start--
        while (start >= 0 && before[start].mark()) start--
        if (start < 0 || !before[start].consonant()) return measured
        while (start > 0) {
            var i = start - 1
            if (before[i] == ZWJ) i--
            if (before.getOrNull(i) != VIRAMA) break
            i--
            if (before.getOrNull(i) == NUKTA) i--
            if (i < 0 || !before[i].consonant()) break
            start = i
        }
        return maxOf(measured, before.length - start)
    }
}

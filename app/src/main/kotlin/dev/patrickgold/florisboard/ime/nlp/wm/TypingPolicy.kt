package dev.patrickgold.florisboard.ime.nlp.wm

/** A null replacement means that the literal token should survive a word boundary. */
internal object TypingPolicy {
    fun replacement(mode: TypingMode, word: String): String? {
        if (!isRomanWord(word)) return null
        val input = when (mode) {
            TypingMode.ENGLISH, TypingMode.BANGLISH -> return null
            TypingMode.MIXED -> {
                // Leave initials, acronyms and brand capitalization alone.
                if (word.drop(1).any { it.isUpperCase() }) return null
                word.lowercase().takeIf(BengaliPhonetic::recognizes) ?: return null
            }
            TypingMode.PHONETIC -> word
        }
        return BengaliPhonetic.candidates(input).firstOrNull { candidate ->
            candidate.any { it in '\u0980'..'\u09FF' }
        }
    }

    fun isRomanWord(word: String) =
        word.length in 1..64 && word.all { it in 'a'..'z' || it in 'A'..'Z' }

    /** Reject selections inside a token and fragments of addresses, account names and tags. */
    fun isStandalone(before: String, after: String, word: String): Boolean {
        if (!isRomanWord(word) || !before.endsWith(word)) return false
        val previous = before.getOrNull(before.length - word.length - 1)
        if (previous != null && !previous.isWhitespace() && previous !in "([{\"“‘,;:!?।") return false
        val next = after.firstOrNull() ?: return true
        return next.isWhitespace() || next in ")]}\"”’,;:!?।" ||
            next == '.' && after.getOrNull(1)?.isLetterOrDigit() != true
    }
}

/** An undo belongs to a single cursor position and the immediately preceding conversion. */
internal data class TypingEdit(
    val mode: TypingMode,
    val start: Int,
    val literal: String,
    val converted: String,
    val boundary: String,
    val restored: Boolean = false,
) {
    fun matchingSuffix(currentMode: TypingMode, cursor: Int, before: String): String? {
        if (mode != currentMode || start < 0) return null
        val expected = if (restored) literal else converted + boundary
        val suffix = when (cursor - start) {
            expected.length -> expected
            expected.length + 1 -> if (!restored && boundary != " " && boundary != "\n") "$expected " else null
            else -> null
        }
        return suffix?.takeIf { before.endsWith(it) }
    }
}
package dev.patrickgold.florisboard.ime.nlp.wm

import android.content.Context
import dev.patrickgold.florisboard.ime.nlp.SuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.latin.OfflineEnglishModel
import dev.patrickgold.florisboard.ime.nlp.latin.PreviousWords
import dev.patrickgold.florisboard.ime.text.key.KeyVariation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Language choice is request-local. Gemma can reuse a prefix until the next field or privacy change. */
internal object MultilingualPredictions {
    private val workers = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun eligible(language: String, variation: KeyVariation, before: String): Boolean {
        if (language != "en" && language != "bn") return false
        if (variation != KeyVariation.NORMAL && variation != KeyVariation.ALL) return false
        val token = before.takeLast(128).takeLastWhile { !it.isWhitespace() }
        return '@' !in token && '/' !in token && '.' !in token
    }

    fun context(before: String, mode: TypingMode): List<String> =
        (1..8).mapNotNull { PreviousWords.inSentence(before, it) }.asReversed().map { word ->
            if (mode != TypingMode.ENGLISH && word.any { it in '\u0980'..'\u09ff' }) {
                BengaliPhonetic.romanize(word).ifBlank { word }
            } else word
        }

    fun bilingual(mode: TypingMode, before: String): Boolean = when (mode) {
        TypingMode.ENGLISH -> false
        TypingMode.BANGLISH, TypingMode.PHONETIC -> true
        TypingMode.MIXED -> (1..3).any { depth ->
            val word = PreviousWords.inSentence(before, depth)
            word != null && (word.any { it in '\u0980'..'\u09ff' } || BengaliPhonetic.recognizes(word))
        }
    }

    // Await a separate worker so an uncancellable native call cannot keep the editor
    // job suspended past the deadline. A late result has no publication path.
    internal suspend fun bounded(
        budgetMs: Long,
        predict: suspend () -> List<Pair<String, Double>>,
    ): List<Pair<String, Double>> {
        val caller = currentCoroutineContext()
        caller.ensureActive()
        val work = workers.async {
            caller.ensureActive()
            predict()
        }
        return try {
            withTimeoutOrNull(budgetMs) { work.await() }.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: LinkageError) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        } finally {
            work.cancel()
        }
    }

    suspend fun forecast(
        app: Context,
        history: List<String>,
        bilingual: Boolean,
        engine: PredictionEngine,
    ): OfflineEnglishModel.Forecast? {
        val predictions = when {
            bilingual -> bounded(70) { BanglishEngine.predict(app, history) }
            engine == PredictionEngine.GEMMA -> bounded(350) { GemmaEngine.predict(app, history) }
            else -> emptyList()
        }
        forecastOf(predictions, history, bilingual)?.let { return it }
        if (bilingual) {
            forecastOf(BanglishEngine.quick(history), history, true)?.let { return it }
        }
        return OfflineEnglishModel.predict(app, history)
    }

    // Preserve probability mass outside the returned beam. Renormalizing just the
    // winners would make a weak model outrank an established personal phrase.
    fun forecastOf(
        raw: List<Pair<String, Double>>,
        history: List<String>,
        bilingual: Boolean,
    ): OfflineEnglishModel.Forecast? {
        val clean = raw.filter { (word, score) ->
            word.length in 1..64 && word.any { it.isLetter() } &&
                word.all { it.isLetter() || it in "'’-" } &&
                (word.length > 1 || word.equals("i", true) || word.equals("a", true)) &&
                !word.equals(history.lastOrNull(), ignoreCase = true) &&
                score.isFinite() && score > 0.0 && score <= 1.0
        }.sortedByDescending { it.second }.distinctBy {
            if (bilingual) identity(it.first) else it.first.lowercase()
        }.take(8)
        if (clean.isEmpty()) return null
        val mass = clean.sumOf { it.second }.coerceAtLeast(1.0)
        return OfflineEnglishModel.Forecast(
            alternatives = clean.map { (word, probability) -> word to probability / mass },
            extension = null,
            unknown = false,
            hasHistory = history.size > 1,
        )
    }

    // Preserve the most confident Latin spelling when the same word appears
    // twice in a beam (e.g. kaj, kaaj). Do not fold distinct English words.
    fun identity(word: String): String {
        val key = word.lowercase()
        if (' ' in key) return key
        if (!BengaliPhonetic.recognizes(key)) {
            // An expanded vowel in a romanized spelling may be absent from the lexicon.
            val short = key.replace("aa", "a")
            return if (short != key && BengaliPhonetic.recognizes(short)) identity(short) else short
        }
        return BengaliPhonetic.candidates(key).firstOrNull() ?: key
    }

    fun present(
        mode: TypingMode,
        typed: String,
        ranked: List<SuggestionCandidate>,
    ): List<SuggestionCandidate> {
        if (mode == TypingMode.ENGLISH) return ranked
        if (typed.isBlank()) {
            if (mode == TypingMode.BANGLISH) return ranked
            return ranked.map { candidate ->
                if (candidate !is WordSuggestionCandidate) return@map candidate
                val word = candidate.text.toString()
                val label = word.split(' ').joinToString(" ") { TypingPolicy.replacement(mode, it) ?: it }
                if (label == word) candidate else candidate.copy(
                    text = label,
                    nextWordContext = candidate.nextWordContext?.copy(sourceWord = word),
                )
            }.distinctBy { it.text.toString().lowercase() }
        }
        if (!TypingPolicy.isRomanWord(typed)) return ranked
        if (mode == TypingMode.MIXED && typed.drop(1).any { it.isUpperCase() }) return ranked
        fun option(text: String) = WordSuggestionCandidate(
            text = text,
            confidence = 0.8,
            isEligibleForAutoCommit = false,
            isEligibleForUserRemoval = false,
        )
        val phonetic = mode == TypingMode.PHONETIC ||
            mode == TypingMode.MIXED && BengaliPhonetic.recognizes(typed)
        val candidates = if (phonetic) {
            val labels = BengaliPhonetic.candidates(typed)
            if (labels.isEmpty()) return ranked
            listOf(option(typed), option(labels.first())) + labels.drop(1).map(::option) + ranked
        } else {
            val completions = BengaliPhonetic.completions(typed).filterNot { it.equals(typed, true) }
            if (mode == TypingMode.MIXED && !BengaliPhonetic.recognizes(typed)) {
                val script = BengaliPhonetic.candidates(typed).firstOrNull() ?: return ranked
                ranked.take(2) + option(script) + ranked.drop(2)
            } else if (completions.isEmpty()) {
                ranked
            } else {
                val personal = ranked.firstOrNull {
                    !it.text.toString().equals(typed, true) && it.text.startsWith(typed, true)
                }
                listOf(option(typed), personal ?: option(completions.first())) + completions.map(::option) + ranked
            }
        }
        return candidates.distinctBy { it.text.toString().lowercase() }.take(8)
    }
}

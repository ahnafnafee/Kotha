/*
 * Copyright (C) 2026 SwiftFloris Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.editor

import dev.patrickgold.florisboard.ime.nlp.AutoCommitSuppression
import dev.patrickgold.florisboard.ime.nlp.PunctuationRule
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class EditorInputBehaviorPolicyTest : FunSpec({
    val pairedPunctuationRule = PunctuationRule(
        id = "test",
        symbolsPrecedingAutoSpace = ".,?!",
        symbolsFollowingAutoSpace = "([{",
        symbolsPrecedingPhantomSpace = ".,?!",
        symbolsFollowingPhantomSpace = "([{",
        symbolsTerminatingSentence = ".?!",
    )

    test("a space typed after the keyboard's own space is absorbed") {
        fun absorb(text: String, before: String, auto: Boolean = true) =
            EditorInputBehaviorPolicy.shouldAbsorbSpace(text, before, isCursorAfterAutoSpace = auto)
        absorb(" ", " ") shouldBe true
        // A space the user typed, or one already followed by something else, is left alone.
        absorb(" ", " ", auto = false) shouldBe false
        absorb(" ", ",") shouldBe false
        absorb(" ", "") shouldBe false
        absorb("a", " ") shouldBe false
        absorb("  ", " ") shouldBe false
    }

    test("the keyboard's own space is remembered by position until the next edit") {
        val autoSpace = EditorInstance.AutoSpaceState()
        autoSpace.cursor shouldBe -1
        autoSpace.setActive()
        autoSpace.markCursor(9)
        // Two edits in a row report their cursors late: neither report forgets the position.
        autoSpace.setInactiveFromUpdate()
        autoSpace.setInactiveFromUpdate()
        autoSpace.isActive shouldBe false
        autoSpace.cursor shouldBe 9
        autoSpace.setInactive()
        autoSpace.cursor shouldBe -1
        autoSpace.markCursor(4)
        autoSpace.setActive()
        autoSpace.cursor shouldBe -1
    }

    test("punctuation after a word and a space attaches to the word") {
        fun pull(text: String, before: String, enabled: Boolean = true) =
            EditorInputBehaviorPolicy.shouldPullPunctuationBack(text, before, enabled, false, true)
        for (mark in listOf(",", ".", "!", "?", ";")) pull(mark, "o ") shouldBe true
        pull(",", "7 ") shouldBe true
        pull(":", "o ") shouldBe false
        pull(",", "o") shouldBe false
        pull(",", ". ") shouldBe false
        pull(",", "  ") shouldBe false
        pull(",", " ") shouldBe false
        pull("a", "o ") shouldBe false
        pull(",", "o ", enabled = false) shouldBe false
        EditorInputBehaviorPolicy.shouldPullPunctuationBack(",", "o ", true, true, true) shouldBe false
    }

    test("address punctuation uses the current token only") {
        for (text in listOf("email name+work@example", "WWW", "www.example", "https://docs",
            "http://localhost/file", "site.co", "see example.com/path", "user@server.co")) {
            AddressSpacing.isAddress(text) shouldBe true
        }
        for (text in listOf("hello", "wwwish", "example.org today", "mail me@host now", "hello.worldly")) {
            AddressSpacing.isAddress(text) shouldBe false
        }
    }

    test("an automatic space can be reclaimed for domains and dotted email names") {
        fun type(keys: String, auto: Boolean = false): String {
            var state = AddressSpacing.PendingDot(5)
            for (key in keys) {
                val before = "word." + state.tail
                state = checkNotNull(state.advance(before, before.length, key.toString(), auto))
            }
            return "word." + state.tail
        }
        type("com") shouldBe "word.com"
        type("Com", auto = true) shouldBe "word.com"
        type("NET") shouldBe "word.NET"
        type("Smith@", auto = true) shouldBe "word.smith@"
        type("Company", auto = true) shouldBe "word. Company"
        type("Today") shouldBe "word. Today"
    }

    test("address repair stops on edits or explicit separators") {
        val pending = AddressSpacing.PendingDot(5, "co", joined = true)
        pending.advance("word.co", 6, "m", false) shouldBe null
        pending.advance("word.ca", 7, "m", false) shouldBe null
        pending.advance("word.co", 7, " ", false) shouldBe null
        pending.advance("word.co", 7, "more", false) shouldBe null
    }

    test("backspace rejection protects the original autocorrect slot from reacceptance") {
        val suppression = AutoCommitSuppression()

        suppression.rememberAccepted(originalText = "teh", correctedText = "the", wordStart = 0)
        suppression.rejectAccepted(textBeforeSelection = "the ", cursorPosition = 4) shouldBe true

        suppression.shouldSuppress(currentWord = "teh", candidateText = "the", currentWordStart = 0) shouldBe true
        suppression.shouldKeepTypedLiteral(currentWord = "teh", currentWordStart = 0) shouldBe true
    }

    test("auto-space inserts before paired opening punctuation when text touches it") {
        EditorInputBehaviorPolicy.shouldInsertAutoSpaceBefore(
            text = "(",
            textBeforeCursor = "hello",
            punctuationRule = pairedPunctuationRule,
            isAutoSpacePunctuationEnabled = true,
            isRawInputEditor = false,
            isNormalKeyVariation = true,
        ) shouldBe true
    }

    test("auto-space inserts after terminal punctuation for non-numeric current words") {
        EditorInputBehaviorPolicy.shouldInsertAutoSpaceAfter(
            text = ".",
            textBeforeCursor = "hello",
            currentWordText = "hello",
            punctuationRule = pairedPunctuationRule,
            isAutoSpaceActive = false,
            isAutoSpacePunctuationEnabled = true,
            isRawInputEditor = false,
            isNormalKeyVariation = true,
        ) shouldBe true
    }

    test("auto-space does not split numeric punctuation") {
        EditorInputBehaviorPolicy.shouldInsertAutoSpaceAfter(
            text = ".",
            textBeforeCursor = "3",
            currentWordText = "3",
            punctuationRule = pairedPunctuationRule,
            isAutoSpaceActive = false,
            isAutoSpacePunctuationEnabled = true,
            isRawInputEditor = false,
            isNormalKeyVariation = true,
        ) shouldBe false
    }

    test("phantom space inserts between an accepted word and the next typed word") {
        EditorInputBehaviorPolicy.shouldInsertPhantomSpace(
            text = "world",
            textBeforeCursor = "hello",
            punctuationRule = pairedPunctuationRule,
            isActive = true,
            forceActive = false,
            isSelectionValid = true,
            selectionStart = 5,
            supportsAutoSpace = true,
        ) shouldBe true
    }

    test("phantom space is disabled for no-auto-space locales") {
        EditorInputBehaviorPolicy.shouldInsertPhantomSpace(
            text = "world",
            textBeforeCursor = "hello",
            punctuationRule = pairedPunctuationRule,
            isActive = true,
            forceActive = false,
            isSelectionValid = true,
            selectionStart = 5,
            supportsAutoSpace = false,
        ) shouldBe false
    }

    test("glide backspace escalates character delete to word delete for an active committed glide word") {
        EditorInputBehaviorPolicy.shouldEscalateGlideBackspaceToWordDelete(
            operationUnit = OperationUnit.CHARACTERS,
            isPhantomSpaceActive = true,
            isCurrentWordValid = true,
            immediateBackspaceDeletesWord = true,
        ) shouldBe true
    }

    test("glide backspace does not escalate when the preference is disabled") {
        EditorInputBehaviorPolicy.shouldEscalateGlideBackspaceToWordDelete(
            operationUnit = OperationUnit.CHARACTERS,
            isPhantomSpaceActive = true,
            isCurrentWordValid = true,
            immediateBackspaceDeletesWord = false,
        ) shouldBe false
    }

    test("glide backspace does not escalate without an active phantom-space word") {
        EditorInputBehaviorPolicy.shouldEscalateGlideBackspaceToWordDelete(
            operationUnit = OperationUnit.CHARACTERS,
            isPhantomSpaceActive = false,
            isCurrentWordValid = true,
            immediateBackspaceDeletesWord = true,
        ) shouldBe false
    }

    test("glide backspace does not re-escalate explicit word deletes") {
        EditorInputBehaviorPolicy.shouldEscalateGlideBackspaceToWordDelete(
            operationUnit = OperationUnit.WORDS,
            isPhantomSpaceActive = true,
            isCurrentWordValid = true,
            immediateBackspaceDeletesWord = true,
        ) shouldBe false
    }

    test("double-space period only accepts non-terminal text followed by a space") {
        EditorInputBehaviorPolicy.shouldConvertDoubleSpaceToPeriod("a ") shouldBe true
        EditorInputBehaviorPolicy.shouldConvertDoubleSpaceToPeriod(". ") shouldBe false
        EditorInputBehaviorPolicy.shouldConvertDoubleSpaceToPeriod("! ") shouldBe false
        EditorInputBehaviorPolicy.shouldConvertDoubleSpaceToPeriod("  ") shouldBe false
    }

    test("sentence capitalization arms after word-ending punctuation only") {
        EditorInputBehaviorPolicy.shouldAutoCapitalizeAfter(
            char = ".",
            textBeforeCursor = "hi",
            isAutoCapitalizationEnabled = true,
            isRawInputEditor = false,
            isNormalKeyVariation = true,
        ) shouldBe true

        EditorInputBehaviorPolicy.shouldAutoCapitalizeAfter(
            char = ".",
            textBeforeCursor = "3",
            isAutoCapitalizationEnabled = true,
            isRawInputEditor = false,
            isNormalKeyVariation = true,
        ) shouldBe false

        EditorInputBehaviorPolicy.shouldAutoCapitalizeAfter(
            char = ".",
            textBeforeCursor = "e.g",
            isAutoCapitalizationEnabled = true,
            isRawInputEditor = false,
            isNormalKeyVariation = true,
        ) shouldBe false
    }
})

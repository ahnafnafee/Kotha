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

package dev.patrickgold.florisboard.ime.nlp.latin

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SentenceCaseTest : FunSpec({
    val known = setOf("the", "this", "office", "will")
    fun case(prediction: String, before: String) = SentenceCase.apply(prediction, before) { it in known }

    test("learned sentence-start capitals go back to lowercase mid-sentence") {
        case("The", "we went to ") shouldBe "the"
        case("This", "i think ") shouldBe "this"
        case("The Office", "see you at ") shouldBe "the office"
    }

    test("names, acronyms and I keep their capitals") {
        case("Ahmed", "talk to ") shouldBe "Ahmed"
        case("GMU", "going to ") shouldBe "GMU"
        case("i", "and then ") shouldBe "I"
        case("i'm", "and ") shouldBe "I'm"
    }

    test("a sentence start is capitalized") {
        case("the", "") shouldBe "The"
        case("this", "Done. ") shouldBe "This"
        case("the office", "Really? ") shouldBe "The office"
    }
})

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

package dev.patrickgold.florisboard.ime.nlp

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe

class EmailSuggestionsTest : FunSpec({
    val known = listOf("me@work.org", "maria@gmail.com")

    test("empty field offers saved addresses") {
        EmailSuggestions.suggest("", known) shouldBe known
    }

    test("a typed prefix matches saved addresses, then completes common domains") {
        EmailSuggestions.suggest("ma", known) shouldBe listOf("maria@gmail.com", "ma@work.org", "ma@gmail.com")
    }

    test("after the at sign only matching domains are offered") {
        EmailSuggestions.suggest("bob@ho", known) shouldBe listOf("bob@hotmail.com")
        EmailSuggestions.suggest("bob@gmail.com", known) shouldBe emptyList()
    }

    test("a leading or second at sign gets no domain completions") {
        EmailSuggestions.suggest("@g", emptyList()) shouldBe emptyList()
        EmailSuggestions.suggest("a@b@g", emptyList()) shouldBe emptyList()
    }

    test("the best address takes the middle slot") {
        EmailSuggestions.forStrip(listOf("a", "b", "c")) shouldBe listOf("b", "a", "c")
        EmailSuggestions.forStrip(listOf("a")) shouldBe listOf("a")
    }

    test("the token is the last recipient in the field") {
        EmailSuggestions.token("a@x.com, bo") shouldBe "bo"
        EmailSuggestions.token("bo") shouldBe "bo"
    }

    test("the store keeps addresses newest first without duplicates") {
        val dir = tempdir()
        val store = EmailAddressStore(dir)
        store.learn("old@a.com")
        store.learn("New@B.com, old@a.com")
        store.list() shouldBe listOf("new@b.com", "old@a.com")
        EmailAddressStore(dir).list() shouldBe listOf("new@b.com", "old@a.com")
    }
})

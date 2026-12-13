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

package dev.patrickgold.florisboard.ime.dictionary

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.EOFException

class LearningSnapshotTest : FunSpec({
    fun table() = LearningTable(HashMap(), HashMap(), 10, 10)
    fun tables() = LearningTables(table(), table())
    fun store(data: LearningTables) = LearningStore(listOf("en-US")) { tag, action ->
        tag shouldBe "en-US"
        action(data)
    }

    test("round-trip both orders, rejected continuations and Unicode shortcuts without double counting") {
        val pairs = tables()
        val triples = tables()
        pairs.learned.merge("one", "two", 4, 500L)
        pairs.rejected.merge("one", "eight", 1, 456L)
        triples.learned.merge("one\u0000two", "three", 3, 789L)
        triples.rejected.merge("one\u0000two", "nine", 2, 790L)
        val words = listOf(UserDictionaryEntry(7, "হ্যালো world", 210, null, "hw"))
        val bytes = LearningSnapshot.encode(words, listOf(store(pairs), store(triples)))
        val dao = FakeUserDictionaryDao()
        val a = tables()
        val b = tables()
        val stores = listOf(store(a), store(b))
        suspend fun restore() = LearningSnapshot.decode(bytes, stores) { LearningSnapshot.mergeWords(dao, it) }
        restore() shouldBe 5
        restore() shouldBe 0
        dao.queryAll().single() shouldBe words.single().copy(id = 1)
        a.learned.counts shouldBe pairs.learned.counts
        a.rejected.times shouldBe pairs.rejected.times
        b.learned.times shouldBe triples.learned.times
        b.rejected.counts shouldBe triples.rejected.counts
        LearningSnapshot.encode(dao.queryAll(), stores).contentEquals(bytes) shouldBe true
    }

    test("unencrypted archive restores the model, word list and pending sightings together") {
        val archive = dev.patrickgold.florisboard.app.settings.advanced.LearningArchive
        val pairs = tables()
        pairs.learned.merge("sample", "pair", 5, 801L)
        val triples = tables()
        triples.learned.merge("sample\u0000pair", "end", 3, 945L)
        val words = listOf(UserDictionaryEntry(0, "testword", 190, "en-US", "tw"))
        val pending = listOf("en-US\tfirstword")
        val raw = LearningSnapshot.encode(words, listOf(store(pairs), store(triples)), pending)
        val file = archive.seal(raw, null)
        file.decodeToString().contains("testword") shouldBe true
        val target = listOf(store(tables()), store(tables()))
        val dao = FakeUserDictionaryDao()
        val sightings = mutableSetOf<String>()
        suspend fun restore() = LearningSnapshot.decode(archive.open(file, null), target,
            { entries -> entries.count { sightings.add(it) } }) { LearningSnapshot.mergeWords(dao, it) }
        restore() shouldBe 4
        restore() shouldBe 0
        LearningSnapshot.encode(dao.queryAll(), target, sightings.toList()).contentEquals(raw) shouldBe true
        file[file.lastIndex] = file.last().inc()
        shouldThrow<IllegalArgumentException> { restore() }
    }

    test("merge aliases and locale spellings without weakening local entries or replacing IDs") {
        val dao = FakeUserDictionaryDao()
        val local = UserDictionaryEntry(0, "hello", 190, "en_US", "hi")
        dao.insert(local)
        val remote = local.copy(locale = "en-US", freq = 100)
        val words = listOf(remote, remote.copy(shortcut = "hey"), remote.copy(shortcut = "hey", freq = 160))
        LearningSnapshot.mergeWords(dao, words) shouldBe 1
        LearningSnapshot.mergeWords(dao, words) shouldBe 0
        dao.queryAll() shouldBe listOf(local.copy(id = 1), local.copy(id = 2, shortcut = "hey", freq = 160))
        LearningSnapshot.mergeWords(dao, listOf(remote.copy(freq = 220))) shouldBe 1
        dao.queryAll().first() shouldBe local.copy(id = 1, freq = 220)
    }

    test("merge weight and timestamp independently without evicting a local continuation") {
        val table = LearningTable(HashMap(), HashMap(), 1, 1)
        table.merge("first", "second", 5, 200L) shouldBe true
        table.merge("first", "second", 3, 400L) shouldBe true
        table.merge("first", "second", 8, 100L) shouldBe true
        table.merge("first", "third", 100, 300L) shouldBe false
        table.merge("other", "second", 100, 300L) shouldBe false
        table.counts["first"] shouldBe mapOf("second" to 8)
        table.times["first"] shouldBe mapOf("second" to 400L)
    }

    test("later acceptance supersedes a rejection in either direction") {
        val old = tables()
        old.rejected.merge("first", "next", 1, 100L)
        val recent = tables()
        recent.learned.merge("first", "next", 1, 200L)
        val oldStores = listOf(store(old), store(tables()))
        val newStores = listOf(store(recent), store(tables()))
        val oldBytes = LearningSnapshot.encode(emptyList(), oldStores)
        val newBytes = LearningSnapshot.encode(emptyList(), newStores)
        LearningSnapshot.decode(oldBytes, newStores) { 0 } shouldBe 0
        LearningSnapshot.decode(newBytes, oldStores) { 0 } shouldBe 2
        old.rejected.counts.isEmpty() shouldBe true
        recent.rejected.counts.isEmpty() shouldBe true
    }

    test("reject malformed input before the first mutation") {
        val stores = listOf(store(tables()), store(tables()))
        val bytes = LearningSnapshot.encode(emptyList(), stores)
        val blocked = List(2) { LearningStore(emptyList()) { _, _ -> error("Unexpected mutation") } }
        suspend fun restore(data: ByteArray) = LearningSnapshot.decode(data, blocked) { error("Unexpected write") }
        shouldThrow<EOFException> { restore(bytes.copyOf(bytes.size - 1)) }
        shouldThrow<IllegalArgumentException> { restore(bytes + 0.toByte()) }
        shouldThrow<IllegalArgumentException> { restore(bytes.clone().apply { this[3] = 2 }) }
        shouldThrow<IllegalArgumentException> { restore(bytes.clone().apply { this[14] = '/'.code.toByte() }) }
        shouldThrow<IllegalArgumentException> { restore(ByteArray(LearningSnapshot.MAX_BYTES + 1)) }
    }
})

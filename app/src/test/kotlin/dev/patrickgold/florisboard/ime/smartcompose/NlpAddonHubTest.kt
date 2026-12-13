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

package dev.patrickgold.florisboard.ime.smartcompose

import dev.patrickgold.florisboard.ime.translate.InlineTranslator
import dev.patrickgold.florisboard.ime.translate.TranslationRouter
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking

private class HubSmartComposeProvider(
    private val response: SmartComposeResult,
) : SmartComposeProvider {
    var calls: Int = 0
        private set

    override fun predictNextTokens(
        context: SmartComposeContext,
        maxCandidates: Int,
    ): SmartComposeResult {
        calls++
        return response
    }

    override fun isReady(locale: String): Boolean = true
    override val activeModel: LiteRtModelDescriptor? = null
    override val supportedLocales: Set<String> = setOf("en")
}

class NlpAddonHubTest : FunSpec({

    fun context() = SmartComposeContext(
        precedingText = "hello ",
        composingPrefix = "",
        locale = "en",
    )

    fun hub(
        provider: SmartComposeProvider,
        isSmartComposeConsentGranted: () -> Boolean,
    ) = NlpAddonHub(
        smartCompose = SmartComposeRouter(
            provider = provider,
            isConsentGranted = isSmartComposeConsentGranted,
        ),
        translate = TranslationRouter(
            translator = InlineTranslator.Default,
            packManager = object : TranslationRouter.PackManagerView {
                override fun installedPairs() = emptyList<dev.patrickgold.florisboard.ime.translate.LanguagePairDescriptor>()
                override fun preferredTargetLocale(): String? = null
            },
            isConsentGranted = { true },
        ),
        isSmartComposeConsentGranted = isSmartComposeConsentGranted,
        clock = { 42L },
    )

    test("async production suggestion path records one audited result") {
        AddonInvocationAudit.resetForTest()
        val provider = HubSmartComposeProvider(
            SmartComposeResult.Suggestion(
                listOf(SmartComposeCandidate("world", 0.9f, 1)),
            ),
        )
        val hub = hub(provider, isSmartComposeConsentGranted = { true })

        val result = runBlocking {
            hub.predictAsync(context(), inputType = 0x01, imeOptions = 0, maxCandidates = 1)
        }

        (result is SmartComposeResult.Suggestion) shouldBe true
        provider.calls shouldBe 1
        val record = AddonInvocationAudit.snapshot().single()
        record.surface shouldBe AddonInvocationAudit.Surface.SMART_COMPOSE
        record.outcome shouldBe AddonInvocationAudit.Outcome.ACCEPTED
        record.timestampMillis shouldBe 42L
    }

    test("consent denial suppresses the provider and still records the denial") {
        AddonInvocationAudit.resetForTest()
        val provider = HubSmartComposeProvider(SmartComposeResult.NoSuggestion)
        val hub = hub(provider, isSmartComposeConsentGranted = { false })

        hub.predict(context(), inputType = 0x01, imeOptions = 0)

        provider.calls shouldBe 0
        val record = AddonInvocationAudit.snapshot().single()
        record.outcome shouldBe AddonInvocationAudit.Outcome.SUPPRESSED
        record.reason shouldBe "consent required"
    }
})

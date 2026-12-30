package io.nekohasekai.sagernet.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePromptPolicyTest {

    @Test
    fun dailyCheckCadenceHonorsFirstRunIntervalAndClockRollback() {
        val day = UpdatePromptPolicy.DAILY_CHECK_INTERVAL_MS
        assertTrue(UpdatePromptPolicy.shouldRunDailyCheck(lastCheckAtMs = 0L, nowMs = 1_000L))
        assertFalse(UpdatePromptPolicy.shouldRunDailyCheck(lastCheckAtMs = 10_000L, nowMs = 10_000L + day - 1L))
        assertTrue(UpdatePromptPolicy.shouldRunDailyCheck(lastCheckAtMs = 10_000L, nowMs = 10_000L + day))
        assertTrue(UpdatePromptPolicy.shouldRunDailyCheck(lastCheckAtMs = 50_000L, nowMs = 10_000L))
    }

    @Test
    fun sessionPromptShowsOncePerVersion() {
        assertTrue(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                offerVersionCode = 126999L,
                offerVersionName = "1.2.6",
                offerReleaseTag = "v1.2.6",
                skippedVersionCode = 0L,
                skippedTag = "",
                promptedSessionKey = null,
            )
        )
        val key = UpdatePromptPolicy.versionKey(126999L, "1.2.6", "v1.2.6")
        assertFalse(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                offerVersionCode = 126999L,
                offerVersionName = "1.2.6",
                offerReleaseTag = "v1.2.6",
                skippedVersionCode = 0L,
                skippedTag = "",
                promptedSessionKey = key,
            )
        )
    }

    @Test
    fun dontShowAgainAppliesStrictlyToSkippedVersionAndRePromptsForNewerReleases() {
        // User skipped v1.2.6 (126999)
        assertFalse(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                offerVersionCode = 126999L,
                offerVersionName = "1.2.6",
                offerReleaseTag = "v1.2.6",
                skippedVersionCode = 126999L,
                skippedTag = "1.2.6",
                promptedSessionKey = null,
            )
        )

        // New release v1.2.7 (127999) MUST prompt again
        assertTrue(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                offerVersionCode = 127999L,
                offerVersionName = "1.2.7",
                offerReleaseTag = "v1.2.7",
                skippedVersionCode = 126999L,
                skippedTag = "1.2.6",
                promptedSessionKey = null,
            )
        )

        // User skips v1.2.7 -> v1.2.7 suppressed, v1.2.8 prompts again
        assertFalse(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                offerVersionCode = 127999L,
                offerVersionName = "1.2.7",
                offerReleaseTag = "v1.2.7",
                skippedVersionCode = 127999L,
                skippedTag = "1.2.7",
                promptedSessionKey = null,
            )
        )
        assertTrue(
            UpdatePromptPolicy.shouldShowStartupPrompt(
                offerVersionCode = 128999L,
                offerVersionName = "1.2.8",
                offerReleaseTag = "v1.2.8",
                skippedVersionCode = 127999L,
                skippedTag = "1.2.7",
                promptedSessionKey = null,
            )
        )
    }

    @Test
    fun tagBasedSkipFallbackSuppressesOnlyMatchingRelease() {
        assertTrue(
            UpdatePromptPolicy.isVersionSkipped(
                offerVersionCode = 0L,
                offerVersionName = "1.2.6",
                offerReleaseTag = "v1.2.6",
                skippedVersionCode = 0L,
                skippedTag = "v1.2.6",
            )
        )
        assertFalse(
            UpdatePromptPolicy.isVersionSkipped(
                offerVersionCode = 0L,
                offerVersionName = "1.2.7",
                offerReleaseTag = "v1.2.7",
                skippedVersionCode = 0L,
                skippedTag = "1.2.6",
            )
        )
    }
}

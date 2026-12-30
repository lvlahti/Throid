package io.nekohasekai.sagernet.update

import java.util.concurrent.TimeUnit

/** Pure daily update-check cadence and per-version "Don't show again" policy (JVM-testable). */
internal object UpdatePromptPolicy {
    val DAILY_CHECK_INTERVAL_MS: Long = TimeUnit.DAYS.toMillis(1)

    fun shouldRunDailyCheck(
        lastCheckAtMs: Long,
        nowMs: Long,
        intervalMs: Long = DAILY_CHECK_INTERVAL_MS,
    ): Boolean {
        if (lastCheckAtMs <= 0L) return true
        if (nowMs < lastCheckAtMs) return true
        return (nowMs - lastCheckAtMs) >= intervalMs
    }

    fun normalizeTag(versionName: String, releaseTag: String = ""): String {
        val raw = versionName.trim().ifEmpty { releaseTag.trim() }
        return raw.removePrefix("v").removePrefix("V").trim()
    }

    fun versionKey(versionCode: Long, versionName: String, releaseTag: String = ""): String =
        if (versionCode > 0L) "code:$versionCode" else "tag:${normalizeTag(versionName, releaseTag)}"

    fun isVersionSkipped(
        offerVersionCode: Long,
        offerVersionName: String,
        offerReleaseTag: String,
        skippedVersionCode: Long,
        skippedTag: String,
    ): Boolean {
        if (offerVersionCode > 0L && skippedVersionCode > 0L) {
            return offerVersionCode == skippedVersionCode
        }
        val normalizedSkipped = normalizeTag(skippedTag)
        if (normalizedSkipped.isEmpty()) return false
        val normalizedOfferName = normalizeTag(offerVersionName)
        val normalizedOfferTag = normalizeTag(offerReleaseTag)
        return (normalizedOfferName.isNotEmpty() && normalizedOfferName == normalizedSkipped) ||
            (normalizedOfferTag.isNotEmpty() && normalizedOfferTag == normalizedSkipped)
    }

    fun shouldShowStartupPrompt(
        offerVersionCode: Long,
        offerVersionName: String,
        offerReleaseTag: String,
        skippedVersionCode: Long,
        skippedTag: String,
        promptedSessionKey: String?,
    ): Boolean {
        if (isVersionSkipped(offerVersionCode, offerVersionName, offerReleaseTag, skippedVersionCode, skippedTag)) {
            return false
        }
        return promptedSessionKey != versionKey(offerVersionCode, offerVersionName, offerReleaseTag)
    }
}

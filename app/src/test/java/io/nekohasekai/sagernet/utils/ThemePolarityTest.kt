package io.nekohasekai.sagernet.utils

import io.nekohasekai.sagernet.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePolarityTest {

    @Test
    fun fixedDarkAndLightThroneThemesHaveExpectedPolarity() {
        assertTrue(Theme.isFixedDarkTheme(Theme.THRONE_QDARK))
        assertTrue(Theme.isFixedDarkTheme(Theme.THRONE_BLACKSOFT))
        assertFalse(Theme.isFixedDarkTheme(Theme.THRONE_FLATGRAY))
        assertFalse(Theme.isFixedDarkTheme(Theme.THRONE_LIGHTBLUE))
        assertFalse(Theme.isFixedDarkTheme(Theme.THRONE_SOFTPINK))

        assertTrue(Theme.isFixedLightTheme(Theme.THRONE_FLATGRAY))
        assertTrue(Theme.isFixedLightTheme(Theme.THRONE_LIGHTBLUE))
        assertTrue(Theme.isFixedLightTheme(Theme.THRONE_SOFTPINK))
        assertFalse(Theme.isFixedLightTheme(Theme.THRONE_QDARK))
        assertFalse(Theme.isFixedLightTheme(Theme.THRONE_BLACKSOFT))

        for (standard in listOf(Theme.MONET, Theme.RED, Theme.BLUE, Theme.BLACK, Theme.VERDANT_MINT)) {
            assertFalse("Theme $standard must not be fixed dark", Theme.isFixedDarkTheme(standard))
            assertFalse("Theme $standard must not be fixed light", Theme.isFixedLightTheme(standard))
        }
    }

    @Test
    fun throneThemesMapToDedicatedActivityAndDialogStyles() {
        assertEquals(R.style.Theme_SagerNet_ThroneQDark, Theme.getTheme(Theme.THRONE_QDARK))
        assertEquals(R.style.Theme_SagerNet_ThroneBlackSoft, Theme.getTheme(Theme.THRONE_BLACKSOFT))
        assertEquals(R.style.Theme_SagerNet_ThroneFlatGray, Theme.getTheme(Theme.THRONE_FLATGRAY))
        assertEquals(R.style.Theme_SagerNet_ThroneLightBlue, Theme.getTheme(Theme.THRONE_LIGHTBLUE))
        assertEquals(R.style.Theme_SagerNet_ThroneSoftPink, Theme.getTheme(Theme.THRONE_SOFTPINK))

        assertEquals(R.style.Theme_SagerNet_Dialog_ThroneQDark, Theme.getDialogTheme(Theme.THRONE_QDARK))
        assertEquals(R.style.Theme_SagerNet_Dialog_ThroneBlackSoft, Theme.getDialogTheme(Theme.THRONE_BLACKSOFT))
        assertEquals(R.style.Theme_SagerNet_Dialog_ThroneFlatGray, Theme.getDialogTheme(Theme.THRONE_FLATGRAY))
        assertEquals(R.style.Theme_SagerNet_Dialog_ThroneLightBlue, Theme.getDialogTheme(Theme.THRONE_LIGHTBLUE))
        assertEquals(R.style.Theme_SagerNet_Dialog_ThroneSoftPink, Theme.getDialogTheme(Theme.THRONE_SOFTPINK))
    }

    @Test
    fun nightModeAndAmoledRulesRespectFixedPolarityThemes() {
        // Fixed-dark Throne themes disable Night Mode switch but support AMOLED even during daytime.
        for (dark in listOf(Theme.THRONE_QDARK, Theme.THRONE_BLACKSOFT)) {
            assertFalse(Theme.supportsNightMode(dark, monet = false))
            assertTrue(Theme.supportsAmoledOverlay(dark, monet = false))
            assertTrue(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = dark, monet = false, nightMode = false))
            assertTrue(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = dark, monet = false, nightMode = true))
            assertFalse(Theme.shouldApplyAmoledOverlay(amoledEnabled = false, theme = dark, monet = false, nightMode = true))
        }

        // Fixed-light Throne themes disable both Night Mode and AMOLED regardless of system night mode.
        for (light in listOf(Theme.THRONE_FLATGRAY, Theme.THRONE_LIGHTBLUE, Theme.THRONE_SOFTPINK)) {
            assertFalse(Theme.supportsNightMode(light, monet = false))
            assertFalse(Theme.supportsAmoledOverlay(light, monet = false))
            assertFalse(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = light, monet = false, nightMode = true))
            assertFalse(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = light, monet = false, nightMode = false))
        }

        // Adaptive & Monet themes follow nightMode.
        assertTrue(Theme.supportsNightMode(Theme.BLUE, monet = false))
        assertTrue(Theme.supportsAmoledOverlay(Theme.BLUE, monet = false))
        assertFalse(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = Theme.BLUE, monet = false, nightMode = false))
        assertTrue(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = Theme.BLUE, monet = false, nightMode = true))
        assertTrue(Theme.supportsNightMode(Theme.THRONE_FLATGRAY, monet = true))
        assertTrue(Theme.supportsAmoledOverlay(Theme.THRONE_FLATGRAY, monet = true))
        assertTrue(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = Theme.THRONE_FLATGRAY, monet = true, nightMode = true))
        assertFalse(Theme.shouldApplyAmoledOverlay(amoledEnabled = true, theme = Theme.THRONE_FLATGRAY, monet = true, nightMode = false))
    }
}

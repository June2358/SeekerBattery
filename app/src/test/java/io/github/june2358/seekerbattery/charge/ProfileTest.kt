package io.github.june2358.seekerbattery.charge

import org.junit.Assert.*
import org.junit.Test

class ProfileTest {
    @Test fun restartNeverOverlapsThePreviousStop() {
        assertEquals(4, Profile.maxGap(Profile.defaults))
        assertEquals(1, Profile.maxGap(listOf(20, 22, 70, 100)))
        assertEquals(2, Profile.maxGap(listOf(20, 60, 63, 100)))
        assertEquals(10, Profile.maxGap(listOf(20, 45, 80, 100)))
        for (invalid in listOf(
            listOf(20, 80, 90), listOf(19, 40, 60, 80), listOf(20, 40, 60, 101),
            listOf(20, 20, 60, 80), listOf(20, 60, 40, 80), listOf(20, 40, 41, 90),
        )) assertEquals(0, Profile.maxGap(invalid))
        for (gap in listOf(0, 5)) assertThrows(IllegalArgumentException::class.java) {
            Profile().configure(Profile.defaults, gap)
        }
    }

    @Test fun editingPreservesTheSlotAndBasicUsesItsOwnThresholds() {
        val profile = Profile().select(false, 90).configure(listOf(45, 60, 75, 90), 7)
        assertEquals(75, profile.cap)
        assertEquals(7, profile.restart)
        val basic = profile.select(true, 75)
        assertEquals(100, basic.cap)
        assertEquals(5, basic.restart)
        assertEquals(profile, basic.select(false, basic.selected))
    }

    @Test fun legacySettingsKeepTheirSelectedPercentageUntilConfirmed() {
        val wide = Profile.fromSaved(false, Profile.defaults, 85, 7)
        assertEquals(4, wide.gap)
        assertTrue(wide.select(true, 85).adjusted)
        assertFalse(wide.configure(wide.stops, wide.gap).adjusted)
        for (first in 20..97) {
            val saved = List(4) { first + it }
            for (selected in saved) {
                val profile = Profile.fromSaved(false, saved, selected, 3)
                assertEquals(selected, profile.cap)
                assertEquals(1, profile.gap)
                assertTrue(profile.adjusted)
                assertTrue(Profile.maxGap(profile.stops) >= profile.gap)
                assertFalse(profile.select(false, profile.stops.first { it != selected }).adjusted)
            }
        }
    }

    @Test fun corruptPreferencesFallBackToUsableLimits() {
        val profile = Profile.fromSaved(false, listOf(95, 90, 85, 80), 101, -1)
        assertEquals(Profile().copy(adjusted = true), profile)
    }
}

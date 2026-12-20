package io.github.june2358.seekerbattery.ui

import io.github.june2358.seekerbattery.charge.*
import org.junit.Assert.*
import org.junit.Test

class HomeStateTest {
    private val sample = BatterySample(plug = 1, status = 4, percent = 80, mv = 4080, temp = 265)
    private val state = HomeState(
        Profile(), enabled = true, allowed = true, supported = true, manual = false,
        phase = Policy.Status.STABLE, key = 1, error = "", battery = sample, ua = 0,
    )

    @Test fun bypassRequiresLiveEvidence() {
        for (ua in listOf(-10000, 0, 10000)) assertTrue(state.copy(ua = ua).bypass)
        for (ua in listOf(UNKNOWN_CURRENT, -10001, 10001)) {
            val uncertain = state.copy(ua = ua)
            assertFalse(uncertain.bypass)
            assertEquals("충전 상태 확인 중", uncertain.title)
        }
        assertFalse(state.copy(key = 0).bypass)
        assertFalse(state.copy(battery = sample.copy(plug = 0)).bypass)
        assertFalse(state.copy(battery = sample.copy(status = 2)).bypass)
        assertFalse(state.copy(phase = null).bypass)
    }

    @Test fun manualStopDoesNotEnableAutomaticProtection() {
        val manual = state.copy(enabled = false, manual = true)
        assertTrue(manual.on)
        assertFalse(manual.needsFix)
        assertTrue(manual.prompt.contains("이번 연결"))
        val stale = manual.copy(manual = false, phase = null)
        assertTrue(stale.warning)
        assertTrue(stale.needsFix)
        assertFalse(stale.copy(key = 0).needsFix)
    }

    @Test fun permissionAndRecoveryTakePriority() {
        val failure = state.copy(phase = Policy.Status.FALLBACK, error = "복구 실패")
        assertTrue(failure.needsFix)
        assertEquals("복구 실패", failure.prompt)
        assertTrue(failure.copy(allowed = false).prompt.contains("권한"))
        assertFalse(failure.copy(allowed = false).needsFix)
    }

    @Test fun measurementsPreserveSignAndUnknownValues() {
        assertEquals("0.00 W", state.copy(ua = -1).watts)
        assertEquals("-4.08 W", state.copy(ua = -1000000).watts)
        assertEquals("—", state.copy(ua = UNKNOWN_CURRENT).watts)
        assertEquals("—", state.copy(battery = sample.copy(mv = 0)).volts)
        assertEquals("—", state.copy(battery = sample.copy(percent = -1)).temperature)
        assertEquals("26.5 °C", state.temperature)
        assertEquals("—", state.copy(battery = sample.copy(temp = null)).temperature)
    }
}

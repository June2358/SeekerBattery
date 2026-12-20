package io.github.june2358.seekerbattery.charge

import android.os.BatteryManager.*
import org.junit.Assert.*
import org.junit.Test

class PolicyTest {
    private val policy = Policy()
    private val charging = BatterySample(1, BATTERY_STATUS_CHARGING, 87)
    private val stopped = charging.copy(status = BATTERY_STATUS_NOT_CHARGING)

    private fun tick(
        time: Long,
        battery: BatterySample = charging,
        cap: Int = 85,
        gap: Int = 2,
        ua: Int = if (battery.status == BATTERY_STATUS_CHARGING) 1_500_000 else 0,
        key: Int = if (policy.holding) 1 else 0,
    ) = policy.tick(time, battery, ua, cap, key, gap)

    @Test fun changingLimitsKeepsTheOriginalSafetyDeadline() {
        assertEquals(0, tick(0, cap = 100))
        assertEquals(0, tick(4, cap = 85))
        assertEquals(1, policy.nextCheck(4, 87))
        assertEquals(1, tick(5))
        assertEquals(1, tick(6, stopped, cap = 80))
        assertEquals(9, policy.nextCheck(6, 87))
        assertFalse(policy.needsWakeLock(6, 87))
    }

    @Test fun aDirectEditTakesPriorityOverTheRestartGap() {
        tick(0, cap = 100)
        assertEquals(1, tick(30, cap = 85))
        assertEquals(0, tick(31, stopped, cap = 90, gap = 4))
        assertEquals(1, tick(36, charging.copy(percent = 90), cap = 90, gap = 4))
        assertEquals(1, tick(37, stopped, cap = 90, gap = 4))
        assertEquals(0, tick(38, stopped.copy(percent = 86), cap = 90, gap = 4))
    }

    @Test fun resumeExactlyAtTheConfiguredThreshold() {
        for ((cap, gap) in listOf(20 to 1, 80 to 2, 95 to 10, 100 to 5)) {
            val source = if (cap == 100) BATTERY_STATUS_FULL else BATTERY_STATUS_CHARGING
            val battery = charging.copy(status = source, percent = cap)
            policy.reset(0, 1, cap)
            assertEquals(1, tick(5, battery, cap, gap))
            assertEquals(1, tick(8, stopped.copy(percent = cap - gap + 1), cap, gap))
            assertEquals(0, tick(9, stopped.copy(percent = cap - gap), cap, gap))
        }
    }

    @Test fun reconnectAndStaleSettingsRequireFreshEvidence() {
        tick(0)
        assertEquals(1, tick(5))
        val usb = charging.copy(plug = 2)
        assertEquals(0, tick(40, usb))
        assertEquals(0, tick(44, usb))
        assertEquals(0, tick(45, usb, key = 1))
        assertEquals(0, tick(49, usb))
        for (ua in listOf(UNKNOWN_CURRENT, -300_000, 0, 10_000))
            assertEquals(0, tick(50, usb, ua = ua))
        assertEquals(1, tick(51, usb))
        assertEquals(0, tick(52, usb.copy(percent = -1)))
    }

    @Test fun sustainedDischargeRetriesTwiceThenAllowsUntilReconnect() {
        tick(0)
        repeat(3) { attempt ->
            val time = 5L + 35L * attempt
            assertEquals(1, tick(time))
            assertEquals(1, tick(time + 10, stopped, ua = -310_000))
            assertEquals(5, policy.nextCheck(time + 10, 87))
            assertTrue(policy.needsWakeLock(time + 10, 87))
            assertEquals(1, tick(time + 20, stopped, cap = 80, ua = -310_000))
            assertEquals(0, tick(time + 30, stopped, cap = 80, ua = -310_000))
        }
        assertEquals(Policy.Status.FALLBACK, policy.status)
        assertEquals(0, tick(120, cap = 80))
        assertEquals(0, policy.nextCheck(120, 87))
        assertEquals(0, tick(121, BatterySample(), cap = 80))
        assertEquals(0, tick(122))
        assertEquals(1, tick(127))
    }

    @Test fun idleAndBelowLimitNeedNoTimerOrCurrentRead() {
        for (battery in listOf(BatterySample(), charging.copy(percent = 75))) {
            val level = battery.percent
            assertEquals(0, tick(0, battery))
            assertFalse(policy.needsCurrent(level, 85))
            assertEquals(0, policy.nextCheck(0, level))
            assertFalse(policy.needsWakeLock(0, level))
        }
        assertTrue(policy.needsCurrent(85, 85))
        assertEquals(1, tick(5))
        assertEquals(1, tick(15, stopped, ua = -310_000))
        assertEquals(1, tick(16, stopped))
        assertEquals(180, policy.nextCheck(16, 87))
        assertFalse(policy.needsWakeLock(16, 87))
    }

    @Test fun manualPauseEndsOnUnplugOrPowerSourceChange() {
        val low = charging.copy(percent = 1)
        assertEquals(Session.MANUAL, Session.MANUAL.onBattery(false, -1, low))
        assertEquals(0, tick(0, low, cap = 0))
        assertEquals(1, tick(5, low, cap = 0))
        assertEquals(Session.STOPPED, Session.MANUAL.onBattery(false, 1, BatterySample()))
        assertEquals(Session.WAITING, Session.MANUAL.onBattery(true, 1, BatterySample()))
        assertEquals(Session.AUTO, Session.MANUAL.onBattery(true, 1, low.copy(plug = 2)))
        assertEquals(Session.STOPPED, Session.MANUAL.onBattery(false, 1, low.copy(percent = -1)))
    }
}

package io.github.june2358.seekerbattery.charge

import org.junit.Assert.*
import org.junit.Test

class ChargeDeviceTest {
    private class Setting(
        var value: String?,
        val writable: Boolean = true,
        val accepted: Boolean = true,
    ) : ChargeSetting {
        var deleted = false
        var reads = 0
        override fun read(): String? {
            reads++
            return value
        }
        override fun allow(): Boolean {
            if (writable && accepted) value = "0"
            return accepted
        }
        override fun remove() {
            assertEquals("0", value)
            deleted = true
            if (writable) value = null
        }
    }

    @Test fun allowWritesZeroAndRestoreDeletesOnlyAfterZero() {
        val empty = Setting(null)
        assertTrue(empty.restore(false))
        assertEquals("0", empty.value)
        val held = Setting("1")
        assertTrue(held.restore(true))
        assertNull(held.value)
        val allowed = Setting("0", accepted = false)
        assertTrue(allowed.restore(false))
        assertEquals(1, allowed.reads)
        assertTrue(allowed.restore(true))
    }

    @Test fun aFailedWritePreventsDeletionAndABlockedDeleteIsReported() {
        for (held in listOf(Setting("1", writable = false), Setting("1", accepted = false))) {
            assertFalse(held.restore(true))
            assertFalse(held.deleted)
        }
        val allowed = Setting("0", writable = false)
        assertFalse(allowed.restore(true))
        assertEquals("0", allowed.value)
    }

    @Test fun onlyPowerLevelAndStatusTriggerProtectionChecks() {
        val sample = BatterySample(1, 2, 0)
        assertTrue(sample.canPause)
        assertFalse(sample.copy(plug = 0).canPause)
        assertFalse(sample.copy(percent = -1).canPause)
        assertFalse(sample.copy(percent = 101).canPause)
        assertFalse(sample.chargeChanged(sample.copy(mv = 4000, temp = 230)))
        assertTrue(sample.chargeChanged(sample.copy(status = 4)))
        assertTrue(sample.chargeChanged(sample.copy(percent = 1)))
        assertTrue(sample.chargeChanged(sample.copy(plug = 0)))
        assertEquals(75, batteryPercent(150, 200))
        assertEquals(-1, batteryPercent(8, 0))
    }
}

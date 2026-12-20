package io.github.june2358.seekerbattery.adbsetup

import org.junit.Assert.*
import org.junit.Test

class PortsTest {
    @Test fun pairingNeedsDistinctValidPortsAndSixAsciiDigits() {
        val code = "0".repeat(6)
        val valid = Ports(1, 65535)
        assertTrue(valid.accepts(code))
        for (ports in listOf(Ports(0, 1), Ports(1, 1), Ports(1, 65536)))
            assertFalse(ports.accepts(code))
        for (input in listOf(code.drop(1), code + "0", code.drop(1) + "a", "０".repeat(6)))
            assertFalse(valid.accepts(input))
    }
}

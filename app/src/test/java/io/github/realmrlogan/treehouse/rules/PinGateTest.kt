package io.github.realmrlogan.treehouse.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinGateTest {
    private class FakeStore : PinGate.Store {
        override var hash: String? = null
        override var wrongTries = 0
        override var lastWrongTry = 0L
        override var lastWrongBoot = 0
    }

    private class FakeClock : PinGate.Clock {
        override var sinceBoot = 1_000_000L
        override var bootCount = 7
    }

    private val store = FakeStore()
    private val clock = FakeClock()
    private val gate = PinGate(store, clock)

    private fun wrong(times: Int) = repeat(times) {
        clock.sinceBoot += gate.waitLeft()
        assertFalse(gate.tryPin("0000"))
    }

    @Test
    fun `only the right PIN opens`() {
        assertFalse(gate.hasPin)
        assertFalse(gate.tryPin("1234"))
        gate.setPin("1234")
        assertFalse(gate.tryPin("1235"))
        assertTrue(gate.tryPin("1234"))
    }

    @Test
    fun `the PIN is not stored`() {
        gate.setPin("73519")
        assertFalse(store.hash!!.contains("73519"))
        assertNotEquals(PinHash.create("73519"), store.hash)
    }

    @Test
    fun `four wrong tries are free and the fifth waits`() {
        gate.setPin("1234")
        wrong(4)
        assertEquals(0, gate.waitLeft())
        wrong(1)
        assertEquals(30_000, gate.waitLeft())
    }

    @Test
    fun `the right PIN is refused during the wait and does not lengthen it`() {
        gate.setPin("1234")
        wrong(5)
        clock.sinceBoot += 29_999
        assertFalse(gate.tryPin("1234"))
        assertEquals(1, gate.waitLeft())
        clock.sinceBoot += 1
        assertTrue(gate.tryPin("1234"))
        assertEquals(0, store.wrongTries)
    }

    @Test
    fun `waits double up to 15 minutes`() {
        val waits = (4..12).map { PinGate.waitAfter(it) / 1000 }
        assertEquals(listOf<Long>(0, 30, 60, 120, 240, 480, 900, 900, 900), waits)
        assertEquals(900_000, PinGate.waitAfter(Int.MAX_VALUE))
    }

    @Test
    fun `a reboot starts the wait again`() {
        gate.setPin("1234")
        wrong(5)
        clock.bootCount += 1
        clock.sinceBoot = 20_000
        assertEquals(10_000, gate.waitLeft())
        assertFalse(gate.tryPin("1234"))
        clock.sinceBoot = 30_000
        assertTrue(gate.tryPin("1234"))
    }

    @Test
    fun `a wrong try counts even if the check never finishes`() {
        gate.setPin("1234")
        store.hash = "broken"
        runCatching { gate.tryPin("1234") }
        assertEquals(1, store.wrongTries)
    }

    @Test
    fun `clearing forgets the PIN and the wait`() {
        gate.setPin("1234")
        wrong(5)
        gate.clear()
        assertFalse(gate.hasPin)
        assertEquals(0, gate.waitLeft())
    }

    @Test
    fun `a PIN has 4 to 8 digits`() {
        assertEquals(listOf("1234", "12345678"), listOf("123", "1234", "12345678", "123456789", "12a4", "").filter(PinGate::isValid))
    }
}

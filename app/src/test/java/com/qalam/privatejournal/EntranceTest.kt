package com.qalam.privatejournal

import org.junit.Assert.*
import org.junit.Test

class EntranceTest {
    @Test fun requiresEightTapsAndPreventsDuplicateNavigation() {
        var clock = 0L
        val entrance = Entrance { clock }
        repeat(7) { clock += 100; assertFalse(entrance.tap()) }
        assertTrue(entrance.tap())
        assertFalse(entrance.tap())
    }
    @Test fun expiredSequenceStartsOver() {
        var clock = 0L
        val entrance = Entrance { clock }
        repeat(7) { assertFalse(entrance.tap()) }
        clock = 10_001L
        assertFalse(entrance.tap())
        repeat(6) { assertFalse(entrance.tap()) }
        assertTrue(entrance.tap())
    }
    @Test fun resetDiscardsPendingAndTriggeredSequences() {
        val entrance = Entrance { 123L }
        repeat(7) { assertFalse(entrance.tap()) }
        entrance.reset()
        repeat(7) { assertFalse(entrance.tap()) }
        assertTrue(entrance.tap())
        entrance.reset()
        assertFalse(entrance.tap())
    }
}

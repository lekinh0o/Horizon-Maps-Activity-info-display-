package com.headunit.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one effective turn-card colour: picked colours, and signs falling back to green. */
class RoadPillColourTest {
    @Test fun pickedColours() {
        assertEquals(0xFF2F6BF6.toInt(), turnCardColourInt("blue", "BR", false))
        assertEquals(0xFF0A0A0A.toInt(), turnCardColourInt("black", "BR", false))
        assertEquals(0xFF462870.toInt(), turnCardColourInt("purple", "BR", true))
    }

    @Test fun signsWithoutOwnColourFallBackToGreen() {
        // Brazil has no sign colour of its own in the table: the Classic panel's green
        assertEquals(0xFF127A6C.toInt(), turnCardColourInt("signs", "BR", false))
        assertEquals(0xFF127A6C.toInt(), turnCardColourInt("signs", null, null))
        assertEquals(0xFF127A6C.toInt(), turnCardColourInt("green", "BR", false))
    }
}

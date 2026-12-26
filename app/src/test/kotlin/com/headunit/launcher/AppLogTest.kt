package com.headunit.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The diagnostics log is shared as a file: redaction is the lock. */
class AppLogTest {
    @Test fun keysAndTokensAreRemoved() {
        val out = AppLog.redact(
            "map failed https://api.tomtom.com/map?key=abc123secret&z=1 " +
                "token pk.eyJ1IjoiZXhhbXBsZSIsImEiOiJjbCJ9.signature " +
                "AIzaSyExampleExampleExampleExample12")
        assertFalse(out.contains("abc123secret"))
        assertFalse(out.contains("pk.eyJ"))
        assertFalse(out.contains("AIzaSy"))
        assertTrue(out.contains("[redacted]"))
    }

    @Test fun placesAndCoordinatesAreRemoved() {
        val out = AppLog.redact(
            "at -19.969353, -44.201064 lat=-19.969353 plus 2QJX+7H3 " +
                "see https://www.google.com/maps/place/Somewhere")
        assertFalse(out.contains("-19.969353"))
        assertFalse(out.contains("-44.201064"))
        assertFalse(out.contains("2QJX+7H3"))
        assertFalse(out.contains("Somewhere"))
    }

    @Test fun plainEventsSurvive() {
        val out = AppLog.redact("capture turned on, profile balanced, 29 fps")
        assertTrue(out.contains("capture turned on"))
        assertTrue(out.contains("29 fps"))
    }

    @Test fun ringKeepsTheNewestLines() {
        val text = (1..100).joinToString("\n") { "line $it" } + "\n"
        val kept = AppLog.trimText(text, 120)
        assertTrue(kept.toByteArray(Charsets.UTF_8).size <= 120)
        assertTrue(kept.contains("line 100"))
        assertFalse(kept.contains("line 1\n"))
    }
}

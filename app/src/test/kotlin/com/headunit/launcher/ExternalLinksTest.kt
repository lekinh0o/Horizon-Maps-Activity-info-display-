package com.headunit.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Navigation links from Gemini / Google Assistant: "navigate to …" replaces the destination, "add a stop at …" doesn't. */
class ExternalLinksTest {
    @Test fun plainNavigationIsNotAStop() {
        val t = ExternalLinks.parse("geo:0,0?q=Googleplex")
        assertNotNull(t)
        assertFalse(t!!.addStop)
        assertEquals("Googleplex", t.query)
        assertFalse(ExternalLinks.parse("geo:0,0?q=coffee+shop&mode=w&intent=navigation")!!.addStop)
    }

    @Test fun addAStopByName() {
        // (the coordinates before the ? are where the car is, not the stop: the stop is what q names)
        val t = ExternalLinks.parse("geo:47.61594547836694,-122.20373173098756?q=575+Bellevue+Square,+Bellevue,+WA+98004&intent=add_a_stop")
        assertNotNull(t)
        assertTrue(t!!.addStop)
        assertNull(t.pos)
        assertEquals("575 Bellevue Square, Bellevue, WA 98004", t.query)
    }

    @Test fun customActionSearchByName() {
        val t = ExternalLinks.parse("geo.action:0,0?q=Drogaria+Araujo")
        assertNotNull(t)
        assertFalse(t!!.addStop)
        assertNull(t.pos)
        assertEquals("Drogaria Araujo", t.query)
    }

    @Test fun googleNavigationByName() {
        val t = ExternalLinks.parse("google.navigation:q=Drogaria+Araujo&mode=d")
        assertNotNull(t); assertEquals("Drogaria Araujo", t!!.query)
    }

    @Test fun googleNavigationByCoordinates() {
        val t = ExternalLinks.parse("google.navigation:q=-19.9167,-43.9345")
        assertNotNull(t); assertEquals(-19.9167, t!!.pos!!.lat, 1e-6)
    }

    @Test fun mapsWebSearchQuery() {
        val t = ExternalLinks.parse("https://www.google.com/maps/search/?api=1&query=Drogaria+Araujo")
        assertNotNull(t); assertEquals("Drogaria Araujo", t!!.query)
    }

    @Test fun geoActionWithoutPlaceIsNotDestination() {
        assertNull(ExternalLinks.parse("geo.action:?act=mute"))
        assertNull(ExternalLinks.parse("geo.action:?act=select_search_result&id=0"))
    }

    @Test fun addAStopByCoordinates() {
        val t = ExternalLinks.parse("geo:0,0?q=51.5007,-0.1246(Big+Ben)&intent=add_a_stop")
        assertNotNull(t)
        assertTrue(t!!.addStop)
        assertEquals(51.5007, t.pos!!.lat, 1e-6)
        assertEquals("Big Ben", t.name)
    }
}

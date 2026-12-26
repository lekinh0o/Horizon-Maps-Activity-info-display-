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

    @Test fun addAStopByCoordinates() {
        val t = ExternalLinks.parse("geo:0,0?q=51.5007,-0.1246(Big+Ben)&intent=add_a_stop")
        assertNotNull(t)
        assertTrue(t!!.addStop)
        assertEquals(51.5007, t.pos!!.lat, 1e-6)
        assertEquals("Big Ben", t.name)
    }

    // ---- Google Maps links (Alex, 2026-12-25: a point shared from Betim) ----

    @Test fun mapsShortLinkFollowsRedirectToCoordinates() {
        val final = "https://www.google.com/maps/place/-19.969353,-44.201064/data=!4m6!3m5!1s0!7e2!8m2!3d-19.9693525!4d-44.201064099999996"
        val t = ExternalLinks.parse("https://maps.app.goo.gl/EZxCvy2SN7qiNKnm7") { final }
        assertNotNull(t)
        assertEquals(-19.9693525, t!!.pos!!.lat, 1e-6)
        assertEquals(-44.2010641, t.pos!!.lon, 1e-6)
        // the coordinates in the place segment are not a place name
        assertEquals("Shared location", t.name)
    }

    @Test fun mapsPlaceWithName() {
        val t = ExternalLinks.parse("https://www.google.com/maps/place/Parque+Municipal/@-19.92,-43.94,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d-19.9245!4d-43.9352")
        assertNotNull(t)
        assertEquals("Parque Municipal", t!!.name)
        assertEquals(-19.9245, t.pos!!.lat, 1e-6)
    }

    @Test fun mapsQueryAndDestinationParams() {
        val q = ExternalLinks.parse("https://maps.google.com/?q=Drogaria+Araujo+Igarapé")
        assertEquals("Drogaria Araujo Igarapé", q!!.query)
        val d = ExternalLinks.parse("https://www.google.com/maps/dir/?api=1&destination=-19.969353,-44.201064")
        assertEquals(-19.969353, d!!.pos!!.lat, 1e-6)
        val dn = ExternalLinks.parse("https://www.google.com/maps/dir/?api=1&destination=Betim+MG")
        assertEquals("Betim MG", dn!!.query)
    }

    @Test fun mapsDirPathDestination() {
        val t = ExternalLinks.parse("https://www.google.com/maps/dir/São+Joaquim+de+Bicas/Betim+MG/@-19.97,-44.20,12z")
        assertEquals("Betim MG", t!!.query)
        val c = ExternalLinks.parse("https://www.google.com/maps/dir//-19.969353,-44.201064/@-19.97,-44.20,12z")
        assertEquals(-19.969353, c!!.pos!!.lat, 1e-6)
    }

    @Test fun mapsPlusCode() {
        val t = ExternalLinks.parse("https://www.google.com/maps/place/2QJX%2B7H3+Betim,+MG")
        assertNotNull(t)
        assertEquals("2QJX+7H3 Betim, MG", t!!.query)
    }

    @Test fun mapsLinkHosts() {
        assertTrue(ExternalLinks.isMapsLink("https://maps.app.goo.gl/EZxCvy2SN7qiNKnm7"))
        assertTrue(ExternalLinks.isMapsLink("https://goo.gl/maps/abc123"))
        assertTrue(ExternalLinks.isMapsLink("https://google.com/maps/place/Betim"))
        assertTrue(ExternalLinks.isMapsLink("https://maps.google.com/?q=Betim"))
        assertFalse(ExternalLinks.isMapsLink("https://example.com/maps/place/Betim"))
        assertFalse(ExternalLinks.isMapsLink("Betim MG"))
    }

    @Test fun unreadableMapsLinkIsNull() {
        // a short link that never resolves to a place: no destination, so the app can say so plainly
        assertNull(ExternalLinks.parse("https://maps.app.goo.gl/xxxx") { "https://www.google.com/maps" })
    }
}

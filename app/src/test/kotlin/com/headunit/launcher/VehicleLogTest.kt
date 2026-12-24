package com.headunit.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vehicle log stage 1: tank-to-tank consumption, validation, round trips. */
class VehicleLogTest {
    private fun fuel(id: String, at: Long, odo: Double, litres: Double,
                     price: Double, full: Boolean, kind: String = "petrol") =
        VehicleLog.Fuel(id, at, odo, kind, litres, price, litres * price,
            "Posto \"A\", centro", full, "nota; com vírgula, e \"aspas\"")

    @Test fun tankToTankSumsPartials() {
        val log = VehicleLog.Log(listOf(
            fuel("a", 1000, 10000.0, 40.0, 6.0, true),
            fuel("b", 2000, 10300.0, 10.0, 6.0, false),
            fuel("c", 3000, 10600.0, 20.0, 6.0, true),
        ), emptyList())
        val intervals = VehicleLog.intervals(log)
        assertEquals(1, intervals.size)
        assertEquals(600.0, intervals[0].km, 0.001)
        assertEquals(30.0, intervals[0].litres, 0.001)
        assertEquals(20.0, intervals[0].kmPerLitre, 0.001)
        assertEquals(0.30, intervals[0].costPerKm, 0.001)
    }

    @Test fun noIntervalWithoutTwoFullTanks() {
        val log = VehicleLog.Log(listOf(
            fuel("a", 1000, 10000.0, 10.0, 6.0, false),
            fuel("b", 2000, 10300.0, 20.0, 6.0, true),
        ), emptyList())
        assertTrue(VehicleLog.intervals(log).isEmpty())
    }

    @Test fun ethanolAndPetrolLearnedApart() {
        val log = VehicleLog.Log(listOf(
            fuel("a", 1000, 10000.0, 40.0, 6.0, true),
            fuel("b", 2000, 10400.0, 40.0, 6.0, true),
            fuel("c", 3000, 10700.0, 40.0, 4.0, true, "ethanol"),
            fuel("d", 4000, 11000.0, 40.0, 4.0, true, "ethanol"),
        ), emptyList())
        val byGroup = VehicleLog.kmPerLitreByGroup(log)
        assertEquals(10.0, byGroup["petrol"]!!, 0.001)
        // the interval closing at c mixed the fuels, so only d counts
        assertEquals(7.5, byGroup["ethanol"]!!, 0.001)
    }

    @Test fun validationCatchesOdometerAndTotal() {
        val first = fuel("a", 1000, 10000.0, 40.0, 6.0, true)
        val backwards = fuel("b", 2000, 9900.0, 10.0, 6.0, false)
        assertEquals("odometer",
            VehicleLog.fuelProblem(backwards, listOf(first)))
        val wrongTotal = fuel("c", 2000, 10400.0, 10.0, 6.0, false)
            .copy(total = 99.0)
        assertEquals("total", VehicleLog.fuelProblem(wrongTotal, listOf(first)))
        val sound = fuel("d", 2000, 10400.0, 10.0, 6.0, false)
        assertNull(VehicleLog.fuelProblem(sound, listOf(first)))
    }

    @Test fun jsonRoundTripKeepsEverything() {
        val log = VehicleLog.Log(
            listOf(fuel("a", 1700000000000, 10000.5, 40.25, 6.19, true)),
            listOf(VehicleLog.Maintenance("m", "oil", 1700000000000,
                10000.0, 350.0, "Oficina do Zé", 20000.0, 1730000000000,
                "óleo 5W40")))
        val back = VehicleLog.parse(VehicleLog.toJson(log))
        assertEquals(1, back.fuel.size)
        assertEquals(log.fuel[0].station, back.fuel[0].station)
        assertEquals(log.fuel[0].note, back.fuel[0].note)
        assertEquals(40.25, back.fuel[0].litres, 0.0001)
        assertEquals(1, back.maintenance.size)
        assertEquals("Oficina do Zé", back.maintenance[0].shop)
        assertEquals(20000.0, back.maintenance[0].nextKm, 0.001)
    }

    @Test fun csvRoundTrip() {
        val log = VehicleLog.Log(
            listOf(fuel("a", 1700000000000, 10000.0, 40.0, 6.0, true)),
            listOf(VehicleLog.Maintenance("m", "oil", 1700000000000,
                10000.0, 350.0, "Oficina, centro", 20000.0, 0L, "")))
        val empty = VehicleLog.Log(emptyList(), emptyList())
        val fuelBack = VehicleLog.importCsv(VehicleLog.fuelCsv(log), empty)
        assertNotNull(fuelBack)
        assertEquals(1, fuelBack!!.fuel.size)
        assertEquals(log.fuel[0].station, fuelBack.fuel[0].station)
        val maintBack = VehicleLog.importCsv(
            VehicleLog.maintenanceCsv(log), empty)
        assertNotNull(maintBack)
        assertEquals("Oficina, centro", maintBack!!.maintenance[0].shop)
        assertNull(VehicleLog.importCsv("nonsense\n1,2", empty))
    }

    @Test fun dueFirstPutsOverdueFirst() {
        val now = 1700000000000L
        val log = VehicleLog.Log(
            listOf(fuel("a", now, 50000.0, 40.0, 6.0, true)),
            listOf(
                VehicleLog.Maintenance("later", "tyres", now, 48000.0, 0.0,
                    "", 60000.0, 0L, ""),
                VehicleLog.Maintenance("overdue", "oil", now, 40000.0, 0.0,
                    "", 45000.0, 0L, ""),
                VehicleLog.Maintenance("soon", "brakes", now, 49000.0, 0.0,
                    "", 50500.0, 0L, ""),
            ))
        val due = VehicleLog.dueFirst(log, now)
        assertEquals(listOf("overdue", "soon", "later"), due.map { it.id })
        assertEquals(-5000.0, VehicleLog.kmLeft(due[0], log)!!, 0.001)
    }

    @Test fun quickEntryConvertsTotalAndLitres() {
        assertEquals(30.0, VehicleLog.litresFromTotal(180.0, 6.0)!!, 0.001)
        assertEquals(180.0, VehicleLog.totalFromLitres(30.0, 6.0)!!, 0.001)
        assertNull(VehicleLog.litresFromTotal(180.0, 0.0))
        assertNull(VehicleLog.totalFromLitres(0.0, 6.0))
    }

    @Test fun suggestionsComeFromTheLastFillUp() {
        val log = VehicleLog.Log(listOf(
            fuel("a", 1000, 10000.0, 40.0, 6.0, true),
            fuel("b", 2000, 10400.0, 30.0, 4.0, true, "ethanol"),
        ), emptyList())
        assertEquals(10400.0, VehicleLog.suggestedOdo(log)!!, 0.001)
        assertEquals("ethanol", VehicleLog.lastFuelKind(log))
        assertEquals(4.0, VehicleLog.lastPrice(log, "ethanol")!!, 0.001)
        assertEquals(6.0, VehicleLog.lastPrice(log, "petrol")!!, 0.001)
        assertEquals(listOf("Posto \"A\", centro"),
            VehicleLog.recentStations(log))
    }

    @Test fun alertsFlagDueConsumptionAndPrice() {
        val now = 1700000000000L
        val day = 86400000L
        val log = VehicleLog.Log(listOf(
            fuel("a", now - 90 * day, 10000.0, 40.0, 6.0, true),
            fuel("b", now - 60 * day, 10600.0, 30.0, 6.0, true),
            fuel("c", now - 30 * day, 11200.0, 30.0, 6.0, true),
            fuel("d", now, 11600.0, 30.0, 7.0, true),
        ), listOf(VehicleLog.Maintenance("m", "oil", now, 11000.0, 0.0,
            "", 12000.0, 0L, "")))
        val codes = VehicleLog.alerts(log, now).map { it.code }
        assertTrue("due" in codes)
        assertTrue("consumption" in codes)
        assertTrue("price" in codes)
    }

    @Test fun nextMaintenanceSuggestionReusesInterval() {
        val log = VehicleLog.Log(emptyList(), listOf(
            VehicleLog.Maintenance("m", "oil", 1000, 40000.0, 0.0,
                "", 50000.0, 0L, "")))
        assertEquals(60000.0,
            VehicleLog.suggestedNextKm(log, "oil", 50000.0)!!, 0.001)
        assertNull(VehicleLog.suggestedNextKm(log, "tyres", 50000.0))
    }
}

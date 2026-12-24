package com.headunit.launcher

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Vehicle management, stage 1: the manual log. Fuel fill-ups and
 * maintenance, kept on the phone only. The whole log is one JSON text in
 * [Prefs] under [KEY], so the existing backup carries it like every other
 * setting and no new storage, account or cloud appears. One vehicle for
 * now; every record carries a vehicle id so a second one needs no rework.
 *
 * Consumption is tank to tank: only between two full-tank fill-ups, with
 * partial fill-ups in between added into the litres. Nothing here talks
 * to the car; OBD is a later stage and never replaces this log.
 */
object VehicleLog {
    const val KEY = "vehiclelog1"

    data class Fuel(
        val id: String, val at: Long, val odoKm: Double, val fuel: String,
        val litres: Double, val pricePerLitre: Double, val total: Double,
        val station: String, val fullTank: Boolean, val note: String,
        val vehicle: String = "main",
    )

    data class Maintenance(
        val id: String, val item: String, val at: Long, val odoKm: Double,
        val cost: Double, val shop: String, val nextKm: Double,
        val nextAt: Long, val note: String, val vehicle: String = "main",
    )

    data class Log(val fuel: List<Fuel>, val maintenance: List<Maintenance>)

    /** One closed tank-to-tank interval, ending at [endId]. */
    data class Interval(
        val endId: String, val at: Long, val km: Double, val litres: Double,
        val cost: Double, val group: String,
    ) {
        val kmPerLitre: Double get() = if (litres > 0) km / litres else 0.0
        val costPerKm: Double get() = if (km > 0) cost / km else 0.0
    }

    val FUELS = listOf("petrol", "petrol_plus", "ethanol")
    val ITEMS = listOf("oil", "filters", "tyres", "brakes", "service",
        "belt", "battery", "other")

    /** Petrol and premium petrol burn alike; ethanol is its own group. */
    fun group(fuel: String): String = if (fuel == "ethanol") "ethanol" else "petrol"

    fun load(prefs: Prefs): Log = parse(prefs.s(KEY, ""))

    fun save(prefs: Prefs, log: Log) {
        prefs.put(KEY, toJson(log))
    }

    fun sortedFuel(log: Log): List<Fuel> =
        log.fuel.sortedWith(compareBy({ it.odoKm }, { it.at }))

    /** The odometer the log last saw, from fuel or maintenance. */
    fun currentOdo(log: Log): Double? =
        (log.fuel.map { it.odoKm } + log.maintenance.map { it.odoKm })
            .filter { it > 0 }.maxOrNull()

    fun intervals(log: Log): List<Interval> {
        val rows = sortedFuel(log)
        val out = ArrayList<Interval>()
        var start: Fuel? = null
        var litres = 0.0
        var cost = 0.0
        var groups = HashSet<String>()
        for (row in rows) {
            val s = start
            if (s == null) {
                if (row.fullTank) { start = row; litres = 0.0; cost = 0.0; groups = HashSet() }
                continue
            }
            litres += row.litres
            cost += row.total
            groups.add(group(row.fuel))
            if (row.fullTank) {
                val km = row.odoKm - s.odoKm
                if (km > 0 && litres > 0) out.add(Interval(
                    row.id, row.at, km, litres, cost,
                    if (groups.size == 1) groups.first() else "mixed"))
                start = row; litres = 0.0; cost = 0.0; groups = HashSet()
            }
        }
        return out
    }

    /** Real km/L per fuel group, from closed intervals of that group only. */
    fun kmPerLitreByGroup(log: Log): Map<String, Double> =
        intervals(log).filter { it.group != "mixed" }
            .groupBy { it.group }
            .mapValues { (_, v) -> v.sumOf { it.km } / v.sumOf { it.litres } }

    fun averagePrice(log: Log, fuel: String): Double? {
        val rows = log.fuel.filter { it.fuel == fuel && it.litres > 0 }
        if (rows.isEmpty()) return null
        return rows.sumOf { it.total } / rows.sumOf { it.litres }
    }

    /** Fuel cost per km over the odometer span the log covers. */
    fun fuelCostPerKm(log: Log): Double? {
        val rows = sortedFuel(log)
        if (rows.size < 2) return null
        val span = rows.last().odoKm - rows.first().odoKm
        if (span <= 0) return null
        // the first fill-up bought fuel for km before the log starts
        return rows.drop(1).sumOf { it.total } / span
    }

    fun totalFuelCost(log: Log): Double = log.fuel.sumOf { it.total }
    fun totalMaintenanceCost(log: Log): Double = log.maintenance.sumOf { it.cost }

    /** Spend per calendar month ("2026-12"), fuel and maintenance apart. */
    fun monthly(log: Log): List<Triple<String, Double, Double>> {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val fuel = log.fuel.groupBy { fmt.format(it.at) }
            .mapValues { (_, v) -> v.sumOf { it.total } }
        val maint = log.maintenance.groupBy { fmt.format(it.at) }
            .mapValues { (_, v) -> v.sumOf { it.cost } }
        return (fuel.keys + maint.keys).sorted()
            .map { Triple(it, fuel[it] ?: 0.0, maint[it] ?: 0.0) }
    }

    /**
     * Maintenance with a next due, soonest first. Urgency mixes km and
     * days on one scale (1,000 km about a month) so whichever limit
     * arrives first leads; overdue entries come before everything.
     */
    fun dueFirst(log: Log, now: Long): List<Maintenance> {
        val odo = currentOdo(log)
        fun urgency(m: Maintenance): Double {
            var u = Double.MAX_VALUE
            if (m.nextKm > 0 && odo != null) u = minOf(u, (m.nextKm - odo) / 1000.0)
            if (m.nextAt > 0) u = minOf(u, (m.nextAt - now) / 86400000.0 / 30.0)
            return u
        }
        return log.maintenance
            .filter { it.nextKm > 0 || it.nextAt > 0 }
            .sortedBy { urgency(it) }
    }

    fun kmLeft(m: Maintenance, log: Log): Double? {
        if (m.nextKm <= 0) return null
        val odo = currentOdo(log) ?: return null
        return m.nextKm - odo
    }

    fun daysLeft(m: Maintenance, now: Long): Long? {
        if (m.nextAt <= 0) return null
        return (m.nextAt - now) / 86400000L
    }

    /**
     * Checks a fuel row before it is saved. Returns a short code the UI
     * turns into words, or null when the row is sound. [others] is the
     * log without the row being edited.
     */
    fun fuelProblem(row: Fuel, others: List<Fuel>): String? {
        if (row.odoKm <= 0 || row.litres <= 0 || row.pricePerLitre <= 0 ||
            row.total <= 0) return "missing"
        if (kotlin.math.abs(row.litres * row.pricePerLitre - row.total) > 0.05)
            return "total"
        // the odometer only goes one way: a row dated after another must
        // not read less, and one dated before must not read more
        for (o in others) {
            if (o.at < row.at && o.odoKm > row.odoKm) return "odometer"
            if (o.at > row.at && o.odoKm < row.odoKm) return "odometer"
        }
        return null
    }

    fun maintenanceProblem(row: Maintenance): String? {
        if (row.odoKm < 0 || row.cost < 0) return "missing"
        if (row.nextKm > 0 && row.odoKm > 0 && row.nextKm <= row.odoKm)
            return "nextkm"
        if (row.nextAt > 0 && row.nextAt < row.at) return "nextdate"
        return null
    }

    fun newId(): String =
        System.currentTimeMillis().toString(36) +
            (0..9999).random().toString().padStart(4, '0')

    // ---- JSON, written and read by hand: the shape is ours and flat,
    // and the unit tests then need no Android JSON stub ----

    private fun esc(s: String): String = buildString {
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c.code < 0x20) append(String.format("\\u%04x", c.code))
                else append(c)
        }
    }

    private fun num(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')

    fun toJson(log: Log): String = buildString {
        append("{\"v\":1,\"fuel\":[")
        log.fuel.forEachIndexed { i, r ->
            if (i > 0) append(',')
            append("{\"id\":\"").append(esc(r.id))
                .append("\",\"at\":").append(r.at)
                .append(",\"odo\":").append(num(r.odoKm))
                .append(",\"fuel\":\"").append(esc(r.fuel))
                .append("\",\"litres\":").append(num(r.litres))
                .append(",\"price\":").append(num(r.pricePerLitre))
                .append(",\"total\":").append(num(r.total))
                .append(",\"station\":\"").append(esc(r.station))
                .append("\",\"full\":").append(if (r.fullTank) 1 else 0)
                .append(",\"note\":\"").append(esc(r.note))
                .append("\",\"vehicle\":\"").append(esc(r.vehicle))
                .append("\"}")
        }
        append("],\"maintenance\":[")
        log.maintenance.forEachIndexed { i, r ->
            if (i > 0) append(',')
            append("{\"id\":\"").append(esc(r.id))
                .append("\",\"item\":\"").append(esc(r.item))
                .append("\",\"at\":").append(r.at)
                .append(",\"odo\":").append(num(r.odoKm))
                .append(",\"cost\":").append(num(r.cost))
                .append(",\"shop\":\"").append(esc(r.shop))
                .append("\",\"nextKm\":").append(num(r.nextKm))
                .append(",\"nextAt\":").append(r.nextAt)
                .append(",\"note\":\"").append(esc(r.note))
                .append("\",\"vehicle\":\"").append(esc(r.vehicle))
                .append("\"}")
        }
        append("]}")
    }

    private fun objects(text: String, key: String): List<String> {
        val at = text.indexOf("\"$key\"")
        if (at < 0) return emptyList()
        val open = text.indexOf('[', at)
        if (open < 0) return emptyList()
        val out = ArrayList<String>()
        var depth = 0
        var start = -1
        var inStr = false
        var i = open
        while (i < text.length) {
            val c = text[i]
            if (inStr) {
                if (c == '\\') i++
                else if (c == '"') inStr = false
            } else when (c) {
                '"' -> inStr = true
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> { depth--; if (depth == 0 && start >= 0) {
                    out.add(text.substring(start, i + 1)); start = -1 } }
                ']' -> if (depth == 0) return out
            }
            i++
        }
        return out
    }

    private fun strField(obj: String, key: String): String {
        val m = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .find(obj) ?: return ""
        val raw = m.groupValues[1]
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = raw.substring(i + 2, minOf(i + 6, raw.length))
                        sb.append(hex.toIntOrNull(16)?.toChar() ?: ' ')
                        i += 4
                    }
                    else -> sb.append(raw[i + 1])
                }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    private fun numField(obj: String, key: String): Double =
        Regex("\"$key\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)")
            .find(obj)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

    fun parse(text: String): Log {
        if (text.isBlank()) return Log(emptyList(), emptyList())
        val fuel = objects(text, "fuel").map { o ->
            Fuel(
                id = strField(o, "id").ifBlank { newId() },
                at = numField(o, "at").toLong(),
                odoKm = numField(o, "odo"),
                fuel = strField(o, "fuel").ifBlank { "petrol" },
                litres = numField(o, "litres"),
                pricePerLitre = numField(o, "price"),
                total = numField(o, "total"),
                station = strField(o, "station"),
                fullTank = numField(o, "full") != 0.0,
                note = strField(o, "note"),
                vehicle = strField(o, "vehicle").ifBlank { "main" },
            )
        }
        val maint = objects(text, "maintenance").map { o ->
            Maintenance(
                id = strField(o, "id").ifBlank { newId() },
                item = strField(o, "item").ifBlank { "other" },
                at = numField(o, "at").toLong(),
                odoKm = numField(o, "odo"),
                cost = numField(o, "cost"),
                shop = strField(o, "shop"),
                nextKm = numField(o, "nextKm"),
                nextAt = numField(o, "nextAt").toLong(),
                note = strField(o, "note"),
                vehicle = strField(o, "vehicle").ifBlank { "main" },
            )
        }
        return Log(fuel, maint)
    }

    // ---- CSV: one file per list, semicolon-free plain commas with
    // quoting, dates as yyyy-MM-dd HH:mm local ----

    private val csvDate get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun csvCell(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' })
            "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun fuelCsv(log: Log): String = buildString {
        append("date,odometer_km,fuel,litres,price_per_litre,total,station,full_tank,note\n")
        for (r in sortedFuel(log)) {
            append(csvDate.format(r.at)).append(',')
                .append(num(r.odoKm)).append(',').append(r.fuel).append(',')
                .append(num(r.litres)).append(',').append(num(r.pricePerLitre))
                .append(',').append(num(r.total)).append(',')
                .append(csvCell(r.station)).append(',')
                .append(if (r.fullTank) "1" else "0").append(',')
                .append(csvCell(r.note)).append('\n')
        }
    }

    fun maintenanceCsv(log: Log): String = buildString {
        append("date,odometer_km,item,cost,shop,next_km,next_date,note\n")
        for (r in log.maintenance.sortedBy { it.at }) {
            append(csvDate.format(r.at)).append(',')
                .append(num(r.odoKm)).append(',').append(r.item).append(',')
                .append(num(r.cost)).append(',').append(csvCell(r.shop))
                .append(',').append(if (r.nextKm > 0) num(r.nextKm) else "")
                .append(',')
                .append(if (r.nextAt > 0) csvDate.format(r.nextAt) else "")
                .append(',').append(csvCell(r.note)).append('\n')
        }
    }

    private fun csvRows(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        var cell = StringBuilder()
        var inQ = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQ) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"'); i++
                    } else inQ = false
                } else cell.append(c)
            } else when (c) {
                '"' -> inQ = true
                ',' -> { row.add(cell.toString()); cell = StringBuilder() }
                '\n' -> { row.add(cell.toString()); cell = StringBuilder()
                    rows.add(row); row = ArrayList() }
                '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString()); rows.add(row)
        }
        return rows.filter { it.any { c -> c.isNotBlank() } }
    }

    private fun parseCsvDate(s: String): Long =
        try { csvDate.parse(s.trim())?.time ?: 0L } catch (e: Exception) { 0L }

    /** Imports a CSV this app exported; the header says which list it is. */
    fun importCsv(text: String, into: Log): Log? {
        val rows = csvRows(text)
        if (rows.size < 2) return null
        val head = rows[0].joinToString(",")
        return when {
            head.startsWith("date,odometer_km,fuel") -> {
                val add = rows.drop(1).mapNotNull { c ->
                    if (c.size < 8) return@mapNotNull null
                    Fuel(newId(), parseCsvDate(c[0]),
                        c[1].toDoubleOrNull() ?: return@mapNotNull null,
                        c[2].trim().ifBlank { "petrol" },
                        c[3].toDoubleOrNull() ?: return@mapNotNull null,
                        c[4].toDoubleOrNull() ?: return@mapNotNull null,
                        c[5].toDoubleOrNull() ?: return@mapNotNull null,
                        c[6], c[7].trim() == "1", c.getOrElse(8) { "" })
                }
                if (add.isEmpty()) null
                else Log(into.fuel + add, into.maintenance)
            }
            head.startsWith("date,odometer_km,item") -> {
                val add = rows.drop(1).mapNotNull { c ->
                    if (c.size < 6) return@mapNotNull null
                    Maintenance(newId(), c[2].trim().ifBlank { "other" },
                        parseCsvDate(c[0]),
                        c[1].toDoubleOrNull() ?: 0.0,
                        c[3].toDoubleOrNull() ?: 0.0, c[4],
                        c[5].toDoubleOrNull() ?: 0.0,
                        if (c.size > 6) parseCsvDate(c[6]) else 0L,
                        c.getOrElse(7) { "" })
                }
                if (add.isEmpty()) null
                else Log(into.fuel, into.maintenance + add)
            }
            else -> null
        }
    }


    // ---- Monitoring: suggestions and alerts for the quick entry ----

    /** Odometer to pre-fill: the last one the log saw. */
    fun suggestedOdo(log: Log): Double? = currentOdo(log)

    fun lastFuel(log: Log): Fuel? =
        log.fuel.maxWithOrNull(compareBy({ it.at }, { it.odoKm }))

    /** Fuel kind of the last fill-up, petrol when the log is empty. */
    fun lastFuelKind(log: Log): String = lastFuel(log)?.fuel ?: "petrol"

    /** Price per litre to pre-fill: last paid for that fuel, else any. */
    fun lastPrice(log: Log, fuel: String): Double? =
        log.fuel.filter { it.fuel == fuel && it.pricePerLitre > 0 }
            .maxByOrNull { it.at }?.pricePerLitre
            ?: lastFuel(log)?.pricePerLitre?.takeIf { it > 0 }

    /** Most recent station names, newest first, no repeats. */
    fun recentStations(log: Log, limit: Int = 5): List<String> =
        log.fuel.sortedByDescending { it.at }
            .map { it.station.trim() }.filter { it.isNotBlank() }
            .distinct().take(limit)

    fun litresFromTotal(total: Double, pricePerLitre: Double): Double? =
        if (total > 0 && pricePerLitre > 0) total / pricePerLitre else null

    fun totalFromLitres(litres: Double, pricePerLitre: Double): Double? =
        if (litres > 0 && pricePerLitre > 0) litres * pricePerLitre else null

    /**
     * Estimated range on the last fill-up: its litres at the real
     * consumption of its fuel group (or the last closed interval).
     */
    fun autonomyKm(log: Log): Double? {
        val last = lastFuel(log) ?: return null
        val kmL = kmPerLitreByGroup(log)[group(last.fuel)]
            ?: intervals(log).lastOrNull()?.kmPerLitre ?: return null
        return if (kmL > 0 && last.litres > 0) kmL * last.litres else null
    }

    /** Fuel cost per km inside one calendar month, when it can be told. */
    fun monthFuelCostPerKm(log: Log, now: Long): Double? {
        val start = monthStart(now)
        val rows = sortedFuel(log).filter { it.at >= start }
        if (rows.size < 2) return null
        val span = rows.last().odoKm - rows.first().odoKm
        if (span <= 0) return null
        return rows.drop(1).sumOf { it.total } / span
    }

    /** Spend this month, fuel plus maintenance. */
    fun monthSpend(log: Log, now: Long): Double {
        val start = monthStart(now)
        return log.fuel.filter { it.at >= start }.sumOf { it.total } +
            log.maintenance.filter { it.at >= start }.sumOf { it.cost }
    }

    /** Cumulative spend per month, oldest first. */
    fun cumulativeMonthly(log: Log): List<Pair<String, Double>> {
        var run = 0.0
        return monthly(log).map { (month, fuel, maint) ->
            run += fuel + maint
            month to run
        }
    }

    data class Alert(val code: String, val item: String, val value: Double)

    /**
     * What deserves a warning: maintenance due within 1,000 km or
     * 30 days (or overdue), last consumption 15% under the average of
     * the ones before it, last price 10% over the average paid before.
     */
    fun alerts(log: Log, now: Long): List<Alert> {
        val out = ArrayList<Alert>()
        for (m in dueFirst(log, now)) {
            val km = kmLeft(m, log)
            val days = daysLeft(m, now)
            if ((km != null && km <= 1000.0) || (days != null && days <= 30))
                out.add(Alert("due", m.item,
                    minOf(km ?: Double.MAX_VALUE,
                        (days ?: Long.MAX_VALUE).toDouble() * 33.0)))
        }
        val iv = intervals(log)
        if (iv.size >= 3) {
            val before = iv.dropLast(1)
            val avg = before.sumOf { it.km } / before.sumOf { it.litres }
            val last = iv.last().kmPerLitre
            if (avg > 0 && last < avg * 0.85)
                out.add(Alert("consumption", "", last))
        }
        val rows = sortedFuel(log)
        if (rows.size >= 3) {
            val last = rows.last()
            val before = rows.dropLast(1).filter { it.fuel == last.fuel }
            if (before.isNotEmpty()) {
                val avg = before.sumOf { it.total } /
                    before.sumOf { it.litres }
                if (avg > 0 && last.pricePerLitre > avg * 1.10)
                    out.add(Alert("price", last.fuel, last.pricePerLitre))
            }
        }
        return out
    }

    /**
     * Next-due suggestion for a maintenance item: the interval the
     * last one of the same item used (next minus its odometer), or
     * the gap between the last two of the item.
     */
    fun suggestedNextKm(log: Log, item: String, odoKm: Double): Double? {
        if (odoKm <= 0) return null
        val rows = log.maintenance.filter { it.item == item }
            .sortedByDescending { it.at }
        val last = rows.firstOrNull() ?: return null
        val interval = when {
            last.nextKm > last.odoKm && last.odoKm > 0 ->
                last.nextKm - last.odoKm
            rows.size >= 2 && rows[0].odoKm > rows[1].odoKm ->
                rows[0].odoKm - rows[1].odoKm
            else -> return null
        }
        return if (interval > 0) odoKm + interval else null
    }

    /** Start of the current calendar month, for "cost this month". */
    fun monthStart(now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}

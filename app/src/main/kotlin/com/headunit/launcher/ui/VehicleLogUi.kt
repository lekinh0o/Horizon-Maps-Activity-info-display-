package com.headunit.launcher.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.headunit.launcher.L
import com.headunit.launcher.Prefs
import com.headunit.launcher.VehicleLog
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Vehicle management stage 1 on screen: the manual fuel and maintenance
 * log. The phone gets the whole thing (register, edit, charts, export);
 * the car screen gets a summary and a quick fill-up form for when parked.
 * The driver's display gets nothing. All data lives in [VehicleLog],
 * inside the existing backup.
 */

private fun money(v: Double): String =
    String.format(Locale("pt", "BR"), "R$ %.2f", v)

private fun one(v: Double): String =
    String.format(Locale("pt", "BR"), "%.1f", v)

private fun two(v: Double): String =
    String.format(Locale("pt", "BR"), "%.2f", v)

private fun parseNum(s: String): Double? {
    val t = s.trim()
    // pt-BR writes 1.234,56; a lone dot is a decimal point (6.19)
    return if (t.contains(',')) t.replace(".", "").replace(',', '.')
        .toDoubleOrNull()
    else t.toDoubleOrNull()
}

private val dateFmt get() = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
private val dayFmt get() = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))

private fun parseDate(s: String): Long? {
    val t = s.trim()
    for (pattern in listOf("dd/MM/yyyy HH:mm", "dd/MM/yyyy")) {
        try {
            val f = SimpleDateFormat(pattern, Locale("pt", "BR"))
            f.isLenient = false
            return f.parse(t)?.time
        } catch (e: Exception) { /* try the next shape */ }
    }
    return null
}

private fun fuelName(kind: String): String = L.t(when (kind) {
    "petrol_plus" -> "Premium petrol"
    "ethanol" -> "Ethanol"
    else -> "Petrol"
})

private fun itemName(item: String): String = L.t(when (item) {
    "oil" -> "Oil"
    "filters" -> "Filters"
    "tyres" -> "Tyres"
    "brakes" -> "Brakes"
    "service" -> "Service"
    "belt" -> "Timing belt"
    "battery" -> "Battery"
    else -> "Other"
})

@Composable
private fun LogCard(content: @Composable () -> Unit) {
    val c = LocalVw.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(c.panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun LogTitle(text: String, sub: String? = null) {
    val c = LocalVw.current
    Text(text, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    if (sub != null) Text(sub, color = c.sub, fontSize = 13.sp)
}

@Composable
private fun LogButton(text: String, primary: Boolean = false, act: () -> Unit) {
    val c = LocalVw.current
    Box(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (primary) c.accent else c.tile)
            .clickable { act() }.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(text, color = if (primary) Color.White else c.text,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LogField(label: String, value: String, numeric: Boolean = false,
                     onChange: (String) -> Unit) {
    TextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
    )
}

@Composable
private fun ChoiceRow(options: List<Pair<String, String>>, picked: String,
                      onPick: (String) -> Unit) {
    val c = LocalVw.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in options) {
            val on = id == picked
            Box(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (on) c.accent else c.tile)
                    .clickable { onPick(id) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(label, color = if (on) Color.White else c.text,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A tiny bar chart: label, bar, value. No library, no dead pixels. */
@Composable
private fun Bars(title: String, rows: List<Pair<String, Double>>,
                 format: (Double) -> String) {
    if (rows.isEmpty()) return
    val c = LocalVw.current
    val max = rows.maxOf { it.second }.takeIf { it > 0 } ?: return
    LogTitle(title)
    for ((label, value) in rows.takeLast(12)) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = c.sub, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(0.28f))
            Box(Modifier.weight(1f).height(14.dp)
                .clip(RoundedCornerShape(7.dp)).background(c.tile)) {
                Box(Modifier.fillMaxWidth((value / max).toFloat().coerceIn(0.02f, 1f))
                    .height(14.dp).clip(RoundedCornerShape(7.dp))
                    .background(c.accent))
            }
            Text(format(value), color = c.text, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FuelForm(initial: VehicleLog.Fuel?, log: VehicleLog.Log,
                     onSave: (VehicleLog.Fuel) -> Unit, onCancel: () -> Unit) {
    val c = LocalVw.current
    var date by remember { mutableStateOf(
        dateFmt.format(initial?.at ?: System.currentTimeMillis())) }
    var odo by remember { mutableStateOf(
        initial?.odoKm?.let { one(it) } ?: "") }
    var kind by remember { mutableStateOf(initial?.fuel ?: "petrol") }
    var litres by remember { mutableStateOf(
        initial?.litres?.let { two(it) } ?: "") }
    var price by remember { mutableStateOf(
        initial?.pricePerLitre?.let { two(it) } ?: "") }
    var total by remember { mutableStateOf(
        initial?.total?.let { two(it) } ?: "") }
    var station by remember { mutableStateOf(initial?.station ?: "") }
    var full by remember { mutableStateOf(initial?.fullTank ?: true) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var problem by remember { mutableStateOf<String?>(null) }

    fun recalcTotal() {
        val l = parseNum(litres); val p = parseNum(price)
        if (l != null && p != null) total = two(l * p)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LogTitle(L.t(if (initial == null) "New fill-up" else "Edit fill-up"))
        LogField(L.t("Date and time"), date) { date = it }
        LogField(L.t("Odometer (km)"), odo, numeric = true) { odo = it }
        ChoiceRow(VehicleLog.FUELS.map { it to fuelName(it) }, kind) { kind = it }
        LogField(L.t("Litres"), litres, numeric = true) { litres = it; recalcTotal() }
        LogField(L.t("Price per litre"), price, numeric = true) {
            price = it; recalcTotal() }
        LogField(L.t("Total paid"), total, numeric = true) { total = it }
        LogField(L.t("Station"), station) { station = it }
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Switch(checked = full, onCheckedChange = { full = it })
            Text(L.t("Full tank"), color = c.text, fontSize = 15.sp)
        }
        LogField(L.t("Note"), note) { note = it }
        problem?.let { Text(it, color = Color(0xFFE5484D), fontSize = 14.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogButton(L.t("Save"), primary = true) {
                val at = parseDate(date)
                val row = VehicleLog.Fuel(
                    id = initial?.id ?: VehicleLog.newId(),
                    at = at ?: 0L,
                    odoKm = parseNum(odo) ?: 0.0,
                    fuel = kind,
                    litres = parseNum(litres) ?: 0.0,
                    pricePerLitre = parseNum(price) ?: 0.0,
                    total = parseNum(total) ?: 0.0,
                    station = station.trim(), fullTank = full,
                    note = note.trim(),
                    vehicle = initial?.vehicle ?: "main",
                )
                val others = log.fuel.filter { it.id != row.id }
                problem = when {
                    at == null -> L.t("Check the date: dd/MM/yyyy HH:mm")
                    else -> when (VehicleLog.fuelProblem(row, others)) {
                        "missing" -> L.t("Fill in odometer, litres, price and total")
                        "total" -> L.t("Litres × price does not match the total")
                        "odometer" -> L.t("That odometer goes backwards against the log")
                        else -> null
                    }
                }
                if (problem == null) onSave(row)
            }
            LogButton(L.t("Cancel")) { onCancel() }
        }
    }
}

@Composable
private fun MaintenanceForm(initial: VehicleLog.Maintenance?,
                            onSave: (VehicleLog.Maintenance) -> Unit,
                            onCancel: () -> Unit) {
    var date by remember { mutableStateOf(
        dayFmt.format(initial?.at ?: System.currentTimeMillis())) }
    var item by remember { mutableStateOf(initial?.item ?: "oil") }
    var odo by remember { mutableStateOf(initial?.odoKm?.let { one(it) } ?: "") }
    var cost by remember { mutableStateOf(initial?.cost?.let { two(it) } ?: "") }
    var shop by remember { mutableStateOf(initial?.shop ?: "") }
    var nextKm by remember { mutableStateOf(
        initial?.takeIf { it.nextKm > 0 }?.nextKm?.let { one(it) } ?: "") }
    var nextDate by remember { mutableStateOf(
        initial?.takeIf { it.nextAt > 0 }?.nextAt?.let { dayFmt.format(it) } ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var problem by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LogTitle(L.t(if (initial == null) "New maintenance" else "Edit maintenance"))
        ChoiceRow(VehicleLog.ITEMS.take(4).map { it to itemName(it) }, item) { item = it }
        ChoiceRow(VehicleLog.ITEMS.drop(4).map { it to itemName(it) }, item) { item = it }
        LogField(L.t("Date"), date) { date = it }
        LogField(L.t("Odometer (km)"), odo, numeric = true) { odo = it }
        LogField(L.t("Cost"), cost, numeric = true) { cost = it }
        LogField(L.t("Workshop"), shop) { shop = it }
        LogField(L.t("Next due at (km)"), nextKm, numeric = true) { nextKm = it }
        LogField(L.t("Next due on (date)"), nextDate) { nextDate = it }
        LogField(L.t("Note"), note) { note = it }
        problem?.let { Text(it, color = Color(0xFFE5484D), fontSize = 14.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogButton(L.t("Save"), primary = true) {
                val at = parseDate(date)
                val nextAt = if (nextDate.isBlank()) 0L else parseDate(nextDate)
                val row = VehicleLog.Maintenance(
                    id = initial?.id ?: VehicleLog.newId(),
                    item = item, at = at ?: 0L,
                    odoKm = parseNum(odo) ?: 0.0,
                    cost = parseNum(cost) ?: 0.0,
                    shop = shop.trim(),
                    nextKm = parseNum(nextKm) ?: 0.0,
                    nextAt = nextAt ?: 0L,
                    note = note.trim(),
                    vehicle = initial?.vehicle ?: "main",
                )
                problem = when {
                    at == null -> L.t("Check the date: dd/MM/yyyy")
                    nextDate.isNotBlank() && nextAt == null ->
                        L.t("Check the next date: dd/MM/yyyy")
                    else -> when (VehicleLog.maintenanceProblem(row)) {
                        "nextkm" -> L.t("The next due km must be ahead of this one")
                        "nextdate" -> L.t("The next due date must be after this one")
                        "missing" -> L.t("Check odometer and cost")
                        else -> null
                    }
                }
                if (problem == null) onSave(row)
            }
            LogButton(L.t("Cancel")) { onCancel() }
        }
    }
}

/** The whole log, for the phone's Vehicle destination. */
@Composable
fun VehicleLogSection(prefs: Prefs) {
    val c = LocalVw.current
    val ctx = LocalContext.current
    var log by remember { mutableStateOf(VehicleLog.load(prefs)) }
    var editingFuel by remember { mutableStateOf<VehicleLog.Fuel?>(null) }
    var addingFuel by remember { mutableStateOf(false) }
    var editingMaint by remember { mutableStateOf<VehicleLog.Maintenance?>(null) }
    var addingMaint by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    fun store(next: VehicleLog.Log) {
        log = next
        VehicleLog.save(prefs, next)
    }
    fun toast(text: String) = android.widget.Toast.makeText(
        ctx, text, android.widget.Toast.LENGTH_LONG).show()

    val exportJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) Thread {
            val ok = try {
                ctx.contentResolver.openOutputStream(uri)?.use {
                    it.write(VehicleLog.toJson(log).toByteArray()) } != null
            } catch (e: Throwable) { false }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                toast(L.t(if (ok) "Vehicle log exported"
                    else "Couldn't read that file")) }
        }.start()
    }
    val exportFuelCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) Thread {
            val ok = try {
                ctx.contentResolver.openOutputStream(uri)?.use {
                    it.write(VehicleLog.fuelCsv(log).toByteArray()) } != null
            } catch (e: Throwable) { false }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                toast(L.t(if (ok) "Vehicle log exported"
                    else "Couldn't read that file")) }
        }.start()
    }
    val exportMaintCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) Thread {
            val ok = try {
                ctx.contentResolver.openOutputStream(uri)?.use {
                    it.write(VehicleLog.maintenanceCsv(log).toByteArray()) } != null
            } catch (e: Throwable) { false }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                toast(L.t(if (ok) "Vehicle log exported"
                    else "Couldn't read that file")) }
        }.start()
    }
    val importer = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        Thread {
            val text = try {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()
                    ?.use { it.readText() }.orEmpty()
            } catch (e: Throwable) { "" }
            val next = when {
                text.trimStart().startsWith("{") -> {
                    val parsed = VehicleLog.parse(text)
                    if (parsed.fuel.isEmpty() && parsed.maintenance.isEmpty())
                        null else parsed
                }
                else -> VehicleLog.importCsv(text, log)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (next == null) toast(L.t("That file isn't a vehicle log"))
                else { store(next); toast(L.t("Vehicle log imported")) }
            }
        }.start()
    }

    val now = System.currentTimeMillis()
    val intervals = VehicleLog.intervals(log)
    val byGroup = VehicleLog.kmPerLitreByGroup(log)
    val monthFuel = log.fuel.filter { it.at >= VehicleLog.monthStart(now) }
        .sumOf { it.total }

    LogCard {
        LogTitle(L.t("Vehicle log"),
            L.t("Fill-ups and maintenance, on this phone and in the backup"))
        val last = intervals.lastOrNull()
        if (last != null) Text(
            L.t("Last consumption") + ": " + one(last.kmPerLitre) + " km/L · " +
                money(last.costPerKm) + "/km",
            color = c.text, fontSize = 15.sp)
        VehicleLog.fuelCostPerKm(log)?.let {
            Text(L.t("Fuel cost per km") + ": " + money(it) + "/km",
                color = c.text, fontSize = 15.sp)
        }
        Text(L.t("Fuel this month") + ": " + money(monthFuel),
            color = c.text, fontSize = 15.sp)
        Text(L.t("Total spent") + ": " +
            money(VehicleLog.totalFuelCost(log) +
                VehicleLog.totalMaintenanceCost(log)) +
            " (" + L.t("fuel") + " " + money(VehicleLog.totalFuelCost(log)) +
            " · " + L.t("maintenance") + " " +
            money(VehicleLog.totalMaintenanceCost(log)) + ")",
            color = c.text, fontSize = 15.sp)
        val petrolKmL = byGroup["petrol"]
        val ethanolKmL = byGroup["ethanol"]
        if (petrolKmL != null) Text(
            L.t("Petrol consumption") + ": " + one(petrolKmL) + " km/L",
            color = c.sub, fontSize = 14.sp)
        if (ethanolKmL != null) Text(
            L.t("Ethanol consumption") + ": " + one(ethanolKmL) + " km/L",
            color = c.sub, fontSize = 14.sp)
        if (petrolKmL != null && ethanolKmL != null && petrolKmL > 0) {
            val ratio = ethanolKmL / petrolKmL
            Text(L.t("Ethanol pays off below {0} of the petrol price",
                String.format(Locale("pt", "BR"), "%.0f%%", ratio * 100)),
                color = c.sub, fontSize = 14.sp)
        }
        for (kind in VehicleLog.FUELS) {
            VehicleLog.averagePrice(log, kind)?.let {
                Text(L.t("Average price") + " · " + fuelName(kind) + ": " +
                    money(it) + "/L", color = c.sub, fontSize = 14.sp)
            }
        }
        Bars(L.t("Consumption per fill-up (km/L)"),
            intervals.map { dayFmt.format(it.at) to it.kmPerLitre }) { one(it) }
        Bars(L.t("Price paid per litre"),
            VehicleLog.sortedFuel(log).map {
                dayFmt.format(it.at) to it.pricePerLitre }) { money(it) }
        Bars(L.t("Spend per month"),
            VehicleLog.monthly(log).map { it.first to it.second + it.third }) {
                money(it) }
    }

    LogCard {
        LogTitle(L.t("Fill-ups"))
        if (addingFuel || editingFuel != null) {
            FuelForm(editingFuel, log,
                onSave = { row ->
                    store(log.copy(fuel =
                        log.fuel.filter { it.id != row.id } + row))
                    addingFuel = false; editingFuel = null
                },
                onCancel = { addingFuel = false; editingFuel = null })
        } else {
            LogButton(L.t("Add fill-up"), primary = true) { addingFuel = true }
        }
        val consumptionByEnd = intervals.associateBy { it.endId }
        for (row in VehicleLog.sortedFuel(log).reversed()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(c.tile).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(dayFmt.format(row.at) + " · " + one(row.odoKm) + " km · " +
                    fuelName(row.fuel) + if (row.fullTank) " · " +
                    L.t("Full tank") else " · " + L.t("Partial"),
                    color = c.text, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold)
                Text(two(row.litres) + " L × " + money(row.pricePerLitre) +
                    " = " + money(row.total) +
                    if (row.station.isNotBlank()) " · " + row.station else "",
                    color = c.sub, fontSize = 14.sp)
                consumptionByEnd[row.id]?.let {
                    Text(L.t("Consumption") + ": " + one(it.kmPerLitre) +
                        " km/L (" + one(it.km) + " km)",
                        color = c.accent, fontSize = 14.sp)
                }
                if (row.note.isNotBlank())
                    Text(row.note, color = c.sub, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LogButton(L.t("Edit")) { editingFuel = row; addingFuel = false }
                    if (confirmDelete == row.id) {
                        LogButton(L.t("Delete for good")) {
                            store(log.copy(fuel =
                                log.fuel.filter { it.id != row.id }))
                            confirmDelete = null
                        }
                        LogButton(L.t("Keep")) { confirmDelete = null }
                    } else LogButton(L.t("Delete")) { confirmDelete = row.id }
                }
            }
        }
        if (log.fuel.isEmpty())
            Text(L.t("No fill-ups yet. Consumption appears after two full tanks."),
                color = c.sub, fontSize = 14.sp)
    }

    LogCard {
        LogTitle(L.t("Maintenance"),
            L.t("Next due first, by km or date"))
        if (addingMaint || editingMaint != null) {
            MaintenanceForm(editingMaint,
                onSave = { row ->
                    store(log.copy(maintenance =
                        log.maintenance.filter { it.id != row.id } + row))
                    addingMaint = false; editingMaint = null
                },
                onCancel = { addingMaint = false; editingMaint = null })
        } else {
            LogButton(L.t("Add maintenance"), primary = true) { addingMaint = true }
        }
        val due = VehicleLog.dueFirst(log, now)
        val rest = log.maintenance.filter { m -> due.none { it.id == m.id } }
            .sortedByDescending { it.at }
        for (row in due + rest) {
            val kmLeft = VehicleLog.kmLeft(row, log)
            val daysLeft = VehicleLog.daysLeft(row, now)
            val overdue = (kmLeft != null && kmLeft < 0) ||
                (daysLeft != null && daysLeft < 0)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(c.tile).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(itemName(row.item) + " · " + dayFmt.format(row.at) +
                    if (row.odoKm > 0) " · " + one(row.odoKm) + " km" else "",
                    color = c.text, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold)
                Text(money(row.cost) +
                    if (row.shop.isNotBlank()) " · " + row.shop else "",
                    color = c.sub, fontSize = 14.sp)
                if (row.nextKm > 0 || row.nextAt > 0) {
                    val parts = ArrayList<String>()
                    if (row.nextKm > 0) parts.add(
                        L.t("next at") + " " + one(row.nextKm) + " km" +
                            (kmLeft?.let { " (" +
                                (if (it < 0) L.t("{0} km overdue", one(-it))
                                 else L.t("{0} km left", one(it))) + ")" } ?: ""))
                    if (row.nextAt > 0) parts.add(
                        L.t("next on") + " " + dayFmt.format(row.nextAt) +
                            (daysLeft?.let { " (" +
                                (if (it < 0) L.t("{0} days overdue", (-it).toString())
                                 else L.t("{0} days left", it.toString())) + ")" } ?: ""))
                    Text(parts.joinToString(" · "),
                        color = if (overdue) Color(0xFFE5484D) else c.accent,
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                if (row.note.isNotBlank())
                    Text(row.note, color = c.sub, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LogButton(L.t("Edit")) { editingMaint = row; addingMaint = false }
                    if (confirmDelete == row.id) {
                        LogButton(L.t("Delete for good")) {
                            store(log.copy(maintenance =
                                log.maintenance.filter { it.id != row.id }))
                            confirmDelete = null
                        }
                        LogButton(L.t("Keep")) { confirmDelete = null }
                    } else LogButton(L.t("Delete")) { confirmDelete = row.id }
                }
            }
        }
        if (log.maintenance.isEmpty())
            Text(L.t("No maintenance yet."), color = c.sub, fontSize = 14.sp)
    }

    LogCard {
        LogTitle(L.t("Export and import"),
            L.t("The log also travels in the app backup"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogButton("JSON") { exportJson.launch("vehicle-log.json") }
            LogButton(L.t("Fill-ups CSV")) { exportFuelCsv.launch("fill-ups.csv") }
            LogButton(L.t("Maintenance CSV")) {
                exportMaintCsv.launch("maintenance.csv") }
        }
        LogButton(L.t("Import JSON or CSV")) {
            val tries = listOf(
                Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                    .addCategory(Intent.CATEGORY_OPENABLE),
                Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                    .addCategory(Intent.CATEGORY_OPENABLE),
            )
            var started = false
            for (i in tries) {
                if (started) break
                try { importer.launch(i); started = true }
                catch (e: Exception) { /* try the next picker */ }
            }
            if (!started) toast(L.t(
                "No app on this unit can pick a file (try installing a file manager)"))
        }
    }
}

// ------------------------------------------------------------------
// Monitoring: the reading menu, same level as Vehicle. Big cards,
// bigger charts, alerts and the timeline; registering is the quick
// form below, built for the petrol station: one tap per field.
// ------------------------------------------------------------------

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalVw.current
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(c.panel)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BigChoice(options: List<Pair<String, String>>, picked: String,
                      onPick: (String) -> Unit) {
    val c = LocalVw.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()) {
        for ((id, label) in options) {
            val on = id == picked
            Box(
                Modifier.weight(1f).height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) c.accent else c.tile)
                    .clickable { onPick(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) Color.White else c.text,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StepButtons(steps: List<Pair<String, Double>>, act: (Double) -> Unit) {
    val c = LocalVw.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()) {
        for ((label, delta) in steps) {
            Box(
                Modifier.weight(1f).height(48.dp)
                    .clip(RoundedCornerShape(12.dp)).background(c.tile)
                    .clickable { act(delta) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = c.text, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * The petrol-station form: odometer pre-filled with big steppers,
 * fuel in two big buttons, type only the total or only the litres
 * (the other follows from the price, pre-filled from the last
 * fill-up), full tank on by default, recent stations as chips.
 * Save is one big button; no station is fine.
 */
@Composable
fun QuickFuelForm(log: VehicleLog.Log,
                  onSave: (VehicleLog.Fuel) -> Unit, onCancel: () -> Unit) {
    val c = LocalVw.current
    var odo by remember { mutableStateOf(
        VehicleLog.suggestedOdo(log)?.let { one(it) } ?: "") }
    var kind by remember { mutableStateOf(VehicleLog.lastFuelKind(log)) }
    var price by remember { mutableStateOf(
        VehicleLog.lastPrice(log, kind)?.let { two(it) } ?: "") }
    var byTotal by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(true) }
    var station by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }

    val priceV = parseNum(price) ?: 0.0
    val amountV = parseNum(amount) ?: 0.0
    val litresV = if (byTotal)
        VehicleLog.litresFromTotal(amountV, priceV) ?: 0.0 else amountV
    val totalV = if (byTotal) amountV
        else VehicleLog.totalFromLitres(amountV, priceV) ?: 0.0

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LogTitle(L.t("I filled up"),
            L.t("Odometer, fuel and total: under 20 seconds"))
        LogField(L.t("Odometer (km)"), odo, numeric = true) { odo = it }
        StepButtons(listOf("−100" to -100.0, "−10" to -10.0,
            "+10" to 10.0, "+100" to 100.0)) { delta ->
            val now = (parseNum(odo) ?: 0.0) + delta
            odo = if (now > 0) one(now) else ""
        }
        BigChoice(listOf("petrol" to fuelName("petrol"),
            "ethanol" to fuelName("ethanol")), kind) { picked ->
            kind = picked
            VehicleLog.lastPrice(log, picked)?.let { price = two(it) }
        }
        ChoiceRow(listOf("petrol_plus" to fuelName("petrol_plus")), kind) {
            kind = it
            VehicleLog.lastPrice(log, it)?.let { p -> price = two(p) }
        }
        BigChoice(listOf("total" to L.t("Total paid"),
            "litres" to L.t("Litres")),
            if (byTotal) "total" else "litres") { byTotal = it == "total" }
        LogField(L.t(if (byTotal) "Total paid" else "Litres"),
            amount, numeric = true) { amount = it }
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(L.t("Price per litre") + ": " + money(priceV),
                color = c.text, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            LogButton("−0,01") {
                price = two((priceV - 0.01).coerceAtLeast(0.01)) }
            LogButton("+0,01") { price = two(priceV + 0.01) }
        }
        if (amountV > 0 && priceV > 0) Text(
            two(litresV) + " L × " + money(priceV) + " = " + money(totalV),
            color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp)).background(c.tile)
                .clickable { full = !full }.padding(14.dp)) {
            Switch(checked = full, onCheckedChange = { full = it })
            Text(L.t("Full tank"), color = c.text, fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold)
        }
        val stations = VehicleLog.recentStations(log, 3)
        if (stations.isNotEmpty()) ChoiceRow(
            stations.map { it to it }, station) {
            station = if (station == it) "" else it }
        LogField(L.t("Station"), station) { station = it }
        problem?.let { Text(it, color = Color(0xFFE5484D), fontSize = 14.sp) }
        Box(
            Modifier.fillMaxWidth().height(60.dp)
                .clip(RoundedCornerShape(16.dp)).background(c.accent)
                .clickable {
                    val row = VehicleLog.Fuel(
                        id = VehicleLog.newId(),
                        at = System.currentTimeMillis(),
                        odoKm = parseNum(odo) ?: 0.0,
                        fuel = kind, litres = litresV,
                        pricePerLitre = priceV, total = totalV,
                        station = station.trim(), fullTank = full, note = "",
                    )
                    problem = when (VehicleLog.fuelProblem(row, log.fuel)) {
                        "missing" -> L.t(
                            "Fill in odometer, litres, price and total")
                        "total" -> L.t(
                            "Litres × price does not match the total")
                        "odometer" -> L.t(
                            "That odometer goes backwards against the log")
                        else -> null
                    }
                    if (problem == null) onSave(row)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(L.t("Save"), color = Color.White, fontSize = 18.sp,
                fontWeight = FontWeight.Bold)
        }
        LogButton(L.t("Cancel")) { onCancel() }
    }
}

/** Quick maintenance: item chips, suggested km and next due. */
@Composable
fun QuickMaintenanceForm(log: VehicleLog.Log,
                         onSave: (VehicleLog.Maintenance) -> Unit,
                         onCancel: () -> Unit) {
    var item by remember { mutableStateOf("oil") }
    var odo by remember { mutableStateOf(
        VehicleLog.suggestedOdo(log)?.let { one(it) } ?: "") }
    var cost by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    val odoV = parseNum(odo) ?: 0.0
    val nextKm = VehicleLog.suggestedNextKm(log, item, odoV)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LogTitle(L.t("Quick maintenance"))
        ChoiceRow(VehicleLog.ITEMS.take(4).map { it to itemName(it) }, item) {
            item = it }
        ChoiceRow(VehicleLog.ITEMS.drop(4).map { it to itemName(it) }, item) {
            item = it }
        LogField(L.t("Odometer (km)"), odo, numeric = true) { odo = it }
        StepButtons(listOf("−100" to -100.0, "−10" to -10.0,
            "+10" to 10.0, "+100" to 100.0)) { delta ->
            val now = (parseNum(odo) ?: 0.0) + delta
            odo = if (now > 0) one(now) else ""
        }
        LogField(L.t("Cost"), cost, numeric = true) { cost = it }
        if (nextKm != null) Text(
            L.t("Next due suggested") + ": " + one(nextKm) + " km",
            color = LocalVw.current.accent, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold)
        problem?.let { Text(it, color = Color(0xFFE5484D), fontSize = 14.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogButton(L.t("Save"), primary = true) {
                val row = VehicleLog.Maintenance(
                    id = VehicleLog.newId(), item = item,
                    at = System.currentTimeMillis(), odoKm = odoV,
                    cost = parseNum(cost) ?: 0.0, shop = "",
                    nextKm = nextKm ?: 0.0, nextAt = 0L, note = "",
                )
                problem = when (VehicleLog.maintenanceProblem(row)) {
                    "nextkm" -> L.t("The next due km must be ahead of this one")
                    "missing" -> L.t("Check odometer and cost")
                    else -> null
                }
                if (problem == null) onSave(row)
            }
            LogButton(L.t("Cancel")) { onCancel() }
        }
    }
}

/** Monitoring on the phone: cards, alerts, charts and the timeline. */
@Composable
fun MonitoringSection(prefs: Prefs) {
    val c = LocalVw.current
    var log by remember { mutableStateOf(VehicleLog.load(prefs)) }
    var quickFuel by remember { mutableStateOf(false) }
    var quickMaint by remember { mutableStateOf(false) }
    var months by remember { mutableStateOf(6) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }

    fun store(next: VehicleLog.Log) {
        log = next
        VehicleLog.save(prefs, next)
    }

    val now = System.currentTimeMillis()
    val since = now - months * 30L * 86400000L
    val intervals = VehicleLog.intervals(log)
    val last = intervals.lastOrNull()
    val nextDue = VehicleLog.dueFirst(log, now).firstOrNull()
    val alerts = VehicleLog.alerts(log, now)

    Box(
        Modifier.fillMaxWidth().height(64.dp)
            .clip(RoundedCornerShape(18.dp)).background(c.accent)
            .clickable { quickFuel = !quickFuel },
        contentAlignment = Alignment.Center,
    ) {
        Text(L.t("I filled up"), color = Color.White, fontSize = 20.sp,
            fontWeight = FontWeight.Bold)
    }
    if (quickFuel) LogCard {
        QuickFuelForm(log,
            onSave = { row ->
                store(log.copy(fuel = log.fuel + row)); quickFuel = false },
            onCancel = { quickFuel = false })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LogButton(L.t("Quick maintenance")) { quickMaint = !quickMaint }
    }
    if (quickMaint) LogCard {
        QuickMaintenanceForm(log,
            onSave = { row ->
                store(log.copy(maintenance = log.maintenance + row))
                quickMaint = false },
            onCancel = { quickMaint = false })
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()) {
        StatCard(L.t("Next maintenance"),
            nextDue?.let { itemName(it.item) } ?: "—",
            Modifier.weight(1f))
        StatCard(L.t("Last consumption"),
            last?.let { one(it.kmPerLitre) + " km/L" } ?: "—",
            Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()) {
        StatCard(L.t("Cost per km this month"),
            VehicleLog.monthFuelCostPerKm(log, now)
                ?.let { money(it) + "/km" }
                ?: VehicleLog.fuelCostPerKm(log)
                    ?.let { money(it) + "/km" } ?: "—",
            Modifier.weight(1f))
        StatCard(L.t("Spend this month"),
            money(VehicleLog.monthSpend(log, now)), Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()) {
        StatCard(L.t("Estimated range"),
            VehicleLog.autonomyKm(log)?.let { one(it) + " km" } ?: "—",
            Modifier.weight(1f))
        StatCard(L.t("Total spent"),
            money(VehicleLog.totalFuelCost(log) +
                VehicleLog.totalMaintenanceCost(log)),
            Modifier.weight(1f))
    }

    if (alerts.isNotEmpty()) LogCard {
        LogTitle(L.t("Alerts"))
        for (alert in alerts) {
            Text(when (alert.code) {
                "due" -> L.t("Maintenance due soon") + ": " +
                    itemName(alert.item)
                "consumption" -> L.t("Consumption below your average") +
                    ": " + one(alert.value) + " km/L"
                else -> L.t("Price above your average") + ": " +
                    fuelName(alert.item) + " " + money(alert.value) + "/L"
            }, color = Color(0xFFE5484D), fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold)
        }
    }

    LogCard {
        LogTitle(L.t("Charts"))
        ChoiceRow(listOf("3" to L.t("3 months"), "6" to L.t("6 months"),
            "12" to L.t("12 months")), months.toString()) {
            months = it.toIntOrNull() ?: 6 }
        Bars(L.t("Consumption per fill-up (km/L)"),
            intervals.filter { it.at >= since }
                .map { dayFmt.format(it.at) to it.kmPerLitre }) { one(it) }
        Bars(L.t("Price paid per litre"),
            VehicleLog.sortedFuel(log).filter { it.at >= since }
                .map { dayFmt.format(it.at) to it.pricePerLitre }) { money(it) }
        Bars(L.t("Spend per month"),
            VehicleLog.monthly(log).takeLast(months)
                .map { it.first to it.second + it.third }) { money(it) }
        Bars(L.t("Cumulative spend"),
            VehicleLog.cumulativeMonthly(log).takeLast(months)) { money(it) }
        if (log.fuel.isEmpty() && log.maintenance.isEmpty())
            Text(L.t("No fill-ups yet. Consumption appears after two full tanks."),
                color = c.sub, fontSize = 14.sp)
    }

    LogCard {
        LogTitle(L.t("History"))
        ChoiceRow(listOf("all" to L.t("All"), "fuel" to L.t("Fill-ups"),
            "maint" to L.t("Maintenance")), filter) { filter = it }
        LogField(L.t("Search history"), query) { query = it }
        val q = query.trim().lowercase()
        val fuelRows = if (filter == "maint") emptyList() else log.fuel
            .filter { q.isEmpty() ||
                (it.station + " " + fuelName(it.fuel) + " " + it.note)
                    .lowercase().contains(q) }
            .map { it.at to (dayFmt.format(it.at) + " · " +
                fuelName(it.fuel) + " · " + two(it.litres) + " L · " +
                money(it.total) +
                if (it.station.isNotBlank()) " · " + it.station else "") }
        val maintRows = if (filter == "fuel") emptyList() else
            log.maintenance
                .filter { q.isEmpty() ||
                    (itemName(it.item) + " " + it.shop + " " + it.note)
                        .lowercase().contains(q) }
                .map { it.at to (dayFmt.format(it.at) + " · " +
                    itemName(it.item) + " · " + money(it.cost) +
                    if (it.shop.isNotBlank()) " · " + it.shop else "") }
        for ((_, line) in (fuelRows + maintRows)
            .sortedByDescending { it.first }.take(60)) {
            Text(line, color = c.text, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)).background(c.tile)
                    .padding(10.dp))
        }
        if (fuelRows.isEmpty() && maintRows.isEmpty())
            Text(L.t("Nothing here yet."), color = c.sub, fontSize = 14.sp)
    }
}

/** Car screen Monitoring: lean cards plus the quick fill-up, parked. */
@Composable
fun MonitoringCarSummary(prefs: Prefs) {
    val c = LocalVw.current
    var log by remember { mutableStateOf(VehicleLog.load(prefs)) }
    var quickOpen by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val last = VehicleLog.intervals(log).lastOrNull()
    val nextDue = VehicleLog.dueFirst(log, now).firstOrNull()

    LogCard {
        LogTitle(L.t("Monitoring"))
        if (nextDue != null) Text(
            L.t("Next maintenance") + ": " + itemName(nextDue.item),
            color = c.accent, fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold)
        if (last != null) Text(
            L.t("Last consumption") + ": " + one(last.kmPerLitre) + " km/L",
            color = c.text, fontSize = 15.sp)
        Text(L.t("Spend this month") + ": " +
            money(VehicleLog.monthSpend(log, now)),
            color = c.text, fontSize = 15.sp)
        VehicleLog.autonomyKm(log)?.let {
            Text(L.t("Estimated range") + ": " + one(it) + " km",
                color = c.text, fontSize = 15.sp)
        }
        if (quickOpen) {
            QuickFuelForm(log,
                onSave = { row ->
                    val next = log.copy(fuel = log.fuel + row)
                    log = next
                    VehicleLog.save(prefs, next)
                    quickOpen = false
                },
                onCancel = { quickOpen = false })
        } else {
            Box(
                Modifier.fillMaxWidth().height(56.dp)
                    .clip(RoundedCornerShape(14.dp)).background(c.accent)
                    .clickable { quickOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(L.t("I filled up"), color = Color.White,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Home-screen shortcut: one big "I filled up" button over the map
 * (shown by the caller only with no route running) opening the
 * quick form full-screen; saving returns straight to the map.
 */
@Composable
fun QuickFuelHome(prefs: Prefs, modifier: Modifier = Modifier) {
    val c = LocalVw.current
    var open by remember { mutableStateOf(false) }
    var log by remember { mutableStateOf(VehicleLog.load(prefs)) }
    if (open) {
        Box(
            Modifier.fillMaxSize().background(c.bg).padding(16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp)).background(c.panel)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickFuelForm(log,
                    onSave = { row ->
                        val next = log.copy(fuel = log.fuel + row)
                        log = next
                        VehicleLog.save(prefs, next)
                        open = false
                    },
                    onCancel = { open = false })
            }
        }
    } else {
        Box(
            modifier.height(56.dp)
                .clip(RoundedCornerShape(28.dp)).background(c.accent)
                .clickable {
                    log = VehicleLog.load(prefs)
                    open = true
                }.padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(L.t("I filled up"), color = Color.White, fontSize = 17.sp,
                fontWeight = FontWeight.Bold)
        }
    }
}

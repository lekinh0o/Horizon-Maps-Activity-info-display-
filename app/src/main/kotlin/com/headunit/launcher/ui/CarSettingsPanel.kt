package com.headunit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.headunit.launcher.ImportedVehicle
import com.headunit.launcher.L
import com.headunit.launcher.NavEngine
import com.headunit.launcher.PreferenceKeys
import com.headunit.launcher.carSpeedSpot
import com.headunit.launcher.setCarSpeedSpot
import com.headunit.launcher.car.CarLayout

/**
 * The car's quick settings as a card over the map (on cars that pass taps on to the app): three pages down the side, with
 * switches, choices to tap and - / + steppers.
 * Android Auto's own list (CarSettingsScreen) could only be one long list of rows to tap through, which went back to the top
 * after each tap; it's still what a car without taps gets. Both change the same settings.
 */
object CarSettingsCard {
    var open by mutableStateOf(false)
    /** The page showing (kept while the car is connected, so it reopens where it was left). */
    internal var page by mutableIntStateOf(0)
    /** The driver's display tab showing on the Display page (kept while connected, like the page). */
    internal var driverTab by mutableStateOf("map")
    internal var scroll: ((Float) -> Unit)? = null

    /** A drag on the car screen while the card is open; true when the card took it. */
    fun scrollBy(dy: Float): Boolean {
        if (!open) return false
        scroll?.invoke(dy)
        return true
    }
}

@Composable
internal fun CarSettingsPanel(engine: NavEngine, actions: CarActions, small: Boolean, modifier: Modifier = Modifier) {
    val c = LocalVw.current
    val prefs = engine.prefs
    val page = CarSettingsCard.page
    val driverTabPref = CarSettingsCard.driverTab
    val listState = rememberLazyListState()
    DisposableEffect(Unit) {
        CarSettingsCard.scroll = { dy -> listState.dispatchRawDelta(dy) }
        onDispose { CarSettingsCard.scroll = null }
    }
    LaunchedEffect(page) { listState.scrollToItem(0) }
    val guiding = engine.route != null && !engine.previewing
    val reroute = { engine.rerouteForSettings() }
    // (solid even with glass panels on: it's a list to read, over most of the map)
    Column(modifier.panel(12.dp, Look.PanelShape, c.surface.copy(alpha = 1f)).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // the title, and the round ✕ in the corner, as the app's panels
        Row(Modifier.fillMaxWidth().height(if (small) 44.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(L.t("Settings"), color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Box(Modifier.size(if (small) 42.dp else 48.dp).clip(btnShape(LocalVw.current.rich, if (small) 42.dp else 48.dp)).background(c.tile).carTap("st-back") { actions.closeSettings() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, L.t("Close"), tint = c.text, modifier = Modifier.size(24.dp))
            }
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(if (small) 112.dp else 140.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf(L.t("Driving"), L.t("Map"), L.t("Display")).forEachIndexed { i, name ->
                    Row(Modifier.fillMaxWidth().height(if (small) 44.dp else 52.dp).clip(RoundedCornerShape(12.dp)).carTap("st-tab$i") { CarSettingsCard.page = i },
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(24.dp).clip(RoundedCornerShape(2.dp)).background(if (page == i) c.accent else Color.Transparent))
                        Text(name, color = if (page == i) c.accent else c.text, fontSize = 17.sp, fontWeight = if (page == i) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(start = 6.dp), state = listState, verticalArrangement = Arrangement.spacedBy(if (small) 4.dp else 8.dp)) {
                when (page) {
                    // ---- Driving: the route, what it avoids and the voice
                    0 -> {
                        if (guiding) item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SetButton("st-end", L.t("End route"), Bad, Color.White) { engine.endRoute(); actions.closeSettings() }
                                SetButton("st-over", L.t("Route overview"), c.tile, c.text) { engine.overview(); actions.closeSettings() }
                                SetButton("st-alts", L.t("Other routes"), c.tile, c.text) { actions.closeSettings(); actions.otherRoutes() }
                                SetButton("st-stops", L.t("Stops"), c.tile, c.text) { actions.closeSettings(); actions.stops() }
                            }
                        }
                        item {
                            val sm = prefs.i(PreferenceKeys.SOUND_MODE, if (prefs.b(PreferenceKeys.VOICE, true)) 0 else 2).coerceIn(0, 2)
                            SetChoice("st-snd", L.t("Voice guidance"), listOf("0" to L.t("All"), "1" to L.t("Alerts only"), "2" to L.t("Off")), sm.toString()) { prefs.put(PreferenceKeys.SOUND_MODE, it.toInt()) }
                        }
                        item {
                            engine.piperRefresh()
                            SetSwitch("st-piper", L.t("Neural voice (Piper)"), when (com.headunit.launcher.PiperVoice.state(prefs.piperVoiceId())) {
                                "ready" -> L.t("Voice ready")
                                "downloading" -> L.t("Downloading voice… {0}%", com.headunit.launcher.PiperVoice.progress)
                                "error" -> L.t("Download failed — try again")
                                else -> L.t("Voice not downloaded yet")
                            }, prefs.b(PreferenceKeys.VOICE_PIPER, false)) { prefs.put(PreferenceKeys.VOICE_PIPER, it) }
                        }
                        item {
                            SetChoice("st-pipervoice", L.t("Neural voice"),
                                com.headunit.launcher.PiperVoice.voices.map { it.id to it.label },
                                prefs.piperVoiceId(),
                                L.t("Faber, Cadu, Edresson and Jeff are Brazilian Portuguese; Tugão is European Portuguese")) {
                                prefs.put(PreferenceKeys.VOICE_PIPER_VOICE, it)
                            }
                        }
                        item {
                            val v = prefs.piperSpeedPct()
                            SetStepper("st-piperspeed", L.t("Neural voice speed"), "$v%",
                                { prefs.put(PreferenceKeys.VOICE_PIPER_SPEED, (v - 5).coerceAtLeast(70)) },
                                { prefs.put(PreferenceKeys.VOICE_PIPER_SPEED, (v + 5).coerceAtMost(130)) })
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                when (com.headunit.launcher.PiperVoice.state(prefs.piperVoiceId())) {
                                    "ready" -> {
                                        SetButton("st-piper-test", L.t("Test"), c.accent, Color.White) { prefs.put(PreferenceKeys.VOICE_PIPER, true); engine.testVoice() }
                                        SetButton("st-piper-rm", L.t("Remove voice"), c.tile, c.text) { engine.piperRemove() }
                                    }
                                    "downloading" -> SetButton("st-piper-wait", L.t("Downloading…"), c.tile, c.text) { }
                                    else -> SetButton("st-piper-dl", L.t("Download voice"), c.accent, Color.White) { engine.piperDownload() }
                                }
                            }
                        }
                        item { SetSwitch("st-mw", L.t("Avoid motorways"), "", prefs.b("avoid_motorway", false)) { prefs.put("avoid_motorway", it); reroute() } }
                        item { SetSwitch("st-toll", L.t("Avoid toll roads"), "", prefs.b("avoid_toll", false)) { prefs.put("avoid_toll", it); reroute() } }
                        item { SetSwitch("st-ferry", L.t("Avoid ferries"), "", prefs.b("avoid_ferry", false)) { prefs.put("avoid_ferry", it); reroute() } }
                        item { SetSwitch("st-train", L.t("Avoid car trains"), "", prefs.b(PreferenceKeys.AVOID_TRAIN, false)) { prefs.put(PreferenceKeys.AVOID_TRAIN, it); reroute() } }
                    }
                    // ---- Map: how it's drawn and what's on it
                    1 -> {
                        item { SetChoice("st-view", L.t("View"), listOf("3d" to "3D", "2d" to "2D"), if (engine.tilt3d) "3d" else "2d") { if ((it == "3d") != engine.tilt3d) engine.toggleTilt() } }
                        item {
                            SetChoice("st-north", L.t("Map direction"), listOf("turn" to L.t("Turns with you"), "north" to L.t("North up")), if (engine.northUp) "north" else "turn") {
                                if ((it == "north") != engine.northUp) engine.toggleNorthUp()
                            }
                        }
                        item {
                            SetChoice("st-theme", L.t("Day and night"), listOf("car" to L.t("Car"), "sun" to L.t("Sun"), "phone" to L.t("Phone"), "day" to L.t("Day"), "night" to L.t("Night"), "dusk" to L.t("Dusk")),
                                prefs.s(PreferenceKeys.CARTHEME, "car")) { prefs.put(PreferenceKeys.CARTHEME, it); actions.themeChanged() }
                        }
                        item { SetSwitch("st-cams", L.t("Speed cameras"), L.t("Show and warn"), prefs.b("cameras", true)) { prefs.put("cameras", it) } }
                        item { SetSwitch("st-sig", L.t("Traffic lights"), L.t("On your route"), prefs.b("signals", true)) { prefs.put("signals", it) } }
                        item {
                            val v = prefs.i(PreferenceKeys.CAR_ARROW_SIZE, 100).coerceIn(30, 180)
                            SetStepper("st-arrow", L.t("Arrow size"), "$v%", { prefs.put(PreferenceKeys.CAR_ARROW_SIZE, (v - 10).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CAR_ARROW_SIZE, (v + 10).coerceAtMost(180)) })
                        }
                        item {
                            SetSwitch("st-side", L.t("Keep the arrow to the side"), L.t("When the cards fold away, instead of moving to the middle"), prefs.b(PreferenceKeys.ARROW_SIDE, false)) { prefs.put(PreferenceKeys.ARROW_SIDE, it) }
                        }
                    }
                    // ---- Display: sizes and where things sit on the car screen
                    else -> {
                        item {
                            val v = prefs.i(PreferenceKeys.CARSCALE, 100).coerceIn(40, 300)
                            SetStepper("st-scale", L.t("Overall size"), "$v%" + (prefs.i(PreferenceKeys.CARSCALE_MAX, 0).takeIf { it in 100..299 && v > it }?.let { " (" + L.t("Up to {0}% fits this car's screen", it) + ")" } ?: ""), { prefs.put(PreferenceKeys.CARSCALE, (v - 10).coerceAtLeast(40)) }, { prefs.put(PreferenceKeys.CARSCALE, (v + 10).coerceAtMost(300)) })
                        }
                        item {
                            val opts = listOf("bl" to L.t("Bottom left"), "br" to L.t("Bottom right"), "middle" to L.t("Under turn"), "top" to L.t("Top right"))
                            SetChoice("st-sppos", L.t("Speedometer"), opts, prefs.carSpeedSpot()) { prefs.setCarSpeedSpot(it) }
                        }
                        item {
                            SetChoice("st-spst", L.t("Speedometer style"), listOf("app" to L.t("Same as the app"), "compact" to L.t("Compact")), prefs.s(PreferenceKeys.CAR_SPEED_STYLE, "app")) {
                                prefs.put(PreferenceKeys.CAR_SPEED_STYLE, it)
                            }
                        }
                        item { SetSwitch("st-swap", L.t("Big speed limit sign"), L.t("Swaps them round: the limit sign big, your speed small beside it"), prefs.b(PreferenceKeys.SPEED_SWAP, false)) { prefs.put(PreferenceKeys.SPEED_SWAP, it) } }
                        item {
                            SetChoice("st-clock", L.t("Clock"), listOf("auto" to L.t("Automatic"), "24" to L.t("24-hour"), "12" to L.t("12-hour")), prefs.s(PreferenceKeys.CLOCK, "auto")) { prefs.put(PreferenceKeys.CLOCK, it) }
                        }
                        item { SetSwitch("st-mapui", L.t("Search bar and places on the map"), L.t("Off for a car with a rotary knob: the full map, with Search, Home and Work under Places (★)"), prefs.b(PreferenceKeys.CAR_MAPUI, true)) { prefs.put(PreferenceKeys.CAR_MAPUI, it) } }
                        item { SetSwitch("st-soundbtn", L.t("Sound button on the map"), L.t("Off leaves more room for Recent places"), prefs.b(PreferenceKeys.CAR_SOUND_BTN, true)) { prefs.put(PreferenceKeys.CAR_SOUND_BTN, it) } }
                        item { SetSwitch("st-home", L.t("Home button"), L.t("Under the search bar"), prefs.b(PreferenceKeys.HOME_BTN, true)) { prefs.put(PreferenceKeys.HOME_BTN, it) } }
                        item { SetSwitch("st-work", L.t("Work button"), L.t("Under the search bar"), prefs.b(PreferenceKeys.WORK_BTN, true)) { prefs.put(PreferenceKeys.WORK_BTN, it) } }
                        item { SetSwitch("st-cargps", L.t("Use the car's GPS"), L.t("Off uses only the phone's GPS for your position and direction. Try off if the arrow turns sideways or lags behind"), prefs.b(PreferenceKeys.CAR_GPS, true)) { prefs.put(PreferenceKeys.CAR_GPS, it) } }
                        // ---- Driver's display: grouped the same way as the phone's Settings (Map, Car and arrow,
                        // Turn card, Route, Alerts), on the same preferences. Map style, 3D, zoom, tilt,
                        // positions and sizes all apply straight away.
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Driver's display"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Map, car, turn card and alerts in the instrument cluster"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val cluster = prefs.b(PreferenceKeys.CLUSTER_MAP, true)
                        // Immersive HUD is a profile of its own: while it is on, only its own
                        // controls show and classic's stay hidden and untouched for its return
                        val stylesInUse = prefs.clusterStylesInUse()
                        val hud = "hud" in stylesInUse
                        val classicInUse = "classic" in stylesInUse
                        // Arrow HUD: black, no map, the next turn alone; the other styles'
                        // map controls are hidden while it is on, untouched
                        val arrowHud = "arrow" in stylesInUse
                        val clusterFull = prefs.clusterEffectiveDetail() == "full"
                        val clusterDetailOn = prefs.s(PreferenceKeys.CLUSTER_DETAIL, "lite") == "full"
                        // the one zoom value, including the old Closer/Normal/Further choice until it is folded
                        // in (each old step was 0.7 of a level); shown in small steps, not hundredths
                        val zoomTotal = (prefs.i(PreferenceKeys.CLUSTER_ZOOM, 0).coerceIn(-2, 1) * 70 +
                            prefs.i(PreferenceKeys.CLUSTER_ZOOM_FINE, 0).coerceIn(-290, 320)).coerceIn(-290, 320)
                        val cardAnchor = prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct")
                        item { SetSwitch("st-clu", L.t("Show map"), L.t("On cars that offer it; applies when Android Auto reconnects"), cluster) { prefs.put(PreferenceKeys.CLUSTER_MAP, it) } }
                        if (cluster) item {
                            SetChoice("st-cluvstyle", L.t("Visual style"), listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD"),
                                prefs.s(PreferenceKeys.CLUSTER_VISUAL_STYLE, "classic"),
                                L.t("Arrow HUD: the Polo breathing with no route, the big arrow while guiding")) { prefs.put(PreferenceKeys.CLUSTER_VISUAL_STYLE, it) }
                        }
                        if (cluster) item { SetSwitch("st-cluauto", L.t("Style by day and night"),
                            L.t("The driver's display wears one style by day and another by night, following the main screen's day and night"),
                            prefs.clusterAutoStyle()) { prefs.put(PreferenceKeys.CLUSTER_AUTO_STYLE, it) } }
                        if (cluster && prefs.clusterAutoStyle()) item {
                            SetChoice("st-cludaystyle", L.t("Day style"),
                                listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD"),
                                prefs.clusterDayStyle()) { prefs.put(PreferenceKeys.CLUSTER_DAY_STYLE, it) }
                        }
                        if (cluster && prefs.clusterAutoStyle()) item {
                            SetChoice("st-clunightstyle", L.t("Night style"),
                                listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD"),
                                prefs.clusterNightStyle()) { prefs.put(PreferenceKeys.CLUSTER_NIGHT_STYLE, it) }
                        }
                        if (cluster && (hud || arrowHud)) item {
                            SetChoice("st-cluhudcol", L.t("HUD colour"), listOf(
                                "#FF9E00" to L.t("Orange"), "#FFC400" to L.t("Amber"), "#FF4D5E" to L.t("Red"),
                                "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"), "#4C8DFF" to L.t("Blue"),
                                "#22D3EE" to L.t("Cyan"), "#1FC7A6" to L.t("Teal"), "#3DDC84" to L.t("Green"),
                                "#F2F2F6" to L.t("White")),
                                prefs.clusterHudColour()) { prefs.put(PreferenceKeys.CLUSTER_HUD_COLOUR, it) }
                        }
                        if (cluster) item {
                            SetChoice("st-clut", L.t("Text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                                prefs.i(PreferenceKeys.CLUSTER_TEXT, 0).coerceIn(-1, 2).toString()) { prefs.put(PreferenceKeys.CLUSTER_TEXT, it.toInt()) }
                        }
                        // custom map dimensions in px, up here with Show map and the visual
                        // style rather than buried on the Map tab: off is automatic; a size
                        // stored before this switch existed is born on, kept as it was;
                        // turning off keeps the stored size for when it comes back on
                        if (cluster) item { SetSwitch("st-clumapdims", L.t("Custom dimensions"),
                            L.t("Set the driver map size in pixels; off is automatic"),
                            prefs.clusterMapDimsOn()) {
                            if (it) {
                                if (prefs.clusterMapW() == 0) prefs.put(PreferenceKeys.CLUSTER_MAP_W, 1010)
                                if (prefs.clusterMapH() == 0) prefs.put(PreferenceKeys.CLUSTER_MAP_H, 376)
                            }
                            prefs.put(PreferenceKeys.CLUSTER_MAP_DIMS, it)
                        } }
                        if (cluster && prefs.clusterMapDimsOn()) item {
                            val v = if (prefs.clusterMapW() == 0) 1010 else prefs.clusterMapW()
                            SetStepper("st-clumapw", L.t("Map width"), "$v px", { prefs.put(PreferenceKeys.CLUSTER_MAP_W, (v - 10).coerceAtLeast(400)) }, { prefs.put(PreferenceKeys.CLUSTER_MAP_W, (v + 10).coerceAtMost(1440)) })
                        }
                        if (cluster && prefs.clusterMapDimsOn()) item {
                            val v = if (prefs.clusterMapH() == 0) 376 else prefs.clusterMapH()
                            SetStepper("st-clumaph", L.t("Map height"), "$v px", { prefs.put(PreferenceKeys.CLUSTER_MAP_H, (v - 10).coerceAtLeast(200)) }, { prefs.put(PreferenceKeys.CLUSTER_MAP_H, (v + 10).coerceAtMost(540)) })
                        }
                        if (cluster) item { SetSwitch("st-cluarrival", L.t("Destination address on arrival"),
                            L.t("The number and street in the last 500 m, to check against the houses"),
                            prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) { prefs.put(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, it) } }
                        // the driver's display groups are tabs, as on the phone: only the
                        // tabs that hold something in the style picked, one showing at a time
                        val driverTabs = buildList {
                            if (cluster) {
                                // Arrow HUD alone has no map (breathing Polo waiting, big
                                // arrow guiding): no Map or Places tab, as on the phone
                                if (classicInUse || hud) add("map" to L.t("Map"))
                                if (arrowHud) add("arrow" to L.t("Arrow"))
                                if (classicInUse || hud) add("places" to L.t("Places"))
                                if (classicInUse || hud) {
                                    add("light" to L.t("Light & 3D"))
                                    add("car" to L.t("Car and arrow"))
                                    add("card" to L.t("Turn card"))
                                    add("route" to L.t("Route"))
                                }
                                add("alerts" to L.t("Alerts"))
                            }
                        }
                        val driverTab = if (driverTabs.any { it.first == driverTabPref }) driverTabPref
                            else driverTabs.firstOrNull()?.first ?: "map"
                        if (cluster) item {
                            // four to a row, as the wide choices below: seven tabs in one row
                            // would squeeze every label to nothing on this panel
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (row in driverTabs.chunked(4)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        for ((id, label) in row) {
                                            val on = id == driverTab
                                            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(50))
                                                .background(if (on) c.accent else c.tile)
                                                .carTap("st-clutab-$id") { CarSettingsCard.driverTab = id }
                                                .padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                                Text(label, color = if (on) Color.White else c.text, fontSize = 13.sp,
                                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        repeat(4 - row.size) { Box(Modifier.weight(1f).height(40.dp)) }
                                    }
                                }
                            }
                        }
                        if (driverTab == "map") {
                            item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Map"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("Map style and 3D changes apply straight away, like zoom and tilt."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && hud) item {
                                val v = (prefs.clusterHudZoomFine() / 5f).roundToInt().coerceIn(-58, 64)
                                SetStepper("st-cluhudzoom", L.t("Immersive HUD zoom"), (if (v > 0) "+" else "") + "$v",
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ZOOM_FINE, ((v - 1) * 5).coerceAtLeast(-290)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ZOOM_FINE, ((v + 1) * 5).coerceAtMost(320)) })
                            }
                            if (cluster && hud) item {
                                val v = prefs.clusterHudPitch()
                                SetStepper("st-cluhudpitch", L.t("Immersive HUD tilt"), "$v°",
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_PITCH, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_PITCH, (v + 5).coerceAtMost(75)) })
                            }
                            if (cluster && hud) item {
                                val v = prefs.clusterHudAlpha()
                                SetStepper("st-cluhudalpha", L.t("Immersive HUD transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && hud) item { SetSwitch("st-cluhudlamps", L.t("Street lamps in Immersive HUD"),
                                L.t("Mostly seen at night"),
                                prefs.clusterHudLamps()) { prefs.put(PreferenceKeys.CLUSTER_HUD_LAMPS, it) } }
                            if (cluster && classicInUse) item {
                                SetChoice("st-clucols", L.t("Colours"), listOf("follow" to L.t("Follow main screen"), "mapbox" to L.t("Mapbox"),
                                    "horizon" to L.t("Horizon"), "twilight" to L.t("Twilight"), "faded" to L.t("Faded"),
                                    "grey" to L.t("Grey"), "ember" to L.t("Ember"), "mono" to L.t("Mono Night"),
                                    "forest" to L.t("Forest"), "arctic" to L.t("Arctic"), "contrast" to L.t("High Contrast"),
                                    "sepia" to L.t("Sepia"), "neon" to L.t("Neon"), "pastel" to L.t("Pastel"),
                                    "car" to L.t("Match my car"), "custom" to L.t("Custom")),
                                    prefs.clusterColoursChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_COLOURS, it) }
                            }
                            if (cluster && classicInUse) item {
                                SetChoice("st-clufont", L.t("Font"), listOf("follow" to L.t("Follow main screen"), "standard" to L.t("Standard")) +
                                    com.headunit.launcher.MAP_FONTS.map { it to it },
                                    prefs.clusterFontChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_FONT, it) }
                            }
                            if (cluster && classicInUse) item {
                                SetChoice("st-clusrc", L.t("Map source"), listOf("follow" to L.t("Follow main screen"), "mapbox" to L.t("Mapbox"),
                                    "tomtom" to L.t("TomTom"), "osm" to L.t("OpenStreetMap")),
                                    prefs.clusterSourceChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_SOURCE, it) }
                            }
                            if (cluster && classicInUse) item {
                                SetChoice("st-cludet", L.t("Map detail"), listOf("follow" to L.t("Follow main screen"), "full" to L.t("Full 3D"),
                                    "lite" to L.t("Lite"), "lightest" to L.t("Lightest")),
                                    prefs.clusterDetailChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_DETAIL, it) }
                            }
                            // only while the detail ceiling above is Full 3D: under Lite/Lightest this switch
                            // could not change anything on the map, so it is not shown at all
                            if (cluster && classicInUse && prefs.clusterDetailCeiling() == "full") item { SetSwitch("st-cludetail", L.t("3D detail"), L.t("Buildings and objects with height; needs Full 3D in the map detail above"),
                                clusterDetailOn) { prefs.put(PreferenceKeys.CLUSTER_DETAIL, if (it) "full" else "lite") } }
                            if (cluster && classicInUse && clusterFull) item { SetSwitch("st-clubld", L.t("Buildings"), "",
                                prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true)) { prefs.put(PreferenceKeys.CLUSTER_BUILDINGS, it) } }
                            // Mapbox Standard draws the 3D trees; TomTom/OpenStreetMap have none to switch
                            if (cluster && classicInUse && clusterFull && prefs.clusterSource() == "mapbox") item { SetSwitch("st-clutree", L.t("Trees"), "",
                                prefs.b(PreferenceKeys.CLUSTER_TREES, true)) { prefs.put(PreferenceKeys.CLUSTER_TREES, it) } }
                            if (cluster && classicInUse && clusterFull) item { SetSwitch("st-clulamp", L.t("Street lamps"), L.t("Mostly seen at night"),
                                prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)) { prefs.put(PreferenceKeys.CLUSTER_LAMPS, it) } }
                            if (cluster && classicInUse && clusterFull) item { SetSwitch("st-cluextra", L.t("Map details"), L.t("Facades and landmarks need Buildings on; also paths and street furniture"),
                                prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)) { prefs.put(PreferenceKeys.CLUSTER_EXTRAS, it) } }
                            if (cluster && classicInUse) item {
                                val v = (zoomTotal / 5f).roundToInt().coerceIn(-58, 64)
                                SetStepper("st-cluzfine", L.t("Zoom"), (if (v > 0) "+" else "") + "$v",
                                    { prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, ((v - 1) * 5).coerceAtLeast(-290)); prefs.put(PreferenceKeys.CLUSTER_ZOOM, 0) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, ((v + 1) * 5).coerceAtMost(320)); prefs.put(PreferenceKeys.CLUSTER_ZOOM, 0) })
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
                                SetStepper("st-cludpitch", L.t("Tilt"), "$v°", { prefs.put(PreferenceKeys.CLUSTER_PITCH, (v - 5).coerceAtLeast(0)) }, { prefs.put(PreferenceKeys.CLUSTER_PITCH, (v + 5).coerceAtMost(75)) })
                            }
                            // places from OpenStreetMap as generic icons on this display's map, each kind
                            // its own switch; petrol starts off (the map draws its own petrol icons)
                        }
                        if (driverTab == "arrow") {
                            if (cluster && arrowHud) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text("Arrow HUD", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("The big arrow on the driver's display while guiding"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowHudWH().first
                                SetStepper("st-cluarroww", L.t("Arrow HUD arrow width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowHudWH().second
                                SetStepper("st-cluarrowh", L.t("Arrow HUD arrow height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowpos", L.t("Arrow HUD arrow position"),
                                    prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PX, 0), prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_PY, 0)
                                    })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowHudTilt()
                                SetStepper("st-cluarrowtilt", L.t("Arrow HUD arrow tilt"), "$v°",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_TILT, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_TILT, (v + 5).coerceAtMost(60)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowDistWH().first
                                SetStepper("st-cluarrowdistw", L.t("Arrow HUD distance width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowDistWH().second
                                SetStepper("st-cluarrowdisth", L.t("Arrow HUD distance height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowdistpos", L.t("Arrow HUD distance position"),
                                    prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PX, 0), prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_PY, 0)
                                    })
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowtotal", L.t("Arrow HUD trip place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    prefs.clusterArrowTotalPos()) { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_POS, it) }
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowtotalpos", L.t("Arrow HUD trip position"),
                                    prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PX, 0), prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_PY, 0)
                                    })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowTotalWH().first
                                SetStepper("st-cluarrowtotalw", L.t("Arrow HUD trip width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowTotalWH().second
                                SetStepper("st-cluarrowtotalh", L.t("Arrow HUD trip height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud && prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) item {
                                SetNudgeArrows("st-cluarrowaddrpos", L.t("Arrow HUD address position"),
                                    prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PX, 0), prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_PY, 0)
                                    })
                            }
                            if (cluster && arrowHud && prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) item {
                                val v = prefs.clusterArrowAddrWH().first
                                SetStepper("st-cluarrowaddrw", L.t("Arrow HUD address width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud && prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) item {
                                val v = prefs.clusterArrowAddrWH().second
                                SetStepper("st-cluarrowaddrh", L.t("Arrow HUD address height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_H, (v + 5).coerceAtMost(200)) })
                            }
                            // the breathing Polo while no route guides: colour, size and
                            // place as the other elements'. The colour is the car colour
                            // itself, picked right here where the Polo is (it used to live
                            // only in the classic Car tab, so in Arrow HUD there was
                            // nowhere to choose it)
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpolocolour", L.t("Polo colour"),
                                    listOf("#F4F5F7" to L.t("White"), "#B9BEC8" to L.t("Silver"), "#7A808C" to L.t("Grey"), "#3E434D" to L.t("Graphite"), "#2A2D34" to L.t("Black"), "#1E2A4A" to L.t("Navy"),
                                        "#2F6BDF" to L.t("Blue"), "#5FB3E8" to L.t("Sky blue"), "#1FA39A" to L.t("Teal"), "#2E8B57" to L.t("Green"), "#6E8B3D" to L.t("Olive"), "#F2C230" to L.t("Yellow"),
                                        "#F07C28" to L.t("Orange"), "#D7263D" to L.t("Red"), "#8E1B2E" to L.t("Burgundy"), "#7B4FC9" to L.t("Purple"), "#E86FA8" to L.t("Pink"), "#C9A27A" to L.t("Champagne"), "#6B4A35" to L.t("Brown")),
                                    prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7"),
                                    L.t("Polo model by Ddiaz Design (CC BY-NC-SA)"))
                                { prefs.put(PreferenceKeys.CAR_COLOUR, it) }
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowPoloSize()
                                SetStepper("st-cluarrowpolosize", L.t("Polo size"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_SIZE, (v - 5).coerceAtLeast(50)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_SIZE, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowPoloBreath()
                                SetStepper("st-cluarrowpolobreath", L.t("Polo breathing size"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_BREATH, (v - 10).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_BREATH, (v + 10).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowPoloAngle()
                                SetStepper("st-cluarrowpoloangle", L.t("Polo view angle"), "$v°",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_ANGLE, (v + 350) % 360) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_ANGLE, (v + 10) % 360) })
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpolocam", L.t("Polo camera height"),
                                    listOf("0" to L.t("Low"), "1" to L.t("Usual"), "2" to L.t("High")),
                                    prefs.clusterArrowPoloCam().toString(),
                                    L.t("How high the camera looks at the breathing Polo")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_CAM, it.toInt()) }
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpolohead", L.t("Polo headlight"),
                                    listOf("auto" to L.t("Automatic"), "on" to L.t("On"), "off" to L.t("Off"),
                                        "breath" to L.t("Breathing")),
                                    prefs.clusterArrowPoloLight(PreferenceKeys.CLUSTER_ARROW_POLO_HEADLIGHT),
                                    L.t("Automatic lights every light by night and only the DRL by day")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_HEADLIGHT, it) }
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowPoloLightPct(PreferenceKeys.CLUSTER_ARROW_POLO_HEAD_PCT)
                                SetStepper("st-cluarrowpoloheadpct", L.t("Polo headlight intensity"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_HEAD_PCT, (v - 10).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_HEAD_PCT, (v + 10).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpolodrl", L.t("Polo DRL"),
                                    listOf("auto" to L.t("Automatic"), "on" to L.t("On"), "off" to L.t("Off")),
                                    prefs.clusterArrowPoloLight(PreferenceKeys.CLUSTER_ARROW_POLO_DRL),
                                    L.t("The daytime running light, independent of the headlight")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_DRL, it) }
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowPoloLightPct(PreferenceKeys.CLUSTER_ARROW_POLO_DRL_PCT)
                                SetStepper("st-cluarrowpolodrlpct", L.t("Polo DRL intensity"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_DRL_PCT, (v - 10).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_DRL_PCT, (v + 10).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpolotail", L.t("Polo taillight"),
                                    listOf("auto" to L.t("Automatic"), "on" to L.t("On"), "off" to L.t("Off"),
                                        "breath" to L.t("Breathing")),
                                    prefs.clusterArrowPoloLight(PreferenceKeys.CLUSTER_ARROW_POLO_TAILLIGHT),
                                    L.t("Automatic lights every light by night and only the DRL by day")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_TAILLIGHT, it) }
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowPoloLightPct(PreferenceKeys.CLUSTER_ARROW_POLO_TAIL_PCT)
                                SetStepper("st-cluarrowpolotailpct", L.t("Polo taillight intensity"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_TAIL_PCT, (v - 10).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_TAIL_PCT, (v + 10).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud &&
                                (prefs.clusterArrowPoloLight(PreferenceKeys.CLUSTER_ARROW_POLO_HEADLIGHT) == "breath" ||
                                    prefs.clusterArrowPoloLight(PreferenceKeys.CLUSTER_ARROW_POLO_TAILLIGHT) == "breath")) item {
                                SetSwitch("st-cluarrowpololightbreath", L.t("Polo lights breathing"),
                                    L.t("The lights in breathing mode rise and fall; off, they hold steady"),
                                    prefs.b(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, true)) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, it) }
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpolofog", L.t("Polo fog light"),
                                    listOf("off" to L.t("Off"), "auto" to L.t("Automatic"), "on" to L.t("On")),
                                    prefs.clusterArrowPoloFog(),
                                    L.t("The fog light in the bumper; automatic lights it by night")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_FOG, it) }
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowpoloind", L.t("Polo indicators"),
                                    listOf("off" to L.t("Off"), "left" to L.t("Left"), "right" to L.t("Right"),
                                        "hazard" to L.t("Hazard")),
                                    prefs.clusterArrowPoloIndicator(),
                                    L.t("Front and rear indicators together, as a car blinks them")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_INDICATOR, it) }
                            }
                            if (cluster && arrowHud) item {
                                SetSwitch("st-cluarrowpolobrake", L.t("Polo brake light"),
                                    L.t("The brake light at full red, over the taillight"),
                                    prefs.b(PreferenceKeys.CLUSTER_ARROW_POLO_BRAKE, false)) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_BRAKE, it) }
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowpolopos", L.t("Polo position"),
                                    prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0), prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0)
                                    })
                            }
                            // the vehicle in force, reflected here: importing is
                            // on the phone, switching back and forth works here
                            if (cluster && arrowHud && ImportedVehicle.info(prefs) != null) item {
                                SetChoice("st-cluvehiclemodel", L.t("Vehicle 3D model"),
                                    listOf("polo" to L.t("Built-in Polo"),
                                        "imported" to (ImportedVehicle.info(prefs)?.name
                                            ?: L.t("Imported model"))),
                                    if (ImportedVehicle.active(prefs)) "imported" else "polo",
                                    L.t("Import a vehicle GLB on the phone, in the driver's display settings")) {
                                    if (it == "imported") ImportedVehicle.useImported(prefs)
                                    else ImportedVehicle.useBuiltIn(prefs)
                                }
                            }
                        }
                        if (driverTab == "places") {
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Places"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("From OpenStreetMap, along the route; applies straight away."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && classicInUse) item { SetSwitch("st-clupoi", L.t("Show places"), L.t("Petrol, fast food, bakeries, convenience stores and shopping centres"),
                                prefs.b(PreferenceKeys.CLUSTER_POI, true)) { prefs.put(PreferenceKeys.CLUSTER_POI, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) item { SetSwitch("st-clupoifuel", L.t("Fuel stations"), L.t("The map already shows its own petrol icons; this adds OpenStreetMap's"),
                                prefs.b(PreferenceKeys.CLUSTER_POI_FUEL, false)) { prefs.put(PreferenceKeys.CLUSTER_POI_FUEL, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) item { SetSwitch("st-clupoifast", L.t("Fast food"), "",
                                prefs.b(PreferenceKeys.CLUSTER_POI_FASTFOOD, true)) { prefs.put(PreferenceKeys.CLUSTER_POI_FASTFOOD, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) item { SetSwitch("st-clupoibake", L.t("Bakeries"), "",
                                prefs.b(PreferenceKeys.CLUSTER_POI_BAKERY, true)) { prefs.put(PreferenceKeys.CLUSTER_POI_BAKERY, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) item { SetSwitch("st-clupoiconv", L.t("Convenience stores"), "",
                                prefs.b(PreferenceKeys.CLUSTER_POI_CONVENIENCE, true)) { prefs.put(PreferenceKeys.CLUSTER_POI_CONVENIENCE, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) item { SetSwitch("st-clupoimall", L.t("Shopping centres"), "",
                                prefs.b(PreferenceKeys.CLUSTER_POI_MALL, true)) { prefs.put(PreferenceKeys.CLUSTER_POI_MALL, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) item { SetSwitch("st-clupoipharm", L.t("Pharmacies"), "",
                                prefs.b(PreferenceKeys.CLUSTER_POI_PHARMACY, true)) { prefs.put(PreferenceKeys.CLUSTER_POI_PHARMACY, it) } }

                            if (cluster && hud) item { SetSwitch("st-cluhudplaces", L.t("Places in Immersive HUD"),
                                L.t("Petrol, fast food, bakeries, convenience stores and shopping centres"),
                                prefs.clusterHudPlaces()) { prefs.put(PreferenceKeys.CLUSTER_HUD_PLACES, it) } }
                            if (cluster && ((classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) ||
                                (hud && prefs.clusterHudPlaces()))) item { SetSwitch("st-clupoilogos", L.t("Brand logos"),
                                L.t("A known chain wears its own logo instead of the generic icon; places with no logo keep the generic one"),
                                prefs.b(PreferenceKeys.CLUSTER_POI_LOGOS, true)) { prefs.put(PreferenceKeys.CLUSTER_POI_LOGOS, it) } }
                            // Light & 3D, this display's own switches, all off to start with; circling
                            // takes the traffic overview's place, as on the main screen
                        }
                        if (driverTab == "light") {
                            if (cluster && !arrowHud) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Light & 3D"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("Applies straight away on the driver's display."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // the plain driving map has no light to move (as Trees above)
                            if (cluster && classicInUse && (clusterFull || prefs.clusterSource() != "mapbox")) item { SetSwitch("st-clusun", L.t("Sun in its real place"),
                                L.t("Light and shadows come from where the sun really is right now, and at night from the moon"),
                                prefs.b(PreferenceKeys.CLUSTER_SUN, false)) { prefs.put(PreferenceKeys.CLUSTER_SUN, it) } }
                            if (cluster && !arrowHud) item { SetSwitch("st-cluflat", L.t("Flatten the map to 2D at turns"), "",
                                prefs.b(PreferenceKeys.CLUSTER_FLAT_TURN, false)) { prefs.put(PreferenceKeys.CLUSTER_FLAT_TURN, it) } }
                            if (cluster && !arrowHud) item { SetSwitch("st-clupitchsp", L.t("Tilt with speed"), L.t("Your tilt when slow, flatter at speed for a longer view"),
                                prefs.b(PreferenceKeys.CLUSTER_PITCH_SPEED, false)) { prefs.put(PreferenceKeys.CLUSTER_PITCH_SPEED, it) } }
                            if (cluster && !arrowHud) item { SetSwitch("st-cluorbit", L.t("Circle the car when stopped"),
                                L.t("After you've been stopped a while, the camera slowly circles your car, and comes back round as soon as you move off. It takes the place of the traffic overview. More work for a slow head unit"),
                                prefs.b(PreferenceKeys.CLUSTER_ORBIT, false)) { prefs.put(PreferenceKeys.CLUSTER_ORBIT, it) } }
                            if (cluster && !arrowHud && !prefs.b(PreferenceKeys.CLUSTER_ORBIT, false)) item { SetSwitch("st-clutraffic", L.t("Traffic overview when stopped"),
                                L.t("After 30 seconds stopped (lights, a queue), the map pulls back to a top-down view of the traffic round you, and back again when you move off"),
                                prefs.b(PreferenceKeys.CLUSTER_TRAFFIC_VIEW, false)) { prefs.put(PreferenceKeys.CLUSTER_TRAFFIC_VIEW, it) } }
                        }
                        if (driverTab == "car") {
                            if (cluster && !arrowHud) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Car and arrow"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("Position and size apply straight away."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // classic's alone, as on the phone: the HUDs wear their own neon arrow
                            if (cluster && classicInUse) item { SetSwitch("st-clucar", L.t("Car model"), L.t("Show your car instead of the arrow"),
                                prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) { prefs.put(PreferenceKeys.CLUSTER_CAR_MODEL, it) } }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) item {
                                SetChoice("st-clucartype", L.t("Car type"),
                                    listOf("saloon" to L.t("Saloon"), "hatch" to L.t("Hatchback"), "estate" to L.t("Estate"), "suv" to L.t("SUV"), "pickup" to L.t("Pickup"), "van" to L.t("Van"), "sports" to L.t("Sports"), "polo" to "Polo"),
                                    prefs.s(PreferenceKeys.CAR_MODEL, "saloon"),
                                    if (prefs.s(PreferenceKeys.CAR_MODEL, "saloon") == "polo")
                                        L.t("Polo model by Ddiaz Design (CC BY-NC-SA)") else "")
                                { prefs.put(PreferenceKeys.CAR_MODEL, it) }
                            }
                            if (cluster && classicInUse && prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) item {
                                SetChoice("st-clucarcolour", L.t("Car colour"),
                                    listOf("#F4F5F7" to L.t("White"), "#B9BEC8" to L.t("Silver"), "#7A808C" to L.t("Grey"), "#3E434D" to L.t("Graphite"), "#2A2D34" to L.t("Black"), "#1E2A4A" to L.t("Navy"),
                                        "#2F6BDF" to L.t("Blue"), "#5FB3E8" to L.t("Sky blue"), "#1FA39A" to L.t("Teal"), "#2E8B57" to L.t("Green"), "#6E8B3D" to L.t("Olive"), "#F2C230" to L.t("Yellow"),
                                        "#F07C28" to L.t("Orange"), "#D7263D" to L.t("Red"), "#8E1B2E" to L.t("Burgundy"), "#7B4FC9" to L.t("Purple"), "#E86FA8" to L.t("Pink"), "#C9A27A" to L.t("Champagne"), "#6B4A35" to L.t("Brown")),
                                    prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7"))
                                { prefs.put(PreferenceKeys.CAR_COLOUR, it) }
                            }
                            if (cluster && !arrowHud) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_CAR_X, 0).coerceIn(-20, 20)
                                SetStepper("st-clucarx", L.t("Car left/right"), (if (v > 0) "+" else "") + "$v",
                                    { prefs.put(PreferenceKeys.CLUSTER_CAR_X, (v - 1).coerceAtLeast(-20)) }, { prefs.put(PreferenceKeys.CLUSTER_CAR_X, (v + 1).coerceAtMost(20)) })
                            }
                            if (cluster && !arrowHud) item {
                                // past this the stepper would move without the car moving (the framing clamp in
                                // Cluster.follow, which depends on the tilt), so it stops where the car stops
                                val pitch = if (hud) prefs.clusterHudPitch() else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
                                val maxY = (((0.75 - (0.35 + ((pitch - 40) / 35.0).coerceIn(0.0, 1.0) * 0.2)) / 0.04) - 2).toInt().coerceIn(0, 10)
                                val v = prefs.i(PreferenceKeys.CLUSTER_CAR_Y, -2).coerceIn(-10, maxY)
                                SetStepper("st-clucary", L.t("Car up/down"), (if (v > 0) "+" else "") + "$v",
                                    { prefs.put(PreferenceKeys.CLUSTER_CAR_Y, (v - 1).coerceAtLeast(-10)) }, { prefs.put(PreferenceKeys.CLUSTER_CAR_Y, (v + 1).coerceAtMost(maxY)) })
                            }
                            if (cluster && classicInUse) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Car and arrow size"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("Percentage of the main screen size, by map zoom"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z13, 55).coerceIn(30, 200)
                                SetStepper("st-cluarr13", L.t("Far away · zoom 13 or less"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z14, 70).coerceIn(30, 200)
                                SetStepper("st-cluarr14", L.t("Far · zoom 14"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z15, 85).coerceIn(30, 200)
                                SetStepper("st-cluarr15", L.t("Medium · zoom 15"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z16, 100).coerceIn(30, 200)
                                SetStepper("st-cluarr16", L.t("Close · zoom 16"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z17, 115).coerceIn(30, 200)
                                SetStepper("st-cluarr17", L.t("Very close · zoom 17 or more"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, (v + 5).coerceAtMost(200)) })
                            }
                        }
                        if (driverTab == "card") {
                            if (cluster && !arrowHud) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Turn card"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("Place, size and adjustments apply straight away."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // one item per place: picking the timeline's place swaps the two
                            if (cluster && !arrowHud) item {
                                SetChoice("st-clucardat", L.t("Card place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    cardAnchor) { pick ->
                                    if (prefs.clusterShowsTimeline() &&
                                        pick == prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb"))
                                        prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, cardAnchor)
                                    prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, pick)
                                }
                            }
                            if (cluster && !arrowHud) item {
                                val v = (if (hud) prefs.clusterHudCardWH() else prefs.clusterCardWH()).first
                                SetStepper("st-clucardw", L.t("Card width"), "$v%",
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_CARD_W else PreferenceKeys.CLUSTER_CARD_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_CARD_W else PreferenceKeys.CLUSTER_CARD_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && !arrowHud) item {
                                val v = (if (hud) prefs.clusterHudCardWH() else prefs.clusterCardWH()).second
                                SetStepper("st-clucardh", L.t("Card height"), "$v%",
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_CARD_H else PreferenceKeys.CLUSTER_CARD_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_CARD_H else PreferenceKeys.CLUSTER_CARD_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && classicInUse) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_CARD_ALPHA, if (prefs.b(PreferenceKeys.GLASS, false)) 35 else 20).coerceIn(0, 70)
                                SetStepper("st-clucardalpha", L.t("Card transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_CARD_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_CARD_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            // arrows, not steppers: each tap moves the card 20 px from its place (the old
                            // percent nudges are folded into these pixels by the cluster)
                            if (cluster && !arrowHud) item {
                                SetNudgeArrows("st-clucardpos", L.t("Card position"),
                                    prefs.i(PreferenceKeys.CLUSTER_CARD_PX, 0), prefs.i(PreferenceKeys.CLUSTER_CARD_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_CARD_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_CARD_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_CARD_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_CARD_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_CARD_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_CARD_PY, 0)
                                    })
                            }
                        }
                        if (driverTab == "route") {
                            if (cluster && classicInUse) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Route"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("Place and adjustments apply straight away."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // one choice instead of a switch each: the timeline, the mini map, both or neither.
                            // Until it is picked it reads as whatever the two old switches said
                            if (cluster && classicInUse) item {
                                SetChoice("st-cluroute", L.t("Route view"), listOf("timeline" to L.t("Route timeline"), "minimap" to L.t("Route mini map"),
                                    "both" to L.t("Both"), "none" to L.t("Neither")),
                                    prefs.clusterRouteMode()) { prefs.setClusterRouteMode(it) }
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsTimeline()) item {
                                SetChoice("st-clutlat", L.t("Timeline place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")) { pick ->
                                    val old = prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")
                                    if (pick == prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct"))
                                        prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, old)
                                    prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, pick)
                                }
                            }
                            // arrows, not steppers, like the card and the mini map: 20 px a tap
                            if (cluster && !arrowHud && prefs.clusterShowsTimeline()) item {
                                SetNudgeArrows("st-clutlpos", L.t("Timeline position"),
                                    prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PX, 0), prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_TIMELINE_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_TIMELINE_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_TIMELINE_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_TIMELINE_PY, 0)
                                    })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsTimeline()) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, 24).coerceIn(0, 70)
                                SetStepper("st-clutlalpha", L.t("Timeline transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsTimeline()) item {
                                val v = (if (hud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).first
                                SetStepper("st-clutlw", L.t("Timeline width"), "$v%",
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_TIMELINE_W else PreferenceKeys.CLUSTER_TIMELINE_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_TIMELINE_W else PreferenceKeys.CLUSTER_TIMELINE_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsTimeline()) item {
                                val v = (if (hud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).second
                                SetStepper("st-clutlh", L.t("Timeline height"), "$v%",
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_TIMELINE_H else PreferenceKeys.CLUSTER_TIMELINE_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_TIMELINE_H else PreferenceKeys.CLUSTER_TIMELINE_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsMiniMap()) item {
                                SetChoice("st-cluminiat", L.t("Mini map place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    prefs.s(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, "tr")) { prefs.put(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, it) }
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsMiniMap()) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_MINI_ALPHA, 24).coerceIn(0, 70)
                                SetStepper("st-cluminialpha", L.t("Mini map transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_MINI_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_MINI_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsMiniMap()) item {
                                SetNudgeArrows("st-cluminipos", L.t("Mini map position"),
                                    prefs.i(PreferenceKeys.CLUSTER_MINI_PX, 0), prefs.i(PreferenceKeys.CLUSTER_MINI_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_MINI_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_MINI_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_MINI_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_MINI_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_MINI_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_MINI_PY, 0)
                                    })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsMiniMap()) item {
                                val v = (if (hud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).first
                                SetStepper("st-cluminiw", L.t("Mini map width"), "$v%",
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_MINI_W else PreferenceKeys.CLUSTER_MINI_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_MINI_W else PreferenceKeys.CLUSTER_MINI_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && !arrowHud && prefs.clusterShowsMiniMap()) item {
                                val v = (if (hud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).second
                                SetStepper("st-cluminih", L.t("Mini map height"), "$v%",
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_MINI_H else PreferenceKeys.CLUSTER_MINI_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud) PreferenceKeys.CLUSTER_HUD_MINI_H else PreferenceKeys.CLUSTER_MINI_H, (v + 5).coerceAtMost(200)) })
                            }
                        }
                        if (driverTab == "alerts") {
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Alerts"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster) item { SetSwitch("st-clualert", L.t("Show alerts"), L.t("Speed, camera and hazard warnings below the turn card"),
                                prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) { prefs.put(PreferenceKeys.CLUSTER_ALERTS, it) } }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) item {
                                SetNudgeArrows("st-clualertpos", L.t("Alert position"),
                                    prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0), prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_ALERT_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_ALERT_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_ALERT_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_ALERT_PY, 0)
                                    })
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) item {
                                SetSwitch("st-clualertcolkind", L.t("Alert colour by kind"),
                                    L.t("Red for cameras and limits, teal for zones, blue for plans and rain, amber for the rest"),
                                    prefs.b(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true)) {
                                    prefs.put(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, it)
                                }
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false) &&
                                !prefs.b(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true)) item {
                                SetChoice("st-clualertcol", L.t("Alert colour"), listOf(
                                    "#FF9E00" to L.t("Orange"), "#FFC400" to L.t("Amber"), "#FF4D5E" to L.t("Red"),
                                    "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"), "#4C8DFF" to L.t("Blue"),
                                    "#22D3EE" to L.t("Cyan"), "#1FC7A6" to L.t("Teal"), "#3DDC84" to L.t("Green"),
                                    "#F2F2F6" to L.t("White")),
                                    prefs.clusterAlertColour()) { prefs.put(PreferenceKeys.CLUSTER_ALERT_COLOUR, it) }
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) item {
                                val v = (if (hud || arrowHud) prefs.clusterHudAlertWH() else prefs.clusterAlertWH()).first
                                SetStepper("st-clualertw", L.t("Alert width"), "$v%",
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_ALERT_W else PreferenceKeys.CLUSTER_ALERT_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_ALERT_W else PreferenceKeys.CLUSTER_ALERT_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) item {
                                val v = (if (hud || arrowHud) prefs.clusterHudAlertWH() else prefs.clusterAlertWH()).second
                                SetStepper("st-clualerth", L.t("Alert height"), "$v%",
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_ALERT_H else PreferenceKeys.CLUSTER_ALERT_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_ALERT_H else PreferenceKeys.CLUSTER_ALERT_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster) item { SetSwitch("st-clulimit", L.t("Speed limit sign"), L.t("The road's speed limit in a corner of the driver's display"),
                                prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) { prefs.put(PreferenceKeys.CLUSTER_LIMIT_SIGN, it) } }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) item {
                                SetNudgeArrows("st-clulimitpos", L.t("Speed limit sign position"),
                                    prefs.i(PreferenceKeys.CLUSTER_LIMIT_PX, 0), prefs.i(PreferenceKeys.CLUSTER_LIMIT_PY, 0),
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_LIMIT_PX,
                                            (prefs.i(PreferenceKeys.CLUSTER_LIMIT_PX, 0) + dx).coerceIn(-2000, 2000))
                                        prefs.put(PreferenceKeys.CLUSTER_LIMIT_PY,
                                            (prefs.i(PreferenceKeys.CLUSTER_LIMIT_PY, 0) + dy).coerceIn(-2000, 2000))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_LIMIT_PX, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_LIMIT_PY, 0)
                                    })
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) item {
                                val v = (if (hud || arrowHud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).first
                                SetStepper("st-clulimitw", L.t("Speed limit sign width"), "$v%",
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_LIMIT_W else PreferenceKeys.CLUSTER_LIMIT_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_LIMIT_W else PreferenceKeys.CLUSTER_LIMIT_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) item {
                                val v = (if (hud || arrowHud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).second
                                SetStepper("st-clulimith", L.t("Speed limit sign height"), "$v%",
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_LIMIT_H else PreferenceKeys.CLUSTER_LIMIT_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (hud || arrowHud) PreferenceKeys.CLUSTER_HUD_LIMIT_H else PreferenceKeys.CLUSTER_LIMIT_H, (v + 5).coerceAtMost(200)) })
                            }
                        }
                        // how close the map zooms in for turns and junctions (also in the phone's Settings)
                        item {
                            SetChoice("st-jz", L.t("Junction zoom"), listOf("-1" to L.t("Further"), "0" to L.t("Usual"), "1" to L.t("Closer"), "2" to L.t("Closest")),
                                prefs.s(PreferenceKeys.JUNCTION_ZOOM, "0")) { prefs.put(PreferenceKeys.JUNCTION_ZOOM, it) }
                        }
                    }
                }
            }
        }
    }
}

/** A button in a row of them (End route, Route overview, Other routes). */
@Composable
private fun RowScope.SetButton(id: String, text: String, fill: Color, fg: Color, act: () -> Unit) {
    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(fill).carTap(id, act).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A setting that's on or off: the whole row is the switch. */
@Composable
private fun SetSwitch(id: String, title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    val c = LocalVw.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile).carTap(id) { set(!on) }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(start = 10.dp).width(50.dp).height(28.dp).clip(RoundedCornerShape(50)).background(if (on) c.accent else c.line).padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** A setting with a few values: all of them showing, the one picked lit up; tap another to change.
 *  More than six values (the driver's display's colours and lettering) wrap four to a row, or the
 *  labels would be squeezed to nothing in one row. */
@Composable
private fun SetChoice(id: String, title: String, options: List<Pair<String, String>>, current: String, sub: String = "", pick: (String) -> Unit) {
    val c = LocalVw.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        if (sub.isNotBlank()) Text(sub, color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        val rows = if (options.size <= 6) listOf(options) else options.chunked(4)
        for (row in rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((key, label) in row) {
                val sel = key == current
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(50)).background(if (sel) c.accent else c.line).carTap("$id-$key") { pick(key) }.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (sel) Color.White else c.text, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(rows.maxOf { it.size } - row.size) { Box(Modifier.weight(1f).height(38.dp)) }
        }
        }
    }
}

/** A size: - and + either side of the value. */
@Composable
private fun SetStepper(id: String, title: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    val c = LocalVw.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.size(40.dp).clip(btnShape(LocalVw.current.rich, 40.dp)).background(c.line).carTap("$id-m", minus), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, L.t("Smaller"), tint = c.text, modifier = Modifier.size(22.dp)) }
        Text(value, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.width(64.dp).padding(horizontal = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(40.dp).clip(btnShape(LocalVw.current.rich, 40.dp)).background(c.line).carTap("$id-p", plus), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, L.t("Larger"), tint = c.text, modifier = Modifier.size(22.dp)) }
    }
}

/** Arrow buttons that nudge something on the driver's display 20 px a tap, with where it sits now
 *  (x/y in pixels from its place) and a reset back to the place itself. */
@Composable
private fun SetNudgeArrows(id: String, title: String, x: Int, y: Int, move: (Int, Int) -> Unit, reset: () -> Unit) {
    val c = LocalVw.current
    fun signed(v: Int) = (if (v > 0) "+" else "") + "$v"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(L.t("Each tap moves it 20 px") + " · x " + signed(x) + " · y " + signed(y),
            color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((i, arrow) in listOf(Triple("◀", -20, 0), Triple("▲", 0, -20), Triple("▼", 0, 20), Triple("▶", 20, 0)).withIndex()) {
                Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(c.line)
                    .carTap("$id-$i") { move(arrow.second, arrow.third) }, contentAlignment = Alignment.Center) {
                    Text(arrow.first, color = c.text, fontSize = 18.sp)
                }
            }
            Box(Modifier.weight(1.4f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(c.line)
                .carTap("$id-reset", reset).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                Text(L.t("Reset"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

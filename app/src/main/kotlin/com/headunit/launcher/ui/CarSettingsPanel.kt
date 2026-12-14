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
                        // ---- Active Info Display: the driver's display map and what it shows (its switches are read as
                        // its map is made, so a change there shows after Android Auto reconnects)
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Active Info Display"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Changes apply when Android Auto reconnects"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val cluster = prefs.b(PreferenceKeys.CLUSTER_MAP, true)
                        val clusterFull = prefs.s(PreferenceKeys.CLUSTER_DETAIL, "lite") == "full"
                        item { SetSwitch("st-clu", L.t("Map on the driver's display"), L.t("On cars that offer it"), cluster) { prefs.put(PreferenceKeys.CLUSTER_MAP, it) } }
                        if (cluster) item {
                            SetChoice("st-clut", L.t("Driver's display text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                                prefs.i(PreferenceKeys.CLUSTER_TEXT, 0).coerceIn(-1, 2).toString()) { prefs.put(PreferenceKeys.CLUSTER_TEXT, it.toInt()) }
                        }
                        // where the turn card sits on the driver's display (− up, + down), clear of the car's own pictures (#566)
                        if (cluster) item {
                            val cp = prefs.i(PreferenceKeys.CLUSTER_CARD_POS, 0).coerceIn(0, 100)
                            SetStepper("st-clucard", L.t("Driver's display card"), if (cp == 0) L.t("Top") else if (cp == 100) L.t("Bottom") else "$cp%",
                                { prefs.put(PreferenceKeys.CLUSTER_CARD_POS, (cp - 1).coerceAtLeast(0)) }, { prefs.put(PreferenceKeys.CLUSTER_CARD_POS, (cp + 1).coerceAtMost(100)) })
                        }
                        // the card's anchor place; one item per place, so picking the timeline's place swaps the two
                        if (cluster) item {
                            SetChoice("st-clucardat", L.t("Driver's display card place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct")) { pick ->
                                val old = prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct")
                                if (prefs.b(PreferenceKeys.CLUSTER_TIMELINE, false) &&
                                    pick == prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb"))
                                    prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, old)
                                prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, pick)
                            }
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_CARD_SIZE, 100).coerceIn(50, 150)
                            SetStepper("st-clucardsz", L.t("Driver's display card size"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_CARD_SIZE, (v - 5).coerceAtLeast(50)) }, { prefs.put(PreferenceKeys.CLUSTER_CARD_SIZE, (v + 5).coerceAtMost(150)) })
                        }
                        // fine nudge for the card, sideways and up/down, in percent of the visible area; applies straight away
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_CARD_DX, 0).coerceIn(-50, 50)
                            SetStepper("st-clucarddx", L.t("Driver's display card · left/right"), (if (v > 0) "+" else "") + "$v%",
                                { prefs.put(PreferenceKeys.CLUSTER_CARD_DX, (v - 1).coerceAtLeast(-50)) }, { prefs.put(PreferenceKeys.CLUSTER_CARD_DX, (v + 1).coerceAtMost(50)) })
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_CARD_DY, 0).coerceIn(-50, 50)
                            SetStepper("st-clucarddy", L.t("Driver's display card · up/down"), (if (v > 0) "+" else "") + "$v%",
                                { prefs.put(PreferenceKeys.CLUSTER_CARD_DY, (v - 1).coerceAtLeast(-50)) }, { prefs.put(PreferenceKeys.CLUSTER_CARD_DY, (v + 1).coerceAtMost(50)) })
                        }
                        if (cluster) item { SetSwitch("st-clutl", L.t("Route timeline on the driver's display"), L.t("Traffic, cameras, services and stops, with your progress"),
                            prefs.b(PreferenceKeys.CLUSTER_TIMELINE, false)) { prefs.put(PreferenceKeys.CLUSTER_TIMELINE, it) } }
                        if (cluster && prefs.b(PreferenceKeys.CLUSTER_TIMELINE, false)) item {
                            SetChoice("st-clutlat", L.t("Driver's display timeline place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")) { pick ->
                                val old = prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")
                                if (pick == prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct"))
                                    prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, old)
                                prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, pick)
                            }
                        }
                        // the same fine nudge for the timeline
                        if (cluster && prefs.b(PreferenceKeys.CLUSTER_TIMELINE, false)) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_TIMELINE_DX, 0).coerceIn(-50, 50)
                            SetStepper("st-clutldx", L.t("Driver's display timeline · left/right"), (if (v > 0) "+" else "") + "$v%",
                                { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_DX, (v - 1).coerceAtLeast(-50)) }, { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_DX, (v + 1).coerceAtMost(50)) })
                        }
                        if (cluster && prefs.b(PreferenceKeys.CLUSTER_TIMELINE, false)) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_TIMELINE_DY, 0).coerceIn(-50, 50)
                            SetStepper("st-clutldy", L.t("Driver's display timeline · up/down"), (if (v > 0) "+" else "") + "$v%",
                                { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_DY, (v - 1).coerceAtLeast(-50)) }, { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_DY, (v + 1).coerceAtMost(50)) })
                        }
                        if (cluster) item { SetSwitch("st-clualert", L.t("Alerts on the driver's display"), L.t("Speed, camera and hazard pop-ups, under the card"),
                            prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) { prefs.put(PreferenceKeys.CLUSTER_ALERTS, it) } }
                        if (cluster) item { SetSwitch("st-clucar", L.t("Car model on the driver's display"), L.t("Your car instead of the arrow, as on the main screen"),
                            prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) { prefs.put(PreferenceKeys.CLUSTER_CAR_MODEL, it) } }
                        if (cluster) item { SetSwitch("st-clulook", L.t("Same look on the driver's display"), L.t("The main screen's map and colours, kept flat. Off gives Mapbox's plain driving map, lighter for the phone"),
                            prefs.b(PreferenceKeys.CLUSTER_SAME_LOOK, true)) { prefs.put(PreferenceKeys.CLUSTER_SAME_LOOK, it) } }
                        if (cluster) item { SetSwitch("st-cludetail", L.t("Full detail on the driver's display"), L.t("The main screen's detail, with the 3D objects below. Heavier for the phone to draw; off keeps the light flat map"),
                            clusterFull) { prefs.put(PreferenceKeys.CLUSTER_DETAIL, if (it) "full" else "lite") } }
                        // the driver's display's own 3D objects, with full detail on: trim them here without touching
                        // the main screen's settings
                        if (cluster && clusterFull) item { SetSwitch("st-clubld", L.t("3D buildings on the driver's display"), L.t("Buildings with height, as on the main screen"),
                            prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true)) { prefs.put(PreferenceKeys.CLUSTER_BUILDINGS, it) } }
                        if (cluster && clusterFull) item { SetSwitch("st-clutree", L.t("Trees on the driver's display"), "",
                            prefs.b(PreferenceKeys.CLUSTER_TREES, true)) { prefs.put(PreferenceKeys.CLUSTER_TREES, it) } }
                        if (cluster && clusterFull) item { SetSwitch("st-clulamp", L.t("Street lamps on the driver's display"), "",
                            prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)) { prefs.put(PreferenceKeys.CLUSTER_LAMPS, it) } }
                        if (cluster && clusterFull) item { SetSwitch("st-cluextra", L.t("Map extras on the driver's display"), L.t("Facades, landmarks, paths, terrain and street furniture"),
                            prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)) { prefs.put(PreferenceKeys.CLUSTER_EXTRAS, it) } }
                        if (cluster) item {
                            SetChoice("st-cluz", L.t("Driver's display zoom"), listOf("1" to L.t("Closer"), "0" to L.t("Normal"), "-1" to L.t("Further out"), "-2" to L.t("Furthest out")),
                                prefs.i(PreferenceKeys.CLUSTER_ZOOM, 0).coerceIn(-2, 1).toString()) { prefs.put(PreferenceKeys.CLUSTER_ZOOM, it.toInt()) }
                        }
                        // fine zoom on top of the choice above, in hundredths of a level, 5 at a time; applies straight away
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ZOOM_FINE, 0).coerceIn(-150, 250)
                            SetStepper("st-cluzfine", L.t("Driver's display fine zoom"), (if (v > 0) "+" else "") + "%.2f".format(v / 100.0),
                                { prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, (v - 5).coerceAtLeast(-150)) }, { prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, (v + 5).coerceAtMost(250)) })
                        }
                        // the map's tilt on the driver's display; applies straight away
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
                            SetStepper("st-cludpitch", L.t("Driver's display tilt"), "$v°", { prefs.put(PreferenceKeys.CLUSTER_PITCH, (v - 5).coerceAtLeast(0)) }, { prefs.put(PreferenceKeys.CLUSTER_PITCH, (v + 5).coerceAtMost(75)) })
                        }
                        // where the car/arrow sits in the window (the driver's X/Y scale); applies straight away.
                        // X: positive moves it right. Y: negative lifts it up, away from the panel's bottom bar;
                        // -2 is where it sits today at a 75-degree tilt, so -5 lifts it clear of that bar
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_CAR_X, 0).coerceIn(-20, 20)
                            SetStepper("st-clucarx", L.t("Driver's display car X (+ right)"), (if (v > 0) "+" else "") + "$v",
                                { prefs.put(PreferenceKeys.CLUSTER_CAR_X, (v - 1).coerceAtLeast(-20)) }, { prefs.put(PreferenceKeys.CLUSTER_CAR_X, (v + 1).coerceAtMost(20)) })
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_CAR_Y, -2).coerceIn(-10, 10)
                            SetStepper("st-clucary", L.t("Driver's display car Y (- up)"), (if (v > 0) "+" else "") + "$v",
                                { prefs.put(PreferenceKeys.CLUSTER_CAR_Y, (v - 1).coerceAtLeast(-10)) }, { prefs.put(PreferenceKeys.CLUSTER_CAR_Y, (v + 1).coerceAtMost(10)) })
                        }
                        // the driver's display arrow's size at each map zoom, as a percentage of the car screen's Arrow
                        // size: smaller far out, bigger close in, blended smoothly between zooms as the map moves
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z13, 55).coerceIn(30, 200)
                            SetStepper("st-cluarr13", L.t("Driver's display arrow · zoom 13 or less"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, (v + 5).coerceAtMost(200)) })
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z14, 70).coerceIn(30, 200)
                            SetStepper("st-cluarr14", L.t("Driver's display arrow · zoom 14"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, (v + 5).coerceAtMost(200)) })
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z15, 85).coerceIn(30, 200)
                            SetStepper("st-cluarr15", L.t("Driver's display arrow · zoom 15"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, (v + 5).coerceAtMost(200)) })
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z16, 100).coerceIn(30, 200)
                            SetStepper("st-cluarr16", L.t("Driver's display arrow · zoom 16"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, (v + 5).coerceAtMost(200)) })
                        }
                        if (cluster) item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z17, 115).coerceIn(30, 200)
                            SetStepper("st-cluarr17", L.t("Driver's display arrow · zoom 17 or more"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, (v + 5).coerceAtMost(200)) })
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

/** A setting with a few values: all of them showing, the one picked lit up; tap another to change. */
@Composable
private fun SetChoice(id: String, title: String, options: List<Pair<String, String>>, current: String, pick: (String) -> Unit) {
    val c = LocalVw.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((key, label) in options) {
                val sel = key == current
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(50)).background(if (sel) c.accent else c.line).carTap("$id-$key") { pick(key) }.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (sel) Color.White else c.text, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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

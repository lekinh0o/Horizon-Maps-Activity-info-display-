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
import com.headunit.launcher.ui.lighting.LightGroup
import com.headunit.launcher.ui.lighting.LightId
import com.headunit.launcher.ui.lighting.VehicleLightDetector
import com.headunit.launcher.ui.lighting.VehicleLightingProfile
import com.headunit.launcher.ui.lighting.VehicleModelAnalyzer

/**
 * The car's quick settings as a card over the map (on cars that pass taps on to the app): four pages down the side (Driving, Map, Panel, Vehicle), with
 * switches, choices to tap and - / + steppers.
 * Android Auto's own list (CarSettingsScreen) could only be one long list of rows to tap through, which went back to the top
 * after each tap; it's still what a car without taps gets. Both change the same settings.
 */
object CarSettingsCard {
    var open by mutableStateOf(false)
    /** The page showing (kept while the car is connected, so it reopens where it was left). */
    internal var page by mutableIntStateOf(0)
    /** The driver's display tab showing on the Panel page (kept while connected, like the page). */
    internal var driverTab by mutableStateOf("map")
    /** The driver's display profile being edited while Classic and a HUD are in use together. */
    internal var driverProfile by mutableStateOf("classic")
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
    // which of the fifteen fixed lighting ids this model wears, so the
    // Vehicle page shows no dead light: the saved profile when there
    // is one, else this model's own detection, read once per model
    val carCtx = androidx.compose.ui.platform.LocalContext.current
    val carVehicleId = ImportedVehicle.modelId(prefs)
    val carSavedProfile = prefs.s(
        PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE, "")
    val availableLightIds = remember(carVehicleId, carSavedProfile) {
        if (carVehicleId == null) emptyList() else {
            val saved = VehicleLightingProfile.fromJson(carSavedProfile)
                ?.takeIf { it.model == carVehicleId }
            val profile = saved ?: ImportedVehicle.bytes(carCtx, prefs)
                ?.let { VehicleModelAnalyzer.analyze(it) }
                ?.let { VehicleLightDetector.detect(carVehicleId, it) }
            LightId.ALL.filter {
                profile?.materialsOf(it)?.isNotEmpty() == true }
        }
    }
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
                listOf(L.t("Driving"), L.t("Map"), L.t("Panel"), L.t("Vehicle")).forEachIndexed { i, name ->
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
                        // the Piper choices only show while the neural voice is on; the
                        // download/test/remove row below stays, so the voice can be fetched
                        // before turning it on (and Test turns it on)
                        if (prefs.b(PreferenceKeys.VOICE_PIPER, false)) item {
                            SetChoice("st-pipervoice", L.t("Neural voice"),
                                com.headunit.launcher.PiperVoice.voices.map { it.id to it.label },
                                prefs.piperVoiceId(),
                                L.t("Faber, Cadu, Edresson and Jeff are Brazilian Portuguese; Tugão is European Portuguese")) {
                                prefs.put(PreferenceKeys.VOICE_PIPER_VOICE, it)
                            }
                        }
                        if (prefs.b(PreferenceKeys.VOICE_PIPER, false)) item {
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
                                    "downloading" -> SetButton("st-piper-wait", L.t("Downloading…"), c.tile, c.sub, enabled = false) { }
                                    else -> SetButton("st-piper-dl", L.t("Download voice"), c.accent, Color.White) { engine.piperDownload() }
                                }
                            }
                        }
                        item { SetSwitch("st-mw", L.t("Avoid motorways"), "", prefs.b("avoid_motorway", false)) { prefs.put("avoid_motorway", it); reroute() } }
                        item { SetSwitch("st-toll", L.t("Avoid toll roads"), "", prefs.b("avoid_toll", false)) { prefs.put("avoid_toll", it); reroute() } }
                        item { SetSwitch("st-ferry", L.t("Avoid ferries"), "", prefs.b("avoid_ferry", false)) { prefs.put("avoid_ferry", it); reroute() } }
                        item { SetSwitch("st-train", L.t("Avoid car trains"), "", prefs.b(PreferenceKeys.AVOID_TRAIN, false)) { prefs.put(PreferenceKeys.AVOID_TRAIN, it); reroute() } }
                        // the car's GPS is functional, not a screen setting: it lives here
                        item { SetSwitch("st-cargps", L.t("Use the car's GPS"), L.t("Off uses only the phone's GPS for your position and direction. Try off if the arrow turns sideways or lags behind"), prefs.b(PreferenceKeys.CAR_GPS, true)) { prefs.put(PreferenceKeys.CAR_GPS, it) } }
                    }
                    // ---- Map: the multimedia map, junction zoom and the car screen group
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
                        // how close the map zooms in for turns and junctions (also in the phone's Settings)
                        item {
                            SetChoice("st-jz", L.t("Junction zoom"), listOf("-1" to L.t("Further"), "0" to L.t("Usual"), "1" to L.t("Closer"), "2" to L.t("Closest")),
                                prefs.s(PreferenceKeys.JUNCTION_ZOOM, "0")) { prefs.put(PreferenceKeys.JUNCTION_ZOOM, it) }
                        }
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Car screen"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Overall size, speedometer, clock and buttons on the car screen"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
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
                    }
                    // ---- Panel: the driver's display only, as on the phone (lean header
                    // plus the same four tabs); the car screen's own sizes and buttons are
                    // on the Map page, and the car's GPS is on Driving
                    2 -> {
                        // ---- Driver's display: grouped the same way as the phone's Settings (Map, Arrow,
                        // Card and route, Alerts), on the same preferences. Map style, 3D, zoom, tilt,
                        // positions and sizes all apply straight away.
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Driver's display"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Map, turn card and alerts in the instrument cluster"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        item { SetSwitch("st-clu", L.t("Show on the panel"), L.t("On cars that offer it; applies when Android Auto reconnects"), cluster) { prefs.put(PreferenceKeys.CLUSTER_MAP, it) } }
                        // the visual style, only while style by day and night is off: with it
                        // on, Day style and Night style below are what counts
                        if (cluster && !prefs.clusterAutoStyle()) item {
                            SetChoice("st-cluvstyle", L.t("Visual style"), listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD"),
                                prefs.s(PreferenceKeys.CLUSTER_VISUAL_STYLE, "classic"),
                                L.t("Arrow HUD: the vehicle breathing with no route, the big arrow while guiding")) { prefs.put(PreferenceKeys.CLUSTER_VISUAL_STYLE, it) }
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
                        // the header holds only what defines the style: the panel on/off, the
                        // visual style (or day and night's) and the HUD colour. Text size,
                        // window dimensions and the arrival address live on their tabs
                        // four tabs, as on the phone, and never an empty one: Map and Card and
                        // route hold the map styles' controls (Classic/Immersive), Arrow holds
                        // Arrow HUD's, and Alerts holds every style's. Arrow alone: Arrow and
                        // Alerts. Classic/Immersive: Map, Card and route and Alerts. Mixed by
                        // day and night: all four, each with its style's controls
                        val driverTabs = buildList {
                            if (cluster) {
                                if (classicInUse || hud) add("map" to L.t("Map"))
                                if (arrowHud) add("arrow" to L.t("Arrow"))
                                if (classicInUse || hud) add("cardroute" to L.t("Card and route"))
                                add("alerts" to L.t("Alerts"))
                            }
                        }
                        val driverTab = if (driverTabs.any { it.first == driverTabPref }) driverTabPref
                            else driverTabs.firstOrNull()?.first ?: "map"
                        // which profile the tabs edit while Classic and a HUD are in use
                        // together: each profile keeps its own sizes, and the selector at
                        // the top of the tab picks whose are on show, so neither is out of
                        // reach. With one style in use it is that one
                        val editProfile = CarSettingsCard.driverProfile
                        val editHud = hud && (!classicInUse || editProfile == "hud")
                        val editClassic = classicInUse && (!hud || editProfile != "hud")
                        val editAlertHud = (hud || arrowHud) && (!classicInUse || editProfile == "hud")
                        if (cluster) item {
                            // four to a row, as the wide choices below: the four tabs fit
                            // one row on this panel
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
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Appearance"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(L.t("Map style and 3D changes apply straight away, like zoom and tilt."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && classicInUse && hud) item {
                                SetChoice("st-cluprofile-map", L.t("Profile to edit"),
                                    listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD"),
                                    if (editHud) "hud" else "classic",
                                    L.t("Each profile keeps its own sizes")) { CarSettingsCard.driverProfile = it }
                            }
                            if (cluster && editHud) item {
                                val v = (prefs.clusterHudZoomFine() / 5f).roundToInt().coerceIn(-58, 64)
                                SetStepper("st-cluhudzoom", L.t("Immersive HUD zoom"), (if (v > 0) "+" else "") + "$v",
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ZOOM_FINE, ((v - 1) * 5).coerceAtLeast(-290)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ZOOM_FINE, ((v + 1) * 5).coerceAtMost(320)) })
                            }
                            if (cluster && editHud) item {
                                val v = prefs.clusterHudPitch()
                                SetStepper("st-cluhudpitch", L.t("Immersive HUD tilt"), "$v°",
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_PITCH, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_PITCH, (v + 5).coerceAtMost(75)) })
                            }
                            if (cluster && editHud) item {
                                val v = prefs.clusterHudAlpha()
                                SetStepper("st-cluhudalpha", L.t("Immersive HUD transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_HUD_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && editHud) item { SetSwitch("st-cluhudlamps", L.t("Street lamps in Immersive HUD"),
                                L.t("Mostly seen at night"),
                                prefs.clusterHudLamps()) { prefs.put(PreferenceKeys.CLUSTER_HUD_LAMPS, it) } }
                            if (cluster && editClassic) item {
                                SetChoice("st-clucols", L.t("Colours"), listOf("follow" to L.t("Follow main screen"), "mapbox" to L.t("Mapbox"),
                                    "horizon" to L.t("Horizon"), "twilight" to L.t("Twilight"), "faded" to L.t("Faded"),
                                    "grey" to L.t("Grey"), "ember" to L.t("Ember"), "mono" to L.t("Mono Night"),
                                    "forest" to L.t("Forest"), "arctic" to L.t("Arctic"), "contrast" to L.t("High Contrast"),
                                    "sepia" to L.t("Sepia"), "neon" to L.t("Neon"), "pastel" to L.t("Pastel"),
                                    "car" to L.t("Match my car"), "custom" to L.t("Custom")),
                                    prefs.clusterColoursChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_COLOURS, it) }
                            }
                            if (cluster && editClassic) item {
                                SetChoice("st-clufont", L.t("Font"), listOf("follow" to L.t("Follow main screen"), "standard" to L.t("Standard")) +
                                    com.headunit.launcher.MAP_FONTS.map { it to it },
                                    prefs.clusterFontChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_FONT, it) }
                            }
                            if (cluster && editClassic) item {
                                SetChoice("st-clusrc", L.t("Map source"), listOf("follow" to L.t("Follow main screen"), "mapbox" to L.t("Mapbox"),
                                    "tomtom" to L.t("TomTom"), "osm" to L.t("OpenStreetMap")),
                                    prefs.clusterSourceChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_SOURCE, it) }
                            }
                            if (cluster && editClassic) item {
                                SetChoice("st-cludet", L.t("Map detail"), listOf("follow" to L.t("Follow main screen"), "full" to L.t("Full 3D"),
                                    "lite" to L.t("Lite"), "lightest" to L.t("Lightest")),
                                    prefs.clusterDetailChoice()) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_DETAIL, it) }
                            }
                            // only while the detail ceiling above is Full 3D: under Lite/Lightest this switch
                            // could not change anything on the map, so it is not shown at all
                            if (cluster && editClassic && prefs.clusterDetailCeiling() == "full") item { SetSwitch("st-cludetail", L.t("3D detail"), L.t("Buildings and objects with height; needs Full 3D in the map detail above"),
                                clusterDetailOn) { prefs.put(PreferenceKeys.CLUSTER_DETAIL, if (it) "full" else "lite") } }
                            if (cluster && editClassic && clusterFull) item { SetSwitch("st-clubld", L.t("Buildings"), "",
                                prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true)) { prefs.put(PreferenceKeys.CLUSTER_BUILDINGS, it) } }
                            // Mapbox Standard draws the 3D trees; TomTom/OpenStreetMap have none to switch
                            if (cluster && editClassic && clusterFull && prefs.clusterSource() == "mapbox") item { SetSwitch("st-clutree", L.t("Trees"), "",
                                prefs.b(PreferenceKeys.CLUSTER_TREES, true)) { prefs.put(PreferenceKeys.CLUSTER_TREES, it) } }
                            if (cluster && editClassic && clusterFull) item { SetSwitch("st-clulamp", L.t("Street lamps"), L.t("Mostly seen at night"),
                                prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)) { prefs.put(PreferenceKeys.CLUSTER_LAMPS, it) } }
                            if (cluster && editClassic && clusterFull) item { SetSwitch("st-cluextra", L.t("Map details"), L.t("Facades and landmarks need Buildings on; also paths and street furniture"),
                                prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)) { prefs.put(PreferenceKeys.CLUSTER_EXTRAS, it) } }
                            if (cluster && editClassic) item {
                                val v = (zoomTotal / 5f).roundToInt().coerceIn(-58, 64)
                                SetStepper("st-cluzfine", L.t("Zoom"), (if (v > 0) "+" else "") + "$v",
                                    { prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, ((v - 1) * 5).coerceAtLeast(-290)); prefs.put(PreferenceKeys.CLUSTER_ZOOM, 0) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, ((v + 1) * 5).coerceAtMost(320)); prefs.put(PreferenceKeys.CLUSTER_ZOOM, 0) })
                            }
                            if (cluster && editClassic) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
                                SetStepper("st-cludpitch", L.t("Tilt"), "$v°", { prefs.put(PreferenceKeys.CLUSTER_PITCH, (v - 5).coerceAtLeast(0)) }, { prefs.put(PreferenceKeys.CLUSTER_PITCH, (v + 5).coerceAtMost(75)) })
                            }
                            // places from OpenStreetMap as generic icons on this display's map, each kind
                            // its own switch; petrol starts off (the map draws its own petrol icons)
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
                            // light and camera, this display's own switches, all off to start with;
                            // circling takes the traffic overview's place, as on the main screen
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Light and camera"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(L.t("Applies straight away on the driver's display."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && classicInUse && (clusterFull || prefs.clusterSource() != "mapbox")) item { SetSwitch("st-clusun", L.t("Sun in its real place"),
                                L.t("Light and shadows come from where the sun really is right now, and at night from the moon"),
                                prefs.b(PreferenceKeys.CLUSTER_SUN, false)) { prefs.put(PreferenceKeys.CLUSTER_SUN, it) } }
                            if (cluster) item { SetSwitch("st-cluflat", L.t("Flatten the map to 2D at turns"), "",
                                prefs.b(PreferenceKeys.CLUSTER_FLAT_TURN, false)) { prefs.put(PreferenceKeys.CLUSTER_FLAT_TURN, it) } }
                            if (cluster) item { SetSwitch("st-clupitchsp", L.t("Tilt with speed"), L.t("Your tilt when slow, flatter at speed for a longer view"),
                                prefs.b(PreferenceKeys.CLUSTER_PITCH_SPEED, false)) { prefs.put(PreferenceKeys.CLUSTER_PITCH_SPEED, it) } }
                            if (cluster) item { SetSwitch("st-cluorbit", L.t("Circle the car when stopped"),
                                L.t("After you've been stopped a while, the camera slowly circles your car, and comes back round as soon as you move off. It takes the place of the traffic overview. More work for a slow head unit"),
                                prefs.b(PreferenceKeys.CLUSTER_ORBIT, false)) { prefs.put(PreferenceKeys.CLUSTER_ORBIT, it) } }
                            if (cluster && !prefs.b(PreferenceKeys.CLUSTER_ORBIT, false)) item { SetSwitch("st-clutraffic", L.t("Traffic overview when stopped"),
                                L.t("After 30 seconds stopped (lights, a queue), the map pulls back to a top-down view of the traffic round you, and back again when you move off"),
                                prefs.b(PreferenceKeys.CLUSTER_TRAFFIC_VIEW, false)) { prefs.put(PreferenceKeys.CLUSTER_TRAFFIC_VIEW, it) } }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Window size"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // custom dimensions in px: off is automatic; a size stored before
                            // this switch existed is born on, and turning off keeps it stored
                            // each style keeps its own window size, as on the phone
                            val dimsStyle = if (editHud) "hud" else "classic"
                            val (dimsKey, dimsWKey, dimsHKey) = prefs.clusterDimsKeys(dimsStyle)
                            if (cluster) item { SetSwitch("st-clumapdims", L.t("Custom dimensions"),
                                L.t("Set the driver map size in pixels; off is automatic"),
                                prefs.clusterMapDimsOn(dimsStyle)) {
                                if (it) {
                                    if (prefs.clusterMapW(dimsStyle) == 0) prefs.put(dimsWKey, 1010)
                                    if (prefs.clusterMapH(dimsStyle) == 0) prefs.put(dimsHKey, 376)
                                }
                                prefs.put(dimsKey, it)
                            } }
                            if (cluster && prefs.clusterMapDimsOn(dimsStyle)) item {
                                val v = if (prefs.clusterMapW(dimsStyle) == 0) 1010 else prefs.clusterMapW(dimsStyle)
                                SetStepper("st-clumapw", L.t("Map width"), "$v px", { prefs.put(dimsWKey, (v - 10).coerceAtLeast(400)) }, { prefs.put(dimsWKey, (v + 10).coerceAtMost(1440)) })
                            }
                            if (cluster && prefs.clusterMapDimsOn(dimsStyle)) item {
                                val v = if (prefs.clusterMapH(dimsStyle) == 0) 376 else prefs.clusterMapH(dimsStyle)
                                SetStepper("st-clumaph", L.t("Map height"), "$v px", { prefs.put(dimsHKey, (v - 10).coerceAtLeast(200)) }, { prefs.put(dimsHKey, (v + 10).coerceAtMost(540)) })
                            }
                        }
                        if (driverTab == "arrow") {
                            // one group per element, in the same order as everywhere else:
                            // place, position, width, height, then the element's own extra
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Arrow"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(L.t("The big arrow on the driver's display while guiding"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowpos", L.t("Arrow position"),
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
                                val v = prefs.clusterArrowHudWH().first
                                SetStepper("st-cluarroww", L.t("Arrow width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowHudWH().second
                                SetStepper("st-cluarrowh", L.t("Arrow height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowHudTilt()
                                SetStepper("st-cluarrowtilt", L.t("Arrow tilt"), "$v°",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_TILT, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_TILT, (v + 5).coerceAtMost(60)) })
                            }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Distance"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(L.t("Distance to the next turn and the road, together"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowdistpos", L.t("Distance position"),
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
                                val v = prefs.clusterArrowDistWH().first
                                SetStepper("st-cluarrowdistw", L.t("Distance width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowDistWH().second
                                SetStepper("st-cluarrowdisth", L.t("Distance height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_DIST_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Trip"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && arrowHud) item {
                                SetChoice("st-cluarrowtotal", L.t("Trip place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    prefs.clusterArrowTotalPos()) { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_POS, it) }
                            }
                            if (cluster && arrowHud) item {
                                SetNudgeArrows("st-cluarrowtotalpos", L.t("Trip position"),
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
                                SetStepper("st-cluarrowtotalw", L.t("Trip width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud) item {
                                val v = prefs.clusterArrowTotalWH().second
                                SetStepper("st-cluarrowtotalh", L.t("Trip height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Arrival"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && arrowHud) item { SetSwitch("st-cluarrival", L.t("Destination address on arrival"),
                                L.t("The number and street in the last 500 m, to check against the houses"),
                                prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) { prefs.put(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, it) } }
                            if (cluster && arrowHud && prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) item {
                                SetNudgeArrows("st-cluarrowaddrpos", L.t("Address position"),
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
                                SetStepper("st-cluarrowaddrw", L.t("Address width"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && arrowHud && prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) item {
                                val v = prefs.clusterArrowAddrWH().second
                                SetStepper("st-cluarrowaddrh", L.t("Address height"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_ARROW_ADDR_H, (v + 5).coerceAtMost(200)) })
                            }
                            // Arrow HUD's own window size, as the map styles have
                            // on the Map tab, and its own text size
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Window size"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            val (aDimsKey, aDimsWKey, aDimsHKey) = prefs.clusterDimsKeys("arrow")
                            if (cluster) item { SetSwitch("st-cluarrowdims", L.t("Custom dimensions"),
                                L.t("Set the driver map size in pixels; off is automatic"),
                                prefs.clusterMapDimsOn("arrow")) {
                                if (it) {
                                    if (prefs.clusterMapW("arrow") == 0) prefs.put(aDimsWKey, 1010)
                                    if (prefs.clusterMapH("arrow") == 0) prefs.put(aDimsHKey, 376)
                                }
                                prefs.put(aDimsKey, it)
                            } }
                            if (cluster && prefs.clusterMapDimsOn("arrow")) item {
                                val v = if (prefs.clusterMapW("arrow") == 0) 1010 else prefs.clusterMapW("arrow")
                                SetStepper("st-cluarrowmapw", L.t("Map width"), "$v px", { prefs.put(aDimsWKey, (v - 10).coerceAtLeast(400)) }, { prefs.put(aDimsWKey, (v + 10).coerceAtMost(1440)) })
                            }
                            if (cluster && prefs.clusterMapDimsOn("arrow")) item {
                                val v = if (prefs.clusterMapH("arrow") == 0) 376 else prefs.clusterMapH("arrow")
                                SetStepper("st-cluarrowmaph", L.t("Map height"), "$v px", { prefs.put(aDimsHKey, (v - 10).coerceAtLeast(200)) }, { prefs.put(aDimsHKey, (v + 10).coerceAtMost(540)) })
                            }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Text"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster) item {
                                SetChoice("st-cluarrowtext", L.t("Text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                                    prefs.clusterText("arrow").toString(),
                                    L.t("Distance, road and waiting message")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_TEXT, it.toInt()) }
                            }
                        }
                        if (driverTab == "cardroute") {
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Card and route"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(L.t("Place, size and adjustments apply straight away."), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && classicInUse && hud) item {
                                SetChoice("st-cluprofile-card", L.t("Profile to edit"),
                                    listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD"),
                                    if (editHud) "hud" else "classic",
                                    L.t("Each profile keeps its own sizes")) { CarSettingsCard.driverProfile = it }
                            }
                            // one choice instead of a switch each: the timeline, the mini map, both or neither.
                            // Until it is picked it reads as whatever the two old switches said
                            if (cluster) item {
                                SetChoice("st-cluroute", L.t("Route view"), listOf("timeline" to L.t("Route timeline"), "minimap" to L.t("Route mini map"),
                                    "both" to L.t("Both"), "none" to L.t("Neither")),
                                    prefs.clusterRouteMode()) { prefs.setClusterRouteMode(it) }
                            }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Turn card"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster) item {
                                SetChoice("st-clucardat", L.t("Card place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    cardAnchor) { pick ->
                                    if (prefs.clusterShowsTimeline() &&
                                        pick == prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb"))
                                        prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, cardAnchor)
                                    prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, pick)
                                }
                            }
                            if (cluster) item {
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
                            if (cluster) item {
                                val v = (if (editHud) prefs.clusterHudCardWH() else prefs.clusterCardWH()).first
                                SetStepper("st-clucardw", L.t("Card width"), "$v%",
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_CARD_W else PreferenceKeys.CLUSTER_CARD_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_CARD_W else PreferenceKeys.CLUSTER_CARD_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster) item {
                                val v = (if (editHud) prefs.clusterHudCardWH() else prefs.clusterCardWH()).second
                                SetStepper("st-clucardh", L.t("Card height"), "$v%",
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_CARD_H else PreferenceKeys.CLUSTER_CARD_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_CARD_H else PreferenceKeys.CLUSTER_CARD_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && editClassic) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_CARD_ALPHA, if (prefs.b(PreferenceKeys.GLASS, false)) 35 else 20).coerceIn(0, 70)
                                SetStepper("st-clucardalpha", L.t("Card transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_CARD_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_CARD_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && prefs.clusterShowsTimeline()) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Route timeline"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && prefs.clusterShowsTimeline()) item {
                                SetChoice("st-clutlat", L.t("Timeline place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")) { pick ->
                                    val old = prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")
                                    if (pick == prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct"))
                                        prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, old)
                                    prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, pick)
                                }
                            }
                            if (cluster && prefs.clusterShowsTimeline()) item {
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
                            if (cluster && prefs.clusterShowsTimeline()) item {
                                val v = (if (editHud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).first
                                SetStepper("st-clutlw", L.t("Timeline width"), "$v%",
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_TIMELINE_W else PreferenceKeys.CLUSTER_TIMELINE_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_TIMELINE_W else PreferenceKeys.CLUSTER_TIMELINE_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && prefs.clusterShowsTimeline()) item {
                                val v = (if (editHud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).second
                                SetStepper("st-clutlh", L.t("Timeline height"), "$v%",
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_TIMELINE_H else PreferenceKeys.CLUSTER_TIMELINE_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_TIMELINE_H else PreferenceKeys.CLUSTER_TIMELINE_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && editClassic && prefs.clusterShowsTimeline()) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, 24).coerceIn(0, 70)
                                SetStepper("st-clutlalpha", L.t("Timeline transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && prefs.clusterShowsMiniMap()) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Route mini map"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && prefs.clusterShowsMiniMap()) item {
                                SetChoice("st-cluminiat", L.t("Mini map place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                                    prefs.s(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, "tr")) { prefs.put(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, it) }
                            }
                            if (cluster && prefs.clusterShowsMiniMap()) item {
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
                            if (cluster && prefs.clusterShowsMiniMap()) item {
                                val v = (if (editHud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).first
                                SetStepper("st-cluminiw", L.t("Mini map width"), "$v%",
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_MINI_W else PreferenceKeys.CLUSTER_MINI_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_MINI_W else PreferenceKeys.CLUSTER_MINI_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && prefs.clusterShowsMiniMap()) item {
                                val v = (if (editHud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).second
                                SetStepper("st-cluminih", L.t("Mini map height"), "$v%",
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_MINI_H else PreferenceKeys.CLUSTER_MINI_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editHud) PreferenceKeys.CLUSTER_HUD_MINI_H else PreferenceKeys.CLUSTER_MINI_H, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && editClassic && prefs.clusterShowsMiniMap()) item {
                                val v = prefs.i(PreferenceKeys.CLUSTER_MINI_ALPHA, 24).coerceIn(0, 70)
                                SetStepper("st-cluminialpha", L.t("Mini map transparency"), "$v%",
                                    { prefs.put(PreferenceKeys.CLUSTER_MINI_ALPHA, (v - 5).coerceAtLeast(0)) },
                                    { prefs.put(PreferenceKeys.CLUSTER_MINI_ALPHA, (v + 5).coerceAtMost(70)) })
                            }
                            if (cluster && !arrowHud) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Arrival"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && !arrowHud) item { SetSwitch("st-cluarrival", L.t("Destination address on arrival"),
                                L.t("The number and street in the last 500 m, to check against the houses"),
                                prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) { prefs.put(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, it) } }
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Text"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster) item {
                                val textStyle = if (editHud) "hud" else "classic"
                                SetChoice("st-clut", L.t("Text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                                    prefs.clusterText(textStyle).toString(),
                                    L.t("Turn card and alerts")) {
                                    prefs.put(prefs.clusterTextKey(textStyle), it.toInt()) }
                            }
                        }
                        if (driverTab == "alerts") {
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Alerts"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && classicInUse && (hud || arrowHud)) item {
                                SetChoice("st-cluprofile-alerts", L.t("Profile to edit"),
                                    listOf("classic" to L.t("Classic"), "hud" to if (hud) "Immersive HUD" else "Arrow HUD"),
                                    if (editAlertHud) "hud" else "classic",
                                    L.t("Each profile keeps its own sizes")) { CarSettingsCard.driverProfile = it }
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
                                val v = (if (editAlertHud) prefs.clusterHudAlertWH() else prefs.clusterAlertWH()).first
                                SetStepper("st-clualertw", L.t("Alert width"), "$v%",
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_ALERT_W else PreferenceKeys.CLUSTER_ALERT_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_ALERT_W else PreferenceKeys.CLUSTER_ALERT_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) item {
                                val v = (if (editAlertHud) prefs.clusterHudAlertWH() else prefs.clusterAlertWH()).second
                                SetStepper("st-clualerth", L.t("Alert height"), "$v%",
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_ALERT_H else PreferenceKeys.CLUSTER_ALERT_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_ALERT_H else PreferenceKeys.CLUSTER_ALERT_H, (v + 5).coerceAtMost(200)) })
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
                            // the limit sign is its own element, independent of the alerts above
                            if (cluster) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Speed limit sign"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(L.t("The speed limit sign is independent of the alerts"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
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
                                val v = (if (editAlertHud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).first
                                SetStepper("st-clulimitw", L.t("Speed limit sign width"), "$v%",
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_LIMIT_W else PreferenceKeys.CLUSTER_LIMIT_W, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_LIMIT_W else PreferenceKeys.CLUSTER_LIMIT_W, (v + 5).coerceAtMost(200)) })
                            }
                            if (cluster && prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) item {
                                val v = (if (editAlertHud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).second
                                SetStepper("st-clulimith", L.t("Speed limit sign height"), "$v%",
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_LIMIT_H else PreferenceKeys.CLUSTER_LIMIT_H, (v - 5).coerceAtLeast(10)) },
                                    { prefs.put(if (editAlertHud) PreferenceKeys.CLUSTER_HUD_LIMIT_H else PreferenceKeys.CLUSTER_LIMIT_H, (v + 5).coerceAtMost(200)) })
                            }
                            // Arrow alone has no Card and route tab, so the text size (turn
                            // card and alerts) keeps a home here; with a map style in use it
                            // is on that tab
                            if (cluster && arrowHud && !classicInUse && !hud) item {
                                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                    Text(L.t("Text"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (cluster && arrowHud && !classicInUse && !hud) item {
                                SetChoice("st-clut", L.t("Text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                                    prefs.clusterText("arrow").toString(),
                                    L.t("Distance, road and waiting message")) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_TEXT, it.toInt()) }
                            }
                        }
                    }
                    // ---- Vehicle: its own page beside Panel, in the same five
                    // groups as the phone (model, no route, on the map, lighting,
                    // and the lighting editor, which is on the phone only);
                    // importing a GLB is on the phone, switching models works here
                    else -> {
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Vehicle"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Model, colour, lighting and imported GLB"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val hud = "hud" in prefs.clusterStylesInUse()
                        val hasVehicle = ImportedVehicle.info(prefs) != null
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Model"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Your imported GLB, or the waiting message"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        // the imported vehicle, reflected here: importing
                        // and removing it are on the phone; with none, the
                        // waiting message is the face and this says so
                        val importedInfo = ImportedVehicle.info(prefs)
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(importedInfo?.name ?: L.t("No vehicle imported yet"),
                                    color = c.text, fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                Text(L.t("Import a vehicle GLB on the phone, in the Vehicle settings"),
                                    color = c.sub, fontSize = 13.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (hasVehicle) item { SetSwitch("st-cluvehiclepanel", L.t("Vehicle on the driver's display"),
                            L.t("Show the imported vehicle in 3D on the panel while no route guides; off shows the waiting message"),
                            prefs.b(PreferenceKeys.CLUSTER_VEHICLE_ON_PANEL, true)) { prefs.put(PreferenceKeys.CLUSTER_VEHICLE_ON_PANEL, it) } }
                        item { SetSwitch("st-clucar", L.t("Car model"), L.t("Show your car instead of the arrow"),
                            prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) { prefs.put(PreferenceKeys.CLUSTER_CAR_MODEL, it) } }
                        if (prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) item {
                            SetChoice("st-clucartype", L.t("Car type"),
                                listOf("saloon" to L.t("Saloon"), "hatch" to L.t("Hatchback"), "estate" to L.t("Estate"), "suv" to L.t("SUV"), "pickup" to L.t("Pickup"), "van" to L.t("Van"), "sports" to L.t("Sports"), "polo" to "Polo"),
                                prefs.s(PreferenceKeys.CAR_MODEL, "saloon"),
                                if (prefs.s(PreferenceKeys.CAR_MODEL, "saloon") == "polo")
                                    L.t("Polo model by Ddiaz Design (CC BY-NC-SA)") else "")
                            { prefs.put(PreferenceKeys.CAR_MODEL, it) }
                        }
                        item {
                            SetChoice("st-cluarrowpolocolour", L.t("Vehicle colour"),
                                listOf("#F4F5F7" to L.t("White"), "#B9BEC8" to L.t("Silver"), "#7A808C" to L.t("Grey"), "#3E434D" to L.t("Graphite"), "#2A2D34" to L.t("Black"), "#1E2A4A" to L.t("Navy"),
                                    "#2F6BDF" to L.t("Blue"), "#5FB3E8" to L.t("Sky blue"), "#1FA39A" to L.t("Teal"), "#2E8B57" to L.t("Green"), "#6E8B3D" to L.t("Olive"), "#F2C230" to L.t("Yellow"),
                                    "#F07C28" to L.t("Orange"), "#D7263D" to L.t("Red"), "#8E1B2E" to L.t("Burgundy"), "#7B4FC9" to L.t("Purple"), "#E86FA8" to L.t("Pink"), "#C9A27A" to L.t("Champagne"), "#6B4A35" to L.t("Brown")),
                                prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7"),
                                L.t("Polo model by Ddiaz Design (CC BY-NC-SA)"))
                            { prefs.put(PreferenceKeys.CAR_COLOUR, it) }
                        }
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("No route (Arrow HUD)"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("The vehicle breathing while no route guides"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        item {
                            val v = prefs.clusterArrowPoloSize()
                            SetStepper("st-cluarrowpolosize", L.t("Vehicle size"), "$v%",
                                { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_SIZE, (v - 5).coerceAtLeast(50)) },
                                { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_SIZE, (v + 5).coerceAtMost(200)) })
                        }
                        item {
                            val v = prefs.clusterArrowPoloBreath()
                            SetStepper("st-cluarrowpolobreath", L.t("Vehicle breathing size"), "$v%",
                                { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_BREATH, (v - 10).coerceAtLeast(0)) },
                                { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_BREATH, (v + 10).coerceAtMost(200)) })
                        }
                        if (hasVehicle) item {
                            val v = prefs.clusterArrowPoloAngle()
                            SetStepper("st-cluarrowpoloangle", L.t("Vehicle view angle"), "$v°",
                                { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_ANGLE, (v + 350) % 360) },
                                { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_ANGLE, (v + 10) % 360) })
                        }
                        if (hasVehicle) item {
                            SetChoice("st-cluarrowpolocam", L.t("Vehicle camera height"),
                                listOf("0" to L.t("Low"), "1" to L.t("Usual"), "2" to L.t("High")),
                                prefs.clusterArrowPoloCam().toString(),
                                L.t("How high the camera looks at the breathing vehicle")) {
                                prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_CAM, it.toInt()) }
                        }
                        item {
                            SetNudgeArrows("st-cluarrowpolopos", L.t("Vehicle position"),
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
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("On the map"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("The car or the arrow on the driver's display map"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_CAR_X, 0).coerceIn(-20, 20)
                            SetStepper("st-clucarx", L.t("Car left/right"), (if (v > 0) "+" else "") + "$v",
                                { prefs.put(PreferenceKeys.CLUSTER_CAR_X, (v - 1).coerceAtLeast(-20)) }, { prefs.put(PreferenceKeys.CLUSTER_CAR_X, (v + 1).coerceAtMost(20)) })
                        }
                        item {
                            // past this the stepper would move without the car moving (the framing clamp in
                            // Cluster.follow, which depends on the tilt), so it stops where the car stops
                            val pitch = if (hud) prefs.clusterHudPitch() else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
                            val maxY = (((0.75 - (0.35 + ((pitch - 40) / 35.0).coerceIn(0.0, 1.0) * 0.2)) / 0.04) - 2).toInt().coerceIn(0, 10)
                            val v = prefs.i(PreferenceKeys.CLUSTER_CAR_Y, -2).coerceIn(-10, maxY)
                            SetStepper("st-clucary", L.t("Car up/down"), (if (v > 0) "+" else "") + "$v",
                                { prefs.put(PreferenceKeys.CLUSTER_CAR_Y, (v - 1).coerceAtLeast(-10)) }, { prefs.put(PreferenceKeys.CLUSTER_CAR_Y, (v + 1).coerceAtMost(maxY)) })
                        }
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Car and arrow size"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Percentage of the main screen size, by map zoom"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z13, 55).coerceIn(30, 200)
                            SetStepper("st-cluarr13", L.t("Far away · zoom 13 or less"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, (v + 5).coerceAtMost(200)) })
                        }
                        item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z14, 70).coerceIn(30, 200)
                            SetStepper("st-cluarr14", L.t("Far · zoom 14"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, (v + 5).coerceAtMost(200)) })
                        }
                        item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z15, 85).coerceIn(30, 200)
                            SetStepper("st-cluarr15", L.t("Medium · zoom 15"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, (v + 5).coerceAtMost(200)) })
                        }
                        item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z16, 100).coerceIn(30, 200)
                            SetStepper("st-cluarr16", L.t("Close · zoom 16"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, (v + 5).coerceAtMost(200)) })
                        }
                        item {
                            val v = prefs.i(PreferenceKeys.CLUSTER_ARROW_Z17, 115).coerceIn(30, 200)
                            SetStepper("st-cluarr17", L.t("Very close · zoom 17 or more"), "$v%", { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, (v - 5).coerceAtLeast(30)) }, { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, (v + 5).coerceAtMost(200)) })
                        }
                        if (hasVehicle) item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Lighting"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("The lights of the vehicle while it waits with no route"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        // the fifteen fixed ids, conjugated first and
                        // then one row per id, the same preferences as
                        // the phone; an id with no material on this
                        // model is left out rather than shown dead
                        if (hasVehicle) {
                            val modes = prefs.vehicleLightModes()
                            val pcts = prefs.vehicleLightPcts()
                            fun modeOptions(turn: Boolean) = if (turn) listOf(
                                "auto" to L.t("Automatic"),
                                "blink" to L.t("Blinking"),
                                "on" to L.t("On"), "off" to L.t("Off"))
                            else listOf(
                                "auto" to L.t("Automatic"),
                                "on" to L.t("On"), "off" to L.t("Off"),
                                "breath" to L.t("Breathing"))
                            for (group in LightGroup.entries) {
                                val members = group.ids.filter {
                                    it in availableLightIds }
                                if (members.isEmpty()) continue
                                val memberModes = members.map {
                                    modes[it.key] ?: "auto" }
                                val common = memberModes.distinct()
                                    .singleOrNull() ?: "mixed"
                                item {
                                    SetChoice("st-light-" + group.key,
                                        L.t(group.label),
                                        (if (common == "mixed") listOf(
                                            "mixed" to L.t("Mixed"))
                                        else emptyList()) +
                                            modeOptions(members.all { it.isTurn }),
                                        common,
                                        L.t("Sets every light in the set at once")) {
                                        if (it != "mixed")
                                            prefs.putVehicleLightModes(
                                                members.map { id -> id.key }, it) }
                                }
                                if (memberModes.any { it != "off" }) item {
                                    val v = members.sumOf {
                                        pcts[it.key] ?: 100 } / members.size
                                    SetStepper("st-lightpct-" + group.key,
                                        L.t(group.label) + " · " +
                                            L.t("Intensity"), "$v%",
                                        { prefs.putVehicleLightPcts(
                                            members.map { id -> id.key },
                                            (v - 10).coerceAtLeast(0)) },
                                        { prefs.putVehicleLightPcts(
                                            members.map { id -> id.key },
                                            (v + 10).coerceAtMost(200)) })
                                }
                            }
                            for (id in availableLightIds) {
                                item {
                                    SetChoice("st-light-" + id.key,
                                        L.t(id.label), modeOptions(id.isTurn),
                                        modes[id.key] ?: "auto",
                                        L.t("Automatic lights every light by night and only the DRL by day")) {
                                        prefs.putVehicleLightModes(
                                            listOf(id.key), it) }
                                }
                                if ((modes[id.key] ?: "auto") != "off") item {
                                    val v = pcts[id.key] ?: 100
                                    SetStepper("st-lightpct-" + id.key,
                                        L.t(id.label) + " · " +
                                            L.t("Intensity"), "$v%",
                                        { prefs.putVehicleLightPcts(
                                            listOf(id.key),
                                            (v - 10).coerceAtLeast(0)) },
                                        { prefs.putVehicleLightPcts(
                                            listOf(id.key),
                                            (v + 10).coerceAtMost(200)) })
                                }
                            }
                            if (modes.values.any { it == "breath" }) item {
                                SetSwitch("st-cluarrowpololightbreath",
                                    L.t("Vehicle lights breathing"),
                                    L.t("The lights in breathing mode rise and fall; off, they hold steady"),
                                    prefs.b(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, true)) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, it) }
                            }
                        }
                        if (hasVehicle) item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Lighting editor (advanced)"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Only on the phone, in the Vehicle settings"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A button in a row of them (End route, Route overview, Other routes). With [enabled] off it is
 *  only a label (the Piper "Downloading…" state): same look, dimmed, and no tap target at all. */
@Composable
private fun RowScope.SetButton(id: String, text: String, fill: Color, fg: Color, enabled: Boolean = true, act: () -> Unit) {
    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(fill)
        .then(if (enabled) Modifier.carTap(id, act) else Modifier).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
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

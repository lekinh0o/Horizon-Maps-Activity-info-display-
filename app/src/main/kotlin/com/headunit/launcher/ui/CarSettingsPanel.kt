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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import com.headunit.launcher.ImportedVehicle
import com.headunit.launcher.WaitingMedia
import com.headunit.launcher.L
import com.headunit.launcher.NavEngine
import com.headunit.launcher.PreferenceKeys
import com.headunit.launcher.ui.lighting.LightGroup
import com.headunit.launcher.ui.lighting.LightId
import com.headunit.launcher.ui.lighting.VehicleLightDetector
import com.headunit.launcher.ui.lighting.VehicleLightingProfile
import com.headunit.launcher.ui.lighting.VehicleModelAnalyzer

/**
 * The car's quick settings as a card over the map (on cars that pass taps on to the app): four pages down the side
 * (Driving, Map, Panel, Vehicle), essential only, with big tap targets. Fine tuning (element positions, widths,
 * transparency, places, individual lights, importing) lives on the phone, behind Advanced; nobody calibrates
 * 20 px nudges while driving. The same preferences either way: this is presentation only.
 * Android Auto's own list (CarSettingsScreen) could only be one long list of rows to tap through, which went back to the top
 * after each tap; it's still what a car without taps gets. Both change the same settings.
 */
object CarSettingsCard {
    var open by mutableStateOf(false)
    /** The page showing (kept while the car is connected, so it reopens where it was left). */
    internal var page by mutableIntStateOf(0)
    /** The driver's display profile being edited while style by day and night keeps more than one in use. */
    internal var driverProfile by mutableStateOf("classic")
    internal var scroll: ((Float) -> Unit)? = null

    /** A drag on the car screen while the card is open; true when the card took it. */
    fun scrollBy(dy: Float): Boolean {
        if (!open) return false
        scroll?.invoke(dy)
        return true
    }
}

/** Big tap targets on a full-size car screen (800x480); the small layout keeps its old sizes. */
private val LocalCarBigTargets = compositionLocalOf { false }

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
    // which of the fifteen fixed lighting ids this model wears, so the
    // Vehicle page shows no dead light group: the saved profile when there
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
        Row(Modifier.fillMaxWidth().height(if (small) 44.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(L.t("Settings"), color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Box(Modifier.size(if (small) 42.dp else 52.dp).clip(btnShape(LocalVw.current.rich, if (small) 42.dp else 52.dp)).background(c.tile).carTap("st-back") { actions.closeSettings() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, L.t("Close"), tint = c.text, modifier = Modifier.size(24.dp))
            }
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(if (small) 112.dp else 148.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf(L.t("Driving"), L.t("Map"), L.t("Panel"), L.t("Vehicle")).forEachIndexed { i, name ->
                    Row(Modifier.fillMaxWidth().height(if (small) 44.dp else 64.dp).clip(RoundedCornerShape(12.dp)).carTap("st-tab$i") { CarSettingsCard.page = i },
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(24.dp).clip(RoundedCornerShape(2.dp)).background(if (page == i) c.accent else Color.Transparent))
                        Text(name, color = if (page == i) c.accent else c.text, fontSize = if (small) 17.sp else 18.sp, fontWeight = if (page == i) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
                    }
                }
            }
            CompositionLocalProvider(LocalCarBigTargets provides !small) {
            LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(start = 6.dp), state = listState, verticalArrangement = Arrangement.spacedBy(if (small) 4.dp else 10.dp)) {
                when (page) {
                    // ---- Driving: the route, the voice, what it avoids and the car's GPS.
                    // Piper voice choice and speed, testing and removing the voice, and the
                    // other avoids are on the phone.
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
                        // only until the voice is here: fetching it must not need the phone.
                        // Once ready, testing and removing it are on the phone
                        if (com.headunit.launcher.PiperVoice.state(prefs.piperVoiceId()) != "ready") item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                when (com.headunit.launcher.PiperVoice.state(prefs.piperVoiceId())) {
                                    "downloading" -> SetButton("st-piper-wait", L.t("Downloading…"), c.tile, c.sub, enabled = false) { }
                                    else -> SetButton("st-piper-dl", L.t("Download voice"), c.accent, Color.White) { engine.piperDownload() }
                                }
                            }
                        }
                        item { SetSwitch("st-mw", L.t("Avoid motorways"), "", prefs.b("avoid_motorway", false)) { prefs.put("avoid_motorway", it); reroute() } }
                        item { SetSwitch("st-toll", L.t("Avoid toll roads"), "", prefs.b("avoid_toll", false)) { prefs.put("avoid_toll", it); reroute() } }
                        item { SetSwitch("st-ferry", L.t("Avoid ferries"), "", prefs.b("avoid_ferry", false)) { prefs.put("avoid_ferry", it); reroute() } }
                        // the car's GPS is functional, not a screen setting: it lives here
                        item { SetSwitch("st-cargps", L.t("Use the car's GPS"), L.t("Off uses only the phone's GPS for your position and direction. Try off if the arrow turns sideways or lags behind"), prefs.b(PreferenceKeys.CAR_GPS, true)) { prefs.put(PreferenceKeys.CAR_GPS, it) } }
                    }
                    // ---- Map: view, direction, day and night and cameras only. Arrow size,
                    // junction zoom, traffic lights and the whole car-screen group (overall
                    // size, speedometer, clock, buttons) are on the phone. Day and night
                    // stays: its car-screen source choice exists nowhere on the phone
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
                        item {
                            SetChoice("st-roadpillcolour", L.t("Road name colour"),
                                listOf("blue" to L.t("Default blue"), "card" to L.t("Follow the turn card")),
                                prefs.roadPillColour(),
                                if (prefs.roadPillFollowsCard()) L.t("The road name pill wears the turn card colour on the phone and car screen. The driver's display keeps its style colour")
                                else L.t("On the phone and car screen. The driver's display keeps its style colour")) {
                                prefs.put(PreferenceKeys.ROAD_PILL_COLOUR, it); engine.refreshRoadPillColour() }
                        }
                    }
                    // ---- Panel: the driver's display, essential only. The big style selector
                    // at the top, whose profile is being edited, its window size read back,
                    // text size, HUD colour and alerts; the waiting face lives once, on the
                    // Vehicle page. The old
                    // Map / Arrow / Card and route / Alerts tabs (positions, widths, heights,
                    // transparency, fine zoom, places) are on the phone, behind Advanced
                    2 -> {
                        val cluster = prefs.b(PreferenceKeys.CLUSTER_MAP, true)
                        val stylesInUse = prefs.clusterStylesInUse()
                        val autoStyle = prefs.clusterAutoStyle()
                        val styleOptions = listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD")
                        // the profile the sizes below edit: the picked style, or, with style
                        // by day and night on, the one picked to edit among those in use, so
                        // one style's sizes never unset another's
                        val editStyle = if (!autoStyle) prefs.clusterVisualStyle()
                            else CarSettingsCard.driverProfile.takeIf { it in stylesInUse }
                                ?: listOf("classic", "hud", "arrow").first { it in stylesInUse }
                        val editLabel = styleOptions.first { it.first == editStyle }.second
                        // edited and active-now said out loud, as on the phone
                        val activeLabel = styleOptions.first {
                            it.first == prefs.clusterEffectiveStyle(
                                engine.map.lightNow == "night" || engine.map.lightNow == "dusk") }.second
                        val editingLine = L.t("Editing: {0} · On the panel now: {1}", editLabel, activeLabel)
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Driver's display"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Map, turn card and alerts in the instrument cluster"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        item { SetSwitch("st-clu", L.t("Show on the panel"), L.t("On cars that offer it; applies when Android Auto reconnects"), cluster) { prefs.put(PreferenceKeys.CLUSTER_MAP, it) } }
                        item { SetSwitch("st-showfps", L.t("Show FPS"), L.t("Frames per second on the car screen and the driver's display, to compare performance settings"), prefs.showFps()) { prefs.put(PreferenceKeys.SHOW_FPS, it) } }
                        item {
                            SetChoice("st-perfprofile", L.t("Performance profile"),
                                listOf("quality" to L.t("Quality"), "balanced" to L.t("Balanced"), "performance" to L.t("Performance")),
                                prefs.perfProfile(),
                                L.t("Quality, Balanced or Performance for the car screen and the driver's display, like a phone. Quality is exactly as today; the profile only caps, your other settings keep their values")) { prefs.put(PreferenceKeys.PERF_PROFILE, it) }
                        }
                        item {
                            SetChoice("st-perfprofilepanel", L.t("Driver's display profile"),
                                listOf("follow" to L.t("Follow general"), "quality" to L.t("Quality"), "balanced" to L.t("Balanced"), "performance" to L.t("Performance")),
                                prefs.perfProfilePanelChoice(),
                                L.t("Follow the general profile, or give the driver's display its own")) { prefs.put(PreferenceKeys.PERF_PROFILE_PANEL, it) }
                        }
                        // diagnostics: same capture switch as the phone
                        // (Settings > Performance > Diagnostics); sharing
                        // the file is on the phone, clearing works here
                        item { SetSwitch("st-diaglog", L.t("Capture logs"),
                            L.t("Share or save the log from the phone"),
                            prefs.diagLog()) {
                            prefs.put(PreferenceKeys.DIAG_LOG, it)
                            com.headunit.launcher.AppLog.setEnabled(carCtx, it)
                        } }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SetButton("st-diagclear", L.t("Clear logs"), c.tile, c.text) {
                                    com.headunit.launcher.AppLog.clear(carCtx)
                                    engine.toast(L.t("Logs cleared"), 2500)
                                }
                            }
                        }
                        // the visual style, only while style by day and night is off: with it
                        // on, Day style and Night style below are what counts
                        if (cluster && !autoStyle) item {
                            SetChoice("st-cluvstyle", L.t("Visual style"), styleOptions,
                                prefs.clusterVisualStyle(),
                                editingLine) { prefs.put(PreferenceKeys.CLUSTER_VISUAL_STYLE, it) }
                        }
                        if (cluster) item { SetSwitch("st-cluauto", L.t("Style by day and night"),
                            L.t("The driver's display wears one style by day and another by night, following the main screen's day and night"),
                            autoStyle) { prefs.put(PreferenceKeys.CLUSTER_AUTO_STYLE, it) } }
                        if (cluster && autoStyle) item {
                            SetChoice("st-cludaystyle", L.t("Day style"), styleOptions,
                                prefs.clusterDayStyle()) { prefs.put(PreferenceKeys.CLUSTER_DAY_STYLE, it) }
                        }
                        if (cluster && autoStyle) item {
                            SetChoice("st-clunightstyle", L.t("Night style"), styleOptions,
                                prefs.clusterNightStyle()) { prefs.put(PreferenceKeys.CLUSTER_NIGHT_STYLE, it) }
                        }
                        if (cluster && autoStyle && stylesInUse.size > 1) item {
                            SetChoice("st-cluprofile", L.t("Profile to edit"),
                                styleOptions.filter { it.first in stylesInUse },
                                editStyle,
                                editingLine) { CarSettingsCard.driverProfile = it }
                        }
                        if (cluster) item {
                            SetChoice("st-clut", L.t("Text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                                prefs.clusterText(editStyle).toString(),
                                if (editStyle == "arrow") L.t("Distance, road and waiting message")
                                else L.t("Turn card and alerts")) {
                                prefs.put(prefs.clusterTextKey(editStyle), it.toInt()) }
                        }
                        // the display container (overlay), the same switch
                        // as the phone: the neon rectangle aligned to the
                        // physical display, everything inside it. Size and
                        // position step 4 px a tap, big targets, live on
                        // the panel behind this card
                        if (cluster) {
                            val containerOn = prefs.clusterWindowOutline()
                            val (dimsKey, dimsWKey, dimsHKey) =
                                prefs.clusterDimsKeys(editStyle)
                            item { SetSwitch("st-clucontainer",
                                L.t("Display container (overlay)"),
                                L.t("Neon frame you align to the car display; everything stays inside it"),
                                containerOn) {
                                if (it) {
                                    if (prefs.clusterMapW(editStyle) == 0)
                                        prefs.put(dimsWKey, 1010)
                                    if (prefs.clusterMapH(editStyle) == 0)
                                        prefs.put(dimsHKey, 376)
                                    prefs.put(dimsKey, true)
                                }
                                prefs.put(PreferenceKeys.CLUSTER_WINDOW_OUTLINE, it)
                            } }
                            if (containerOn) item {
                                SetChoice("st-clucontcol", L.t("Container colour"), listOf(
                                    "#22D3EE" to L.t("Cyan"), "#4C8DFF" to L.t("Blue"),
                                    "#3DDC84" to L.t("Green"), "#FFC400" to L.t("Amber"),
                                    "#FF9E00" to L.t("Orange"), "#FF4D5E" to L.t("Red"),
                                    "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"),
                                    "#F2F2F6" to L.t("White")),
                                    prefs.clusterContainerColour()) {
                                    prefs.put(PreferenceKeys.CLUSTER_CONTAINER_COLOUR, it) }
                            }
                            if (containerOn) {
                                val winW = prefs.clusterMapW(editStyle)
                                    .takeIf { it != 0 } ?: 1010
                                val winH = prefs.clusterMapH(editStyle)
                                    .takeIf { it != 0 } ?: 376
                                val (contX, contY) = prefs.clusterContainerXY()
                                item { SetStepper("st-clucontw",
                                    L.t("Container width"), "$winW px",
                                    minus = { prefs.put(dimsWKey,
                                        (winW - 4).coerceIn(400, 1440)) },
                                    plus = { prefs.put(dimsWKey,
                                        (winW + 4).coerceIn(400, 1440)) }) }
                                item { SetStepper("st-cluconth",
                                    L.t("Container height"), "$winH px",
                                    minus = { prefs.put(dimsHKey,
                                        (winH - 4).coerceIn(200, 540)) },
                                    plus = { prefs.put(dimsHKey,
                                        (winH + 4).coerceIn(200, 540)) }) }
                                item { SetArrows("st-clucontpos",
                                    L.t("Container position"), contX, contY,
                                    move = { dx, dy ->
                                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_X,
                                            (contX + dx).coerceIn(-720, 720))
                                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_Y,
                                            (contY + dy).coerceIn(-270, 270))
                                    },
                                    reset = {
                                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_X, 0)
                                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_Y, 0)
                                    }) }
                            } else item {
                                // container off: the edited style's window,
                                // read back only, as before
                                val big = LocalCarBigTargets.current
                                val dimsOn = prefs.clusterMapDimsOn(editStyle)
                                val winW = prefs.clusterMapW(editStyle)
                                    .takeIf { it != 0 } ?: 1010
                                val winH = prefs.clusterMapH(editStyle)
                                    .takeIf { it != 0 } ?: 376
                                Row(Modifier.fillMaxWidth().heightIn(min = if (big) 64.dp else 52.dp).clip(RoundedCornerShape(14.dp)).background(c.tile)
                                    .padding(horizontal = 14.dp, vertical = if (big) 12.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(L.t("Window size"), color = c.text, fontSize = if (big) 18.sp else 17.sp, fontWeight = FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (dimsOn) "$winW×$winH px" else L.t("Automatic"), color = c.text,
                                        fontSize = if (big) 18.sp else 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                        if (cluster && ("hud" in stylesInUse || "arrow" in stylesInUse)) item {
                            SetChoice("st-cluhudcol", L.t("HUD colour"), listOf(
                                "#FF9E00" to L.t("Orange"), "#FFC400" to L.t("Amber"), "#FF4D5E" to L.t("Red"),
                                "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"), "#4C8DFF" to L.t("Blue"),
                                "#22D3EE" to L.t("Cyan"), "#1FC7A6" to L.t("Teal"), "#3DDC84" to L.t("Green"),
                                "#F2F2F6" to L.t("White")),
                                prefs.clusterHudColour()) { prefs.put(PreferenceKeys.CLUSTER_HUD_COLOUR, it) }
                        }
                        // split card, same preferences as the phone: general switch,
                        // each block on/off for the edited style, arrival pill
                        // position and size in px (manoeuvre keeps the card controls)
                        if (cluster && editStyle != "arrow") item {
                            SetSwitch("st-clusplit", L.t("Split card"),
                                L.t("Manoeuvre pill apart from the arrival pill, current road under the arrow"),
                                prefs.clusterCardSplit()) { prefs.put(PreferenceKeys.CLUSTER_CARD_SPLIT, it) }
                        }
                        if (cluster && (editStyle == "arrow" || prefs.clusterCardSplit())) {
                            item { SetSwitch("st-cluturnblock", L.t("Manoeuvre block"),
                                L.t("Arrow, distance and current road"),
                                prefs.clusterCardTurnOn(editStyle)) {
                                prefs.put(prefs.clusterCardTurnKey(editStyle), it) } }
                            item { SetSwitch("st-clutripblock", L.t("Arrival block"),
                                L.t("Arrival hour and time left"),
                                prefs.clusterCardTripOn(editStyle)) {
                                prefs.put(prefs.clusterCardTripKey(editStyle), it) } }
                        }
                        if (cluster && editStyle != "arrow" && prefs.clusterCardSplit()) {
                            item { SetSwitch("st-cluroadpill", L.t("Road name at the arrow"),
                                L.t("Pill under the arrow, in the style's colour"),
                                prefs.clusterRoadPillOn(editStyle)) {
                                prefs.put(prefs.clusterRoadPillKey(editStyle), it) } }
                            if (prefs.clusterRoadPillOn(editStyle)) {
                                val roadPct = prefs.clusterRoadPillSize(editStyle)
                                item { SetStepper("st-cluroadpillsize", L.t("Road name size"),
                                    "$roadPct %",
                                    minus = { prefs.put(prefs.clusterRoadPillSizeKey(editStyle),
                                        (roadPct - 10).coerceIn(70, 200)) },
                                    plus = { prefs.put(prefs.clusterRoadPillSizeKey(editStyle),
                                        (roadPct + 10).coerceIn(70, 200)) }) }
                            }
                        }
                        // the fine card writing percent, same preference and
                        // 5% step as the phone's Turn card group
                        if (cluster && editStyle != "arrow") {
                            val cardTextPct = prefs.clusterCardTextPct(editStyle)
                            item { SetStepper("st-clucardtext", L.t("Card text"),
                                "$cardTextPct %",
                                minus = { prefs.put(prefs.clusterCardTextKey(editStyle),
                                    (cardTextPct - 5).coerceIn(70, 150)) },
                                plus = { prefs.put(prefs.clusterCardTextKey(editStyle),
                                    (cardTextPct + 5).coerceIn(70, 150)) }) }
                        }
                        // car/arrow displacement, same preferences and 4 px step
                        // as the phone (Panel > On the map)
                        if (cluster && editStyle != "arrow") {
                            val carPitch = if ("hud" in prefs.clusterStylesInUse()) prefs.clusterHudPitch()
                                else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
                            val carMaxY = (((0.75 - (0.35 + ((carPitch - 40) / 35.0).coerceIn(0.0, 1.0) * 0.2)) / 0.04) - 2).toInt().coerceIn(0, 10)
                            val carX = prefs.clusterCarXPx()
                            val carY = prefs.clusterCarYPx()
                            item { SetStepper("st-clucarx", L.t("Car left/right"),
                                "$carX px",
                                minus = { prefs.put(PreferenceKeys.CLUSTER_CAR_X_PX,
                                    (carX - 4).coerceIn(-200, 200)) },
                                plus = { prefs.put(PreferenceKeys.CLUSTER_CAR_X_PX,
                                    (carX + 4).coerceIn(-200, 200)) }) }
                            item { SetStepper("st-clucary", L.t("Car up/down"),
                                "$carY px",
                                minus = { prefs.put(PreferenceKeys.CLUSTER_CAR_Y_PX,
                                    (carY - 4).coerceIn(-80, carMaxY * 8)) },
                                plus = { prefs.put(PreferenceKeys.CLUSTER_CAR_Y_PX,
                                    (carY + 4).coerceIn(-80, carMaxY * 8)) }) }
                        }
                        // Classic locator size by zoom and the general
                        // navigation arrow size, same preferences and
                        // defaults as the phone Panel; Immersive keeps
                        // its fixed scale and shows none of it. The px
                        // shown is the 64 px base at 100%, 4 px a step
                        if (cluster && editStyle == "classic") {
                            val zoomSizes = listOf(
                                Triple("st-cluarrowz13", "Far away · zoom 13 or less",
                                    PreferenceKeys.CLUSTER_ARROW_Z13 to 55),
                                Triple("st-cluarrowz14", "Far · zoom 14",
                                    PreferenceKeys.CLUSTER_ARROW_Z14 to 70),
                                Triple("st-cluarrowz15", "Medium · zoom 15",
                                    PreferenceKeys.CLUSTER_ARROW_Z15 to 85),
                                Triple("st-cluarrowz16", "Close · zoom 16",
                                    PreferenceKeys.CLUSTER_ARROW_Z16 to 100),
                                Triple("st-cluarrowz17", "Very close · zoom 17 or more",
                                    PreferenceKeys.CLUSTER_ARROW_Z17 to 115))
                            for ((id, title, keyDefault) in zoomSizes) {
                                val (key, def) = keyDefault
                                val pct = prefs.i(key, def).coerceIn(30, 200)
                                item { SetStepper(id, L.t(title),
                                    "${64 * pct / 100} px",
                                    minus = { prefs.put(key,
                                        (pct - 6).coerceIn(30, 200)) },
                                    plus = { prefs.put(key,
                                        (pct + 6).coerceIn(30, 200)) }) }
                            }
                            val arrowPct = prefs.i(
                                PreferenceKeys.CAR_ARROW_SIZE, 100).coerceIn(30, 180)
                            item { SetStepper("st-cluarrowsize",
                                L.t("Navigation arrow size"), "$arrowPct %",
                                minus = { prefs.put(PreferenceKeys.CAR_ARROW_SIZE,
                                    (arrowPct - 5).coerceIn(30, 180)) },
                                plus = { prefs.put(PreferenceKeys.CAR_ARROW_SIZE,
                                    (arrowPct + 5).coerceIn(30, 180)) }) }
                        }
                        if (cluster && editStyle != "arrow" && prefs.clusterCardSplit() &&
                            prefs.clusterCardTripOn(editStyle)) {
                            val tripPxKey = if (editStyle == "hud")
                                PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PX else PreferenceKeys.CLUSTER_CARD_TRIP_PX
                            val tripPyKey = if (editStyle == "hud")
                                PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PY else PreferenceKeys.CLUSTER_CARD_TRIP_PY
                            val tripWKey = if (editStyle == "hud")
                                PreferenceKeys.CLUSTER_HUD_CARD_TRIP_W else PreferenceKeys.CLUSTER_CARD_TRIP_W
                            val tripHKey = if (editStyle == "hud")
                                PreferenceKeys.CLUSTER_HUD_CARD_TRIP_H else PreferenceKeys.CLUSTER_CARD_TRIP_H
                            val (tripW, tripH) = if (editStyle == "hud")
                                prefs.clusterHudCardTripWH() else prefs.clusterCardTripWH()
                            val tripPx = prefs.i(tripPxKey, 0)
                            val tripPy = prefs.i(tripPyKey, 0)
                            item { SetArrows("st-clusplitpos", L.t("Arrival position"), tripPx, tripPy,
                                move = { dx, dy ->
                                    prefs.put(tripPxKey, (tripPx + dx).coerceIn(-2000, 2000))
                                    prefs.put(tripPyKey, (tripPy + dy).coerceIn(-2000, 2000))
                                },
                                reset = { prefs.put(tripPxKey, 0); prefs.put(tripPyKey, 0) }) }
                            item { SetStepper("st-clusplitw", L.t("Arrival width"),
                                "${320 * tripW / 100} px",
                                minus = { prefs.put(tripWKey,
                                    (tripW - (400 / 320).coerceAtLeast(1)).coerceIn(10, 200)) },
                                plus = { prefs.put(tripWKey,
                                    (tripW + (400 / 320).coerceAtLeast(1)).coerceIn(10, 200)) }) }
                            item { SetStepper("st-clusplith", L.t("Arrival height"),
                                "${48 * tripH / 100} px",
                                minus = { prefs.put(tripHKey,
                                    (tripH - (400 / 48).coerceAtLeast(1)).coerceIn(10, 200)) },
                                plus = { prefs.put(tripHKey,
                                    (tripH + (400 / 48).coerceAtLeast(1)).coerceIn(10, 200)) }) }
                        }
                        if (cluster) item { SetSwitch("st-clualert", L.t("Show alerts"), L.t("Speed, camera and hazard warnings below the turn card"),
                            prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) { prefs.put(PreferenceKeys.CLUSTER_ALERTS, it) } }
                        // how alerts behave, the same preferences as the phone's
                        // Panel alerts group: one engine, so they hold on the
                        // panel, the phone and this screen alike, and they are
                        // not gated by Show alerts above, which is only the
                        // panel's own switch. The stepper that does not apply
                        // to the way picked is not shown
                        if (cluster) {
                            val dismiss = prefs.s(PreferenceKeys.ALERT_DISMISS, "time")
                                .takeIf { it in setOf("time", "pass", "dist") } ?: "time"
                            item { SetChoice("st-alertdismiss", L.t("How alerts go away"),
                                listOf("time" to L.t("By time"),
                                    "pass" to L.t("When you pass it"),
                                    "dist" to L.t("By distance")),
                                dismiss,
                                L.t("On the panel, the phone and the car screen; alerts with no place ahead always go by time")) {
                                prefs.put(PreferenceKeys.ALERT_DISMISS, it) } }
                            if (dismiss == "time") {
                                val cur = prefs.i(PreferenceKeys.ALERT_TIME_SEC, 0)
                                item { SetStepper("st-alerttime", L.t("Alert time"),
                                    if (cur <= 0) L.t("Automatic") else "$cur s",
                                    minus = { prefs.put(PreferenceKeys.ALERT_TIME_SEC,
                                        if (cur <= 0) 7 else (cur.coerceIn(3, 60) - 1).coerceIn(3, 60)) },
                                    plus = { prefs.put(PreferenceKeys.ALERT_TIME_SEC,
                                        if (cur <= 0) 9 else (cur.coerceIn(3, 60) + 1).coerceIn(3, 60)) }) }
                                if (cur > 0) item {
                                    Row(Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SetButton("st-alerttimeauto", L.t("Automatic"), c.tile, c.text) {
                                            prefs.put(PreferenceKeys.ALERT_TIME_SEC, 0) }
                                    }
                                }
                            }
                            if (dismiss == "dist") {
                                val distM = ((prefs.i(PreferenceKeys.ALERT_DIST_M, 500)
                                    .coerceIn(100, 1500) + 25) / 50 * 50).coerceIn(100, 1500)
                                item { SetStepper("st-alertdist", L.t("Show from"), "$distM m",
                                    minus = { prefs.put(PreferenceKeys.ALERT_DIST_M,
                                        (distM - 50).coerceIn(100, 1500)) },
                                    plus = { prefs.put(PreferenceKeys.ALERT_DIST_M,
                                        (distM + 50).coerceIn(100, 1500)) }) }
                            }
                            item { SetChoice("st-alertstack", L.t("Several alerts"),
                                listOf("queue" to L.t("Queue"), "pile" to L.t("Pile")),
                                if (prefs.s(PreferenceKeys.ALERT_STACK, "queue") == "pile")
                                    "pile" else "queue",
                                L.t("Queue shows one at a time; pile stacks up to three, as the space allows")) {
                                prefs.put(PreferenceKeys.ALERT_STACK, it) } }
                        }
                        // the panel alert's own look, the same preferences, steps and
                        // defaults as the phone (Panel > Advanced > Alerts, and the
                        // colour in Panel): colour by kind or the one picked colour,
                        // position 4 px a tap, width and height in px at the same
                        // 380x92 base and 4 px step - Classic its own pair, Immersive
                        // and Arrow the shared HUD pair, by the profile being edited
                        // above, so one style's size never unsets another's. Gated by
                        // Show alerts, as on the phone: with it off they would be dead
                        if (cluster && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) {
                            val byKind = prefs.b(
                                PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true)
                            item { SetSwitch("st-clualertkind",
                                L.t("Alert colour by kind"),
                                L.t("Red for cameras and limits, teal for zones, blue for plans and rain, amber for the rest"),
                                byKind) {
                                prefs.put(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, it) } }
                            if (!byKind) item { SetChoice("st-clualertcol",
                                L.t("Alert colour"), listOf(
                                    "#FF9E00" to L.t("Orange"), "#FFC400" to L.t("Amber"),
                                    "#FF4D5E" to L.t("Red"), "#FF6FB5" to L.t("Pink"),
                                    "#A56BFF" to L.t("Purple"), "#4C8DFF" to L.t("Blue"),
                                    "#22D3EE" to L.t("Cyan"), "#1FC7A6" to L.t("Teal"),
                                    "#3DDC84" to L.t("Green"), "#F2F2F6" to L.t("White")),
                                prefs.clusterAlertColour()) {
                                prefs.put(PreferenceKeys.CLUSTER_ALERT_COLOUR, it) } }
                            val alertPx = prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0)
                            val alertPy = prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0)
                            item { SetArrows("st-clualertpos", L.t("Alert position"),
                                alertPx, alertPy,
                                move = { dx, dy ->
                                    prefs.put(PreferenceKeys.CLUSTER_ALERT_PX,
                                        (alertPx + dx).coerceIn(-2000, 2000))
                                    prefs.put(PreferenceKeys.CLUSTER_ALERT_PY,
                                        (alertPy + dy).coerceIn(-2000, 2000))
                                },
                                reset = {
                                    prefs.put(PreferenceKeys.CLUSTER_ALERT_PX, 0)
                                    prefs.put(PreferenceKeys.CLUSTER_ALERT_PY, 0)
                                }) }
                            val alertWKey = if (editStyle == "classic")
                                PreferenceKeys.CLUSTER_ALERT_W
                                else PreferenceKeys.CLUSTER_HUD_ALERT_W
                            val alertHKey = if (editStyle == "classic")
                                PreferenceKeys.CLUSTER_ALERT_H
                                else PreferenceKeys.CLUSTER_HUD_ALERT_H
                            val (alertW, alertH) = if (editStyle == "classic")
                                prefs.clusterAlertWH() else prefs.clusterHudAlertWH()
                            item { SetStepper("st-clualertw", L.t("Alert width"),
                                "${Math.round(380f * alertW / 100f)} px",
                                minus = { prefs.put(alertWKey,
                                    Math.round((380f * alertW / 100f - 4f) * 100f / 380f)
                                        .coerceIn(10, 200)) },
                                plus = { prefs.put(alertWKey,
                                    Math.round((380f * alertW / 100f + 4f) * 100f / 380f)
                                        .coerceIn(10, 200)) }) }
                            item { SetStepper("st-clualerth", L.t("Alert height"),
                                "${Math.round(92f * alertH / 100f)} px",
                                minus = { prefs.put(alertHKey,
                                    Math.round((92f * alertH / 100f - 4f) * 100f / 92f)
                                        .coerceIn(10, 200)) },
                                plus = { prefs.put(alertHKey,
                                    Math.round((92f * alertH / 100f + 4f) * 100f / 92f)
                                        .coerceIn(10, 200)) }) }
                        }
                    }
                    // ---- Vehicle: the waiting-face selector and the conjugated lighting groups,
                    // with Automatic in plain sight in every group. Importing, colour, the
                    // no-route and on-map fine tuning, group intensity and the fifteen
                    // individual light ids are on the phone
                    else -> {
                        val hasVehicle = ImportedVehicle.info(prefs) != null
                        item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Vehicle"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Model, colour, lighting and imported GLB"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        item { SetChoice("st-cluvehiclepanel", L.t("Waiting screen"),
                            listOf("phrase" to L.t("Phrase")) +
                                (if (WaitingMedia.info(prefs) != null)
                                    listOf("media" to L.t("Video or GIF"))
                                else emptyList()) +
                                (if (hasVehicle) listOf(
                                    "vehicle" to L.t("Vehicle"))
                                else emptyList()),
                            prefs.clusterWaitingFace(hasVehicle,
                                WaitingMedia.info(prefs) != null),
                            L.t("What Arrow HUD shows while no route guides")) {
                            prefs.setClusterWaitingFace(it) } }
                        if (hasVehicle) item {
                            SetSwitch("st-vehiclelightpost",
                                L.t("Light vehicle post-processing"),
                                L.t("Smaller bloom, medium HDR buffer and a scaled import confirmation; off keeps full quality"),
                                prefs.vehicleLightPost()) {
                                prefs.put(PreferenceKeys.VEHICLE_LIGHT_POST, it) }
                        }
                        if (hasVehicle) item {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp)) {
                                Text(L.t("Lighting"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(L.t("Automatic lights every light by night and only the DRL by day"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        // the conjugated groups only, the same preferences as the phone;
                        // a group with no material on this model is left out rather than
                        // shown dead, and the individual ids stay on the phone
                        if (hasVehicle) {
                            val modes = prefs.vehicleLightModes()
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
                            }
                            if (modes.values.any { it == "breath" }) item {
                                SetSwitch("st-cluarrowpololightbreath",
                                    L.t("Vehicle lights breathing"),
                                    L.t("The lights in breathing mode rise and fall; off, they hold steady"),
                                    prefs.b(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, true)) {
                                    prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, it) }
                            }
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
    val big = LocalCarBigTargets.current
    Box(Modifier.weight(1f).height(if (big) 56.dp else 44.dp).clip(RoundedCornerShape(14.dp)).background(fill)
        .then(if (enabled) Modifier.carTap(id, act) else Modifier).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = if (big) 16.sp else 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


/** A size stepped 4 px a tap, centred: 2 px to each side. */
@Composable
private fun SetStepper(id: String, title: String, value: String,
                       minus: () -> Unit, plus: () -> Unit) {
    val c = LocalVw.current
    val big = LocalCarBigTargets.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile)
        .padding(horizontal = 14.dp, vertical = if (big) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = c.text, fontSize = if (big) 18.sp else 17.sp,
            fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        for ((glyph, act) in listOf("−" to minus, "+" to plus)) {
            Box(Modifier.size(if (big) 56.dp else 44.dp)
                .clip(RoundedCornerShape(14.dp)).background(c.line)
                .carTap(id + glyph, act), contentAlignment = Alignment.Center) {
                Text(glyph, color = c.text, fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold)
            }
            if (glyph == "−") Text(value, color = c.text,
                fontSize = if (big) 18.sp else 17.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Arrows that move something on the panel 4 px a tap, with reset. */
@Composable
private fun SetArrows(id: String, title: String, x: Int, y: Int,
                      move: (Int, Int) -> Unit, reset: () -> Unit) {
    val c = LocalVw.current
    val big = LocalCarBigTargets.current
    fun signed(v: Int) = (if (v > 0) "+" else "") + "$v"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(c.tile)
        .padding(horizontal = 14.dp, vertical = if (big) 12.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title + " · x " + signed(x) + " · y " + signed(y), color = c.text,
            fontSize = if (big) 18.sp else 17.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            for ((glyph, dx, dy) in listOf(Triple("◀", -4, 0),
                    Triple("▲", 0, -4), Triple("▼", 0, 4), Triple("▶", 4, 0))) {
                Box(Modifier.size(if (big) 56.dp else 44.dp)
                    .clip(RoundedCornerShape(14.dp)).background(c.line)
                    .carTap(id + glyph) { move(dx, dy) },
                    contentAlignment = Alignment.Center) {
                    Text(glyph, color = c.text, fontSize = 18.sp)
                }
            }
            Box(Modifier.height(if (big) 56.dp else 44.dp)
                .clip(RoundedCornerShape(14.dp)).background(c.line)
                .carTap(id + "-reset", reset)
                .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(L.t("Reset"), color = c.text, fontSize = 15.sp,
                    fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** A setting that's on or off: the whole row is the switch. */
@Composable
private fun SetSwitch(id: String, title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    val c = LocalVw.current
    val big = LocalCarBigTargets.current
    Row(Modifier.fillMaxWidth().heightIn(min = if (big) 64.dp else 52.dp).clip(RoundedCornerShape(14.dp)).background(c.tile).carTap(id) { set(!on) }.padding(horizontal = 14.dp, vertical = if (big) 12.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = if (big) 18.sp else 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(start = 10.dp).width(50.dp).height(28.dp).clip(RoundedCornerShape(50)).background(if (on) c.accent else c.line).padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** A setting with a few values: all of them showing, the one picked lit up; tap another to change.
 *  More than six values (the HUD colour) wrap four to a row, or the labels would be squeezed to
 *  nothing in one row. */
@Composable
private fun SetChoice(id: String, title: String, options: List<Pair<String, String>>, current: String, sub: String = "", pick: (String) -> Unit) {
    val c = LocalVw.current
    val big = LocalCarBigTargets.current
    val chip = if (big) 52.dp else 38.dp
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tile).padding(horizontal = 10.dp, vertical = if (big) 12.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = c.text, fontSize = if (big) 18.sp else 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        if (sub.isNotBlank()) Text(sub, color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        val rows = if (options.size <= 6) listOf(options) else options.chunked(4)
        for (row in rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((key, label) in row) {
                val sel = key == current
                Box(Modifier.weight(1f).height(chip).clip(RoundedCornerShape(50)).background(if (sel) c.accent else c.line).carTap("$id-$key") { pick(key) }.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (sel) Color.White else c.text, fontSize = if (big) 15.sp else 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(rows.maxOf { it.size } - row.size) { Box(Modifier.weight(1f).height(chip)) }
        }
        }
    }
}

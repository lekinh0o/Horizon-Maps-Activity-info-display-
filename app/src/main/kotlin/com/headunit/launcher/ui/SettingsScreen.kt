
package com.headunit.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Switch
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.DriveEta
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.headunit.launcher.BuildConfig
import com.headunit.launcher.AlertInfo
import com.headunit.launcher.FuelFinder
import com.headunit.launcher.Geo
import com.headunit.launcher.L
import com.headunit.launcher.NavEngine
import com.headunit.launcher.OfflinePlaces
import com.headunit.launcher.PiperVoice
import com.headunit.launcher.ImportedVehicle
import com.headunit.launcher.WaitingMedia
import com.headunit.launcher.OwnModel
import com.headunit.launcher.ui.lighting.LightGroup
import com.headunit.launcher.ui.lighting.LightId
import com.headunit.launcher.ui.lighting.VehicleLightDetector
import com.headunit.launcher.ui.lighting.VehicleLightingProfile
import com.headunit.launcher.ui.lighting.VehicleModelAnalyzer
import com.headunit.launcher.Place
import com.headunit.launcher.Trip
import com.headunit.launcher.Prefs
import com.headunit.launcher.LL
import com.headunit.launcher.MapBinding
import com.headunit.launcher.MapboxRest
import com.headunit.launcher.OsmStyle
import com.headunit.launcher.TomTomRest
import com.headunit.launcher.car.ClusterArrowHudView
import com.headunit.launcher.car.ClusterMiniMapView
import com.headunit.launcher.car.ClusterTimelineView
import com.headunit.launcher.PreferenceKeys
import com.headunit.launcher.carSpeedSpot
import com.headunit.launcher.setCarSpeedSpot
import com.headunit.launcher.locatorStyle
import com.headunit.launcher.mapSource
import com.headunit.launcher.setMapboxToken
import com.headunit.launcher.mapDetail
import com.headunit.launcher.turnCardColourInt
import com.headunit.launcher.setApiKey
import com.headunit.launcher.Zones
import com.headunit.launcher.Vehicle
import kotlinx.coroutines.Dispatchers
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A settings section; [heading] puts a small group heading (Map, Driving, You, Device, Panel) above it in the list. */
private class Section(val title: String, val sub: String, val icon: ImageVector, val tint: Color, val heading: String? = null)

// (the order here is the order in the list; SettingsIndex refers to them by number)
// (made each time it's read, so the names follow a change of language straight away)
private val sections: List<Section> get() = listOf(
    Section(L.t("Map style"), L.t("Colours, day and night, map detail"), Icons.Rounded.Map, Color(0xFF4C8DFF), "MAP"),
    Section(L.t("Light & 3D"), L.t("Light, shadows, map view, 3D, sky"), Icons.Rounded.WbTwilight, Color(0xFF4C8DFF)),
    Section(L.t("Weather"), L.t("Live weather, rain, snow, fog, radar, forecasts"), Icons.Rounded.Cloud, Color(0xFF4C8DFF)),
    Section(L.t("On the map"), L.t("Traffic, lights, cameras, signs, lamps"), Icons.Rounded.Traffic, Color(0xFF4C8DFF)),
    Section(L.t("Your arrow & route line"), L.t("Arrow or car, colours, route look"), Icons.Rounded.Navigation, Color(0xFF4C8DFF)),
    Section(L.t("Routes"), L.t("Vehicle, avoid, choosing, starting"), Icons.Rounded.Route, Color(0xFF12A4B4), "DRIVING"),
    Section(L.t("Turn card & lanes"), L.t("Signs, lanes, trip card, arriving"), Icons.Rounded.TurnRight, Color(0xFF12A4B4)),
    Section(L.t("Alerts"), L.t("Speed, cameras, hazards, reports"), Icons.Rounded.NotificationsActive, Color(0xFF12A4B4)),
    Section(L.t("Sound & voice"), L.t("Spoken directions and volume"), Icons.Rounded.VolumeUp, Color(0xFF12A4B4)),
    Section(L.t("While driving"), L.t("Road name, tunnels, media, locking"), Icons.Rounded.DriveEta, Color(0xFF12A4B4)),
    Section(L.t("Places & trips"), L.t("Home, work, favourites, sharing, trip log"), Icons.Rounded.Star, Color(0xFFF29900), "YOU"),
    Section(L.t("Fuel & charging"), L.t("Your fuel, prices, electric car"), Icons.Rounded.LocalGasStation, Color(0xFFF29900)),
    Section(L.t("Offline maps"), L.t("Maps, routes and town names with no signal"), Icons.Rounded.CloudDownload, Color(0xFFF29900)),
    Section(L.t("Screen & sizes"), L.t("Brightness, sizes, speed, card positions, units"), Icons.Rounded.BrightnessMedium, Color(0xFF9CA4BF), "DEVICE"),
    Section(L.t("Android Auto"), L.t("Car-screen sizes and setting it up"), Icons.Rounded.DirectionsCar, Color(0xFF9CA4BF)),
    Section(L.t("Performance"), L.t("Smoothness on slower head units, demo"), Icons.Rounded.Speed, Color(0xFF9CA4BF)),
    Section(L.t("Keys & accounts"), L.t("Map keys and search"), Icons.Rounded.VpnKey, Color(0xFF9CA4BF)),
    Section(L.t("About & backup"), L.t("Feedback, updates, permissions, backup"), Icons.Rounded.Info, Color(0xFF9CA4BF)),
    // (last in the list so every number above stays the same; shown under Map > Device)
    Section(L.t("Basics"), L.t("Language and units"), Icons.Rounded.Tune, Color(0xFF34A853)),
    // (also last, for the same reason; these two are the Panel and Vehicle destinations)
    Section(L.t("Driver's display"), L.t("Map, turn card and alerts in the instrument cluster"), Icons.Rounded.Navigation, Color(0xFF9CA4BF), "PANEL"),
    Section(L.t("Vehicle"), L.t("Model, colour, lighting and imported GLB"), Icons.Rounded.DirectionsCar, Color(0xFF9CA4BF)),
)

// Basics is number 18 and Panel/Vehicle 19/20 so that no section's number
// changed (SettingsIndex, the saved page and the "open Settings at..."
// shortcuts all use them); the destinations above carry the shown order.

/** Lets a row in one page open another page (and light up the setting there): the page number, and the setting's title. */
internal val LocalSettingsGo = androidx.compose.runtime.compositionLocalOf<(Int, String?) -> Unit> { { _, _ -> } }

/** Every setting in one screen: sections on the left, the chosen section on the right, in the map screen's soft style. */
@Composable
fun SettingsScreen(prefs: Prefs, engine: NavEngine, onClose: () -> Unit) {
    val base = LocalVw.current
    val v = remember(base) { navVw(base) }
    CompositionLocalProvider(LocalVw provides v) { SettingsBody(prefs, engine, onClose) }
}

/**
 * One disclosure row: a tappable header card with a chevron, and its
 * content under it only while open. Fine adjustment lives behind these
 * (Advanced, Individual lights) instead of in the first screenful; the
 * settings search opens the relevant one when it jumps to a setting
 * inside, so nothing hidden is unreachable.
 */
@Composable
private fun SDisclosure(title: String, sub: String? = null, open: Boolean,
                        onToggle: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalVw.current
    SGroup {
        SItem(title, sub, onClick = onToggle) {
            Icon(Icons.Rounded.ChevronRight, null, tint = c.sub,
                modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = if (open) 90f else 0f })
        }
    }
    if (open) content()
}

/** The three destinations of the minimalist phone interface, in mockup order. */
private val destinations = listOf(
    Triple("panel", "Panel", Icons.Rounded.Navigation),
    Triple("vehicle", "Vehicle", Icons.Rounded.DirectionsCar),
    Triple("map", "Map", Icons.Rounded.Map),
)

/** Panel / Vehicle / Map: a bottom bar on a narrow screen, a slim rail on a wide one. */
@Composable
private fun DestinationNav(dest: String, vertical: Boolean, onPick: (String) -> Unit) {
    val c = LocalVw.current
    val pick: @Composable (Triple<String, String, ImageVector>, Modifier) -> Unit = { (id, label, icon), mod ->
        val on = id == dest
        Column(
            mod.clip(RoundedCornerShape(16.dp))
                .background(if (on) c.accent.copy(alpha = 0.14f) else Color.Transparent)
                .clickable { onPick(id) }.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, null, tint = if (on) c.accent else c.sub, modifier = Modifier.size(24.dp))
            Text(L.t(label), color = if (on) c.accent else c.sub, fontSize = 13.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        }
    }
    if (vertical) Column(
        Modifier.width(92.dp).fillMaxHeight().clip(Look.PanelShape).background(c.panel).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (d in destinations) pick(d, Modifier.fillMaxWidth())
    } else Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.panel).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (d in destinations) pick(d, Modifier.weight(1f))
    }
}

/**
 * The Map destination's home: the sections the driver actually opens
 * (map style, on the map, alerts, voice, places) straight as rows, and
 * everything else - weather, fuel, electric, keys, offline, backup -
 * behind one "More settings", grouped as before. Sections keep their
 * numbers and open as subpages with a back arrow; the settings search
 * jumps straight to any of them, hidden or not.
 */
@Composable
private fun MapHomeSection(onOpen: (Int) -> Unit) {
    val c = LocalVw.current
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    val essential = listOf(0, 3, 7, 8, 10)
    val groups = listOf(
        "MAP" to listOf(1, 2, 4),
        "DRIVING" to listOf(5, 6, 9),
        "YOU" to listOf(11, 12),
        "DEVICE" to listOf(13, 14, 15, 16, 17, 18),
    )
    SGroup {
        for (i in essential) {
            val sec = sections[i]
            SItem(sec.title, sec.sub, onClick = { onOpen(i) }) {
                Icon(Icons.Rounded.ChevronRight, null, tint = c.sub, modifier = Modifier.size(22.dp))
            }
        }
    }
    SDisclosure(L.t("More settings"), open = moreOpen,
        onToggle = { moreOpen = !moreOpen }) {
        for ((heading, members) in groups) {
            SDisclosure(L.t(heading), open = openGroup == heading,
                onToggle = { openGroup = if (openGroup == heading) null else heading }) {
                SGroup {
                    for (i in members) {
                        val sec = sections[i]
                        SItem(sec.title, sec.sub, onClick = { onOpen(i) }) {
                            Icon(Icons.Rounded.ChevronRight, null, tint = c.sub, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBody(prefs: Prefs, engine: NavEngine, onClose: () -> Unit) {
    val c = LocalVw.current
    // opens on the page you were last on (kept between visits); the page
    // numbers are unchanged, they now sit under the three destinations
    // (Panel is section 19, Vehicle 20, every other section under Map)
    var cat by rememberSaveable { mutableIntStateOf(prefs.i("settingscat", 18).coerceIn(0, sections.size - 1)) }
    androidx.compose.runtime.LaunchedEffect(cat) { prefs.put("settingscat", cat) }
    val narrowS = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 720
    // the Map destination's home (its four group rows) instead of a section
    var mapHome by rememberSaveable { mutableStateOf(false) }
    val dest = if (mapHome) "map" else when (cat) { 19 -> "panel"; 20 -> "vehicle"; else -> "map" }
    val mapSubpage = !mapHome && cat !in 19..20
    androidx.activity.compose.BackHandler(enabled = mapSubpage) { mapHome = true }
    // which driver-display profile the Panel destination edits. With style
    // by day and night off, picking a style in the selector also activates
    // it; with it on, the selector only chooses between the day and night
    // profiles and the active style is untouched. A jump from the search
    // may point it at another profile so that setting can be shown at all,
    // without activating it - "Editing: ..." says whose controls these are
    var editing by rememberSaveable {
        mutableStateOf(
            (if (prefs.clusterAutoStyle()) prefs.clusterDayStyle()
             else prefs.s(PreferenceKeys.CLUSTER_VISUAL_STYLE, "classic"))
                .takeIf { it in setOf("classic", "hud", "arrow") } ?: "classic")
    }
    // the Google Play testers invitation, opened from the banner on the Map home
    var playInvite by remember { mutableStateOf(false) }
    // Horizon Maps Plus (Play edition, once its key server is set up)
    var plusOpen by remember { mutableStateOf(false) }
    if (plusOpen) PlusDialog { plusOpen = false }
    if (playInvite) PlayInviteDialog(c.dark) { how ->
        // (from here "Not now" just closes it; "Don't show again" or opening Play also stops the popup on the map)
        if (how != InviteClose.LATER) prefs.put(PreferenceKeys.PLAY_INVITE, "never")
        playInvite = false
    }
    var query by remember { mutableStateOf("") }
    var highlight by remember { mutableStateOf<String?>(null) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val matches = remember(query) {
        if (words.isEmpty()) emptyList() else settingsIndex.filter { r ->
            // (English and the chosen language both match, so "Sprache" and "language" find the same setting)
            val hay = (r.title + " " + L.t(r.title) + " " + r.sub + " " + r.group + " " + L.t(r.group) + " " + sections[r.section].title).lowercase()
            words.all { hay.contains(it) }
        }.sortedBy { val t = it.title.lowercase() + " " + L.t(it.title).lowercase(); if (t.startsWith(words[0]) || L.t(it.title).lowercase().startsWith(words[0])) 0 else if (t.contains(words[0])) 1 else 2 }.take(40)
    }
    fun go(to: Int, find: String?) { cat = to; highlight = find; mapHome = false; query = "" }
    CompositionLocalProvider(LocalSettingsGo provides { to: Int, find: String? -> go(to, find) }) {
    Column(Modifier.fillMaxSize().background(c.bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // search every setting by name, on top of every destination; the
        // arrow goes back to the Map home from a subpage, else to the map
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(Look.HEAD_BTN).clip(CircleShape).background(c.tile)
                .pressClick { if (mapSubpage) mapHome = true else onClose() },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ArrowBack,
                    L.t(if (mapSubpage) "All settings" else "Back to the map"),
                    tint = c.text, modifier = Modifier.size(24.dp))
            }
            Row(
                Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(50)).background(c.tile).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.sub, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(L.t("Search settings"), color = c.sub, fontSize = 16.sp)
                    androidx.compose.foundation.text.BasicTextField(
                        value = query, onValueChange = { query = it; highlight = null }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 16.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) Icon(Icons.Rounded.Close, L.t("Clear"), tint = c.sub, modifier = Modifier.size(20.dp).clickable { query = ""; focus.clearFocus() })
            }
        }
        if (words.isNotEmpty()) {
            // the search results take the content's place; picking one opens
            // its section (and destination) with the setting lit up, opening
            // any disclosure it lives behind
            Column(
                Modifier.weight(1f).fillMaxWidth().clip(Look.PanelShape).background(c.panel)
                    .verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (matches.isEmpty()) Text(L.t("Nothing matches \"{0}\"", query.trim()), color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                matches.forEach { r ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable {
                            go(r.section, r.title); focus.clearFocus()
                        }.padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(L.t(r.title), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(sections[r.section].title + (if (r.group.isNotBlank()) " · " + L.t(r.group) else ""), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // wide: the slim rail beside the content; narrow: the bottom bar below it
            if (!narrowS) DestinationNav(dest, vertical = true) { pick ->
                highlight = null
                when (pick) { "panel" -> { cat = 19; mapHome = false }; "vehicle" -> { cat = 20; mapHome = false }; else -> mapHome = true }
            }
            // the chosen page (each opens at the top), sliding up gently into place;
            // -1 is the Map home, every other number is its old section
            androidx.compose.animation.AnimatedContent(
                targetState = if (mapHome) -1 else cat,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 60)) +
                        androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(260)) { it / 24 }) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
                },
                label = "section",
            ) { page ->
              CompositionLocalProvider(LocalSettingHighlight provides highlight) {
               // the map pages show the real map at the top, so every change can be seen as it's made
               val withPreview = page in 0..3
               val cardsPreview = page == 6 || page == 13 || page == 14
               val clusterPreview = page == 19 || page == 20
               // (the card preview stays put at the top while the settings scroll under it, so each change can be seen without scrolling
               // back up. In landscape it always does, kept to under two fifths of the height on a short screen (a phone on its side) so the
               // settings keep room; upright it's taller, and only a really short upright screen scrolls it away with the settings)
               val confS = androidx.compose.ui.platform.LocalConfiguration.current
               val pinCards = !narrowS || confS.screenHeightDp >= 560
               val cardsMaxH = if (narrowS) minOf(360f, confS.screenHeightDp * 0.45f) else minOf(260f, confS.screenHeightDp * 0.38f)
               // (in portrait too the preview now stays at the top while the settings scroll under it, as in landscape, so a change
               // can be seen as it's made, GitHub #124. Only a really short screen still scrolls it away, to leave room for the settings)
               val pinPreview = !narrowS || androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 600
               val scroll = rememberScrollState()
               // the destination's name and line, as in the mockup; a Map subpage
               // keeps its own section name and line instead
               val pageTitle = when (page) {
                   -1 -> L.t("Map"); 19 -> L.t("Panel"); 20 -> L.t("Vehicle"); else -> sections[page].title
               }
               val pageSub = when (page) {
                   -1 -> L.t("Route, cameras and voice")
                   19 -> L.t("What the driver sees on the panel")
                   20 -> L.t("Model, colour and lighting")
                   else -> sections[page].sub
               }
               Column(Modifier.fillMaxSize()) {
                Text(pageTitle, color = c.text, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                Text(pageSub, color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
                if (page == 19) {
                    // the style selector, as in the mockup: Classic / Immersive /
                    // Arrow. With style by day and night on it offers only the
                    // day and night styles and chooses which profile is edited,
                    // never the active one; off, picking one activates it too
                    val autoStyle = prefs.clusterAutoStyle()
                    val styleOptions = (if (autoStyle)
                        listOf(prefs.clusterDayStyle(), prefs.clusterNightStyle()).distinct()
                        else listOf("classic", "hud", "arrow"))
                        .sortedBy { listOf("classic", "hud", "arrow").indexOf(it) }
                    fun styleLabel(style: String) = when (style) {
                        "hud" -> "Immersive"; "arrow" -> L.t("Arrow"); else -> L.t("Classic")
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(c.tile).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        for (style in styleOptions) {
                            val on = style == editing
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(50))
                                    .background(if (on) c.accent else Color.Transparent)
                                    .clickable {
                                        if (!autoStyle) prefs.put(PreferenceKeys.CLUSTER_VISUAL_STYLE, style)
                                        editing = style; highlight = null
                                    }.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(styleLabel(style),
                                    color = if (on) Color.White else c.sub, fontSize = 15.sp,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                    // edited and active-now are separate states, said out loud:
                    // with style by day and night on they can differ, and the
                    // selector above only chooses which profile is edited
                    Text(L.t("Editing: {0} · On the panel now: {1}", styleLabel(editing),
                        styleLabel(prefs.clusterEffectiveStyle(
                            engine.map.lightNow == "night" || engine.map.lightNow == "dusk"))),
                        color = c.sub, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 10.dp))
                }
                if (withPreview && pinPreview) SettingsMapPreview(engine, if (narrowS) 170 else 210)
                // the card pages show the real turn card with an example turn, and the trip card and speed sign, at the chosen sizes and
                // places, so each change can be seen as it's made, without a demo drive (ole1993)
                if (cardsPreview && pinCards) SettingsCardsPreview(engine, car = page == 14, maxHeightDp = cardsMaxH)
                if (clusterPreview && pinPreview) DriverDisplayPreview(engine, prefs, if (narrowS) 150 else 200, vehicleOnly = page == 20, editingStyle = if (page == 20) "arrow" else editing)
                // (the on-screen keyboard takes the bottom of the screen: the settings scroll in the space above it, so the box being
                // typed in can be seen, smikkelvriend #200)
                // (Text and button size and Text size make this page bigger or smaller too, and it jumped, losing the place: the
                // page is moved back so the spot last touched, the slider being moved, stays where it was on the screen)
                val sizeKey = LocalDensity.current.let { it.density to it.fontScale }
                val touchY = remember { floatArrayOf(0f) }
                val pageH = remember { intArrayOf(0) }
                val keepAt = remember { floatArrayOf(-1f) }
                val lastSize = remember { arrayOf(sizeKey) }
                if (lastSize[0] != sizeKey) {
                    if (pageH[0] > 0) keepAt[0] = (scroll.value + touchY[0]) / pageH[0]
                    lastSize[0] = sizeKey
                }
                val keepScope = rememberCoroutineScope()
                Box(Modifier.fillMaxSize().imePadding().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            e.changes.firstOrNull()?.let { if (it.pressed) touchY[0] = it.position.y }
                        }
                    }
                }) {
                 Column(Modifier.fillMaxSize().verticalScroll(scroll).onSizeChanged { sz ->
                     val f = keepAt[0]
                     if (f >= 0f && pageH[0] > 0 && sz.height != pageH[0]) {
                         keepAt[0] = -1f
                         val to = (f * sz.height - touchY[0]).toInt().coerceAtLeast(0)
                         keepScope.launch { scroll.scrollTo(to) }
                     }
                     pageH[0] = sz.height
                 }.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    if (withPreview && !pinPreview) SettingsMapPreview(engine, 170)
                    if (cardsPreview && !pinCards) SettingsCardsPreview(engine, car = page == 14, maxHeightDp = cardsMaxH)
                    if (clusterPreview && !pinPreview) DriverDisplayPreview(engine, prefs, 150, vehicleOnly = page == 20, editingStyle = if (page == 20) "arrow" else editing)
                    Column(Modifier.widthIn(max = 820.dp)) {
                        when (page) {
                            -1 -> {
                                // GitHub edition: a small banner about the coming Google Play version; tapping it opens the testers invitation
                                if (BuildConfig.STORE != "play") PlayBanner(c) { playInvite = true }
                                if (com.headunit.launcher.Plus.offered) PlusBanner { plusOpen = true }
                                MapHomeSection { i -> cat = i; highlight = null; mapHome = false }
                            }
                            0 -> MapStyleSection(prefs, engine)
                            1 -> LightSection(prefs)
                            2 -> WeatherSection(prefs)
                            3 -> OnTheMapSection(prefs, engine)
                            4 -> ArrowSection(prefs, engine)
                            5 -> RoutesSection(prefs, engine)
                            6 -> GuidanceSection(prefs, engine)
                            7 -> AlertsSection(prefs, engine)
                            8 -> SoundSection(prefs, engine)
                            9 -> WhileDrivingSection(prefs)
                            10 -> { PlacesSection(engine); MyRoutesGroup(engine, onShown = onClose); GpxGroup(engine, onShown = onClose); PhoneLinkGroup(prefs); SharingGroups(prefs) }
                            11 -> FuelSection(prefs, engine)
                            12 -> { OfflineMapsContent(prefs, engine); OfflinePlacesGroup(engine) }
                            13 -> ScreenSection(prefs, engine)
                            14 -> AndroidAutoSection(prefs)
                            15 -> PerformanceSection(prefs, engine)
                            16 -> KeysSection(prefs, engine)
                            17 -> AboutSection(prefs, engine)
                            19 -> DriverDisplaySection(prefs, editing) { editing = it }
                            20 -> VehicleSection(prefs)
                            else -> BasicsSection(prefs, engine)
                        }
                    }
                 }
                 // soft edges: the settings fade out under whatever is pinned above them (and into the bottom of the screen) instead
                 // of being cut off by a hard line. Each edge only shows while there is more to scroll that way
                 val topFade by androidx.compose.animation.core.animateFloatAsState(if (scroll.value > 0) 1f else 0f, label = "topFade")
                 val bottomFade by androidx.compose.animation.core.animateFloatAsState(if (scroll.value < scroll.maxValue) 1f else 0f, label = "bottomFade")
                 Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(28.dp).graphicsLayer { alpha = topFade }
                     .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.bg, c.bg.copy(alpha = 0.7f), Color.Transparent))))
                 Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).graphicsLayer { alpha = bottomFade }
                     .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, c.bg.copy(alpha = 0.7f), c.bg))))
                }
               }
              }
            }
        }
        }
        if (narrowS) DestinationNav(dest, vertical = false) { pick ->
            highlight = null; query = ""
            when (pick) { "panel" -> { cat = 19; mapHome = false }; "vehicle" -> { cat = 20; mapHome = false }; else -> mapHome = true }
        }
    }
    }
}

// ------------------------------------------------------------------ Map look

@Composable
private fun MapStyleSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Day and night")) {
        // on a phone: Auto is sunrise and sunset, and "Phone's dark mode" follows the phone's own setting (lukaszsakul, #181);
        // Headlights is only for head units
        if (engine.onPhone()) SChoice(L.t("Day and night"), listOf("auto" to L.t("Auto"), "phone" to L.t("Phone's dark mode"), "times" to L.t("My times"), "day" to L.t("Day"), "night" to L.t("Night"), "dusk" to L.t("Dusk")),
            prefs.s(PreferenceKeys.THEME, "auto").let { if (it == "sun" || it == "lights") "auto" else it },
            L.t("Auto switches at sunrise and sunset, with dawn and dusk light in between. Phone's dark mode follows your phone's own light / dark setting. My times switches at the times you set") + " " + L.t("Dusk keeps the map in the evening light all the time.")) { prefs.put(PreferenceKeys.THEME, it) }
        else SChoice(L.t("Day and night"), listOf("auto" to L.t("Auto"), "lights" to L.t("Headlights"), "sun" to L.t("Sun times"), "times" to L.t("My times"), "day" to L.t("Day"), "night" to L.t("Night"), "dusk" to L.t("Dusk")), prefs.s(PreferenceKeys.THEME, "auto"),
            L.t("Auto follows the head unit's own night mode once it has switched to it, and sunrise and sunset until then. Headlights follows the head unit's night mode when it switches with your lights (turn on its headlight or illumination night-mode option), with sun times until then. Sun times switches at sunrise and sunset. My times switches at the times you set") + " " + L.t("Dusk keeps the map in the evening light all the time.")) { prefs.put(PreferenceKeys.THEME, it) }
        SToggle(prefs, L.t("Night looks like dusk"), PreferenceKeys.NIGHT_AS_DUSK, false, L.t("At night the map keeps the softer evening light instead of going fully dark"))
        // Headlights: whether this head unit has been seen switching with the lights yet (until then sun times stand in), and what the
        // lights signal says right now, so it's easy to check it works (lights on: it should say on within a couple of seconds)
        if (prefs.s(PreferenceKeys.THEME, "auto") == "lights") {
            val lightsOn = rememberSystemNight(useLamps = true)
            val seen = prefs.b(PreferenceKeys.SYSDARKSEEN, false) || lightsOn
            SNote(
                if (seen) L.t("Only your lights decide, in tunnels too. Lights signal now: {0}", if (lightsOn) L.t("on") else L.t("off"))
                else L.t("Your head unit hasn't switched with the lights yet, so sunrise and sunset are used until it does. Turn on its headlight or illumination night-mode option, then switch your lights on to check")
            )
            // units that pass the lights on in their own setting (Teyes, FYT-type): a few have it the other way round
            val ctxL = androidx.compose.ui.platform.LocalContext.current
            val hasLamps = androidx.compose.runtime.remember { readLampsNight(ctxL) != null }
            if (hasLamps) SToggle(prefs, L.t("Lights signal is reversed"), PreferenceKeys.LAMPS_INVERT, false, L.t("Turn on if it says on with your lights off"))
        }
        if (prefs.s(PreferenceKeys.THEME, "auto") == "times") {
            SFieldItem(L.t("Night starts at"), prefs.s(PreferenceKeys.NIGHT_FROM, "19:00"), L.t("24-hour clock, for example 19:30"), placeholder = "19:00") { prefs.put(PreferenceKeys.NIGHT_FROM, it.trim()) }
            SFieldItem(L.t("Day starts at"), prefs.s(PreferenceKeys.DAY_FROM, "07:00"), L.t("24-hour clock, for example 06:45"), placeholder = "07:00") { prefs.put(PreferenceKeys.DAY_FROM, it.trim()) }
        }
    }
    val mapboxMap = prefs.mapSource() == "mapbox"
    SGroup(L.t("Colours and lettering")) {
        // TomTom and OpenStreetMap: every set but Mapbox's own colours (which are Mapbox's map as it comes)
        val otherMaps = setOf("horizon", "twilight", "faded", "grey", "ember", "mono", "forest", "arctic", "contrast", "sepia", "neon", "pastel", "car", "custom")
        val shown = prefs.s(PreferenceKeys.MAP_COLOURS, "horizon").let { if (!mapboxMap && it !in otherMaps) "horizon" else it }
        MapColoursPicker(shown, only = if (mapboxMap) null else otherMaps) { picked ->
            val now = shown
            // Custom starts as exactly the theme you had (nothing changes until you change something)
            if (picked == "custom" && now != "custom") {
                prefs.put(PreferenceKeys.CUSTOM_BASE, now)
                prefs.put(PreferenceKeys.CUSTOM_DAY, ""); prefs.put(PreferenceKeys.CUSTOM_NIGHT, ""); prefs.put(PreferenceKeys.CUSTOM_ROUTE_W, 100)
            }
            prefs.put(PreferenceKeys.MAP_COLOURS, picked)
        }
        if (prefs.s(PreferenceKeys.MAP_COLOURS, "horizon") == "car") {
            SItem(L.t("Car's lighting colour"), L.t("The map, mostly at night, takes a hint of it"))
            val cur = prefs.s(PreferenceKeys.CAR_TINT, "#8A5AD0")
            Row(Modifier.padding(start = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (hex in listOf("#E64B4B", "#FF9A3C", "#F2D04A", "#2FC9A0", "#3C8CFF", "#8A5AD0", "#E64BD8", "#FFFFFF")) {
                    val sel = hex.equals(cur, true)
                    Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(android.graphics.Color.parseColor(hex)))
                        .border(if (sel) 3.dp else 1.dp, if (sel) LocalVw.current.accent else Color.White.copy(alpha = 0.25f), androidx.compose.foundation.shape.CircleShape)
                        .pressClick { prefs.put(PreferenceKeys.CAR_TINT, hex) })
                }
            }
            SPercent(L.t("How strong"), L.t("How much of the colour the map takes"), prefs, PreferenceKeys.CAR_TINT_STR, 10, 100, 40)
        }
        // (karthikeyansr: Mapbox's own lettering is narrow, and hard to read at a glance; these are wider and heavier)
        if (mapboxMap) SChoice(L.t("Font"), listOf("" to L.t("Standard")) + com.headunit.launcher.MAP_FONTS.map { it to it }, prefs.s(PreferenceKeys.MAP_FONT, ""),
            L.t("The lettering for road and place names on the map"), wrap = true) { prefs.put(PreferenceKeys.MAP_FONT, it) }
    }
    if (prefs.s(PreferenceKeys.MAP_COLOURS, "horizon") == "custom") CustomThemeGroup(prefs, engine)
    if (prefs.mapSource() == "mapbox") SavedThemesGroup(prefs)
    SGroup(L.t("The map")) {
        // only the choices that work here: the free Play version is always OpenStreetMap (no choice at all), Plus can't show
        // TomTom's map, and TomTom's map needs a TomTom key
        if (!com.headunit.launcher.Plus.free) {
            val src = prefs.mapSource()
            if (com.headunit.launcher.Plus.offered)
                SChoice(L.t("Map source"), listOf("mapbox" to L.t("Mapbox"), "osm" to L.t("OpenStreetMap")), src) { prefs.put(PreferenceKeys.MAP_STYLE, it) }
            else {
                val withTomTom = engine.hasKey || src == "tomtom"
                SChoice(L.t("Map source"), listOf("mapbox" to L.t("Mapbox")) + (if (withTomTom) listOf("tomtom" to L.t("TomTom")) else emptyList()) + listOf("osm" to L.t("OpenStreetMap")), src,
                    L.t("Mapbox: the 3D map. TomTom: TomTom's map in the Horizon colours (needs a TomTom key). All need the Mapbox token, as Mapbox's engine draws them")) { prefs.put(PreferenceKeys.MAP_STYLE, it) }
            }
        }
        if (prefs.mapSource() == "mapbox") {
            SChoice(L.t("Map detail"), listOf("full" to L.t("Full 3D"), "lite" to L.t("Lite"), "lightest" to L.t("Lightest")), prefs.mapDetail(),
                L.t("Full 3D: buildings, landmarks, trees and shadows. Lite: flat buildings, no landmarks or shadows. Lightest: Mapbox's simpler 2D map, for slow head units")) { prefs.put(PreferenceKeys.MAP_DETAIL, it) }
        }
        if (!com.headunit.launcher.Plus.free) SToggle(prefs, L.t("Satellite"), "satellite", false)
        DefaultZoomRow(prefs)
        SToggle(prefs, L.t("Footpaths and trails"), "paths", true, L.t("Turn off for a cleaner driving map"))
        SChoice(L.t("HD roads"), listOf("auto" to L.t("Automatic"), "on" to L.t("On"), "off" to L.t("Off")), prefs.s(PreferenceKeys.HD_ROADS, "auto"),
            sub = L.t("Lane markings, turn arrows and 3D overpasses where Mapbox has them (Full 3D). Automatic: on in the UK only, as in some countries they hide the ordinary streets")) { prefs.put(PreferenceKeys.HD_ROADS, it) }
    }
}

@Composable
private fun LightSection(prefs: Prefs) {
    // (on the TomTom and OpenStreetMap maps the shadows, the sun's place and Moonlight apply: they have the app's own soft light)
    val src = prefs.mapSource()
    SGroup(L.t("Light")) {
        if (src == "mapbox")
            SPercent(L.t("Night brightness"), L.t("How bright the whole night map is (for every theme; also in Light & 3D; kept straight away)"), prefs, PreferenceKeys.NIGHT_BRIGHT, 30, 200, 80, scale = 80)
        // (Moonlight on every map: the TomTom and OpenStreetMap maps add the moon to their own soft light)
        SToggle(prefs, L.t("Moonlight at night"), PreferenceKeys.MOONLIT, com.headunit.launcher.DeviceClass.strong(), L.t("Like dusk, but from the moon: a low blue light with long soft shadows, in place of Mapbox's flat night light. The night sky and your colours stay"))
        if (prefs.b(PreferenceKeys.MOONLIT, com.headunit.launcher.DeviceClass.strong()))
            SPercent(L.t("Moon strength"), L.t("How strongly the moon lights walls and casts shadows"), prefs, PreferenceKeys.MOON_STR, 0, 200, 100)
        SToggle(prefs, L.t("Shadows"), PreferenceKeys.SHADOWS, com.headunit.launcher.DeviceClass.strong(), L.t("Buildings and trees cast shadows. Off is also lighter work for a slow head unit"))
        SToggle(prefs, L.t("Sun in its real place"), PreferenceKeys.SUN_REAL, com.headunit.launcher.DeviceClass.strong(), L.t("Light and shadows come from where the sun really is right now, and at night from the moon"))
        // (Overcast light is in Settings > Weather, with everything else the weather changes)
    }
    // everything that sets the map's angle in one place (the switches below were in Turn card & lanes and On the map, where the
    // flat view when stopped wasn't found: bluelions25, #312)
    SGroup(L.t("Map view"), footer = L.t("Tilt: 30° to 65°. Auto is the app's own choice (54°, or 52° with a lighter map). Tilt with speed and flattening at turns still work on top.")) {
        STilt(L.t("Tilt on a wide screen"), L.t("Landscape head units. Higher shows further ahead (more for a slow unit to draw)"), prefs, PreferenceKeys.TILT_WIDE)
        STilt(L.t("Tilt on a tall screen"), L.t("Portrait screens and phones"), prefs, PreferenceKeys.TILT_TALL)
        STilt(L.t("Tilt on Android Auto"), L.t("The car screen"), prefs, PreferenceKeys.TILT_CAR)
        SToggle(prefs, L.t("Flatten the map to 2D at turns"), "turn2d", true)
        SToggle(prefs, L.t("Tilt with speed"), "speedtilt", true, L.t("Flatter when slow, a longer view at speed"))
        SToggle(prefs, L.t("Circle the car when stopped"), PreferenceKeys.ORBIT, false,
            L.t("After you've been stopped a while, the camera slowly circles your car, and comes back round as soon as you move off. It takes the place of the traffic overview. More work for a slow head unit"))
        if (prefs.b(PreferenceKeys.ORBIT, false)) {
            SChoice(L.t("Start after"), listOf("15" to "15 s", "30" to "30 s", "60" to L.t("{0} min", 1)), prefs.s(PreferenceKeys.ORBIT_AFTER, "30")) { prefs.put(PreferenceKeys.ORBIT_AFTER, it) }
            SChoice(L.t("Circling speed"), listOf("slow" to L.t("Slow"), "medium" to L.t("Medium")), prefs.s(PreferenceKeys.ORBIT_SPEED, "slow")) { prefs.put(PreferenceKeys.ORBIT_SPEED, it) }
            SChoice(L.t("Direction"), listOf("cw" to L.t("Clockwise"), "ccw" to L.t("Anticlockwise")), prefs.s(PreferenceKeys.ORBIT_DIR, "cw")) { prefs.put(PreferenceKeys.ORBIT_DIR, it) }
        }
        if (!prefs.b(PreferenceKeys.ORBIT, false)) SToggle(prefs, L.t("Traffic overview when stopped"), PreferenceKeys.STOPPED_OVERVIEW, true, L.t("After 30 seconds stopped (lights, a queue), the map pulls back to a top-down view of the traffic round you, and back again when you move off"))
    }
    SGroup("3D") {
        SToggle(prefs, L.t("Hill shading"), PreferenceKeys.HILLSHADE, false, L.t("Soft shading on hillsides, so valleys and ridges show even on a flat map. Lighter work than 3D hills"))
        SToggle(prefs, L.t("3D buildings"), "buildings3d", true)
        SToggle(prefs, L.t("Detailed building fronts"), "facades", true, L.t("Windows, doors and shopfronts on buildings, where Mapbox has them (mostly city centres)"))
        SToggle(prefs, L.t("3D landmarks"), "landmarks3d", true, L.t("Detailed models of well-known buildings, bridges and stadiums"))
        SToggle(prefs, L.t("3D hills and valleys"), "terrain", false, L.t("Real terrain. Lovely in hilly areas, but harder work for a slow head unit"))
        SToggle(prefs, L.t("Trees in parks"), "trees", true, L.t("Mapbox's 3D trees in parks and along streets"))
        SToggle(prefs, L.t("Keep the road ahead clear"), "clearview", true, L.t("Mapbox's 3D trees and landmarks are left out round your arrow and, on a route, along the middle of the road just ahead, so they never hide it"))
        SToggle(prefs, L.t("Tap to highlight"), "tapselect", true, L.t("Tap a building to light it up; tap a shop or place, then hold on it to go there"))
        SToggle(prefs, L.t("Night sky in 3D"), "nightsky", true, L.t("Twinkling stars above the horizon after dark"))
    }
}

// ------------------------------------------------------------------ Weather

/** Everything the weather changes, in one place: live weather and what it shows on the map, the light, advice, forecasts, radar. */
@Composable
private fun WeatherSection(prefs: Prefs) {
    val live = prefs.b(PreferenceKeys.RAIN_EFFECTS, com.headunit.launcher.DeviceClass.strong())
    val metKey = prefs.s(PreferenceKeys.METOFFICE_KEY, "").isNotBlank()
    SGroup(L.t("Live weather"), footer = if (metKey) L.t("Source: Met Office (key in Keys & accounts), Open-Meteo if it fails.")
        else L.t("Source: Open-Meteo. In the UK, a free Met Office key (Keys & accounts) is usually more accurate.")) {
        // (the key is still "rainfx": switching it on is what fetches the weather where you are, every 10 minutes)
        SToggle(prefs, L.t("Live weather"), PreferenceKeys.RAIN_EFFECTS, com.headunit.launcher.DeviceClass.strong(), L.t("Checks the weather where you are every 10 minutes, for everything below"))
        if (live) {
            SToggle(prefs, L.t("Rain on the map"), PreferenceKeys.WX_RAIN, true, L.t("Rain falling on the map, heavier in a downpour or storm"))
            SToggle(prefs, L.t("Snow on the map"), PreferenceKeys.WX_SNOW, true, L.t("Snow falling on the map"))
            SToggle(prefs, L.t("Fog and mist on the map"), PreferenceKeys.WX_FOG, true, L.t("A pale wash over the map and a thick haze in fog or mist. Off shows those as a plain overcast day"))
            SToggle(prefs, L.t("Haze towards the horizon"), PreferenceKeys.SKYWEATHER, true, L.t("The sky to match the weather: grey when overcast, thicker in rain"))
            SToggle(prefs, L.t("Weather advice"), PreferenceKeys.WXADVICE, true, L.t("A quiet note in heavy rain, snow, fog or ice when you're near the limit"))
            val st = com.headunit.launcher.MetOffice.status
            if (metKey && st.isNotBlank()) SNote(st)
        }
    }
    // (only Mapbox's map has its own light)
    if (prefs.mapSource() == "mapbox") SGroup(L.t("Light")) {
        // (one choice for the two old switches: "Always" already covered "In rain or snow", so both on was the same as Always)
        val overcast = if (prefs.b(PreferenceKeys.OVERCAST, false)) "always" else if (prefs.b(PreferenceKeys.WEATHER_LIGHT, false)) "wet" else "off"
        SChoice(L.t("Overcast light"), listOf("off" to L.t("Off"), "wet" to L.t("In rain or snow"), "always" to L.t("Always")), overcast,
            when (overcast) {
                "always" -> L.t("Soft daylight with no hard shadows, calmer in glare")
                "wet" -> if (live) L.t("A greyer, softer daylight when it's raining or snowing where you are") else L.t("Needs Live weather switched on above")
                else -> null
            }) {
            prefs.put(PreferenceKeys.OVERCAST, it == "always")
            prefs.put(PreferenceKeys.WEATHER_LIGHT, it == "wet")
        }
    }
    SGroup(L.t("Forecasts and radar")) {
        SToggle(prefs, L.t("Weather on the route"), PreferenceKeys.ROUTEWX, true, L.t("The forecast along your route, for when you'll be there"))
        SToggle(prefs, L.t("Rain radar layer"), PreferenceKeys.RAIN_RADAR, false, L.t("Live radar from RainViewer, under the route"))
    }
}

// ------------------------------------------------------------------ On the map

@Composable
private fun OnTheMapSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Holding on the map")) {
        SToggle(prefs, L.t("What's here"), PreferenceKeys.WHATS_HERE, true, L.t("Holding on the map shows the road, its speed limit and the area first, with Go and Add as a stop. Off goes straight there, as before"))
    }
    SGroup(L.t("Saved places")) {
        SToggle(prefs, L.t("Saved places on the map"), PreferenceKeys.FAVS_ON_MAP, true, L.t("Home, Work, favourites and starred places. Tap one to go there"))
        if (prefs.b(PreferenceKeys.FAVS_ON_MAP, true))
            SSlider(L.t("Saved places icons"), prefs.i(PreferenceKeys.SAVED_ICON_SIZE, 100).coerceIn(50, 250).toFloat(), 50f..250f, "%", steps = 39, reset = 100f) { prefs.put(PreferenceKeys.SAVED_ICON_SIZE, it) }
    }
    // (the map's own shop labels rest while you drive; these three stay, as their own clear icons, desko1973 #577)
    SGroup(L.t("Places on the map"), footer = L.t("Clear icons that stay on while you drive, on every screen")) {
        SToggle(prefs, L.t("Petrol stations"), PreferenceKeys.POI_FUEL, true)
        SToggle(prefs, L.t("Chargers"), PreferenceKeys.POI_EV, true)
        SToggle(prefs, L.t("Car parks"), PreferenceKeys.POI_PARK, false)
        SToggle(prefs, L.t("Brand logos on the map"), PreferenceKeys.POI_LOGOS, true, L.t("A known chain wears its own logo on the map instead of the generic icon; places with no logo keep the generic one"))
    }
    SGroup(L.t("Traffic")) {
        SToggle(prefs, L.t("Live traffic"), "traffic", true)
        SToggle(prefs, L.t("Only show traffic on your route while navigating"), "routetrafficonly", false, L.t("Off shows traffic on the roads around you too, as Google Maps does"))
        SToggle(prefs, L.t("Light traffic in green"), PreferenceKeys.TRAFFIC_GREEN, false, L.t("Free-flowing main roads shown green, as well as slow traffic in amber and red"))
        SToggle(prefs, L.t("Blend traffic colours"), PreferenceKeys.BLEND_TRAFFIC, true, L.t("On your route line and the trip card's route bar, the traffic colours run into each other instead of changing in steps"))
    }
    SGroup(L.t("On your route")) {
        SToggle(prefs, L.t("Traffic lights"), "signals", true, if (prefs.b(PreferenceKeys.SIGNALS, true)) L.t("Only the ones on your route. Now: ") + engine.map.signalInfo() else null)
        if (prefs.b(PreferenceKeys.SIGNALS, true)) SPercent(L.t("Traffic light size"), L.t("Smaller or bigger traffic light icons on the map"), prefs, PreferenceKeys.LIGHT_SIZE, 40, 150)
        SToggle(prefs, L.t("Speed cameras and roadworks"), "hazardicons", true, L.t("Their icons on the map. The warnings are in Settings > Alerts"))
        if (prefs.b("hazardicons", true)) SPercent(L.t("Speed camera size"), L.t("The red camera badge on the map"), prefs, PreferenceKeys.CAM_SIZE, 50, 350)
        if (prefs.b("hazardicons", true)) SPercent(L.t("Hazard sign size"), L.t("Roadworks, closures and hazard signs on the map"), prefs, PreferenceKeys.HAZ_SIZE, 50, 300)
        if (prefs.b(PreferenceKeys.NEXT_LIMIT, true)) SPercent(L.t("Limit sign size on the route"), L.t("The speed limit signs drawn on your route where the limit changes"), prefs, PreferenceKeys.ROUTE_LIMIT_SIZE, 50, 250)
        SToggle(prefs, L.t("Zebra crossings"), "zebras", true, L.t("Crossings painted on the road, with Belisha beacons at zebras (close in): on your route, and round you in towns when there's no route"))
        if (prefs.b("zebras", true)) SToggle(prefs, L.t("3D Belisha beacons"), PreferenceKeys.BEACONS_3D, true, L.t("Off shows the flat beacon pictures instead"))
        SToggle(prefs, L.t("Stop signs"), PreferenceKeys.STOP_SIGNS, true, L.t("STOP and Give Way signs and yellow box junctions on your route shown on the map; a short chime before STOP signs (where OpenStreetMap has them)"), sign = "stop")
        SToggle(prefs, L.t("Number-plate cameras"), PreferenceKeys.ALPR_CAMS, true, L.t("Flock and other automatic number-plate cameras mapped on OpenStreetMap. Shown on the map only, no alerts"))
    }
    SGroup(L.t("3D street furniture")) {
        SToggle(prefs, L.t("3D street lamps, traffic lights and cameras"), "furniture3d", true, L.t("Real-size 3D models with lit lamps and lights (Full 3D). Off: the simpler badges and blocks"))
        SToggle(prefs, L.t("Street lamps"), "lamps", com.headunit.launcher.DeviceClass.strong(), if (prefs.b(PreferenceKeys.LAMPS, com.headunit.launcher.DeviceClass.strong())) L.t("Now: ") + engine.map.lampInfo() else null)
        if (prefs.b(PreferenceKeys.LAMPS, com.headunit.launcher.DeviceClass.strong())) SSlider(L.t("Street lamp spacing"), prefs.s(PreferenceKeys.LAMPGAP, "40").toFloatOrNull() ?: 40f, 15f..120f, " m", reset = 40f) { prefs.put(PreferenceKeys.LAMPGAP, it.toString()) }
    }
    SGroup(L.t("Map buttons"), footer = L.t("Map options is always there. Overview shows the whole route for a few seconds, then goes back to following you")) {
        val hidden = prefs.s(PreferenceKeys.RAIL_HIDDEN, "overview").split(",").filter { it.isNotBlank() }
        listOf("compass" to L.t("Compass"), "report" to L.t("Report"), "sound" to L.t("Sound (while navigating)"), "routes" to L.t("Other routes (while navigating)"),
            "clean" to L.t("Clean view (while navigating)"), "overview" to L.t("Overview (while navigating)")).forEach { (id, name) ->
            val on = id !in hidden
            val set = { v: Boolean -> prefs.put(PreferenceKeys.RAIL_HIDDEN, (if (v) hidden - id else (hidden + id).distinct()).joinToString(",").ifEmpty { "none" }) }
            SItem(name, onClick = { set(!on) }) { Switch(on, { set(it) }) }
        }
    }
}

// ------------------------------------------------------------------ Your arrow & route line

@Composable
private fun ArrowSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Your arrow"), footer = L.t("Real 3D model: drawn in the map itself, lit and shadowed like the buildings (Full 3D only; otherwise the picture of the same shape is used). The 3D arrow and car are pictures of 3D shapes. The flat arrow is the lightest to draw on a slow unit.")) {
        val loc = prefs.locatorStyle()
        val ctx = LocalContext.current
        val hasPic = prefs.s(PreferenceKeys.LOCATOR_IMAGE, "").isNotBlank() && java.io.File(ctx.filesDir, "locator.png").exists()
        val pickPic = rememberLocatorImagePicker { ok ->
            if (ok) { prefs.put(PreferenceKeys.LOCATOR_IMAGE, System.currentTimeMillis().toString()); prefs.put(PreferenceKeys.LOCATOR, "custom") }
            else android.widget.Toast.makeText(ctx, L.t("Couldn't read that picture (try a PNG or JPG)"), android.widget.Toast.LENGTH_SHORT).show()
        }
        fun choosePic() { if (!pickPic()) android.widget.Toast.makeText(ctx, L.t("No app on this unit can pick a picture (try installing a file manager or gallery)"), android.widget.Toast.LENGTH_LONG).show() }
        SPictureChoice(L.t("Locator"), null, listOf("arrow" to L.t("3D arrow"), "car" to L.t("Car"), "model" to L.t("Real 3D model"), "flat" to L.t("Flat arrow"), "custom" to L.t("Your picture")), loc, { id, c -> locatorPicture(id, c) }) {
            if (it == "custom" && !hasPic) choosePic() else prefs.put(PreferenceKeys.LOCATOR, it)
        }
        // your own 3D model (.glb): picked, checked and measured, then turned to point the way you drive
        val own = OwnModel.info(prefs)
        val pickModel = rememberModelPicker(prefs) { why ->
            if (why == null) prefs.put(PreferenceKeys.MODEL_SHAPE, "own")
            else android.widget.Toast.makeText(ctx, if (why == "too big") L.t("That model is too big, even with its pictures made smaller. Lower its polygon count (in the app that made it, or Blender's Decimate) and try again")
                else L.t("That file isn't a .glb 3D model"), android.widget.Toast.LENGTH_LONG).show()
        }
        fun chooseModel() { if (!pickModel()) android.widget.Toast.makeText(ctx, L.t("No app on this unit can pick a file (try installing a file manager)"), android.widget.Toast.LENGTH_LONG).show() }
        if (loc == "model") {
            SChoice(L.t("Model shape"), listOf("arrow" to L.t("Arrow"), "car" to L.t("Car"), "own" to L.t("Your model")), prefs.s(PreferenceKeys.MODEL_SHAPE, "arrow")) {
                if (it == "own" && own == null) chooseModel() else prefs.put(PreferenceKeys.MODEL_SHAPE, it)
            }
            if (prefs.s(PreferenceKeys.MODEL_SHAPE, "arrow") == "own" && own != null) {
                SItem(L.t("3D model file"), own.first + " · " + String.format(java.util.Locale.UK, "%.1f MB", own.second / (1024.0 * 1024.0))) { SButton(L.t("Change")) { chooseModel() } }
                SNote(L.t("A .glb model. Over 8 MB, its pictures are made smaller so it fits. Point it the way you drive with Turn; over 3 MB it may stutter on slower head units"))
                if (engine.map.ownFailed) SNote(L.t("Your 3D model couldn't be shown, so the built-in car is used"))
                SSlider(L.t("Turn"), prefs.s(PreferenceKeys.MODEL_TURN, "0").toFloatOrNull() ?: 0f, 0f..345f, "°", steps = 22, reset = 0f) { prefs.put(PreferenceKeys.MODEL_TURN, it.toString()) }
            }
            SToggle(prefs, L.t("Glow"), PreferenceKeys.MODEL_GLOW, true, L.t("A soft blue glow round the model, and the model lit up brightly"))
            if (prefs.mapDetail() != "full") SNote(L.t("The real 3D model shows with Map detail: Full 3D. On Lite and Lightest the picture of the same shape is used."))
        }
        val ownShape = loc == "model" && prefs.s(PreferenceKeys.MODEL_SHAPE, "arrow") == "own" && own != null
        val shapeCar = loc == "car" || (loc == "model" && prefs.s(PreferenceKeys.MODEL_SHAPE, "arrow") == "car")
        val shapeArrow = loc == "arrow" || (loc == "model" && !shapeCar && !ownShape)
        if (loc == "custom") {
            SItem(L.t("Picture"), L.t("A PNG with a see-through background looks best. Point the top of it the way you drive")) { SButton(if (hasPic) L.t("Change") else L.t("Choose")) { choosePic() } }
            SToggle(prefs, L.t("Turns with you"), PreferenceKeys.LOCATOR_IMAGE_TURNS, true, L.t("Lies flat on the road and turns as you drive, like the arrow. Off keeps it upright"))
            SToggle(prefs, L.t("Remove white background"), PreferenceKeys.LOCATOR_IMAGE_CLEAR, true, L.t("For a picture saved with a white background instead of a see-through one: the white around it is made see-through. A picture that already has a see-through background is left alone"))
            SToggle(prefs, L.t("Round crop"), PreferenceKeys.LOCATOR_IMAGE_CIRCLE, false, L.t("Cuts it to a circle with a white edge (good for photos)"))
        }
        if (shapeArrow) SColours(L.t("Arrow colour"), listOf(
            "#F2F2F6" to L.t("White"), "#C2C6D0" to L.t("Silver"), "#8A909C" to L.t("Grey"), "#3E434D" to L.t("Graphite"), "#4C8DFF" to L.t("Blue"), "#6FD0FF" to L.t("Sky blue"),
            "#1FC7A6" to L.t("Teal"), "#3DDC84" to L.t("Green"), "#B5E34A" to L.t("Lime"), "#FFD54A" to L.t("Yellow"), "#FF9A3C" to L.t("Orange"), "#FF4D5E" to L.t("Red"),
            "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"),
        ), prefs.s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6")) { prefs.put(PreferenceKeys.ARROW_COLOUR, it) }
        SSlider(if (ownShape) L.t("Model size") else if (shapeCar) L.t("Car size") else if (loc == "custom") L.t("Picture size") else L.t("Arrow size"), prefs.s(PreferenceKeys.ARROW_PERCENT, PreferenceKeys.ARROW_PERCENT_DEFAULT.toString()).toFloatOrNull() ?: PreferenceKeys.ARROW_PERCENT_DEFAULT.toFloat(), 60f..500f, "%", reset = PreferenceKeys.ARROW_PERCENT_DEFAULT.toFloat()) { prefs.put(PreferenceKeys.ARROW_PERCENT, it.toString()) }
        SToggle(prefs, L.t("Headlight beam at night"), PreferenceKeys.BEAM, true, L.t("A soft cone of light on the road ahead of you after dark, while you're moving"))
    }
    SGroup(L.t("Where your arrow sits")) {
        SToggle(prefs, L.t("Keep the arrow on the road with no route"), "snaproad", true)
        SToggle(prefs, L.t("Keep the arrow to the side"), PreferenceKeys.ARROW_SIDE, false, L.t("When the cards fold away, instead of moving to the middle"))
    }
    SGroup(L.t("Route line")) {
        SToggle(prefs, L.t("3D flags"), PreferenceKeys.FLAGS_3D, true, L.t("A tall flag at where you're going, and smaller amber ones at your stops, standing above the buildings so you can see them from a distance"))
        SToggle(prefs, L.t("Turn arrow on the route"), "turnarrows", true, L.t("A white arrow through the next junction or roundabout"))
        SToggle(prefs, L.t("Chevrons along the route"), "routechevrons", true, L.t("Small arrows along the line when zoomed in"))
        SToggle(prefs, L.t("Route ribbon"), "ribbon", true, L.t("A soft shadow under the route line, and the route showing faintly through 3D buildings in front of it"))
        SToggle(prefs, L.t("Flowing light along the route"), "routeflow", true)
        SColours(L.t("Route line colour"), listOf(
            "#2A7BE4" to L.t("Blue (default)"), "#E91E8C" to L.t("Pink"), "#FF8A00" to L.t("Orange"), "#1DB954" to L.t("Green"),
            "#8E44AD" to L.t("Purple"), "#E53935" to L.t("Red"), "#F4C542" to L.t("Yellow"), "#FFFFFF" to L.t("White"),
        ), prefs.s(PreferenceKeys.ROUTE_COLOUR, "").ifBlank { "#2A7BE4" }) { prefs.put(PreferenceKeys.ROUTE_COLOUR, if (it == "#2A7BE4") "" else it) }
        SColours(L.t("Alternative route line colour"), listOf(
            "#C4D9E6" to L.t("Pale blue-grey (default)"), "#A9D4F0" to L.t("Light blue"), "#5AB7F5" to L.t("Blue"), "#315CBA" to L.t("Dark blue"),
            "#A9B4C2" to L.t("Silver grey"), "#FFFFFF" to L.t("White"), "#42CFA5" to L.t("Mint"), "#F4C542" to L.t("Yellow"),
            "#FF9A4A" to L.t("Orange"), "#F05D6C" to L.t("Red"), "#C58AF9" to L.t("Purple"), "#F08AC5" to L.t("Pink"),
        ), prefs.s(PreferenceKeys.ALT_ROUTE_COLOUR, "#C4D9E6")) { prefs.put(PreferenceKeys.ALT_ROUTE_COLOUR, it) }
    }
}

// ------------------------------------------------------------------ Routes

@Composable
private fun RoutesSection(prefs: Prefs, engine: NavEngine) {
    VehicleGroup(prefs, engine.imperial)
    SGroup(L.t("Avoid"), footer = L.t("Changes apply to the next route you plan. \"Avoid this road\" on the map only lasts for that trip.")) {
        SToggle(prefs, L.t("Avoid toll roads"), "avoid_toll", false, if (prefs.b(PreferenceKeys.AVOID_TOLL, false)) L.t("Everywhere") else null)
        // ...or only in some countries: a route that would use a toll road in one of them is planned without toll roads
        if (!prefs.b(PreferenceKeys.AVOID_TOLL, false)) {
            SToggle(prefs, L.t("Offer a route without tolls"), PreferenceKeys.OFFER_NO_TOLL, true, L.t("When the fastest route uses toll roads, also show one without them, with how much longer it takes"))
            val chosen = prefs.s(PreferenceKeys.AVOID_TOLL_COUNTRIES, "").split(',').filter { it.isNotBlank() }.toSet()
            SItem(L.t("Avoid tolls only in"), if (chosen.isEmpty()) L.t("Pick countries: a route that would pay a toll in one of them is planned without toll roads") else L.t("A route that would pay a toll in one of these is planned without toll roads"))
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((cc, name) in listOf("FR" to L.t("France"), "IT" to L.t("Italy"), "ES" to L.t("Spain"), "PT" to L.t("Portugal"), "AT" to L.t("Austria"), "CH" to L.t("Switzerland"),
                    "SI" to L.t("Slovenia"), "HR" to L.t("Croatia"), "PL" to L.t("Poland"), "CZ" to L.t("Czechia"), "HU" to L.t("Hungary"), "GR" to L.t("Greece"), "IE" to L.t("Ireland"), "NO" to L.t("Norway"), "US" to L.t("USA"))) {
                    Pill(name, cc in chosen, { prefs.put(PreferenceKeys.AVOID_TOLL_COUNTRIES, (if (cc in chosen) chosen - cc else chosen + cc).joinToString(",")) })
                }
            }
        }
        // Never / Always / Short trips (kr-nn #413): "Always" is the old switch, so the car's settings and "avoid motorways" by voice
        // still work as before
        val mwMode = if (prefs.b(PreferenceKeys.AVOID_MOTORWAY, false)) "always" else if (prefs.b(PreferenceKeys.AVOID_MOTORWAY_SHORT, false)) "short" else "never"
        SChoice(L.t("Avoid motorways"), listOf("never" to L.t("Never"), "always" to L.t("Always"), "short" to L.t("Short trips")), mwMode,
            if (mwMode == "short") L.t("Motorways are avoided when where you're going is less than this far away") else null) {
            prefs.put(PreferenceKeys.AVOID_MOTORWAY, it == "always"); prefs.put(PreferenceKeys.AVOID_MOTORWAY_SHORT, it == "short")
        }
        if (mwMode == "short") {
            val steps = if (engine.imperial) listOf(10, 20, 30, 50).map { Math.round(it * 1609.344).toInt() to L.t("{0} miles", it) }
                else listOf(15, 30, 50, 80).map { it * 1000 to "$it km" }
            val now = prefs.i(PreferenceKeys.AVOID_MOTORWAY_UNDER, 32187)
            // (the nearest step, so switching between miles and km still shows one picked)
            val shown = steps.minByOrNull { kotlin.math.abs(it.first - now) }!!.first
            SChoice(L.t("Short trips: under"), steps.map { it.first.toString() to it.second }, shown.toString()) { prefs.put(PreferenceKeys.AVOID_MOTORWAY_UNDER, it.toInt()) }
        }
        SToggle(prefs, L.t("Avoid ferries"), "avoid_ferry", false)
        SToggle(prefs, L.t("Avoid car trains"), PreferenceKeys.AVOID_TRAIN, false, L.t("Trains that carry your car, like the Channel Tunnel shuttle or the Alpine tunnel trains"))
        SToggle(prefs, L.t("Avoid unpaved roads"), "avoid_unpaved", true)
        SToggle(prefs, L.t("Avoid Clean Air Zones and ULEZ"), "avoidzones", false, L.t("A zone you start or finish in can't be avoided"))
        ZonesItem()
    }
    SGroup(L.t("Choosing a route")) {
        SToggle(prefs, L.t("Eco routes"), "route_eco", false, L.t("Fuel-efficient instead of fastest"))
        SToggle(prefs, L.t("Prefer simpler routes"), "prefer_simple", true, L.t("When a route is only a minute or so slower but has far fewer turns, it's picked first (labelled Simplest). Off always picks the fastest"))
        SToggle(prefs, L.t("Prefer main roads"), PreferenceKeys.PREFER_MAIN_ROADS, false,
            L.t("Keeps to main roads rather than residential streets and lanes, even if it takes a few minutes longer (labelled Main roads). Online, it picks from the routes Mapbox offers; offline car routes favour bigger roads"))
        SToggle(prefs, L.t("Offer faster routes"), "fasterroute", true)
        if (prefs.b(PreferenceKeys.FASTER_ROUTE, true)) SToggle(prefs, L.t("Keep other routes on the map"), "livealts", true, L.t("Grey lines with +/− minutes you can tap any time. Off shows a \"Faster route found\" card instead"))
        SToggle(prefs, L.t("Suggest where you're going"), "predict", true, L.t("With the live journey time, including home and work at your usual times"))
        SToggle(prefs, L.t("Arrive on your side of the road"), PreferenceKeys.ARRIVE_SIDE, true, L.t("The route brings you to the kerb side of where you're going, so you don't have to cross the traffic. Mapbox and offline routes"))
    }
    SGroup(L.t("Starting a route")) {
        SToggle(prefs, L.t("Auto-start route countdown"), PreferenceKeys.AUTO_START_ROUTE, true, L.t("Automatically start navigation when the countdown finishes"))
        if (prefs.b(PreferenceKeys.AUTO_START_ROUTE, true)) SSlider(L.t("Auto-start countdown"), prefs.i(PreferenceKeys.AUTO_START_SECONDS, 10).coerceIn(3, 30).toFloat(), 3f..30f, " s", sub = L.t("How long before navigation starts"), steps = 26, reset = 10f) { prefs.put(PreferenceKeys.AUTO_START_SECONDS, it.coerceIn(3, 30)) }
        SToggle(prefs, L.t("Fly along a new route"), "cinematic", true, L.t("A 3-second 3D fly-through before the overview. Tap the map to skip"))
        SToggle(prefs, L.t("Fly over route button"), "flyover", true, L.t("On the route options: a 3D flight along the whole drive before you set off"))
    }
}

/** Car or lorry; for a lorry its size and weight, which every route is then planned for (see Vehicle). */
@Composable
private fun VehicleGroup(prefs: Prefs, imperial: Boolean) {
    val lorry = prefs.s(PreferenceKeys.VEHICLE, "car") == "lorry"
    SGroup(L.t("Vehicle for the route"), footer = if (lorry) L.t("Used by TomTom and offline routes, and by Mapbox for height, width and weight. Limits come from the map data, so some may be missing: always follow the road signs.") else null) {
        SChoice(L.t("Vehicle"), listOf("car" to L.t("Car"), "lorry" to L.t("Lorry")), if (lorry) "lorry" else "car",
            if (lorry) L.t("Routes avoid low bridges, weight limits and lorry bans for your size") else null) { prefs.put(PreferenceKeys.VEHICLE, it) }
        // your top speed for arrival times (vans, lorries, towing), in the units you drive in (GitHub #134)
        run {
            val c = LocalVw.current
            val mph = imperial
            val steps = if (mph) Vehicle.TOP_MPH else Vehicle.TOP_KMH
            val savedUnit = prefs.s(PreferenceKeys.TOP_SPEED_UNIT, "mph")
            val savedV = prefs.i(PreferenceKeys.TOP_SPEED, 0)
            // a value saved in the other unit is shown at the nearest step of this one
            val cur = if (savedV <= 0) 0 else {
                val inUnit = if ((savedUnit == "mph") == mph) savedV.toDouble() else if (mph) savedV / 1.609344 else savedV * 1.609344
                steps.filter { it > 0 }.minByOrNull { kotlin.math.abs(it - inUnit) } ?: 0
            }
            val idx = steps.indexOf(cur).coerceAtLeast(0)
            fun save(v: Int) { prefs.put(PreferenceKeys.TOP_SPEED_UNIT, if (mph) "mph" else "kmh"); prefs.put(PreferenceKeys.TOP_SPEED, v); Vehicle.load(prefs) }
            SItem(L.t("Top speed for arrival times"), L.t("Routes are timed no faster than this: for vans, lorries or towing. Off uses normal road speeds")) {
                SButton("−") { save(steps[(idx - 1).coerceAtLeast(0)]) }
                Text(if (cur == 0) L.t("Off") else "$cur ${if (mph) "mph" else "km/h"}", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.widthIn(min = 92.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                SButton("+") { save(steps[(idx + 1).coerceAtMost(steps.size - 1)]) }
            }
        }
        if (lorry) {
            SStep(L.t("Height"), L.t("Including the load. Low bridges are checked against this"), prefs, PreferenceKeys.LORRY_HEIGHT, 400, 200, 500, 5) { Vehicle.heightText(it, imperial) }
            SStep(L.t("Width"), L.t("Without mirrors"), prefs, PreferenceKeys.LORRY_WIDTH, 255, 180, 300, 5) { String.format(java.util.Locale.US, "%.2f m", it / 100.0) }
            SStep(L.t("Length"), L.t("Tractor and trailer"), prefs, PreferenceKeys.LORRY_LENGTH, 1650, 500, 2500, 50) { String.format(java.util.Locale.US, "%.1f m", it / 100.0) }
            SStep(L.t("Weight"), L.t("Fully loaded"), prefs, PreferenceKeys.LORRY_WEIGHT, 440, 35, 600, 5) { tonnes(it) }
            SStep(L.t("Axle weight"), L.t("Heaviest axle"), prefs, PreferenceKeys.LORRY_AXLE, 115, 50, 200, 5) { tonnes(it) }
            SToggle(prefs, L.t("Hazardous goods"), PreferenceKeys.LORRY_HAZMAT, false, L.t("Avoids tunnels and roads closed to hazardous loads"))
        }
    }
}

private fun tonnes(t10: Int): String = if (t10 % 10 == 0) "${t10 / 10} t" else String.format(java.util.Locale.US, "%.1f t", t10 / 10.0)

/** A tilt in degrees with a slider, or Auto (0) for the app's own choice. Saved when you let go. */
@Composable
private fun STilt(title: String, sub: String, prefs: Prefs, key: String) {
    val c = LocalVw.current
    val saved = prefs.i(key, 0)
    var v by remember(key, saved) { mutableStateOf(if (saved in 30..65) saved.toFloat() else 54f) }
    var moving by remember(key, saved) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        SItem(title, sub) {
            Text(if (saved in 30..65 || moving) "${v.roundToInt()}°" else L.t("Auto"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (saved in 30..65) SButton(L.t("Auto")) { prefs.put(key, 0) }
        }
        androidx.compose.material3.Slider(
            value = v, onValueChange = { v = it; moving = true }, onValueChangeFinished = { prefs.put(key, v.roundToInt().coerceIn(30, 65)) },
            valueRange = 30f..65f, steps = 34,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.tile),
        )
    }
}

/** A percentage with a slider ([min] to [max], in steps of 10), and Reset back to [def]. Saved when you let go. */
@Composable
internal fun SPercent(title: String, sub: String, prefs: Prefs, key: String, min: Int, max: Int, def: Int = 100, scale: Int = 100) {
    val c = LocalVw.current
    val saved = prefs.i(key, def).coerceIn(min, max)
    // ([scale]: the stored number that is shown as 100%: Night brightness stores 80 for 100%, so the figures shown and the slider
    // are in those percentages and the stored value is worked back from them)
    val dMin = if (scale == 100) min else kotlin.math.ceil(min * 100.0 / scale / 10.0).toInt() * 10
    val dMax = if (scale == 100) max else kotlin.math.floor(max * 100.0 / scale / 10.0).toInt() * 10
    val shown = if (scale == 100) saved.toFloat() else (saved * 100f / scale).coerceIn(dMin.toFloat(), dMax.toFloat())
    var v by remember(key, saved) { mutableStateOf(shown) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        SItem(title, sub) {
            Text("${v.roundToInt()}%", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (saved != def) SButton(L.t("Reset")) { prefs.put(key, def) }
        }
        androidx.compose.material3.Slider(
            value = v, onValueChange = { v = (it / 10f).roundToInt() * 10f },
            onValueChangeFinished = { prefs.put(key, (if (scale == 100) v.roundToInt() else (v * scale / 100f).roundToInt()).coerceIn(min, max)) },
            valueRange = dMin.toFloat()..dMax.toFloat(), steps = (dMax - dMin) / 10 - 1,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.tile),
        )
    }
}

/** A number set with − and + (a lorry's measurements): [show] turns the stored value into what's shown. */
@Composable
private fun SStep(title: String, sub: String, prefs: Prefs, key: String, def: Int, min: Int, max: Int, by: Int, show: (Int) -> String) {
    val c = LocalVw.current
    val v = prefs.i(key, def).coerceIn(min, max)
    SItem(title, sub) {
        SButton("−") { prefs.put(key, (v - by).coerceAtLeast(min)) }
        Text(show(v), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 92.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        SButton("+") { prefs.put(key, (v + by).coerceAtMost(max)) }
    }
}

// ------------------------------------------------------------------ Turn card & lanes

@Composable
private fun GuidanceSection(prefs: Prefs, engine: NavEngine) {
    val mi = engine.imperial
    SGroup(L.t("Turn card")) {
        SChoice(L.t("Turn card colour"), listOf("blue" to L.t("Blue"), "green" to L.t("Green"), "black" to L.t("Black"), "grey" to L.t("Dark grey"), "navy" to L.t("Navy"), "purple" to L.t("Purple"), "signs" to L.t("Match road signs")),
            prefs.turnCardColour(),
            if (prefs.turnCardColour() == "signs") L.t("The card takes the colour of the road signs where you're driving: motorway colour on motorways, the usual colour elsewhere")
            else L.t("The colour behind the next turn. The writing stays white"), wrap = true) {
            prefs.put(PreferenceKeys.TURN_CARD_COLOUR, it); engine.refreshRoadPillColour() }
        SChoice(L.t("Road name colour"), listOf("blue" to L.t("Default blue"), "card" to L.t("Follow the turn card")),
            prefs.roadPillColour(),
            if (prefs.roadPillFollowsCard()) L.t("The road name pill wears the turn card colour on the phone and car screen. The driver's display keeps its style colour")
            else L.t("On the phone and car screen. The driver's display keeps its style colour")) {
            prefs.put(PreferenceKeys.ROAD_PILL_COLOUR, it); engine.refreshRoadPillColour() }
        SToggle(prefs, L.t("Road signs on the turn card"), "uksigns", true)
        SToggle(prefs, L.t("Living turn card"), "livecard", true, L.t("Grows and glows as the turn gets close"))
        SToggle(prefs, L.t("Lane guidance on the turn card"), "lanestrip", true)
        if (prefs.b(PreferenceKeys.LANE_STRIP, true)) SChoice(L.t("Lane guidance style"), listOf("road" to L.t("Road picture"), "classic" to L.t("Classic strip")),
            if (prefs.s(PreferenceKeys.LANE_STYLE, "hero") == "classic") "classic" else "road",
            if (prefs.s(PreferenceKeys.LANE_STYLE, "hero") == "classic") L.t("The small lane strip at every junction")
            else L.t("The road ahead in perspective with the arrows painted on it and the lane you need lit")) { prefs.put(PreferenceKeys.LANE_STYLE, it) }
        SChoice(L.t("Next turn on the turn card"), listOf("close" to L.t("When close"), "always" to L.t("Always"), "off" to L.t("Off")), prefs.s(PreferenceKeys.THEN_MODE, "close"),
            when (prefs.s(PreferenceKeys.THEN_MODE, "close")) { "close" -> L.t("Only when the turn after comes straight after (within about 15 seconds)"); "always" -> L.t("The turn after the next one, all the time"); else -> null }) { prefs.put(PreferenceKeys.THEN_MODE, it) }
        if (prefs.s(PreferenceKeys.THEN_MODE, "close") != "off") SChoice(L.t("Shown as"), listOf("row" to L.t("A line under the card"), "icon" to L.t("A small arrow")), prefs.s(PreferenceKeys.THEN_STYLE, "row")) { prefs.put(PreferenceKeys.THEN_STYLE, it) }
    }
    SGroup(L.t("Lanes and junctions")) {
        SToggle(prefs, L.t("Junction pictures"), PreferenceKeys.JUNCTION_PICS, false, L.t("Mapbox's pictures of motorway junctions, with the lanes to use, in the last kilometre. Only where Mapbox has them, and only for Mapbox accounts it offers them to: if none ever show, yours doesn't have them"))
        SToggle(prefs, L.t("Lanes on the map"), "lanemap", true)
        if (prefs.b(PreferenceKeys.LANEMAP, true)) SPictureChoice(
            L.t("Lanes shown as"),
            when (prefs.s(PreferenceKeys.LANE_MAP_STYLE, "lit")) {
                "closeup" -> L.t("A drawn picture of the junction's lanes under the turn card for the last 400 m. Nothing drawn on the map")
                "sign" -> L.t("A sign over the road at the junction, with the lanes to use lit up")
                else -> L.t("The lane to use lit up on the road. On motorways, where the real lanes are known, the route line moves into it")
            },
            listOf("lit" to L.t("Lit lane"), "closeup" to L.t("Close-up picture"), "sign" to L.t("Sign")), prefs.s(PreferenceKeys.LANE_MAP_STYLE, "lit"), { id, c -> lanePicture(id, c) },
        ) { prefs.put(PreferenceKeys.LANE_MAP_STYLE, it) }
        SToggle(prefs, L.t("Zoom in on lanes before a junction"), "laneview", true)
        SToggle(prefs, L.t("Junction close-up"), "junctionview", true, L.t("At slip roads, motorway exits, forks and lane splits the view moves closer and a little flatter for the last 200 m"))
        SToggle(prefs, L.t("Close road view"), PreferenceKeys.CLOSE_VIEW, false, L.t("Keeps the map close behind you with the lane markings showing, not just near junctions. It eases back out a little at motorway speeds so you can still see ahead"))
        if (prefs.b(PreferenceKeys.LANE_VIEW, true) || prefs.b(PreferenceKeys.JUNCTION_VIEW, true))
            SChoice(L.t("Junction zoom"), listOf("-1" to L.t("Further"), "0" to L.t("Usual"), "1" to L.t("Closer"), "2" to L.t("Closest")), prefs.s(PreferenceKeys.JUNCTION_ZOOM, "0"),
                L.t("How close the map zooms in for turns, lanes and junctions. Further keeps more of the roads round them in view; Closer helps on a small screen")) { prefs.put(PreferenceKeys.JUNCTION_ZOOM, it) }
    }
    SGroup(L.t("Trip card")) {
        SToggle(prefs, L.t("Route bar on the trip card"), "routebar", true, L.t("Traffic, cameras, services and stops, with your progress"))
        SToggle(prefs, L.t("Next services card"), "servicescard", true)
        SToggle(prefs, L.t("Hazard radar"), "hazardradar", false, (if (mi) L.t("The next 2 miles") else L.t("The next 3 km")) + L.t(": bends, crossings, schools, bumps, cameras and checks"))
    }
    // (the upright screen: a phone held upright, a tablet, a foldable opened out)
    SGroup(L.t("On an upright screen"), footer = L.t("The trip sheet is kept slim to leave the map clear: pull it up for the rest. These keep parts of it showing all the time.")) {
        SToggle(prefs, L.t("Full-size route bar"), PreferenceKeys.SHEET_BAR_FULL, false)
        SToggle(prefs, L.t("Always show the next stop"), PreferenceKeys.SHEET_NEXT_STOP, false)
        SToggle(prefs, L.t("Always show services and weather"), PreferenceKeys.SHEET_CHIPS, false)
        SToggle(prefs, L.t("Always show fuel cost"), PreferenceKeys.SHEET_FUEL, false)
        SToggle(prefs, L.t("Map buttons within reach"), PreferenceKeys.RAIL_REACH, false, L.t("At the bottom right, above the speed. Off keeps them at the top. Short screens fold the less used ones under a More button"))
        SToggle(prefs, L.t("Show every notice"), PreferenceKeys.SHEET_ALL_NOTICES, false, L.t("On the folded home sheet: the planned trip, parked car, when to leave, weather and fuel, offline map and updates, instead of the two most important and a line saying how many more"))
        SToggle(prefs, L.t("Search bar at the bottom"), PreferenceKeys.SEARCH_BOTTOM, false, L.t("Just above the home sheet, within reach, with the results above it and the keyboard under it. Off keeps it at the top"))
    }
    SGroup(L.t("Arriving")) {
        SToggle(prefs, L.t("Arrival moment"), "arrivalfx", true, L.t("The camera swoops to your destination and shows the nearest parking"))
        SToggle(prefs, L.t("Light up your destination"), PreferenceKeys.ARRIVAL_PLACE, true, L.t("On arrival the building glows, its entrance is marked and a dotted line shows the walk from the parking"))
        SToggle(prefs, L.t("Parking near your destination"), "parkprompt", true, (if (mi) L.t("About a mile") else L.t("About 1.5 km")) + L.t(" before you arrive, car parks close by with the walk from each"))
        SToggle(prefs, L.t("Route back"), "routeback", true, L.t("On the arrival card: one tap for the way back to where you started"))
    }
    SGroup(L.t("Other screens")) {
        SToggle(prefs, L.t("Next turn in the notification"), PreferenceKeys.TURN_NOTIF, true, L.t("The arrow, distance and road in Horizon Nav's notification while you navigate, for car launchers, watches and other screens that show navigation notifications"))
    }
}


/** What the app knows about clean air zones, with a button to download them again. */
@Composable
private fun ZonesItem() {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    var st by remember { mutableStateOf(Zones.all(ctx).let { z -> if (z.isEmpty()) L.t("Not downloaded yet") else "${z.size} zones: " + z.joinToString(", ") { it.name }.take(140) }) }
    var busy by remember { mutableStateOf(false) }
    SItem(L.t("Clean air zones on this unit"), st) {
        SButton(if (busy) L.t("Updating…") else L.t("Update")) {
            if (!busy) { busy = true; sc.launch { withContext(Dispatchers.IO) { Zones.fetch(ctx) }; st = Zones.status; busy = false } }
        }
    }
}

// ------------------------------------------------------------------ Alerts

@Composable
private fun AlertsSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Speed")) {
        SToggle(prefs, L.t("Warn when over the limit"), "speedwarn", true)
        if (prefs.b(PreferenceKeys.SPEEDWARN, true)) SChoice(L.t("Warn when over by"), listOf("0", "5", "10").map { it to it + if (engine.imperial) " mph" else " km/h" }, prefs.s(PreferenceKeys.TRAFFIC_WARNING, "5")) { prefs.put(PreferenceKeys.TRAFFIC_WARNING, it) }
        SToggle(prefs, L.t("Flash the sign when over"), PreferenceKeys.FLASH_OVER, true, L.t("The speed limit sign flashes while you're over by more than this"))
        if (prefs.b(PreferenceKeys.FLASH_OVER, true)) {
            val pct = prefs.b(PreferenceKeys.FLASH_PCT, false)
            val unit = if (pct) "%" else if (engine.imperial) " mph" else " km/h"
            SChoice(L.t("Measure as"), listOf("speed" to (if (engine.imperial) "mph" else "km/h"), "pct" to L.t("% of the limit")), if (pct) "pct" else "speed") { prefs.put(PreferenceKeys.FLASH_PCT, it == "pct") }
            SChoice(L.t("In towns"), listOf("5", "10", "15", "20").map { it to it + unit }, prefs.s(PreferenceKeys.FLASH_TOWN, "10"),
                L.t("Limits up to 60 km/h (40 mph)")) { prefs.put(PreferenceKeys.FLASH_TOWN, it) }
            SChoice(L.t("Outside towns"), listOf("5", "10", "15", "20").map { it to it + unit }, prefs.s(PreferenceKeys.FLASH_OUT, "15")) { prefs.put(PreferenceKeys.FLASH_OUT, it) }
        }
        SToggle(prefs, L.t("Speed limit sounds"), PreferenceKeys.LIMIT_SOUNDS, true, L.t("The beep when you go over the limit and the beep or voice when it changes. Off keeps them quiet while cameras, hazards and other alerts still sound"))
        SToggle(prefs, L.t("Say \"Slow down\""), PreferenceKeys.SAY_SLOW_DOWN, false, L.t("The words \"Slow down\" after the beep when you go over the limit, instead of a beep alone"))
        SChoice(L.t("Speed alert sound"), listOf("double" to L.t("Double beep"), "siren" to L.t("Siren"), "buzz" to L.t("Low buzz")), prefs.s(PreferenceKeys.SPEED_ALERT_SOUND, "double"),
            L.t("The sound for going over the limit or the top speed, so it can't be mistaken for the camera and hazard beeps")) { prefs.put(PreferenceKeys.SPEED_ALERT_SOUND, it); engine.testSpeedAlert(it) }
        SToggle(prefs, L.t("Speed alert in the background"), PreferenceKeys.BG_SPEED_ALERT, false, L.t("Keeps the speed alert going while another app is in front, even with no route. Uses more battery and shows a notification"))
        SChoice(L.t("Top speed alert"), (if (engine.imperial) listOf("0", "60", "70", "80", "90") else listOf("0", "90", "100", "110", "120", "130", "140")).map { it to (if (it == "0") L.t("Off") else it + if (engine.imperial) " mph" else " km/h") },
            prefs.s(PreferenceKeys.ALERT_TOP_SPEED, "0"), L.t("A beep when you reach this speed, whatever the limit is")) { prefs.put(PreferenceKeys.ALERT_TOP_SPEED, it) }
        if (prefs.s(PreferenceKeys.ALERT_TOP_SPEED, "0") != "0") SToggle(prefs, L.t("Say \"Slow down\" at top speed"), PreferenceKeys.SAY_TOP_SPEED, true,
            L.t("Speak \"Slow down\" only when you reach your chosen top speed, not whenever you go over a road's speed limit"))
        SToggle(prefs, L.t("Say when the limit changes"), "limitchange", true, L.t("Not said in Warnings only mode, and not again when the limit goes back to the one you just left within a short stretch"))
        if (prefs.b(PreferenceKeys.LIMITCHANGE, true)) SToggle(prefs, L.t("Also when it goes up"), PreferenceKeys.LIMIT_UP_TOO, false, L.t("Off, a new limit is only said when it's lower than the one before"))
        if (prefs.b(PreferenceKeys.LIMITCHANGE, true)) SChoice(L.t("How"), listOf("both" to L.t("Chime and voice"), "voice" to L.t("Voice only"), "chime" to L.t("Chime only")),
            prefs.s(PreferenceKeys.LIMITCHANGE_HOW, "voice")) { prefs.put(PreferenceKeys.LIMITCHANGE_HOW, it) }
        if (prefs.b(PreferenceKeys.LIMITCHANGE, true)) SToggle(prefs, L.t("Pop-up when the limit changes"), PreferenceKeys.LIMIT_POPUP, false, L.t("The banner with the new limit. Off leaves just the sign by your speedometer, which pulses, and the sign on the route ahead"))
        SToggle(prefs, L.t("Upcoming speed limits"), PreferenceKeys.NEXT_LIMIT, true, L.t("The next limit on your route, as a sign on the map where it changes and a small one by your limit sign with how far it is, from about half a mile away"))
        SToggle(prefs, L.t("Show estimated limits"), "limitest", false, L.t("Where no limit is mapped, show the usual one for that kind of road (greyed out). Off shows no sign instead of a guess"))
    }
    SGroup(L.t("Cameras")) {
        SToggle(prefs, L.t("Speed cameras"), "cameras", true, L.t("Spoken and on-screen warnings as you come up to one"), sign = "camera")
        // (how they're warned about: jvetsuypens, #436)
        if (prefs.b(PreferenceKeys.CAMERA_WARNINGS, true)) SChoice(L.t("How"), listOf("both" to L.t("Chime and voice"), "voice" to L.t("Voice only"), "chime" to L.t("Chime only"), "silent" to L.t("Screen only")),
            prefs.s(PreferenceKeys.CAM_HOW, "both")) { prefs.put(PreferenceKeys.CAM_HOW, it) }
        if (prefs.b(PreferenceKeys.CAMERA_WARNINGS, true)) SToggle(prefs, L.t("Camera pop-up"), PreferenceKeys.CAM_POPUP, true, L.t("The banner on screen as you come up to one. The camera badge on the map shows either way"))
        if (prefs.b(PreferenceKeys.CAMERA_WARNINGS, true)) SToggle(prefs, L.t("Off where they're banned"), "cambanobey", true, L.t("France, Germany and Switzerland don't allow camera warnings, so they switch off there by themselves"))
        SToggle(prefs, L.t("Average speed checks"), "avgzones", true, L.t("Shows your average against the limit"), sign = "avg")
    }
    SGroup(L.t("Hazards"), footer = L.t("Speed bumps, schools, level crossings and fords come from OpenStreetMap, so some may be missing.")) {
        SToggle(prefs, L.t("Other warnings as pop-ups"), PreferenceKeys.ALL_POPUPS, false, L.t("Schools, speed bumps, average speed checks, weather and the rest. Off, only speed cameras, sharp bends and traffic jams pop up"))
        SToggle(prefs, L.t("Roadworks and incidents"), "incidents", true)
        if (prefs.b("incidents", true)) SToggle(prefs, L.t("Roadworks warnings"), "roadworkswarn", true, L.t("Turn off to stop the warning line and voice for roadworks. Accidents and closures still warn"))
        if (prefs.b("incidents", true)) SToggle(prefs, L.t("Police warnings"), PreferenceKeys.POLICE_WARN, true, L.t("Turn off to stop the warning line and voice for police directing traffic. They stay on the map"))
        SToggle(prefs, L.t("Wrong-way warning"), "wrongway", true, L.t("If you turn the wrong way into a one-way street"), sign = "wrongway")
        SToggle(prefs, L.t("Speed bumps"), "bumps", true, sign = "bump")
        SToggle(prefs, L.t("Sharp bends"), PreferenceKeys.BEND_WARN, true, L.t("Bends that need slowing for are striped yellow on the route, with a warning and a comfortable speed before each"), sign = "bend")
        SToggle(prefs, L.t("Schools at school-run times"), "schools", true, sign = "school")
        SToggle(prefs, L.t("Level crossings and fords"), "railford", true, L.t("A warning sign and a spoken warning for level crossings and fords on your route"), sign = "rail")
    }
    SGroup(L.t("Zones and reminders")) {
        SToggle(prefs, L.t("Clean Air Zones and ULEZ"), "zonewarn", true)
        SToggle(prefs, L.t("Break reminder after 2 hours"), "breakremind", true)
    }
    SharedReportsSettings(prefs, engine)
    SGroup(L.t("Your reports"), footer = L.t(if (com.headunit.launcher.SharedReportSync.available) "Make a report with the orange Report button on the map. Reports fade after a few hours." else "Make a report with the orange Report button on the map. Reports stay on this unit and fade after a few hours.")) {
        SToggle(prefs, L.t("Warn about reports ahead"), "policealerts", true)
        SItem(L.t("Reports still active"), "${engine.reportsActive().size}") { SButton(L.t("Clear"), danger = true) { engine.clearReports() } }
    }
}

// ------------------------------------------------------------------ Sound & voice

@Composable
private fun SoundSection(prefs: Prefs, engine: NavEngine) {
    val ctx = LocalContext.current
    SGroup(L.t("Directions")) {
        SChoice(L.t("Spoken guidance"), listOf("0" to L.t("All"), "1" to L.t("Alerts only"), "2" to L.t("Off")), engine.soundMode.toString(),
            L.t("Alerts only skips turn-by-turn but still speaks cameras, limits and hazards")) { prefs.put(PreferenceKeys.SOUND_MODE, it.toInt()) }
        if (!engine.isCar) SToggle(prefs, L.t("Walking and cycling directions"), PreferenceKeys.WALK_VOICE, true, L.t("The voice says each turn as you come to it on a walk or a ride"))
        SToggle(prefs, L.t("Say road names"), PreferenceKeys.VOICE_ROADS, true, L.t("Off gives just the direction: \"In 200 metres, turn left\", without the road or the places on the signs"))
        SToggle(prefs, L.t("Landmarks in directions"), PreferenceKeys.LANDMARK_DIRS, true, L.t("\"At the traffic lights, turn right\" in place of the distance when the turn is at the lights or a stop sign, on the turn card and in the voice"))
        SToggle(prefs, L.t("Smarter directions"), "smartvoice", true, L.t("Junction numbers and sign destinations, the next move when it comes straight after, and fewer early prompts on roads you drive a lot"))
    }
    SGroup(L.t("Voice and volume")) {
        SSlider(L.t("Chime volume"), prefs.i(PreferenceKeys.CHIME_VOL, 70).coerceIn(5, 100).toFloat(), 5f..100f, "%",
            sub = L.t("The beeps for speeding, limit changes and cameras, compared with the voice. Your head unit's volume, turned while it speaks, changes both"),
            reset = 70f) { prefs.put(PreferenceKeys.CHIME_VOL, it.toInt()); engine.testChime() }
        SSlider(L.t("Voice boost"), prefs.i(PreferenceKeys.VOICE_GAIN, 0).coerceIn(0, 18).toFloat(), 0f..18f, " dB",
            sub = L.t("Makes the spoken directions louder than the music. Very high settings can sound distorted, so turn it up a little at a time. It plays the voice like the chimes, so moving it up turns that switch on"),
            steps = 17, reset = 0f) {
            prefs.put(PreferenceKeys.VOICE_GAIN, it)
            if (it > 0) prefs.put(PreferenceKeys.VOICE_VIA_APP, true)
            engine.testVoice()
        }
        SToggle(prefs, L.t("Neural voice (Piper)"), PreferenceKeys.VOICE_PIPER, false, L.t("A natural Portuguese voice on the phone itself, instead of the system voice. Each voice is downloaded once; until then, and whenever it can't speak, the system voice says the directions as usual"))
        PiperVoice.refresh(ctx)
        // which voice speaks, and how fast: each voice is its own download, kept beside
        // the others, and only speaks in its own language - a Brazilian voice in a
        // European Portuguese app (or the other way round) leaves the system voice to speak
        SChoice(L.t("Neural voice"), PiperVoice.voices.map { it.id to it.label },
            prefs.piperVoiceId(),
            L.t("Faber, Cadu, Edresson and Jeff are Brazilian Portuguese; Tugão is European Portuguese"), wrap = true) {
            prefs.put(PreferenceKeys.VOICE_PIPER_VOICE, it)
        }
        SSlider(L.t("Neural voice speed"), prefs.piperSpeedPct().toFloat(), 70f..130f, "%",
            sub = L.t("How fast the neural voice speaks; 100% is its natural pace"),
            steps = 11, reset = 100f, live = true) { prefs.put(PreferenceKeys.VOICE_PIPER_SPEED, it) }
        SItem(L.t("Neural voice (Piper)"), when (PiperVoice.state(prefs.piperVoiceId())) {
            "ready" -> L.t("Voice ready")
            "downloading" -> L.t("Downloading voice… {0}%", PiperVoice.progress)
            "error" -> L.t("Download failed — try again")
            else -> L.t("Voice not downloaded yet")
        }) {
            when (PiperVoice.state(prefs.piperVoiceId())) {
                "ready" -> {
                    SButton(L.t("Test"), primary = true) { prefs.put(PreferenceKeys.VOICE_PIPER, true); engine.testVoice() }
                    SButton(L.t("Remove voice"), danger = true) { PiperVoice.remove(ctx, prefs.piperVoiceId()) }
                }
                "downloading" -> SButton(L.t("Downloading…")) { }
                else -> SButton(L.t("Download voice"), primary = true) { PiperVoice.download(ctx, prefs.piperVoiceId()) }
            }
        }
        SItem(L.t("Voice and language"), L.t("Uses the system text-to-speech voice")) { SButton(L.t("Open")) { openSystemSettings(ctx, "com.android.settings.TTS_SETTINGS") } }
        SItem(L.t("Volume")) { SButton(L.t("Open")) { openSystemSettings(ctx, Settings.ACTION_SOUND_SETTINGS) } }
    }
    SGroup(L.t("Voice not working?")) {
        SChoice(L.t("Voice channel"), listOf("nav" to L.t("Navigation"), "media" to L.t("Media"), "notif" to L.t("Notification"), "alarm" to L.t("Alarm"), "ring" to L.t("Ringtone")), prefs.s(PreferenceKeys.VOICE_CHANNEL, "nav"),
            L.t("If you hear the beeps but not the spoken directions, choose Media: some head units don't play the navigation channel. If the voice shares the music's volume, try Notification, Alarm or Ringtone (some units call one of these Broadcast)"), wrap = true) { prefs.put(PreferenceKeys.VOICE_CHANNEL, it) }
        if (android.os.Build.VERSION.SDK_INT >= 28 && !engine.isCar) SChoice(L.t("Voice comes out of"), listOf("auto" to L.t("Automatic"), "phone" to L.t("Phone speaker")), prefs.s(PreferenceKeys.VOICE_OUT, "auto"),
            L.t("Phone speaker keeps the directions and chimes on the phone while music plays over Bluetooth. Not for Android Auto, which uses the car's speakers")) { prefs.put(PreferenceKeys.VOICE_OUT, it) }
        SToggle(prefs, L.t("Pause the music for the voice"), PreferenceKeys.VOICE_PAUSES_MUSIC, false, L.t("Stops the music while the directions are spoken and carries on after, instead of just lowering it. For when lowering isn't enough: how far the music drops is up to your music app"))
        SToggle(prefs, L.t("Play the voice like the chimes"), PreferenceKeys.VOICE_VIA_APP, false, L.t("Turn on if the music is lowered for the beeps but not for the spoken directions: some head units only lower it for sound the app plays itself"))
    }
}


// ------------------------------------------------------------------ Places & trips

@Composable
private fun PlaceItem(label: String, p: Place?, onChange: () -> Unit, onClear: () -> Unit) {
    SItem(label, p?.let { it.name + (if (it.sub.isNotBlank()) ", " + it.sub else "") } ?: L.t("Not set")) {
        SButton(if (p != null) L.t("Change") else L.t("Set"), primary = true, onClick = onChange)
        if (p != null) SButton(L.t("Clear"), danger = true, onClick = onClear)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlacesSection(engine: NavEngine) {
    val pl = engine.places
    val importContext = LocalContext.current
    var settingSlot by remember { mutableStateOf<String?>(null) }
    // (read again whenever the saved places change, so a change shows straight away)
    val slotsRaw = engine.prefs.s(PreferenceKeys.PLACE_HOME, "") + engine.prefs.s("place_work", "")
    SGroup(L.t("Saved places"), footer = L.t("Home and Work can also be set from the pills under the search bar, or the house or briefcase on the route options.")) {
        PlaceItem(L.t("Home"), remember(slotsRaw) { pl.slot("home") }, { settingSlot = "home" }) { pl.clearSlot("home") }
        PlaceItem(L.t("Work"), remember(slotsRaw) { pl.slot("work") }, { settingSlot = "work" }) { pl.clearSlot("work") }
    }
    settingSlot?.let { s -> AddPlaceDialog(engine, null, slot = s) { settingSlot = null } }
    // your own labelled places: rename, reorder or remove
    val raw = engine.prefs.s(PreferenceKeys.PLACES_CUSTOM, "")
    val mine = remember(raw) { pl.customs() }
    var renaming by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    // (filed in groups if you like, GitHub #138: a group folds open to its places; each place has a Group button)
    var grouping by remember { mutableStateOf<String?>(null) }
    var openGroups by remember { mutableStateOf(setOf<String>()) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    val groups = remember(raw) { pl.groups() }
    var importingGoogle by remember { mutableStateOf(false) }
    // where imported places go: "none" (straight into Your places), "google" (a Google Maps folder) or "named" (a folder of your choice)
    var importInto by rememberSaveable { mutableStateOf("google") }
    var importFolder by rememberSaveable { mutableStateOf("") }
    val googleMapsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            importingGoogle = false
        } else {
            val folder = when (importInto) { "none" -> ""; "named" -> importFolder.trim(); else -> L.t("Google Maps") }
            Thread {
                val outcome = try {
                    val json = importContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val places = com.headunit.launcher.GoogleMapsImport.parse(json)
                    // (not starred, so 50 imported places don't fill the row next to Home and Work: GitHub #261)
                    if (places.isEmpty()) null else pl.importToPlaces(places, folder)
                } catch (_: Throwable) { null }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    importingGoogle = false
                    if (outcome == null) engine.toast(L.t("No saved places found in that file"), 3500)
                    else engine.toast(L.t("Imported {0} into Your places · already saved {1}", outcome.first, outcome.second), 5000)
                }
            }.start()
        }
    }
    SGroup(L.t("Your places"), footer = L.t("The starred ones show next to Home and Work under the search bar; tap a star to change it. All of them are in search and the Your places shortcut.")) {
        if (mine.isEmpty()) SNote(L.t("No places of your own yet."))
        @Composable
        fun placeRow(i: Int, lp: com.headunit.launcher.LabeledPlace, indent: Boolean) {
            val ind = if (indent) Modifier.padding(start = 18.dp) else Modifier
            Column(ind) {
                if (renaming == lp.label) {
                    var t by remember(lp.label) { mutableStateOf(lp.label) }
                    SItem(L.t("Rename {0}", lp.label)) {
                        SField(t, { t = it.take(24) }, width = 220.dp)
                        SButton(L.t("Save"), primary = true) { pl.renameCustom(lp.label, t); renaming = null }
                    }
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    // the star: shown next to Home and Work (yellow) or not (grey)
                    Icon(if (lp.pinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        if (lp.pinned) L.t("Shown next to Home and Work") else L.t("Not shown next to Home and Work"),
                        tint = if (lp.pinned) Color(0xFFFFC928) else LocalVw.current.sub,
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable { pl.setPinned(lp.label, !lp.pinned) }.padding(8.dp))
                    Box(Modifier.weight(1f)) { SItem(lp.label, lp.place.name + if (lp.place.sub.isNotBlank()) ", " + lp.place.sub else "") {
                    if (i > 0) SButton("↑") { pl.moveCustom(lp.label, -1) }
                    SButton(L.t("Group")) { grouping = if (grouping == lp.label) null else lp.label }
                    SButton(L.t("Rename")) { renaming = lp.label }
                    SButton(L.t("Remove"), danger = true) { pl.removeCustom(lp.label) }
                } }
                }
                if (grouping == lp.label) {
                    var newName by remember(lp.label) { mutableStateOf("") }
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (g in groups) if (g != lp.group) SButton(g) { pl.setGroup(lp.label, g); grouping = null; openGroups = openGroups + g }
                        SField(newName, { newName = it.take(24) }, placeholder = L.t("New group"), width = 180.dp)
                        if (newName.isNotBlank()) SButton(L.t("Add"), primary = true) { pl.setGroup(lp.label, newName); openGroups = openGroups + newName.trim(); grouping = null }
                        if (lp.group.isNotBlank()) SButton(L.t("No group")) { pl.setGroup(lp.label, ""); grouping = null }
                        SButton(L.t("Cancel")) { grouping = null }
                    }
                }
            }
        }
        // the groups first, each folding open; then the places in no group
        for (g in groups) {
            val inG = mine.withIndex().filter { it.value.group == g }
            val open = g in openGroups
            if (renamingGroup == g) {
                var t by remember(g) { mutableStateOf(g) }
                SItem(L.t("Rename {0}", g)) {
                    SField(t, { t = it.take(24) }, width = 220.dp)
                    SButton(L.t("Save"), primary = true) { pl.renameGroup(g, t); if (open) openGroups = openGroups - g + t.trim(); renamingGroup = null }
                }
            } else SItem((if (open) "▾ " else "▸ ") + g, if (inG.size == 1) L.t("1 place") else L.t("{0} places", inG.size),
                onClick = { openGroups = if (open) openGroups - g else openGroups + g }) {
                SButton(L.t("Ungroup")) { pl.ungroup(g); openGroups = openGroups - g }
                SButton(L.t("Rename")) { renamingGroup = g }
            }
            if (open) for ((i, lp) in inG) placeRow(i, lp, true)
        }
        mine.forEachIndexed { i, lp -> if (lp.group.isBlank()) placeRow(i, lp, false) }
        SItem(L.t("Add a place")) { SButton(L.t("Add"), primary = true) { adding = true } }
        SChoice(L.t("Import Google Maps into"), listOf("none" to L.t("Your places"), "google" to L.t("Google Maps folder"), "named" to L.t("A folder I name")), importInto) { importInto = it }
        if (importInto == "named") SItem(L.t("New group")) { SField(importFolder, { importFolder = it.take(24) }, placeholder = L.t("New group"), width = 220.dp) }
        SItem(L.t("Import Google Maps"), L.t("Choose a Saved Places.json file from Google Takeout. The places go where you chose above")) {
            SButton(if (importingGoogle) L.t("Importing…") else L.t("Choose"), primary = true) {
                if (!importingGoogle) {
                    importingGoogle = true
                    try { googleMapsPicker.launch(arrayOf("application/json", "text/plain", "*/*")) }
                    catch (_: Exception) { importingGoogle = false; engine.toast(L.t("No saved places found in that file"), 3500) }
                }
            }
        }
    }
    if (adding) AddPlaceDialog(engine, null) { adding = false }
    val favRaw = engine.prefs.s(PreferenceKeys.PLACES_FAVOURITES, "")
    val storedFavs = remember(favRaw) { pl.favourites() }
    var favSortNearest by rememberSaveable { mutableStateOf(engine.prefs.b("favsortnearest", false)) }
    val hereForFavs = engine.fix?.pos
    val favs = remember(storedFavs, favSortNearest, hereForFavs, L.lang) {
        if (favSortNearest && hereForFavs != null) storedFavs.sortedBy { Geo.dist(hereForFavs, it.pos) }
        else {
            val collator = java.text.Collator.getInstance(L.locale)
            storedFavs.sortedWith { a, b -> collator.compare(a.name, b.name) }
        }
    }
    var renamingFav by remember { mutableStateOf<Place?>(null) }
    var slotFor by remember { mutableStateOf<Place?>(null) }
    SGroup(L.t("Favourites")) {

        if (favs.size > 1) SItem(L.t("Sort favourites")) {
            SButton(L.t("A–Z"), primary = !favSortNearest) { favSortNearest = false; engine.prefs.put("favsortnearest", false) }
            SButton(L.t("Nearest"), primary = favSortNearest) { favSortNearest = true; engine.prefs.put("favsortnearest", true) }
        }
        if (favs.isEmpty()) SNote(L.t("No favourites yet. Tap the star on a destination to add one."))
        favs.forEach { f ->
            when {
                renamingFav == f -> {
                    var t by remember(f) { mutableStateOf(f.name) }
                    SItemStacked(L.t("Rename {0}", f.name)) {
                        SField(t, { t = it.take(40) }, width = 220.dp)
                        SButton(L.t("Save"), primary = true) { pl.renameFavourite(f, t); renamingFav = null }
                    }
                }
                slotFor == f -> SItemStacked(L.t("Make {0}…", f.name)) {
                    SButton(L.t("Home"), primary = true) { pl.setSlot("home", f); slotFor = null; engine.toast(L.t("{0} is now Home", f.name), 2500) }
                    SButton(L.t("Work"), primary = true) { pl.setSlot("work", f); slotFor = null; engine.toast(L.t("{0} is now Work", f.name), 2500) }
                    SButton(L.t("Cancel")) { slotFor = null }
                }
                else -> SItemStacked(f.name, f.sub) {
                    SButton(L.t("Rename")) { renamingFav = f }
                    SButton(L.t("Make Home / Work")) { slotFor = f }
                    SButton(L.t("Move to Your places")) { pl.moveFavouriteToPlaces(f); engine.toast(L.t("{0} moved to Your places", f.name), 2500) }
                    SButton(L.t("Remove"), danger = true) { pl.toggleFavourite(f) }
                }
            }
        }
        // (favourites are best kept short, as they all show next to Home and Work: the rest can go to Your places in one go, GitHub #261)
        if (favs.size > 1) SItem(L.t("Move every favourite to Your places"), L.t("In a Favourites group there, so they leave the row next to Home and Work")) {
            SButton(L.t("Move all")) { val n = pl.moveAllFavouritesToPlaces(L.t("Favourites")); engine.toast(L.t("{0} moved to Your places", n), 2500) }
        }
        if (favs.size > 1) SItem(L.t("Remove every favourite")) { SButton(L.t("Remove all"), danger = true) { pl.clearFavourites() } }
    }
    // (the Home and Work buttons under the search bar, in the app and on Android Auto: each can be left off)
    // everything about the area under the search bar in one place (it was spread over four groups)
    SGroup(L.t("Under the search bar"), footer = L.t("On this screen and on Android Auto. Your Home and Work places are kept either way.")) {
        SToggle(engine.prefs, L.t("Search as a button"), PreferenceKeys.SEARCH_BUTTON, false,
            L.t("With no route, a round search button in the corner instead of the search bar and its buttons, so the arrow sits in the middle. Tap it to search"))
        SToggle(engine.prefs, L.t("Home button"), PreferenceKeys.HOME_BTN, true)
        SToggle(engine.prefs, L.t("Work button"), PreferenceKeys.WORK_BTN, true)
        SToggle(engine.prefs, L.t("Your places next to Home and Work"), PreferenceKeys.ROW_PLACES, true, L.t("Only the starred ones show there"))
        SToggle(engine.prefs, L.t("Recent places under the search bar"), "quicklist", true, L.t("Your saved places are in the row of tiles under the search bar, which ends with Add a place"))
    }
    ShortcutsGroup(engine)
    SGroup(L.t("History"), footer = L.t("Swipe a place sideways on the Saved & recent list to take it off.")) {
        SItem(L.t("Recent destinations"), L.t("{0} recent, plus places remembered for searching without signal", pl.recents().size)) {
            SButton(L.t("Clear"), danger = true) { pl.clearHistory(); engine.habits.clear(); engine.toast(L.t("History cleared"), 2000) }
        }
    }
    TripsGroup(engine)
}

@Composable
private fun TripsGroup(engine: NavEngine) {
    var shown by remember { mutableStateOf(engine.trips.all()) }
    val fmt = com.headunit.launcher.Clock.format("EEE d MMM, ")
    val k = if (engine.imperial) 2.23694 else 3.6
    val unit = if (engine.imperial) "mph" else "km/h"
    // the road of each of the last 8 trips is kept: 1 = can be saved as one of your routes, 2 = has been (#468)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val uiScope = androidx.compose.runtime.rememberCoroutineScope()
    var roads by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var naming by remember { mutableStateOf<Pair<Trip, String>?>(null) }
    var refresh by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(shown, refresh) {
        roads = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.headunit.launcher.TripRoutes.state(ctx, shown.take(com.headunit.launcher.TripRoutes.KEEP).map { it.start }) }
    }
    naming?.let { (t, suggested) ->
        SaveMyRouteDialog(suggested, onSave = { n -> naming = null; engine.saveTripRoute(t, n) { refresh++ } }, onClose = { naming = null })
    }
    SGroup(L.t("Trip log")) {
        if (shown.isEmpty()) SNote(L.t("No trips yet. Every drive is recorded here when you park."))
        else SItem("${shown.size} trips", Geo.fmtDist(shown.sumOf { it.dist }, engine.imperial) + L.t(" in all")) { SButton(L.t("Clear"), danger = true) { engine.trips.clear(); shown = emptyList() } }
        shown.take(50).forEach { t ->
            val mins = ((t.end - t.start) / 60000L).toInt()
            SItem(
                fmt.format(java.util.Date(t.start)) + (if (t.to.isNotBlank()) " → ${t.to}" else ""),
                L.t("{0} · moving {1} · top {2} {3}", Geo.fmtDur(mins * 60.0), Geo.fmtDur(t.moving.toDouble()), Math.round(t.maxSpeed * k), unit),
            ) { Text(Geo.fmtDist(t.dist, engine.imperial), color = LocalVw.current.text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            when (roads[t.start]) {
                1 -> Row(Modifier.padding(bottom = 6.dp)) { SButton(L.t("Save as my route"), primary = true) { uiScope.launch { naming = t to engine.tripRouteName(t) } } }
                2 -> Text(L.t("Saved") + " ✓", color = LocalVw.current.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
    }
}


/** Share your ETA and places sent from other apps (part of Places & trips). */
/** Your own normal zoom when not on a route: a slider from further out to closer, and Reset. */
@Composable
private fun DefaultZoomRow(prefs: Prefs) {
    val c = LocalVw.current
    val saved = (prefs.s(PreferenceKeys.DEFAULT_ZOOM, "-1").toFloatOrNull() ?: -1f).coerceIn(-2f, 2f)
    var v by remember(saved) { mutableStateOf(saved) }
    fun save(x: Float) = prefs.put(PreferenceKeys.DEFAULT_ZOOM, String.format(java.util.Locale.US, "%.2f", x))
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        SItem(L.t("Default zoom"), L.t("When you're not on a route. Auto zoom still pulls out at speed and moves in at junctions, round your setting. Or zoom with + and − on the map and tap \"Make this my default\"")) {
            if (kotlin.math.abs(v + 1f) > 0.01f) SButton(L.t("Reset")) { v = -1f; save(-1f) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(L.t("Further out"), color = c.sub, fontSize = 13.sp)
            androidx.compose.material3.Slider(value = v, onValueChange = { v = (Math.round(it * 4f) / 4f) }, onValueChangeFinished = { save(v) },
                valueRange = -2f..2f, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            Text(L.t("Closer"), color = c.sub, fontSize = 13.sp)
        }
    }
    SToggle(prefs, L.t("Auto zoom"), PreferenceKeys.AUTO_ZOOM, true, L.t("Zooms out at speed and in at junctions. Off keeps one steady zoom, which + and − still change"))
    SToggle(prefs, L.t("Keep my zoom while driving"), PreferenceKeys.KEEP_ZOOM, false, L.t("Off: the map zooms by itself and goes back after a few seconds. On: the zoom you choose with pinch, + or − stays until you change it. Re-centre only centres the car"))
}

/**
 * Sending places from the phone to the head unit (through a free relay, encrypted with the pairing code). The head unit makes the
 * code; you type it on the phone.
 */
@Composable
private fun PhoneLinkGroup(prefs: Prefs) {
    val code = prefs.s(PreferenceKeys.LINK_CODE, "")
    val role = prefs.s(PreferenceKeys.LINK_ROLE, "")
    var typing by remember { mutableStateOf(false) }
    SGroup(L.t("Send places from your phone"), footer = L.t("Pair once: on the head unit, tap Pair a phone and type its code into Horizon Nav on your phone (in this same place). Then \"Send to car\" on the phone's route screen sends the place to the head unit, which starts it the next time it's on (within 12 hours). Places go through ntfy.sh, a free message relay, scrambled with your code so only your phone and car can read them.")) {
        when {
            code.isNotBlank() && role == "car" -> {
                SItem(L.t("This is the car"), L.t("Paired. Code {0}: type it on another phone to add it too", com.headunit.launcher.CarLink.pretty(code))) {
                    SButton(L.t("Unpair"), danger = true) { prefs.put(PreferenceKeys.LINK_CODE, ""); prefs.put(PreferenceKeys.LINK_ROLE, ""); prefs.put(PreferenceKeys.LINK_LAST, "") }
                }
                val qr = remember(code) { donateQr(com.headunit.launcher.CarLink.pretty(code), 300) }
                if (qr != null) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(110.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(6.dp)) {
                        androidx.compose.foundation.Image(qr, L.t("The pairing code as a QR code"), Modifier.size(98.dp), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
                    }
                    Text(com.headunit.launcher.CarLink.pretty(code), color = LocalVw.current.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
            }
            code.isNotBlank() && role == "phone" -> SItem(L.t("This is your phone"), L.t("Paired with your car ({0}). \"Send to car\" is on the route screen, next to Save", com.headunit.launcher.CarLink.pretty(code))) {
                SButton(L.t("Unpair"), danger = true) { prefs.put(PreferenceKeys.LINK_CODE, ""); prefs.put(PreferenceKeys.LINK_ROLE, "") }
            }
            else -> {
                SItem(L.t("On the head unit"), L.t("Makes a code to type on your phone")) {
                    SButton(L.t("Pair a phone"), primary = true) { prefs.put(PreferenceKeys.LINK_CODE, com.headunit.launcher.CarLink.newCode()); prefs.put(PreferenceKeys.LINK_ROLE, "car"); prefs.put(PreferenceKeys.LINK_LAST, "") }
                }
                SItem(L.t("On your phone"), L.t("Type the code the head unit shows")) { SButton(L.t("Enter code")) { typing = true } }
                if (typing) SFieldItem(L.t("Car's code"), "", L.t("Like K7P-4QX-M2D"), placeholder = L.t("K7P-4QX-M2D")) { t ->
                    val ok = com.headunit.launcher.CarLink.clean(t)
                    if (ok != null) { prefs.put(PreferenceKeys.LINK_CODE, ok); prefs.put(PreferenceKeys.LINK_ROLE, "phone"); typing = false }
                }
            }
        }
    }
}

@Composable
private fun SharingGroups(prefs: Prefs) {
    val ctx = LocalContext.current
    val pkg = android.net.Uri.parse("package:" + ctx.packageName)
    SGroup(L.t("Share your ETA"), footer = L.t("The share button on the trip card texts your arrival time and a map link. On a head unit without a SIM it opens your messaging app instead.")) {
        val pickEta = rememberEtaContactPicker(prefs)
        SItem(L.t("Send it to"), prefs.s(PreferenceKeys.ETA_NAME, "").ifBlank { L.t("No one chosen yet") }) {
            SButton(if (prefs.s(PreferenceKeys.ETA_NUMBER, "").isBlank()) L.t("Choose") else L.t("Change")) { pickEta() }
            if (prefs.s(PreferenceKeys.ETA_NUMBER, "").isNotBlank()) SButton(L.t("Clear"), danger = true) { prefs.put(PreferenceKeys.ETA_NUMBER, ""); prefs.put(PreferenceKeys.ETA_NAME, "") }
        }
    }
    SGroup(L.t("Places from other apps"), footer = L.t("Share a place to Horizon Nav from Google Maps, WhatsApp, Contacts or a web page and it plans the route. To open Google Maps links here straight away, tap Open by default and add the links.")) {
        SItem(L.t("Google Maps links")) {
            SButton(L.t("Open by default")) {
                if (android.os.Build.VERSION.SDK_INT >= 31) openSystemSettings(ctx, Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkg)
                else openSystemSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
            }
        }
    }
}

// ------------------------------------------------------------------ Fuel & charging

@Composable
private fun FuelSection(prefs: Prefs, engine: NavEngine) {
    // (kept in the same units inside whichever are shown, miles per kWh and UK miles per gallon, so saved figures don't change)
    val mi = engine.imperial
    fun num(t: String) = t.filter { it.isDigit() || it == '.' }
    fun fmt1(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else String.format(java.util.Locale.US, "%.1f", v)
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    SGroup(L.t("Fuel prices"), footer = L.t("Live prices come from the government's Fuel Finder scheme. It's free: on gov.uk search \"Fuel Finder\", register as an information recipient with a GOV.UK One Login, then paste the client ID and secret here. Without them the fuel list still works, just without prices.")) {
        SChoice(L.t("Your fuel"), listOf("E10" to L.t("Unleaded"), "E5" to L.t("Super"), "B7" to L.t("Diesel"), "E85" to L.t("Bioethanol (E85)"), "LPG" to L.t("LPG (Autogas)"), "EV" to L.t("Electric")), prefs.s(PreferenceKeys.FUEL_TYPE, "E10")) { prefs.put(PreferenceKeys.FUEL_TYPE, it) }
        SToggle(prefs, L.t("Suggest a fuel stop on long trips"), "smartfuel", true, if (prefs.s(PreferenceKeys.FUEL_TYPE, "E10") == "EV") (if (mi) L.t("Over about 95 miles") else L.t("Over about 150 km")) + L.t(", a charging point along the way with the shortest detour") else (if (mi) L.t("Over about 95 miles") else L.t("Over about 150 km")) + L.t(", the best-value station along the way"))
        SFieldItem(L.t("Client ID"), prefs.s(PreferenceKeys.FFID, "")) { prefs.put(PreferenceKeys.FFID, it.trim()) }
        SFieldItem(L.t("Client secret"), prefs.s(PreferenceKeys.FFSECRET, ""), password = true) { prefs.put(PreferenceKeys.FFSECRET, it.trim()) }
        var st by remember { mutableStateOf(FuelFinder.status) }
        // (what's kept on the device, read off the main thread, when nothing has happened yet this session)
        androidx.compose.runtime.LaunchedEffect(Unit) { if (st.isBlank()) st = withContext(Dispatchers.IO) { FuelFinder.savedStatus(ctx) } }
        var busy by remember { mutableStateOf(false) }
        SItem(L.t("Prices"), st.ifBlank { if (FuelFinder.configured(prefs)) L.t("Not downloaded yet") else L.t("Add your details first") }) {
            SButton(if (busy) L.t("Updating…") else L.t("Update now"), primary = true) {
                if (!busy && FuelFinder.configured(prefs)) {
                    busy = true; st = L.t("Downloading stations and prices (the first time takes a minute)…")
                    sc.launch {
                        try { withContext(Dispatchers.IO) { FuelFinder.refresh(ctx, prefs, force = true) } } catch (e: Exception) { }
                        st = FuelFinder.status; busy = false
                    }
                }
            }
        }
        SItem(L.t("Spotted a wrong price?")) { SButton(L.t("Report it")) { openSystemSettings(ctx, android.content.Intent.ACTION_VIEW, android.net.Uri.parse(FuelFinder.REPORT_URL)) } }
    }
    SGroup(L.t("Fuel prices outside the UK"), footer = L.t("France and Austria work by themselves, from their governments' own price services. Germany needs a free key from creativecommons.tankerkoenig.de (Tankerkönig). Australia (NSW and Tasmania) needs a free API key and secret from api.nsw.gov.au (Fuel API). Prices show in cents a litre, e.g. 189.9c. Elsewhere the fuel list still works, without prices.") + " " + L.t("Italy works by itself too, with the government's prices from each morning, updated once a day.")) {
        SFieldItem(L.t("Tankerkönig key (Germany)"), prefs.s(PreferenceKeys.TANKERKOENIG_KEY, ""), placeholder = L.t("Paste the key"), password = true) { prefs.put(PreferenceKeys.TANKERKOENIG_KEY, it.trim()) }
        SFieldItem(L.t("FuelCheck API key (Australia)"), prefs.s(PreferenceKeys.NSW_FUEL_KEY, ""), sub = L.t("New South Wales and Tasmania"), placeholder = L.t("Paste the API key"), password = true) { prefs.put(PreferenceKeys.NSW_FUEL_KEY, it.trim()) }
        SFieldItem(L.t("FuelCheck API secret"), prefs.s(PreferenceKeys.NSW_FUEL_SECRET, ""), placeholder = L.t("Paste the API secret"), password = true) { prefs.put(PreferenceKeys.NSW_FUEL_SECRET, it.trim()) }
    }
    if (prefs.s(PreferenceKeys.FUEL_TYPE, "E10") == "EV") SGroup(L.t("Your electric car"), footer = L.t("With the efficiency and price filled in, each route shows roughly what it will cost to charge for. The efficiency and battery size also give the battery estimate on the trip card and the charging stop suggestions (set your battery level on the route options).")) {
        SToggle(prefs, L.t("Battery estimate on the trip card"), PreferenceKeys.EV_PCT_CARD, true, L.t("Roughly how much battery you'll arrive with, on the phone and Android Auto. It's worked out from your settings, not read from the car"))
        SToggle(prefs, L.t("Show petrol stations too"), PreferenceKeys.EV_SHOW_FUEL, false, L.t("The Fuel button on the map page (on the phone and Android Auto). Off: Charging takes its place"))
        // the charger list: only fast enough ones, and only the providers you use (Seali7Aut, #343)
        SChoice(L.t("Charger speed"), listOf("0" to L.t("Any"), "22" to "22 kW+", "50" to "50 kW+", "150" to "150 kW+"), prefs.i(PreferenceKeys.EV_MIN_KW, 0).toString(),
            L.t("Hide chargers slower than this. Chargers whose speed isn't known are still shown")) { prefs.put(PreferenceKeys.EV_MIN_KW, it.toIntOrNull() ?: 0) }
        SChoice(L.t("Charger detour"), listOf("0" to L.t("Usual"), "5" to L.t("{0} min", 5), "10" to L.t("{0} min", 10), "15" to L.t("{0} min", 15)), prefs.i(PreferenceKeys.EV_DETOUR_MIN, 0).toString(),
            L.t("On a route, how many minutes off it a charger can be and still be listed. Bigger finds chargers further from the road")) { prefs.put(PreferenceKeys.EV_DETOUR_MIN, it.toIntOrNull() ?: 0) }
        SFieldItem(L.t("Only these providers"), prefs.s(PreferenceKeys.EV_PROVIDERS, ""), L.t("Names separated by commas. Blank shows all"), placeholder = "Ionity, Tesla, Fastned") { prefs.put(PreferenceKeys.EV_PROVIDERS, it.take(120)) }
        if (mi) SFieldItem(L.t("Efficiency (miles per kWh)"), prefs.s(PreferenceKeys.EVMPK, ""), placeholder = L.t("e.g. 3.5"), number = true) { s -> prefs.put(PreferenceKeys.EVMPK, num(s).take(5)) }
        else SFieldItem(L.t("Efficiency (km per kWh)"), prefs.s(PreferenceKeys.EVMPK, "").toDoubleOrNull()?.let { fmt1(it * 1.609344) } ?: "", placeholder = L.t("e.g. 5.6"), number = true) { s ->
            prefs.put(PreferenceKeys.EVMPK, num(s).toDoubleOrNull()?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.3f", it / 1.609344) } ?: "")
        }
        SFieldItem(L.t("Usable battery (kWh)"), prefs.s(PreferenceKeys.EV_BATTERY_KWH, ""), L.t("For the battery estimate and charging stops (60 if left blank)"), placeholder = L.t("e.g. 64"), number = true) { s -> prefs.put(PreferenceKeys.EV_BATTERY_KWH, s.filter { it.isDigit() || it == '.' }.take(5)) }
        // (in currencies where a kWh or a litre costs more than a few of the main unit, rupees or kroner say, the price is asked for
        // as it's normally written, in that currency: bijindas)
        val cur = moneyCurrency(prefs)
        val small = smallUnitPrices(cur)
        val sym = try { cur.getSymbol(java.util.Locale.getDefault()) } catch (e: Exception) { cur.currencyCode }
        SFieldItem(if (!small) L.t("Electricity price per kWh ({0})", sym) else if (mi) L.t("Electricity price (pence per kWh)") else L.t("Electricity price (cents per kWh)"), prefs.s(PreferenceKeys.EVPPK, ""), placeholder = if (small) L.t("e.g. 28") else "", number = true) { s -> prefs.put(PreferenceKeys.EVPPK, s.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }
    } else SGroup(L.t("Fuel cost on the route options"), footer = L.t("With both filled in, each route shows roughly what it will cost in fuel.")) {
        if (mi) SFieldItem(L.t("Fuel economy (miles per gallon)"), prefs.s(PreferenceKeys.FUELMPG, ""), placeholder = L.t("e.g. 45"), number = true) { s -> prefs.put(PreferenceKeys.FUELMPG, num(s).take(5)) }
        // litres per 100 km: 282.48 / UK miles per gallon
        else SFieldItem(L.t("Fuel use (litres per 100 km)"), prefs.s(PreferenceKeys.FUELMPG, "").toDoubleOrNull()?.takeIf { it > 0 }?.let { fmt1(282.481 / it) } ?: "", placeholder = L.t("e.g. 6.3"), number = true) { s ->
            prefs.put(PreferenceKeys.FUELMPG, num(s).toDoubleOrNull()?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.2f", 282.481 / it) } ?: "")
        }
        val cur = moneyCurrency(prefs)
        val small = smallUnitPrices(cur)
        val sym = try { cur.getSymbol(java.util.Locale.getDefault()) } catch (e: Exception) { cur.currencyCode }
        SFieldItem(if (!small) L.t("Fuel price per litre ({0})", sym) else if (mi) L.t("Fuel price (pence per litre)") else L.t("Fuel price (cents per litre)"), prefs.s(PreferenceKeys.FUELPPL, ""), placeholder = if (small) L.t("e.g. 139.9") else "", number = true) { s -> prefs.put(PreferenceKeys.FUELPPL, s.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }
    }
    // (ZarulOfficial #316)
    SGroup(L.t("Live fuel cost")) {
        SToggle(prefs, L.t("Live fuel cost"), PreferenceKeys.LIVE_FUEL, false, L.t("What the trip has cost so far, from the distance you've really driven, under the trip card's figures, and the total when you arrive. Uses the economy and price above"))
    }
}


/** Town and village names for your country, so search works with no signal even without the full pack. */
@Composable
private fun OfflinePlacesGroup(engine: NavEngine) {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    // the country of the chosen pack, else the one you're in
    val cc = engine.chosenPack().country.ifBlank { engine.detectedCountry }.ifBlank { "GB" }
    val where = countryName(cc)
    var state by remember { mutableStateOf(if (OfflinePlaces.installed(ctx)) L.t("Installed (%.1f MB)").format(OfflinePlaces.sizeMb(ctx)) else L.t("Not downloaded")) }
    var busy by remember { mutableStateOf(false) }
    SGroup(L.t("Place names"), footer = L.t("A small download of towns and villages in {0}, so you can search for them without signal even without the full pack.", where)) {
        SItem(L.t("Towns and villages"), state) {
            SButton(if (busy) L.t("Downloading…") else if (OfflinePlaces.installed(ctx)) L.t("Update") else L.t("Download"), primary = !OfflinePlaces.installed(ctx)) {
                if (!busy) {
                    busy = true; state = L.t("Downloading (needs signal)…")
                    sc.launch {
                        try {
                            val n = withContext(Dispatchers.IO) { OfflinePlaces.download(ctx, cc) }
                            state = L.t("Installed: {0} places", n); engine.toast(L.t("Offline places ready"), 3000)
                        } catch (e: Exception) { state = L.t("Failed: {0}", e.message) } finally { busy = false }
                    }
                }
            }
            if (OfflinePlaces.installed(ctx) && !busy) SButton(L.t("Remove"), danger = true) { OfflinePlaces.delete(ctx); state = L.t("Not downloaded") }
        }
    }
}

// ------------------------------------------------------------------ Screen & sizes

@Composable
private fun ScreenSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Screen")) {
        SToggle(prefs, L.t("Full screen"), PreferenceKeys.FULLSCREEN, true, L.t("Hides the status and navigation bars. Turn off if your head unit has its own bar (climate, home button) that the map covers"))
        SSlider(L.t("Brightness"), prefs.i(PreferenceKeys.BRIGHT, 100).toFloat(), 10f..100f, "%", sub = L.t("100% leaves it to the system"), live = true) { prefs.put(PreferenceKeys.BRIGHT, it) }
        SToggle(prefs, L.t("Dim the screen at night"), "dimnight", false)
        SToggle(prefs, L.t("Dim the screen in tunnels"), PreferenceKeys.DIMTUNNEL, false, L.t("While your route goes through a tunnel, day or night, so the screen doesn't dazzle"))
        SToggle(prefs, L.t("Keep the screen on"), "keepon", true)
        SToggle(prefs, L.t("Keep the screen on without a route"), PreferenceKeys.KEEPON_NOROUTE, false, L.t("On a phone the screen stays on only while you navigate. Turn this on to keep it on while you just watch the map and traffic. Uses more battery"))
        SChoice(L.t("App theme"), listOf("classic" to L.t("Classic"), "horizon" to L.t("Horizon")), prefs.s(PreferenceKeys.APP_STYLE, "classic"),
            L.t("Horizon: square buttons and flat panels, by day and by night")) { prefs.put(PreferenceKeys.APP_STYLE, it) }
        SToggle(prefs, L.t("Glass panels"), "glass", false, L.t("See-through cards tinted by the map. Off gives solid cards"))
        SToggle(prefs, L.t("New portrait layout"), PreferenceKeys.PORTRAIT_SHEET, true, L.t("On an upright screen with no route: just the search bar at the top, and your places, music and notices in a sheet along the bottom"))
        SChoice(L.t("Mapbox logo position"), listOf("tl" to L.t("Top left"), "tr" to L.t("Top right"), "bl" to L.t("Bottom left"), "br" to L.t("Bottom right")), prefs.s(PreferenceKeys.MAPBOX_LOGO, "tr"),
            L.t("Mapbox requires their logo on the map; pick the corner that suits your layout")) { prefs.put(PreferenceKeys.MAPBOX_LOGO, it) }
    }
    SGroup(L.t("Sizes")) {
        val screenConfig = androidx.compose.ui.platform.LocalConfiguration.current
        val autoPercent = recommendedMainUiScale(screenConfig.screenWidthDp, screenConfig.screenHeightDp)
        val autoScale = prefs.b(PreferenceKeys.UI_AUTO_SCALE, prefs.s(PreferenceKeys.UI_SCALE, "").isBlank())
        SItem(
            L.t("Automatically scale UI"),
            if (autoScale) L.t("Uses screen size and shape (currently {0}%)", autoPercent) else L.t("Manual text and button size is enabled")
        ) {
            Switch(checked = autoScale, onCheckedChange = { enabled ->
                if (!enabled) prefs.put(PreferenceKeys.UI_SCALE, 100)
                prefs.put(PreferenceKeys.UI_AUTO_SCALE, enabled)
            })
        }
        SSlider(
            L.t("Text and button size"),
            (if (autoScale) autoPercent else prefs.i(PreferenceKeys.UI_SCALE, 100)).toFloat(),
            60f..140f, "%", sub = if (autoScale) L.t("Move the slider to switch to a manual size") else L.t("Adjust manually, or turn automatic scaling back on"), steps = 15, reset = 100f
        ) {
            prefs.put(PreferenceKeys.UI_AUTO_SCALE, false)
            prefs.put(PreferenceKeys.UI_SCALE, it)
        }
        var mainAdvanced by rememberSaveable { mutableStateOf(false) }
        SToggle(prefs, L.t("Full turn card when the turn is far off"), PreferenceKeys.TURN_FULL_FAR, false, L.t("Off: one slim line while the turn is still far off, so more map shows"))
        SItem(if (mainAdvanced) L.t("Advanced display sizes") else L.t("Advanced display sizes"), L.t("Adjust individual elements without changing the overall scale")) {
            SButton(if (mainAdvanced) L.t("Hide") else L.t("Show")) { mainAdvanced = !mainAdvanced }
        }
        if (mainAdvanced) {
            SSlider(L.t("Card size"), prefs.i(PreferenceKeys.MAIN_CARD_SIZE, 100).toFloat(), 70f..150f, "%", sub = L.t("Turn, trip and route cards"), steps = 15, reset = 100f) { prefs.put(PreferenceKeys.MAIN_CARD_SIZE, it) }
            SSlider(L.t("Turn arrow size"), prefs.i(PreferenceKeys.TURN_ARROW, 100).toFloat(), 80f..200f, "%", sub = L.t("The arrow on the turn card, on its own"), steps = 11, reset = 100f) { prefs.put(PreferenceKeys.TURN_ARROW, it) }
            SSlider(L.t("Turn card width"), prefs.i(PreferenceKeys.TURN_WIDTH, 100).toFloat(), 60f..130f, "%", sub = L.t("How far the turn card reaches across the map"), steps = 13, reset = 100f) { prefs.put(PreferenceKeys.TURN_WIDTH, it) }
            SSlider(L.t("Turn card height"), prefs.i(PreferenceKeys.TURN_HEIGHT, 100).toFloat(), 70f..130f, "%", sub = L.t("The room above and below the writing"), steps = 11, reset = 100f) { prefs.put(PreferenceKeys.TURN_HEIGHT, it) }
            SSlider(L.t("Button size"), prefs.i(PreferenceKeys.MAIN_BUTTON_SIZE, buttonSizeDefault(LocalContext.current)).toFloat(), 70f..150f, "%", sub = L.t("On-screen controls"), steps = 15, reset = buttonSizeDefault(LocalContext.current).toFloat()) { prefs.put(PreferenceKeys.MAIN_BUTTON_SIZE, it) }
            SSlider(L.t("Text size"), prefs.i(PreferenceKeys.MAIN_TEXT_SIZE, 100).toFloat(), 70f..150f, "%", sub = L.t("Independent text scaling"), steps = 15, reset = 100f) { prefs.put(PreferenceKeys.MAIN_TEXT_SIZE, it) }
            SSlider(L.t("Road name size"), prefs.i(PreferenceKeys.ROAD_NAME_SIZE, 100).toFloat(), 70f..200f, "%", sub = L.t("The name of the road you're on, under your arrow"), steps = 12, reset = 100f) { prefs.put(PreferenceKeys.ROAD_NAME_SIZE, it) }
        }

    }
    SGroup(L.t("Speed display")) {
        SToggle(prefs, L.t("Show speed limits"), PreferenceKeys.SHOW_LIMITS, true, L.t("Off hides the speed limit sign, the warnings for going over it and the limit signs on the map"))
        if (prefs.b(PreferenceKeys.SHOW_LIMITS, true)) {
            // (not Mapbox in the Play edition: its lookups there would run on the app's shared Mapbox token on every drive)
            val sharedMb = com.headunit.launcher.Plus.offered
            val limSrc = prefs.s(PreferenceKeys.LIMIT_SOURCE, "auto").let { if (sharedMb && it == "mapbox") "auto" else it }
            val noKey = (limSrc == "tomtom" && !engine.hasKey) || (limSrc == "mapbox" && !engine.hasMapbox)
            val limOpts = listOf("auto" to L.t("Auto")) + (if (sharedMb) emptyList() else listOf("mapbox" to L.t("Mapbox"))) + listOf("tomtom" to L.t("TomTom"))
            SChoice(L.t("Speed limit source"), limOpts, limSrc,
                sub = if (noKey) L.t("Needs a key in Settings › Keys & accounts. Until then, {0} is used", L.t("Auto"))
                    else L.t("{0} uses your route's limits, otherwise TomTom when you have a key, then Mapbox, then OpenStreetMap. Pick one to use it with or without a route; where it has no limit for the road, OpenStreetMap fills in", L.t("Auto"))) {
                prefs.put(PreferenceKeys.LIMIT_SOURCE, it)
            }
        }
        SToggle(prefs, L.t("Your speed next to the limit"), "mapspeed", true)
        SToggle(prefs, L.t("Speedometer ring"), "speedring", true, L.t("Fills towards the limit, turning amber then red"))
        SToggle(prefs, L.t("Big speed limit sign"), PreferenceKeys.SPEED_SWAP, false, L.t("Swaps them round: the limit sign big, your speed small beside it"))
        SSlider(L.t("Speed limit and speedometer size"), prefs.i(PreferenceKeys.SPEED_SIZE, 100).toFloat(), 50f..200f, "%", sub = L.t("On this screen (Android Auto has its own size, under Android Auto)"), steps = 29, reset = 100f) { prefs.put(PreferenceKeys.SPEED_SIZE, it) }
        SPictureChoice(L.t("Speed position"), L.t("On the side away from the cards, so it never covers them. Move it up if your hand covers it"),
            listOf("bottom" to L.t("Bottom"), "middle" to L.t("Middle"), "top" to L.t("Top")), prefs.s(PreferenceKeys.SPEED_POS, "bottom"), { id, c -> speedPicture(id, c) },
        ) { prefs.put(PreferenceKeys.SPEED_POS, it) }
    }
    SGroup(L.t("Card positions"), L.t("Where the turn card, trip card and speedometer sit on a wide screen (portrait screens keep the cards across the top and bottom)")) {
        SChoice(L.t("Turn card"), listOf("auto" to L.t("By steering wheel"), "left" to L.t("Top left"), "right" to L.t("Top right")), prefs.s(PreferenceKeys.CARDS_SIDE, "auto")) { prefs.put(PreferenceKeys.CARDS_SIDE, it) }
        SChoice(L.t("Trip card"), listOf("auto" to L.t("Under the turn card"), "left" to L.t("Bottom left"), "centre" to L.t("Bottom centre"), "right" to L.t("Bottom right")), prefs.s(PreferenceKeys.TRIP_POS, "auto")) { prefs.put(PreferenceKeys.TRIP_POS, it) }
        SChoice(L.t("Speedometer"), listOf("auto" to L.t("Away from the cards"), "left" to L.t("Bottom left"), "right" to L.t("Bottom right")), prefs.s(PreferenceKeys.SPEED_SIDE, "auto")) { prefs.put(PreferenceKeys.SPEED_SIDE, it) }
    }
}

// ------------------------------------------------------------------ While driving

/** What the screen does while you drive (it used to be a group at the end of Screen & sizes, which had grown very long). */
@Composable
private fun WhileDrivingSection(prefs: Prefs) {
    SGroup(L.t("While driving")) {
        // (under your arrow, a steady pill at the bottom, or none: the switch below only ever covered the bottom one, marcpapi-dotcom #582)
        val nameAt = prefs.s(PreferenceKeys.ROAD_NAME_AT, "arrow")
        SChoice(L.t("Where the road name goes"), listOf("arrow" to L.t("Under the arrow"), "bottom" to L.t("At the bottom"), "off" to L.t("Off")), nameAt,
            if (nameAt == "bottom") L.t("A steady pill at the bottom of the screen") else null) { prefs.put(PreferenceKeys.ROAD_NAME_AT, it) }
        if (nameAt == "arrow") SToggle(prefs, L.t("Road name when driving without a route"), "cruise", true)
        if (nameAt != "off") SToggle(prefs, L.t("Town or district after the road name"), PreferenceKeys.ROAD_AREA, false, L.t("Shows where the street is, for streets that run through more than one town. Looked up online with your Mapbox key, about every 250 m"))
        if (nameAt != "off" && (nameAt == "bottom" || prefs.b("cruise", true))) SToggle(prefs, L.t("Heading next to the road name"), PreferenceKeys.CRUISE_HEADING, true, L.t("\"Heading E\" after the road. Off shows just the road"))
        SToggle(prefs, L.t("Dim the map in tunnels"), "tunneldim", true)
        SToggle(prefs, L.t("Fewer buttons while driving"), "drivesimple", true)
        if (android.os.Build.VERSION.SDK_INT >= 26) SToggle(prefs, L.t("Picture in picture"), PreferenceKeys.PIP, true, L.t("On a phone, on a route: going to the home screen or another app keeps the map, the next turn and the time left in a small window"))
        SToggle(prefs, L.t("Clock on the map"), PreferenceKeys.CLOCK_MAP, false, L.t("The time, with the speedometer. Handy when the head unit's status bar is covered"))
        SToggle(prefs, L.t("Lock typing while driving"), "drivelock", false, L.t("Voice search still works"))
        SToggle(prefs, L.t("Media controls"), PreferenceKeys.MEDIA_BAR, false, L.t("Back, play / pause and next at the bottom of the screen while music or radio plays on this device, from any app"))
        if (prefs.b(PreferenceKeys.MEDIA_BAR, false) && com.headunit.launcher.MediaNow.songInfoPossible) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            // (checked again every couple of seconds while this shows, so it changes when you come back from Android's page)
            var granted by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.headunit.launcher.MediaNow.accessGranted(ctx)) }
            androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); granted = com.headunit.launcher.MediaNow.accessGranted(ctx) } }
            SItem(L.t("Song and artwork"), L.t("Shows what's playing. Needs notification access, the same as home screen apps use for their media controls"),
                onClick = { com.headunit.launcher.MediaNow.openAccessSettings(ctx) }) {
                if (granted) Text(L.t("Allowed"), color = LocalVw.current.sub, fontSize = 14.sp) else SButton(L.t("Allow")) { com.headunit.launcher.MediaNow.openAccessSettings(ctx) }
            }
        }
    }
}

// ------------------------------------------------------------------ Android Auto

@Composable
private fun AndroidAutoSection(prefs: Prefs) {
    val ctx = LocalContext.current
    // Android Auto only lists apps that weren't installed from Play when its own "Unknown sources" is on, and some phones hide them
    // anyway: the steps that get it showing, with shortcuts
    val gh = "com.google.android.projection.gearhead"
    val ghUri = android.net.Uri.parse("package:$gh")
    val hasAa = remember { try { ctx.packageManager.getPackageInfo(gh, 0); true } catch (e: Exception) { false } }
    val source = remember {
        try {
            val inst = if (android.os.Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
                else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
            when (inst) {
                "com.android.vending" -> L.t("Google Play (Android Auto lists it without any extra steps)")
                null -> L.t("Unknown (installed from a file): needs Unknown sources in Android Auto")
                ctx.packageName -> L.t("Horizon Nav's own updater: needs Unknown sources in Android Auto")
                else -> L.t("{0}: needs Unknown sources in Android Auto", inst)
            }
        } catch (e: Exception) { L.t("Unknown") }
    }
    SGroup(L.t("Setting it up"), footer = if (BuildConfig.STORE == "play") null else L.t("If Horizon Nav doesn't appear in Android Auto: 1. Open Android Auto's settings, tap the version number at the bottom about 10 times, then in the top-right menu open Developer settings and turn on Unknown sources. 2. Back in Android Auto's settings, open Customise launcher and make sure Horizon Nav is ticked. 3. Force stop Android Auto (App info below), unplug and plug back in. If it still doesn't show, your phone's Android Auto only lists apps installed by the Play Store: install the APK through an installer that sets Play as the source (for example \"adb install -i com.android.vending\", or an app like AAAD or Install with Options).")) {
        SItem(L.t("Installed by"), source)
        SItem(L.t("Android Auto settings"), if (hasAa) null else L.t("Android Auto isn't installed on this phone")) {
            if (hasAa) SButton(L.t("Open")) {
                val i = ctx.packageManager.getLaunchIntentForPackage(gh)
                try {
                    if (i != null) ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) else openSystemSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ghUri)
                } catch (e: Exception) { openSystemSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ghUri) }
            }
        }
        if (hasAa) SItem(L.t("Android Auto app info"), L.t("To force stop it after changing its settings")) {
            SButton(L.t("App info")) { openSystemSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ghUri) }
        }
        // the most asked question: Android Auto only lists apps from Google Play unless told otherwise
        if (hasAa && BuildConfig.STORE != "play") SItem(L.t("Not showing in Android Auto?"), L.t("1. In Android Auto's settings, tap Version repeatedly to unlock Developer settings, then turn on Unknown sources. ") +
            L.t("2. Force stop Android Auto (App info above) and reconnect. 3. If it still isn't listed, install Horizon Nav with the free AAEnabler app, which most people need. ") +
            L.t("Voice requests through Android Auto's own microphone may not reach apps from outside Google Play: use the app's search button instead.")) {
            SButton(L.t("AAEnabler")) {
                try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/malebuffy/AAEnabler")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (e: Exception) { android.widget.Toast.makeText(ctx, L.t("No browser on this device: search for AAEnabler on GitHub"), android.widget.Toast.LENGTH_LONG).show() }
            }
        }
    }
    CarTripButtonsGroup(prefs)
    SGroup {
        SChoice(L.t("Cool running"), listOf("off" to L.t("Off"), "auto" to L.t("Automatic"), "always" to L.t("Always")), prefs.s(PreferenceKeys.CAR_COOL, "off"),
            L.t("For phones that get hot: 30 frames a second, a flatter map, no rain or lamp effects. Automatic turns it on when the phone reports it's getting hot")) { prefs.put(PreferenceKeys.CAR_COOL, it) }
        // (not in the Google Play edition: its car screen never has them, Google's review)
        if (com.headunit.launcher.BuildConfig.STORE != "play") SToggle(prefs, L.t("Search bar and places on the map"), PreferenceKeys.CAR_MAPUI, true, L.t("Off for a car with a rotary knob: the full map, with Search, Home and Work under Places (★)"))
            if (com.headunit.launcher.BuildConfig.STORE != "play" && prefs.b(PreferenceKeys.CAR_MAPUI, true)) SChoice(L.t("Hide them after"), listOf("30" to L.t("30 s"), "60" to L.t("1 min"), "120" to L.t("2 min"), "300" to L.t("5 min"), "0" to L.t("Never")),
            prefs.s(PreferenceKeys.CAR_MAPUI_HIDE, "0"), L.t("Comes back when you touch the screen")) { prefs.put(PreferenceKeys.CAR_MAPUI_HIDE, it) }
        SToggle(prefs, L.t("Sound button on the map"), PreferenceKeys.CAR_SOUND_BTN, true, L.t("Sound on / Alerts only / Muted, when not navigating. Off leaves more room for Recent places; the same choice is in the car's Settings"))
    }
    // Voice search from the car screen's microphone button listens through the app, which needs the microphone allowed. Android
    // only lets an app ask from its own screen (asking from the car screen is refused on newer Android), so it's asked here
    run {
        var micOk by remember { mutableStateOf(ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
        val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> micOk = granted }
        SGroup(L.t("Location")) {
            SToggle(prefs, L.t("Use the car's GPS"), PreferenceKeys.CAR_GPS, true, L.t("Off uses only the phone's GPS for your position and direction. Try off if the arrow turns sideways or lags behind"))
        }
        SGroup(L.t("Phone battery")) {
            SToggle(prefs, L.t("Phone battery on the car screen"), PreferenceKeys.CAR_PHONE_BATTERY, false, L.t("The phone's battery level beside the speedometer"))
        }
        SGroup(L.t("Voice search on the car screen"), footer = L.t("With the microphone allowed, the microphone button on the car screen listens straight away. Without it, the button opens Android Auto's search screen, which has a microphone of its own.")) {
            SItem(L.t("Microphone"), if (micOk) L.t("Allowed") else L.t("Not allowed")) {
                if (!micOk) SButton(L.t("Allow"), primary = true) { askMic.launch(android.Manifest.permission.RECORD_AUDIO) }
            }
        }
    }
    // The car's own speed, battery level and position, read through Android Auto (Car App API 3): runtime permissions, asked
    // here for the same reason as the microphone
    run {
        val carPerms = arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, com.headunit.launcher.CarData.CAR_SPEED, com.headunit.launcher.CarData.CAR_FUEL)
        fun carOk() = carPerms.all { ctx.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        var ok by remember { mutableStateOf(carOk()) }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ok = carOk() }
        SGroup(L.t("Car data"), footer = L.t("Lets Android Auto pass on the car's speed, battery level and position. Without it the app uses GPS and the battery % you set.")) {
            SItem(L.t("Speed, battery and position"), if (ok) L.t("Allowed") else L.t("Not allowed")) {
                if (!ok) SButton(L.t("Allow"), primary = true) { ask.launch(carPerms.filter { ctx.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
                    // Android 12+ ignores a request for fine location without coarse location in the same request
                    .let { if (android.Manifest.permission.ACCESS_FINE_LOCATION in it) it + android.Manifest.permission.ACCESS_COARSE_LOCATION else it }.toTypedArray()) }
            }
        }
    }
    SGroup(L.t("Card positions on the car screen"), L.t("The turn card stays top left on Android Auto, where its own buttons leave room")) {
        SChoice(L.t("Trip card"), listOf("auto" to L.t("Under the turn card"), "centre" to L.t("Bottom centre"), "right" to L.t("Bottom right")), prefs.s(PreferenceKeys.CAR_TRIP_POS, "auto")) { prefs.put(PreferenceKeys.CAR_TRIP_POS, it) }
        // (Android Auto's split screen, the map in a tile beside another app: a bar along the bottom, or a narrow column, GitHub)
        SChoice(L.t("Trip card in split screen"), listOf("bar" to L.t("Bar along the bottom"), "column" to L.t("Column on the left")), prefs.s(PreferenceKeys.CAR_SPLIT_TRIP, "bar")) { prefs.put(PreferenceKeys.CAR_SPLIT_TRIP, it) }
        // (one choice for where the speedometer goes: it used to be two, "Speedometer" here for the bottom corner and "Speed
        // position on the car screen" further down, and the first did nothing unless the second was on Bottom)
        SChoice(L.t("Speedometer"), listOf("bl" to L.t("Bottom left"), "br" to L.t("Bottom right"), "middle" to L.t("Under the turn card"), "top" to L.t("Top right")), prefs.carSpeedSpot(),
            L.t("Top right is in the corner itself, and makes way while Android Auto's buttons are showing there"), wrap = true) { prefs.setCarSpeedSpot(it) }
        SChoice(L.t("Speedometer style on the car screen"), listOf("app" to L.t("Same as the app"), "compact" to L.t("Compact")), prefs.s(PreferenceKeys.CAR_SPEED_STYLE, "app"),
            L.t("Compact is a small dark pill with the limit and your speed side by side")) { prefs.put(PreferenceKeys.CAR_SPEED_STYLE, it) }
    }
    SGroup(L.t("Sizes on the car screen")) {
        // quick choices for the Overall size below (it shows none of them highlighted when set to something in between)
        SChoice(L.t("Car screen size"), listOf("80" to L.t("Compact"), "100" to L.t("Standard"), "135" to L.t("Large"), "175" to L.t("Extra large")), prefs.i(PreferenceKeys.CARSCALE, 100).toString(),
            L.t("Quick choices for the overall size; the slider below sets any size")) { prefs.put(PreferenceKeys.CARSCALE, it.toInt()) }
        SSlider(L.t("Overall size on the car screen"), prefs.i(PreferenceKeys.CARSCALE, 100).toFloat(), 40f..300f, "%", sub = L.t("Base scale for the whole overlay") + (prefs.i(PreferenceKeys.CARSCALE_MAX, 0).takeIf { it in 100..299 }?.let { " · " + L.t("Up to {0}% fits this car's screen", it) } ?: ""), steps = 25, reset = 100f) { prefs.put(PreferenceKeys.CARSCALE, it) }
        SSlider(L.t("Speedometer and speed-limit sign size"), prefs.i(PreferenceKeys.CAR_SPEED_SIZE, 100).toFloat(), 40f..180f, "%", sub = L.t("Automatically shrinks further if the available screen area is too small"), reset = 100f) { prefs.put(PreferenceKeys.CAR_SPEED_SIZE, it) }
        SSlider(L.t("Speed-limit sign size"), prefs.i(PreferenceKeys.CAR_LIMIT_SIZE, 100).toFloat(), 80f..170f, "%", sub = L.t("The limit sign next to the speedometer, the upcoming limit and the limit pop-up"), reset = 100f) { prefs.put(PreferenceKeys.CAR_LIMIT_SIZE, it) }
        var carAdvanced by rememberSaveable { mutableStateOf(false) }
        SItem(L.t("Advanced car-screen sizes"), L.t("Fine-tune individual elements independently")) {
            // (in the app's colour with the number it opens: plain grey it looked like a label and was missed, by email)
            SButton(if (carAdvanced) L.t("Hide") else L.t("Show {0} more", 8), primary = !carAdvanced, icon = androidx.compose.material.icons.Icons.Rounded.Tune) { carAdvanced = !carAdvanced }
        }
        if (carAdvanced) {
            SSlider(L.t("Card size"), prefs.i(PreferenceKeys.CAR_CARD_SIZE, 100).toFloat(), 70f..150f, "%", sub = L.t("Turn, trip and route cards"), steps = 16, reset = 100f) { prefs.put(PreferenceKeys.CAR_CARD_SIZE, it) }
            SSlider(L.t("Turn arrow size"), prefs.i(PreferenceKeys.CAR_TURN_ARROW, 100).toFloat(), 80f..200f, "%", sub = L.t("The arrow on the turn card, on its own"), steps = 11, reset = 100f) { prefs.put(PreferenceKeys.CAR_TURN_ARROW, it); pinTurnCard(prefs) }
            SSlider(L.t("Turn card width"), prefs.i(PreferenceKeys.CAR_TURN_WIDTH, 100).toFloat(), 60f..130f, "%", sub = L.t("How far the turn card reaches across the map"), steps = 13, reset = 100f) { prefs.put(PreferenceKeys.CAR_TURN_WIDTH, it); pinTurnCard(prefs) }
            SSlider(L.t("Turn card height"), prefs.i(PreferenceKeys.CAR_TURN_HEIGHT, 100).toFloat(), 70f..130f, "%", sub = L.t("The room above and below the writing"), steps = 11, reset = 100f) { prefs.put(PreferenceKeys.CAR_TURN_HEIGHT, it); pinTurnCard(prefs) }
            Text(L.t("Once you've set the turn card's own sizes, Overall size no longer changes it. Put them back to 100% to have it follow Overall size again"),
                color = LocalVw.current.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
            SSlider(L.t("Button size"), prefs.i(PreferenceKeys.CAR_BUTTON_SIZE, 100).toFloat(), 70f..150f, "%", sub = L.t("Round controls and tappable buttons"), steps = 16, reset = 100f) { prefs.put(PreferenceKeys.CAR_BUTTON_SIZE, it) }
            SSlider(L.t("Bar height"), prefs.i(PreferenceKeys.CAR_BAR_HEIGHT, 100).toFloat(), 70f..100f, "%", sub = L.t("The search bar at the top, slimmer to leave more map"), steps = 5, reset = 100f) { prefs.put(PreferenceKeys.CAR_BAR_HEIGHT, it) }
            SSlider(L.t("Text size"), prefs.i(PreferenceKeys.CAR_TEXT_SIZE, 100).toFloat(), 70f..200f, "%", sub = L.t("Independent of card and button sizing"), steps = 25, reset = 100f) { prefs.put(PreferenceKeys.CAR_TEXT_SIZE, it) }
            SSlider(L.t("Road name size"), prefs.i(PreferenceKeys.CAR_ROAD_NAME_SIZE, 100).toFloat(), 70f..200f, "%", sub = L.t("The name of the road you're on, under your arrow"), steps = 12, reset = 100f) { prefs.put(PreferenceKeys.CAR_ROAD_NAME_SIZE, it) }
        }
    }
}

// ------------------------------------------------------------------ Driver's display

/**
 * The instrument cluster map (Active Info Display and the like), grouped the same way as the car screen's
 * Settings and on the same preferences: set them here on the phone before connecting. Map style, 3D,
 * zoom, tilt, positions and sizes all apply straight away on the driver's display.
 */
/** Arrow buttons that nudge something on the driver's display 4 px a tap, with where it sits now
 *  (x/y in pixels from its place) and a reset back to the place itself. */
@Composable
private fun SNudgeArrows(title: String, x: Int, y: Int, move: (Int, Int) -> Unit, reset: () -> Unit) {
    val c = LocalVw.current
    fun signed(v: Int) = (if (v > 0) "+" else "") + "$v"
    SItemStacked(title, L.t("Each tap moves it 4 px") + " · x " + signed(x) + " · y " + signed(y)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((glyph, dx, dy) in listOf(Triple("◀", -4, 0), Triple("▲", 0, -4), Triple("▼", 0, 4), Triple("▶", 4, 0))) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.tile)
                    .clickable { move(dx, dy) }, contentAlignment = Alignment.Center) {
                    Text(glyph, color = c.text, fontSize = 18.sp)
                }
            }
            Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.tile)
                .clickable { reset() }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(L.t("Reset"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** Which Advanced disclosure of the Panel destination a setting lives in, by its English
 *  title, so a jump from the settings search opens it instead of a page where it is hidden.
 *  Four disclosures, the old four tabs: Map (Classic/Immersive), Arrow (Arrow HUD),
 *  Card and route (Classic/Immersive) and Alerts (every style). The essential settings
 *  (show on the panel, style, HUD colour, text and window size, arrival, alerts) are
 *  always on show, so they need no disclosure. The old "Arrow HUD ..." titles are kept
 *  alongside the new short ones, so a jump naming either lands on the Arrow disclosure. */
private fun driverTabFor(title: String): String? = when (title) {
    "Immersive HUD zoom", "Immersive HUD tilt", "Immersive HUD transparency",
    "Street lamps in Immersive HUD",
    "Colours", "Font", "Map source", "Map detail", "3D detail", "Buildings", "Trees",
    "Street lamps", "Map details", "Zoom", "Tilt",
    "Places in Immersive HUD",
    "Show places", "Fuel stations", "Fast food", "Bakeries",
    "Convenience stores", "Shopping centres", "Pharmacies", "Brand logos",
    "Sun in its real place", "Flatten the map to 2D at turns", "Tilt with speed",
    "Circle the car when stopped", "Traffic overview when stopped",
    "Car left/right", "Car up/down", "Car and arrow size",
    "Far away · zoom 13 or less", "Far · zoom 14", "Medium · zoom 15",
    "Close · zoom 16", "Very close · zoom 17 or more",
    "Navigation arrow size",
    "Custom dimensions", "Map width", "Map height" -> "map"
    "Arrow width", "Arrow height", "Arrow position", "Arrow tilt",
    "Distance width", "Distance height", "Distance position",
    "Trip place", "Trip position", "Trip width", "Trip height",
    "Address position", "Address width", "Address height",
    "Arrow HUD arrow size", "Arrow HUD arrow width", "Arrow HUD arrow height",
    "Arrow HUD arrow position", "Arrow HUD arrow tilt",
    "Arrow HUD distance size", "Arrow HUD distance width", "Arrow HUD distance height",
    "Arrow HUD distance position",
    "Arrow HUD trip place", "Arrow HUD trip position",
    "Arrow HUD trip width", "Arrow HUD trip height",
    "Arrow HUD address position", "Arrow HUD address width",
    "Arrow HUD address height" -> "arrow"
    "Card place", "Card size", "Card width", "Card height",
    "Card position", "Card transparency",
    "Split card", "Manoeuvre block", "Arrival block",
    "Arrival position", "Arrival width", "Arrival height",
    "Route view", "Timeline place", "Timeline position", "Timeline transparency",
    "Timeline width", "Timeline height",
    "Mini map place", "Mini map position", "Mini map transparency",
    "Mini map width", "Mini map height",
    "Destination address on arrival", "Text size" -> "cardroute"
    "Show alerts", "Alert position", "Alert colour by kind", "Alert colour",
    "Alert width", "Alert height",
    "How alerts go away", "Alert time", "Show from", "Several alerts",
    "Speed limit sign", "Speed limit sign position",
    "Speed limit sign width", "Speed limit sign height" -> "alerts"
    else -> null
}

/** A size stepper in pixels, not percent: [basePx] is the element's size on
 *  the glass at the old 100% in the reference window (1010x376), so a saved
 *  percent reads as exactly the pixels it always drew - nothing jumps -
 *  and stepping it writes the percent those pixels mean. The stored
 *  value stays the percent every drawing path already reads. */
@Composable
private fun DriverPxStepper(title: String, pct: Int, basePx: Int,
                           minPct: Int = 10, maxPct: Int = 200,
                           sub: String = "", resetPct: Int = 100,
                           save: (Int) -> Unit) {
    val lo = basePx * minPct / 100f
    val hi = basePx * maxPct / 100f
    // 4 px a step, centred: the element grows 2 px to each side
    val stepPx = 4f
    SStepper(L.t(title), basePx * pct / 100f, lo..hi, " px",
        sub = sub, step = stepPx,
        reset = basePx * resetPct / 100f) {
        save((it * 100f / basePx).roundToInt().coerceIn(minPct, maxPct))
    }
}

/** One element's width and height steppers in pixels, apart from each other:
 *  width stretches it sideways, height stretches the whole element up and
 *  down. The element still wraps its content at any setting - nothing
 *  stretched empty, nothing cut off. The base sizes are each element's
 *  drawn size at 100% in the 1010x376 reference window. */
@Composable
private fun DriverWH(prefs: Prefs, titleW: String, titleH: String,
                     wKey: String, hKey: String, wh: Pair<Int, Int>) {
    val (baseW, baseH) = when {
        titleW.startsWith("Arrow") -> 262 to 262
        titleW.startsWith("Distance") -> 200 to 100
        titleW.startsWith("Trip") -> 380 to 64
        titleW.startsWith("Arrival") -> 320 to 48
        titleW.startsWith("Address") -> 440 to 54
        titleW.startsWith("Card") -> 440 to 132
        titleW.startsWith("Timeline") -> 808 to 44
        titleW.startsWith("Mini map") -> 132 to 132
        titleW.startsWith("Alert") -> 380 to 92
        else -> 56 to 56
    }
    DriverPxStepper(titleW, wh.first, baseW,
        sub = L.t("Scales it sideways; it still wraps its content")) {
        prefs.put(wKey, it) }
    DriverPxStepper(titleH, wh.second, baseH,
        sub = L.t("Scales it up and down; it still wraps its content")) {
        prefs.put(hKey, it) }
}

/** The alert time stepper: Automatic (each kind's own time, as it has always
 *  been) until − or + is touched, which starts from 8 s and steps a second at a
 *  time between 3 and 60; the Automatic button puts it back. Only shown while
 *  alerts go away by time, so it is never a dead control. */
@Composable
private fun AlertTimeStepper(prefs: Prefs) {
    val c = LocalVw.current
    val cur = prefs.i(PreferenceKeys.ALERT_TIME_SEC, 0)
    val shown = if (cur <= 0) L.t("Automatic") else "$cur s"
    fun step(d: Int) {
        val next = if (cur <= 0) 8 + d else (cur.coerceIn(3, 60) + d).coerceIn(3, 60)
        prefs.put(PreferenceKeys.ALERT_TIME_SEC, next)
    }
    SItemStacked(L.t("Alert time"),
        L.t("Automatic is each kind's own time; − and + start from 8 s")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.tile)
                .clickable { step(-1) }, contentAlignment = Alignment.Center) {
                Text("−", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.width(110.dp), contentAlignment = Alignment.Center) {
                Text(shown, color = c.text, fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.tile)
                .clickable { step(1) }, contentAlignment = Alignment.Center) {
                Text("+", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            if (cur > 0) Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp))
                .background(c.tile)
                .clickable { prefs.put(PreferenceKeys.ALERT_TIME_SEC, 0) }
                .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(L.t("Automatic"), color = c.text, fontSize = 15.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/**
 * The vehicle itself, its own destination beside the panel: the model
 * (the imported GLB, the classic car model and the colour) and the
 * conjugated lighting groups on show, the fifteen individual lights
 * behind their disclosure and size, breathing, angle, position and the
 * car on the map behind Advanced. Everything lives on the same
 * preferences as before, so nothing the driver picked moves.
 */
@Composable
private fun VehicleSection(prefs: Prefs) {
    // a picked GLB waiting for the driver's word, shown full screen first;
    // nothing is saved until it is confirmed there
    var pending by remember { mutableStateOf<ImportedVehicle.Pending?>(null) }
    val sectionCtx = LocalContext.current
    // the blank lighting template (the fifteen fixed ids, no materials
    // yet), saved wherever the driver picks, to fill and import back
    val templateExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) Thread {
            val ok = try {
                sectionCtx.contentResolver.openOutputStream(uri)?.use {
                    it.write(VehicleLightingProfile.templateJson()
                        .toByteArray())
                } != null
            } catch (e: Throwable) { false }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(sectionCtx, L.t(
                    if (ok) "Lighting template saved"
                    else "Couldn't read that file"),
                    android.widget.Toast.LENGTH_LONG).show()
            }
        }.start()
    }
    val hasVehicle = ImportedVehicle.info(prefs) != null
    // fine adjustment behind disclosures: the lighting (conjugated
    // groups and the fifteen individual ids, with the template, behind
    // one level) and Advanced (size, breathing, angle, position and the
    // car on the map). A jump from the settings search opens the
    // disclosure holding that setting
    var lightingOpen by rememberSaveable { mutableStateOf(false) }
    var vehicleAdvancedOpen by rememberSaveable { mutableStateOf(false) }
    val vehicleHighlight = LocalSettingHighlight.current
    androidx.compose.runtime.LaunchedEffect(vehicleHighlight) {
        vehicleHighlight?.let { h ->
            when {
                h in setOf("Vehicle size", "Vehicle breathing size", "Vehicle view angle",
                    "Vehicle camera height", "Vehicle position", "Car left/right",
                    "Car up/down") -> vehicleAdvancedOpen = true
                h in setOf("Download lighting template", "Vehicle lighting profile",
                    "Vehicle lights breathing") ||
                    LightId.ALL.any { it.label == h } ||
                    LightGroup.entries.any { it.label == h } -> lightingOpen = true
            }
        }
    }
    pending?.let { picked ->
        VehicleImportConfirm(prefs, picked,
            onCancel = { pending = null },
            onConfirm = {
                val app = sectionCtx.applicationContext
                pending = null
                Thread {
                    val ok = ImportedVehicle.confirm(app, prefs, picked)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(app, L.t(
                            if (!ok) "Couldn't read that file"
                            else if (picked.heavy)
                                "Vehicle imported. It is a heavy model, so it may stutter on slower units"
                            else "Vehicle imported"),
                            android.widget.Toast.LENGTH_LONG).show()
                    }
                }.start()
            })
    }
    SGroup(L.t("Model"), footer = L.t("Your imported GLB, or the waiting message")) {
        // the vehicle itself: a GLB the driver imported, or none - then the
        // waiting message is the face (checked and detected on import, shown
        // full screen to confirm, its lighting profile its own)
        run {
            val vctx = LocalContext.current
            val imported = ImportedVehicle.info(prefs)
            fun toast(text: String) = android.widget.Toast.makeText(
                vctx, text, android.widget.Toast.LENGTH_LONG).show()
            val pickGlb = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()) { res ->
                val uri = res.data?.data
                    ?: return@rememberLauncherForActivityResult
                val app = vctx.applicationContext
                Thread {
                    // read and check only: the model is shown full screen
                    // and saved solely if the driver confirms it there
                    val picked = try { ImportedVehicle.readPicked(app, uri) }
                        catch (e: Throwable) {
                            ImportedVehicle.Picked(null, "unreadable") }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        when (picked.error) {
                            null -> pending = picked.pending
                            "too big" -> toast(L.t(
                                "That model is over 20 MB. Optimise it first (see the vehicle GLB guide) and try again"))
                            "not a glb" -> toast(L.t(
                                "That file isn't a sound GLB 2.0 vehicle model"))
                            else -> toast(L.t("Couldn't read that file"))
                        }
                    }
                }.start()
            }
            val pickProfile = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()) { res ->
                val uri = res.data?.data
                    ?: return@rememberLauncherForActivityResult
                val app = vctx.applicationContext
                Thread {
                    val why = try { ImportedVehicle.saveProfile(app, uri, prefs) }
                        catch (e: Throwable) { "unreadable" }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        when (why) {
                            null -> toast(L.t("Lighting profile imported"))
                            "converted" -> toast(L.t(
                                "Processor profile converted and imported"))
                            "bad index" -> toast(L.t(
                                "That profile names materials this model doesn't have"))
                            "no model" -> toast(L.t("Import the vehicle GLB first"))
                            "no mapping" -> toast(L.t(
                                "That processor profile has no mapped lights yet; fill in the lighting template and import it"))
                            "not a profile" -> toast(L.t(
                                "That file isn't a lighting profile in the app's or the processor's format"))
                            else -> toast(L.t("Couldn't read that file"))
                        }
                    }
                }.start()
            }
            fun choose(launcher: androidx.activity.result.ActivityResultLauncher<Intent>) {
                // (.glb and .json have no agreed type on Android, so any
                // file is offered and checked once picked, as the model
                // picker for the map already does)
                val tries = listOf(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                        .addCategory(Intent.CATEGORY_OPENABLE),
                    Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                        .addCategory(Intent.CATEGORY_OPENABLE),
                )
                var started = false
                for (i in tries) {
                    if (started) break
                    try { launcher.launch(i); started = true }
                    catch (e: Exception) { }
                }
                if (!started) toast(L.t(
                    "No app on this unit can pick a file (try installing a file manager)"))
            }
            SItem(L.t("Import vehicle GLB"),
                if (imported != null) imported.name + " · " +
                    String.format(java.util.Locale.UK, "%.1f MB",
                        imported.size / (1024.0 * 1024.0)) +
                    if (imported.heavy) " · " + L.t("heavy model") else ""
                else L.t("No vehicle imported yet")) {
                SButton(L.t(if (imported == null) "Import" else "Change")) {
                    choose(pickGlb)
                }
            }
            if (imported != null) {
                SItem(L.t("Import lighting profile"),
                    L.t("The vehicle_lighting_profile.json prepared with the model, in the app's or the processor's format")) {
                    SButton(L.t("Import")) { choose(pickProfile) }
                }
                SItem(L.t("Remove imported vehicle"),
                    L.t("The waiting message takes its place")) {
                    SButton(L.t("Remove")) {
                        ImportedVehicle.remove(vctx.applicationContext, prefs)
                    }
                }
            }
        }
        run {
            // the waiting video or GIF, one file for day and one for
            // night, swapping with the display's light; with only one
            // imported it shows in both lights. The driver's own file,
            // played in a loop while no route guides
            val mctx = LocalContext.current
            var pickNight by remember { mutableStateOf(true) }
            fun mtoast(text: String) = android.widget.Toast.makeText(
                mctx, text, android.widget.Toast.LENGTH_LONG).show()
            val pickMedia = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()) { res ->
                val uri = res.data?.data
                    ?: return@rememberLauncherForActivityResult
                val app = mctx.applicationContext
                val night = pickNight
                Thread {
                    val why = try { WaitingMedia.import(app, prefs, uri, night) }
                        catch (e: Throwable) { "unreadable" }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        when (why) {
                            null -> {
                                prefs.setClusterWaitingFace("media")
                                mtoast(L.t("Waiting video or GIF imported"))
                            }
                            "too big" -> mtoast(L.t(
                                "That video or GIF is over 50 MB. Trim or compress it first and try again"))
                            "not media" -> mtoast(L.t(
                                "That file isn't an MP4, WebM or GIF"))
                            else -> mtoast(L.t("Couldn't read that file"))
                        }
                    }
                }.start()
            }
            fun chooseMedia(night: Boolean) {
                pickNight = night
                val tries = listOf(
                    Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                            "video/mp4", "video/webm", "image/gif"))
                        .addCategory(Intent.CATEGORY_OPENABLE),
                    Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                        .addCategory(Intent.CATEGORY_OPENABLE),
                )
                var started = false
                for (i in tries) {
                    if (started) break
                    try { pickMedia.launch(i); started = true }
                    catch (e: Exception) { }
                }
                if (!started) mtoast(L.t(
                    "No app on this unit can pick a file (try installing a file manager)"))
            }
            for (night in listOf(false, true)) {
                val media = WaitingMedia.infoSlot(prefs, night)
                SItem(L.t(if (night) "Import night video or GIF"
                        else "Import day video or GIF"),
                    if (media != null) media.name + " · " +
                        String.format(java.util.Locale.UK, "%.1f MB",
                            media.size / (1024.0 * 1024.0))
                    else L.t(if (night)
                        "Shown by night while no route guides; without one, the day file shows"
                    else
                        "Shown by day while no route guides; without one, the night file shows")) {
                    SButton(L.t(if (media == null) "Import" else "Change")) {
                        chooseMedia(night)
                    }
                }
                if (media != null) SItem(L.t(if (night)
                        "Remove night video or GIF"
                    else "Remove day video or GIF"),
                    L.t("The waiting message takes its place")) {
                    SButton(L.t("Remove")) {
                        WaitingMedia.remove(mctx.applicationContext, prefs, night)
                    }
                }
            }
        }
        if (!hasVehicle) SItem(L.t("No vehicle imported yet"),
            L.t("Import your GLB and it breathes here while no route guides; until then the display shows the waiting message"))
        SChoice(L.t("Waiting screen"),
            listOf("phrase" to L.t("Phrase")) +
                (if (WaitingMedia.info(prefs) != null)
                    listOf("media" to L.t("Video or GIF")) else emptyList()) +
                (if (hasVehicle) listOf("vehicle" to L.t("Vehicle"))
                else emptyList()),
            prefs.clusterWaitingFace(hasVehicle,
                WaitingMedia.info(prefs) != null),
            L.t("What Arrow HUD shows while no route guides")) {
            prefs.setClusterWaitingFace(it) }
        SToggle(prefs, L.t("Car model"), PreferenceKeys.CLUSTER_CAR_MODEL, false,
            L.t("Show your car instead of the arrow"))
        if (prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) {
            SChoice(L.t("Car type"), listOf("saloon" to L.t("Saloon"), "hatch" to L.t("Hatchback"), "estate" to L.t("Estate"), "suv" to L.t("SUV"), "pickup" to L.t("Pickup"), "van" to L.t("Van"), "sports" to L.t("Sports"), "polo" to "Polo"),
                prefs.s(PreferenceKeys.CAR_MODEL, "saloon"),
                if (prefs.s(PreferenceKeys.CAR_MODEL, "saloon") == "polo")
                    L.t("Polo model by Ddiaz Design (CC BY-NC-SA)") else null,
                wrap = true) { prefs.put(PreferenceKeys.CAR_MODEL, it) }
        }
        SColours(L.t("Vehicle colour"), listOf(
            "#F4F5F7" to L.t("White"), "#B9BEC8" to L.t("Silver"), "#7A808C" to L.t("Grey"), "#3E434D" to L.t("Graphite"), "#2A2D34" to L.t("Black"), "#1E2A4A" to L.t("Navy"),
            "#2F6BDF" to L.t("Blue"), "#5FB3E8" to L.t("Sky blue"), "#1FA39A" to L.t("Teal"), "#2E8B57" to L.t("Green"), "#6E8B3D" to L.t("Olive"), "#F2C230" to L.t("Yellow"),
            "#F07C28" to L.t("Orange"), "#D7263D" to L.t("Red"), "#8E1B2E" to L.t("Burgundy"), "#7B4FC9" to L.t("Purple"), "#E86FA8" to L.t("Pink"), "#C9A27A" to L.t("Champagne"), "#6B4A35" to L.t("Brown"),
    ), prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7")) { prefs.put(PreferenceKeys.CAR_COLOUR, it) }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // the imported vehicle, read here so importing or removing it
    // recomposes the lighting rows onto that model (remember keyed by
    // it); the detected profile says which of the fifteen ids this
    // model actually has a material for
    val vehicleId = ImportedVehicle.modelId(prefs)
    val profileKey = PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE
    val detectedProfile = remember(vehicleId) {
        if (vehicleId == null) null else ImportedVehicle.bytes(ctx, prefs)
            ?.let { VehicleModelAnalyzer.analyze(it) }
            ?.let { info -> VehicleLightDetector.detect(vehicleId, info) }
    }
    if (hasVehicle) SDisclosure(L.t("Lighting"),
        L.t("The lights of the vehicle while it waits with no route"),
        open = lightingOpen, onToggle = { lightingOpen = !lightingOpen }) {
    SGroup {
        // the fifteen fixed ids, conjugated first (one row sets the
        // whole set) and then one row per id. An id this model has no
        // material for is left out rather than shown dead
        val modes = prefs.vehicleLightModes()
        val pcts = prefs.vehicleLightPcts()
        val savedForLights = prefs.s(profileKey, "")
        val profileInForce = VehicleLightingProfile.fromJson(savedForLights)
            ?.takeIf { it.model == vehicleId } ?: detectedProfile
        val available = LightId.ALL.filter {
            profileInForce?.materialsOf(it)?.isNotEmpty() == true }
        fun modeOptions(turn: Boolean) = if (turn) listOf(
            "auto" to L.t("Automatic"), "blink" to L.t("Blinking"),
            "on" to L.t("On"), "off" to L.t("Off"))
        else listOf(
            "auto" to L.t("Automatic"), "on" to L.t("On"),
            "off" to L.t("Off"), "breath" to L.t("Breathing"))
        if (available.isEmpty())
            SItem(L.t("Vehicle lighting detection"), L.t("not found"))
        for (group in LightGroup.entries) {
            val members = group.ids.filter { it in available }
            if (members.isEmpty()) continue
            val memberModes = members.map { modes[it.key] ?: "auto" }
            val common = memberModes.distinct().singleOrNull() ?: "mixed"
            SChoice(L.t(group.label),
                (if (common == "mixed")
                    listOf("mixed" to L.t("Mixed")) else emptyList()) +
                    modeOptions(members.all { it.isTurn }),
                common,
                L.t("Sets every light in the set at once")) {
                if (it != "mixed") prefs.putVehicleLightModes(
                    members.map { id -> id.key }, it) }
            if (memberModes.any { it != "off" })
                SStepper(L.t(group.label) + " · " + L.t("Intensity"),
                    (members.sumOf { pcts[it.key] ?: 100 } /
                        members.size).toFloat(),
                    0f..200f, "%", steps = 39, reset = 100f) {
                    prefs.putVehicleLightPcts(
                        members.map { id -> id.key }, it.toInt()) }
        }
        if (modes.values.any { it == "breath" })
            SToggle(prefs, L.t("Vehicle lights breathing"),
                PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, true,
                L.t("The lights in breathing mode rise and fall; off, they hold steady"))
    }
    SGroup {
        // the fifteen fixed ids, one row each; an id this model has no
        // material for is left out rather than shown dead. The template to
        // fill in and import back lives here with them
        val modes = prefs.vehicleLightModes()
        val pcts = prefs.vehicleLightPcts()
        val savedForLights = prefs.s(profileKey, "")
        val available = LightId.ALL.filter {
            (VehicleLightingProfile.fromJson(savedForLights)
                ?.takeIf { it.model == vehicleId } ?: detectedProfile)
                ?.materialsOf(it)?.isNotEmpty() == true }
        fun modeOptions(turn: Boolean) = if (turn) listOf(
            "auto" to L.t("Automatic"), "blink" to L.t("Blinking"),
            "on" to L.t("On"), "off" to L.t("Off"))
        else listOf(
            "auto" to L.t("Automatic"), "on" to L.t("On"),
            "off" to L.t("Off"), "breath" to L.t("Breathing"))
        for (id in available) {
            SChoice(L.t(id.label), modeOptions(id.isTurn),
                modes[id.key] ?: "auto",
                L.t("Automatic lights every light by night and only the DRL by day")) {
                prefs.putVehicleLightModes(listOf(id.key), it) }
            if ((modes[id.key] ?: "auto") != "off")
                SStepper(L.t(id.label) + " · " + L.t("Intensity"),
                    (pcts[id.key] ?: 100).toFloat(),
                    0f..200f, "%", steps = 39, reset = 100f) {
                    prefs.putVehicleLightPcts(listOf(id.key), it.toInt()) }
        }
        SItem(L.t("Download lighting template"),
            L.t("The fifteen fixed ids with no materials yet, to fill in and import back")) {
            SButton(L.t("Download template")) {
                try {
                    templateExporter.launch("vehicle_lighting_template.json")
                } catch (e: Exception) {
                    android.widget.Toast.makeText(sectionCtx, L.t(
                        "No app on this unit can pick a file (try installing a file manager)"),
                        android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        SItem(L.t("Vehicle lighting profile"),
            if (savedForLights.isBlank()) L.t("Automatic detection")
            else L.t("Saved manual mapping")) {
            SButton(L.t("Reset")) { prefs.put(profileKey, "") }
        }

    }
    }
    SDisclosure(L.t("Advanced"), open = vehicleAdvancedOpen,
        onToggle = { vehicleAdvancedOpen = !vehicleAdvancedOpen }) {
    SGroup(L.t("No route (Arrow HUD)"),
        footer = L.t("The vehicle breathing while no route guides") + " " +
            L.t("Position and size apply straight away.")) {
        DriverPxStepper("Vehicle size", prefs.clusterArrowPoloSize(), 1010,
            minPct = 50,
            sub = L.t("The vehicle breathing on the driver's display while no route guides")) {
            prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_SIZE, it) }
        DriverPxStepper("Vehicle breathing size", prefs.clusterArrowPoloBreath(), 20,
            minPct = 0,
            sub = L.t("How much the vehicle rises, falls and shines while it waits; 0 is still")) {
            prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_BREATH, it) }
        if (hasVehicle) SStepper(L.t("Vehicle view angle"), prefs.clusterArrowPoloAngle().toFloat(), 0f..350f, "°",
            sub = L.t("40° is the front three-quarter, 0° the side, 220° the rear three-quarter"),
            steps = 34, reset = 40f) { prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_ANGLE, it) }
        if (hasVehicle) SChoice(L.t("Vehicle camera height"),
            listOf("0" to L.t("Low"), "1" to L.t("Usual"), "2" to L.t("High")),
            prefs.clusterArrowPoloCam().toString(),
            L.t("How high the camera looks at the breathing vehicle")) {
            prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_CAM, it.toInt()) }
        SToggle(prefs, L.t("Light vehicle post-processing"),
            PreferenceKeys.VEHICLE_LIGHT_POST, false,
            L.t("Smaller bloom, medium HDR buffer and a scaled import confirmation; off keeps full quality"))
        SNudgeArrows(L.t("Vehicle position"),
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
    val carPitch = if ("hud" in prefs.clusterStylesInUse()) prefs.clusterHudPitch()
        else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
    val carMaxY = (((0.75 - (0.35 + ((carPitch - 40) / 35.0).coerceIn(0.0, 1.0) * 0.2)) / 0.04) - 2).toInt().coerceIn(0, 10)
    SGroup(L.t("On the map"),
        footer = L.t("The car or the arrow on the driver's display map") + " " +
            L.t("Position and size apply straight away.")) {
        // position in pixels of the reference window, 4 px a step; a
        // saved place on the old scale reads across in px, unchanged
        SStepper(L.t("Car left/right"), prefs.clusterCarXPx().toFloat(),
            -200f..200f, " px",
            sub = L.t("0 is centred; + moves right"), steps = 99, reset = 0f) {
            prefs.put(PreferenceKeys.CLUSTER_CAR_X_PX,
                it.coerceIn(-200, 200)) }
        SStepper(L.t("Car up/down"), prefs.clusterCarYPx().toFloat(),
            -80f..carMaxY * 8f, " px",
            sub = L.t("− moves up; + moves down"),
            steps = (carMaxY * 8 + 80) / 4 - 1,
            reset = -16f) {
            prefs.put(PreferenceKeys.CLUSTER_CAR_Y_PX,
                it.coerceIn(-80, carMaxY * 8)) }
    }
    }
}

/**
 * The import confirmation and the pinned preview must never render at the
 * same time: Filament allows one Engine in the process, and the preview
 * behind the confirmation already holds it whenever a vehicle is imported.
 * While the confirmation is open the preview's 3D view is not composed at
 * all, and [generation] moving on close makes the preview build a fresh
 * view (and Engine) instead of reviving the retired one.
 */
private object VehicleConfirmGate {
    var open by mutableStateOf(false)
    var generation by mutableIntStateOf(0)
}

/**
 * The picked GLB full screen, before anything is saved: the model itself
 * (drag to turn it, pinch to dolly), what the lighting detection found in
 * it, and Confirm/Cancel. Confirming is the only way the file is saved;
 * cancelling leaves the vehicle in force exactly as it was. A model the
 * engine cannot render says so here and cannot be confirmed.
 */
@Composable
private fun VehicleImportConfirm(prefs: Prefs, pending: ImportedVehicle.Pending,
                                 onCancel: () -> Unit, onConfirm: () -> Unit) {
    var failReason by remember(pending) { mutableStateOf<String?>(null) }
    var attempt by remember(pending) { mutableIntStateOf(0) }
    // a beat before the trial render, so the preview behind this dialog
    // has let its Engine go whole (detach and teardown included) before
    // the confirmation creates the process's next one
    var renderReady by remember(pending, attempt) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(pending, attempt) {
        kotlinx.coroutines.delay(150)
        renderReady = true
    }
    // hold the process's one Filament Engine for the confirmation alone:
    // the preview behind it stands down, and is rebuilt fresh on close
    androidx.compose.runtime.DisposableEffect(Unit) {
        VehicleConfirmGate.open = true
        onDispose {
            VehicleConfirmGate.open = false
            VehicleConfirmGate.generation++
        }
    }
    val colour = android.graphics.Color.parseColor(
        prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7"))
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onCancel,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (failReason == null && renderReady) key(attempt) {
                androidx.compose.ui.viewinterop.AndroidView(
                factory = { vctx ->
                    PoloFilamentView(vctx, pending.bytes, "pending").apply {
                        interactive = true
                        onFailed = { failReason = it }
                    }
                },
                update = { v ->
                    v.setState(
                        active = true, colour = colour, angleDeg = 40,
                        camHeight = 1, sizePct = 100, px = 0, py = 0,
                        breathPct = 100,
                        lightModes = LightId.ALL.associateWith { "auto" },
                        lightPcts = LightId.ALL.associateWith { 100 },
                        lightsBreathing = true,
                        lightProfileJson = pending.detection.toJson(),
                        night = true,
                    )
                },
                modifier = Modifier.fillMaxSize(),
                )
            }
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text(pending.name, color = Color.White, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(String.format(java.util.Locale.UK, "%.1f MB",
                        pending.size / (1024.0 * 1024.0)) +
                    if (pending.heavy) " · " + L.t("heavy model") else "",
                    color = Color(0xFFB9BEC8), fontSize = 14.sp)
                val found = pending.detection.assignments
                    .filter { it.id != LightId.PAINT }
                    .joinToString(" · ") {
                        it.id.key + ": " + it.confidence.name.lowercase() }
                Text(L.t("Vehicle lighting detection") + " — " +
                    if (found.isBlank()) L.t("not found") else found,
                    color = Color(0xFFB9BEC8), fontSize = 14.sp)
                if (failReason != null) Text(
                    L.t("Couldn't show the imported model") + " (" + failReason + ")",
                    color = Color(0xFFFFB4A2), fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold)
                else Text(L.t("Drag to turn it, pinch to zoom"),
                    color = Color(0xFFB9BEC8), fontSize = 14.sp)
            }
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .padding(20.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                SButton(L.t("Cancel")) { onCancel() }
                if (failReason != null) SButton(L.t("Try again")) {
                    // a fresh view and Engine, in case the failure was the
                    // moment (the preview's Engine still standing down, a
                    // GPU hiccup) and not the model
                    failReason = null
                    attempt++
                } else SButton(L.t("Confirm import"), primary = true) { onConfirm() }
            }
        }
    }
}

@Composable
private fun DriverDisplaySection(prefs: Prefs, editing: String, onEditing: (String) -> Unit) {
    // Only the edited profile's controls show: Classic, Immersive and Arrow
    // are self-contained profiles, and editing one never unsets another.
    // [editing] is the selector's pick above the preview: with style by day
    // and night off picking also activates it; with it on the selector only
    // chooses between the day and night profiles. A search jump may point
    // it at a third profile so that setting can be shown, without
    // activating it - the "Editing: ..." line above says whose these are.
    val cluster = prefs.b(PreferenceKeys.CLUSTER_MAP, true)
    val hud = editing == "hud"
    val arrowHud = editing == "arrow"
    val classicInUse = editing == "classic"
    val editHud = hud
    val editClassic = classicInUse
    val editAlertHud = !classicInUse
    val clusterFull = prefs.clusterEffectiveDetail() == "full"
    val clusterDetailOn = prefs.s(PreferenceKeys.CLUSTER_DETAIL, "lite") == "full"
    // The one zoom value, including the old Closer/Normal/Further choice until it is folded in (each old
    // step was 0.7 of a level). The stepper shows small steps, not hundredths of a level.
    val zoomTotal = (prefs.i(PreferenceKeys.CLUSTER_ZOOM, 0).coerceIn(-2, 1) * 70 +
        prefs.i(PreferenceKeys.CLUSTER_ZOOM_FINE, 0).coerceIn(-290, 320)).coerceIn(-290, 320)
    val cardAnchor = prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct")
    // fine adjustment behind Advanced, the old four tabs as disclosures in
    // it; a jump from the settings search opens Advanced and the disclosure
    // holding that setting, and points the editing at its profile
    var advancedOpen by rememberSaveable { mutableStateOf(false) }
    var openAdv by rememberSaveable { mutableStateOf<String?>(null) }
    val highlight = LocalSettingHighlight.current
    androidx.compose.runtime.LaunchedEffect(highlight) {
        highlight?.let { h ->
            when (h) {
                "Immersive HUD zoom", "Immersive HUD tilt", "Immersive HUD transparency",
                "Street lamps in Immersive HUD", "Places in Immersive HUD", "HUD colour" ->
                    if (editing == "classic") onEditing("hud")
                "Colours", "Font", "Map source", "Map detail", "3D detail", "Buildings",
                "Trees", "Street lamps", "Map details", "Zoom", "Tilt", "Show places",
                "Fuel stations", "Fast food", "Bakeries", "Convenience stores",
                "Shopping centres", "Pharmacies", "Brand logos", "Sun in its real place",
                "Card transparency", "Timeline transparency", "Mini map transparency",
                "Car and arrow size", "Far away · zoom 13 or less", "Far · zoom 14",
                "Medium · zoom 15", "Close · zoom 16", "Very close · zoom 17 or more",
                "Navigation arrow size" ->
                    if (editing != "classic") onEditing("classic")
                "Arrow width", "Arrow height", "Arrow position", "Arrow tilt",
                "Distance width", "Distance height", "Distance position",
                "Trip place", "Trip position", "Trip width", "Trip height",
                "Address position", "Address width", "Address height" ->
                    if (editing != "arrow") onEditing("arrow")
                // shared map/card controls: only Arrow has none of them, so
                // from Arrow the editing moves to a map profile (the day or
                // night one when style by day and night offers just that)
                "Route view", "Card place", "Card width", "Card height", "Card position",
                "Timeline place", "Timeline position", "Timeline width", "Timeline height",
                "Mini map place", "Mini map position", "Mini map width", "Mini map height",
                "Flatten the map to 2D at turns", "Tilt with speed",
                "Circle the car when stopped", "Traffic overview when stopped",
                "Car left/right", "Car up/down" ->
                    if (editing == "arrow") onEditing(
                        if (prefs.clusterAutoStyle() &&
                            "classic" !in setOf(prefs.clusterDayStyle(), prefs.clusterNightStyle()))
                            "hud" else "classic")
            }
            // the essential controls below need no disclosure; everything
            // else the old tabs held opens Advanced on its disclosure
            val essential = h in setOf(
                "Show on the panel", "Show FPS", "Performance profile",
                "Driver's display profile", "Visual style", "HUD colour", "Text size",
                "Custom dimensions", "Map width", "Map height",
                "Display container (overlay)", "Container position",
                "Container width", "Container height", "Container colour", "Show alerts",
                "How alerts go away", "Alert time", "Show from", "Several alerts")
            if (!essential) {
                advancedOpen = true; openAdv = driverTabFor(h)
            }
        }
    }
    // the essential, always on show under the selector and preview: the
    // panel on/off, the HUD colour, this profile's text and window size
    // and the alerts switch. Style by day and night, the arrival card,
    // alert colours and the limit sign live at the top of Advanced, and
    // everything finer behind it, once, on the same preferences
    SGroup {
        SToggle(prefs, L.t("Show on the panel"), PreferenceKeys.CLUSTER_MAP, true, L.t("On cars that offer it; applies when Android Auto reconnects"))
        SToggle(prefs, L.t("Show FPS"), PreferenceKeys.SHOW_FPS, false, L.t("Frames per second on the car screen and the driver's display, to compare performance settings"))
        SChoice(L.t("Performance profile"), listOf("quality" to L.t("Quality"), "balanced" to L.t("Balanced"), "performance" to L.t("Performance")), prefs.perfProfile(),
            L.t("Quality, Balanced or Performance for the car screen and the driver's display, like a phone. Quality is exactly as today; the profile only caps, your other settings keep their values")) { prefs.put(PreferenceKeys.PERF_PROFILE, it) }
        SChoice(L.t("Driver's display profile"), listOf("follow" to L.t("Follow general"), "quality" to L.t("Quality"), "balanced" to L.t("Balanced"), "performance" to L.t("Performance")), prefs.perfProfilePanelChoice(),
            L.t("Follow the general profile, or give the driver's display its own")) { prefs.put(PreferenceKeys.PERF_PROFILE_PANEL, it) }
        if (cluster) {
            // the style by context: off, the style picked in the selector is
            // the style, as always; on, day and night each wear their own,
            // swapping live as the light changes, and the selector chooses
            // which of the two profiles is edited. Turning it on or off
            // points the editing at a profile that is in use, so the
            // controls below are never a dead profile's
            if (!classicInUse) {
                SColours(L.t("HUD colour"), listOf(
                    "#FF9E00" to L.t("Orange"), "#FFC400" to L.t("Amber"), "#FF4D5E" to L.t("Red"),
                    "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"), "#4C8DFF" to L.t("Blue"),
                    "#22D3EE" to L.t("Cyan"), "#1FC7A6" to L.t("Teal"), "#3DDC84" to L.t("Green"),
                    "#F2F2F6" to L.t("White")),
                    prefs.clusterHudColour()) { prefs.put(PreferenceKeys.CLUSTER_HUD_COLOUR, it) }
            }
            // this profile's own text size, as its window size below is
            SChoice(L.t("Text size"), listOf("-1" to L.t("Smaller"), "0" to L.t("Normal"), "1" to L.t("Larger"), "2" to L.t("Largest")),
                prefs.clusterText(editing).toString(),
                L.t(if (arrowHud) "Distance, road and waiting message" else "Turn card and alerts")) {
                prefs.put(prefs.clusterTextKey(editing), it.toInt()) }
            // this profile's window size in px: off is automatic (the visible
            // area the car reports, about 1010x376 here); on centres that
            // window in it. A size stored before this switch existed is born
            // on, kept as it was; turning off keeps the stored size for when
            // it comes back on. A jump from the settings search to the
            // width/height shows the steppers even while off, and moving one
            // turns the switch on with it. Each style keeps its own size:
            // moving it writes only the edited profile's keys
            val (dimsKey, dimsWKey, dimsHKey) = prefs.clusterDimsKeys(editing)
            val dimsOn = prefs.clusterMapDimsOn(editing)
            // the display container (overlay): the neon rectangle aligned
            // to the car's physical display; while on it is the useful
            // area and map, card, timeline, alerts and the HUDs all stay
            // inside it. Its size is the window size below, its position
            // the 20 px arrows; the same switch and arrows in the car
            val containerOn = prefs.clusterWindowOutline()
            SItem(L.t("Display container (overlay)"),
                L.t("Neon frame you align to the car display; everything stays inside it"),
                onClick = {
                    if (!containerOn) {
                        if (prefs.clusterMapW(editing) == 0) prefs.put(dimsWKey, 1010)
                        if (prefs.clusterMapH(editing) == 0) prefs.put(dimsHKey, 376)
                        prefs.put(dimsKey, true)
                    }
                    prefs.put(PreferenceKeys.CLUSTER_WINDOW_OUTLINE, !containerOn)
                }) {
                Switch(containerOn, {
                    if (it) {
                        if (prefs.clusterMapW(editing) == 0) prefs.put(dimsWKey, 1010)
                        if (prefs.clusterMapH(editing) == 0) prefs.put(dimsHKey, 376)
                        prefs.put(dimsKey, true)
                    }
                    prefs.put(PreferenceKeys.CLUSTER_WINDOW_OUTLINE, it)
                })
            }
            if (containerOn || highlight == "Container colour")
                SColours(L.t("Container colour"), listOf(
                    "#22D3EE" to L.t("Cyan"), "#4C8DFF" to L.t("Blue"),
                    "#3DDC84" to L.t("Green"), "#FFC400" to L.t("Amber"),
                    "#FF9E00" to L.t("Orange"), "#FF4D5E" to L.t("Red"),
                    "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"),
                    "#F2F2F6" to L.t("White")),
                    prefs.clusterContainerColour()) {
                    prefs.put(PreferenceKeys.CLUSTER_CONTAINER_COLOUR, it)
                    if (!containerOn) {
                        if (prefs.clusterMapW(editing) == 0) prefs.put(dimsWKey, 1010)
                        if (prefs.clusterMapH(editing) == 0) prefs.put(dimsHKey, 376)
                        prefs.put(dimsKey, true)
                        prefs.put(PreferenceKeys.CLUSTER_WINDOW_OUTLINE, true)
                    }
                }
            if (containerOn || highlight == "Container position") {
                val (contX, contY) = prefs.clusterContainerXY()
                SNudgeArrows(L.t("Container position"), contX, contY,
                    move = { dx, dy ->
                        // reached from the search while off: moving it
                        // turns the container on, never a dead arrow
                        if (!containerOn) {
                            if (prefs.clusterMapW(editing) == 0) prefs.put(dimsWKey, 1010)
                            if (prefs.clusterMapH(editing) == 0) prefs.put(dimsHKey, 376)
                            prefs.put(dimsKey, true)
                            prefs.put(PreferenceKeys.CLUSTER_WINDOW_OUTLINE, true)
                        }
                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_X,
                            (contX + dx).coerceIn(-720, 720))
                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_Y,
                            (contY + dy).coerceIn(-270, 270))
                    },
                    reset = {
                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_X, 0)
                        prefs.put(PreferenceKeys.CLUSTER_CONTAINER_Y, 0)
                    })
            }
            if (!containerOn) SItem(L.t("Custom dimensions"),
                L.t("Set the driver map size in pixels; off is automatic"),
                onClick = {
                    if (!dimsOn) {
                        if (prefs.clusterMapW(editing) == 0) prefs.put(dimsWKey, 1010)
                        if (prefs.clusterMapH(editing) == 0) prefs.put(dimsHKey, 376)
                    }
                    prefs.put(dimsKey, !dimsOn)
                }) {
                Switch(dimsOn, {
                    if (it) {
                        if (prefs.clusterMapW(editing) == 0) prefs.put(dimsWKey, 1010)
                        if (prefs.clusterMapH(editing) == 0) prefs.put(dimsHKey, 376)
                    }
                    prefs.put(dimsKey, it)
                })
            }
            if (containerOn || dimsOn || highlight == "Map width" || highlight == "Map height" ||
                highlight == "Container width" || highlight == "Container height") {
                SStepper(L.t(if (containerOn) "Container width" else "Map width"), (if (prefs.clusterMapW(editing) == 0) 1010 else prefs.clusterMapW(editing)).toFloat(), 400f..1440f, " px",
                    sub = L.t("Centred in the area the car shows"), steps = 259, reset = 1010f) {
                    prefs.put(dimsKey, true)
                    prefs.put(dimsWKey, it)
                }
                SStepper(L.t(if (containerOn) "Container height" else "Map height"), (if (prefs.clusterMapH(editing) == 0) 376 else prefs.clusterMapH(editing)).toFloat(), 200f..540f, " px",
                    sub = L.t("Centred in the area the car shows"), steps = 84, reset = 376f) {
                    prefs.put(dimsKey, true)
                    prefs.put(dimsHKey, it)
                }
            }
            // the destination's address in the last stretch and on arrival,
            // in every style: on by default, as it only shows when it
            // matters. Its card's place and size are behind Advanced (Arrow)
            SToggle(prefs, L.t("Show alerts"), PreferenceKeys.CLUSTER_ALERTS, false,
                L.t("Speed, camera and hazard warnings below the turn card"))
        }
    }
    if (!cluster) return
    // how alerts behave, the same preferences the car screen's Panel page sets:
    // one engine, so they hold on the panel, the phone and the car screen alike,
    // and they are not gated by Show alerts above, which is only this display's
    // own switch. The stepper that does not apply to the way picked is not shown
    SGroup(L.t("Panel alerts")) {
        val dismiss = prefs.s(PreferenceKeys.ALERT_DISMISS, "time")
            .takeIf { it in setOf("time", "pass", "dist") } ?: "time"
        SChoice(L.t("How alerts go away"),
            listOf("time" to L.t("By time"), "pass" to L.t("When you pass it"),
                "dist" to L.t("By distance")),
            dismiss,
            L.t("On the panel, the phone and the car screen; alerts with no place ahead always go by time")) {
            prefs.put(PreferenceKeys.ALERT_DISMISS, it) }
        if (dismiss == "time") AlertTimeStepper(prefs)
        if (dismiss == "dist") SStepper(L.t("Show from"),
            ((prefs.i(PreferenceKeys.ALERT_DIST_M, 500).coerceIn(100, 1500) + 25) / 50 * 50)
                .coerceIn(100, 1500).toFloat(),
            100f..1500f, " m",
            sub = L.t("The alert appears inside this distance and goes as you reach it"),
            step = 50f, reset = 500f) {
            prefs.put(PreferenceKeys.ALERT_DIST_M, it.coerceIn(100, 1500)) }
        SChoice(L.t("Several alerts"),
            listOf("queue" to L.t("Queue"), "pile" to L.t("Pile")),
            if (prefs.s(PreferenceKeys.ALERT_STACK, "queue") == "pile") "pile" else "queue",
            L.t("Queue shows one at a time; pile stacks up to three, as the space allows")) {
            prefs.put(PreferenceKeys.ALERT_STACK, it) }
    }
    SDisclosure(L.t("Advanced"), open = advancedOpen,
        onToggle = { advancedOpen = !advancedOpen }) {
    SGroup(L.t("Panel")) {
        val autoStyle = prefs.clusterAutoStyle()
        SItem(L.t("Style by day and night"),
            L.t("The driver's display wears one style by day and another by night, following the main screen's day and night"),
            onClick = {
                prefs.put(PreferenceKeys.CLUSTER_AUTO_STYLE, !autoStyle)
                if (!autoStyle) {
                    if (editing !in setOf(prefs.clusterDayStyle(), prefs.clusterNightStyle()))
                        onEditing(prefs.clusterDayStyle())
                } else onEditing(
                    prefs.s(PreferenceKeys.CLUSTER_VISUAL_STYLE, "classic")
                        .takeIf { it in setOf("classic", "hud", "arrow") } ?: "classic")
            }) {
            Switch(autoStyle, { on ->
                prefs.put(PreferenceKeys.CLUSTER_AUTO_STYLE, on)
                if (on) {
                    if (editing !in setOf(prefs.clusterDayStyle(), prefs.clusterNightStyle()))
                        onEditing(prefs.clusterDayStyle())
                } else onEditing(
                    prefs.s(PreferenceKeys.CLUSTER_VISUAL_STYLE, "classic")
                        .takeIf { it in setOf("classic", "hud", "arrow") } ?: "classic")
            })
        }
        if (autoStyle) {
            SChoice(L.t("Day style"), listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD"),
                prefs.clusterDayStyle(), wrap = true) {
                prefs.put(PreferenceKeys.CLUSTER_DAY_STYLE, it)
                if (editing !in setOf(it, prefs.clusterNightStyle())) onEditing(it)
            }
            SChoice(L.t("Night style"), listOf("classic" to L.t("Classic"), "hud" to "Immersive HUD", "arrow" to "Arrow HUD"),
                prefs.clusterNightStyle(), wrap = true) {
                prefs.put(PreferenceKeys.CLUSTER_NIGHT_STYLE, it)
                if (editing !in setOf(prefs.clusterDayStyle(), it)) onEditing(it)
            }
        }
        SToggle(prefs, L.t("Destination address on arrival"), PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true,
            L.t("The number and street in the last 500 m, to check against the houses"))
        if (prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) {
            SToggle(prefs, L.t("Alert colour by kind"), PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true,
                L.t("Red for cameras and limits, teal for zones, blue for plans and rain, amber for the rest"))
            if (!prefs.b(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true))
                SColours(L.t("Alert colour"), listOf(
                    "#FF9E00" to L.t("Orange"), "#FFC400" to L.t("Amber"), "#FF4D5E" to L.t("Red"),
                    "#FF6FB5" to L.t("Pink"), "#A56BFF" to L.t("Purple"), "#4C8DFF" to L.t("Blue"),
                    "#22D3EE" to L.t("Cyan"), "#1FC7A6" to L.t("Teal"), "#3DDC84" to L.t("Green"),
                    "#F2F2F6" to L.t("White")),
                    prefs.clusterAlertColour()) { prefs.put(PreferenceKeys.CLUSTER_ALERT_COLOUR, it) }
        }
        // the limit sign is its own element, independent of the alerts above
        SToggle(prefs, L.t("Speed limit sign"), PreferenceKeys.CLUSTER_LIMIT_SIGN, true,
            L.t("The road's speed limit in a corner of the driver's display"))
    }
    if (!arrowHud) SDisclosure(L.t("Map"), open = openAdv == "map",
        onToggle = { openAdv = if (openAdv == "map") null else "map" }) {
        SGroup(L.t("Appearance"), footer = L.t("Map style and 3D changes apply straight away, like zoom and tilt.")) {
            // the Immersive profile's own controls, while Immersive is the profile being
            // edited: Arrow HUD never wears that map (the breathing Polo waits, the arrow
            // guides), so under Arrow alone these would be dead controls
            if (editHud) {
                SStepper(L.t("Immersive HUD zoom"), (prefs.clusterHudZoomFine() / 5f).roundToInt().toFloat(), -58f..64f, "",
                    sub = L.t("0 is the usual distance; + is closer and − is further away"), steps = 121, reset = 28f) {
                    prefs.put(PreferenceKeys.CLUSTER_HUD_ZOOM_FINE, (it * 5).coerceIn(-290, 320))
                }
                SStepper(L.t("Immersive HUD tilt"), prefs.clusterHudPitch().toFloat(), 0f..75f, "°",
                    sub = L.t("0° is flat, 40° is the usual view and 75° is the most tilted"), steps = 14, reset = 68f) {
                    prefs.put(PreferenceKeys.CLUSTER_HUD_PITCH, it)
                }
                SStepper(L.t("Immersive HUD transparency"), prefs.clusterHudAlpha().toFloat(), 0f..70f, "%",
                    sub = L.t("How see-through its background is; the writing stays solid"), steps = 13, reset = 35f) {
                    prefs.put(PreferenceKeys.CLUSTER_HUD_ALPHA, it)
                }
                SToggle(prefs, L.t("Street lamps in Immersive HUD"), PreferenceKeys.CLUSTER_HUD_LAMPS, true,
                    L.t("Mostly seen at night"))
            }
            // this display's own style, part by part: each follows the main screen (Settings > Map style)
            // until a value of its own is picked, so the two displays can differ - lite here under a full
            // 3D main screen, Twilight here under Horizon there. They replace the one Main screen colours
            // switch, whose on/off is what they read as until first picked, so nothing jumps
            if (editClassic) SChoice(L.t("Colours"), listOf("follow" to L.t("Follow main screen"), "mapbox" to L.t("Mapbox"),
                "horizon" to L.t("Horizon"), "twilight" to L.t("Twilight"), "faded" to L.t("Faded"),
                "grey" to L.t("Grey"), "ember" to L.t("Ember"), "mono" to L.t("Mono Night"),
                "forest" to L.t("Forest"), "arctic" to L.t("Arctic"), "contrast" to L.t("High Contrast"),
                "sepia" to L.t("Sepia"), "neon" to L.t("Neon"), "pastel" to L.t("Pastel"),
                "car" to L.t("Match my car"), "custom" to L.t("Custom")),
                prefs.clusterColoursChoice(), L.t("Each follows the main screen until you pick its own"),
                wrap = true) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_COLOURS, it) }
            if (editClassic) SChoice(L.t("Font"), listOf("follow" to L.t("Follow main screen"), "standard" to L.t("Standard")) +
                com.headunit.launcher.MAP_FONTS.map { it to it },
                prefs.clusterFontChoice(), wrap = true) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_FONT, it) }
            if (editClassic) SChoice(L.t("Map source"), listOf("follow" to L.t("Follow main screen"), "mapbox" to L.t("Mapbox"),
                "tomtom" to L.t("TomTom"), "osm" to L.t("OpenStreetMap")),
                prefs.clusterSourceChoice(), wrap = true) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_SOURCE, it) }
            if (editClassic) SChoice(L.t("Map detail"), listOf("follow" to L.t("Follow main screen"), "full" to L.t("Full 3D"),
                "lite" to L.t("Lite"), "lightest" to L.t("Lightest")),
                prefs.clusterDetailChoice(), wrap = true) { prefs.setClusterStyle(PreferenceKeys.CLUSTER_STYLE_DETAIL, it) }
            // (stored as "full"/"lite", not a boolean, so a switch of its own rather than SToggle; it trims
            // below the detail chosen above, and picking Full 3D there turns it on)
            // only while the detail ceiling above is Full 3D: under Lite/Lightest (chosen here or followed
            // from a lighter main screen) this switch could not change anything on the map, so it is not
            // shown at all - picking Full 3D above brings it back, already on
            if (editClassic && prefs.clusterDetailCeiling() == "full") SItem(L.t("3D detail"),
                L.t("Buildings and objects with height; needs Full 3D in the map detail above"),
                onClick = { prefs.put(PreferenceKeys.CLUSTER_DETAIL, if (clusterDetailOn) "lite" else "full") }) {
                Switch(clusterDetailOn, { prefs.put(PreferenceKeys.CLUSTER_DETAIL, if (it) "full" else "lite") })
            }
            if (editClassic && clusterFull) {
                SToggle(prefs, L.t("Buildings"), PreferenceKeys.CLUSTER_BUILDINGS, true)
                // Mapbox Standard draws the 3D trees; the TomTom and OpenStreetMap maps have none to
                // switch, so the toggle is only offered while this display's source is Mapbox's
                if (prefs.clusterSource() == "mapbox") SToggle(prefs, L.t("Trees"), PreferenceKeys.CLUSTER_TREES, true)
                SToggle(prefs, L.t("Street lamps"), PreferenceKeys.CLUSTER_LAMPS, true, L.t("Mostly seen at night"))
                SToggle(prefs, L.t("Map details"), PreferenceKeys.CLUSTER_EXTRAS, true,
                    L.t("Facades and landmarks need Buildings on; also paths and street furniture"))
            }
            if (editClassic) SStepper(L.t("Zoom"), (zoomTotal / 5f).roundToInt().toFloat(), -58f..64f, "",
                sub = L.t("0 is the usual distance; + is closer and − is further away"), steps = 121, reset = 0f) {
                prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE, (it * 5).coerceIn(-290, 320))
                prefs.put(PreferenceKeys.CLUSTER_ZOOM, 0)
            }
            if (editClassic) SStepper(L.t("Tilt"), prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75).toFloat(), 0f..75f, "°",
                sub = L.t("0° is flat, 40° is the usual view and 75° is the most tilted"), steps = 14, reset = 40f) { prefs.put(PreferenceKeys.CLUSTER_PITCH, it) }
        }
        // the car/arrow displacement, the same preferences and px step as
        // Vehicle > On the map: shown here too so it is found from the
        // panel menu, one value everywhere, preview included
        val panelCarPitch = if ("hud" in prefs.clusterStylesInUse()) prefs.clusterHudPitch()
            else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)
        val panelCarMaxY = (((0.75 - (0.35 + ((panelCarPitch - 40) / 35.0).coerceIn(0.0, 1.0) * 0.2)) / 0.04) - 2).toInt().coerceIn(0, 10)
        SGroup(L.t("On the map"),
            footer = L.t("The car or the arrow on the driver's display map") + " " +
                L.t("Position and size apply straight away.")) {
            SStepper(L.t("Car left/right"), prefs.clusterCarXPx().toFloat(),
                -200f..200f, " px",
                sub = L.t("0 is centred; + moves right"), steps = 99, reset = 0f) {
                prefs.put(PreferenceKeys.CLUSTER_CAR_X_PX,
                    it.coerceIn(-200, 200)) }
            SStepper(L.t("Car up/down"), prefs.clusterCarYPx().toFloat(),
                -80f..panelCarMaxY * 8f, " px",
                sub = L.t("− moves up; + moves down"),
                steps = (panelCarMaxY * 8 + 80) / 4 - 1,
                reset = -16f) {
                prefs.put(PreferenceKeys.CLUSTER_CAR_Y_PX,
                    it.coerceIn(-80, panelCarMaxY * 8)) }
        }
        // the Classic locator size, moved here from Vehicle > Advanced
        // and the general navigation arrow size from the car-screen
        // sizes: same preferences, defaults and resets, so nothing
        // jumps; Immersive keeps its fixed scale and shows none of it
        if (editClassic) SGroup(L.t("Car and arrow size"),
            footer = L.t("Arrow size in pixels, by map zoom")) {
            DriverPxStepper("Far away · zoom 13 or less", prefs.i(PreferenceKeys.CLUSTER_ARROW_Z13, 55).coerceIn(30, 200), 64, minPct = 30, resetPct = 55) { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z13, it) }
            DriverPxStepper("Far · zoom 14", prefs.i(PreferenceKeys.CLUSTER_ARROW_Z14, 70).coerceIn(30, 200), 64, minPct = 30, resetPct = 70) { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z14, it) }
            DriverPxStepper("Medium · zoom 15", prefs.i(PreferenceKeys.CLUSTER_ARROW_Z15, 85).coerceIn(30, 200), 64, minPct = 30, resetPct = 85) { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z15, it) }
            DriverPxStepper("Close · zoom 16", prefs.i(PreferenceKeys.CLUSTER_ARROW_Z16, 100).coerceIn(30, 200), 64, minPct = 30, resetPct = 100) { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z16, it) }
            DriverPxStepper("Very close · zoom 17 or more", prefs.i(PreferenceKeys.CLUSTER_ARROW_Z17, 115).coerceIn(30, 200), 64, minPct = 30, resetPct = 115) { prefs.put(PreferenceKeys.CLUSTER_ARROW_Z17, it) }
            SSlider(L.t("Navigation arrow size"), prefs.i(PreferenceKeys.CAR_ARROW_SIZE, 100).toFloat(), 30f..180f, "%", reset = 100f) { prefs.put(PreferenceKeys.CAR_ARROW_SIZE, it) }
        }
        // places from OpenStreetMap as generic icons on this display's map, each kind its own switch;
        // petrol starts off because the map already draws its own petrol-station icons there.
        // classic picks its kinds, Immersive HUD has its own switch (Arrow HUD has no
        // map, so no Map tab under it alone), and the brand logos switch is shared,
        // shown once while places can show in a style in use
        SGroup(L.t("Places"), footer = L.t("From OpenStreetMap, along the route; applies straight away.")) {
            if (classicInUse) {
                SToggle(prefs, L.t("Show places"), PreferenceKeys.CLUSTER_POI, true,
                    L.t("Petrol, fast food, bakeries, convenience stores and shopping centres"))
                if (prefs.b(PreferenceKeys.CLUSTER_POI, true)) {
                    SToggle(prefs, L.t("Fuel stations"), PreferenceKeys.CLUSTER_POI_FUEL, false,
                        L.t("The map already shows its own petrol icons; this adds OpenStreetMap's"))
                    SToggle(prefs, L.t("Fast food"), PreferenceKeys.CLUSTER_POI_FASTFOOD, true)
                    SToggle(prefs, L.t("Bakeries"), PreferenceKeys.CLUSTER_POI_BAKERY, true)
                    SToggle(prefs, L.t("Convenience stores"), PreferenceKeys.CLUSTER_POI_CONVENIENCE, true)
                    SToggle(prefs, L.t("Shopping centres"), PreferenceKeys.CLUSTER_POI_MALL, true)
                    SToggle(prefs, L.t("Pharmacies"), PreferenceKeys.CLUSTER_POI_PHARMACY, true)
                }
            }
            if (hud) SToggle(prefs, L.t("Places in Immersive HUD"), PreferenceKeys.CLUSTER_HUD_PLACES, false,
                L.t("Petrol, fast food, bakeries, convenience stores and shopping centres"))
            if ((classicInUse && prefs.b(PreferenceKeys.CLUSTER_POI, true)) ||
                (hud && prefs.clusterHudPlaces()))
                SToggle(prefs, L.t("Brand logos"), PreferenceKeys.CLUSTER_POI_LOGOS, true,
                    L.t("A known chain wears its own logo instead of the generic icon; places with no logo keep the generic one"))
        }
        // light and camera, this display's own switches (the main screen has its own): all off to start
        // with, as this display always behaved. Circling takes the traffic overview's place, as on
        // the main screen, so the overview switch is only offered while circling is off
        SGroup(L.t("Light and camera"), footer = L.t("Applies straight away on the driver's display.")) {
            // the plain driving map has no light to move: only offered while the Standard map (full
            // detail) or the TomTom/OpenStreetMap maps' own soft light is showing, as Trees above
            if (classicInUse && (clusterFull || prefs.clusterSource() != "mapbox"))
                SToggle(prefs, L.t("Sun in its real place"), PreferenceKeys.CLUSTER_SUN, false,
                    L.t("Light and shadows come from where the sun really is right now, and at night from the moon"))
            SToggle(prefs, L.t("Flatten the map to 2D at turns"), PreferenceKeys.CLUSTER_FLAT_TURN, false)
            SToggle(prefs, L.t("Tilt with speed"), PreferenceKeys.CLUSTER_PITCH_SPEED, false,
                L.t("Your tilt when slow, flatter at speed for a longer view"))
            SToggle(prefs, L.t("Circle the car when stopped"), PreferenceKeys.CLUSTER_ORBIT, false,
                L.t("After you've been stopped a while, the camera slowly circles your car, and comes back round as soon as you move off. It takes the place of the traffic overview. More work for a slow head unit"))
            if (!prefs.b(PreferenceKeys.CLUSTER_ORBIT, false))
                SToggle(prefs, L.t("Traffic overview when stopped"), PreferenceKeys.CLUSTER_TRAFFIC_VIEW, false,
                    L.t("After 30 seconds stopped (lights, a queue), the map pulls back to a top-down view of the traffic round you, and back again when you move off"))
        }
    }
    if (arrowHud) SDisclosure(L.t("Arrow"), open = openAdv == "arrow",
        onToggle = { openAdv = if (openAdv == "arrow") null else "arrow" }) {
        // the big arrow and the distance block, sized and placed as the turn card is:
        // a percent stepper and 20 px arrows each, from where they have always sat.
        // One group per element, in the same order as everywhere else: place,
        // position, width, height, then the element's own extra
        SGroup {
            SToggle(prefs, L.t("Manoeuvre block"), prefs.clusterCardTurnKey("arrow"), true,
                L.t("Arrow, distance and current road"))
            SNudgeArrows(L.t("Arrow position"),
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
            DriverWH(prefs, "Arrow width", "Arrow height",
                PreferenceKeys.CLUSTER_ARROW_HUD_W, PreferenceKeys.CLUSTER_ARROW_HUD_H,
                prefs.clusterArrowHudWH())
            SStepper(L.t("Arrow tilt"), prefs.clusterArrowHudTilt().toFloat(), 0f..60f, "°",
                sub = L.t("0° is flat as it always was; more lays the arrow back in perspective"),
                steps = 11, reset = 0f) {
                prefs.put(PreferenceKeys.CLUSTER_ARROW_HUD_TILT, it)
            }
        }
        SGroup(L.t("Distance")) {
            SNudgeArrows(L.t("Distance position"),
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
            DriverWH(prefs, "Distance width", "Distance height",
                PreferenceKeys.CLUSTER_ARROW_DIST_W, PreferenceKeys.CLUSTER_ARROW_DIST_H,
                prefs.clusterArrowDistWH())
        }
        SGroup(L.t("Trip")) {
            SToggle(prefs, L.t("Arrival block"), prefs.clusterCardTripKey("arrow"), true,
                L.t("Arrival hour and time left"))
            // the trip figures apart from the big arrow: where they sit is the driver's pick
            SChoice(L.t("Trip place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                prefs.clusterArrowTotalPos(), L.t("Time left, distance left and arrival, apart from the next turn"), wrap = true) {
                prefs.put(PreferenceKeys.CLUSTER_ARROW_TOTAL_POS, it)
            }
            SNudgeArrows(L.t("Trip position"),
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
            DriverWH(prefs, "Trip width", "Trip height",
                PreferenceKeys.CLUSTER_ARROW_TOTAL_W, PreferenceKeys.CLUSTER_ARROW_TOTAL_H,
                prefs.clusterArrowTotalWH())
        }
        // the arrival address card's place and size, while the address
        // itself is switched on in the essential above
        if (prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) SGroup(L.t("Arrival")) {
            // the arrival address card, apart from the next step: place and size as
            // the trip pill's, only while the address itself is switched on
            if (prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) {
                SNudgeArrows(L.t("Address position"),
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
                DriverWH(prefs, "Address width", "Address height",
                    PreferenceKeys.CLUSTER_ARROW_ADDR_W, PreferenceKeys.CLUSTER_ARROW_ADDR_H,
                    prefs.clusterArrowAddrWH())
            }
        }
    }
    if (!arrowHud) SDisclosure(L.t("Card and route"), open = openAdv == "cardroute",
        onToggle = { openAdv = if (openAdv == "cardroute") null else "cardroute" }) {
        SGroup(footer = L.t("Place, size and adjustments apply straight away.")) {
            // one choice instead of a switch each: the timeline, the mini map, both or neither. Until it is
            // picked it reads as whatever the two old switches said, so the display does not jump
            SChoice(L.t("Route view"), listOf("timeline" to L.t("Route timeline"), "minimap" to L.t("Route mini map"),
                "both" to L.t("Both"), "none" to L.t("Neither")),
                prefs.clusterRouteMode(), L.t("Only while navigating; applies straight away"), wrap = true) { prefs.setClusterRouteMode(it) }
        }
        SGroup(L.t("Turn card")) {
            SToggle(prefs, L.t("Split card"), PreferenceKeys.CLUSTER_CARD_SPLIT, true,
                L.t("Manoeuvre pill apart from the arrival pill, current road under the arrow"))
            if (prefs.clusterCardSplit()) {
                SToggle(prefs, L.t("Manoeuvre block"), prefs.clusterCardTurnKey(editing), true,
                    L.t("Arrow, distance and current road"))
                SToggle(prefs, L.t("Arrival block"), prefs.clusterCardTripKey(editing), true,
                    L.t("Arrival hour and time left"))
                SToggle(prefs, L.t("Road name at the arrow"), prefs.clusterRoadPillKey(editing), true,
                    L.t("Pill under the arrow, in the style's colour"))
                if (prefs.clusterRoadPillOn(editing)) SStepper(L.t("Road name size"),
                    prefs.clusterRoadPillSize(editing).toFloat(), 70f..200f, "%",
                    sub = L.t("The name of the road you're on, under your arrow"),
                    steps = 12, reset = 100f) {
                    prefs.put(prefs.clusterRoadPillSizeKey(editing), it) }
            }
            // one item per place: picking the timeline's place swaps the two
            SChoice(L.t("Card place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                cardAnchor, wrap = true) { pick ->
                if (prefs.clusterShowsTimeline() &&
                    pick == prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb"))
                    prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, cardAnchor)
                prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, pick)
            }
            SNudgeArrows(L.t("Card position"),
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
            if (editHud) DriverWH(prefs, "Card width", "Card height",
                PreferenceKeys.CLUSTER_HUD_CARD_W, PreferenceKeys.CLUSTER_HUD_CARD_H,
                prefs.clusterHudCardWH())
            else DriverWH(prefs, "Card width", "Card height",
                PreferenceKeys.CLUSTER_CARD_W, PreferenceKeys.CLUSTER_CARD_H,
                prefs.clusterCardWH())
            SStepper(L.t("Card text"),
                prefs.clusterCardTextPct(editing).toFloat(), 70f..150f, "%",
                sub = L.t("Fine size of the turn card writing; the distance never cuts its unit"),
                step = 5f, reset = 100f) {
                prefs.put(prefs.clusterCardTextKey(editing), it) }
            if (editClassic) SStepper(L.t("Card transparency"),
                prefs.i(PreferenceKeys.CLUSTER_CARD_ALPHA, if (prefs.b(PreferenceKeys.GLASS, false)) 35 else 20).coerceIn(0, 70).toFloat(),
                0f..70f, "%", sub = L.t("How see-through its background is; the writing stays solid"),
                steps = 13, reset = if (prefs.b(PreferenceKeys.GLASS, false)) 35f else 20f) {
                prefs.put(PreferenceKeys.CLUSTER_CARD_ALPHA, it)
            }
        }
        if (prefs.clusterCardSplit() && prefs.clusterCardTripOn(editing)) SGroup(L.t("Arrival block")) {
            val tripPxKey = if (editHud) PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PX else PreferenceKeys.CLUSTER_CARD_TRIP_PX
            val tripPyKey = if (editHud) PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PY else PreferenceKeys.CLUSTER_CARD_TRIP_PY
            SNudgeArrows(L.t("Arrival position"),
                prefs.i(tripPxKey, 0), prefs.i(tripPyKey, 0),
                move = { dx, dy ->
                    prefs.put(tripPxKey, (prefs.i(tripPxKey, 0) + dx).coerceIn(-2000, 2000))
                    prefs.put(tripPyKey, (prefs.i(tripPyKey, 0) + dy).coerceIn(-2000, 2000))
                },
                reset = { prefs.put(tripPxKey, 0); prefs.put(tripPyKey, 0) })
            if (editHud) DriverWH(prefs, "Arrival width", "Arrival height",
                PreferenceKeys.CLUSTER_HUD_CARD_TRIP_W, PreferenceKeys.CLUSTER_HUD_CARD_TRIP_H,
                prefs.clusterHudCardTripWH())
            else DriverWH(prefs, "Arrival width", "Arrival height",
                PreferenceKeys.CLUSTER_CARD_TRIP_W, PreferenceKeys.CLUSTER_CARD_TRIP_H,
                prefs.clusterCardTripWH())
        }
        if (prefs.clusterShowsTimeline()) SGroup(L.t("Route timeline")) {
            SChoice(L.t("Timeline place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "ct" to L.t("Centre top"), "cb" to L.t("Centre bottom"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb"), wrap = true) { pick ->
                val old = prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")
                if (pick == prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct"))
                    prefs.put(PreferenceKeys.CLUSTER_CARD_ANCHOR, old)
                prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, pick)
            }
            SNudgeArrows(L.t("Timeline position"),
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
            if (editHud) DriverWH(prefs, "Timeline width", "Timeline height",
                PreferenceKeys.CLUSTER_HUD_TIMELINE_W, PreferenceKeys.CLUSTER_HUD_TIMELINE_H,
                prefs.clusterHudTimelineWH())
            else DriverWH(prefs, "Timeline width", "Timeline height",
                PreferenceKeys.CLUSTER_TIMELINE_W, PreferenceKeys.CLUSTER_TIMELINE_H,
                prefs.clusterTimelineWH())
            if (editClassic) SStepper(L.t("Timeline transparency"),
                prefs.i(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, 24).coerceIn(0, 70).toFloat(),
                0f..70f, "%", sub = L.t("How see-through its background is; the writing stays solid"),
                steps = 13, reset = 24f) { prefs.put(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, it) }
        }
        if (prefs.clusterShowsMiniMap()) SGroup(L.t("Route mini map")) {
            SChoice(L.t("Mini map place"), listOf("tl" to L.t("Top left"), "bl" to L.t("Bottom left"), "tr" to L.t("Top right"), "br" to L.t("Bottom right")),
                prefs.s(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, "tr"), wrap = true) { prefs.put(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, it) }
            SNudgeArrows(L.t("Mini map position"),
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
            if (editHud) DriverWH(prefs, "Mini map width", "Mini map height",
                PreferenceKeys.CLUSTER_HUD_MINI_W, PreferenceKeys.CLUSTER_HUD_MINI_H,
                prefs.clusterHudMiniWH())
            else DriverWH(prefs, "Mini map width", "Mini map height",
                PreferenceKeys.CLUSTER_MINI_W, PreferenceKeys.CLUSTER_MINI_H,
                prefs.clusterMiniWH())
            if (editClassic) SStepper(L.t("Mini map transparency"),
                prefs.i(PreferenceKeys.CLUSTER_MINI_ALPHA, 24).coerceIn(0, 70).toFloat(),
                0f..70f, "%", sub = L.t("How see-through its background is; the writing stays solid"),
                steps = 13, reset = 24f) { prefs.put(PreferenceKeys.CLUSTER_MINI_ALPHA, it) }
        }
    }
    SDisclosure(L.t("Alerts"), open = openAdv == "alerts",
        onToggle = { openAdv = if (openAdv == "alerts") null else "alerts" }) {
        if (prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) SGroup {
            if (prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) {
                SNudgeArrows(L.t("Alert position"),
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
            if (prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) {
                if (editAlertHud) DriverWH(prefs, "Alert width", "Alert height",
                    PreferenceKeys.CLUSTER_HUD_ALERT_W, PreferenceKeys.CLUSTER_HUD_ALERT_H,
                    prefs.clusterHudAlertWH())
                else DriverWH(prefs, "Alert width", "Alert height",
                    PreferenceKeys.CLUSTER_ALERT_W, PreferenceKeys.CLUSTER_ALERT_H,
                    prefs.clusterAlertWH())
            }
        }
        // the limit sign is its own element, independent of the alerts above
        if (prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) SGroup(
            footer = L.t("The speed limit sign is independent of the alerts")) {
            if (prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) SNudgeArrows(L.t("Speed limit sign position"),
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
            if (prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) {
                if (editAlertHud) DriverWH(prefs,
                    "Speed limit sign width", "Speed limit sign height",
                    PreferenceKeys.CLUSTER_HUD_LIMIT_W, PreferenceKeys.CLUSTER_HUD_LIMIT_H,
                    prefs.clusterHudLimitWH())
                else DriverWH(prefs,
                    "Speed limit sign width", "Speed limit sign height",
                    PreferenceKeys.CLUSTER_LIMIT_W, PreferenceKeys.CLUSTER_LIMIT_H,
                    prefs.clusterLimitWH())
            }
        }

    }
    }
}
// ------------------------------------------------------------------ Performance

@Composable
private fun PerformanceSection(prefs: Prefs, engine: NavEngine) {
    // the heavy map settings live on the map pages: a quick way to them for a slow head unit
    if (prefs.mapSource() == "mapbox") SGroup(L.t("Slow head unit? Try these")) {
        SJump(L.t("Map detail"), 0, "Map detail")
        SJump(L.t("Shadows"), 1, "Shadows")
        SJump(L.t("3D hills and valleys"), 1, "3D hills and valleys")
    }
    SGroup(L.t("Smoothness"), footer = L.t("Lower these if the map feels slow or the head unit gets warm. Sharpness and fast drawing apply after restarting the app.")) {
        SChoice(L.t("Map sharpness"), listOf("100" to L.t("Full"), "80" to L.t("Balanced"), "65" to L.t("Light"), "50" to L.t("Lowest")), prefs.s(PreferenceKeys.MAP_RESOLUTION, "80")) { prefs.put(PreferenceKeys.MAP_RESOLUTION, it) }
        SChoice(L.t("Frame rate"), listOf("auto" to L.t("Auto"), "20" to "20", "30" to "30", "45" to "45", "60" to "60"), prefs.s(PreferenceKeys.MAP_FPS, "auto"),
            if (prefs.s(PreferenceKeys.MAP_FPS, "auto") == "auto") L.t("Starts at 30 and steps down when the head unit can't keep up, so the map moves evenly") else L.t("Lower is lighter on the head unit")) { prefs.put(PreferenceKeys.MAP_FPS, it) }
        SToggle(prefs, L.t("Fast map drawing"), "mapfast", true)
        // (the old "Light map" switch is now Settings > Map > Map detail)
        SToggle(prefs, L.t("Performance meter"), "perfmeter", false, L.t("A line at the top of the map: frames drawn, camera moves and pauses. Handy for finding what slows the map"))
    }
    SGroup(L.t("Demo")) {
        SToggle(prefs, L.t("Demo drive button"), "demo", false, L.t("Plays a route back so you can try the guidance while parked"))
    }
    // Diagnostics: the app's own log, redacted, shareable as a file.
    // Capture is off until picked and writes nothing while off; the
    // same switch lives on the car screen's Panel page.
    val diagCtx = LocalContext.current
    var diagKb by remember { mutableStateOf((com.headunit.launcher.AppLog.sizeBytes(diagCtx) / 1024).toInt()) }
    val diagSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) Thread {
            val ok = try {
                diagCtx.contentResolver.openOutputStream(uri)?.use { it.write(engine.diagnosticReport().toByteArray()) } != null
            } catch (e: Throwable) { false }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (!ok) android.widget.Toast.makeText(diagCtx, L.t("Could not save the logs"), android.widget.Toast.LENGTH_LONG).show()
            }
        }.start()
    }
    SGroup(L.t("Diagnostics"), footer = L.t("FPS here counts interface draws each second, not map frames")) {
        SItem(L.t("Capture logs"),
            L.t("Records this app's own events and errors, with keys, places and coordinates removed. Off writes nothing"),
            onClick = {
                val on = !prefs.diagLog()
                prefs.put(PreferenceKeys.DIAG_LOG, on)
                com.headunit.launcher.AppLog.setEnabled(diagCtx, on)
            }) {
            Switch(prefs.diagLog(), { on ->
                prefs.put(PreferenceKeys.DIAG_LOG, on)
                com.headunit.launcher.AppLog.setEnabled(diagCtx, on)
            })
        }
        SItem(L.t("Log file"), L.t("{0} KB kept, up to about 2 MB. Share or save it from the phone", diagKb)) {
            SButton(L.t("Share logs"), primary = true) {
                Thread {
                    try {
                        val dir = java.io.File(diagCtx.cacheDir, "diag").apply { mkdirs() }
                        val f = java.io.File(dir, "horizon-diagnostics.txt")
                        f.writeText(engine.diagnosticReport())
                        val uri = androidx.core.content.FileProvider.getUriForFile(diagCtx, diagCtx.packageName + ".diaglog", f)
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            putExtra(android.content.Intent.EXTRA_SUBJECT, L.t("Horizon Nav diagnostics"))
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            try { diagCtx.startActivity(android.content.Intent.createChooser(send, L.t("Share logs"))) }
                            catch (e: Exception) { android.widget.Toast.makeText(diagCtx, L.t("Could not save the logs"), android.widget.Toast.LENGTH_LONG).show() }
                        }
                    } catch (e: Throwable) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(diagCtx, L.t("Could not save the logs"), android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }.start()
            }
            SButton(L.t("Save logs")) {
                try { diagSaver.launch("horizon-diagnostics.txt") }
                catch (e: Exception) { android.widget.Toast.makeText(diagCtx, L.t("Could not save the logs"), android.widget.Toast.LENGTH_LONG).show() }
            }
            SButton(L.t("Clear logs")) {
                com.headunit.launcher.AppLog.clear(diagCtx)
                diagKb = 0
                android.widget.Toast.makeText(diagCtx, L.t("Logs cleared"), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        SToggle(prefs, L.t("Show lane data diagnostics"), PreferenceKeys.HD_LANE_DIAGNOSTICS, false,
            L.t("Only shown in Demo mode; does not affect lane guidance."))
    }
}

// ------------------------------------------------------------------ Basics

/** The things most people look for first: the language and the units, and a way to the other pages they usually want. */
@Composable
private fun BasicsSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Language")) {
        SChoice(L.t("Language"), listOf("auto" to L.t("Phone's language")) + L.supported, prefs.s(PreferenceKeys.APP_LANG, "auto"),
            L.t("The whole app: directions, screens and Android Auto. Phone's language uses English when the phone's isn't one of these")) {
            prefs.put(PreferenceKeys.APP_LANG, it); engine.setLanguage(it)
        }
        // a language that isn't there yet: asked for on GitHub (an issue, filled in, sent from the browser)
        var langReq by remember { mutableStateOf(false) }
        SItem(L.t("Missing your language?"), L.t("Ask for it: the request goes to GitHub, where you can see when it's added")) {
            SButton(L.t("Request a language")) { langReq = true }
        }
        if (langReq) LanguageRequestDialog(engine) { langReq = false }
    }
    SGroup(L.t("Units")) {
        SChoice(L.t("Distance and speed"), listOf("mi" to L.t("Miles"), "km" to L.t("Kilometres")), if (engine.imperial) "mi" else "km") { prefs.put(PreferenceKeys.DISTANCE_UNIT, it) }
        SChoice(L.t("Clock"), listOf("auto" to L.t("Automatic"), "24" to "24-hour", "12" to "12-hour"), prefs.s(PreferenceKeys.CLOCK, "auto"),
            L.t("Automatic follows the phone's or head unit's own 12 / 24-hour setting")) { prefs.put(PreferenceKeys.CLOCK, it) }
        SChoice(L.t("Temperature"), listOf("C" to "°C", "F" to "°F"), if (isImperial(prefs)) "F" else "C") { prefs.put(PreferenceKeys.TEMPERATURE_UNIT, it) }
        SChoice(L.t("Driving side"), listOf("" to L.t("Automatic"), "rhd" to L.t("Right-hand drive"), "lhd" to L.t("Left-hand drive")), prefs.s(PreferenceKeys.DRIVE, ""),
            when (prefs.s(PreferenceKeys.DRIVE, "")) {
                "rhd" -> L.t("Driver on the right (UK): cards on the left, buttons on the right")
                "lhd" -> L.t("Driver on the left (US, Europe): the screen is mirrored, cards on the right")
                else -> L.t("Follows the country you're in") + (if (engine.mirrored) L.t(": left-hand drive, screen mirrored") else L.t(": right-hand drive"))
            }) { prefs.put(PreferenceKeys.DRIVE, it) }
    }
    SGroup(L.t("Jump to")) {
        SJump(L.t("Day and night"), 0, "Day and night")
        SJump(L.t("Sound & voice"), 8, sub = L.t("Spoken directions and volume"))
        SJump(L.t("Offline maps"), 12, sub = L.t("Maps, routes and town names with no signal"))
        SJump(L.t("Keys & accounts"), 16, sub = L.t("Map keys and search"))
        SJump(L.t("Android Auto"), 14, sub = L.t("Car-screen sizes and setting it up"))
    }
}

/** A row that opens another page of Settings, lighting up the setting there when there is one to find. */
@Composable
private fun SJump(title: String, page: Int, find: String? = null, sub: String? = null) {
    val go = LocalSettingsGo.current
    SItem(title, sub, onClick = { go(page, find) }) { Icon(Icons.Rounded.ChevronRight, null, tint = LocalVw.current.sub) }
}

// ------------------------------------------------------------------ Keys & accounts

@Composable
private fun KeysSection(prefs: Prefs, engine: NavEngine) {
    SGroup(L.t("Search")) {
        SChoice(L.t("Search results"), searchCountryOptions(engine), searchCountryValue(prefs)) { prefs.put(PreferenceKeys.COUNTRY, it) }
        SToggle(prefs, L.t("Search as I type"), PreferenceKeys.SEARCH_AS_TYPE, true, L.t("Shows results while you type. Off waits until you press the search key on the keyboard, so you can type the whole address first"))
        if (!engine.hasKey) SNote(L.t("For the most accurate address search, add a free TomTom key below."))
    }
    // Weather (shown in every edition, Plus included: the Met Office key is always your own)
    SGroup(L.t("Weather"), footer = L.t("Live weather (Settings > Weather) comes from Open-Meteo. In the UK, a free Met Office key is usually more accurate: datahub.metoffice.gov.uk, subscribe to Site-Specific Forecast (Global spot), then paste the API key. If the Met Office fails, Open-Meteo is used.")) {
        SFieldItem(L.t("Met Office API key"), prefs.s(PreferenceKeys.METOFFICE_KEY, ""), L.t("Optional, UK. Free plan: 360 requests a day (the app asks every 10 minutes at most)"),
            placeholder = L.t("Paste a key")) { prefs.put(PreferenceKeys.METOFFICE_KEY, it.trim()) }
        if (prefs.s(PreferenceKeys.METOFFICE_KEY, "").isNotBlank()) {
            SItem(L.t("Test Met Office"), if (engine.fix == null) L.t("Waiting for your location") else L.t("Fetches the weather where you are now")) {
                SButton(L.t("Test"), primary = true) { engine.refreshWeather() }
            }
            val st = com.headunit.launcher.MetOffice.status
            if (st.isNotBlank()) SNote(st)
        }
    }
    // Horizon Maps on Play: the keys are the app's own (Plus) or not needed (the free OpenStreetMap version), so there's nothing to paste
    if (com.headunit.launcher.Plus.offered) {
        SGroup(L.t("Map accounts")) {
            SNote(if (com.headunit.launcher.Plus.active) L.t("Plus is on: the map, search, routes and traffic use Horizon Maps' own accounts, so there are no keys to add.")
                else L.t("The free version uses OpenStreetMap, with routes from your downloaded country pack. Horizon Maps Plus adds detailed 3D buildings and landmarks, satellite and live traffic, with no keys to set up."))
        }
        return
    }
    SGroup(L.t("Map accounts"), footer = L.t("Search also finds places you saved or went to before. With no signal, routes, the map and search come from the offline pack.")) {
        SFieldItem(L.t("TomTom API key"), prefs.s(PreferenceKeys.API_KEY, ""), if (BuildConfig.TOMTOM_API_KEY.isNotBlank() && prefs.s(PreferenceKeys.API_KEY, "").isBlank()) L.t("Using the key built into this app unless you paste another") else L.t("Optional: gives the most accurate address search, and a backup for routes and traffic. Free from developer.tomtom.com"),
            placeholder = L.t("Paste a key")) { prefs.setApiKey(it) }
        SFieldItem(L.t("Mapbox access token"), prefs.s(PreferenceKeys.MAPBOX_TOKEN, ""), L.t("Use an active public token starting pk. (never sk.). If the map reports 401, open account.mapbox.com > Tokens, copy an active token, and check it has styles:read and fonts:read permissions."),
            placeholder = L.t("Paste a token")) { prefs.setMapboxToken(it) }
    }
    if (engine.hasKey && engine.hasMapbox) SGroup(L.t("Routes, search and traffic"), footer = L.t("Auto uses Mapbox while the Mapbox map is showing, and TomTom otherwise. If the one in use stops working (its daily limit, a refused key, an outage), the other takes over by itself for a while.")) {
        SChoice(L.t("Use"), listOf("auto" to L.t("Auto"), "tomtom" to L.t("TomTom"), "mapbox" to L.t("Mapbox")), prefs.s(PreferenceKeys.DATAPROV, "auto")) { prefs.put(PreferenceKeys.DATAPROV, it) }
    }
}

// ------------------------------------------------------------------ About & backup

@Composable
private fun AboutSection(prefs: Prefs, engine: NavEngine) {
    val ctx = LocalContext.current
    val pkg = android.net.Uri.parse("package:" + ctx.packageName)
    var donating by remember { mutableStateOf(false) }
    if (donating) DonateDialog(LocalVw.current.dark) { donating = false }
    // (here so the crash report further down can open it too)
    var feedback by remember { mutableStateOf(false) }
    if (feedback) FeedbackDialog(engine) { feedback = false }
    SGroup(L.t("Feedback"), footer = L.t("Ideas and bug reports are very welcome, here or on GitHub and Reddit.")) {
        SItem(L.t("Feedback or a problem"), L.t("Sends a report with the app version, your unit and the last crash, so it's quick to fix")) { SButton(L.t("Report"), primary = true) { feedback = true } }
    }
    if (BuildConfig.STORE != "play") SGroup(L.t("Support Horizon Nav")) {
        SItem(L.t("Donate"), L.t("Free, no ads. Donations help keep it going (PayPal)")) { SButton(L.t("Donate"), primary = true) { donating = true } }
    }
    SGroup(L.t("Horizon Nav")) {
        SItem(L.t("Version"), BuildConfig.VERSION_NAME) { SButton(L.t("What's new")) { WhatsNewCard.reopen = true } }
        if (com.headunit.launcher.Updater.enabled) {
            SItem(L.t("Check for updates"), engine.updateStatus.ifBlank { null }) {
                val u = engine.appUpdate
                if (u != null && !engine.updateBusy) SButton(L.t("Update to {0}", u.version), primary = true) { engine.installAppUpdate() }
                else SButton(if (engine.updateBusy) L.t("Updating…") else L.t("Check now")) { engine.checkForUpdate(manual = true) }
            }
            SToggle(prefs, L.t("Look for updates by itself"), "updcheck", true, L.t("When the app opens and there's a connection (at most every half hour)"))
        }
        SItem(L.t("Setup"), L.t("Go through the first-run steps again: map key, home and work, offline maps, permissions")) { SButton(L.t("Run setup")) { prefs.put(PreferenceKeys.SETUP_DONE, false); prefs.put(PreferenceKeys.FORCESETUP, true) } }
        // (the licence's own words, so they stay in English in every language)
        SItem(L.t("Map and postcode data"), "© OpenStreetMap contributors. " + com.headunit.launcher.OfflinePostcodes.attribution() + " US ZIP codes: U.S. Census Bureau.")
    }
    SGroup(L.t("Permissions"), footer = L.t("While a route is running, guidance carries on when you switch apps and a notification shows. Allow notifications so it can appear.")) {
        val hasLoc = ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        SItem(L.t("Location"), if (hasLoc) L.t("Allowed") else L.t("Not allowed: navigation needs it")) {
            SButton(L.t("App permissions"), primary = !hasLoc) { openSystemSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg) }
        }
        SItem(L.t("Location services")) { SButton(L.t("Open")) { openSystemSettings(ctx, Settings.ACTION_LOCATION_SOURCE_SETTINGS) } }
    }
    // (with the GPX tracks in it a backup can be a couple of megabytes: written and read off the main thread, so a slow unit
    // doesn't stall; bijindas)
    val mainH = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) Thread {
            val ok = try {
                val text = com.headunit.launcher.Backup.export(ctx, prefs)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
            } catch (e: Throwable) { false }
            mainH.post { android.widget.Toast.makeText(ctx, if (ok) L.t("Backup saved") else L.t("Could not save the backup"), android.widget.Toast.LENGTH_SHORT).show() }
        }.start()
    }
    val restoreFrom: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) Thread {
            val msg = try {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val (n, t) = com.headunit.launcher.Backup.restore(ctx, prefs, text)
                L.t("Restored {0} settings", n) + (if (t > 0) " · " + L.t("{0} GPX tracks", t) else "")
            } catch (e: Throwable) { L.t("That file is not a valid backup") }
            mainH.post { android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show() }
        }.start()
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreFrom(uri) }
    // (the older kind of file picker, for a phone or unit where nothing answers the newer one: franciscoserranoadt's Xiaomi
    // crashed on Restore)
    val importer2 = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res -> restoreFrom(res.data?.data) }
    // automatic backup: a folder picked once (its permission kept), then a backup there once a day when the app opens
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (e: Exception) { }
            prefs.put(PreferenceKeys.AUTO_BACKUP_DIR, uri.toString())
            com.headunit.launcher.Backup.maybeRun(ctx, prefs, force = true)
        }
    }
    SGroup(L.t("Backup"), footer = L.t("Includes settings, saved places and GPX tracks, not the offline pack. Your API keys are only included with the switch on. A backup from Horizon Launcher can be restored here too.")) {
        SToggle(prefs, L.t("Include API keys"), PreferenceKeys.BACKUP_KEYS, false, L.t("Puts your TomTom, Mapbox and Met Office keys in the backup file, so Restore brings them back. The file is plain text: keep it somewhere safe"))
        SItem(L.t("Settings, places and tracks")) {
            SButton(L.t("Back up")) {
                try { exporter.launch("horizon-nav-backup.json") }
                catch (e: Exception) { android.widget.Toast.makeText(ctx, L.t("No app on this unit can pick a file (try installing a file manager)"), android.widget.Toast.LENGTH_LONG).show() }
            }
            SButton(L.t("Restore")) {
                try { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
                catch (e: Exception) {
                    try { importer2.launch(android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(android.content.Intent.CATEGORY_OPENABLE)) }
                    catch (e2: Exception) { android.widget.Toast.makeText(ctx, L.t("No app on this unit can pick a file (try installing a file manager)"), android.widget.Toast.LENGTH_LONG).show() }
                }
            }
        }
        val autoDir = prefs.s(PreferenceKeys.AUTO_BACKUP_DIR, "")
        val lastAt = prefs.s(PreferenceKeys.AUTO_BACKUP_AT, "0").toLongOrNull() ?: 0L
        val failAt = prefs.s(PreferenceKeys.AUTO_BACKUP_AT + "fail", "0").toLongOrNull() ?: 0L
        SItem(L.t("Automatic backup"),
            if (autoDir.isBlank()) L.t("Once a day, to a folder you choose")
            else L.t("Once a day, to {0}", com.headunit.launcher.Backup.folderName(autoDir)) +
                (if (failAt > lastAt) " · " + L.t("the last one couldn't be saved: choose the folder again") else if (lastAt > 0) " · " + L.t("last {0}", com.headunit.launcher.Clock.format("EEE d MMM, ").format(java.util.Date(lastAt))) else "")) {
            if (autoDir.isBlank()) SButton(L.t("Choose folder")) {
                try { folderPicker.launch(null) } catch (e: Exception) { android.widget.Toast.makeText(ctx, L.t("This unit can't pick a folder"), android.widget.Toast.LENGTH_LONG).show() }
            } else {
                SButton(L.t("Change")) { try { folderPicker.launch(null) } catch (e: Exception) { } }
                SButton(L.t("Turn off"), danger = true) {
                    try { ctx.contentResolver.releasePersistableUriPermission(android.net.Uri.parse(autoDir), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (e: Exception) { }
                    prefs.put(PreferenceKeys.AUTO_BACKUP_DIR, "")
                }
            }
        }
        if (autoDir.isNotBlank()) SChoice(L.t("Backup files"), listOf("one" to L.t("Replace the last one"), "week" to L.t("Keep the last 7")), prefs.s(PreferenceKeys.AUTO_BACKUP_KEEP, "one"),
            L.t("Replace the last one keeps a single file, overwritten each day. Keep the last 7 adds one a day and removes the oldest")) { prefs.put(PreferenceKeys.AUTO_BACKUP_KEEP, it) }
    }
    val cf = java.io.File(ctx.filesDir, "lastcrash.txt")
    var rep by remember { mutableStateOf(if (cf.exists()) cf.readText() else "") }
    // a report from before the last update (older reports have no version line, or another version's): it may well be fixed already
    val oldRep = rep.isNotBlank() && !rep.startsWith("Horizon Nav ${BuildConfig.VERSION_NAME} ")
    if (rep.isNotBlank()) SGroup(L.t("Problem report"), footer = if (oldRep) L.t("This is from an older version of the app, before your last update, so it may already be fixed. Clear it, and send a photo if it comes back.") else L.t("The app closed unexpectedly last time. Send a photo of this so it can be fixed.")) {
        Text(rep.take(900), color = LocalVw.current.text, fontSize = 10.sp, modifier = Modifier.padding(vertical = 6.dp))
        // sent the same way as Feedback (the report includes this crash and the unit's details)
        SItem(L.t("This crash"), L.t("Sends it with your unit's details, the same as Feedback")) {
            SButton(L.t("Send report"), primary = true) { feedback = true }
            SButton(L.t("Clear")) { cf.delete(); rep = "" }
        }
    }
}

/** Readable name of a country code ("UK", "Norway"...). */
internal fun countryName(cc: String): String = when (cc.uppercase()) {
    "GB" -> "UK"; "US" -> "US"; "" -> ""
    else -> java.util.Locale("", cc).getDisplayCountry(java.util.Locale.UK).ifBlank { cc }
}

/** Search limited to the country you're in (followed as you travel) or anywhere. */
internal fun searchCountryOptions(engine: NavEngine): List<Pair<String, String>> {
    val here = engine.detectedCountry
    return listOf("auto" to (if (here.isNotBlank()) "${countryName(here)} only" else L.t("My country only")), "" to L.t("Anywhere"))
}

internal fun searchCountryValue(prefs: Prefs): String = if (prefs.s(PreferenceKeys.COUNTRY, "auto").isBlank()) "" else "auto"

/**
 * Feedback: say what happened in a line or two, then send it as a GitHub issue (the browser opens with it filled in) or copy it to
 * paste anywhere (Reddit, a message). Either way the app version, unit, main settings and the last crash go with it.
 */
@Composable
private fun FeedbackDialog(engine: NavEngine, onClose: () -> Unit) {
    val c = LocalVw.current
    val ctx = LocalContext.current
    var note by remember { mutableStateOf("") }
    // a newer version than this one? Reports from old versions are often about things already fixed, so it's offered first. The GitHub
    // build can look (the Play edition can't tell, so it only reminds)
    var newer by remember { mutableStateOf(engine.appUpdate) }
    var checked by remember { mutableStateOf(engine.appUpdate != null || !com.headunit.launcher.Updater.enabled) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!checked) {
            newer = try { withContext(Dispatchers.IO) { com.headunit.launcher.Updater.check() } } catch (e: Exception) { null }
            checked = true
        }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        // (scrolls: on a short, wide head unit screen the buttons were below the bottom of the screen and couldn't be reached, bluelions25 #329)
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(Look.PanelShape).background(c.panel).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LookDialogTitle(L.t("Feedback or a problem"), Icons.Rounded.Info)
            val nv = newer
            if (nv != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Warn.copy(alpha = 0.16f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(L.t("A newer version ({0}) is available", nv.version), color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(L.t("Please update first and see if the problem is still there before sending a report. It may already be fixed."), color = c.text, fontSize = 14.sp)
                if (engine.updateStatus.isNotBlank()) Text(engine.updateStatus, color = c.sub, fontSize = 13.sp)
                else Row { SButton(L.t("Update now"), primary = true) { if (engine.appUpdate == null) engine.appUpdate = nv; engine.installAppUpdate() } }
            } else if (!com.headunit.launcher.Updater.enabled) Text(
                L.t("Before sending, check Google Play for a newer version and see if the problem is still there."), color = c.sub, fontSize = 13.sp)
            Text(L.t("What happened, or what would you like? Where you were and what you tapped helps."), color = c.sub, fontSize = 14.sp)
            SField(note, { note = it.take(600) }, placeholder = L.t("e.g. Rerouted the wrong way near Southampton"), width = 516.dp, fill = true)
            Text(L.t("Sent with it: the app version, your head unit, the main settings, your downloaded areas and the last crash (no places or API keys)."), color = c.sub, fontSize = 13.sp)
            // (the buttons every pop-up has: the main one full width, the others under it)
            LookDialogButtons(if (newer != null) L.t("Send anyway") else L.t("Send on GitHub"), {
                    val title = note.lineSequence().firstOrNull()?.take(80)?.ifBlank { null } ?: L.t("Report from Horizon Nav {0}", com.headunit.launcher.BuildConfig.VERSION_NAME)
                    // a link has a length limit, so a very long report is cut down (Copy always has all of it)
                    val body = engine.feedbackReport(note).take(5000)
                    val url = "https://github.com/${BuildConfig.UPDATE_REPO}/issues/new?title=" + android.net.Uri.encode(title) + "&body=" + android.net.Uri.encode(body)
                    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    catch (e: Exception) { engine.toast(L.t("No browser on this unit: use Copy instead"), 3500) }
                    onClose()
                }, others = listOf(
                    L.t("Copy") to {
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText(L.t("Horizon Nav report"), engine.feedbackReport(note)))
                        engine.toast(L.t("Report copied: paste it into a message or a Reddit comment"), 3500)
                    },
                    L.t("Close") to onClose,
                ))
        }
    }
}

/**
 * "Request a language": the language wanted (and anything else) goes to GitHub as an issue, filled in, from the browser. The
 * title and the details stay in English so they can be read there; only what the person typed is theirs.
 */
@Composable
private fun LanguageRequestDialog(engine: NavEngine, onClose: () -> Unit) {
    val c = LocalVw.current
    val ctx = LocalContext.current
    var lang by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var helper by remember { mutableStateOf(false) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        // (scrolls: on a short, wide head unit screen the buttons were below the bottom of the screen and couldn't be reached, bluelions25 #329)
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(Look.PanelShape).background(c.panel).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LookDialogTitle(L.t("Request a language"), Icons.Rounded.VolumeUp)
            Text(L.t("Which language would you like Horizon Nav in? If you can speak it, say so: you could help check the wording."), color = c.sub, fontSize = 14.sp)
            SField(lang, { lang = it.take(40) }, placeholder = L.t("e.g. Swedish"), width = 516.dp, fill = true)
            SField(note, { note = it.take(400) }, placeholder = L.t("Anything else (optional)"), width = 516.dp, fill = true)
            Row(Modifier.fillMaxWidth().pressClick { helper = !helper }, verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(helper, { helper = it })
                Text(L.t("I can help check the wording"), color = c.text, fontSize = 15.sp)
            }
            Text(L.t("Opens GitHub with the request filled in: tap Submit there to send it."), color = c.sub, fontSize = 13.sp)
            LookDialogButtons(L.t("Send on GitHub"), send@{
                    val want = lang.trim()
                    if (want.isEmpty()) { engine.toast(L.t("Type the language first"), 2500); return@send }
                    val phone = java.util.Locale.getDefault()
                    val body = buildString {
                        append("**Language requested:** ").append(want).append("\n\n")
                        append("**Can help check the wording:** ").append(if (helper) "yes" else "no").append("\n\n")
                        if (note.isNotBlank()) append("**Notes:** ").append(note.trim()).append("\n\n")
                        append("---\n")
                        append("Phone language: ").append(phone.getDisplayName(java.util.Locale.ENGLISH)).append(" (").append(phone.toLanguageTag()).append(")\n")
                        append("App language: ").append(L.lang).append("\n")
                        append("Horizon Nav ").append(BuildConfig.VERSION_NAME).append("\n")
                        append("_Sent from Settings › Sound & voice › Request a language_")
                    }
                    val title = "Language request: " + want
                    val url = "https://github.com/${BuildConfig.UPDATE_REPO}/issues/new?title=" + android.net.Uri.encode(title) + "&body=" + android.net.Uri.encode(body)
                    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    catch (e: Exception) { engine.toast(L.t("No browser on this unit: use Copy instead"), 3500) }
                    onClose()
                }, others = listOf(L.t("Close") to onClose))
        }
    }
}

/**
 * Settings > Map > Colours: a small picture of each colour set (land, water, park, roads, a building and the route), tap to pick.
 * Day colours are shown; each one has its night version.
 */
@Composable
private fun MapColoursPicker(value: String, only: Set<String>? = null, onPick: (String) -> Unit) {
    val c = LocalVw.current
    // land, water, park, road, building
    val sets = listOf(
        Triple("mapbox", L.t("Mapbox"), listOf(0xFFEDEFE9, 0xFF9CCBF0, 0xFFC6E4B4, 0xFFFFFFFF, 0xFFDCDCE0)),
        Triple("horizon", L.t("Horizon"), listOf(0xFFF4F2EE, 0xFFAADAF5, 0xFFCDEBC4, 0xFFFFFFFF, 0xFFE7E5E1)),
        Triple("twilight", L.t("Twilight"), listOf(0xFFF1F0F5, 0xFFAAD4F5, 0xFFCDEBC4, 0xFFFFFFFF, 0xFFE5E3EA)),
        Triple("faded", L.t("Faded"), listOf(0xFFF1F1F1, 0xFFD9E2EA, 0xFFE2E8DE, 0xFFFFFFFF, 0xFFE6E6E6)),
        Triple("grey", L.t("Grey"), listOf(0xFFE8E8E8, 0xFFCFCFCF, 0xFFDADADA, 0xFFFFFFFF, 0xFFD4D4D4)),
        Triple("ember", L.t("Ember"), listOf(0xFFF3EEE6, 0xFFB8D0DC, 0xFFD6E4C4, 0xFFFFFFFF, 0xFFE6DDD0)),
        Triple("mono", L.t("Mono Night"), listOf(0xFFEFEFEF, 0xFFD4D4D4, 0xFFDEDEDE, 0xFFFFFFFF, 0xFFE2E2E2)),
        Triple("forest", L.t("Forest"), listOf(0xFFEEF0E6, 0xFFA8CFC8, 0xFFBCDCAE, 0xFFFFFFFF, 0xFFE0E2D4)),
        Triple("arctic", L.t("Arctic"), listOf(0xFFF2F6FA, 0xFFBFE0F5, 0xFFD8ECEA, 0xFFFFFFFF, 0xFFE4ECF4)),
        Triple("contrast", L.t("High Contrast"), listOf(0xFFFFFFFF, 0xFF7CC4F0, 0xFFB4E0A4, 0xFF222222, 0xFFD8D8D8)),
        Triple("sepia", L.t("Sepia"), listOf(0xFFEFE4CF, 0xFFC8D2C0, 0xFFD8DCB4, 0xFFFAF4E6, 0xFFE2D4B8)),
        Triple("neon", L.t("Neon"), listOf(0xFFECEBF4, 0xFFA8E4F4, 0xFFC8ECD4, 0xFFFFFFFF, 0xFFE2E0EE)),
        Triple("pastel", L.t("Pastel"), listOf(0xFFF6F3F0, 0xFFCFE4F2, 0xFFDCECD6, 0xFFFFFFFF, 0xFFECE8E6)),
        Triple("car", L.t("Match my car"), listOf(0xFF1A1424, 0xFF14182C, 0xFF232C30, 0xFF5A4A6E, 0xFF2A2240)),
        Triple("custom", L.t("Custom"), listOf(0xFF26304C, 0xFF2F6FB0, 0xFF3F7A5A, 0xFF8A93AE, 0xFFE0A84A)),
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        SItem(L.t("Colours"), L.t("Horizon: Mapbox's map in the app's own soft colours, slate blue at night. Twilight: the same with a deeper purple night. Mono Night: greys, with only the route and warnings in colour. Match my car: a hint of your car's interior lighting colour. Custom: your own colours. Day colours shown (Match my car at night); each has a night version"))
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((id, name, cols) in sets.filter { only == null || it.first in only }) {
                val sel = id == value
                Column(
                    Modifier.width(124.dp).clip(RoundedCornerShape(14.dp)).background(c.tile)
                        .border(2.dp, if (sel) c.accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { onPick(id) },
                ) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(76.dp)) {
                        val w = size.width; val h = size.height
                        fun col(i: Int) = androidx.compose.ui.graphics.Color(cols[i])
                        drawRect(col(0))
                        drawRect(col(1), topLeft = androidx.compose.ui.geometry.Offset(w * 0.68f, 0f), size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.3f))
                        drawRect(col(2), topLeft = androidx.compose.ui.geometry.Offset(w * 0.06f, h * 0.62f), size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.26f))
                        drawRect(col(4), topLeft = androidx.compose.ui.geometry.Offset(w * 0.47f, h * 0.1f), size = androidx.compose.ui.geometry.Size(w * 0.18f, h * 0.2f))
                        drawRect(col(3), topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.44f), size = androidx.compose.ui.geometry.Size(w, h * 0.12f))
                        drawRect(col(3), topLeft = androidx.compose.ui.geometry.Offset(w * 0.36f, 0f), size = androidx.compose.ui.geometry.Size(w * 0.06f, h))
                        drawRect(androidx.compose.ui.graphics.Color(0xFF2A7BE4), topLeft = androidx.compose.ui.geometry.Offset(w * 0.68f, 0f), size = androidx.compose.ui.geometry.Size(w * 0.05f, h))
                    }
                    Text(name, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
        }
    }
}


// ------------------------------------------------------------------ pictures for the choices, and the map preview

private fun androidx.compose.ui.graphics.drawscope.DrawScope.lanePicture(id: String, c: Vw) {
    val w = size.width; val h = size.height
    drawRect(Color(0xFF2A3042))
    when (id) {
        "lit" -> {
            // three lanes seen ahead, the middle one lit green
            val road = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.2f, h); lineTo(w * 0.8f, h); lineTo(w * 0.62f, 0f); lineTo(w * 0.38f, 0f); close() }
            drawPath(road, Color(0xFF596274))
            val lit = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.4f, h); lineTo(w * 0.6f, h); lineTo(w * 0.54f, 0f); lineTo(w * 0.46f, 0f); close() }
            drawPath(lit, Color(0xFF34C759).copy(alpha = 0.75f))
            for (f in listOf(0.4f, 0.6f)) drawLine(Color.White, androidx.compose.ui.geometry.Offset(w * f, h), androidx.compose.ui.geometry.Offset(w * (0.5f + (f - 0.5f) * 0.4f), 0f), 2f)
        }
        "closeup" -> {
            drawRoundRect(Color(0xFF1C2130), androidx.compose.ui.geometry.Offset(w * 0.08f, h * 0.12f), androidx.compose.ui.geometry.Size(w * 0.84f, h * 0.76f), androidx.compose.ui.geometry.CornerRadius(10f))
            for ((i, on) in listOf(false, true, true).withIndex()) {
                val x = w * (0.28f + i * 0.22f)
                drawLine(if (on) Color.White else Color(0xFF6A7184), androidx.compose.ui.geometry.Offset(x, h * 0.72f), androidx.compose.ui.geometry.Offset(x, h * 0.32f), 5f)
                drawLine(if (on) Color.White else Color(0xFF6A7184), androidx.compose.ui.geometry.Offset(x - 7f, h * 0.42f), androidx.compose.ui.geometry.Offset(x, h * 0.3f), 5f)
                drawLine(if (on) Color.White else Color(0xFF6A7184), androidx.compose.ui.geometry.Offset(x + 7f, h * 0.42f), androidx.compose.ui.geometry.Offset(x, h * 0.3f), 5f)
            }
        }
        else -> {
            // a blue gantry sign over the road
            drawRect(Color(0xFF596274), androidx.compose.ui.geometry.Offset(w * 0.3f, h * 0.55f), androidx.compose.ui.geometry.Size(w * 0.4f, h * 0.45f))
            drawRoundRect(Color(0xFF1E5BC6), androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.1f), androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.38f), androidx.compose.ui.geometry.CornerRadius(6f))
            for (i in 0..2) {
                val x = w * (0.3f + i * 0.2f)
                drawLine(if (i == 0) Color(0xFF8FB0E8) else Color.White, androidx.compose.ui.geometry.Offset(x, h * 0.42f), androidx.compose.ui.geometry.Offset(x, h * 0.18f), 4f)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.speedPicture(id: String, c: Vw) {
    val w = size.width; val h = size.height
    drawRect(Color(0xFF2A3042))
    // the cards on the left, the speed sign on the right at the chosen height
    drawRoundRect(Color(0xFF3A4256), androidx.compose.ui.geometry.Offset(w * 0.06f, h * 0.1f), androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.3f), androidx.compose.ui.geometry.CornerRadius(6f))
    drawRoundRect(Color(0xFF3A4256), androidx.compose.ui.geometry.Offset(w * 0.06f, h * 0.7f), androidx.compose.ui.geometry.Size(w * 0.5f, h * 0.22f), androidx.compose.ui.geometry.CornerRadius(6f))
    val cy = when (id) { "top" -> h * 0.24f; "middle" -> h * 0.5f; else -> h * 0.76f }
    val ctr = androidx.compose.ui.geometry.Offset(w * 0.82f, cy)
    drawCircle(Color.White, h * 0.17f, ctr)
    drawCircle(Color(0xFFE0202A), h * 0.17f, ctr, style = androidx.compose.ui.graphics.drawscope.Stroke(h * 0.05f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.locatorPicture(id: String, c: Vw) {
    val w = size.width; val h = size.height
    drawRect(Color(0xFF2A3042))
    drawRect(Color(0xFF596274), androidx.compose.ui.geometry.Offset(w * 0.38f, 0f), androidx.compose.ui.geometry.Size(w * 0.24f, h))
    val cx = w / 2; val cy = h * 0.55f
    when (id) {
        "car" -> {
            drawRoundRect(Color(0xFF3C8CFF), androidx.compose.ui.geometry.Offset(cx - 10f, cy - 18f), androidx.compose.ui.geometry.Size(20f, 36f), androidx.compose.ui.geometry.CornerRadius(7f))
            drawRoundRect(Color(0xFF1B2A44), androidx.compose.ui.geometry.Offset(cx - 7f, cy - 10f), androidx.compose.ui.geometry.Size(14f, 9f), androidx.compose.ui.geometry.CornerRadius(3f))
        }
        "custom" -> {
            drawCircle(Color(0xFF9CA4BF), 16f, androidx.compose.ui.geometry.Offset(cx, cy))
            drawCircle(Color(0xFF2A3042), 6f, androidx.compose.ui.geometry.Offset(cx, cy - 3f))
        }
        else -> {
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(cx, cy - 20f); lineTo(cx + 15f, cy + 16f); lineTo(cx, cy + 8f); lineTo(cx - 15f, cy + 16f); close() }
            if (id == "flat") drawPath(p, Color.White)
            else {
                drawPath(p, Color(0xFF3C8CFF))
                drawPath(p, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
                if (id == "model") drawCircle(Color(0x553C8CFF), 26f, androidx.compose.ui.geometry.Offset(cx, cy))
            }
        }
    }
}

/**
 * The real map at the top of the map settings pages, so every change shows as it's made. Day / Night show it in that light for a
 * moment (to check the night colours in daylight); Now, or leaving, goes back. It can't be dragged, so the map stays where it was.
 */
@Composable
private fun SettingsMapPreview(engine: NavEngine, heightDp: Int) {
    val c = LocalVw.current
    // (shared with the Custom theme's Day / Night tabs, so the preview shows the one being edited)
    var mode by PreviewLight::mode
    androidx.compose.runtime.DisposableEffect(mode) {
        engine.map.forceLight(when (mode) { "day" -> "day"; "night" -> "night"; else -> null })
        onDispose { }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { engine.previewInSettings(true); onDispose { engine.map.forceLight(null); PreviewLight.mode = "now"; engine.previewInSettings(false) } }
    Box(Modifier.fillMaxWidth().widthIn(max = 820.dp).height(heightDp.dp).padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp))) {
        MapHost(engine.map, Modifier.fillMaxSize(), cornerDp = 20)
        // (touches stop here: the preview only shows)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
        // (the label and the Day / Night / Now tabs share one row, so a long label gives way rather than running under the tabs:
        // "Podgląd na żywo" did in Polish, ChrisSantosGarage)
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(L.t("Live preview"), color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp))
        Box(Modifier.weight(1f).width(8.dp))
        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x99000000))) {
            for ((id, label) in listOf("day" to L.t("Day"), "night" to L.t("Night"), "now" to L.t("Now"))) {
                val sel = id == mode
                Box(Modifier.background(if (sel) c.accent else Color.Transparent).pressClick { mode = id }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        }
    }
}



/**
 * Live preview at the top of the Driver's display page, as the map pages preview the main map: a second,
 * small map wearing this display's own choices (colours, lettering, source, detail and the 3D switches,
 * each following Settings > Map style until picked here), at its zoom and tilt, with the turn card, route
 * timeline and mini map laid over it at their places, sizes and transparency - so the arrows and sliders
 * below can be seen working without connecting the car. The card, timeline and mini map show an example
 * turn and route (the real route when one is running), labelled as a preview like the other pages'.
 * It follows the drive live, on the cluster's own 66 ms tick: the glided position and heading the
 * engine already works out for the real display, its zoom and tilt easing, the real turn, lanes,
 * alert and limit sign - Arrow HUD included, whose waiting face is the breathing Polo and whose
 * guiding face is the real next turn, not a fixed example. The example turn and route only stand
 * in while nothing is guiding, so the sizes and places can still be adjusted parked. Day / Night /
 * Now show it in that light for a moment, as on the map pages. It lives only while this page is
 * open (the tick is this page's alone) and never touches the real driver's display, which keeps
 * following the same settings.
 */
@Composable
private fun DriverDisplayPreview(engine: NavEngine, prefs: Prefs, heightDp: Int, vehicleOnly: Boolean = false, editingStyle: String? = null) {
    val c = LocalVw.current
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf("now") }
    // the cluster's own follow tick, while this page is open and no longer: each beat
    // recomposes this preview alone, so the map glides with the drive, the breathing
    // Polo breathes and the turn, distance and alert stay the real ones - it used to
    // sit frozen between settings changes while the other pages' previews flowed
    var tick by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(66L); tick++ }
    }
    val tickNow = tick
    // guiding the real route, as the cluster reads it (its waiting face is eta == null)
    val eta = engine.eta
    val turn = engine.turn
    val guiding = eta != null
    // Arrow HUD's face in the preview follows the real state by default - guiding,
    // the real next turn; no route, the breathing Polo - and the Polo chip swaps to
    // the other face for adjusting (the Polo while guiding, the example turn parked).
    // A route starting or ending hands the face back to the real one
    var poloPreview by remember { mutableStateOf(vehicleOnly) }
    val poloFace = remember { arrayOf<Boolean?>(null) }
    // on the Vehicle page the waiting face is the preview, whatever the
    // driver's display style or route state: the vehicle is what's being set
    if (vehicleOnly) poloPreview = true
    else if (poloFace[0] != guiding) { poloFace[0] = guiding; poloPreview = !guiding }
    val previewNight = when (mode) {
        "day" -> false; "night" -> true
        else -> engine.map.lightNow == "night" || engine.map.lightNow == "dusk"
    }
    val effStyle = if (vehicleOnly) "arrow" else prefs.clusterEffectiveStyle(previewNight)
    val arrowHud = effStyle == "arrow"
    // its own map, made only when a map face actually shows (Arrow HUD and
    // the Vehicle page never draw it: it used to be created and started
    // there anyway, a third live Mapbox map behind the waiting face),
    // let go on leaving, set up as the cluster's is: MSAA 2 and the same
    // 20 fps cap, not MSAA 4 uncapped as it was
    var map by remember { mutableStateOf<MapBinding?>(null) }
    // performance profile: the preview's MSAA follows the panel profile
    // (2 in quality/balanced, off in performance); a profile change remakes
    // this preview map alone, never the panel's
    val previewSmoothing = if (prefs.perfProfilePanel() == "performance") 1 else 2
    var mapSmoothing by remember { mutableStateOf(2) }
    if (map != null && mapSmoothing != previewSmoothing) {
        try { map?.destroy() } catch (e: Throwable) { }
        map = null
    }
    if (map == null && !vehicleOnly && !arrowHud &&
        prefs.b(PreferenceKeys.CLUSTER_MAP, true)) {
        val dens = ctx.resources.displayMetrics.density
        mapSmoothing = previewSmoothing
        map = MapBinding(ctx, true, 1f, (dens * 1.3f).coerceIn(1.25f, 2.5f),
            smoothing = previewSmoothing, lean = true).apply {
            setMaxFps(20)
            setTheme("immersive")
            setFlags(prefs.b(PreferenceKeys.FLAGS_3D, true))
            val tok = MapboxRest.clean(prefs.s(PreferenceKeys.MAPBOX_TOKEN, ""))
            if (tok.isNotEmpty()) setToken(tok)
        }
    }
    androidx.compose.runtime.DisposableEffect(map) {
        val m = map
        try { m?.mapView?.onStart() } catch (e: Throwable) { }
        onDispose { try { m?.destroy() } catch (e: Throwable) { } }
    }
    // created once, then the style swaps to Arrow: pause the map whole
    // instead of leaving it drawing behind the black face
    androidx.compose.runtime.LaunchedEffect(map, arrowHud, vehicleOnly) {
        val m = map ?: return@LaunchedEffect
        try { if (arrowHud || vehicleOnly) m.carPause() else m.carResume() }
        catch (e: Throwable) { }
    }
    // where you are, glided by the engine as the real display has it (clusterState:
    // dead-reckoned between fixes, so the preview flows instead of jumping once a
    // second); else the last fix, where the map last was, or a city centre to look at
    val fix = engine.fix
    val st = engine.clusterState()
    val pos = st?.first ?: fix?.pos ?: engine.map.center() ?: run {
        val q = prefs.s(PreferenceKeys.STARTPOS, "").split(",")
        val la = q.getOrNull(0)?.toDoubleOrNull(); val lo = q.getOrNull(1)?.toDoubleOrNull()
        if (la != null && lo != null) LL(la, lo) else LL(-19.9167, -43.9345)
    }
    val bearing = st?.second ?: fix?.heading?.takeIf { it >= 0.0 } ?: 0.0
    // the route drawn: the real one while guiding, else a short made-up stretch ahead
    // of the car (only drawn here, in the preview: nothing is routed or announced
    // from it). The example is made once per place, not once per tick, so the map
    // is not handed a new route fifteen times a second while parked
    val realRouteObj = if (guiding) engine.route?.takeIf { it.pts.size > 1 } else null
    val exampleKey = "${Math.round(pos.lat * 1000)}|${Math.round(pos.lon * 1000)}|${Math.round(bearing / 15.0)}"
    val exampleRoute = remember(exampleKey) {
        val rad = Math.toRadians(bearing)
        val dLat = Math.cos(rad) / 111320.0; val dLon = Math.sin(rad) / (111320.0 * Math.cos(Math.toRadians(pos.lat)))
        (0..8).map { i ->
            val ahead = i * 220.0; val side = if (i > 4) (i - 4) * 90.0 else 0.0
            LL(pos.lat + ahead * dLat - side * dLon, pos.lon + ahead * dLon + side * dLat)
        }
    }
    val routePts = realRouteObj?.pts ?: exampleRoute
    val imp = engine.imperial
    // the destination's address for the last stretch, as the cluster shows it
    val arrivalAddr = if (prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true) &&
        (eta == null || eta.dist <= 500.0)) {
        val place = engine.arrival?.place ?: engine.dest
        val name = place?.name?.trim().orEmpty()
        val sub = place?.sub?.trim().orEmpty()
        if (name.isBlank()) "" else if (sub.isBlank() || name.contains(sub, ignoreCase = true)) name
        else "$name · $sub"
    } else ""
    // this display's style, read from the settings as the cluster reads it, applied on change only
    // the active profile, as the cluster reads it: Immersive HUD's own lite near-black map,
    // or classic's choices - switching the style above swaps the whole profile here too
    // Arrow HUD's preview is the real state whenever it is picked: guiding, the real
    // next turn with its lanes and distance; no route, the breathing Polo. The Polo
    // chip swaps to the other face for adjusting (see poloPreview above)
    val hud = effStyle == "hud"
    val detail = if (hud) "lite" else prefs.clusterEffectiveDetail()
    val clusterFull = detail == "full"
    val cols = if (hud) "hud" else prefs.clusterColours()
    val font = if (hud) "" else prefs.clusterFont()
    val noMapbox = com.headunit.launcher.Plus.free ||
        !MapboxRest.looksValid(MapboxRest.clean(prefs.s(PreferenceKeys.MAPBOX_TOKEN, "")))
    val ttKey = prefs.s(PreferenceKeys.API_KEY, "").ifBlank { BuildConfig.TOMTOM_API_KEY }.trim()
    val source = if (noMapbox) "osm" else if (hud) "mapbox" else prefs.clusterSource().let {
        if (it == "tomtom" && (ttKey.isEmpty() || ttKey.startsWith("YOUR_"))) "mapbox" else it }
    val night = previewNight
    val styleKey = "$source|$cols|$font|$detail|$night|${prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true)}|" +
        "${prefs.b(PreferenceKeys.CLUSTER_TREES, true)}|${prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)}|" +
        "${prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)}|${prefs.s(PreferenceKeys.LAMPGAP, "40")}|" +
        "${prefs.b(PreferenceKeys.CLUSTER_SUN, false)}|${prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)}|" +
        "$hud|${prefs.clusterHudColour()}|${prefs.clusterHudLamps()}|$arrowHud|" +
        (if (cols == "custom") prefs.s(PreferenceKeys.CUSTOM_BASE, "mapbox") + prefs.s(PreferenceKeys.CUSTOM_DAY, "") +
            prefs.s(PreferenceKeys.CUSTOM_NIGHT, "") + prefs.i(PreferenceKeys.CUSTOM_ROUTE_W, 100) else "")
    val applied = remember { arrayOf("") }
    if (map != null && applied[0] != styleKey) {
        applied[0] = styleKey
        try {
            map?.setMapDetail(detail)
            map?.setColours(if (cols == "custom") prefs.s(PreferenceKeys.CUSTOM_BASE, "mapbox") else cols)
            map?.setCustom(cols == "custom", prefs.s(PreferenceKeys.CUSTOM_DAY, ""),
                prefs.s(PreferenceKeys.CUSTOM_NIGHT, ""), prefs.i(PreferenceKeys.CUSTOM_ROUTE_W, 100))
            map?.setFont(font)
            // Immersive HUD in the preview too: flat 2.5D (no buildings, trees or facades;
            // lamps as the HUD's own switch stands) and the accent on route, arrow and card,
            // day and night as picked above
            val hudFlat = hud
            map?.setHudStyle(if (hudFlat) prefs.clusterHudColour() else null)
            val extras = clusterFull && prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)
            map?.setView(false, clusterFull && prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true))
            map?.treesEnabled(clusterFull && prefs.b(PreferenceKeys.CLUSTER_TREES, true))
            map?.lampsEnabled((hudFlat && prefs.clusterHudLamps()) || (clusterFull && prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)))
            if ((hudFlat && prefs.clusterHudLamps()) || (clusterFull && prefs.b(PreferenceKeys.CLUSTER_LAMPS, true))) {
                map?.setDetailMinZoom(13.5)
                map?.applyLampGap(prefs.s(PreferenceKeys.LAMPGAP, "40").toDoubleOrNull() ?: 40.0)
            }
            // terrain off, as on the real display: it occludes the location-indicator car model
            map?.setExtras(extras, extras, extras, false, false, extras, extras)
            map?.setLightOpts(MapBinding.LightOpts(sunReal = !hudFlat && prefs.b(PreferenceKeys.CLUSTER_SUN, false)))
            // as on the real display: the car model is classic's alone, the HUDs preview
            // their neon arrow whatever the switch stands at
            if (!hudFlat && !arrowHud && prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) {
                map?.setCarModel(prefs.s(PreferenceKeys.CAR_MODEL, "saloon"))
                map?.setLocator("model", "car|" + prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7") + "|" +
                    (if (prefs.b(PreferenceKeys.MODEL_GLOW, true)) "1" else "0"))
            } else map?.setLocator("arrow", if (hudFlat) prefs.clusterHudColour() else prefs.s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6"))
            val standard = hudFlat || cols != "mapbox" || font.isNotEmpty() || clusterFull ||
                prefs.clusterColoursChoice() == "follow" || prefs.clusterSourceChoice() == "follow"
            when {
                source == "osm" -> { map?.nightStyle = night; map?.recolourBase = cols != "mapbox"
                    map?.setStyleUrl(OsmStyle.json(night)) }
                source == "tomtom" -> { map?.nightStyle = night; map?.recolourBase = true
                    map?.setStyleUrl(TomTomRest.styleUrl(ttKey, night, prefs.b(PreferenceKeys.TRAFFIC, true))) }
                standard -> { map?.nightStyle = night; map?.recolourBase = false
                    map?.setLightPreset(if (night) "night" else "day"); map?.let { m2 -> m2.setStyleUrl(m2.baseStyle()) } }
                else -> map?.setStyleUrl(if (night) "mapbox://styles/mapbox/navigation-night-v1"
                    else "mapbox://styles/mapbox/navigation-day-v1")
            }
        } catch (e: Throwable) { }
    }
    // the route, destination flag, turn arrow and lane guidance, mirrored from the
    // engine as the cluster mirrors them, each applied only when it really changed
    // (identity, as there) - so a route starting, ending or rerouting shows here on
    // the next tick, and nothing is resent to the map while it stands. Arrow HUD
    // draws no map, so none of this runs while it is up; switching back catches up
    val routeApplied = remember { arrayOf<Any?>(null) }
    val destApplied = remember { arrayOf<Any?>(null) }
    val turnArrowApplied = remember { arrayOf<Any?>(null) }
    val laneMarksApplied = remember { arrayOf<Any?>(null) }
    val laneSignApplied = remember { arrayOf<Any?>(null) }
    val routeShiftApplied = remember { arrayOf<Any?>(null) }
    if (!arrowHud && map != null) try {
        if (routePts !== routeApplied[0]) {
            routeApplied[0] = routePts
            map?.setRoute(routePts, emptyList())
        }
        val destPt = if (guiding) engine.dest?.pos else routePts.lastOrNull()
        if (destPt != destApplied[0]) {
            destApplied[0] = destPt
            map?.setFlags(prefs.b(PreferenceKeys.FLAGS_3D, true))
            map?.setDest(destPt)
        }
        val turnArrow = if (guiding) engine.clusterTurnArrow else emptyList()
        if (turnArrow !== turnArrowApplied[0]) {
            turnArrowApplied[0] = turnArrow
            map?.setTurnArrow(turnArrow)
        }
        val laneMarks = if (guiding) engine.clusterLaneMarks else emptyList()
        if (laneMarks !== laneMarksApplied[0]) {
            laneMarksApplied[0] = laneMarks
            map?.setLaneBands(if (guiding) engine.clusterLaneBands else emptyList(),
                if (guiding) engine.clusterLaneDivs else emptyList())
            map?.setLanes(laneMarks)
        }
        val laneSign = if (guiding) engine.clusterLaneSign else null
        if (laneSign !== laneSignApplied[0]) {
            laneSignApplied[0] = laneSign
            map?.setLaneSign(laneSign?.first, laneSign?.second ?: emptyList())
        }
        val routeShift = if (guiding) engine.clusterRouteShift else emptyList()
        if (routeShift !== routeShiftApplied[0]) {
            routeShiftApplied[0] = routeShift
            map?.setRouteShift(routeShift)
        }
    } catch (e: Throwable) { }
    // the locator (car model and its colour, or the arrow and its colour) applied on
    // its own key, read here in composition: inside the style block above it only
    // moved when the style itself changed, so picking a car colour below left the
    // preview wearing the old paint while the main map repainted straight away
    val locatorKey = "$hud|$arrowHud|${prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)}|" +
        "${prefs.s(PreferenceKeys.CAR_MODEL, "saloon")}|${prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7")}|" +
        "${prefs.b(PreferenceKeys.MODEL_GLOW, true)}|${prefs.clusterHudColour()}|" +
        prefs.s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6")
    val locatorApplied = remember { arrayOf("") }
    if (map != null && locatorApplied[0] != locatorKey) {
        locatorApplied[0] = locatorKey
        try {
            if (!hud && !arrowHud && prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)) {
                map?.setCarModel(prefs.s(PreferenceKeys.CAR_MODEL, "saloon"))
                map?.setLocator("model", "car|" + prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7") + "|" +
                    (if (prefs.b(PreferenceKeys.MODEL_GLOW, true)) "1" else "0"))
            } else map?.setLocator("arrow", if (hud) prefs.clusterHudColour() else prefs.s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6"))
        } catch (e: Throwable) { }
    }
    // camera at this display's zoom and tilt, the car where its X/Y place puts it, moved
    // every tick on the glided position as the cluster moves it (the same sums: 15.1 with
    // a route, 14.7 without, easing out at speed and in at a turn, the tilt's progressive
    // pad, Y=-2 today's place; zoom and tilt eased at the cluster's own rates, so a
    // slider below glides the miniature the way it glides the display). Arrow HUD draws
    // no map, so the camera rests while it is up and catches up on switching back
    val userZoom = (if (hud) prefs.clusterHudZoomFine()
        else prefs.i(PreferenceKeys.CLUSTER_ZOOM_FINE, 0).coerceIn(-290, 320)) / 100.0
    val kmh = (fix?.speed ?: 0.0) * 3.6
    val speedOut = ((kmh - 50.0) / 70.0).coerceIn(0.0, 1.0) * 0.8
    val turnIn = turn?.takeIf { guiding }?.let { ((300.0 - it.dist) / 300.0).coerceIn(0.0, 1.0) * 0.7 } ?: 0.0
    val zoomTarget = ((if (guiding) 15.1 else 14.7) - speedOut + userZoom + turnIn).coerceAtMost(18.7)
    val pitchTarget = (if (hud) prefs.clusterHudPitch()
        else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)).toDouble()
    val camEase = remember { doubleArrayOf(-1.0, -1.0) }
    val arrowScaleApplied = remember { floatArrayOf(-1f) }
    val lastCamSent = remember { arrayOf<DoubleArray?>(null) }
    if (!arrowHud && map != null) try {
        camEase[0] = if (camEase[0] < 0) zoomTarget else camEase[0] + (zoomTarget - camEase[0]) * 0.05
        camEase[1] = if (camEase[1] < 0) pitchTarget else camEase[1] + (pitchTarget - camEase[1]) * 0.08
        if (kotlin.math.abs(pitchTarget - camEase[1]) < 0.05) camEase[1] = pitchTarget
        val zoom = camEase[0]
        val pitch = camEase[1]
        val basePad = 0.35 + ((pitch - 40.0) / 35.0).coerceIn(0.0, 1.0) * 0.2
        val pad = (basePad + (prefs.clusterCarYPx() + 16) / 200.0).coerceIn(0.05, 0.75)
        val sidePad = (prefs.clusterCarXPx() / 500.0).coerceIn(-0.4, 0.4)
        // idle guard, as the cluster has: parked, the tick recomposes the
        // overlays but the map is not asked to redraw the same picture
        val lc = lastCamSent[0]
        if (lc == null || kotlin.math.abs(lc[0] - pos.lat) >= 1e-7 ||
            kotlin.math.abs(lc[1] - pos.lon) >= 1e-7 ||
            kotlin.math.abs(((lc[2] - bearing + 540.0) % 360.0) - 180.0) >= 0.03 ||
            kotlin.math.abs(lc[3] - pitch) >= 0.03 || kotlin.math.abs(lc[4] - zoom) >= 0.002 ||
            kotlin.math.abs(lc[5] - pad) >= 0.0005 || kotlin.math.abs(lc[6] - sidePad) >= 0.0005) {
            lastCamSent[0] = doubleArrayOf(pos.lat, pos.lon, bearing, pitch, zoom, pad, sidePad)
            map?.setMe(pos, bearing, 0)
            map?.cameraSet(pos, bearing, pitch, zoom, pad, sidePad)
        }
        val band = when {
            zoom <= 13.0 -> prefs.i(PreferenceKeys.CLUSTER_ARROW_Z13, 55)
            zoom <= 14.0 -> prefs.i(PreferenceKeys.CLUSTER_ARROW_Z14, 70)
            zoom <= 15.0 -> prefs.i(PreferenceKeys.CLUSTER_ARROW_Z15, 85)
            zoom <= 16.0 -> prefs.i(PreferenceKeys.CLUSTER_ARROW_Z16, 100)
            else -> prefs.i(PreferenceKeys.CLUSTER_ARROW_Z17, 115)
        }.coerceIn(30, 200)
        val arrowScale = if (hud) 0.85f
            else 1.2f * prefs.i(PreferenceKeys.CAR_ARROW_SIZE, 100).coerceIn(30, 180) / 100f * band / 100f
        if (kotlin.math.abs(arrowScale - arrowScaleApplied[0]) > 0.005f) {
            arrowScaleApplied[0] = arrowScale
            map?.setArrowScale(arrowScale)
        }
    } catch (e: Throwable) { }
    // overlays in the cluster window's own units (about 1010x376 visible), shrunk by one factor to
    // fit this preview, so card, timeline and mini map keep the size they have on the real display,
    // in miniature: the smaller of the width and height factors, so nothing is stretched. (Sizes
    // below are dp/sp, so the factor is worked out in dp; the 20px arrow nudges are real cluster
    // pixels, turned into preview pixels by the same factor times this screen's density.)
    var boxW by remember { mutableIntStateOf(0) }
    var boxH by remember { mutableIntStateOf(0) }
    // the example alert pill's measured size, so its nudges clamp inside the preview
    var alertW by remember { mutableIntStateOf(0) }
    var alertH by remember { mutableIntStateOf(0) }
    val dens = LocalDensity.current.density
    // the window as it really shows on the panel: the picked size clamped
    // to the surface the car offered, as the cluster clamps it. The preview
    // box below wears exactly this proportion - it used to be a fixed
    // height whatever size was picked, so preview, sliders and panel each
    // showed a different proportion
    // the edited profile's window, not the active style's: the sliders
    // below edit that profile, so its proportion is the one to check
    val dimsStyle = editingStyle ?: effStyle
    val (winW, winH) = prefs.clusterWindowWH(dimsStyle)
    val outlineOn = prefs.clusterWindowOutline()
    val selW = if ((outlineOn || prefs.clusterMapDimsOn(dimsStyle)) && prefs.clusterMapW(dimsStyle) != 0) prefs.clusterMapW(dimsStyle) else 1010
    val selH = if ((outlineOn || prefs.clusterMapDimsOn(dimsStyle)) && prefs.clusterMapH(dimsStyle) != 0) prefs.clusterMapH(dimsStyle) else 376
    val (contX, contY) = prefs.clusterContainerXY()
    val k = if (boxW > 0 && boxH > 0)
        minOf(boxW / dens / winW.toFloat(), boxH / dens / winH.toFloat()) else 0.3f
    val nudgeK = k * dens
    fun anchorXY(anchor: String): Pair<Float, Float> = when (anchor) {
        "tl" -> 0f to 0f; "bl" -> 0f to 1f; "tr" -> 1f to 0f; "br" -> 1f to 1f
        "cb" -> 0.5f to 1f; else -> 0.5f to 0f
    }
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.fillMaxWidth()
        .widthIn(max = minOf(820f, heightDp * winW.toFloat() / winH.toFloat()).dp)
        .aspectRatio(winW.toFloat() / winH.toFloat())
        .clip(RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp))
        .background(Color(0xFF10151D))
        .onSizeChanged { boxW = it.width; boxH = it.height }) {
        if ((vehicleOnly || prefs.b(PreferenceKeys.CLUSTER_MAP, true)) && arrowHud) {
            // Arrow HUD: the real view in miniature, wearing the real state - guiding,
            // the real next turn; no route, the breathing Polo; the example turn only
            // while the Polo chip has swapped the faces for adjusting parked. Day/Night
            // above still holds the glow back by day, as on the display
            // read here, in the composition, so picking a size or tapping a 20 px arrow
            // below recomposes and the miniature moves straight away
            val arrowHudSize = prefs.clusterArrowHudWH().second
            val arrowHudW = prefs.clusterArrowHudWH().first
            val arrowHudTilt = prefs.clusterArrowHudTilt()
            val arrowHudPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PX, 0)
            val arrowHudPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PY, 0)
            val arrowDistSize = prefs.clusterArrowDistWH().second
            val arrowDistW = prefs.clusterArrowDistWH().first
            val arrowTotalW = prefs.clusterArrowTotalWH().first
            val arrowTotalH = prefs.clusterArrowTotalWH().second
            val arrowDistPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PX, 0)
            val arrowDistPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PY, 0)
            val arrowTotalPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PX, 0)
            val arrowTotalPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PY, 0)
            // the Polo's own values read here too, not inside the AndroidView update
            // below: prefs read in composition subscribe this preview to them, so
            // picking a colour (or size, angle, breath, a light) recomposes and the
            // miniature repaints straight away - read only in update, nothing here
            // knew the colour had changed and the preview kept the old paint
            val poloSize = prefs.clusterArrowPoloSize()
            val poloPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0)
            val poloPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0)
            // the colour picked, white included (it used to be swapped
            // for the model's own yellow, here and on the display)
            val poloColour = android.graphics.Color.parseColor(
                prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7"))
            val poloAngle = prefs.clusterArrowPoloAngle()
            val poloCam = prefs.clusterArrowPoloCam()
            val poloBreath = prefs.effectiveBreath()
            // the full lighting for the 3D model, read here for the same reason:
            // the fifteen fixed ids' modes and intensities, by id
            val poloLightModes = prefs.vehicleLightModes()
                .mapKeys { LightId.of(it.key) }
            val poloLightPcts = prefs.vehicleLightPcts()
                .mapKeys { LightId.of(it.key) }
            val poloLightBreath = prefs.b(
                PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, true)
            // the imported vehicle and its own profile, read here so
            // importing or removing it recomposes the preview onto it; the
            // bytes are read once per model, not on every recomposition
            val vehicleId = ImportedVehicle.modelId(prefs)
            val previewCtx = LocalContext.current
            val vehicleBytes = remember(vehicleId) {
                if (vehicleId == null) null
                else ImportedVehicle.bytes(previewCtx, prefs)
            }
            val poloLightProfile = prefs.s(
                PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE, "")
            // the waiting face picked, read here so picking another one
            // recomposes the preview onto it straight away
            val waitingFace = prefs.clusterWaitingFace(vehicleId != null,
                WaitingMedia.info(prefs) != null)
            // failure state of the two overlay faces, read before the
            // preview so a face that will not play/render falls back to
            // the phrase under its error - and only then: while the
            // video/GIF or vehicle shows, the phrase never draws behind it
            val mediaInfo = WaitingMedia.info(prefs, night)
            var mediaReason by remember(mediaInfo?.mediaId) {
                mutableStateOf<String?>(null) }
            val confirmGeneration = VehicleConfirmGate.generation
            var filamentReason by remember(vehicleId, confirmGeneration) {
                mutableStateOf<String?>(null) }
            val effectiveWaitingFace = when {
                waitingFace == "media" &&
                    (mediaInfo == null || mediaReason != null) -> "phrase"
                waitingFace == "vehicle" &&
                    (vehicleBytes == null || filamentReason != null) -> "phrase"
                else -> waitingFace
            }
            // the real next turn, read as the cluster reads it (updateArrowHud): the
            // manoeuvre, its distance and road, every lane while lane data is active,
            // the trip figures and the arrival address in the last stretch
            val realLanes = if (guiding && !poloPreview) turn?.lanes?.takeIf { it.lanes.size >= 2 }?.let { sec ->
                val anyFollow = sec.lanes.any { it.follow != null }
                fun hit(dir: String): Boolean {
                    val m = turn.maneuver.uppercase()
                    return when {
                        m.contains("U_TURN") -> dir.endsWith("U_TURN")
                        m.contains("LEFT") -> dir.contains("LEFT")
                        m.contains("RIGHT") -> dir.contains("RIGHT")
                        else -> dir == "STRAIGHT"
                    }
                }
                sec.lanes.map { lane ->
                    val active = if (anyFollow) lane.follow != null else lane.dirs.any { hit(it) }
                    lane.dirs.map { dir -> dir to (active && (if (anyFollow) dir == lane.follow else hit(dir))) } to active
                }
            } else null
            val rb = turn?.maneuver?.uppercase()?.startsWith("ROUNDABOUT") == true
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { vctx -> ClusterArrowHudView(vctx) },
                update = { v ->
                    v.setData(
                        maneuver = when {
                            poloPreview -> "STRAIGHT"
                            guiding && turn != null -> turn.maneuver
                            guiding -> "ARRIVE"
                            else -> "TURN_RIGHT"
                        },
                        distText = when {
                            poloPreview || !prefs.clusterCardTurnOn("arrow") -> ""
                            guiding && turn != null -> Geo.fmtDist(turn.dist, imp)
                            guiding && eta != null -> Geo.fmtDist(eta.dist, imp)
                            else -> "300 m"
                        },
                        roadText = when {
                            poloPreview || !prefs.clusterCardTurnOn("arrow") -> ""
                            guiding && turn != null -> listOf(
                                if (rb && turn.exit > 0) L.t("Take exit {0}", turn.exit) else "",
                                engine.roadNow.substringBefore('\n').trim()
                                    .ifBlank { turn.street.ifBlank { turn.sign } },
                                turn.laneAdvice.orEmpty(),
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            guiding -> ""
                            else -> L.t("Current road")
                        },
                        totalText = when {
                            poloPreview || !prefs.clusterCardTripOn("arrow") -> ""
                            guiding && eta != null -> try {
                                eta.arrive + " " + L.t("Arrival") + " · " + Geo.fmtDur(eta.secs)
                            } catch (e: Throwable) { "" }
                            else -> "16:32 " + L.t("Arrival") + " · 12 min"
                        },
                        totalPos = prefs.clusterArrowTotalPos(),
                        accent = android.graphics.Color.parseColor(prefs.clusterHudColour()),
                        night = night,
                        waiting = poloPreview,
                        textScale = prefs.clusterTextScale("arrow"),
                        exit = if (guiding && !poloPreview && rb) turn?.exit ?: 0 else 0,
                        clockwise = engine.roundaboutClockwise,
                        exitAngle = if (guiding && !poloPreview && rb && turn != null)
                            roundaboutTurn(turn.rbIn, turn.rbOut) else Float.NaN,
                        sides = if (guiding && !poloPreview && rb && turn != null)
                            roundaboutArms(turn.rbIn, turn.rbOut, turn.rbExits)
                            else if (guiding && !poloPreview) turn?.sides else null,
                        area = null,
                        arrowSize = arrowHudSize, arrowPx = arrowHudPx, arrowPy = arrowHudPy,
                        arrowTilt = arrowHudTilt,
                        distSize = arrowDistSize, distPx = arrowDistPx, distPy = arrowDistPy,
                        arrowW = arrowHudW, distW = arrowDistW,
                        totalW = arrowTotalW, totalH = arrowTotalH,
                        totalPx = arrowTotalPx, totalPy = arrowTotalPy,
                        addrText = when {
                            poloPreview -> ""
                            guiding -> if (arrivalAddr.isBlank()) "" else "🏁 $arrivalAddr"
                            prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true) ->
                                "🏁 " + L.t("Example address")
                            else -> ""
                        },
                        addrPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PX, 0),
                        addrPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PY, 0),
                        addrW = prefs.clusterArrowAddrWH().first,
                        addrH = prefs.clusterArrowAddrWH().second,
                        // guiding, the real lanes in the big arrow's place as on the
                        // display (none while no lane data is active); parked with the
                        // faces swapped, an example four-lane junction, so the lanes'
                        // size, place and tilt show while adjusting
                        waitingFace = effectiveWaitingFace,
                        waitingText = L.t("Start your journey"),
                        poloSize = poloSize,
                        poloPx = poloPx,
                        poloPy = poloPy,
                        poloBreath = poloBreath,
                        turnOn = prefs.clusterCardTurnOn("arrow"),
                        lanes = if (!prefs.clusterCardTurnOn("arrow")) emptyList()
                            else realLanes ?: if (guiding || poloPreview) emptyList() else listOf(
                            listOf("STRAIGHT" to false) to false,
                            listOf("STRAIGHT" to false) to false,
                            listOf("STRAIGHT" to false, "RIGHT" to true) to true,
                            listOf("RIGHT" to true) to true,
                        ),
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
            // The imported vehicle in real 3D, over the waiting message the
            // view underneath draws, and only while the vehicle is the
            // waiting face picked. It stays composed while this Arrow
            // preview is up - hidden and not rendering on the guiding face -
            // and is let go whole when the page or the style leaves. With no
            // model imported there is no Filament view at all and the neon
            // message is the face; if the model fails to render, that is
            // said over the message instead of another car appearing
            if (waitingFace == "vehicle" && vehicleId != null &&
                vehicleBytes != null &&
                filamentReason == null && !VehicleConfirmGate.open)
                key(vehicleId, confirmGeneration) {
                androidx.compose.ui.viewinterop.AndroidView(
                factory = { vctx ->
                    PoloFilamentView(vctx, vehicleBytes, vehicleId).apply {
                        onFailed = { filamentReason = it }
                    }
                },
                update = { v ->
                    v.setState(
                        active = poloPreview,
                        colour = poloColour,
                        angleDeg = poloAngle,
                        camHeight = poloCam,
                        sizePct = poloSize,
                        px = poloPx,
                        py = poloPy,
                        breathPct = poloBreath,
                        lightModes = poloLightModes,
                        lightPcts = poloLightPcts,
                        lightsBreathing = poloLightBreath,
                        lightProfileJson = poloLightProfile,
                        night = night,
                        modelBytes = vehicleBytes,
                        vehicleKey = vehicleId,
                    )
                },
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer { alpha = if (poloPreview) 1f else 0f },
                )
                }
            if (waitingFace == "vehicle" && vehicleId != null && poloPreview &&
                (vehicleBytes == null || filamentReason != null)) Box(
                Modifier.fillMaxSize().padding(bottom = 8.dp),
                contentAlignment = Alignment.BottomCenter) {
                Text(L.t("Couldn't show the imported model") +
                    (filamentReason?.let { " (" + it + ")" } ?: ""),
                    color = Color(0xFFFFB4A2), fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold)
            }
            // The imported waiting video or GIF, looping in place of the
            // phrase while it is the face picked, fitted proportionally
            // as on the display; a file that will not play is said over
            // the phrase, which returns under it
            if (waitingFace == "media" && mediaInfo != null &&
                mediaReason == null) {
                val mediaFile = remember(mediaInfo.mediaId) {
                    WaitingMedia.file(previewCtx, prefs, night) }
                if (mediaFile != null) key(mediaInfo.mediaId) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { vctx -> WaitingMediaView(vctx).apply {
                            onFailed = { mediaReason = it } } },
                        update = { v ->
                            v.setState(
                                active = poloPreview,
                                file = mediaFile,
                                kind = mediaInfo.kind,
                                key = mediaInfo.mediaId,
                                sizePct = poloSize,
                                px = poloPx,
                                py = poloPy,
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer { alpha = if (poloPreview) 1f else 0f },
                    )
                }
            }
            if (waitingFace == "media" && poloPreview &&
                (mediaInfo == null || mediaReason != null)) Box(
                Modifier.fillMaxSize().padding(bottom = 8.dp),
                contentAlignment = Alignment.BottomCenter) {
                Text(L.t("Couldn't play the imported video or GIF") +
                    (mediaReason?.let { " (" + it + ")" } ?: ""),
                    color = Color(0xFFFFB4A2), fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
        } else if (prefs.b(PreferenceKeys.CLUSTER_MAP, true)) {
            map?.let { MapHost(it, Modifier.fillMaxSize(), cornerDp = 20) }
            // (touches stop here: the preview only shows, as on the map pages)
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
            // the turn card at its place, size and transparency (the arrows below move
            // it here): guiding, the real next turn and trip figures, as the cluster's
            // card has them; parked, the example turn, so it can still be adjusted
            val (cax, cay) = anchorXY(prefs.s(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct"))
            val cardWH = if (hud) prefs.clusterHudCardWH() else prefs.clusterCardWH()
            // writing uniform by the geometric mean of width/height, the
            // layer stretch taking up the rest of each axis, as on the
            // display: same card size, text that grows with it undistorted
            val cardContent = kotlin.math.sqrt(
                cardWH.first.coerceIn(10, 200) * cardWH.second.coerceIn(10, 200) / 10000f)
            val cardScale = cardWH.second / (100f * cardContent)
            val cardWScale = cardWH.first / (100f * cardContent)
            val cardAlpha = if (hud) (100 - prefs.clusterHudAlpha()) / 100f
                else if (prefs.has(PreferenceKeys.CLUSTER_CARD_ALPHA))
                (100 - prefs.i(PreferenceKeys.CLUSTER_CARD_ALPHA, 20).coerceIn(0, 70)) / 100f
                else if (prefs.b(PreferenceKeys.GLASS, false)) 0.65f else 0.8f
            val textK = prefs.clusterTextScale(effStyle)
            // the fine card writing percent of the style in the preview,
            // as the display multiplies it; 100 until moved, no jump
            val cardTextK = prefs.clusterCardTextPct(if (hud) "hud" else "classic") / 100f
            val hudAccent = if (hud)
                Color(android.graphics.Color.parseColor(prefs.clusterHudColour())) else null
            // the HUD card wears the alert pill's model filled with the chosen colour, shaded
            // by luminance as the cluster shades it, so the preview matches the display
            val hudFill = hudAccent?.let { a ->
                val lum = 0.299f * a.red + 0.587f * a.green + 0.114f * a.blue
                val f = if (lum > 0.75f) 0.5f else if (lum > 0.55f) 0.68f else 0.88f
                Color(a.red * f, a.green * f, a.blue * f)
            }
            val splitCard = prefs.clusterCardSplit()
            val splitStyle = if (hud) "hud" else "classic"
            if (!splitCard || prefs.clusterCardTurnOn(splitStyle)) Column(
                Modifier.align(when {
                        cax == 0f && cay == 0f -> Alignment.TopStart
                        cax == 1f && cay == 0f -> Alignment.TopEnd
                        cax == 0f -> Alignment.BottomStart
                        cax == 1f -> Alignment.BottomEnd
                        cay == 0f -> Alignment.TopCenter
                        else -> Alignment.BottomCenter
                    })
                    .padding(horizontal = (10 * k).dp, vertical = (8 * k).dp)
                    .widthIn(max = (900 * k * cardContent).dp)
                    .graphicsLayer {
                        translationX = prefs.i(PreferenceKeys.CLUSTER_CARD_PX, 0) * nudgeK
                        translationY = prefs.i(PreferenceKeys.CLUSTER_CARD_PY, 0) * nudgeK
                        // each percent stretches the whole card on its own axis, as
                        // on the display (height was the writing's size alone there,
                        // compensated sideways, and read as no change)
                        // no 2x cap here: at extreme percents the stretch left
                        // for this layer is up to 4.47 (200x10), and capping it
                        // shrank the card on the glass below the picked width
                        scaleX = cardWScale.coerceIn(0.05f, 4.5f)
                        scaleY = cardScale.coerceIn(0.05f, 4.5f)
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .clip(RoundedCornerShape(((if (hudFill != null) 18 else 14) * k).dp))
                    .background((hudFill ?: Color(0xFF0C1119)).copy(alpha = cardAlpha))
                    .border(1.dp, Color.White.copy(alpha = 0.22f),
                        RoundedCornerShape(((if (hudFill != null) 18 else 14) * k).dp)),
            ) {
                if (!guiding || turn != null) Row(Modifier.background((hudFill ?: Color(0xFF0E5F54))
                        .copy(alpha = (cardAlpha + 0.05f).coerceAtMost(1f)))
                    .padding(horizontal = (12 * k * cardContent).dp, vertical = (7 * k * cardContent).dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (guiding && turn != null) ManeuverArrow(turn.maneuver,
                        Geo.maneuverAngle(turn.maneuver), Modifier.size((26 * k * cardContent).dp),
                        roundaboutExit = turn.exit,
                        roundaboutClockwise = engine.roundaboutClockwise,
                        exitAngle = roundaboutTurn(turn.rbIn, turn.rbOut),
                        sides = if (turn.maneuver.startsWith("ROUNDABOUT", true))
                            roundaboutArms(turn.rbIn, turn.rbOut, turn.rbExits) else turn.sides)
                    else Icon(Icons.Rounded.TurnRight, null, tint = Color.White,
                        modifier = Modifier.size((26 * k * cardContent).dp))
                    Column(Modifier.padding(start = (8 * k * cardContent).dp)) {
                        Text(if (guiding && turn != null) Geo.fmtDist(turn.dist, imp) else "300 m",
                            color = Color.White, fontWeight = FontWeight.Bold,
                            fontSize = (17 * k * textK * cardContent * cardTextK).sp, maxLines = 1,
                            overflow = TextOverflow.Clip)
                        // split: no road in the card, it rides in the blue
                        // pill under the arrow (drawn below in the preview)
                        val cardRoad = if (splitCard) ""
                        else if (guiding && turn != null) listOf(
                            if (turn.maneuver.uppercase().startsWith("ROUNDABOUT") && turn.exit > 0)
                                L.t("Take exit {0}", turn.exit) else "",
                            turn.street.take(32),
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                        else L.t("Example turn")
                        if (cardRoad.isNotBlank()) Text(cardRoad,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = (13 * k * textK * cardContent * cardTextK).sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!splitCard) Text(if (guiding && eta != null) {
                    val base = try {
                        listOf(Geo.fmtDur(eta.secs), Geo.fmtDist(eta.dist, imp), eta.arrive)
                            .joinToString(" · ")
                    } catch (e: Throwable) { "" }
                    if (arrivalAddr.isBlank()) base else "$base\n🏁 $arrivalAddr"
                } else if (prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true))
                    "12 min · 8,4 km · 16:32\n🏁 " + L.t("Example address")
                    else "12 min · 8,4 km · 16:32", color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = (13 * k * textK * cardContent * cardTextK).sp, maxLines = 3,
                    modifier = Modifier.padding(horizontal = (12 * k * cardContent).dp,
                        vertical = (4 * k * cardContent).dp))
            }
            // split card's current-road pill in the preview: centred under
            // where the locator sits, as the display anchors it to the
            // arrow, wearing the style's colour as the panel pill does
            // since the colour fix (HUD accent shaded, Classic card colour);
            // size follows its stepper
            if (splitCard && prefs.clusterRoadPillOn(splitStyle)) Box(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = (64 * k).dp),
                contentAlignment = Alignment.Center) {
                val roadPct = prefs.clusterRoadPillSize(splitStyle) / 100f
                Text(if (guiding) engine.roadNow.substringBefore('\n').trim()
                        .ifBlank { L.t("Current road") } else L.t("Current road"),
                    color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = (14 * k * roadPct).sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(hudFill ?: Color(turnCardColourInt(prefs,
                            engine.detectedCountry, engine.onMotorway)))
                        .padding(horizontal = (16 * k * roadPct).dp,
                            vertical = (6 * k * roadPct).dp))
            }
            // split card's arrival pill in the preview, bottom centre, its own
            // size and nudges, as on the display
            if (splitCard && prefs.clusterCardTripOn(splitStyle)) {
                val tripWH = if (hud) prefs.clusterHudCardTripWH() else prefs.clusterCardTripWH()
                val tripContent = kotlin.math.sqrt(
                    tripWH.first.coerceIn(10, 200) * tripWH.second.coerceIn(10, 200) / 10000f)
                Box(Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = (10 * k).dp, vertical = (8 * k).dp)
                    .widthIn(max = (900 * k * tripContent).dp)
                    .graphicsLayer {
                        translationX = prefs.i(
                            if (hud) PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PX
                            else PreferenceKeys.CLUSTER_CARD_TRIP_PX, 0) * nudgeK
                        translationY = prefs.i(
                            if (hud) PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PY
                            else PreferenceKeys.CLUSTER_CARD_TRIP_PY, 0) * nudgeK
                        scaleX = (tripWH.first / (100f * tripContent)).coerceIn(0.05f, 4.5f)
                        scaleY = (tripWH.second / (100f * tripContent)).coerceIn(0.05f, 4.5f)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape((24 * k).dp))
                    .background((hudFill ?: Color(0xFF0C1119)).copy(alpha = cardAlpha))
                    .border(1.dp, (hudAccent ?: Color.White).copy(alpha = 0.35f),
                        RoundedCornerShape((24 * k).dp))
                    .padding(horizontal = (16 * k * tripContent).dp,
                        vertical = (7 * k * tripContent).dp),
                    contentAlignment = Alignment.Center) {
                    Text(if (guiding && eta != null) {
                        val base = try {
                            eta.arrive + " " + L.t("Arrival") + " · " + Geo.fmtDur(eta.secs)
                        } catch (e: Throwable) { "" }
                        if (arrivalAddr.isBlank()) base else "$base\n🏁 $arrivalAddr"
                    } else "16:32 " + L.t("Arrival") + " · 12 min",
                        color = Color.White, fontWeight = FontWeight.Bold,
                        fontSize = (13 * k * textK * tripContent * cardTextK).sp, maxLines = 3)
                }
            }
            // the route timeline and mini map: the real views, with the real route in
            // them while guiding (traffic, events and progress as the cluster's have
            // them), the example route while parked
            if (prefs.clusterShowsTimeline()) {
                val (tax, tay) = anchorXY(prefs.s(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb"))
                // the real view at its real size, shrunk whole by k: its insides are drawn in dp,
                // so a smaller layout size would leave the car, discs and track full-size inside
                Box(Modifier.align(when {
                        tax == 0f && tay == 0f -> Alignment.TopStart
                        tax == 1f && tay == 0f -> Alignment.TopEnd
                        tax == 0f -> Alignment.BottomStart
                        tax == 1f -> Alignment.BottomEnd
                        tay == 0f -> Alignment.TopCenter
                        else -> Alignment.BottomCenter
                    })
                    .padding(horizontal = (10 * k).dp, vertical = (8 * k).dp)
                    .graphicsLayer {
                        // pixels once folded in; before that, the legacy percents at AID scale
                        translationX = (if (prefs.has(PreferenceKeys.CLUSTER_TIMELINE_PX))
                            prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PX, 0).toFloat()
                            else prefs.i(PreferenceKeys.CLUSTER_TIMELINE_DX, 0).coerceIn(-50, 50) / 100f * 1010f) * nudgeK
                        translationY = (if (prefs.has(PreferenceKeys.CLUSTER_TIMELINE_PY))
                            prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PY, 0).toFloat()
                            else prefs.i(PreferenceKeys.CLUSTER_TIMELINE_DY, 0).coerceIn(-100, 100) / 100f * 376f) * nudgeK
                    }
                    .size((320 * k * (if (hud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).first / 100f).dp,
                        (44 * k * (if (hud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).second / 100f).dp)) {
                // traffic per stretch, binned once per route as the cluster bins it
                val tlLevels = remember(realRouteObj) {
                    val r = realRouteObj
                    if (r == null) null else {
                        val len = maxOf(1.0, r.len)
                        val bins = 120
                        val levels = IntArray(bins)
                        for (i in r.sev.indices) {
                            if (i + 1 >= r.cum.size) break
                            val b0 = ((r.cum[i] / len) * bins).toInt().coerceIn(0, bins - 1)
                            val b1 = ((r.cum[i + 1] / len) * bins).toInt().coerceIn(b0, bins - 1)
                            for (b in b0..b1) if (r.sev[i] > levels[b]) levels[b] = r.sev[i]
                        }
                        levels
                    }
                }
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { vctx -> ClusterTimelineView(vctx) },
                    update = { v ->
                        val r = realRouteObj
                        if (r != null && tlLevels != null) {
                            val len = maxOf(1.0, r.len)
                            v.levels = tlLevels
                            v.events = engine.barEvents.map {
                                ((it.off / len).coerceIn(0.0, 1.0).toFloat()) to it.kind }
                            v.frac = (engine.barProgress / len).coerceIn(0.0, 1.0).toFloat()
                        } else {
                            v.levels = intArrayOf(0, 0, 1, 0, 2, 0, 0, 1, 0, 0)
                            v.events = listOf(0.45f to "camera", 0.72f to "hazard")
                            v.frac = 0.32f
                        }
                        v.night = night
                        v.accent = if (hud)
                            android.graphics.Color.parseColor(prefs.clusterHudColour()) else 0
                        v.bgAlpha = if (hud) (100 - prefs.clusterHudAlpha()) * 255 / 100
                            else if (prefs.has(PreferenceKeys.CLUSTER_TIMELINE_ALPHA))
                            (100 - prefs.i(PreferenceKeys.CLUSTER_TIMELINE_ALPHA, 24).coerceIn(0, 70)) * 255 / 100 else -1
                        v.invalidate()
                    },
                    modifier = Modifier.requiredSize(320.dp, 44.dp)
                        .graphicsLayer {
                            scaleX = k * (if (hud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).first / 100f
                            scaleY = k * (if (hud) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()).second / 100f
                            transformOrigin = TransformOrigin(0f, 0f) },
                )
                }
            }
            if (prefs.clusterShowsMiniMap()) {
                val (max_, may) = anchorXY(prefs.s(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, "tr"))
                Box(Modifier.align(when {
                        max_ == 0f && may == 0f -> Alignment.TopStart
                        max_ == 1f -> Alignment.TopEnd
                        max_ == 0f -> Alignment.BottomStart
                        else -> Alignment.BottomEnd
                    })
                    .padding((10 * k).dp)
                    .graphicsLayer {
                        translationX = prefs.i(PreferenceKeys.CLUSTER_MINI_PX, 0) * nudgeK
                        translationY = prefs.i(PreferenceKeys.CLUSTER_MINI_PY, 0) * nudgeK
                    }
                    .size((132 * k * (if (hud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).first / 100f).dp,
                        (132 * k * (if (hud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).second / 100f).dp)) {
                // the real route sampled once per route, as the cluster samples it
                // (at most ~240 points, worst traffic in each sampled stretch)
                val miniSample = remember(realRouteObj) {
                    val r = realRouteObj
                    if (r == null) null else {
                        val len = maxOf(1.0, r.len)
                        val step = maxOf(1, r.pts.size / 240)
                        val pts = ArrayList<LL>(); val cum = ArrayList<Float>()
                        val sev = ArrayList<Int>()
                        var i = 0
                        while (i < r.pts.size) {
                            pts.add(r.pts[i])
                            cum.add(((r.cum.getOrElse(i) { len }) / len)
                                .coerceIn(0.0, 1.0).toFloat())
                            i += step
                        }
                        if (pts.last() !== r.pts.last()) { pts.add(r.pts.last()); cum.add(1f) }
                        var from = 0
                        for (k2 in 1 until pts.size) {
                            val to = minOf(r.pts.size - 1, from + step)
                            var worst = 0
                            for (j in from until to) if (j < r.sev.size && r.sev[j] > worst)
                                worst = r.sev[j]
                            sev.add(worst); from = to
                        }
                        Triple(pts as List<LL>, cum.toFloatArray(), sev.toIntArray())
                    }
                }
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { vctx -> ClusterMiniMapView(vctx) },
                    update = { v ->
                        val r = realRouteObj
                        if (r != null && miniSample != null) {
                            v.pts = miniSample.first
                            v.cumFrac = miniSample.second
                            v.sev = miniSample.third
                            v.frac = (engine.barProgress / maxOf(1.0, r.len))
                                .coerceIn(0.0, 1.0).toFloat()
                            v.heading = fix?.heading ?: -999.0
                        } else {
                            v.pts = routePts
                            v.cumFrac = FloatArray(routePts.size) { i ->
                                if (routePts.size > 1) i.toFloat() / (routePts.size - 1) else 0f }
                            v.sev = IntArray(maxOf(0, routePts.size - 1)) { if (it == 3) 1 else 0 }
                            v.frac = 0.32f; v.heading = bearing
                        }
                        v.night = night
                        v.accent = if (hud)
                            android.graphics.Color.parseColor(prefs.clusterHudColour()) else 0
                        v.bgAlpha = if (hud) (100 - prefs.clusterHudAlpha()) * 255 / 100
                            else if (prefs.has(PreferenceKeys.CLUSTER_MINI_ALPHA))
                            (100 - prefs.i(PreferenceKeys.CLUSTER_MINI_ALPHA, 24).coerceIn(0, 70)) * 255 / 100 else -1
                        v.invalidate()
                    },
                    modifier = Modifier.requiredSize(132.dp)
                        .graphicsLayer {
                            scaleX = k * (if (hud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).first / 100f
                            scaleY = k * (if (hud) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()).second / 100f
                            transformOrigin = TransformOrigin(0f, 0f) },
                )
                }
            }
        }
        // the speed limit sign, bottom left as on the display and nudged from there
        // by the same 20 px arrows (held inside the preview, as the display holds it
        // inside the visible area), in every style: the real limit when one is known
        // (pulsing over it, dimmed while estimated, as on the display), else the
        // example 50, so its place and size can still be adjusted parked
        if (!vehicleOnly && prefs.b(PreferenceKeys.CLUSTER_MAP, true) && prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) Box(
            Modifier.align(Alignment.BottomStart).padding(horizontal = (10 * k).dp, vertical = (8 * k).dp)
                .graphicsLayer {
                    val signPx = 56f * k * dens
                    translationX = (prefs.i(PreferenceKeys.CLUSTER_LIMIT_PX, 0) * nudgeK)
                        .coerceIn(-10f * k * dens,
                            maxOf(-10f * k * dens, boxW - 10f * k * dens - signPx))
                    translationY = (prefs.i(PreferenceKeys.CLUSTER_LIMIT_PY, 0) * nudgeK)
                        .coerceIn(-maxOf(0f, boxH - 8f * k * dens - signPx), 8f * k * dens)
                }
                .size((56 * k * (if (hud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).first / 100f).dp,
                    (56 * k * (if (hud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).second / 100f).dp)
                .graphicsLayer {
                    // over the limit it pulses, on the tick, as on the display;
                    // an estimated limit sits dimmed
                    val over = engine.speedLimit != null && engine.overLimit
                    val pulse = if (over) 1f + 0.07f *
                        kotlin.math.sin(tickNow * 66.0 / 1000.0 * Math.PI * 2).toFloat() else 1f
                    scaleX = pulse; scaleY = pulse
                    alpha = if (engine.speedLimit != null && engine.limitEstimated) 0.65f else 1f
                }
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color.White)
                .border((9 * k).dp, Color(0xFFD91B1B), androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center) {
            Text(engine.speedLimit?.takeIf { it > 0.0 }?.let {
                (Math.round(it * (if (imp) 2.23694 else 3.6) / 5.0) * 5).toInt().toString()
            } ?: "50", color = Color(0xFF111111), fontWeight = FontWeight.Bold,
                // grows with the sign, but never past its picked height: at
                // 200x10 the geometric mean alone overflowed the short sign
                fontSize = (24 * k * (if (hud) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()).let {
                    minOf(kotlin.math.sqrt(it.first.coerceIn(10, 200) * it.second.coerceIn(10, 200) / 10000f),
                        it.second.coerceIn(10, 200) / 100f) }).sp, maxLines = 1)
        }
        // the alert banners, centred under the turn card as on the display (at the top
        // in Arrow HUD, where there is no card), nudged from there by the same 20 px
        // arrows and held inside the preview, in every style: the real alerts while
        // any stand, else the example, so their place, size, colour and way of going
        // away can be checked parked. The example wears the new banner's look with
        // its bar part-way down, a second example under it in pile mode, and its
        // distance follows the way picked: half the "show from" distance with the
        // bar at half in By distance, a live-looking 320 m otherwise
        if (!vehicleOnly && prefs.b(PreferenceKeys.CLUSTER_MAP, true) && prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)) {
            val byKind = prefs.b(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true)
            val picked = Color(android.graphics.Color.parseColor(prefs.clusterAlertColour())).let { a ->
                val lum = 0.299f * a.red + 0.587f * a.green + 0.114f * a.blue
                val f = if (lum > 0.75f) 0.5f else if (lum > 0.55f) 0.68f else 0.88f
                Color(a.red * f, a.green * f, a.blue * f)
            }
            // the app banner's own dark fill at its own alpha, as on the display:
            // the card transparency no longer washes the alert banner pale
            val alertAlpha = 0xF2 / 255f
            val alWH = if (hud || arrowHud) prefs.clusterHudAlertWH() else prefs.clusterAlertWH()
            val alertContent = kotlin.math.sqrt(
                alWH.let { it.first.coerceIn(10, 200) * it.second.coerceIn(10, 200) / 10000f })
            val alertTextSp = when (prefs.clusterText(effStyle)) {
                -1 -> 14f; 1 -> 22f; 2 -> 28f; else -> 18f }
            val alertTopDp = if (arrowHud) 8f * k else 84f * k
            val dismiss = prefs.s(PreferenceKeys.ALERT_DISMISS, "time")
            val distM = ((prefs.i(PreferenceKeys.ALERT_DIST_M, 500).coerceIn(100, 1500) + 25) / 50 * 50)
                .coerceIn(100, 1500)
            val pile = prefs.s(PreferenceKeys.ALERT_STACK, "queue") == "pile"
            val realAlerts = engine.alerts
            val desired: List<AlertInfo>
            var badge: Int
            if (realAlerts.isNotEmpty()) {
                desired = realAlerts.take(3)
                badge = engine.alertHiddenCount
            } else {
                val camera = AlertInfo("camera", L.t("Speed camera ahead") + " · " +
                    if (dismiss == "dist") "${distM / 2} m" else "320 m").apply {
                    progressFrac = if (dismiss == "dist") 0.5f else 0.6f }
                desired = if (pile) listOf(camera,
                    AlertInfo("bend", L.t("Take it at {0}", "60 km/h") + " · 450 m").apply {
                        progressFrac = 0.75f })
                    else listOf(camera)
                badge = if (pile) 0 else 2
            }
            // as many as the window's free height holds, as on the display: the
            // rest join the badge instead of covering what is under them
            val bannerBaseH = alertTextSp * 5.1f
            val bannerVisH = bannerBaseH * alWH.second.coerceIn(10, 200) / 100f
            val maxFit = ((winH - (if (arrowHud) 8f else 84f)) / (bannerVisH + 8f))
                .toInt().coerceIn(1, if (arrowHud) 2 else 3)
            val shownAlerts = desired.take(maxFit)
            badge += desired.size - shownAlerts.size
            Column(Modifier.align(Alignment.TopCenter)
                .padding(top = alertTopDp.dp)
                .onSizeChanged { alertW = it.width; alertH = it.height }
                .graphicsLayer {
                    // held inside by the size on the glass: the banners below are
                    // stretched whole by their width/height percents, so the clamp
                    // room shrinks by that stretch, as on the display
                    val visW = alertW * alWH.first / (100f * alertContent)
                    val visH = alertH * alWH.second / (100f * alertContent)
                    translationX = (prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0) * nudgeK)
                        .coerceIn(-maxOf(0f, (boxW - visW) / 2f), maxOf(0f, (boxW - visW) / 2f))
                    translationY = (prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0) * nudgeK)
                        .coerceIn(-alertTopDp * dens,
                            maxOf(-alertTopDp * dens, boxH - alertTopDp * dens - visH))
                }
                .graphicsLayer {
                    // writing uniform by the geometric mean, stretch taking
                    // up the rest of each axis, as on the display; no 2x cap:
                    // extreme percents need up to 4.47 of stretch here
                    scaleX = (alWH.first / (100f * alertContent)).coerceIn(0.05f, 4.5f)
                    scaleY = (alWH.second / (100f * alertContent)).coerceIn(0.05f, 4.5f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
                verticalArrangement = Arrangement.spacedBy((8 * k).dp)) {
                for ((index, a) in shownAlerts.withIndex()) {
                    val accent = if (byKind) alertColor(a.kind) else picked
                    val edgeCol = if (!byKind && hud)
                        Color(android.graphics.Color.parseColor(prefs.clusterHudColour())) else accent
                    val shape = RoundedCornerShape((24 * k * alertContent).dp)
                    Box(Modifier.align(Alignment.CenterHorizontally)
                        .widthIn(max = (minOf(460f, (winW - 16).toFloat()) * k * alertContent).dp)
                        .height((bannerBaseH * k * alertContent).dp)
                        .clip(shape)
                        .background(Color(0xFF121922).copy(alpha = alertAlpha))
                        .border((2.5f * k * alertContent).dp, edgeCol, shape)) {
                        Column(Modifier.fillMaxHeight()) {
                            Row(Modifier.weight(1f)
                                .padding(start = (12 * k * alertContent).dp,
                                    end = (18 * k * alertContent).dp,
                                    top = (8 * k * alertContent).dp,
                                    bottom = (4 * k * alertContent).dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                AlertSign(a, ((bannerBaseH - 34f) * k * alertContent).dp)
                                Column(Modifier
                                    .padding(start = (12 * k * alertContent).dp,
                                        end = if (index == 0 && badge > 0)
                                            (54 * k * alertContent).dp else 0.dp)) {
                                    Text(alertLabel(a.kind), color = accent,
                                        fontSize = (alertTextSp * 1.22f * 0.61f * k * alertContent).sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    // a live distance on the end is never cut: the
                                    // words before it ellipsize, the unit stays
                                    val shownText = if (realAlerts.isNotEmpty())
                                        alertDisplayText(a, imp) else a.text
                                    val cut = shownText.lastIndexOf(" · ")
                                    if (cut > 0 && shownText.substring(cut).any { it.isDigit() })
                                        Row {
                                            Text(shownText.substring(0, cut), color = Color.White,
                                                fontSize = (alertTextSp * 1.22f * k * alertContent).sp,
                                                fontWeight = FontWeight.Bold, maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false))
                                            Text(shownText.substring(cut), color = Color.White,
                                                fontSize = (alertTextSp * 1.22f * k * alertContent).sp,
                                                fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    else Text(shownText, color = Color.White,
                                        fontSize = (alertTextSp * 1.22f * k * alertContent).sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    if (a.sub.isNotBlank()) Text(a.sub, color = Color(0xFF9FB0C2),
                                        fontSize = (alertTextSp * 1.22f * 0.72f * k * alertContent).sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // the bar along the bottom: the share still to go
                            Box(Modifier.fillMaxWidth()
                                .height((4 * k * alertContent).dp)
                                .background(Color.White.copy(alpha = 0.12f))) {
                                Box(Modifier.fillMaxWidth(a.progressFrac.coerceIn(0f, 1f))
                                    .fillMaxHeight().background(accent))
                            }
                        }
                        if (index == 0 && badge > 0) {
                            val lum = 0.299f * accent.red + 0.587f * accent.green +
                                0.114f * accent.blue
                            Box(Modifier.align(Alignment.TopEnd)
                                .padding((8 * k * alertContent).dp)
                                .clip(RoundedCornerShape(50)).background(accent)
                                .padding(horizontal = (8 * k * alertContent).dp,
                                    vertical = (2 * k * alertContent).dp)) {
                                Text("+$badge",
                                    color = if (lum > 0.6f) Color(0xFF111111) else Color.White,
                                    fontSize = (alertTextSp * 1.22f * 0.72f * k * alertContent).sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(L.t("Live preview"), color = Color.White, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(10.dp))
                    .background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp))
            Box(Modifier.weight(1f).width(8.dp))
            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x99000000))) {
                for ((id, label) in listOf("day" to L.t("Day"), "night" to L.t("Night"), "now" to L.t("Now"))) {
                    val sel = id == mode
                    Box(Modifier.background(if (sel) c.accent else Color.Transparent)
                        .pressClick { mode = id }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text(label, color = Color.White, fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
                if (arrowHud && !vehicleOnly) Box(Modifier.background(if (poloPreview) c.accent else Color.Transparent)
                    .pressClick { poloPreview = !poloPreview }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(L.t("Vehicle"), color = Color.White, fontSize = 13.sp,
                        fontWeight = if (poloPreview) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        // the window's size and proportion, always readable while the
        // sliders move; when the car clamps the picked size to its surface
        // both numbers show, picked first, so the difference is plain
        Text((if (selW == winW && selH == winH)
                "$winW×$winH px · ${"%.2f".format(winW.toFloat() / winH.toFloat())}:1"
            else "$selW×$selH → $winW×$winH px · ${"%.2f".format(winW.toFloat() / winH.toFloat())}:1") +
            (if (outlineOn && (contX != 0 || contY != 0))
                " · x${if (contX > 0) "+" else ""}$contX y${if (contY > 0) "+" else ""}$contY"
            else ""),
            color = Color.White, fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0x99000000))
                .padding(horizontal = 10.dp, vertical = 4.dp))
        // the container's neon tube in the preview, as on the panel
        if (outlineOn) {
            val contCol = Color(android.graphics.Color.parseColor(
                prefs.clusterContainerColour()))
            Box(Modifier.fillMaxSize()
                .border(5.dp, contCol.copy(alpha = 0.33f), RoundedCornerShape(20.dp)))
            Box(Modifier.fillMaxSize()
                .border(2.dp, contCol, RoundedCornerShape(20.dp)))
        }
    }
    }
}

/** GitHub edition: a small banner at the top of the Settings list about the coming Google Play version (tap: the invitation). */
@Composable
private fun PlayBanner(c: Vw, onClick: () -> Unit) {
    val blue = if (c.dark) Color(0xFF8FB6FF) else Color(0xFF1F5FBF)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(18.dp))
            .background(blue.copy(alpha = if (c.dark) 0.14f else 0.10f)).border(1.dp, blue.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(blue.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Shop, null, tint = blue, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(L.t("Horizon Maps is coming to Google Play"), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(L.t("Tap to help test it"), color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = blue, modifier = Modifier.size(20.dp))
    }
}

/**
 * Android Auto: the turn card keeps the size it was given with its own sliders (width, height, arrow): the Overall size at that
 * moment is kept, and the card is drawn at that whatever Overall size becomes later. All three back at 100% and it follows
 * Overall size again (changing Overall size undid the turn card's own sizes each time, by email).
 */
internal fun pinTurnCard(prefs: Prefs) {
    val plain = listOf(PreferenceKeys.CAR_TURN_ARROW, PreferenceKeys.CAR_TURN_WIDTH, PreferenceKeys.CAR_TURN_HEIGHT).all { prefs.i(it, 100) == 100 }
    prefs.put(PreferenceKeys.CAR_TURN_AT_SCALE, if (plain) 0 else prefs.i(PreferenceKeys.CARSCALE, 100).coerceIn(40, 300))
}

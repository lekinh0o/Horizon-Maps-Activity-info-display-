package com.headunit.launcher.car

import android.app.Presentation
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.widget.FrameLayout
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.headunit.launcher.CarDiag
import com.headunit.launcher.Geo
import com.headunit.launcher.LL
import com.headunit.launcher.MapBinding
import com.headunit.launcher.Overpass
import com.headunit.launcher.MapboxRest
import com.headunit.launcher.NavEngine
import com.headunit.launcher.PreferenceKeys
import com.headunit.launcher.Prefs
import com.headunit.launcher.StillFrame
import com.headunit.launcher.turnCardColourInt
import com.headunit.launcher.ImportedVehicle
import com.headunit.launcher.WaitingMedia
import com.headunit.launcher.ui.WaitingMediaView
import com.headunit.launcher.ui.alertColor
import com.headunit.launcher.ui.alertDisplayText
import com.headunit.launcher.ui.alertLabel
import com.headunit.launcher.ui.PoloFilamentView
import com.headunit.launcher.ui.lighting.LightId
import kotlin.math.roundToInt

/**
 * The main car screen's engine, for the driver's display to follow (each Android Auto screen gets its own session, and they can't
 * reach each other otherwise). Null while the main car screen isn't running.
 */
object ClusterLink {
    @Volatile var engine: NavEngine? = null
    /** Day or night as the main car screen has it now (its Day / Night / phone / sun setting included); null while that screen isn't running. */
    @Volatile var dark: Boolean? = null
}

/**
 * The driver's display (the screen behind the steering wheel), on cars whose Android Auto offers it to navigation apps.
 * Android Auto only shows map tiles there, so this is just the map: Mapbox's plain 2D driving map (much lighter for the phone to
 * draw than the 3D one on the main screen), following your position, heading and route from the main car screen. It can be the
 * only Android Auto screen the app has (when the main screen is showing another app); then it shows the map where you last were.
 * Switched off in the car's Settings > Map on the driver's display.
 */
class ClusterSession : Session() {
    private var surface: ClusterSurface? = null

    override fun onCreateScreen(intent: android.content.Intent): Screen {
        val s = ClusterSurface(carContext)
        surface = s
        try { carContext.getCarService(AppManager::class.java).setSurfaceCallback(s) } catch (e: Exception) { }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) { try { s.release() } catch (e: Exception) { } }
        })
        return ClusterScreen(carContext)
    }
}

/** The driver's display only shows the map: the template is just there because Android Auto needs one. */
class ClusterScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template = NavigationTemplate.Builder()
        .setActionStrip(ActionStrip.Builder().addAction(Action.Builder().setTitle("Horizon Nav").setOnClickListener { }.build()).build())
        .build()
}

class ClusterSurface(private val carContext: CarContext) : SurfaceCallback {
    private var display: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var map: MapBinding? = null
    private val main = Handler(Looper.getMainLooper())
    private var width = 1
    private var height = 1
    private var routeShown: List<LL>? = null
    // places layer bookkeeping (see updatePois): when it last checked, fetched and tried, where
    // the shown places were fetched for, and which kinds they were fetched with
    private var poiCheckAt = 0L
    private var poiFetchAt = 0L
    private var poiTryAt = 0L
    private var poiCentre: LL? = null
    private var poiKey = ""
    private var poiShown = false
    @Volatile private var poiBusy = false
    private var dark: Boolean? = null
    private var running = false
    private var fpsView: android.widget.TextView? = null
    private var fpsLastCount = 0
    private var fpsLastAt = 0L
    /** The map needs a lifecycle to attach to (there's no activity on the driver's display): without it, it crashed the app. */
    private val owner = CarComposeOwner()
    @Volatile private var closing = false

    private val prefs: Prefs by lazy { Prefs(carContext.applicationContext) }

    /** Immersive HUD is what shows: picked itself. Arrow HUD is its own face in both
     *  states - the waiting message with no route guiding, the big arrow while
     *  guiding - and never borrows the Immersive map. Guiding is the engine's own word
     *  for it (a route, not previewing, with a destination), so a route preview or an
     *  ended route never flips the display. */
    /** Day or night as last worked out in follow() (the main car screen's word for it);
     *  null until the first tick, while the style picked by hand shows, as it always did. */
    @Volatile private var nightKnown: Boolean? = null

    /** The style this display wears now: by context when that switch is on (the day style
     *  by day, the night style by night, swapping live in follow() as the light changes),
     *  the style picked by hand otherwise. Picking which profile shows writes nothing of
     *  either, so each is exactly as it was left when its half of the day comes round. */
    private fun effStyle(): String = prefs.clusterEffectiveStyle(nightKnown)
    private fun effHud(): Boolean = effStyle() == "hud"
    private fun effArrow(): Boolean = effStyle() == "arrow"

    private fun hudShowing(): Boolean = effHud()

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        // switched off in the car's settings: nothing is drawn (Android Auto shows its own plain screen)
        if (!prefs.b(PreferenceKeys.CLUSTER_MAP, true)) return
        val s = surfaceContainer.surface ?: return
        width = surfaceContainer.width.coerceAtLeast(1); height = surfaceContainer.height.coerceAtLeast(1)
        // remember the surface the car offered: a picked window bigger
        // than it is clamped here, and the phone preview clamps the same
        // way once it knows, so both keep the panel's proportion
        if (prefs.i(PreferenceKeys.CLUSTER_SURFACE_W, 0) != width)
            prefs.put(PreferenceKeys.CLUSTER_SURFACE_W, width)
        if (prefs.i(PreferenceKeys.CLUSTER_SURFACE_H, 0) != height)
            prefs.put(PreferenceKeys.CLUSTER_SURFACE_H, height)
        val existing = display
        if (existing != null) {
            existing.surface = s
            existing.resize(width, height, surfaceContainer.dpi)
            map?.carResume()
            start()
            return
        }
        try {
            val dm = carContext.getSystemService(DisplayManager::class.java)
            val vd = dm.createVirtualDisplay("HorizonNavCluster", width, height, surfaceContainer.dpi, s, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
            display = vd
            // (kept open if the driver's display changes size, as the main car screen's is: Android would otherwise close it)
            val p = object : Presentation(carContext, vd.display) {
                override fun cancel() { if (closing) super.cancel() }
            }
            try {
                val tok = MapboxRest.clean(Prefs(p.context.applicationContext).s(PreferenceKeys.MAPBOX_TOKEN, ""))
                if (tok.isNotEmpty() && com.mapbox.common.MapboxOptions.accessToken != tok) com.mapbox.common.MapboxOptions.accessToken = tok
            } catch (e: Throwable) { }
            val dens = p.context.resources.displayMetrics.density
            // with edge smoothing: the driver's display has few pixels, and without it the edges of the buildings and roads were
            // jagged and flickered as the map moved (zoidbergdk #566). 2x is enough at this size (4x was the
            // single most cuttable GPU cost on this second map, for no visible gain over 2x)
            // pixelRatio x1.3 in quality (approved), x1.15 balanced, x1.0
            // performance, by the panel's performance profile; read here, so
            // a change applies when Android Auto reconnects. The floor moves
            // with the factor, or a low-dpi display would supersample past it
            val pf = Prefs(p.context.applicationContext).perfPanelPixelFactor()
            val m = MapBinding(p.context, true, 1f, (dens * pf).coerceIn(pf - 0.05f, 2.5f), smoothing = 2, lean = true)
            // the camera beat here is ~15/s: cap the render at 20 so the map's own animations
            // (flowing light, blinking) can't run free at 60 between camera moves, with headroom
            // over the beat so no camera update is ever dropped by the cap
            m.setMaxFps(20)
            // This display's own style choices (its menu's Map group) decide colours, lettering, map source
            // and detail, each following Settings > Map style until a value of its own is picked there
            // (follow() keeps them in step live). The chosen detail is the ceiling: the 3D detail switch
            // can only trim below it, never raise it, so this second map is never heavier than asked for.
            // Immersive HUD is a profile of its own (see PreferenceKeys.CLUSTER_VISUAL_STYLE): its
            // own flat lite map in its near-black colours and standard lettering, whatever classic is
            // set to, so making the HUD look right never means unsetting classic. follow() keeps
            // the same profile in step live, and back to classic every classic choice returns.
            val hudFlat = hudShowing()
            val clusterFull = !hudFlat && prefs.clusterEffectiveDetail() == "full"
            if (hudFlat) {
                // flat 2.5D: no buildings, trees or facades (the camera tilt gives the depth);
                // street lamps stay unless the HUD's own switch takes them off
                m.setView(false, false)
                m.treesEnabled(false)
                m.lampsEnabled(prefs.clusterHudLamps())
                if (prefs.clusterHudLamps()) {
                    m.setDetailMinZoom(13.5)
                    m.applyLampGap(prefs.s(PreferenceKeys.LAMPGAP, "40").toDoubleOrNull() ?: 40.0)
                }
                m.setExtras(false, false, false, false, false, false, false)
            } else if (clusterFull) {
                val extras = prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)
                m.setView(false, prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true))
                m.treesEnabled(prefs.b(PreferenceKeys.CLUSTER_TREES, true))
                m.lampsEnabled(prefs.b(PreferenceKeys.CLUSTER_LAMPS, true))
                // the lamps (and the road reading that places them) only show from zoom 15, but this map sits around
                // 14.7-15.8 and eases further out at speed, so they never appeared here while the main screen (zoom
                // 15.6-18.7) had them: let this map show its 3D details from further out, with the main screen's spacing
                if (prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)) {
                    m.setDetailMinZoom(13.5)
                    m.applyLampGap(prefs.s(PreferenceKeys.LAMPGAP, "40").toDoubleOrNull() ?: 40.0)
                }
                // facades, 3D landmarks, paths, street furniture and clear view together; tap-to-select stays
                // off, as on the car screen (nothing on the driver's display can be tapped). Terrain stays off
                // here, unlike the main screen's own switch: the car is a location-indicator model, which
                // Mapbox occludes by terrain, and bundling terrain into this switch buried the car (the
                // main screen never bundled it: its terrain switch defaults off)
                m.setExtras(extras, extras, extras, false, false, extras, extras)
            } else {
                m.lampsEnabled(false)
                m.setExtras(false, false, false, false, false, false, false)
            }
            // the destination flag (and stop flags), as on the main screen: the cluster never asked for them, so
            // the arrival flag was missing here while the main screen showed it
            m.setFlags(prefs.b(PreferenceKeys.FLAGS_3D, true))
            m.setTheme("immersive")
            // Immersive HUD, if picked: the accent the route, arrow and card wear (day and night
            // from the light in force, as the map's own colours do); classic otherwise
            m.setHudStyle(if (hudShowing()) prefs.clusterHudColour() else null)
            // the effective detail (the chosen ceiling, trimmed by this display's 3D switch), set before any map loads;
            // the HUD's own is lite: flat, and the map's place and transit icons stay off with it
            m.setMapDetail(if (hudFlat) "lite" else prefs.clusterEffectiveDetail())
            // colours and lettering as this display's own choices stand, read from the settings themselves:
            // copying them from the main screen's map only worked while that screen was running and showing
            // Mapbox's Standard map, so on its own (or with TomTom/OpenStreetMap there) this display fell
            // back to Mapbox's own colours and lettering whatever was picked (Twilight and Roboto included)
            val cols0 = if (hudFlat) "hud" else prefs.clusterColours()
            m.setColours(if (cols0 == "custom") prefs.s(PreferenceKeys.CUSTOM_BASE, "mapbox") else cols0)
            m.setCustom(cols0 == "custom", prefs.s(PreferenceKeys.CUSTOM_DAY, ""), prefs.s(PreferenceKeys.CUSTOM_NIGHT, ""), prefs.i(PreferenceKeys.CUSTOM_ROUTE_W, 100))
            m.setFont(if (hudFlat) "" else prefs.clusterFont())
            styleSet = ""
            // the car model / arrow is applied in follow(), as its switch changes: applied only here, turning the
            // car model off left nothing in its place until a reconnect (the arrow never came back)
            locatorApplied = null; hudSet = null; hudCardSet = null; pitchNow = -1.0; destShown = null; turnArrowShown = null; laneMarksShown = null; laneSignShown = null; routeShiftShown = null; doneShown = null
            sunSet = null; clusterStoppedSince = 0L; clusterLastDrivingAt = 0L
            camBearing = Double.NaN; orbitBearing = Double.NaN; orbitAt = 0L; orbitReturn = false
            padNow = -1.0; sidePadNow = Double.NaN; lastMeSent = null; lastCamSent = null
            // (a new card: its colour, size, arrow and words all set afresh, or it stayed hidden until the words next changed)
            arrowScaleSet = -1f; turnColSet = 0; glassSet = null; alertShown = emptyList(); alertPlaceKey = ""; barText = ""; barSize = ""; barAt = 0L
            val root = FrameLayout(p.context)
            root.addView(m.mapView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            (m.beamView.parent as? android.view.ViewGroup)?.removeView(m.beamView)
            root.addView(m.beamView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            root.addView(m.roadView, FrameLayout.LayoutParams(1, 1))
            root.addView(m.locatorView, FrameLayout.LayoutParams(1, 1))
            // the turn card, only with a route: green like the main screen's turn card (the arrow in a darker square, the distance and
            // the road), with time left · distance · arrival under it. Its place from the car's settings (Driver's display card), as the
            // car's own pictures cover different parts of the display in each car (#566). (It began at the bottom with only the trip
            // figures, where a Renault Captur's own bar hid it, joel941703-hash #430; then at the top, where a Cupra's lane picture
            // and speed sign hid it)
            val ctx = p.context
            // Translucent "glass", as the main screen's glass panels (MapTheme.glassVw): a tinted see-through
            // fill with a brighter edge and no real blur (too slow for a second map), so the map shows
            // through the card while the writing keeps full contrast. The turn row keeps the card's own
            // colour, deepening downwards as the main screen's card does; the trip row sits on dark glass.
            // How see-through follows the existing Glass panels setting (updateTripBar): glass on is lighter,
            // off is still translucent, only stronger, so the look is the same family either way.
            val cardBg = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xCC141B28.toInt(), 0xCC0C1119.toInt())).apply {
                cornerRadius = 16f * dens
                setStroke((1f * dens).toInt().coerceAtLeast(1), 0x38FFFFFF)
            }
            val turnBg = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xD9127A6C.toInt(), 0xD90E5F54.toInt()))
            val card = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                background = cardBg
                clipToOutline = true
                visibility = android.view.View.GONE
            }
            val turnRow = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                background = turnBg
                val pd = (6 * dens).toInt(); setPadding(pd, pd, (12 * dens).toInt(), pd)
            }
            fun label(bold: Boolean, cut: Boolean = true) = android.widget.TextView(ctx).apply {
                setTextColor(android.graphics.Color.WHITE)
                // a soft shadow under the writing: over a pale building showing through the glass, white
                // letters alone could wash out; the shadow keeps the edge without darkening the card
                setShadowLayer(3f * dens, 0f, 1f * dens, 0x66000000)
                if (bold) typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                maxLines = 1
                // the distance never ellipsizes: "69 ..." hid the unit when
                // the split card left it alone in the words column; it keeps
                // its whole text and the writing shrinks to fit instead
                ellipsize = if (cut) android.text.TextUtils.TruncateAt.END else null
            }
            // the turn's arrow picture, the same notched arrows as the main screen's turn card (it was a plain
            // text arrow on a darker square, GitHub #602), on a darker glass square of its own, as the main
            // screen's arrow sits on the card's deeper colour, so it reads over any map colour behind it
            val arrow = android.widget.ImageView(ctx).apply {
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                setColorFilter(android.graphics.Color.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 10f * dens; setColor(0x40000000)
                    setStroke((1f * dens).toInt().coerceAtLeast(1), 0x26FFFFFF)
                }
                val pd = (4 * dens).toInt(); setPadding(pd, pd, pd, pd)
            }
            val words = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding((8 * dens).toInt(), 0, 0, 0) }
            val dist = label(true, cut = false); val street = label(false).apply { alpha = 0.9f; maxLines = 2 }
            words.addView(dist); words.addView(street)
            val box0 = (18f * 2.1f * dens).toInt()
            turnRow.addView(arrow, android.widget.LinearLayout.LayoutParams(box0, box0)); turnRow.addView(words)
            val trip = label(true).apply {
                gravity = android.view.Gravity.CENTER; maxLines = 3
                val ph = (10 * dens).toInt(); val pv = (3 * dens).toInt(); setPadding(ph, pv, ph, pv)
            }
            // a hairline of light between the turn and the trip figures, as the glass panels' brighter edge.
            // It is the layout's divider, NOT a plain View child: a plain View with MATCH_PARENT width in a
            // wrap-content card measures at the full width on offer (View's default measure takes the whole
            // AT_MOST size), which stretched the card into a band across the whole display. The divider is
            // drawn across whatever width the words give the card and takes no part in measuring it; with
            // the turn row gone it is not drawn either, as the hairline view was hidden then.
            card.showDividers = android.widget.LinearLayout.SHOW_DIVIDER_MIDDLE
            card.dividerDrawable = android.graphics.drawable.GradientDrawable().apply {
                setColor(0x33FFFFFF)
                setSize(0, (1f * dens).toInt().coerceAtLeast(1))
            }
            card.addView(turnRow, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            card.addView(trip, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(card, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP or android.view.Gravity.START).apply { topMargin = (8 * dens).toInt() })
            // (placed again once it has its size, so the bottom setting keeps it just inside the display)
            card.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) main.post { placeCard() } }
            cardView = card; cardTurn = turnRow; cardArrow = arrow; cardDist = dist; cardStreet = street; cardTrip = trip; barDens = dens
            cardBgView = cardBg; turnBgView = turnBg
            // split card: the arrival figures in their own discreet pill at the
            // bottom, apart from the manoeuvre pill at the top (Waze-style, as
            // approved); the fused trip row above stays for the one-card look
            val tripBlockBg = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xCC141B28.toInt(), 0xCC0C1119.toInt())).apply {
                cornerRadius = 24f * dens
                setStroke((1f * dens).toInt().coerceAtLeast(1), 0x38FFFFFF)
            }
            val tripBlock = label(true).apply {
                gravity = android.view.Gravity.CENTER; maxLines = 3
                background = tripBlockBg
                val ph = (16 * dens).toInt(); val pv = (7 * dens).toInt(); setPadding(ph, pv, ph, pv)
                visibility = android.view.View.GONE
            }
            root.addView(tripBlock, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP or android.view.Gravity.START))
            tripBlock.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) main.post { placeTripBlock() } }
            tripBlockView = tripBlock; tripBlockBgView = tripBlockBg
            // the route timeline (the route bar: traffic colours, event markers and progress), only with a route and
            // only when switched on in the car's settings; placed by its own anchor, never the card's place
            val timeline = ClusterTimelineView(ctx).apply { visibility = android.view.View.GONE }
            // taller than the old thin line (36): the capsule needs room for its track, markers and flag.
            // Anchors and nudges work off the measured height, so it grows from its own edge and stays inside
            root.addView(timeline, FrameLayout.LayoutParams((320 * dens).toInt(), (44 * dens).toInt(), android.view.Gravity.TOP or android.view.Gravity.START))
            timelineView = timeline
            // the route mini map: the whole route in a corner (north up), only with a route and only when
            // switched on in the settings; added after the timeline so it sits over the map, under nothing else
            val mini = ClusterMiniMapView(ctx).apply { visibility = android.view.View.GONE }
            root.addView(mini, FrameLayout.LayoutParams((132 * dens).toInt(), (132 * dens).toInt(), android.view.Gravity.TOP or android.view.Gravity.START))
            miniView = mini; miniRoute = null; miniFrac = -1f; miniHead = -999.0
            // Arrow HUD: all black, no map, only the next change (added before the alert pill,
            // which stays over it); hidden unless that style is picked, follow() shows it
            val arrowHud = ClusterArrowHudView(ctx).apply { visibility = android.view.View.GONE }
            root.addView(arrowHud, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            arrowHudView = arrowHud; arrowModeSet = false
            // the imported vehicle in real 3D on this display (Arrow HUD, no route),
            // over the waiting message the view underneath draws; made on demand in
            // updateArrowHud when a model is imported, let go whole when a route
            // guides or the style leaves, so the one Filament Engine in the process
            // is only held while the vehicle is actually the waiting face
            vehicleRoot = root
            val vehErr = android.widget.TextView(ctx).apply {
                setTextColor(0xFFFFB4A2.toInt())
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                gravity = android.view.Gravity.CENTER
                visibility = android.view.View.GONE
            }
            root.addView(vehErr, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (8 * dens).toInt() })
            vehicleErrorView = vehErr
            // alert pop-ups (speed, cameras, hazards) as banners under the turn card, when
            // switched on in the car's settings: the main screen's own alerts, read from its
            // engine as they show there, wearing the app banner's look (sign, coloured label,
            // white text, the bar underneath counting down). Three of them stand ready: one
            // in queue mode, up to three stacked in pile mode, as the free space allows
            val banners = List(3) {
                ClusterAlertBannerView(ctx).apply { visibility = android.view.View.GONE }
            }
            for (b in banners) root.addView(b, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP or android.view.Gravity.START))
            alertViews = banners
            // the speed limit sign, bottom left of the visible area (clear of the card centre top,
            // the mini map top right and the timeline centre bottom as they come), in all three
            // styles; added last so it sits over the map and the Arrow HUD's black alike
            val limitSign = ClusterLimitSignView(ctx).apply { visibility = android.view.View.GONE }
            root.addView(limitSign, FrameLayout.LayoutParams((56 * dens).toInt(), (56 * dens).toInt(), android.view.Gravity.TOP or android.view.Gravity.START))
            limitSignView = limitSign; limitSignNum = -1; limitSignOver = false
            // the window outline, over everything: frame and size of the
            // window as it really shows, only while its switch is on
            val outline = ClusterWindowOutlineView(ctx).apply { visibility = android.view.View.GONE }
            root.addView(outline, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            outlineView = outline
            // FPS badge (Show FPS, off until picked): counts real draws of
            // this display's view tree; follow() rewrites the text once a
            // second. Still, it reads near 0 instead of inventing a number.
            val fpsBadge = android.widget.TextView(ctx).apply {
                setTextColor(android.graphics.Color.WHITE)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                textSize = 13f
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 8f * dens; setColor(0x99000000.toInt())
                }
                val ph = (8 * dens).toInt(); val pv = (3 * dens).toInt(); setPadding(ph, pv, ph, pv)
                visibility = android.view.View.GONE
            }
            root.addView(fpsBadge, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP or android.view.Gravity.END).apply {
                topMargin = (8 * dens).toInt(); rightMargin = (8 * dens).toInt()
            })
            fpsView = fpsBadge; fpsLastCount = com.headunit.launcher.ui.FpsDraws.cluster; fpsLastAt = 0L
            root.viewTreeObserver.addOnDrawListener { com.headunit.launcher.ui.FpsDraws.cluster++ }
            owner.start()
            root.setViewTreeLifecycleOwner(owner)
            root.setViewTreeSavedStateRegistryOwner(owner)
            root.setViewTreeViewModelStoreOwner(owner)
            p.setContentView(root)
            p.show()
            try { m.mapView.onStart() } catch (e: Throwable) { }
            presentation = p; map = m
            val tok = MapboxRest.clean(prefs.s(PreferenceKeys.MAPBOX_TOKEN, ""))
            if (tok.isNotEmpty()) m.setToken(tok)
            start()
        } catch (e: Exception) { android.util.Log.w("CarNav", "couldn't put the map on the driver's display", e) }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        stop()
        map?.carPause()
        display?.surface = null
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        val m = map ?: return
        CarDiag.cluster = "${width}x$height, visible ${visibleArea.left},${visibleArea.top},${visibleArea.right},${visibleArea.bottom}"
        if (visibleArea.width() <= width * 0.3 || visibleArea.height() <= height * 0.3) return
        visible = Rect(visibleArea)
        applyMapInset(m)
        placeCard(); placeTimeline(); placeMini(); placeLimitSign()
    }
    private var cardView: android.widget.LinearLayout? = null
    private var cardTurn: android.view.View? = null
    /** The card's glass fills (trip row and turn row), recoloured live in updateTripBar. */
    private var cardBgView: android.graphics.drawable.GradientDrawable? = null
    private var turnBgView: android.graphics.drawable.GradientDrawable? = null
    private var glassSet: Boolean? = null
    private var cardAlphaSet = -2

    /** A background alpha (0-255) from a transparency slider's percent (0 solid to 70, the fill's
     *  floor), or -1 while the slider was never moved and the old look stands. */
    private fun sliderAlpha(key: String): Int =
        if (prefs.has(key)) (100 - prefs.i(key, 0).coerceIn(0, 70)) * 255 / 100 else -1

    /** The glass alpha for one element: the HUD profile's own transparency while it is on (one
     *  value for card, alert, timeline and mini map), classic's slider for that element otherwise. */
    private fun glassAlpha(key: String): Int =
        if (hudShowing() || effArrow()) (100 - prefs.clusterHudAlpha()) * 255 / 100 else sliderAlpha(key)

    /** [c] at alpha [a] (0-255), its colour unchanged. */
    private fun withAlpha(c: Int, a: Int): Int = (a shl 24) or (c and 0x00FFFFFF)

    /** [c] darkened by [f] (the turn row's deeper foot, as the main screen's card deepens downwards). */
    private fun shade(c: Int, f: Float): Int {
        val r = (((c shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    private var cardArrow: android.widget.ImageView? = null
    private var cardDist: android.widget.TextView? = null
    private var cardStreet: android.widget.TextView? = null
    private var cardTrip: android.widget.TextView? = null
    /** Split card's arrival pill and its fill, apart from the manoeuvre card. */
    private var tripBlockView: android.widget.TextView? = null
    private var tripBlockBgView: android.graphics.drawable.GradientDrawable? = null
    private var timelineView: ClusterTimelineView? = null
    private var miniView: ClusterMiniMapView? = null
    /** The route the mini map's sampled points came from, and what it last drew (so it only redraws on change). */
    private var miniRoute: com.headunit.launcher.Route? = null
    private var miniFrac = -1f
    private var miniHead = -999.0
    /** The alert banners standing ready (one showing in queue mode, up to three in a pile). */
    private var alertViews: List<ClusterAlertBannerView> = emptyList()
    /** The alert nudges last placed, so a move in the menus while an alert is showing
     *  puts it again without waiting for the next alert (or laying out every tick). */
    private var alertPlacedPx = Int.MAX_VALUE
    private var alertPlacedPy = Int.MAX_VALUE
    private var alertPlacedW = -1
    private var alertPlacedH = -1
    private var limitSignView: ClusterLimitSignView? = null
    private var outlineView: ClusterWindowOutlineView? = null
    private var limitSignNum = -1
    private var limitSignOver = false
    private var limitSignPlacedPx = Int.MAX_VALUE
    private var limitSignPlacedPy = Int.MAX_VALUE
    /** Arrow HUD's black, mapless picture (the big neon arrow alone), and whether it is the
     *  style showing now, so the map and its overlays are hidden and brought back on a switch. */
    private var arrowHudView: ClusterArrowHudView? = null
    private var arrowModeSet = false
    /** The imported vehicle on this display: its Filament view (made on demand),
     *  the root it sits in, which import it wears, its bytes read once, and the
     *  import whose render failed (said over the waiting message, not retried
     *  in a loop; a new import or the toggle tries again). */
    private var vehicleRoot: FrameLayout? = null
    private var vehicleView: PoloFilamentView? = null
    private var vehicleViewId: String? = null
    private var vehicleBytes: ByteArray? = null
    private var vehicleBytesId: String? = null
    private var vehicleFailedId: String? = null
    private var vehicleErrorView: android.widget.TextView? = null
    /** The imported waiting video or GIF on this display, made on demand
     *  like the vehicle view and let go whole off the waiting face. */
    private var mediaView: WaitingMediaView? = null
    private var mediaViewId: String? = null
    private var mediaFailedId: String? = null
    /** The alerts the engine is showing now, in display order (empty: none, or switched off). */
    private var alertShown: List<com.headunit.launcher.AlertInfo> = emptyList()
    /** Ready alerts waiting behind the ones showing, for the "+N" badge. */
    private var alertHiddenShown = 0
    /** What the banners were last placed for, so a tick that changes nothing lays out nothing. */
    private var alertPlaceKey = ""
    private var barDens = 1f
    private var barText = ""
    private var barSize = ""
    /** The distance writing's picked size in dip, before fitCardDist shrinks it. */
    private var cardDistDip = 0f

    /** The distance whole or smaller, never cut: at its picked size while it
     *  fits its ceiling, shrunk just enough when a long distance ("1.234 km")
     *  or a big writing would pass it, so the unit always shows. */
    private fun fitCardDist() {
        val d = cardDist ?: return
        if (cardDistDip <= 0f || d.maxWidth <= 0) return
        val wantPx = cardDistDip * barDens
        d.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, wantPx)
        val w = d.paint.measureText(d.text?.toString().orEmpty())
        if (w > d.maxWidth)
            d.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                (wantPx * d.maxWidth / w).coerceAtLeast(wantPx * 0.4f))
    }
    private var barAt = 0L
    /** The part of the display the car shows (null: all of it), and the card's place set in the car's settings (0 top to 100 bottom). */
    private var visible: Rect? = null
    private var dimsSet = ""
    /** The area elements lay out in: the car's visible area, or the size in px the driver
     *  picked (centred in it) when set. The stream resolution itself is the car's, not ours. */
    private fun effectiveVisible(): Rect {
        val base = visible ?: Rect(0, 0, width, height)
        // custom dimensions off in the header: automatic, whatever size is stored
        val style = effStyle()
        // the display container on defines the useful area itself: its size
        // is the picked window size (the menus seed 1010x376), its offset
        // aligns it to the physical glass, and everything lays out inside
        val container = prefs.clusterWindowOutline()
        if (!container && !prefs.clusterMapDimsOn(style)) return base
        val w = prefs.clusterMapW(style); val h = prefs.clusterMapH(style)
        if (!container && w == 0 && h == 0) return base
        val ew = (if (w == 0) (if (container) 1010 else base.width()) else w)
            .coerceIn(1, width.coerceAtLeast(1))
        val eh = (if (h == 0) (if (container) 376 else base.height()) else h)
            .coerceIn(1, height.coerceAtLeast(1))
        val cx = (base.left + base.right) / 2; val cy = (base.top + base.bottom) / 2
        val (ox, oy) = if (container) prefs.clusterContainerXY() else 0 to 0
        val left = (cx - ew / 2 + ox).coerceIn(0, (width - ew).coerceAtLeast(0))
        val top = (cy - eh / 2 + oy).coerceIn(0, (height - eh).coerceAtLeast(0))
        return Rect(left, top, left + ew, top + eh)
    }
    /** A full-screen waiting face (vehicle, video/GIF) held inside the
     *  display container while it is on, the whole surface while off. */
    private fun placeInContainer(v: android.view.View) {
        val lp = v.layoutParams as? FrameLayout.LayoutParams ?: return
        if (prefs.clusterWindowOutline()) {
            val a = effectiveVisible()
            if (lp.width != a.width() || lp.height != a.height() ||
                lp.leftMargin != a.left || lp.topMargin != a.top) {
                lp.width = a.width(); lp.height = a.height()
                lp.leftMargin = a.left; lp.topMargin = a.top
                v.layoutParams = lp
            }
        } else if (lp.width != FrameLayout.LayoutParams.MATCH_PARENT ||
            lp.height != FrameLayout.LayoutParams.MATCH_PARENT ||
            lp.leftMargin != 0 || lp.topMargin != 0) {
            lp.width = FrameLayout.LayoutParams.MATCH_PARENT
            lp.height = FrameLayout.LayoutParams.MATCH_PARENT
            lp.leftMargin = 0; lp.topMargin = 0
            v.layoutParams = lp
        }
    }
    private fun applyMapInset(m: com.headunit.launcher.MapBinding) {
        val a = effectiveVisible()
        m.viewInset = Rect(a.left.coerceAtLeast(0), a.top.coerceAtLeast(0),
            (width - a.right).coerceAtLeast(0), (height - a.bottom).coerceAtLeast(0))
    }
    /** The window outline over the panel, while its switch is on: the
     *  frame of the window as it really shows (the picked size clamped to
     *  this surface), labelled with its size and proportion - and with the
     *  picked size first when the car clamped it, so the difference between
     *  the sliders and the glass is plain. */
    private fun updateWindowOutline() {
        val v = outlineView ?: return
        if (!prefs.clusterWindowOutline()) {
            if (v.visibility != android.view.View.GONE) v.visibility = android.view.View.GONE
            return
        }
        val area = effectiveVisible()
        val style = effStyle()
        val selW = if (prefs.clusterMapW(style) != 0) prefs.clusterMapW(style) else 1010
        val selH = if (prefs.clusterMapH(style) != 0) prefs.clusterMapH(style) else 376
        val (ox, oy) = prefs.clusterContainerXY()
        val at = if (ox == 0 && oy == 0) ""
            else " · x${if (ox > 0) "+" else ""}$ox y${if (oy > 0) "+" else ""}$oy"
        val label = (if (selW == area.width() && selH == area.height())
            "${area.width()}×${area.height()} px · ${"%.2f".format(area.width().toFloat() / area.height().toFloat())}:1"
        else "$selW×$selH → ${area.width()}×${area.height()} px · ${"%.2f".format(area.width().toFloat() / area.height().toFloat())}:1") + at
        if (v.visibility != android.view.View.VISIBLE) v.visibility = android.view.View.VISIBLE
        v.show(area, label, android.graphics.Color.parseColor(prefs.clusterContainerColour()))
    }
    private var cardPos = -1

    /** An anchor ("tl", "bl", "ct", "cb", "tr", "br") as (horizontal, vertical): -1 left/top, 0 centre, 1 right/bottom. */
    private fun anchorOf(key: String, def: String): Pair<Int, Int> = when (prefs.s(key, def)) {
        "tl" -> -1 to -1; "bl" -> -1 to 1; "cb" -> 0 to 1; "tr" -> 1 to -1; "br" -> 1 to 1; else -> 0 to -1
    }

    /** Puts [v] at its anchor inside the part of the display the driver can see. [pos] is the fine offset in from the
     *  anchor's edge, in percent of the room (the timeline sits right at its edge). [dx]/[dy] nudge it in
     *  percent of the visible area (the timeline); [px]/[py] nudge it in pixels (the card and the mini
     *  map, moved by the menus' arrow buttons). Either way it is clamped inside the visible area. */
    private fun placeAnchored(v: android.view.View, anchor: Pair<Int, Int>, pos: Int, dx: Int = 0, dy: Int = 0,
                              px: Int = 0, py: Int = 0) {
        val area = effectiveVisible()
        val left = area.left.coerceAtLeast(0); val right = area.right.coerceAtMost(width).coerceAtLeast(left + 1)
        val top = area.top.coerceAtLeast(0); val bottom = area.bottom.coerceAtMost(height).coerceAtLeast(top + 1)
        val gap = (8 * barDens).toInt()
        val lp = v.layoutParams as FrameLayout.LayoutParams
        // the card is stretched whole by its width/height percents (scaleX/scaleY,
        // pivots at its top-left), so anchoring and clamping use the size on the
        // glass, not the layout one; unscaled views (timeline, mini map, sign) are
        // laid out at their picked size already, scale 1, and read the same
        val visW = (v.width * v.scaleX).toInt(); val visH = (v.height * v.scaleY).toInt()
        val baseX = when (anchor.first) {
            -1 -> left + gap
            1 -> (right - gap - visW).coerceAtLeast(left)
            else -> (left + (right - left - visW) / 2).coerceAtLeast(left)
        }
        // the fine nudge (the settings, in percent of the visible area), clamped so the item stays inside it:
        // it moves the item within its place, it never changes which place is whose
        lp.leftMargin = (baseX + (right - left) * dx.coerceIn(-50, 50) / 100 + px)
            .coerceIn(left, (right - visW).coerceAtLeast(left))
        lp.rightMargin = 0
        val room = (bottom - top - 2 * gap - visH).coerceAtLeast(0)
        val baseY = if (anchor.second < 0) top + gap + room * pos / 100
            else bottom - gap - visH - room * pos / 100
        lp.topMargin = (baseY + (bottom - top) * dy.coerceIn(-100, 100) / 100 + py)
            .coerceIn(top, (bottom - visH).coerceAtLeast(top))
        v.layoutParams = lp
    }

    /** The turn card inside the part of the display the driver can see, at its anchor (centre-top as it always was),
     *  with its one up/down adjustment from that edge. The alert pill follows under it. */
    private fun placeCard() {
        val v = cardView ?: return
        try {
            val area = effectiveVisible()
            val gap = (8 * barDens).toInt()
            // width % stretches the whole card sideways (scaleX in updateTripBar,
            // pivot at its left), so the layout cap is the visible room divided by
            // that stretch: on the glass the card never passes the area, and it
            // still wraps its content inside that, never stretched empty
            val (pcW, pcH) = if (hudShowing()) prefs.clusterHudCardWH() else prefs.clusterCardWH()
            // the writing is laid out content-times bigger (updateTripBar), so
            // the layout cap grows by the same factor: unscaled, the cap bound
            // first and the card on the glass came out area/content wide -
            // raising the width percent shrank it, and the trip row wrapped
            // into the height. Scaled, the cap binds exactly where it did
            // before the writing grew, and width/height rule the glass again
            val pcContent = kotlin.math.sqrt(pcW.coerceIn(10, 200) * pcH.coerceIn(10, 200) / 10000f)
            val maxW = ((area.width() - 2 * gap) * 100 * pcContent / pcW.coerceIn(10, 200))
                .toInt().coerceAtLeast((60 * barDens * pcContent).toInt())
            cardTrip?.maxWidth = maxW
            val wordsMaxW = (maxW - (cardArrow?.width ?: 0) - (24 * barDens * pcContent).toInt())
                .coerceAtLeast((60 * barDens * pcContent).toInt())
            cardStreet?.maxWidth = wordsMaxW
            // the distance gets the same ceiling as the road: without one
            // its column was whatever the road left, and alone in the split
            // card it ellipsized its unit away
            cardDist?.maxWidth = wordsMaxW
            fitCardDist()
            val anchor = anchorOf(PreferenceKeys.CLUSTER_CARD_ANCHOR, "ct")
            // Pixels now, not percent: fold the legacy nudges into CLUSTER_CARD_PX/PY the first time the
            // card is measured, using this display's real geometry so the card does not jump. Sideways
            // was a percent of the visible width; up/down was the one percent of the visible height
            // (itself folded from the older position and nudge, if that never happened). Each axis is
            // folded only while it is still absent, so an arrow tap made before the card was ever
            // placed is kept. The legacy values are left as they are for an older backup.
            if ((!prefs.has(PreferenceKeys.CLUSTER_CARD_PX) || !prefs.has(PreferenceKeys.CLUSTER_CARD_PY)) &&
                v.height > 0 && area.width() > 0 && area.height() > 0) {
                if (!prefs.has(PreferenceKeys.CLUSTER_CARD_PX))
                    prefs.put(PreferenceKeys.CLUSTER_CARD_PX,
                        (area.width() * prefs.i(PreferenceKeys.CLUSTER_CARD_DX, 0).coerceIn(-50, 50) / 100.0).roundToInt())
                if (!prefs.has(PreferenceKeys.CLUSTER_CARD_PY)) {
                    val yPct = if (prefs.has(PreferenceKeys.CLUSTER_CARD_Y))
                        prefs.i(PreferenceKeys.CLUSTER_CARD_Y, 0).coerceIn(-100, 100).toDouble()
                    else {
                        val room = (area.height() - 2 * gap - v.height).coerceAtLeast(0)
                        val sign = if (anchor.second < 0) 1 else -1
                        prefs.i(PreferenceKeys.CLUSTER_CARD_DY, 0).coerceIn(-50, 50) +
                            sign * prefs.i(PreferenceKeys.CLUSTER_CARD_POS, 0).coerceIn(0, 100) * room.toDouble() / area.height()
                    }
                    prefs.put(PreferenceKeys.CLUSTER_CARD_PY, (area.height() * yPct / 100.0).roundToInt())
                }
            }
            placeAnchored(v, anchor, 0, px = prefs.i(PreferenceKeys.CLUSTER_CARD_PX, 0),
                py = prefs.i(PreferenceKeys.CLUSTER_CARD_PY, 0))
            placeTripBlock()
            placeAlert()
        } catch (e: Exception) { }
    }

    /** Split card's arrival pill: centre bottom to start with, nudged in pixels
     *  by its own arrows per style, clamped inside the visible area. */
    private fun placeTripBlock() {
        val v = tripBlockView ?: return
        if (v.visibility != android.view.View.VISIBLE) return
        try {
            val hud = hudShowing()
            placeAnchored(v, 0 to 1, 0,
                px = prefs.i(if (hud) PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PX else PreferenceKeys.CLUSTER_CARD_TRIP_PX, 0).coerceIn(-2000, 2000),
                py = prefs.i(if (hud) PreferenceKeys.CLUSTER_HUD_CARD_TRIP_PY else PreferenceKeys.CLUSTER_CARD_TRIP_PY, 0).coerceIn(-2000, 2000))
        } catch (e: Exception) { }
    }

    /** The route timeline at its own anchor; wider in the middle places than in the corners. */
    private fun placeTimeline() {
        val v = timelineView ?: return
        try {
            val area = effectiveVisible()
            val gap = (8 * barDens).toInt()
            val anchor = anchorOf(PreferenceKeys.CLUSTER_TIMELINE_ANCHOR, "cb")
            val (tlW, tlH) = if (hudShowing()) prefs.clusterHudTimelineWH() else prefs.clusterTimelineWH()
            val want = (((area.width() - 2 * gap) * if (anchor.first == 0) 0.8f else 0.55f) * tlW / 100).toInt()
                .coerceIn((14 * barDens).toInt(), (area.width() - 2 * gap).coerceAtLeast((14 * barDens).toInt()))
            val wantH = (44 * barDens * tlH / 100).toInt().coerceAtLeast((5 * barDens).toInt())
            val lp = v.layoutParams as FrameLayout.LayoutParams
            if (lp.width != want || lp.height != wantH) { lp.width = want; lp.height = wantH; v.layoutParams = lp }
            // Pixels now, not percent, like the card and the mini map: fold the legacy nudges
            // into CLUSTER_TIMELINE_PX/PY the first time, with this display's real geometry, so
            // the timeline does not jump. Each axis only while absent, so an arrow tap made
            // before the timeline was ever placed is kept; legacy values stay for older backups
            if ((!prefs.has(PreferenceKeys.CLUSTER_TIMELINE_PX) || !prefs.has(PreferenceKeys.CLUSTER_TIMELINE_PY)) &&
                area.width() > 0 && area.height() > 0) {
                if (!prefs.has(PreferenceKeys.CLUSTER_TIMELINE_PX))
                    prefs.put(PreferenceKeys.CLUSTER_TIMELINE_PX,
                        (area.width() * prefs.i(PreferenceKeys.CLUSTER_TIMELINE_DX, 0).coerceIn(-50, 50) / 100.0).roundToInt())
                if (!prefs.has(PreferenceKeys.CLUSTER_TIMELINE_PY))
                    prefs.put(PreferenceKeys.CLUSTER_TIMELINE_PY,
                        (area.height() * prefs.i(PreferenceKeys.CLUSTER_TIMELINE_DY, 0).coerceIn(-100, 100) / 100.0).roundToInt())
            }
            placeAnchored(v, anchor, 0, px = prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PX, 0),
                py = prefs.i(PreferenceKeys.CLUSTER_TIMELINE_PY, 0))
        } catch (e: Exception) { }
    }

    /** The route mini map in its corner of the part of the display the driver can see, nudged from
     *  that corner in pixels by the menus' arrow buttons. */
    private fun placeMini() {
        val v = miniView ?: return
        try {
            val anchor = when (prefs.s(PreferenceKeys.CLUSTER_MINIMAP_ANCHOR, "tr")) {
                "tl" -> -1 to -1; "bl" -> -1 to 1; "br" -> 1 to 1; else -> 1 to -1
            }
            val (miniW, miniH) = if (hudShowing()) prefs.clusterHudMiniWH() else prefs.clusterMiniWH()
            val lp = v.layoutParams as FrameLayout.LayoutParams
            val wantW = (132 * barDens * miniW / 100).toInt().coerceAtLeast((14 * barDens).toInt())
            val wantH = (132 * barDens * miniH / 100).toInt().coerceAtLeast((14 * barDens).toInt())
            if (lp.width != wantW || lp.height != wantH) { lp.width = wantW; lp.height = wantH; v.layoutParams = lp }
            placeAnchored(v, anchor, 0, px = prefs.i(PreferenceKeys.CLUSTER_MINI_PX, 0),
                py = prefs.i(PreferenceKeys.CLUSTER_MINI_PY, 0))
        } catch (e: Exception) { }
    }

    /** The route mini map's data, from the main screen's route: its shape (sampled down once per route, so
     *  a long route's thousands of points never reach the little canvas), traffic per sampled stretch and
     *  progress. Only with a route and the mini map in the picked route view; redrawn only when something moved. */
    private fun updateMini(e: NavEngine?, routing: Boolean) {
        val v = miniView ?: return
        val r = if (routing && prefs.clusterShowsMiniMap()) e?.route else null
        if (r == null || e == null || r.pts.size < 2) {
            if (v.visibility != android.view.View.GONE) v.visibility = android.view.View.GONE
            miniRoute = null
            return
        }
        if (r !== miniRoute) {
            miniRoute = r
            val len = maxOf(1.0, r.len)
            // at most ~240 points: plenty for a 132dp panel, and the shape survives (turns are kept by
            // sampling evenly along the route, not by dropping the ends)
            val step = maxOf(1, r.pts.size / 240)
            val pts = ArrayList<LL>(); val cum = ArrayList<Float>(); val sev = ArrayList<Int>()
            var i = 0
            while (i < r.pts.size) {
                pts.add(r.pts[i])
                cum.add(((r.cum.getOrElse(i) { len }) / len).coerceIn(0.0, 1.0).toFloat())
                i += step
            }
            if (pts.last() !== r.pts.last()) {
                pts.add(r.pts.last()); cum.add(1f)
            }
            // traffic for each sampled stretch: the worst level inside it, as the timeline bins it
            var from = 0
            for (k in 1 until pts.size) {
                val to = minOf(r.pts.size - 1, from + step)
                var worst = 0
                for (j in from until to) if (j < r.sev.size && r.sev[j] > worst) worst = r.sev[j]
                sev.add(worst); from = to
            }
            v.pts = pts; v.cumFrac = cum.toFloatArray(); v.sev = sev.toIntArray()
            miniFrac = -1f; miniHead = -999.0
        }
        val frac = (e.barProgress / maxOf(1.0, r.len)).coerceIn(0.0, 1.0).toFloat()
        val head = e.fix?.heading ?: -999.0
        v.night = dark == true
        val miniAlpha = glassAlpha(PreferenceKeys.CLUSTER_MINI_ALPHA)
        val miniAccent = if (hudShowing()) android.graphics.Color.parseColor(prefs.clusterHudColour()) else 0
        val alphaMoved = miniAlpha != v.bgAlpha || miniAccent != v.accent
        v.bgAlpha = miniAlpha; v.accent = miniAccent
        if (v.visibility != android.view.View.VISIBLE) { v.visibility = android.view.View.VISIBLE; placeMini() }
        // cheap: this runs once a second, and the panel only redraws when progress, heading or its
        // transparency really moved
        if (alphaMoved || kotlin.math.abs(frac - miniFrac) > 0.0015f || kotlin.math.abs(head - miniHead) > 4.0) {
            miniFrac = frac; miniHead = head
            v.frac = frac; v.heading = head
            v.invalidate()
        }
    }

    /** Where the first alert banner sits: centred under the turn card (or at the top, with
     *  no card showing, as in Arrow HUD), nudged from there in pixels by the menus' arrow
     *  buttons and clamped whole inside the visible area, as the card, the mini map and
     *  the limit sign are. The pile stacks downwards from this same place. */
    private fun alertOrigin(visW: Int, visH: Int): Pair<Int, Int> {
        val area = effectiveVisible()
        val gap = (8 * barDens).toInt()
        val card = cardView?.takeIf { it.visibility == android.view.View.VISIBLE }
        val px = prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0).coerceIn(-2000, 2000)
        val py = prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0).coerceIn(-2000, 2000)
        val cx = if (card != null) lp0(card) + (card.width * card.scaleX).toInt() / 2
            else (area.left + area.right) / 2
        val left = (cx - visW / 2 + px).coerceIn(area.left.coerceAtLeast(0),
            (area.right - gap - visW).coerceAtLeast(area.left.coerceAtLeast(0)))
        val cardBottom = if (card != null)
            (card.layoutParams as FrameLayout.LayoutParams).topMargin +
                (card.height * card.scaleY).toInt() else 0
        val baseY = if (card != null) cardBottom + gap
            else area.top.coerceAtLeast(0) + gap
        val top = (baseY + py).coerceIn(area.top.coerceAtLeast(0),
            (area.bottom - gap - visH).coerceAtLeast(area.top.coerceAtLeast(0)))
        return left to top
    }

    /** How many of [desired] banners fit from [top] downwards in the space really free:
     *  inside the visible area and clear of the arrival pill and the route timeline where
     *  they stand in the way, so a pile of three becomes two or one rather than covering
     *  them. The first always shows, at the place picked, even if it alone fills the space. */
    private fun alertFitCount(left: Int, top: Int, visW: Int, visH: Int, desiredIn: Int): Int {
        // Arrow HUD has the big arrow to keep clear, so its pile stops at two
        val desired = minOf(desiredIn, if (effArrow()) 2 else 3)
        if (desired <= 1) return desired
        val area = effectiveVisible()
        val gap = (8 * barDens).toInt()
        var freeBottom = area.bottom - gap
        for (blocker in listOf(tripBlockView, timelineView)) {
            val b = blocker ?: continue
            if (b.visibility != android.view.View.VISIBLE) continue
            val blp = b.layoutParams as? FrameLayout.LayoutParams ?: continue
            val bw = (b.width * b.scaleX).toInt()
            val bt = blp.topMargin
            if (bt > top && blp.leftMargin < left + visW && left < blp.leftMargin + bw)
                freeBottom = minOf(freeBottom, bt - gap)
        }
        var count = 1
        while (count < desired && top + (count + 1) * visH + count * gap <= freeBottom) count++
        return count
    }

    /** The alert banners at their place, stacked downwards from it in a pile. */
    private fun placeAlert() {
        if (alertShown.isEmpty() || alertViews.isEmpty()) return
        try {
            val gap = (8 * barDens).toInt()
            val first = alertViews[0]
            fun visWOf(v: ClusterAlertBannerView) = ((if (v.width > 0) v.width
                else (v.layoutParams as FrameLayout.LayoutParams).width) * v.scaleX).toInt()
            val visW = alertViews.maxOf { visWOf(it) }
            val visH = ((if (first.height > 0) first.height
                else (first.layoutParams as FrameLayout.LayoutParams).height) * first.scaleY).toInt()
            if (visW <= 0 || visH <= 0) return
            alertPlacedPx = prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0).coerceIn(-2000, 2000)
            alertPlacedPy = prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0).coerceIn(-2000, 2000)
            alertPlacedW = (first.scaleX * 100).toInt(); alertPlacedH = (first.scaleY * 100).toInt()
            val (left, top) = alertOrigin(visW, visH)
            val fit = alertFitCount(left, top, visW, visH, alertShown.size)
            for ((i, v) in alertViews.withIndex()) {
                if (i < fit) {
                    val lp = v.layoutParams as FrameLayout.LayoutParams
                    // each banner wraps its own words and centres on the card, as
                    // the app banner does, instead of every one wearing the widest
                    lp.leftMargin = alertOrigin(visWOf(v), visH).first
                    lp.topMargin = top + i * (visH + gap)
                    v.layoutParams = lp
                    v.visibility = android.view.View.VISIBLE
                    // the ones the space held back count in the badge with the waiting ones
                    if (i == 0) v.setBadge(alertHiddenShown + alertShown.size - fit)
                } else v.visibility = android.view.View.GONE
            }
        } catch (e: Exception) { }
    }
    private fun lp0(v: android.view.View) = (v.layoutParams as FrameLayout.LayoutParams).leftMargin

    /** The speed limit sign at the bottom left of the visible area, clear of the card, the mini
     *  map and the timeline as they come, nudged from there in pixels by the menus' arrow
     *  buttons and clamped inside the visible area; in Arrow HUD it sits discreetly on the
     *  black there. Shared by all three visual styles, as the sign itself is. */
    private fun placeLimitSign() {
        val v = limitSignView ?: return
        val (limW, limH) = if (hudShowing() || effArrow()) prefs.clusterHudLimitWH() else prefs.clusterLimitWH()
        val lp = v.layoutParams as FrameLayout.LayoutParams
        val wantW = (56 * barDens * limW / 100).toInt().coerceAtLeast((6 * barDens).toInt())
        val wantH = (56 * barDens * limH / 100).toInt().coerceAtLeast((6 * barDens).toInt())
        if (lp.width != wantW || lp.height != wantH) { lp.width = wantW; lp.height = wantH; v.layoutParams = lp }
        val px = prefs.i(PreferenceKeys.CLUSTER_LIMIT_PX, 0).coerceIn(-2000, 2000)
        val py = prefs.i(PreferenceKeys.CLUSTER_LIMIT_PY, 0).coerceIn(-2000, 2000)
        limitSignPlacedPx = px; limitSignPlacedPy = py
        try { placeAnchored(v, -1 to 1, 0, px = px, py = py) } catch (e: Exception) { }
    }

    /** The road's speed limit as the main screen knows it (its engine's speedLimit, m/s; from the
     *  route, OpenStreetMap, Mapbox or TomTom there), as a round sign. No limit known, or switched
     *  off in the menus: no sign. Over the limit (the engine's own overLimit) it pulses. An
     *  estimated limit (the usual one for the road) shows dimmed, as the main screen marks it. */
    private fun updateLimitSign(e: NavEngine?) {
        val v = limitSignView ?: return
        val lim = if (prefs.b(PreferenceKeys.CLUSTER_LIMIT_SIGN, true)) e?.speedLimit else null
        if (lim == null || lim <= 0.0) {
            if (v.visibility != android.view.View.GONE) v.visibility = android.view.View.GONE
            limitSignNum = -1; limitSignOver = false
            return
        }
        val k = if (e?.imperial == true) 2.23694 else 3.6
        val num = (Math.round(lim * k / 5.0) * 5).toInt()
        // moved in the menus while it is showing: place it again, without waiting for the
        // limit itself to change (only when the nudges really moved, no layout every tick)
        if (v.visibility == android.view.View.VISIBLE &&
            (prefs.i(PreferenceKeys.CLUSTER_LIMIT_PX, 0).coerceIn(-2000, 2000) != limitSignPlacedPx ||
                prefs.i(PreferenceKeys.CLUSTER_LIMIT_PY, 0).coerceIn(-2000, 2000) != limitSignPlacedPy))
            main.post { placeLimitSign() }
        val over = e?.overLimit == true
        val est = e?.limitEstimated == true
        if (num != limitSignNum || over != limitSignOver || est != v.estimated ||
            v.visibility != android.view.View.VISIBLE) {
            limitSignNum = num; limitSignOver = over
            v.num = num; v.over = over; v.estimated = est
            v.visibility = android.view.View.VISIBLE
            main.post { placeLimitSign() }
            v.invalidate()
        } else if (over) v.invalidate()   // the pulse, on the follow tick
    }

    override fun onStableAreaChanged(stableArea: Rect) {}

    // ---- following the main car screen: about 15 times a second (smooth enough for a small screen, and light on the phone) ----
    /** How long until the next follow tick: 66 ms while anything moves or
     *  eases, 250 ms parked with a settled picture. The waiting faces
     *  (breathing phrase, imported media, 3D vehicle) animate on their
     *  own loops, so the slow tick freezes none of them; it only stops
     *  waking fifteen times a second to find nothing changed. A route
     *  starting, an alert or moving off is seen within a quarter second. */
    private var tickDelayMs = 66L
    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            try { follow() } catch (e: Exception) { }
            main.postDelayed(this, tickDelayMs)
        }
    }

    private fun start() { if (!running) { running = true; main.post(tick) } }
    private fun stop() { running = false; main.removeCallbacks(tick) }

    /** Show FPS badge: visible only while picked, text rewritten once a
     *  second from the draw counter (see the badge in onSurfaceAvailable). */
    private fun updateFpsBadge() {
        val v = fpsView ?: return
        if (!prefs.showFps()) {
            if (v.visibility != android.view.View.GONE) v.visibility = android.view.View.GONE
            return
        }
        if (v.visibility != android.view.View.VISIBLE) {
            v.visibility = android.view.View.VISIBLE
            fpsLastCount = com.headunit.launcher.ui.FpsDraws.cluster; fpsLastAt = 0L
        }
        val now = android.os.SystemClock.uptimeMillis()
        if (fpsLastAt == 0L) { fpsLastAt = now; return }
        if (now - fpsLastAt >= 1000L) {
            val fps = com.headunit.launcher.ui.FpsDraws.cluster - fpsLastCount
            com.headunit.launcher.ui.FpsDraws.clusterFps = fps
            fpsLastCount = com.headunit.launcher.ui.FpsDraws.cluster; fpsLastAt = now
            val profile = com.headunit.launcher.L.t(when (prefs.perfProfilePanel()) {
                "balanced" -> "Balanced"; "performance" -> "Performance"; else -> "Quality" })
            v.text = "$fps fps · $profile"
        }
    }

    /** The card's colour as on the main screen: Settings › Map look › Turn card colour, or the
     *  road signs' colours for the country and the road (GitHub #602). The road pill wears the
     *  same colour in classic, so card and pill read as one theme. */
    private fun turnCardColour(e: NavEngine?): Int =
        turnCardColourInt(prefs, e?.detectedCountry, e?.onMotorway)

    private fun follow() {
        val m = map ?: return
        tickDelayMs = 250L
        updateFpsBadge()
        // map size in px picked in the menus: reframe and replace everything, live
        val dimsStyle = effStyle()
        val (contX, contY) = prefs.clusterContainerXY()
        val dims = "$dimsStyle|${prefs.clusterMapDimsOn(dimsStyle)}x${prefs.clusterMapW(dimsStyle)}x${prefs.clusterMapH(dimsStyle)}" +
            "|${prefs.clusterWindowOutline()}x${contX}x${contY}"
        if (dims != dimsSet) { dimsSet = dims; lastMeSent = null; lastCamSent = null; applyMapInset(m); placeCard(); placeTimeline(); placeMini(); placeLimitSign() }
        updateWindowOutline()
        val e = ClusterLink.engine
        // day or night the same as the main car screen (it used to ask the driver's display alone, which could stay on night all day),
        // with Mapbox's driving map in the matching colours
        val night = ClusterLink.dark ?: when (prefs.s(PreferenceKeys.CARTHEME, "car")) {
            "day" -> false
            "night", "dusk" -> true
            else -> try { carContext.isDarkMode } catch (x: Exception) { true }
        }
        // the light the context style follows: recorded before anything reads the style,
        // so the tick that sees day turn to night already wears the night profile
        nightKnown = night
        // Arrow HUD: black and mapless, so none of the map work below runs at all - no
        // style, camera, route or places to keep up, only the next turn and the alerts.
        // The map and its overlays are hidden, not torn down, so switching style brings
        // the map straight back exactly as it was left, with no style reload while
        // nothing else changed. With no route guiding the waiting message breathes
        // on the black screen (updateArrowHud's waiting face); a route starting swaps it
        // for the big arrow, and ending the route hands back to the message
        if (effArrow()) {
            val ea = ClusterLink.engine
            // an alert standing still no longer forces the fast tick: its
            // bar already moves at the engine's 250 ms rhythm, and passing
            // the point is re-evaluated there too, so nothing is lost
            if ((ea?.fix?.speed ?: 0.0) >= 0.8 || ea?.overLimit == true)
                tickDelayMs = 66L
            // map hidden behind Arrow HUD: its blinking animations rest too
            m.setStill(true)
            updateArrowHud(e, night)
            updateAlert(e)
            updateLimitSign(e)
            return
        }
        if (arrowModeSet) {
            arrowModeSet = false
            dropVehicle()
            dropMedia()
            arrowHudView?.visibility = android.view.View.GONE
            m.mapView.visibility = android.view.View.VISIBLE
            m.beamView.visibility = android.view.View.VISIBLE
            m.roadView.visibility = android.view.View.VISIBLE
            m.locatorView.visibility = android.view.View.VISIBLE
            // no look/style reset: the keys below still compare against what the map wears,
            // so handing back reloads only if a setting or the light really changed while
            // the arrow was up - otherwise the map simply reappears, no flicker
        }
        // This display's own style choices (its menu's Map group): colours, lettering, map source and
        // detail each follow Settings > Map style until a value of its own is picked, read from the
        // settings themselves, so it matches even while the main screen isn't running or is showing
        // another map. (It used to copy the main screen's map, which silently fell back to Mapbox's own
        // colours and lettering whenever that screen was away or on TomTom/OpenStreetMap.)
        val src = e?.map
        // Mapbox's maps can't load on the free Play edition (its token from the key server is for the map engine only, with no
        // map styles) or with no Mapbox token at all, so the driver's display was left blank: it shows OpenStreetMap's map then, as
        // the main screen does (Venus1504 #583)
        val noMapbox = com.headunit.launcher.Plus.free ||
            (e?.hasMapToken?.not() ?: !com.headunit.launcher.MapboxRest.looksValid(com.headunit.launcher.MapboxRest.clean(prefs.s(PreferenceKeys.MAPBOX_TOKEN, ""))))
        // The effective detail: the chosen detail is the ceiling, this display's 3D switch trims below it
        // (see Prefs.clusterEffectiveDetail). With full detail the plain driving map cannot draw
        // buildings, trees or facades, so those switches would do nothing there: Standard map instead.
        // Immersive HUD wears its own profile (lite detail, Mapbox's map in its near-black colours,
        // standard lettering) and reads none of the classic choices below, so switching back to
        // classic returns the classic look exactly as it was left
        val hudOn = hudShowing()
        val detail = if (hudOn) "lite" else prefs.clusterEffectiveDetail()
        val clusterFull = detail == "full"
        // the map source as chosen for this display; TomTom's map needs its key (without one, Mapbox's
        // map shows, as on the main screen), and with no Mapbox token at all OpenStreetMap's shows
        val ttKey = prefs.s(PreferenceKeys.API_KEY, "").ifBlank { com.headunit.launcher.BuildConfig.TOMTOM_API_KEY }.trim()
        val source = if (noMapbox) "osm" else if (hudOn) "mapbox"
            else prefs.clusterSource().let { if (it == "tomtom" && (ttKey.isEmpty() || ttKey.startsWith("YOUR_"))) "mapbox" else it }
        val cols = if (hudOn) "hud" else prefs.clusterColours()
        val font = if (hudOn) "" else prefs.clusterFont()
        // everything the style is made of, in one key: a change in Settings (colours, lettering, source,
        // detail, the 3D switches) shows here straight away, without a reconnect; no change, no work
        val styleKey = "$source|$cols|$font|$detail|" +
            (if (cols == "custom") prefs.s(PreferenceKeys.CUSTOM_BASE, "mapbox") + prefs.s(PreferenceKeys.CUSTOM_DAY, "") + prefs.s(PreferenceKeys.CUSTOM_NIGHT, "") + prefs.i(PreferenceKeys.CUSTOM_ROUTE_W, 100)
             else if (cols == "car") prefs.s(PreferenceKeys.CAR_TINT, "#8A5AD0") + prefs.i(PreferenceKeys.CAR_TINT_STR, 40) else "") +
            "|${prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true)}|${prefs.b(PreferenceKeys.CLUSTER_TREES, true)}|${prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)}|${prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)}|${prefs.s(PreferenceKeys.LAMPGAP, "40")}|${hudShowing()}|${prefs.clusterHudLamps()}"
        if (styleKey != styleSet) {
            styleSet = styleKey
            m.setMapDetail(detail)
            m.setColours(if (cols == "custom") prefs.s(PreferenceKeys.CUSTOM_BASE, "mapbox") else cols)
            m.setCustom(cols == "custom", prefs.s(PreferenceKeys.CUSTOM_DAY, ""), prefs.s(PreferenceKeys.CUSTOM_NIGHT, ""), prefs.i(PreferenceKeys.CUSTOM_ROUTE_W, 100))
            m.setFont(font)
            // the 3D objects, only at full detail, each as its switch stands. In Immersive HUD
            // (lite detail, so clusterFull is false) there are none of them - flat 2.5D, no
            // buildings, trees or facades - but the street lamps stay, unless the HUD's own
            // switch takes them off. Back to classic and they all return exactly as the switches stand
            val extras = clusterFull && prefs.b(PreferenceKeys.CLUSTER_EXTRAS, true)
            m.setView(false, clusterFull && prefs.b(PreferenceKeys.CLUSTER_BUILDINGS, true))
            m.treesEnabled(clusterFull && prefs.b(PreferenceKeys.CLUSTER_TREES, true))
            m.lampsEnabled((hudOn && prefs.clusterHudLamps()) || (clusterFull && prefs.b(PreferenceKeys.CLUSTER_LAMPS, true)))
            if ((hudOn && prefs.clusterHudLamps()) || (clusterFull && prefs.b(PreferenceKeys.CLUSTER_LAMPS, true))) {
                m.setDetailMinZoom(13.5)
                m.applyLampGap(prefs.s(PreferenceKeys.LAMPGAP, "40").toDoubleOrNull() ?: 40.0)
            }
            // terrain off here, as at creation: it occludes the location-indicator car model
            m.setExtras(extras, extras, extras, false, false, extras, extras)
            lookSet = "" // the style is loaded again below, in the new colours/source/detail
        }
        // Mapbox's Standard map whenever the chosen colours, lettering or detail need it (or while either
        // is still following the main screen, as it always showed); the plain driving map only for the
        // plain look itself - Mapbox colours, standard lettering, flat - which is what the old switch's
        // off position showed, so deriving the choices from it does not change the picture
        val standard = hudOn || cols != "mapbox" || font.isNotEmpty() || clusterFull ||
            prefs.clusterColoursChoice() == "follow" || prefs.clusterSourceChoice() == "follow"
        val look = when {
            source == "osm" -> "osm|$night"
            source == "tomtom" -> "tt|$night|${prefs.b(PreferenceKeys.TRAFFIC, true)}"
            standard -> "std|$cols|$night"
            else -> "nav|$night"
        }
        if (look != lookSet || night != dark) {
            lookSet = look; dark = night
            when {
                source == "osm" -> { m.nightStyle = night; m.recolourBase = cols != "mapbox"; m.setStyleUrl(com.headunit.launcher.OsmStyle.json(night)) }
                source == "tomtom" -> { m.nightStyle = night; m.recolourBase = true; m.setStyleUrl(com.headunit.launcher.TomTomRest.styleUrl(ttKey, night, prefs.b(PreferenceKeys.TRAFFIC, true))) }
                standard -> {
                    m.nightStyle = night; m.recolourBase = false
                    val lp = src?.lightNow ?: if (night) "night" else "day"
                    m.setLightPreset(lp); lightSet = lp; m.setStyleUrl(m.baseStyle())
                }
                else -> m.setStyleUrl(if (night) "mapbox://styles/mapbox/navigation-night-v1" else "mapbox://styles/mapbox/navigation-day-v1")
            }
        }
        // (the light follows the main screen's as it changes through the day: dawn, day, dusk, night,
        // whatever colours this display wears - day and night are the car's, not the style's)
        if (!noMapbox && source == "mapbox" && standard) { val lp = src?.lightNow; if (lp != null && lp != lightSet) { lightSet = lp; m.setLightPreset(lp) } }
        // the sun in its real place (this display's own Light & 3D switch): the map's own light
        // opts, only the sun changed from their defaults, so nothing else about the light moves.
        // It bites on the Standard map's day/night presets and on the TomTom/OpenStreetMap maps'
        // own soft light, as on the main screen; the plain driving map has no light to move, so
        // the menus only offer the switch while one of those is showing. Applied on change only:
        // turning it off hands the light back (the map reloads its style, as the main screen's does)
        // the HUD profile's light is its own (the day/night presets); the sun switch is classic's
        val sunOn = !hudOn && prefs.b(PreferenceKeys.CLUSTER_SUN, false)
        if (sunOn != sunSet) {
            if (sunSet != null || sunOn) try { m.setLightOpts(MapBinding.LightOpts(sunReal = sunOn)) } catch (x: Exception) { }
            sunSet = sunOn
        }
        // Immersive HUD picked or recoloured in the menu: applied straight away, like the style
        // above (the map recolours in place; the card, timeline and mini map read it below)
        val hud = if (hudShowing()) prefs.clusterHudColour() else null
        if (hud != hudSet) { hudSet = hud; try { m.setHudStyle(hud) } catch (x: Exception) { } }
        val st = e?.clusterState()
        val pos = st?.first ?: lastKnown() ?: run {
            // no place to centre on yet: alerts and the limit sign still show, as they did
            // on Arrow HUD's black, in whichever of its two states is up
            updateAlert(e); updateLimitSign(e); return
        }
        val bearing = st?.second ?: 0.0
        val route = st?.third ?: emptyList()
        if (route !== routeShown) {
            routeShown = route
            try { m.setRoute(route, emptyList()) } catch (x: Exception) { }
        }
        // parked or waiting at lights nothing has moved: don't ask the map to draw the same
        // picture again (the head unit has had this guard; this display redrew ~15x a second
        // for ever, even standing still). The card, alerts and limit sign below still update
        // every tick - only the map's own redraw rests
        val lm = lastMeSent
        if (lm == null || kotlin.math.abs(lm[0] - pos.lat) >= 2e-8 || kotlin.math.abs(lm[1] - pos.lon) >= 2e-8 ||
            kotlin.math.abs(((lm[2] - bearing + 540.0) % 360.0) - 180.0) >= 0.05) {
            lastMeSent = doubleArrayOf(pos.lat, pos.lon, bearing)
            m.setMe(pos, bearing, 0, (e?.fix?.speed ?: 0.0) < 0.8)
        }
        // the car model or the arrow, as its switch stands now (not only as the map was made): turning the car
        // model off puts the arrow back straight away, and turning it on swaps the arrow for the car, the main
        // screen's shape and colour (the real 3D model with full detail, its picture on the flat map).
        // The model is classic's alone: Immersive HUD (Arrow HUD's no-route face included, hudOn)
        // always wears its own translucent neon arrow, whatever the switch stands at - the switch
        // is not read there, so the opaque model cannot leak into the HUD, and coming back to
        // classic restores it exactly as it was left. (Arrow HUD guiding never reaches here: it
        // returned above, black and mapless.)
        val wantCar = !hudOn && prefs.b(PreferenceKeys.CLUSTER_CAR_MODEL, false)
        // in Immersive HUD the arrow wears the accent colour, glow and all; the key carries
        // wantCar and the colour, so picking the style or a colour swaps it straight away
        val locKey = "$wantCar|${hud ?: ""}|" + prefs.s(PreferenceKeys.CAR_MODEL, "saloon") + "|" +
            prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7") + "|" +
            prefs.s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6") + "|" + prefs.b(PreferenceKeys.MODEL_GLOW, true)
        if (locKey != locatorApplied) {
            locatorApplied = locKey
            try {
                if (wantCar) {
                    m.setCarModel(prefs.s(PreferenceKeys.CAR_MODEL, "saloon"))
                    m.setLocator("model", "car|" + prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7") + "|" + (if (prefs.b(PreferenceKeys.MODEL_GLOW, true)) "1" else "0"))
                } else m.setLocator("arrow", hud ?: prefs.s(PreferenceKeys.ARROW_COLOUR, "#F2F2F6"))
            } catch (x: Exception) { }
        }
        // the current-road pill fixed under the locator arrow, mirrored from
        // the main screen: its MapBinding already anchors roadView to the
        // locator pixel on every camera/car move (placeLocator), name and
        // town - this display simply never fed it a name. Split card only:
        // with the one card the turn's road stays in the card. No road
        // known, switch off or one card: empty name hides the pill. The
        // fill follows the active style as the card does - the Immersive
        // accent, classic's turn-card colour - never the main screen's
        // fixed blue (Arrow HUD guiding has no map pill: its street sits
        // under the big arrow, already in the accent).
        try {
            val pillStyle = if (hudOn) "hud" else "classic"
            m.setRoadPillColour(if (hudOn) android.graphics.Color.parseColor(prefs.clusterHudColour())
                else turnCardColour(e))
            m.setRoadNameScale(prefs.clusterRoadPillSize(pillStyle) / 100f)
            m.setRoadName(if (prefs.clusterCardSplit() && prefs.clusterRoadPillOn(pillStyle))
                e?.roadPill.orEmpty() else "")
        } catch (x: Exception) { }
        // the arrival flag and the turn arrow on the map, mirrored from the main screen's engine: the cluster
        // never asked for either, so it showed the blue route alone while the main screen drew both
        val dest = if (route.isNotEmpty()) e?.dest?.pos else null
        if (dest != destShown) {
            destShown = dest
            try { m.setFlags(prefs.b(PreferenceKeys.FLAGS_3D, true)); m.setDest(dest) } catch (x: Exception) { }
        }
        val turnArrow = e?.clusterTurnArrow ?: emptyList()
        if (turnArrow !== turnArrowShown) {
            turnArrowShown = turnArrow
            try { m.setTurnArrow(turnArrow) } catch (x: Exception) { }
        }
        // the lane guidance on a road with more than one lane, mirrored from the main screen's engine the
        // same way: the lit lane strips, the arrows painted on the road, the overhead lane sign and the
        // route line's move into the lane to use. The engine only ever drew these on the main map, so on
        // a multi-lane road this display showed the plain route while the main screen lit the lane up.
        // It follows the main screen's own switches (Settings > Turn card & lanes: on/off and the lit /
        // close-up / sign style), so there is no second switch to keep in step; no lane data, no drawing.
        val laneMarks = e?.clusterLaneMarks ?: emptyList()
        if (laneMarks !== laneMarksShown && !(laneMarks.isEmpty() && laneMarksShown?.isEmpty() == true)) {
            laneMarksShown = laneMarks
            try {
                m.setLaneBands(e?.clusterLaneBands ?: emptyList(), e?.clusterLaneDivs ?: emptyList())
                m.setLanes(laneMarks)
            } catch (x: Exception) { }
        }
        val laneSign = e?.clusterLaneSign
        if (laneSign !== laneSignShown) {
            laneSignShown = laneSign
            try { m.setLaneSign(laneSign?.first, laneSign?.second ?: emptyList()) } catch (x: Exception) { }
        }
        val routeShift = e?.clusterRouteShift ?: emptyList()
        if (routeShift !== routeShiftShown && !(routeShift.isEmpty() && routeShiftShown?.isEmpty() == true)) {
            routeShiftShown = routeShift
            try { m.setRouteShift(routeShift) } catch (x: Exception) { }
        }
        // the driven stretch, mirrored from the main screen's engine the same way: this
        // display's map has the same dl-done layers (two tones darker since the driven
        // stretch was recoloured), but nobody ever fed their source here, so behind the
        // car the route stayed at full strength while the head unit darkened it
        val done = e?.clusterDone ?: emptyList()
        if (done !== doneShown && !(done.isEmpty() && doneShown?.isEmpty() == true)) {
            doneShown = done
            try { m.setDone(done) } catch (x: Exception) { }
        }
        // further out than before (it was too close to be much use, GitHub), a little closer with a route for the next turn, easing out
        // at speed so there's more road ahead, and Closer / Further from the car's settings
        val kmh = (e?.fix?.speed ?: 0.0) * 3.6
        val speedOut = ((kmh - 50.0) / 70.0).coerceIn(0.0, 1.0) * 0.8
        // One zoom setting now, not a choice plus a fine adjustment: fold the old choice into the fine
        // value once (each old step was 0.7 of a level), so the total the driver picked does not change.
        val legacyZoom = prefs.i(PreferenceKeys.CLUSTER_ZOOM, 0).coerceIn(-2, 1)
        if (legacyZoom != 0) {
            prefs.put(PreferenceKeys.CLUSTER_ZOOM_FINE,
                (legacyZoom * 70 + prefs.i(PreferenceKeys.CLUSTER_ZOOM_FINE, 0).coerceIn(-150, 250)).coerceIn(-290, 320))
            prefs.put(PreferenceKeys.CLUSTER_ZOOM, 0)
        }
        // the HUD's own zoom while it is on; classic's value is neither read nor folded into
        val user = (if (hudOn) prefs.clusterHudZoomFine()
            else prefs.i(PreferenceKeys.CLUSTER_ZOOM_FINE, 0).coerceIn(-290, 320)) / 100.0
        // (closer as a turn comes up, as on the main screen: a little in the last 300 m, #430)
        val turnIn = e?.turn?.takeIf { route.isNotEmpty() }?.let { ((300.0 - it.dist) / 300.0).coerceIn(0.0, 1.0) * 0.7 } ?: 0.0
        // Light & 3D when stopped, as the main screen has it (its own switches here): circling the
        // car, or the traffic overview in its place - never both. Only stopped in traffic: driving
        // within the last 10 minutes (not the phone lying still), and not near a turn or the end of
        // the route, where the close-up matters more. No engine (the main screen away) means no
        // speed either, so neither ever starts from the last known place alone.
        val sp = e?.fix?.speed ?: 0.0
        // lane pulse / turn pulse pause while standing, as on the main screen
        // (only the main screen ever called setStill, so they redrew this map
        // ~7x a second parked, through the idle guard)
        m.setStill(sp < 0.8)
        val nowMs = android.os.SystemClock.elapsedRealtime()
        if (sp < 0.8) { if (clusterStoppedSince == 0L) clusterStoppedSince = nowMs }
        else if (sp > 2.5) clusterStoppedSince = 0L
        if (sp > 4.0) clusterLastDrivingAt = nowMs
        val nearEnd = route.isNotEmpty() && ((e?.eta?.dist ?: Double.MAX_VALUE) < 400.0 ||
            (e?.turn?.dist ?: Double.MAX_VALUE) < 200.0)
        val stoppedInTraffic = e != null && clusterStoppedSince > 0L && clusterLastDrivingAt > 0L &&
            nowMs - clusterLastDrivingAt < 10 * 60_000L && !nearEnd
        val orbiting = prefs.b(PreferenceKeys.CLUSTER_ORBIT, false) && stoppedInTraffic &&
            nowMs - clusterStoppedSince > 30_000L
        val overview = !orbiting && prefs.b(PreferenceKeys.CLUSTER_TRAFFIC_VIEW, false) &&
            stoppedInTraffic && nowMs - clusterStoppedSince > 30_000L
        // capped at the main screen's closest (18.7, NavigationPolicy): the fine zoom now reaches it from here.
        // The traffic overview pulls back about two zoom levels, as the main screen's does; the fine
        // zoom still counts underneath, so it comes back to exactly where it was on moving off
        val target = (((if (route.isNotEmpty()) 15.1 else 14.7) - speedOut + user + turnIn).coerceAtMost(18.7) -
            if (overview) 1.8 else 0.0).coerceAtLeast(if (overview) 12.5 else 0.0)
        // eased, so the speed part doesn't make the map breathe in and out
        zoomNow = if (zoomNow < 0) target else zoomNow + (target - zoomNow) * 0.05
        if (kotlin.math.abs(target - zoomNow) < 0.002) zoomNow = target
        // the arrow follows the car screen's Arrow size (it used to stay at the map's own, much bigger, size on the
        // driver's display), scaled by the driver's display's own size for this zoom (the car's settings: smaller far
        // out, bigger close in, blended between zooms), so it stays in proportion as the map eases in and out
        val arrowPct = prefs.i(PreferenceKeys.CAR_ARROW_SIZE, 100).coerceIn(30, 180)
        // in Immersive HUD the arrow keeps one modest size of its own: classic's per-zoom sizes at
        // the HUD's close zoom made it a giant slab across the road
        val arrowScale = if (hudOn) 0.85f
            else 1.2f * arrowPct / 100f * (clusterArrowBand(zoomNow) / 100.0).toFloat()
        if (kotlin.math.abs(arrowScale - arrowScaleSet) > 0.005f) {
            arrowScaleSet = arrowScale
            try { m.setArrowScale(arrowScale) } catch (x: Exception) { }
        }
        // the tilt eased like the zoom (and as the main screen eases its tilt): jumped in one step, the car
        // vanished from the driver's display when the tilt was adjusted
        var pitchTarget = (if (hudOn) prefs.clusterHudPitch()
            else prefs.i(PreferenceKeys.CLUSTER_PITCH, 40).coerceIn(0, 75)).toDouble()
        // tilt with speed, anchored on this display's own tilt: the chosen tilt (75 degrees, say)
        // is the slow view, kept whole up to about 30 km/h, and the camera flattens from there as
        // speed builds - 18 degrees flatter by about 110 km/h (75 -> 57, about 66 at 70 km/h) for
        // the longer, calmer view at speed - easing back to the chosen tilt as you slow down. (The
        // main screen anchors the other way, flatter when slow; here the driver's tilt is the
        // starting point, never a ceiling trimmed from below.) The easing below smooths the rest
        if (prefs.b(PreferenceKeys.CLUSTER_PITCH_SPEED, false)) {
            val f = ((sp - 8.0) / 23.0).coerceIn(0.0, 1.0)  // 0 up to ~30 km/h, 1 at about 110 km/h
            pitchTarget = (pitchTarget - 18.0 * f).coerceAtLeast(0.0)
        }
        // flatten to 2D at turns, as the main screen: coming up to a junction or roundabout the view
        // eases down flat so the turn is easy to read, then tilts back up once away from it. Only for
        // a real turn or roundabout, only in the last stretch before it, and not at speed. It
        // multiplies whatever tilt stands (the chosen one, speed tilt included), so the two compose
        if (route.isNotEmpty() && prefs.b(PreferenceKeys.CLUSTER_FLAT_TURN, false)) {
            val t = e?.turn
            if (t != null && sp < 22.0 && t.maneuver.uppercase().let {
                    it.contains("ROUNDABOUT") || it.contains("TURN") || it.startsWith("SHARP") }) {
                val reach = (sp * 5.0).coerceIn(80.0, 130.0)
                val f = ((t.dist - 25.0) / (reach - 25.0)).coerceIn(0.0, 1.0)     // 0 at the turn, 1 when it is still a way off
                pitchTarget *= f
            }
        }
        // the traffic overview is flat top-down: it wins over the tilt, speed tilt and flattening
        // alike (circling keeps the tilt, as the main screen's does)
        if (overview) pitchTarget = 0.0
        pitchNow = if (pitchNow < 0) pitchTarget else pitchNow + (pitchTarget - pitchNow) * 0.08
        if (kotlin.math.abs(pitchTarget - pitchNow) < 0.05) pitchNow = pitchTarget
        // the steeper the tilt, the lower the car sits in the window (as on the main screen, pad 0.5-0.6): at a
        // high tilt with the old 0.35 the car rode up towards the horizon and the road ahead shrank
        val basePad = 0.35 + ((pitchNow - 40.0) / 35.0).coerceIn(0.0, 1.0) * 0.2
        // The driver's own X/Y place for the locator (car or arrow alike), read every tick so it applies live.
        // X is -20..+20 (positive right; one step is 1% of the visible width on screen, so the camera's side
        // padding moves twice that). Y is -10..+10 with the sign the driver asked for: negative lifts the car
        // up the window, positive lowers it. Y=-2 is today's place at 75 degrees, so only the distance from
        // -2 is added to the progressive framing above; that makes the default exactly today's framing at
        // every tilt, not only at 75. One Y step is 2% of the visible height on screen (twice that in top
        // padding, whose centre sits at (1 + pad) / 2), so Y=-5 lifts the car about 6% of the window height
        // (roughly 23 px in a 376 px window), clear of the panel's bottom information bar. The clamps keep
        // the locator's centre inside 30-70% across and 52.5-87.5% down the visible area.
        val carX = prefs.clusterCarXPx()
        val carY = prefs.clusterCarYPx()
        // the traffic overview centres the car (the whole point is the traffic round it), easing
        // there and back; circling and normal driving keep the driver's own X/Y place exactly
        // in px now (4 px a step): 8 px up/down is one old step (0.04 of
        // pad), 10 px sideways one old step (0.02 of side pad)
        val padTarget = if (overview) 0.0 else (basePad + (carY + 16) / 200.0).coerceIn(0.05, 0.75)
        val sideTarget = if (overview) 0.0 else (carX / 500.0).coerceIn(-0.4, 0.4)
        padNow = if (padNow < 0) padTarget else padNow + (padTarget - padNow) * 0.08
        if (kotlin.math.abs(padTarget - padNow) < 0.0005) padNow = padTarget
        sidePadNow = if (sidePadNow.isNaN()) sideTarget else sidePadNow + (sideTarget - sidePadNow) * 0.08
        if (kotlin.math.abs(sideTarget - sidePadNow) < 0.0005) sidePadNow = sideTarget
        // circling: the camera slowly goes round the car (6 degrees a second, the main screen's
        // slow setting), starting from the way it already faces so there is no jump; the car model
        // itself keeps its real heading (setMe above). On moving off the bearing eases back the
        // short way round to the road ahead, then follows it directly again as always
        if (orbiting) {
            if (orbitBearing.isNaN()) { orbitBearing = bearing; orbitAt = nowMs }
            orbitBearing = ((orbitBearing + 6.0 * (nowMs - orbitAt) / 1000.0) % 360.0 + 360.0) % 360.0
            orbitAt = nowMs
            camBearing = orbitBearing
            orbitReturn = true
        } else {
            orbitBearing = Double.NaN
            if (camBearing.isNaN() || !orbitReturn) camBearing = bearing
            else {
                val d = ((bearing - camBearing + 540.0) % 360.0) - 180.0
                if (kotlin.math.abs(d) < 1.0) { camBearing = bearing; orbitReturn = false }
                else camBearing = ((camBearing + d * 0.08) % 360.0 + 360.0) % 360.0
            }
        }
        val lc = lastCamSent
        // standing, the camera gets the locator's wide deadband too (about
        // half a metre / one degree of wander is not a new picture; the
        // last sent camera stays the reference, so drift updates once when
        // it crosses the band). Circling still turns past the band every
        // tick, and pitch/zoom/pads keep their old thresholds, so easing
        // and the traffic overview draw exactly as before
        if (lc == null || !StillFrame.cameraSkip(lc[0], lc[1], lc[2], pos.lat, pos.lon, camBearing,
                lc[3], pitchNow, lc[4], zoomNow, lc[5], padNow, lc[6], sidePadNow, sp < 0.8)) {
            lastCamSent = doubleArrayOf(pos.lat, pos.lon, camBearing, pitchNow, zoomNow, padNow, sidePadNow)
            m.cameraSet(pos, camBearing, pitchNow, zoomNow, padNow, sidePadNow)
        }
        // fast tick while driving, circling, easing into place or showing
        // something that pulses; parked and settled, the slow tick above
        // an alert standing still stays on the slow tick: its bar moves at
        // the engine's 250 ms rhythm and passing the point is re-evaluated
        // there, so the fast tick only bought redraws of a parked map
        if (sp >= 0.8 || orbiting || orbitReturn || e?.overLimit == true ||
            kotlin.math.abs(target - zoomNow) >= 0.002 ||
            kotlin.math.abs(pitchTarget - pitchNow) >= 0.05 ||
            kotlin.math.abs(padTarget - padNow) >= 0.0005 ||
            kotlin.math.abs(sideTarget - sidePadNow) >= 0.0005) tickDelayMs = 66L
        updateAlert(e)
        updateLimitSign(e)
        updateTripBar(e, route.isNotEmpty())
        updatePois(m, pos, route)
    }

    /** Arrow HUD's picture, from the main screen's engine: the next turn's big neon arrow, its
     *  distance and road, and the trip figures apart at their chosen place. With no
     *  route guiding the waiting message glows instead (the view's waiting face).
     *  Only redrawn when what it shows changes, apart from the message's own
     *  breathing tick while it waits. */
    /** Lets the vehicle view go whole (its Engine with it) and hides its error. */
    private fun dropVehicle() {
        vehicleView?.let { v -> (v.parent as? android.view.ViewGroup)?.removeView(v) }
        vehicleView = null; vehicleViewId = null
        vehicleErrorView?.visibility = android.view.View.GONE
    }

    /**
     * The imported vehicle in 3D on this display, Arrow HUD with no route: the
     * same PoloFilamentView the phone preview wears (colour, angle, camera,
     * size, place, breathing and the fifteen lighting ids all read from the
     * same preferences), in place of the waiting message. Another waiting face
     * picked, no model imported, the toggle off, or a route guiding: no
     * view at all and the picked face (or the
     * big arrow) is the face, exactly as before. A render failure is said
     * over the message with its reason and logged, never a silent swap to
     * another car; that import is not retried until it changes. One Engine
     * in the process: creating this view retires the phone preview's, and
     * the preview recomposes its own when it next shows (the confirmation's
     * gate already works this way).
     */
    private fun updateVehicle(waiting: Boolean, night: Boolean, waitingFace: String) {
        val root = vehicleRoot ?: return
        val vehicleId = ImportedVehicle.modelId(prefs)
        val want = waiting && waitingFace == "vehicle" && vehicleId != null &&
            prefs.b(PreferenceKeys.CLUSTER_VEHICLE_ON_PANEL, true)
        if (!want) {
            if (vehicleView != null) dropVehicle()
            else vehicleErrorView?.visibility = android.view.View.GONE
            // another waiting face, the toggle off (or no model) also
            // clears a failure, so picking the vehicle again tries the
            // render again instead of remembering it
            if (waitingFace != "vehicle" ||
                !prefs.b(PreferenceKeys.CLUSTER_VEHICLE_ON_PANEL, true) ||
                vehicleId == null) vehicleFailedId = null
            return
        }
        val vid = vehicleId ?: return
        if (vehicleFailedId == vid) {
            vehicleErrorView?.visibility = android.view.View.VISIBLE
            return
        }
        if (vehicleBytesId != vid) {
            vehicleBytesId = vid
            vehicleBytes = ImportedVehicle.bytes(carContext.applicationContext, prefs)
        }
        val bytes = vehicleBytes
        if (bytes == null) {
            vehicleFailedId = vid
            vehicleErrorView?.text = com.headunit.launcher.L.t("Couldn't show the imported model")
            vehicleErrorView?.visibility = android.view.View.VISIBLE
            android.util.Log.w("CarNav", "imported vehicle bytes unreadable on the panel")
            return
        }
        var v = vehicleView
        if (v == null || vehicleViewId != vid) {
            dropVehicle()
            v = try {
                PoloFilamentView(root.context, bytes, vid).apply {
                    onFailed = { reason ->
                        vehicleFailedId = vid
                        vehicleErrorView?.text =
                            com.headunit.launcher.L.t("Couldn't show the imported model") +
                                " (" + reason + ")"
                        android.util.Log.w("CarNav",
                            "imported vehicle failed on the panel: $reason")
                        main.post { dropVehicle()
                            vehicleErrorView?.visibility = android.view.View.VISIBLE }
                    }
                }
            } catch (t: Throwable) {
                vehicleFailedId = vid
                vehicleErrorView?.text =
                    com.headunit.launcher.L.t("Couldn't show the imported model") +
                        " (" + t.javaClass.simpleName + ")"
                vehicleErrorView?.visibility = android.view.View.VISIBLE
                android.util.Log.w("CarNav", "imported vehicle failed on the panel", t)
                return
            }
            // in place of the waiting message, under the alert banners and limit sign
            val at = arrowHudView?.let { root.indexOfChild(it) + 1 } ?: root.childCount
            root.addView(v, at.coerceIn(0, root.childCount),
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT))
            vehicleView = v; vehicleViewId = vid
            vehicleErrorView?.visibility = android.view.View.GONE
        }
        placeInContainer(v)
        v.setState(
            active = true,
            colour = android.graphics.Color.parseColor(
                prefs.s(PreferenceKeys.CAR_COLOUR, "#F4F5F7")),
            angleDeg = prefs.clusterArrowPoloAngle(),
            camHeight = prefs.clusterArrowPoloCam(),
            sizePct = prefs.clusterArrowPoloSize(),
            px = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0).coerceIn(-2000, 2000),
            py = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0).coerceIn(-2000, 2000),
            breathPct = prefs.effectiveBreath(),
            lightModes = prefs.vehicleLightModes().mapKeys { LightId.of(it.key) },
            lightPcts = prefs.vehicleLightPcts().mapKeys { LightId.of(it.key) },
            lightsBreathing = prefs.b(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHTBREATH, true),
            lightProfileJson = prefs.s(PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE, ""),
            night = night,
            modelBytes = bytes,
            vehicleKey = vid,
        )
    }

    /** Lets the waiting media view go whole and hides its error. */
    private fun dropMedia() {
        mediaView?.let { v -> (v.parent as? android.view.ViewGroup)?.removeView(v) }
        mediaView = null; mediaViewId = null
        vehicleErrorView?.visibility = android.view.View.GONE
    }

    /**
     * The imported video or GIF on this display, Arrow HUD with no route:
     * the same WaitingMediaView the phone preview wears, looping in place of the
     * waiting phrase at the waiting face's own size and place, fitted
     * proportionally to the window. Another face picked, no file imported
     * or a route guiding: no view at all, so playback pauses by leaving.
     * A file that will not play is said over the phrase, which returns under it, with its reason,
     * never a silent black box, and not retried until the import changes.
     */
    private fun updateWaitingMedia(waiting: Boolean, waitingFace: String, night: Boolean) {
        val root = vehicleRoot ?: return
        val info = WaitingMedia.info(prefs, night)
        val want = waiting && waitingFace == "media" && info != null
        if (!want) {
            if (mediaView != null) dropMedia()
            if (waitingFace != "media" || info == null) mediaFailedId = null
            return
        }
        val mid = info!!.mediaId
        if (mediaFailedId == mid) {
            vehicleErrorView?.visibility = android.view.View.VISIBLE
            return
        }
        val file = WaitingMedia.file(carContext.applicationContext, prefs, night)
        if (file == null) {
            mediaFailedId = mid
            vehicleErrorView?.text =
                com.headunit.launcher.L.t("Couldn't play the imported video or GIF")
            vehicleErrorView?.visibility = android.view.View.VISIBLE
            android.util.Log.w("CarNav", "waiting media file unreadable on the panel")
            return
        }
        var v = mediaView
        if (v == null || mediaViewId != mid) {
            dropMedia()
            v = WaitingMediaView(root.context).apply {
                onFailed = { reason ->
                    mediaFailedId = mid
                    vehicleErrorView?.text =
                        com.headunit.launcher.L.t(
                            "Couldn't play the imported video or GIF") +
                            " (" + reason + ")"
                    android.util.Log.w("CarNav",
                        "waiting media failed on the panel: $reason")
                    main.post { dropMedia()
                        vehicleErrorView?.visibility = android.view.View.VISIBLE }
                }
            }
            val at = arrowHudView?.let { root.indexOfChild(it) + 1 } ?: root.childCount
            root.addView(v, at.coerceIn(0, root.childCount),
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT))
            mediaView = v; mediaViewId = mid
            vehicleErrorView?.visibility = android.view.View.GONE
        }
        placeInContainer(v)
        v.setState(
            active = true,
            file = file,
            kind = info.kind,
            key = mid,
            sizePct = prefs.clusterArrowPoloSize(),
            px = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0).coerceIn(-2000, 2000),
            py = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0).coerceIn(-2000, 2000),
        )
    }

    private fun updateArrowHud(e: NavEngine?, night: Boolean) {
        val v = arrowHudView ?: return
        if (!arrowModeSet) {
            arrowModeSet = true
            map?.let { mm ->
                mm.mapView.visibility = android.view.View.GONE
                mm.beamView.visibility = android.view.View.GONE
                mm.roadView.visibility = android.view.View.GONE
                mm.locatorView.visibility = android.view.View.GONE
            }
            cardView?.visibility = android.view.View.GONE
            tripBlockView?.visibility = android.view.View.GONE
            timelineView?.visibility = android.view.View.GONE
            miniView?.visibility = android.view.View.GONE
            v.visibility = android.view.View.VISIBLE
        }
        val eta = e?.eta
        val turn = e?.turn
        val imp = e?.imperial == true
        val waiting = eta == null
        val waitingFace = prefs.clusterWaitingFace(
            ImportedVehicle.modelId(prefs) != null,
            WaitingMedia.info(prefs) != null)
        updateVehicle(waiting, night, waitingFace)
        updateWaitingMedia(waiting, waitingFace, night)
        val maneuver = when {
            waiting -> "STRAIGHT"
            turn != null -> turn.maneuver
            else -> "ARRIVE"
        }
        val distText = when {
            waiting -> ""
            turn != null -> Geo.fmtDist(turn.dist, imp)
            else -> Geo.fmtDist(eta!!.dist, imp)
        }
        // the whole next step, uncut: the view wraps it over up to three lines at the size
        // the driver picked, so nothing here is shortened first (it used to be cut at 40
        // characters and then again with an ellipsis in the drawing)
        val addr = if (eta != null && eta.dist <= 500.0) arrivalAddress(e) else ""
        // the address has its own card in Arrow HUD (below); the road line stays the
        // next step's street, as it always was
        // split card: the current road under the big arrow; unknown, the next
        // step's street stands in so the line never goes blank mid-route
        val roadNow = e?.roadNow.orEmpty().substringBefore('\n').trim()
        val road = if (turn == null) "" else listOf(
            if (turn.maneuver.uppercase().startsWith("ROUNDABOUT") && turn.exit > 0)
                com.headunit.launcher.L.t("Take exit {0}", turn.exit) else "",
            roadNow.ifBlank { turn.street.ifBlank { turn.sign } },
            turn.laneAdvice.orEmpty(),
        ).filter { it.isNotBlank() }.joinToString(" · ")
        // every lane of the junction, left to right, each with its arrows and whether it is
        // a lane to use - the same reading the lane sign and the advice use. The big arrow
        // alone says where to go but not which of four lanes gets there, which is how a
        // driver ends up in the wrong one; while they are active the view draws them all
        // in the big arrow's place, scaled to fit, instead of the arrow
        val lanes = turn?.lanes?.takeIf { it.lanes.size >= 2 }?.let { sec ->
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
        } ?: emptyList()
        val totalText = if (eta == null) "" else try {
            // arrival hour + time left, as the split card's arrival pill
            eta.arrive + " " + com.headunit.launcher.L.t("Arrival") + " · " + Geo.fmtDur(eta.secs)
        } catch (x: Exception) { "" }
        val arrowTurnOn = prefs.clusterCardTurnOn("arrow")
        val arrowTripOn = prefs.clusterCardTripOn("arrow")
        val rb = maneuver.uppercase().startsWith("ROUNDABOUT")
        v.setData(
            maneuver = maneuver,
            distText = if (arrowTurnOn) distText else "",
            roadText = if (arrowTurnOn) road else "",
            totalText = if (arrowTripOn) totalText else "",
            totalPos = prefs.clusterArrowTotalPos(),
            accent = android.graphics.Color.parseColor(prefs.clusterHudColour()),
            night = night,
            waiting = waiting,
            textScale = prefs.clusterTextScale("arrow"),
            exit = if (rb) turn?.exit ?: 0 else 0,
            clockwise = e?.roundaboutClockwise ?: false,
            exitAngle = if (rb && turn != null)
                com.headunit.launcher.ui.roundaboutTurn(turn.rbIn, turn.rbOut) else Float.NaN,
            sides = if (rb && turn != null)
                com.headunit.launcher.ui.roundaboutArms(turn.rbIn, turn.rbOut, turn.rbExits) else turn?.sides,
            area = effectiveVisible(),
            arrowSize = prefs.clusterArrowHudWH().second,
            arrowW = prefs.clusterArrowHudWH().first,
            arrowTilt = prefs.clusterArrowHudTilt(),
            arrowPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PX, 0).coerceIn(-2000, 2000),
            arrowPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_HUD_PY, 0).coerceIn(-2000, 2000),
            distSize = prefs.clusterArrowDistWH().second,
            distW = prefs.clusterArrowDistWH().first,
            totalW = prefs.clusterArrowTotalWH().first,
            totalH = prefs.clusterArrowTotalWH().second,
            distPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PX, 0).coerceIn(-2000, 2000),
            distPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_DIST_PY, 0).coerceIn(-2000, 2000),
            totalPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PX, 0).coerceIn(-2000, 2000),
            totalPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_TOTAL_PY, 0).coerceIn(-2000, 2000),
            addrText = if (addr.isBlank()) "" else "🏁 $addr",
            addrPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PX, 0).coerceIn(-2000, 2000),
            addrPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_ADDR_PY, 0).coerceIn(-2000, 2000),
            addrW = prefs.clusterArrowAddrWH().first,
            addrH = prefs.clusterArrowAddrWH().second,
            lanes = if (arrowTurnOn) lanes else emptyList(),
            // no route: the waiting face picked in the menus - the phrase
            // in the arrows' neon, or the imported video or GIF
            // (updateWaitingMedia) or 3D vehicle (updateVehicle) in its
            // place, never the phrase behind them; a face that failed
            // falls back to the phrase under its error - sized and
            // placed by its own controls either way
            waitingFace = if ((waitingFace == "media" && mediaFailedId != null) ||
                (waitingFace == "vehicle" && vehicleFailedId != null)) "phrase"
                else waitingFace,
            waitingText = com.headunit.launcher.L.t("Start your journey"),
            poloSize = prefs.clusterArrowPoloSize(),
            poloPx = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PX, 0).coerceIn(-2000, 2000),
            poloPy = prefs.i(PreferenceKeys.CLUSTER_ARROW_POLO_PY, 0).coerceIn(-2000, 2000),
            poloBreath = prefs.effectiveBreath(),
            turnOn = arrowTurnOn,
        )
    }

    /**
     * Places on this display (petrol, fast food, bakeries, convenience stores, shopping centres):
     * generic icons from OpenStreetMap, fetched in the background about every 2 km (or after five
     * minutes once half a kilometre on), in a 500 m corridor along the route ahead or a 2.5 km
     * circle without one, at most 40 nearest. Checked once a second from follow(); the network
     * itself is never touched there. No network, or a busy server: what is shown stays, and the
     * next try is minutes away, not seconds. Switched off (or every kind off) clears them at once.
     */
    private fun updatePois(m: MapBinding, pos: LL, route: List<LL>) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - poiCheckAt < 1000L) return
        poiCheckAt = now
        // in Immersive HUD places are off unless its own switch asks for them (all kinds then):
        // the classic Places switches are classic's, and the flat HUD map stays clean by default
        val kinds = if (hudShowing()) {
            if (prefs.clusterHudPlaces()) listOf("fuel", "fastfood", "bakery", "convenience", "mall", "pharmacy") else emptyList()
        } else if (!prefs.b(PreferenceKeys.CLUSTER_POI, true)) emptyList() else listOfNotNull(
            if (prefs.b(PreferenceKeys.CLUSTER_POI_FUEL, false)) "fuel" else null,
            if (prefs.b(PreferenceKeys.CLUSTER_POI_FASTFOOD, true)) "fastfood" else null,
            if (prefs.b(PreferenceKeys.CLUSTER_POI_BAKERY, true)) "bakery" else null,
            if (prefs.b(PreferenceKeys.CLUSTER_POI_CONVENIENCE, true)) "convenience" else null,
            if (prefs.b(PreferenceKeys.CLUSTER_POI_MALL, true)) "mall" else null,
            if (prefs.b(PreferenceKeys.CLUSTER_POI_PHARMACY, true)) "pharmacy" else null)
        val logos = prefs.b(PreferenceKeys.CLUSTER_POI_LOGOS, true)
        val key = kinds.joinToString(",") + if (logos) "|logos" else ""
        if (kinds.isEmpty()) {
            if (poiShown) { poiShown = false; m.setClusterPois(emptyList(), logos) }
            poiKey = key
            return
        }
        val moved = poiCentre?.let { Geo.dist(it, pos) } ?: Double.MAX_VALUE
        // long gone from where these were fetched and nothing newer since (no network for a
        // while): let them go rather than show another town's places
        if (poiShown && moved > 10_000.0 && now - poiFetchAt > 600_000L) {
            poiShown = false; m.setClusterPois(emptyList(), logos)
        }
        val due = key != poiKey || moved >= 2_000.0 || (now - poiFetchAt >= 300_000L && moved >= 500.0)
        if (!due || poiBusy) return
        // a failed try waits two minutes (a kinds change in the menu tries straight away)
        if (key == poiKey && now - poiTryAt < 120_000L) return
        poiBusy = true; poiTryAt = now; poiKey = key
        // the route ahead, sampled: the whole polyline would make the query enormous
        val near = route.filter { Geo.dist(pos, it) <= 6_000.0 }
        val step = maxOf(1, (near.size + 29) / 30)
        val line = near.filterIndexed { i, _ -> i % step == 0 }
        val radius = if (line.size >= 2) 500 else 2_500
        Thread({
            try {
                val found = Overpass.clusterPois(kinds, line, pos, radius)
                    .distinctBy { it.kind + "|" + Math.round(it.pos.lat * 1e4) + "|" + Math.round(it.pos.lon * 1e4) }
                    .sortedBy { Geo.dist(pos, it.pos) }
                    .take(40)
                main.post {
                    poiCentre = pos; poiFetchAt = android.os.SystemClock.uptimeMillis(); poiShown = true
                    m.setClusterPois(found, logos)
                }
            } catch (e: Exception) {
                // silent: the map carries on with what it has (or nothing), next try in two minutes
            } finally {
                poiBusy = false
            }
        }, "cluster-pois").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    /** The alert banners at their width/height percents: each percent stretches the
     *  whole banner on its axis (scaleX/scaleY, pivots at its top-left) - fill, edge,
     *  sign, padding and writing together, as one piece, exactly as the old pill was
     *  stretched, so the place and size picked for the pill are the banner's. The
     *  proportions are the app banner's, scaled for this glass: at the normal text
     *  size the banner is about 92 tall in the 1010x376 window, the sign about 58
     *  of it and the main writing 22 (the label 13), where the first banner wore a
     *  fixed 500 width, a 66 sign and 18 writing - a long empty box with a big
     *  plate and small words, as Alex's DHU pictures showed. The width now wraps
     *  each alert's own words (capped at 460), as the app banner's does, so a short
     *  warning is a short banner. At the extremes the layout is capped to the
     *  visible area, so no percent can push it off the glass or crash the draw.
     *  Returns the widest banner and the height, on the glass. */
    private fun sizeAlertViews(desired: List<com.headunit.launcher.AlertInfo>, badge: Int,
                               imperial: Boolean): Pair<Int, Int> {
        val (alW, alH) = if (hudShowing() || effArrow()) prefs.clusterHudAlertWH() else prefs.clusterAlertWH()
        val area = effectiveVisible()
        // the writing scales uniformly by the geometric mean of the two percents and
        // the view stretch takes up the rest of each axis, as the card and the pill
        // do: the banner on the glass keeps exactly its width/height percents, but
        // the letters grow with it instead of being stretched sideways
        val content = kotlin.math.sqrt(alW.coerceIn(10, 200) * alH.coerceIn(10, 200) / 10000f)
        val textBase = when (prefs.clusterText(effStyle())) { -1 -> 14f; 1 -> 22f; 2 -> 28f; else -> 18f }
        val mainSp = textBase * 1.22f * content
        val unit = barDens * content
        val layoutH = minOf(textBase * 5.1f * unit,
            (area.height() - 16 * barDens) * 100f * content / alH.coerceIn(10, 200))
            .coerceAtLeast(36f * barDens)
        val maxLayoutW = minOf(460f * unit,
            (area.width() - 16 * barDens) * 100f * content / alW.coerceIn(10, 200))
            .coerceAtLeast(120f * barDens)
        var widest = 0f
        for ((i, v) in alertViews.withIndex()) {
            val a = desired.getOrNull(i)
            val layoutW = if (a == null) maxLayoutW else v.desiredWidth(
                alertLabel(a.kind), alertDisplayText(a, imperial), a.sub,
                if (i == 0) badge else 0, mainSp, unit, layoutH)
                .coerceIn(120f * barDens, maxLayoutW)
            widest = maxOf(widest, layoutW)
            val lp = v.layoutParams as FrameLayout.LayoutParams
            if (lp.width != layoutW.toInt() || lp.height != layoutH.toInt()) {
                lp.width = layoutW.toInt(); lp.height = layoutH.toInt(); v.layoutParams = lp
            }
            v.pivotX = 0f; v.pivotY = 0f
            v.scaleX = alW / (100f * content)
            v.scaleY = alH / (100f * content)
            v.textSp = mainSp
            v.unit = unit
        }
        return (widest * alW / (100f * content)).toInt() to
            (layoutH * alH / (100f * content)).toInt()
    }

    /** The main screen's alert pop-ups, mirrored on the driver's display when switched
     *  on (the car's settings), in every style: the app banner's look, the live distance
     *  in the text where the engine knows one, the bar underneath following the engine's
     *  own progress (time left, or distance left in the modes that count down to the
     *  point), a pile of up to three where the space allows and a "+N" badge for the
     *  rest. No vote buttons: nothing on this display can be tapped. The engine clears
     *  each alert itself, so this only follows what it shows. */
    private fun updateAlert(e: NavEngine?) {
        if (alertViews.isEmpty()) return
        val on = prefs.b(PreferenceKeys.CLUSTER_ALERTS, false)
        val desired = if (on) e?.alerts.orEmpty().take(3) else emptyList()
        alertShown = desired
        alertHiddenShown = if (on) e?.alertHiddenCount ?: 0 else 0
        if (desired.isEmpty()) {
            for (v in alertViews) if (v.visibility != android.view.View.GONE)
                v.visibility = android.view.View.GONE
            alertPlaceKey = ""
            return
        }
        // the badge takes room in the first banner's width, and how many fit
        // decides the badge: settle the two against each other, twice at most
        var badge = alertHiddenShown
        var visW = 0; var visH = 0; var fit = desired.size
        repeat(2) {
            val sized = sizeAlertViews(desired, badge, e?.imperial == true)
            visW = sized.first; visH = sized.second
            val (left, top) = alertOrigin(visW, visH)
            fit = alertFitCount(left, top, visW, visH, desired.size)
            badge = alertHiddenShown + desired.size - fit
        }
        // the app banner's own dark fill, at its own alpha (0xF2) on every surface:
        // the card transparency slider washed this banner pale grey over a light map
        // while the multimedia banner stayed dark, so the same warning read as two
        // different ones. The slider still governs the card, timeline and mini map.
        val alpha = 0xF2
        for ((i, v) in alertViews.withIndex()) {
            if (i < fit) {
                val a = desired[i]
                val accent = alertAccent(a.kind)
                v.show(a.kind, alertLabel(a.kind), alertDisplayText(a, e?.imperial == true),
                    a.sub, a.progressFrac, accent, alertBorder(accent), alpha,
                    if (i == 0) badge else 0)
                if (v.visibility != android.view.View.VISIBLE)
                    v.visibility = android.view.View.VISIBLE
            } else if (v.visibility != android.view.View.GONE)
                v.visibility = android.view.View.GONE
        }
        // placed again when what shows, the nudges or the size changed, not every tick:
        // the bar and the distance redraw inside the banner without a layout
        val key = desired.joinToString(",") {
                System.identityHashCode(it).toString() + ":" +
                    alertDisplayText(it, e?.imperial == true).length } +
            "|$fit|$badge|$visW|$visH|" +
            prefs.i(PreferenceKeys.CLUSTER_ALERT_PX, 0) + "|" +
            prefs.i(PreferenceKeys.CLUSTER_ALERT_PY, 0) + "|" +
            alertViews[0].scaleX + "|" + alertViews[0].scaleY
        if (key != alertPlaceKey) { alertPlaceKey = key; main.post { placeAlert() } }
    }

    /** An alert's colour on this display: by kind the app banner's own colour for the
     *  kind (red for cameras and limits, yellow for a bend, green for a zone, blue for
     *  plans and rain, amber for the rest), or the one colour picked in the menus for
     *  every alert - shaded down by luminance when it is light, as the HUD card's fill
     *  is, so the white writing never washes out. It colours the label and the bar. */
    private fun alertAccent(kind: String): Int =
        if (prefs.b(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true)) alertColor(kind).toArgb()
        else {
            val c = android.graphics.Color.parseColor(prefs.clusterAlertColour())
            val lum = (0.299f * android.graphics.Color.red(c) +
                0.587f * android.graphics.Color.green(c) +
                0.114f * android.graphics.Color.blue(c)) / 255f
            shade(c, if (lum > 0.75f) 0.5f else if (lum > 0.55f) 0.68f else 0.88f)
        }

    /** The banner's edge: the accent, except in Immersive HUD with colour by kind off,
     *  where the edge follows the HUD colour as the card's edge does, so the banner
     *  reads as the HUD's sibling while its label and bar keep the colour picked. */
    private fun alertBorder(accent: Int): Int =
        if (!prefs.b(PreferenceKeys.CLUSTER_ALERT_COLOUR_BY_KIND, true) && hudShowing())
            android.graphics.Color.parseColor(prefs.clusterHudColour()) else accent

    /** The destination's address for the last stretch and the arrival itself, or "".
     *  What the engine has is the destination as the search gave it: its name (for an
     *  address, "28 Wren Gardens, Alder Holt" - number and street first) and its
     *  secondary line (town and the like). There is no separate house-number field to
     *  show, so the name is shown whole, with the secondary line when it adds anything. */
    private fun arrivalAddress(e: NavEngine?): String {
        if (e == null || !prefs.b(PreferenceKeys.CLUSTER_ARRIVAL_ADDR, true)) return ""
        val place = e.arrival?.place ?: e.dest ?: return ""
        val name = place.name.trim()
        if (name.isBlank()) return ""
        val sub = place.sub.trim()
        return if (sub.isBlank() || name.contains(sub, ignoreCase = true)) name else "$name · $sub"
    }

    /** The turn card: the next turn (arrow, distance, road) over time left · distance · arrival, refreshed once a second (only redrawn when they change). */
    private fun updateTripBar(e: NavEngine?, routing: Boolean) {
        val card = cardView ?: return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - barAt < 1000L) return
        barAt = now
        // moved or resized in the car's settings: put where it was asked (cheap, once a second)
        placeCard(); placeTimeline(); placeMini(); placeLimitSign()
        updateTimeline(e, routing)
        updateMini(e, routing)
        val eta = if (routing) e?.eta else null
        val imp = e?.imperial == true
        val turn = if (eta != null) e?.turn else null
        // in the last 500 m (and on arrival, while the arrival card stands) the
        // destination's address joins the trip row, so the number can be checked
        // against the houses going past; the rest of the trip it costs nothing
        val addr = if (eta == null || eta.dist <= 500.0) arrivalAddress(e) else ""
        val split = prefs.clusterCardSplit()
        val splitStyle = if (hudShowing()) "hud" else "classic"
        val turnOn = prefs.clusterCardTurnOn(splitStyle)
        val tripOn = prefs.clusterCardTripOn(splitStyle)
        val roadNow = e?.roadNow.orEmpty().substringBefore('\n').trim()
        // split arrival pill: hour + time left (distance not always, as his
        // photos); the address still joins in the last 500 m, as before
        val tripBlockText = if (eta == null) {
            if (e?.arrival != null && addr.isNotBlank()) "🏁 $addr" else ""
        } else try {
            val base = eta.arrive + " " + com.headunit.launcher.L.t("Arrival") + " · " + Geo.fmtDur(eta.secs)
            if (addr.isBlank()) base else "$base\n🏁 $addr"
        } catch (x: Exception) { "" }
        val tripText = if (eta == null) {
            if (e?.arrival != null && addr.isNotBlank()) "🏁 $addr" else ""
        } else try {
            val base = listOf(com.headunit.launcher.Geo.fmtDur(eta.secs), com.headunit.launcher.Geo.fmtDist(eta.dist, imp), eta.arrive).joinToString(" · ")
            if (addr.isBlank()) base else "$base\n🏁 $addr"
        } catch (x: Exception) { "" }
        // (at a roundabout, which exit: the arrow alone didn't say, joel941703-hash #587)
        val turnText = if (turn == null) "" else try {
            val rbExit = if (turn.maneuver.uppercase().startsWith("ROUNDABOUT") && turn.exit > 0) com.headunit.launcher.L.t("Take exit {0}", turn.exit) else ""
            val road = listOf(rbExit, turn.street.take(32)).filter { it.isNotBlank() }.joinToString(" · ")
            turn.maneuver + "|" + com.headunit.launcher.Geo.fmtDist(turn.dist, imp) + "|" + road
        } catch (x: Exception) { "" }
        // (the writing's size from Android Auto's settings: it was a fixed 13, very small on some cars, joel941703-hash #451)
        // each percent stretches the whole card on its axis (scaleX/scaleY below,
        // pivots at its top-left so it grows from its place) - fill, edge, padding,
        // arrow box and writing together. Width used to stretch only the letters
        // (textScaleX) and the side padding, as the alert pill did; now the layout
        // is at the base size and the card still wraps its words inside that
        val (cardW, cardH) = if (hudShowing()) prefs.clusterHudCardWH() else prefs.clusterCardWH()
        val (tripW, tripH) = if (hudShowing()) prefs.clusterHudCardTripWH() else prefs.clusterCardTripWH()
        val size = when (prefs.clusterText(effStyle())) { -1 -> 14f; 1 -> 22f; 2 -> 28f; else -> 18f }
        // the fine card writing percent of the style showing, on top of the
        // coarse Text size; 100 until moved in the menus, so no jump
        val cardTextK = prefs.clusterCardTextPct(effStyle()) / 100f
        // a string key: the old float sum rounded the small terms away
        // (trip height, and now the card text percent) at its magnitude,
        // so moving those steppers alone never re-ran this sizing
        val sizeKey = "$size|$cardW|$cardH|$tripW|$tripH|$cardTextK|$split"
        if (sizeKey != barSize) {
            barSize = sizeKey
            val dip = android.util.TypedValue.COMPLEX_UNIT_DIP
            // the writing (and arrow box, padding) scales uniformly by the
            // geometric mean of the width/height percents, the view stretch
            // taking up the rest of each axis: the card on the glass keeps
            // exactly its width/height, but the text grows with the card
            // and stays undistorted - stretched whole, 195x65 was wide,
            // squashed writing in a big box, hard to read
            val content = kotlin.math.sqrt(cardW.coerceIn(10, 200) * cardH.coerceIn(10, 200) / 10000f)
            cardDistDip = size * 1.1f * content * cardTextK
            cardDist?.setTextSize(dip, cardDistDip); fitCardDist()
            cardStreet?.setTextSize(dip, size * 0.8f * content * cardTextK)
            cardTrip?.setTextSize(dip, size * 0.85f * content * cardTextK)
            cardDist?.textScaleX = 1f; cardStreet?.textScaleX = 1f; cardTrip?.textScaleX = 1f
            (cardTurn as? android.widget.LinearLayout)?.setPadding(
                (6 * barDens * content).toInt(), (6 * barDens * content).toInt(),
                (12 * barDens * content).toInt(), (6 * barDens * content).toInt())
            cardTrip?.setPadding((10 * barDens * content).toInt(), (3 * barDens * content).toInt(),
                (10 * barDens * content).toInt(), (3 * barDens * content).toInt())
            cardArrow?.let { a ->
                val boxH = (size * 2.1f * barDens * content).toInt()
                a.layoutParams = android.widget.LinearLayout.LayoutParams(boxH, boxH)
                val ap = (4 * barDens * content).toInt(); a.setPadding(ap, ap, ap, ap)
            }
            // the words' own inset grows with the writing as well: left at the
            // base size, the layout was not quite content-times the old one
            (cardTurn as? android.widget.LinearLayout)?.getChildAt(1)
                ?.setPadding((8 * barDens * content).toInt(), 0, 0, 0)
            card.pivotX = 0f; card.pivotY = 0f
            card.scaleX = cardW / (100f * content)
            card.scaleY = cardH / (100f * content)
            // arrival pill scaled whole by its own width/height, writing by
            // their geometric mean, as the card and the alert pill are
            val tripContent = kotlin.math.sqrt(tripW.coerceIn(10, 200) * tripH.coerceIn(10, 200) / 10000f)
            tripBlockView?.let { tb ->
                tb.setTextSize(dip, size * 0.85f * tripContent * cardTextK)
                tb.textScaleX = 1f
                tb.setPadding((16 * barDens * tripContent).toInt(), (7 * barDens * tripContent).toInt(),
                    (16 * barDens * tripContent).toInt(), (7 * barDens * tripContent).toInt())
                tb.maxWidth = ((effectiveVisible().width() - 16 * barDens) * 100 * tripContent /
                    tripW.coerceIn(10, 200)).toInt().coerceAtLeast((60 * barDens).toInt())
                tb.pivotX = 0f; tb.pivotY = 0f
                tb.scaleX = tripW / (100f * tripContent)
                tb.scaleY = tripH / (100f * tripContent)
            }
        }
        val cardCol = turnCardColour(e)
        // the glass fills: the turn row in the card's colour deepening downwards, the trip row on dark
        // glass. Glass panels on (the main screen's setting) is lighter; off keeps the card translucent
        // but stronger. Even at the lighter setting the fills stay dark and saturated enough that white
        // writing and the white arrow read over a pale map, a light building or the day style, and the
        // brighter edge keeps the card's outline on the night style. No blur: the main screen's glass
        // has none either (too slow), and a second map here can afford it even less
        val glass = prefs.b(PreferenceKeys.GLASS, false)
        // the card's own transparency slider, once moved, wins over Glass panels; until then the
        // fills keep the alphas they always had, so nothing changes on its own. Only the fills
        // fade: the writing, the arrow and the brighter edge stay solid
        val cardSlider = glassAlpha(PreferenceKeys.CLUSTER_CARD_ALPHA)
        // Immersive HUD: the card wears the alert pill's model (its shape, radius and light
        // edge) filled with the chosen colour, so card and alert read as siblings, the alert
        // keeping its own colour by kind. The fill deepens downwards and is shaded just
        // enough that white writing stays readable on the pale colours too; the HUD
        // transparency still sets how see-through the fills are
        val hud = if (hudShowing()) prefs.clusterHudColour() else null
        if (cardCol != turnColSet || glass != glassSet || cardSlider != cardAlphaSet || hud != hudCardSet ||
            split != splitSet) {
            splitSet = split
            turnColSet = cardCol; glassSet = glass; cardAlphaSet = cardSlider; hudCardSet = hud
            val cardA = if (cardSlider >= 0) cardSlider else if (glass) 0xA6 else 0xCC
            // the turn row a touch stronger than the trip row, as it always was (85 over 80, 72 over 65)
            val turnA = if (cardSlider >= 0) (cardA + 13).coerceAtMost(255) else if (glass) 0xB8 else 0xD9
            if (hud != null) {
                val accent = android.graphics.Color.parseColor(hud)
                // pale accents (white, yellow, cyan) would wash the white writing out at full
                // strength: shade by luminance, saturated colours barely at all
                val lum = (0.299f * android.graphics.Color.red(accent) +
                    0.587f * android.graphics.Color.green(accent) +
                    0.114f * android.graphics.Color.blue(accent)) / 255f
                val f = if (lum > 0.75f) 0.5f else if (lum > 0.55f) 0.68f else 0.88f
                val top = shade(accent, f); val foot = shade(accent, f * 0.78f)
                turnBgView?.colors = intArrayOf(withAlpha(top, turnA), withAlpha(foot, turnA))
                cardBgView?.colors = intArrayOf(withAlpha(top, cardA), withAlpha(foot, cardA))
                // the alert banner's own radius and light edge
                cardBgView?.cornerRadius = (if (split) 24f else 18f) * barDens
                // Immersive split pills wear the HUD accent as their edge
                cardBgView?.setStroke((1f * barDens).toInt().coerceAtLeast(1),
                    if (split) withAlpha(accent, 0xCC) else 0x38FFFFFF)
                tripBlockBgView?.colors = intArrayOf(withAlpha(top, cardA), withAlpha(foot, cardA))
                tripBlockBgView?.cornerRadius = 24f * barDens
                tripBlockBgView?.setStroke((1f * barDens).toInt().coerceAtLeast(1), withAlpha(accent, 0xCC))
                cardDist?.setTextColor(android.graphics.Color.WHITE)
            } else {
                turnBgView?.colors = intArrayOf(withAlpha(cardCol, turnA), withAlpha(shade(cardCol, 0.78f), turnA))
                cardBgView?.colors = intArrayOf(withAlpha(0xFF141B28.toInt(), cardA), withAlpha(0xFF0C1119.toInt(), cardA))
                cardBgView?.cornerRadius = (if (split) 24f else 16f) * barDens
                cardBgView?.setStroke((1f * barDens).toInt().coerceAtLeast(1), 0x38FFFFFF)
                tripBlockBgView?.colors = intArrayOf(withAlpha(0xFF141B28.toInt(), cardA), withAlpha(0xFF0C1119.toInt(), cardA))
                tripBlockBgView?.cornerRadius = 24f * barDens
                tripBlockBgView?.setStroke((1f * barDens).toInt().coerceAtLeast(1), 0x38FFFFFF)
                cardDist?.setTextColor(android.graphics.Color.WHITE)
            }
        }
        val t = turnText + "\n" + tripText + "\n" + tripBlockText + "\n" + roadNow +
            "\n" + split + turnOn + tripOn
        if (t == barText) return
        barText = t
        val parts = turnText.split("|")
        if (turnText.isNotEmpty()) {
            try { cardArrow?.setImageResource(com.headunit.launcher.NavService.arrowRes(parts.getOrNull(0).orEmpty(), e?.mirrored != true, e?.roundaboutClockwise == true)) } catch (x: Exception) { }
            cardDist?.text = parts.getOrNull(1).orEmpty(); fitCardDist()
            // split: no road in the card - the current road rides in the
            // blue pill fixed under the locator arrow, as the main screen
            // draws it; one card: the next turn's road, as it has always been
            val road = if (split) "" else parts.getOrNull(2).orEmpty()
            cardStreet?.text = road; cardStreet?.visibility = if (road.isBlank()) android.view.View.GONE else android.view.View.VISIBLE
        }
        if (split) {
            cardTrip?.visibility = android.view.View.GONE
            cardTurn?.visibility = if (turnText.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
            card.visibility = if (turnOn && turnText.isNotEmpty())
                android.view.View.VISIBLE else android.view.View.GONE
            tripBlockView?.text = tripBlockText
            tripBlockView?.visibility = if (tripOn && tripBlockText.isNotEmpty())
                android.view.View.VISIBLE else android.view.View.GONE
            main.post { placeCard() }
            return
        }
        tripBlockView?.visibility = android.view.View.GONE
        if (tripText.isEmpty()) { card.visibility = android.view.View.GONE; return }
        cardTurn?.visibility = if (turnText.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        cardTrip?.visibility = android.view.View.VISIBLE
        cardTrip?.text = tripText
        card.visibility = android.view.View.VISIBLE
    }
    private var arrowScaleSet = -1f

    /** The route timeline's data, from the main screen's route: traffic per stretch, event markers and progress,
     *  as its route bar has them. Only with a route and the timeline in the picked route view. */
    private fun updateTimeline(e: NavEngine?, routing: Boolean) {
        val v = timelineView ?: return
        val r = if (routing && prefs.clusterShowsTimeline()) e?.route else null
        if (r == null || e == null) { if (v.visibility != android.view.View.GONE) v.visibility = android.view.View.GONE; return }
        val len = maxOf(1.0, r.len)
        val bins = 120
        val levels = IntArray(bins)
        for (i in r.sev.indices) {
            if (i + 1 >= r.cum.size) break
            val b0 = ((r.cum[i] / len) * bins).toInt().coerceIn(0, bins - 1)
            val b1 = ((r.cum[i + 1] / len) * bins).toInt().coerceIn(b0, bins - 1)
            for (b in b0..b1) if (r.sev[i] > levels[b]) levels[b] = r.sev[i]
        }
        v.levels = levels
        v.events = e.barEvents.map { ((it.off / len).coerceIn(0.0, 1.0).toFloat()) to it.kind }
        v.frac = (e.barProgress / len).coerceIn(0.0, 1.0).toFloat()
        v.night = dark == true
        v.accent = if (hudShowing()) android.graphics.Color.parseColor(prefs.clusterHudColour()) else 0
        v.bgAlpha = glassAlpha(PreferenceKeys.CLUSTER_TIMELINE_ALPHA)
        if (v.visibility != android.view.View.VISIBLE) { v.visibility = android.view.View.VISIBLE; placeTimeline() }
        v.invalidate()
    }

    /** The driver's display arrow's size at [zoom], as a percentage of the car screen's Arrow size: the car's settings'
     *  size for each zoom (13 to 17), blended smoothly between them and held at the ends. */
    private fun clusterArrowBand(zoom: Double): Double {
        val pts = listOf(
            13.0 to prefs.i(PreferenceKeys.CLUSTER_ARROW_Z13, 55).coerceIn(30, 200),
            14.0 to prefs.i(PreferenceKeys.CLUSTER_ARROW_Z14, 70).coerceIn(30, 200),
            15.0 to prefs.i(PreferenceKeys.CLUSTER_ARROW_Z15, 85).coerceIn(30, 200),
            16.0 to prefs.i(PreferenceKeys.CLUSTER_ARROW_Z16, 100).coerceIn(30, 200),
            17.0 to prefs.i(PreferenceKeys.CLUSTER_ARROW_Z17, 115).coerceIn(30, 200),
        )
        if (zoom <= pts.first().first) return pts.first().second.toDouble()
        if (zoom >= pts.last().first) return pts.last().second.toDouble()
        for (i in 1 until pts.size) {
            val (z1, v1) = pts[i]
            if (zoom <= z1) {
                val (z0, v0) = pts[i - 1]
                return v0 + (v1 - v0) * (zoom - z0) / (z1 - z0)
            }
        }
        return pts.last().second.toDouble()
    }
    private var locatorApplied: String? = null
    /** The Immersive HUD accent as last applied to the map (null: classic), and as last put on
     *  the turn card, so either is only redone when the pick or the colour changes. */
    private var hudSet: String? = null
    private var hudCardSet: String? = null
    private var splitSet: Boolean? = null
    private var pitchNow = -1.0
    /** Light & 3D bookkeeping: the sun switch as last applied to the map, when this display last
     *  saw driving and standing still (for circling / the traffic overview), the camera bearing
     *  as shown (eased back after circling) and the framing pad as shown (eased to centred for
     *  the overview and back). */
    private var sunSet: Boolean? = null
    private var clusterStoppedSince = 0L
    private var clusterLastDrivingAt = 0L
    private var camBearing = Double.NaN
    private var orbitBearing = Double.NaN
    private var orbitAt = 0L
    private var orbitReturn = false
    private var padNow = -1.0
    private var sidePadNow = Double.NaN
    private var destShown: LL? = null
    private var turnArrowShown: List<LL>? = null
    private var laneMarksShown: List<MapBinding.LaneMark>? = null
    private var laneSignShown: Pair<LL, List<Pair<List<Pair<String, Boolean>>, Boolean>>>? = null
    private var routeShiftShown: List<LL>? = null
    private var doneShown: List<LL>? = null
    private var turnColSet = 0
    private var zoomNow = -1.0
    /** The locator and camera as last sent to the map, for the idle guard in follow(). */
    private var lastMeSent: DoubleArray? = null
    private var lastCamSent: DoubleArray? = null
    private var lookSet = ""
    private var styleSet = ""
    private var lightSet = ""

    /** Where you were last, from the phone's saved start position (for when the main car screen isn't running). */
    private fun lastKnown(): LL? = try {
        val q = prefs.s(PreferenceKeys.STARTPOS, "").split(",")
        val la = q.getOrNull(0)?.toDoubleOrNull(); val lo = q.getOrNull(1)?.toDoubleOrNull()
        if (la != null && lo != null) LL(la, lo) else null
    } catch (e: Exception) { null }

    fun release() {
        closing = true
        stop()
        try { map?.mapView?.onStop() } catch (e: Throwable) { }
        try { map?.mapView?.onDestroy() } catch (e: Throwable) { }
        try { presentation?.dismiss() } catch (e: Throwable) { }
        try { display?.release() } catch (e: Throwable) { }
        try { owner.stop() } catch (e: Throwable) { }
        dropVehicle(); vehicleRoot = null; vehicleErrorView = null
        vehicleBytes = null; vehicleBytesId = null; vehicleFailedId = null
        map = null; presentation = null; display = null; cardView = null; tripBlockView = null; tripBlockBgView = null; splitSet = null; arrowHudView = null; arrowModeSet = false; cardBgView = null; turnBgView = null; timelineView = null; miniView = null; miniRoute = null; alertViews = emptyList(); outlineView = null; alertShown = emptyList(); alertPlaceKey = ""; alertPlacedPx = Int.MAX_VALUE; alertPlacedPy = Int.MAX_VALUE; alertPlacedW = -1; alertPlacedH = -1; limitSignView = null; limitSignNum = -1; limitSignOver = false; limitSignPlacedPx = Int.MAX_VALUE; limitSignPlacedPy = Int.MAX_VALUE
    }
}

/**
 * Arrow HUD on the driver's display: all black, no map, only the next change. A big neon arrow
 * for the next manoeuvre - or, while lane data is active, every lane in its place, the ones to
 * use lit - (the same geometry as the turn card's arrow, ui/Components.kt
 * drawManeuver, redrawn here in passes: a blurred glow, a bright edge, a translucent body the
 * black shows through and a bright filament down the middle, as the reference's neon arrows
 * have it), its distance large beside it with the road under, and the trip figures apart in
 * their own pill at the place picked in the menus. Black day and night alike - it is a HUD -
 * with the glow held back a little by day so it reads in sun without glaring. No route: the
 * waiting face picked in the menus: the message ("Inicie sua viagem") in the same neon
 * tube as the arrows, or the message with the imported video or GIF, or an
 * imported GLB over it (the cluster's own views, as in the phone preview) - sized
 * and placed as the menus say either way. Drawn in the cluster window's own units (about 1010x376
 * visible) and scaled to whatever box it is given, so the phone preview shows it in miniature
 * exactly as the display does. Only redrawn when what it shows changes (setData).
 */
class ClusterArrowHudView(ctx: android.content.Context) : android.view.View(ctx) {
    private var maneuver = "STRAIGHT"
    private var distText = ""
    private var roadText = ""
    private var totalText = ""
    private var totalPos = "cb"
    private var accent = 0xFFFF9E00.toInt()
    private var night = true
    private var waiting = true
    private var textScale = 1f
    private var exit = 0
    private var clockwise = false
    private var exitAngle = Float.NaN
    private var sides: List<Double>? = null
    private var area: Rect? = null
    // the arrow's and the distance block's own size (percent) and place (20 px nudges from
    // where each has always sat), picked in the menus as the turn card's are
    private var arrowSize = 100
    private var arrowW = 100
    private var arrowTilt = 0
    private var arrowPx = 0
    private var arrowPy = 0
    private var distSize = 100
    private var distW = 100
    private var totalW = 100
    private var totalH = 100
    private var distPx = 0
    private var distPy = 0
    // the trip pill's fine place: 20 px nudges from the anchor picked in the menus
    private var totalPx = 0
    private var totalPy = 0
    // the arrival address card: its own pill at the top centre, nudged and sized as
    // the trip pill is, apart from the next step's road line
    private var addrText = ""
    private var addrPx = 0
    private var addrPy = 0
    private var addrW = 100
    private var addrH = 100
    // every lane of the junction (arrows with the way to go marked, and whether the lane
    // is one to use). While lane data is active the lanes take the big arrow's place -
    // same size, place and tilt the driver picked for it - and the distance block stands
    // alone; with no lane data the big manoeuvre arrow shows as before
    private var lanes: List<Pair<List<Pair<String, Boolean>>, Boolean>> = emptyList()
    // the waiting face (no route): the message, and its size, place and
    // breathing, picked in the menus (the polo* names are the preferences'
    // own, kept so nobody's settings move)
    private var waitingFace = "phrase"
    private var waitingText = "Start your journey"
    private var poloSize = 100
    private var poloPx = 0
    private var poloPy = 0
    private var poloBreath = 100
    private var turnOn = true
    private var sig = ""
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val boldFace: android.graphics.Typeface by lazy {
        android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }

    init {
        // the glow is a blur, which the hardware canvas skips: a software layer, redrawn only
        // when the turn or the distance changes, so it costs nothing while it sits there
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        setBackgroundColor(android.graphics.Color.BLACK)
    }

    fun setData(maneuver: String, distText: String, roadText: String, totalText: String,
                totalPos: String, accent: Int, night: Boolean, waiting: Boolean, textScale: Float,
                exit: Int, clockwise: Boolean, exitAngle: Float, sides: List<Double>?, area: Rect?,
                arrowSize: Int = 100, arrowPx: Int = 0, arrowPy: Int = 0, arrowTilt: Int = 0,
                distSize: Int = 100, distPx: Int = 0, distPy: Int = 0,
                arrowW: Int = 100, distW: Int = 100, totalW: Int = 100, totalH: Int = 100,
                totalPx: Int = 0, totalPy: Int = 0,
                addrText: String = "", addrPx: Int = 0, addrPy: Int = 0,
                addrW: Int = 100, addrH: Int = 100,
                lanes: List<Pair<List<Pair<String, Boolean>>, Boolean>> = emptyList(),
                waitingFace: String = "phrase",
                waitingText: String = "Start your journey",
                poloSize: Int = 100, poloPx: Int = 0, poloPy: Int = 0,
                poloBreath: Int = 100, turnOn: Boolean = true) {
        val s = "$maneuver|$distText|$roadText|$totalText|$totalPos|$accent|$night|$waiting|" +
            "$textScale|$exit|$clockwise|${if (exitAngle.isNaN()) "-" else Math.round(exitAngle)}|" +
            "${sides?.joinToString(",") { Math.round(it).toString() }}|$area|" +
            "$arrowSize|$arrowW|$arrowPx|$arrowPy|$arrowTilt|$distSize|$distW|$distPx|$distPy|$totalPx|$totalPy|$totalW|$totalH|" +
            "$addrText|$addrPx|$addrPy|$addrW|$addrH|$waitingFace|$waitingText|$poloSize|$poloPx|$poloPy|" +
            "$poloBreath|$turnOn|" +
            lanes.joinToString(";") { (d, on) -> d.joinToString(",") { "${it.first}${if (it.second) 1 else 0}" } + (if (on) "*" else "") }
        if (s == sig) return
        sig = s
        this.maneuver = maneuver; this.distText = distText; this.roadText = roadText
        this.totalText = totalText; this.totalPos = totalPos; this.accent = accent
        this.night = night; this.waiting = waiting; this.textScale = textScale
        this.exit = exit; this.clockwise = clockwise; this.exitAngle = exitAngle
        this.sides = sides; this.area = area
        this.arrowSize = arrowSize; this.arrowW = arrowW; this.arrowPx = arrowPx; this.arrowPy = arrowPy
        this.arrowTilt = arrowTilt
        this.distSize = distSize; this.distW = distW; this.distPx = distPx; this.distPy = distPy
        this.totalW = totalW; this.totalH = totalH
        this.totalPx = totalPx; this.totalPy = totalPy
        this.addrText = addrText; this.addrPx = addrPx; this.addrPy = addrPy
        this.addrW = addrW; this.addrH = addrH
        this.lanes = lanes
        this.waitingFace = waitingFace
        this.waitingText = waitingText
        this.poloSize = poloSize; this.poloPx = poloPx; this.poloPy = poloPy
        this.poloBreath = poloBreath
        this.turnOn = turnOn
        invalidate()
    }

    /** [c] at alpha [a], its colour unchanged. */
    private fun alpha(c: Int, a: Int): Int = (a.coerceIn(0, 255) shl 24) or (c and 0x00FFFFFF)

    /** [c] darkened by [f], as the Immersive card's fill is shaded for white writing. */
    private fun shade(c: Int, f: Float): Int {
        val r = (((c shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** [c] lightened towards white by [f] (the bright edge and filament of the neon tube). */
    private fun lighten(c: Int, f: Float): Int {
        fun ch(shift: Int): Int {
            val v = (c shr shift) and 0xFF
            return (v + (255 - v) * f).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        // day wears a light ground with the accent darkened to read on
        // it; night is the black neon HUD it has always been. The two
        // profiles share every size and place - only the paint changes,
        // so neither light's tuning moves the other's
        val day = !night
        val accent = if (day) {
            val lum = (0.299f * android.graphics.Color.red(this.accent) +
                0.587f * android.graphics.Color.green(this.accent) +
                0.114f * android.graphics.Color.blue(this.accent)) / 255f
            shade(this.accent, if (lum > 0.75f) 0.42f else if (lum > 0.55f) 0.58f
                else if (lum > 0.35f) 0.78f else 1f)
        } else this.accent
        canvas.drawColor(if (day) 0xFFF2F4F7.toInt()
            else android.graphics.Color.BLACK)
        // the part of the display the driver can see, in this view's own coordinates
        val a = area
        val left = (a?.left ?: 0).toFloat().coerceIn(0f, w)
        val top = (a?.top ?: 0).toFloat().coerceIn(0f, h)
        val right = (a?.right ?: width).toFloat().coerceIn(minOf(left + 1f, w), w)
        val bottom = (a?.bottom ?: height).toFloat().coerceIn(minOf(top + 1f, h), h)
        val aw = right - left; val ah = bottom - top
        // one cluster unit in pixels: the window is about 1010x376, the preview a miniature of it
        val u = minOf(aw / 1010f, ah / 376f)
        if (waiting) {
            // another waiting face (imported video/GIF or 3D vehicle) is
            // drawn by its own view over this one: the phrase must not
            // show through behind it, so only the black stays. Callers
            // pass "phrase" again when that face fails to play/render,
            // so the message returns under the error said over it
            if (waitingFace != "phrase") return
            // no route: the waiting message in the arrows' own neon tube -
            // a blurred glow, a bright edge, a translucent body the black
            // shows through and a bright filament - breathing gently at the
            // size and place picked in the menus. There is no built-in car
            // behind it any more: an imported GLB shows in the phone
            // preview, and this message is the waiting face here and there
            // alike (the preview's Filament view draws over it when a model
            // is imported). Redrawn on the breathing tick, asked for only
            // while this view is on screen
            val breath = poloBreath.coerceIn(0, 200) / 100f
            val t = android.os.SystemClock.uptimeMillis() / 4500.0 * 2.0 * Math.PI
            val pulse = (0.5 + 0.5 * kotlin.math.sin(t)).toFloat()
            val glowA = ((if (night) 165 else 95) * (0.75f + 0.25f * breath * pulse)).toInt()
            val edge = if (day) shade(accent, 0.8f) else lighten(accent, 0.35f)
            val filament = if (day) shade(accent, 0.55f) else lighten(accent, 0.65f)
            paint.typeface = boldFace
            paint.textAlign = android.graphics.Paint.Align.CENTER
            // sized to the window, then by the waiting face's own percent,
            // shrinking to fit rather than running off the glass
            var textSize = 92f * u * poloSize.coerceIn(50, 200) / 100f *
                (1f + 0.012f * breath * pulse) * textScale
            paint.textSize = textSize
            val maxW = aw * 0.92f
            val measured = paint.measureText(waitingText)
            if (measured > maxW && measured > 0f) {
                textSize *= maxW / measured
                paint.textSize = textSize
            }
            val cx = (left + aw / 2f + poloPx * u)
                .coerceIn(left + aw * 0.1f, right - aw * 0.1f)
            val bob = (kotlin.math.sin(t) * 7.0 * breath).toFloat()
            val cy = (top + ah / 2f + poloPy * u + bob * u)
                .coerceIn(top + ah * 0.15f, bottom - ah * 0.15f)
            val baseline = cy - (paint.descent() + paint.ascent()) / 2f
            paint.style = android.graphics.Paint.Style.FILL
            // the glow round the tube
            paint.maskFilter = android.graphics.BlurMaskFilter(
                14f * u, android.graphics.BlurMaskFilter.Blur.NORMAL)
            paint.color = alpha(accent, glowA)
            canvas.drawText(waitingText, cx, baseline, paint)
            canvas.drawText(waitingText, cx, baseline, paint)
            paint.maskFilter = null
            // the bright edge of the tube
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = maxOf(1f, 2.4f * u)
            paint.color = alpha(edge, 255)
            canvas.drawText(waitingText, cx, baseline, paint)
            // the translucent body: the black shows through the colour
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = alpha(accent, if (night) 115 else 155)
            canvas.drawText(waitingText, cx, baseline, paint)
            // the bright filament down the middle
            paint.color = alpha(filament, 235)
            canvas.drawText(waitingText, cx, baseline, paint)
            paint.typeface = android.graphics.Typeface.DEFAULT
            paint.textAlign = android.graphics.Paint.Align.LEFT
            // breathing zerada: a frase é uma foto, sem redraw com blur em software
            if (isShown && breath > 0f) postInvalidateDelayed(72L)
            return
        }
        val dim = if (waiting) 0.35f else if (turnOn) 1f else 0f
        val glowA = ((if (night) 165 else 95) * dim).toInt()
        val edge = if (day) shade(accent, 0.8f) else lighten(accent, 0.35f)
        val filament = if (day) shade(accent, 0.55f) else lighten(accent, 0.65f)

        // ---- the big arrow, left of centre, in the turn card arrow's own 48-unit geometry ----
        // its size and place are the driver's, as the turn card's are: a percent of the size
        // it has always had, and 20 px nudges from where it has always sat (cluster pixels,
        // scaled by u, so the preview miniature moves in proportion). The centre is held
        // inside the visible area by about the glyph's own reach, so it can be pushed to a
        // corner but never lost off the window, even at 200% - where the box is taller than
        // the window and only the glow and the box's empty corners run past the edges
        // width and height apart: the glyph's box is as wide and as tall as picked
        // (both read as the old one size until moved, so nothing jumps)
        val box = 262f * u * arrowSize.coerceIn(10, 200) / 100f
        val boxW = 262f * u * arrowW.coerceIn(10, 200) / 100f
        val sx = boxW / 48f; val sy = box / 48f
        val s = minOf(sx, sy)
        val insetX = minOf(boxW * 0.34f, aw / 2f); val insetY = minOf(box * 0.34f, ah / 2f)
        val acx = (left + aw * 0.335f + arrowPx * u).coerceIn(left + insetX, right - insetX)
        val acy = (top + ah / 2f + arrowPy * u).coerceIn(top + insetY, bottom - insetY)
        var ox = acx - boxW / 2f
        val oy = acy - box / 2f
        fun px(x: Float) = ox + x * sx
        fun py(y: Float) = oy + y * sy
        // the tube's thickness follows both axes (the geometric mean), so height
        // alone thickens it too instead of stopping at the width's scale
        val sw = 7f * kotlin.math.sqrt(sx * sy)

        fun neonStroke(path: android.graphics.Path, width: Float = sw) {
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeCap = android.graphics.Paint.Cap.ROUND
            paint.strokeJoin = android.graphics.Paint.Join.ROUND
            // the glow round the tube
            paint.maskFilter = android.graphics.BlurMaskFilter(6f * s, android.graphics.BlurMaskFilter.Blur.NORMAL)
            paint.strokeWidth = width * 1.9f
            paint.color = alpha(accent, glowA)
            canvas.drawPath(path, paint)
            paint.maskFilter = null
            // the bright edge of the tube
            paint.strokeWidth = width * 1.22f
            paint.color = alpha(edge, (255 * dim).toInt())
            canvas.drawPath(path, paint)
            // the translucent body: the black shows through the colour
            paint.strokeWidth = width * 0.94f
            paint.color = alpha(accent, ((if (night) 115 else 155) * dim).toInt())
            canvas.drawPath(path, paint)
            // the bright filament down the middle
            paint.strokeWidth = width * 0.24f
            paint.color = alpha(filament, (235 * dim).toInt())
            canvas.drawPath(path, paint)
        }
        fun neonHead(path: android.graphics.Path) {
            paint.maskFilter = android.graphics.BlurMaskFilter(6f * s, android.graphics.BlurMaskFilter.Blur.NORMAL)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = alpha(accent, glowA)
            canvas.drawPath(path, paint)
            paint.maskFilter = null
            paint.color = alpha(accent, ((if (night) 140 else 175) * dim).toInt())
            canvas.drawPath(path, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeJoin = android.graphics.Paint.Join.ROUND
            paint.strokeWidth = 1.7f * s
            paint.color = alpha(edge, (255 * dim).toInt())
            canvas.drawPath(path, paint)
        }
        fun fadedStroke(path: android.graphics.Path, width: Float = sw) {
            // the roads not taken: the same colour, barely there, no glow
            paint.maskFilter = null
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeCap = android.graphics.Paint.Cap.ROUND
            paint.strokeJoin = android.graphics.Paint.Join.ROUND
            paint.strokeWidth = width
            paint.color = alpha(accent, (52 * dim).toInt())
            canvas.drawPath(path, paint)
        }
        fun notched(ex: Float, ey: Float, ux: Float, uy: Float, len: Float = 11f, wing: Float = 9.5f) {
            val qx = -uy; val qy = ux
            val head = android.graphics.Path().apply {
                moveTo(px(ex + ux * len), py(ey + uy * len))
                lineTo(px(ex + qx * wing), py(ey + qy * wing))
                lineTo(px(ex + ux * 2.5f), py(ey + uy * 2.5f))
                lineTo(px(ex - qx * wing), py(ey - qy * wing))
                close()
            }
            neonHead(head)
        }

        // with lane data active, the lanes stand where the big arrow stands instead of
        // under the distance: every lane, left to right, the ones to use lit in the
        // accent and the rest dim, each with its own arrows. The row is sized and placed
        // by the arrow's own size and 20 px nudges, wider than the arrow's box so the
        // cells stay large - two or three lanes keep the full cell, four share the row,
        // six and more shrink further, none dropped or cut - and held whole inside the
        // visible area. No lane data: the big manoeuvre arrow, as before
        val lanesActive = lanes.size >= 2 && !waiting
        val laneCellW = if (lanesActive)
            minOf(boxW * 1.55f / lanes.size, (aw - 16f * u) / lanes.size) else 0f
        // no cap tying the cell height to its width: that cap (1.6x the cell width)
        // swallowed the height percent whole once past it - the lanes never grew
        val laneCellH = if (lanesActive) minOf(box, ah - 16f * u) else 0f
        val laneRowW = laneCellW * lanes.size
        val laneCx = (left + aw * 0.335f + arrowPx * u).coerceIn(
            left + laneRowW / 2f, maxOf(left + laneRowW / 2f, right - laneRowW / 2f))
        val laneCy = (top + ah / 2f + arrowPy * u).coerceIn(
            top + laneCellH / 2f, maxOf(top + laneCellH / 2f, bottom - laneCellH / 2f))

        // one fixed vertical axis for the arrow, whatever manoeuvre it draws: the
        // glyph's own horizontal extent (stem, head and wings, in the 48-unit box;
        // the faded roads not taken do not count) is centred on acx, so a straight
        // arrow, a right turn and the arrival flag all stand on the same centre line
        // instead of dancing sideways with each model's shape. The lanes' row is
        // already centred on laneCx the same way, however many lanes there are
        if (!lanesActive) {
            val uManAxis = maneuver.uppercase()
            val glyphCx = when {
                uManAxis.startsWith("ARRIVE") -> 26f // pole at 14, flag to 38
                uManAxis == "MAKE_UTURN" || uManAxis == "ROUNDABOUT_BACK" ||
                    uManAxis == "LEFT_U_TURN" || uManAxis == "RIGHT_U_TURN" ->
                    // stem and arc span 16..32, the head reaches 8 or 40
                    if (uManAxis == "RIGHT_U_TURN" ||
                        (uManAxis != "LEFT_U_TURN" && clockwise)) 28f else 20f
                uManAxis.startsWith("ROUNDABOUT") -> {
                    // the ring spans 13.5..34.5; the exit head may reach past it
                    // (the same sums the drawing branch below makes)
                    val raw = if (exitAngle.isFinite()) exitAngle else Geo.maneuverAngle(maneuver)
                    val r180 = ((raw % 360f) + 540f) % 360f - 180f
                    val turn = (Math.round(r180 / 45f) * 45f).toFloat().coerceIn(-135f, 135f)
                    fun wrap(d: Float) = ((d % 360f) + 360f) % 360f
                    val exitDeg = turn - 90f
                    var sweep = if (clockwise) wrap(exitDeg - 90f) else -wrap(90f - exitDeg)
                    if (kotlin.math.abs(sweep) < 25f) sweep = if (clockwise) 335f else -335f
                    val endDeg = Math.toRadians((90f + sweep).toDouble())
                    val dx = kotlin.math.cos(endDeg).toFloat()
                    val dy = kotlin.math.sin(endDeg).toFloat()
                    val ex = 24f + dx * 14.1f
                    val tipX = ex + dx * 9f
                    val wingX1 = ex - dy * 7.5f
                    val wingX2 = ex + dy * 7.5f
                    (minOf(13.5f, tipX, wingX1, wingX2) +
                        maxOf(34.5f, tipX, wingX1, wingX2)) / 2f
                }
                else -> {
                    // stem at 24, head centred 11 units along the turn, tip 11 more,
                    // wings 9.5 to each side of the head
                    val r = Math.toRadians(Geo.maneuverAngle(maneuver).toDouble())
                    val ux = kotlin.math.sin(r).toFloat()
                    val uy = -kotlin.math.cos(r).toFloat()
                    val ex = 24f + ux * 11f
                    (minOf(24f, ex + ux * 11f, ex - uy * 9.5f, ex + uy * 9.5f) +
                        maxOf(24f, ex + ux * 11f, ex - uy * 9.5f, ex + uy * 9.5f)) / 2f
                }
            }
            ox += (24f - glyphCx) * sx
        }

        // the arrow - or the lanes in its place - laid back in perspective by the angle
        // picked in the menus: the whole glyph (glow, bright edge, translucent body,
        // filament, faded roads, the ring and its exit number; or every lane cell) is
        // drawn through one matrix mapping its box to a trapezoid - foreshortened
        // vertically by cos(angle) and narrowed at the far (top) end by half of
        // sin(angle), the near (bottom) end keeping its width - as if lying on the road
        // seen from the car. 0 degrees is the flat picture it has always been, untouched;
        // the distance block and trip pill below are restored out of it
        canvas.save()
        val tiltDeg = arrowTilt.coerceIn(0, 60)
        if (tiltDeg > 0) {
            val tiltRad = Math.toRadians(tiltDeg.toDouble())
            val srcCx = if (lanesActive) laneCx else acx
            val srcCy = if (lanesActive) laneCy else acy
            val srcHalfW = (if (lanesActive) laneRowW else boxW) / 2f
            val srcHalfH = (if (lanesActive) laneCellH else box) / 2f
            val halfH = srcHalfH * kotlin.math.cos(tiltRad).toFloat()
            val topHalf = srcHalfW * (1.0 - 0.5 * kotlin.math.sin(tiltRad)).toFloat()
            val src = floatArrayOf(
                srcCx - srcHalfW, srcCy - srcHalfH, srcCx + srcHalfW, srcCy - srcHalfH,
                srcCx + srcHalfW, srcCy + srcHalfH, srcCx - srcHalfW, srcCy + srcHalfH)
            val dst = floatArrayOf(
                srcCx - topHalf, srcCy - halfH, srcCx + topHalf, srcCy - halfH,
                srcCx + srcHalfW, srcCy + halfH, srcCx - srcHalfW, srcCy + halfH)
            val mtx = android.graphics.Matrix()
            if (mtx.setPolyToPoly(src, 0, dst, 0, 4)) canvas.concat(mtx)
        }
        val uMan = maneuver.uppercase()
        if (lanesActive) {
            val laneTop = laneCy - laneCellH / 2f
            val gap = minOf(8f * u, laneCellW * 0.12f)
            lanes.forEachIndexed { i, lane ->
                val x0 = laneCx - laneRowW / 2f + i * laneCellW
                val cell = android.graphics.RectF(
                    x0 + gap / 2f, laneTop, x0 + laneCellW - gap / 2f, laneTop + laneCellH)
                paint.maskFilter = null
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = if (lane.second) alpha(accent, (72 * dim).toInt())
                    else alpha(if (day) 0xFF1A2233.toInt() else android.graphics.Color.WHITE, (26 * dim).toInt())
                canvas.drawRoundRect(cell, laneCellW * 0.18f, laneCellW * 0.18f, paint)
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = (laneCellW * 0.025f).coerceAtLeast(1f)
                paint.color = if (lane.second) alpha(lighten(accent, 0.3f), (255 * dim).toInt())
                    else alpha(if (day) 0xFF1A2233.toInt() else android.graphics.Color.WHITE, (90 * dim).toInt())
                canvas.drawRoundRect(cell, laneCellW * 0.18f, laneCellW * 0.18f, paint)
                val cx = x0 + laneCellW / 2f
                val baseY = laneTop + laneCellH * 0.88f
                val midY = laneTop + laneCellH * 0.52f
                val len = laneCellH * 0.34f
                for ((dir, hit) in lane.first.sortedBy { it.second }) {
                    val ang = when (dir) {
                        "SLIGHT_LEFT" -> -45f; "LEFT" -> -90f; "SHARP_LEFT" -> -135f; "LEFT_U_TURN" -> -180f
                        "SLIGHT_RIGHT" -> 45f; "RIGHT" -> 90f; "SHARP_RIGHT" -> 135f; "RIGHT_U_TURN" -> 180f
                        else -> 0f
                    }
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeCap = android.graphics.Paint.Cap.ROUND
                    paint.strokeJoin = android.graphics.Paint.Join.ROUND
                    paint.strokeWidth = (laneCellW * 0.09f).coerceAtLeast(1.5f)
                    // the way to go glows in the accent, on top; the lane's other
                    // directions and the lanes not to use stay dim
                    if (hit) {
                        paint.maskFilter = android.graphics.BlurMaskFilter(
                            laneCellW * 0.08f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                        paint.color = alpha(accent, glowA)
                        paint.strokeWidth = (laneCellW * 0.17f).coerceAtLeast(2f)
                        canvas.drawLine(cx, baseY, cx, midY, paint)
                        canvas.save()
                        canvas.rotate(ang, cx, midY)
                        canvas.drawLine(cx, midY, cx, midY - len, paint)
                        canvas.restore()
                        paint.maskFilter = null
                        paint.strokeWidth = (laneCellW * 0.09f).coerceAtLeast(1.5f)
                    }
                    paint.color = when {
                        hit -> alpha(lighten(accent, 0.35f), (255 * dim).toInt())
                        lane.second -> alpha(if (day) 0xFF1A2233.toInt() else android.graphics.Color.WHITE, (150 * dim).toInt())
                        else -> alpha(if (day) 0xFF1A2233.toInt() else android.graphics.Color.WHITE, (120 * dim).toInt())
                    }
                    canvas.drawLine(cx, baseY, cx, midY, paint)
                    canvas.save()
                    canvas.rotate(ang, cx, midY)
                    val tipY = midY - len
                    val hd = laneCellW * 0.16f
                    canvas.drawLine(cx, midY, cx, tipY, paint)
                    canvas.drawLine(cx, tipY, cx - hd, tipY + hd, paint)
                    canvas.drawLine(cx, tipY, cx + hd, tipY + hd, paint)
                    canvas.restore()
                }
            }
            paint.maskFilter = null
            paint.style = android.graphics.Paint.Style.FILL
        } else when {
            uMan.startsWith("ARRIVE") -> {
                // the destination flag, neon like the rest
                neonStroke(android.graphics.Path().apply {
                    moveTo(px(14f), py(42f)); lineTo(px(14f), py(6f)) })
                neonHead(android.graphics.Path().apply {
                    moveTo(px(14f), py(8f)); lineTo(px(38f), py(8f)); lineTo(px(32f), py(16f))
                    lineTo(px(38f), py(24f)); lineTo(px(14f), py(24f)); close() })
            }
            uMan == "MAKE_UTURN" || uMan == "ROUNDABOUT_BACK" ||
                uMan == "LEFT_U_TURN" || uMan == "RIGHT_U_TURN" -> {
                val rightReturn = uMan == "RIGHT_U_TURN" || (uMan != "LEFT_U_TURN" && clockwise)
                val x = if (rightReturn) 16f else 32f
                val otherX = if (rightReturn) 32f else 16f
                val path = android.graphics.Path().apply {
                    moveTo(px(x), py(44f)); lineTo(px(x), py(20f))
                    arcTo(android.graphics.RectF(px(16f), py(8f), px(32f), py(32f)),
                        if (rightReturn) 180f else 0f, if (rightReturn) 180f else -180f, false)
                    lineTo(px(otherX), py(30f))
                }
                neonStroke(path)
                neonHead(android.graphics.Path().apply {
                    if (rightReturn) { moveTo(px(24f), py(28f)); lineTo(px(40f), py(28f)); lineTo(px(32f), py(40f)) }
                    else { moveTo(px(8f), py(28f)); lineTo(px(24f), py(28f)); lineTo(px(16f), py(40f)) }
                    close()
                })
            }
            uMan.startsWith("ROUNDABOUT") -> {
                // the ring, the road in at the bottom and the exit taken, in the real exit's
                // direction when the route data has it (the turn card's own sums)
                val cx = 24f; val cy = 23f; val rr = 10.5f
                val raw = if (exitAngle.isFinite()) exitAngle else Geo.maneuverAngle(maneuver)
                val r180 = ((raw % 360f) + 540f) % 360f - 180f
                val turn = (Math.round(r180 / 45f) * 45f).toFloat().coerceIn(-135f, 135f)
                fun wrap(d: Float) = ((d % 360f) + 360f) % 360f
                val exitDeg = turn - 90f
                var sweep = if (clockwise) wrap(exitDeg - 90f) else -wrap(90f - exitDeg)
                if (kotlin.math.abs(sweep) < 25f) sweep = if (clockwise) 335f else -335f
                val endDeg = Math.toRadians((90f + sweep).toDouble())
                val dx = kotlin.math.cos(endDeg).toFloat()
                val dy = kotlin.math.sin(endDeg).toFloat()
                // the whole ring and the other roads, faded
                fadedStroke(android.graphics.Path().apply {
                    addOval(android.graphics.RectF(px(cx - rr), py(cy - rr), px(cx + rr), py(cy + rr)),
                        android.graphics.Path.Direction.CW) }, 5f * kotlin.math.sqrt(sx * sy))
                for (g in (sides?.map { it.toFloat() } ?: listOf(-90f, 0f, 90f))) {
                    val diff = kotlin.math.abs(((g - turn + 540f) % 360f) - 180f)
                    if (diff < 35f) continue
                    val gd = Math.toRadians((g - 90f).toDouble())
                    val gx = kotlin.math.cos(gd).toFloat(); val gy = kotlin.math.sin(gd).toFloat()
                    fadedStroke(android.graphics.Path().apply {
                        moveTo(px(cx + gx * rr), py(cy + gy * rr))
                        lineTo(px(cx + gx * (rr + 10f)), py(cy + gy * (rr + 10f))) }, 6f * s)
                }
                // the way round, neon: in at the bottom, round the ring, out the exit
                neonStroke(android.graphics.Path().apply {
                    moveTo(px(24f), py(46f)); lineTo(px(24f), py(cy + rr)) })
                neonStroke(android.graphics.Path().apply {
                    arcTo(android.graphics.RectF(px(cx - rr), py(cy - rr), px(cx + rr), py(cy + rr)),
                        90f, sweep, false) })
                val ex = cx + dx * (rr + 3.6f); val ey = cy + dy * (rr + 3.6f)
                neonStroke(android.graphics.Path().apply {
                    moveTo(px(cx + dx * rr), py(cy + dy * rr)); lineTo(px(ex), py(ey)) })
                notched(ex, ey, dx, dy, len = 9f, wing = 7.5f)
                if (exit in 1..20) {
                    // the exit's number in the middle of the ring, in the accent
                    paint.style = android.graphics.Paint.Style.FILL
                    paint.color = alpha(accent, (235 * dim).toInt())
                    paint.typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    paint.textAlign = android.graphics.Paint.Align.CENTER
                    paint.textSize = (if (exit >= 10) 8f else 10f) * sy
                    paint.textScaleX = (sx / sy).coerceIn(0.1f, 2f)
                    val b = android.graphics.Rect()
                    paint.getTextBounds(exit.toString(), 0, exit.toString().length, b)
                    canvas.drawText(exit.toString(), px(cx), py(cy) - (b.top + b.bottom) / 2f, paint)
                }
            }
            else -> {
                // an ordinary turn, a curve, keeping a lane or a fork: the arrow bends at its
                // kind's angle, the branch not taken (or the junction's other roads) faded
                val angle = Geo.maneuverAngle(maneuver)
                val r = Math.toRadians(angle.toDouble())
                val ux = kotlin.math.sin(r).toFloat(); val uy = -kotlin.math.cos(r).toFloat()
                val by = 30f
                val keep = uMan.startsWith("KEEP_") || uMan.contains("FORK")
                val realSides = if (keep) emptyList() else sides.orEmpty().mapNotNull { d ->
                    if (kotlin.math.abs(d) >= 160.0) return@mapNotNull null
                    var q = Math.round(d / 45.0) * 45.0
                    if (q == 0.0 && kotlin.math.abs(d) > 15.0) q = if (d < 0) -45.0 else 45.0
                    q = q.coerceIn(-135.0, 135.0)
                    if (kotlin.math.abs(((q - angle + 540.0) % 360.0) - 180.0) < 40.0) null else q
                }.distinct()
                for (d in realSides) {
                    val a2 = Math.toRadians(d)
                    val sx = kotlin.math.sin(a2).toFloat(); val sy = -kotlin.math.cos(a2).toFloat()
                    fadedStroke(android.graphics.Path().apply {
                        moveTo(px(24f), py(by)); lineTo(px(24f + sx * 21f), py(by + sy * 21f)) })
                }
                if (keep) {
                    val o = Math.toRadians(if (angle < 0f) 30.0 else -30.0)
                    val qx2 = kotlin.math.sin(o).toFloat(); val qy2 = -kotlin.math.cos(o).toFloat()
                    fadedStroke(android.graphics.Path().apply {
                        moveTo(px(24f), py(46f)); lineTo(px(24f), py(by + 4f))
                        quadTo(px(24f), py(by), px(24f + qx2 * 4f), py(by + qy2 * 4f))
                        lineTo(px(24f + qx2 * 13f), py(by + qy2 * 13f))
                    })
                }
                val ex = 24f + ux * 11f; val ey = by + uy * 11f
                neonStroke(android.graphics.Path().apply {
                    moveTo(px(24f), py(45f))
                    if (kotlin.math.abs(angle) < 1f) lineTo(px(24f), py(ey))
                    else {
                        lineTo(px(24f), py(by + 4f))
                        quadTo(px(24f), py(by), px(24f + ux * 4f), py(by + uy * 4f))
                        lineTo(px(ex), py(ey))
                    }
                })
                notched(ex, ey, ux, uy)
            }
        }

        canvas.restore()

        // ---- the turn's distance, large, with the road under it, one block ----
        // sized and placed by the driver like the arrow: a percent on top of the text size,
        // and 20 px nudges from where it has always sat. The road wraps over up to three
        // lines at that size instead of ending in an ellipsis - the whole next step shows,
        // and the wrap width grows with the size picked, so a bigger block wraps wider and
        // shifts left to stay in the window rather than cutting the text. The lanes are
        // not repeated here: while they are active they stand in the arrow's place above.
        // Held inside the visible area by its own measured width and height, so it stops
        // at the edge instead of running off. Distance and road lines are centred on
        // the block's fixed axis, not left-aligned: a short road under a long distance
        // (or the other way round) read as crooked, and the axis itself does not move
        // with the content, only with the driver's nudges
        paint.maskFilter = null
        paint.style = android.graphics.Paint.Style.FILL
        paint.textAlign = android.graphics.Paint.Align.LEFT
        // word wrap at [wrapW] with the road font already set on the paint; a word longer
        // than a line is broken by characters, so no text is ever left out
        fun wrapRoad(wrapW: Float): List<String> {
            if (roadText.isBlank()) return emptyList()
            val lines = ArrayList<String>()
            var line = ""
            fun push() { if (line.isNotBlank()) lines += line.trim(); line = "" }
            for (word0 in roadText.split(' ')) {
                var word = word0
                while (word.isNotEmpty() && paint.measureText(word) > wrapW) {
                    // break the long word itself across lines
                    var cut = word.length
                    while (cut > 1 && paint.measureText(word.substring(0, cut)) > wrapW) cut--
                    val head = word.substring(0, cut)
                    if (line.isBlank()) lines += head else { push(); lines += head }
                    word = word.substring(cut)
                }
                if (word.isEmpty()) continue
                val joined = if (line.isBlank()) word else "$line $word"
                if (paint.measureText(joined) <= wrapW) line = joined else { push(); line = word }
            }
            push()
            return lines
        }
        // height % stretches the whole block on the vertical at draw time (canvas
        // scaleY below); the layout itself is at the base size, width % stretching
        // the writing sideways. Height as the font size alone, compensated by
        // textScaleX = W/H, read as no change at all
        // writing uniform by the geometric mean of width/height, the axis
        // stretches taking up the rest: same block size on the glass,
        // letters that grow with it instead of stretching/squashing
        val distContent = kotlin.math.sqrt(
            distW.coerceIn(10, 200) * distSize.coerceIn(10, 200) / 10000f)
        val distHScale = distSize.coerceIn(10, 200) / (100f * distContent)
        var ds = 1f
        var roadLines: List<String> = emptyList()
        var roadShrink = 1f
        var blockW = 0f
        var topOff = 0f
        var botOff = 0f
        // laid out twice at most: if the block at the picked size is taller than the
        // window (200% with three lines), it is scaled down just enough
        // to fit whole - everything still shows, nothing is cut off the edge
        for (pass in 0..1) {
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            paint.textSize = 66f * u * textScale * ds * distContent
            paint.textScaleX = (distW.coerceIn(10, 200) / (100f * distContent)).coerceIn(0.05f, 4.5f)
            val distMeasW = paint.measureText(distText)
            // width % stretches the writing sideways: the wrap room follows it too,
            // so a wider pick always shows and a short road still makes a narrower
            // block than a long one
            val wrapW = minOf(aw - 16f * u, maxOf(distMeasW,
                440f * u * textScale * ds * distW.coerceIn(10, 200) / 100f))
            roadShrink = 1f
            roadLines = emptyList()
            if (roadText.isNotBlank()) {
                // up to three lines; a step too long even for that shrinks its own font
                // a little at a time until it fits whole, rather than ending in "..."
                while (true) {
                    paint.typeface = android.graphics.Typeface.DEFAULT
                    paint.textSize = 29f * u * textScale * ds * roadShrink * distContent
                    roadLines = wrapRoad(wrapW)
                    if (roadLines.size <= 3 || roadShrink <= 0.55f) break
                    roadShrink -= 0.05f
                }
            }
            val roadW = roadLines.maxOfOrNull { paint.measureText(it) } ?: 0f
            blockW = minOf(maxOf(distMeasW, roadW), aw - 16f * u)
            topOff = 66f * u * textScale * ds * distContent
            botOff = if (roadLines.isEmpty()) 14f * u * textScale * ds * distContent
                else (44f + (roadLines.size - 1) * 36f * roadShrink + 12f) * u * textScale * ds * distContent
            val blockH = (topOff + botOff) * distHScale + 8f * u
            if (pass == 1 || blockH <= ah) break
            ds *= (ah / blockH).coerceIn(0.4f, 1f)
        }
        // the block's axis is fixed, not measured from its left edge: anchoring the
        // edge made the centre walk right as the distance text or the road grew
        // ("500 m" against "1,2 km", a short street against a long one), so the
        // writing danced sideways while driving. The axis sits where a full-width
        // block's centre has always sat, moved only by the driver's own nudges;
        // the block grows and shrinks around it, held whole inside the visible
        // area. Distance and every road line stay centred on it
        val axisX = (left + aw * 0.545f + distPx * u + 220f * u * textScale)
            .coerceIn(left + 8f * u + blockW / 2f,
                maxOf(left + 8f * u + blockW / 2f, right - 8f * u - blockW / 2f))
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        paint.textSize = 66f * u * textScale * ds * distContent
        paint.color = alpha(if (waiting) 0xFF9AA4B5.toInt()
            else if (day) shade(accent, 0.85f) else lighten(accent, 0.25f),
            (255 * dim).toInt())
        if (!waiting) paint.setShadowLayer(16f * u, 0f, 0f, alpha(accent, glowA))
        val distY = (top + ah / 2f + (if (roadLines.isEmpty()) 22f else 2f) * u * textScale * ds * distContent * distHScale + distPy * u)
            .coerceIn(top + 4f * u + topOff * distHScale,
                maxOf(top + 4f * u + topOff * distHScale, bottom - 4f * u - botOff * distHScale))
        canvas.save()
        canvas.scale(1f, distHScale, axisX, distY)
        canvas.drawText(distText, axisX, distY, paint)
        paint.clearShadowLayer()
        if (roadLines.isNotEmpty()) {
            paint.typeface = android.graphics.Typeface.DEFAULT
            paint.textSize = 29f * u * textScale * ds * roadShrink * distContent
            paint.color = alpha(if (day) 0xFF1A2233.toInt() else android.graphics.Color.WHITE, (235 * dim).toInt())
            roadLines.forEachIndexed { i, line ->
                canvas.drawText(line, axisX,
                    distY + (44f + i * 36f * roadShrink) * u * textScale * ds * distContent, paint)
            }
        }
        canvas.restore()
        paint.textScaleX = 1f
        // ---- the trip figures apart, in their own pill at the chosen place ----
        if (totalText.isNotBlank()) {
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            // height % stretches the whole pill on the vertical at draw time, as
            // the distance block above; laid out at the base size here
            val totalContent = kotlin.math.sqrt(
                totalW.coerceIn(10, 200) * totalH.coerceIn(10, 200) / 10000f)
            val totalHScale = totalH.coerceIn(10, 200) / (100f * totalContent)
            val totalWScale = totalW.coerceIn(10, 200) / (100f * totalContent)
            paint.textSize = 27f * u * textScale * totalContent
            paint.textScaleX = 1f
            val tw = paint.measureText(totalText)
            val padX = 18f * u * totalContent
            val padY = 10f * u * totalContent
            // laid out at the base size, wrap-content; each percent stretches the
            // whole pill on its axis at draw time (canvas scale below), fill, edge,
            // padding and writing together - width used to stretch only the letters
            val pw = (tw + padX * 2) * totalWScale
            val ph = (paint.textSize + padY * 2) * totalHScale
            val gap = 14f * u
            // the anchor picked in the menus, then the driver's 20 px nudges from it
            // (cluster pixels, scaled by u, so the preview miniature moves in proportion),
            // held whole inside the visible area: pushed to an edge it stops there
            val pillX = (when (totalPos) {
                "tl", "bl" -> left + gap
                "tr", "br" -> right - gap - pw
                else -> left + (aw - pw) / 2f
            } + totalPx * u).coerceIn(left, maxOf(left, right - pw))
            val pillY = (when (totalPos) {
                "bl", "br", "cb" -> bottom - gap - ph
                else -> top + gap
            } + totalPy * u).coerceIn(top, maxOf(top, bottom - ph))
            val pill = android.graphics.RectF(pillX, pillY, pillX + pw / totalWScale, pillY + ph / totalHScale)
            canvas.save()
            canvas.scale(totalWScale, totalHScale, pillX, pillY)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = alpha(if (day) 0xFFFFFFFF.toInt() else 0xFF05070C.toInt(), 235)
            canvas.drawRoundRect(pill, ph / 2f, ph / 2f, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = (1.6f * u).coerceAtLeast(1f)
            paint.color = alpha(accent, 220)
            canvas.drawRoundRect(pill, ph / 2f, ph / 2f, paint)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = if (day) 0xFF1A2233.toInt() else android.graphics.Color.WHITE
            paint.textAlign = android.graphics.Paint.Align.CENTER
            val b = android.graphics.Rect()
            paint.getTextBounds(totalText, 0, totalText.length, b)
            canvas.drawText(totalText, pillX + pw / totalWScale / 2f, pillY + ph / totalHScale / 2f - (b.top + b.bottom) / 2f, paint)
            canvas.restore()
            paint.textScaleX = 1f
        }
        // ---- the arrival address, in its own card at the top centre ----
        // the alert pill's model filled with the HUD colour (shaded as the Immersive
        // card is), apart from the next step: the road line above stays the street.
        // Top centre to start with, clear of the arrow (left), the distance block
        // (right of centre) and the trip pill (centre bottom as it comes); nudged
        // 20 px a tap and sized width/height apart, as the other elements are, and
        // held whole inside the visible area. The address wraps over two lines
        // inside the width picked, the card hugging its words
        if (addrText.isNotBlank() && !waiting) {
            // height % stretches the whole card on the vertical at draw time, as
            // the trip pill above; laid out at the base size here
            val addrContent = kotlin.math.sqrt(
                addrW.coerceIn(10, 200) * addrH.coerceIn(10, 200) / 10000f)
            val ahScale = addrH.coerceIn(10, 200) / (100f * addrContent)
            val awScale = addrW.coerceIn(10, 200) / (100f * addrContent)
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            paint.textSize = 27f * u * textScale * addrContent
            paint.textScaleX = 1f
            paint.textAlign = android.graphics.Paint.Align.LEFT
            // base layout, wrap-content; the wrap room is the visible room divided
            // by the sideways stretch, so the card on the glass never passes it
            val maxTextW = minOf((aw - 64f * u) / awScale, 560f * u * textScale * addrContent)
            val lines = ArrayList<String>()
            var line = ""
            for (word in addrText.split(' ')) {
                val joined = if (line.isBlank()) word else "$line $word"
                if (paint.measureText(joined) <= maxTextW || line.isBlank()) line = joined
                else { lines += line; line = word }
            }
            if (line.isNotBlank()) lines += line
            val shown = if (lines.size <= 2) lines else listOf(lines[0],
                lines.drop(1).joinToString(" "))
            val textW = shown.maxOfOrNull { paint.measureText(it) } ?: 0f
            val padX = 18f * u * addrContent
            val padY = 10f * u * addrContent
            val pw = minOf((textW + padX * 2) * awScale, aw - 16f * u)
            val phBase = paint.textSize * shown.size + (shown.size - 1) * 6f * u * addrContent + padY * 2
            val ph = phBase * ahScale
            val gap = 14f * u
            val cardX = (left + (aw - pw) / 2f + addrPx * u)
                .coerceIn(left, maxOf(left, right - pw))
            val cardY = (top + gap + addrPy * u)
                .coerceIn(top, maxOf(top, bottom - ph))
            val lum = (0.299f * android.graphics.Color.red(accent) +
                0.587f * android.graphics.Color.green(accent) +
                0.114f * android.graphics.Color.blue(accent)) / 255f
            val f = if (lum > 0.75f) 0.5f else if (lum > 0.55f) 0.68f else 0.88f
            val card = android.graphics.RectF(cardX, cardY, cardX + pw / awScale, cardY + phBase)
            canvas.save()
            canvas.scale(awScale, ahScale, cardX, cardY)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = alpha(shade(accent, f), 235)
            canvas.drawRoundRect(card, 18f * u, 18f * u, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = (1.6f * u).coerceAtLeast(1f)
            paint.color = alpha(android.graphics.Color.WHITE, 90)
            canvas.drawRoundRect(card, 18f * u, 18f * u, paint)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.WHITE
            paint.textAlign = android.graphics.Paint.Align.CENTER
            shown.forEachIndexed { i, l ->
                val b = android.graphics.Rect()
                paint.getTextBounds(l, 0, l.length, b)
                val cy = cardY + padY + paint.textSize * (i + 0.5f) +
                    i * 6f * u * addrContent
                canvas.drawText(l, cardX + pw / awScale / 2f, cy - (b.top + b.bottom) / 2f, paint)
            }
            canvas.restore()
            paint.textScaleX = 1f
        }
    }
}

/**
 * The route timeline on the driver's display: the main screen's route bar (traffic colours, event markers,
 * progress) redrawn as a modern capsule, since the cluster has no Compose and the old drawing was a thin
 * line floating on the map. A dark glass capsule (the card's glass, so the two read as one family) carries
 * a thick rounded track: traffic colours blended into each other as the main screen's bar blends them, the
 * part already driven in the same palette two tones darker, a little side-profile car gliding along it, event discs on stems above the
 * track (dimmed once passed), and the destination flag in its disc at the end, as the main screen has it.
 * No figures of its own: time and distance already sit in the turn card, and repeating them here would
 * only crowd a small window.
 */
class ClusterTimelineView(ctx: android.content.Context) : android.view.View(ctx) {
    var levels: IntArray = IntArray(0)
    var events: List<Pair<Float, String>> = emptyList()
    var frac: Float = 0f
    /** Night light: the capsule goes a little more see-through, as the card's glass does after dark. */
    var night: Boolean = false
    /** The capsule fill's alpha from its transparency slider, or -1 for the day/night look it always
     *  had. Only the capsule fades; the track, car, discs and flag stay solid. */
    var bgAlpha: Int = -1
    /** The Immersive HUD accent (0: classic blue): the free-flowing stretch and the capsule edge. */
    var accent: Int = 0
    private var fracShown = -1f
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    /** [a] blended towards [b] by [t] (0-1), channel by channel, as the main screen's bar blends traffic. */
    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF; val y = (b shr shift) and 0xFF
            return (x + (y - x) * t).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val dens = resources.displayMetrics.density
        // progress arrives about once a second; the car glides between updates instead of jumping
        if (fracShown < 0f) fracShown = frac
        val diff = frac - fracShown
        if (kotlin.math.abs(diff) > 0.0004f) { fracShown += diff * 0.16f; postInvalidateDelayed(16L) } else fracShown = frac
        // the glass capsule: dark and see-through in both lights (it has to read over a pale day map and
        // not glare on the night one), with the brighter edge the glass panels have
        val cap = android.graphics.RectF(1f, 2f * dens, w - 1f, h - 2f * dens)
        val capR = cap.height() / 2f
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = if (bgAlpha >= 0) (bgAlpha shl 24) or 0x10151D else if (night) 0xA610151D.toInt() else 0xC210151D.toInt()
        canvas.drawRoundRect(cap, capR, capR, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = (1f * dens).coerceAtLeast(1f)
        paint.color = if (accent != 0) (0xB3 shl 24) or (accent and 0x00FFFFFF) else 0x38FFFFFF
        canvas.drawRoundRect(cap, capR, capR, paint)
        paint.style = android.graphics.Paint.Style.FILL
        // a whisper of light along the capsule's top, the glass catching it
        paint.style = android.graphics.Paint.Style.STROKE
        paint.color = 0x1FFFFFFF
        paint.strokeWidth = 1f * dens
        paint.strokeCap = android.graphics.Paint.Cap.ROUND
        canvas.drawLine(capR, cap.top + 1.5f * dens, w - capR, cap.top + 1.5f * dens, paint)
        paint.style = android.graphics.Paint.Style.FILL
        // the track, inset so the car and the flag disc sit inside the capsule at both ends
        val trackL = 16f * dens; val trackR = w - 16f * dens; val trackW = (trackR - trackL).coerceAtLeast(1f)
        val th = 10f * dens
        val cy = h - 15f * dens
        val y0 = cy - th / 2f
        // the road still to come, faint under the colours
        paint.color = 0x33FFFFFF
        canvas.drawRoundRect(trackL, y0, trackR, y0 + th, th / 2f, th / 2f, paint)
        val clip = android.graphics.Path().apply {
            addRoundRect(android.graphics.RectF(trackL, y0, trackR, y0 + th), th / 2f, th / 2f, android.graphics.Path.Direction.CW)
        }
        canvas.save(); canvas.clipPath(clip)
        val bins = levels.size
        if (bins > 0) {
            // as the main screen's bar: each patch of traffic first widened a little, so a short one on a
            // long trip still shows, then blended at its edges instead of stepping between colours
            val wide = IntArray(bins) { b ->
                var m = 0
                for (k in -2..2) { val i = b + k; if (i in 0 until bins && levels[i] > m) m = levels[i] }
                m
            }
            val bw = trackW / bins
            for (b in 0 until bins) {
                var sum = 0f; var wsum = 0f
                for (k in -1..1) {
                    val i = b + k; if (i !in 0 until bins) continue
                    val kw = 2f - kotlin.math.abs(k); sum += wide[i] * kw; wsum += kw
                }
                val v = sum / wsum
                val done = (b + 1f) / bins <= fracShown
                paint.color = when {
                    // driven: same palette as the way ahead, two tones darker
                    done -> blend(if (accent != 0) accent else 0xFF2F6BF6.toInt(), 0xFF000000.toInt(), 0.58f)
                    v <= 1f -> blend(if (accent != 0) accent else 0xFF2F6BF6.toInt(), 0xFFFFB020.toInt(), v)
                    else -> blend(0xFFFFB020.toInt(), 0xFFFF4D4D.toInt(), (v - 1f).coerceAtMost(1f))
                }
                canvas.drawRect(trackL + b * bw, y0, trackL + b * bw + bw + 0.6f, y0 + th, paint)
            }
        } else {
            paint.color = if (accent != 0) accent else 0xFF2F6BF6.toInt(); canvas.drawRect(trackL, y0, trackR, y0 + th, paint)
        }
        canvas.restore()
        // event discs above the track on fine stems, ones that would sit on top of each other (or on the
        // flag) left out, and dimmed once passed, so what is still ahead is what catches the eye
        val dotR = 6.5f * dens
        val ey = 12f * dens
        var lastX = -100f
        for ((f, kind) in events.sortedBy { it.first }) {
            val x = (trackL + f * trackW).coerceIn(dotR + 2f * dens,
                maxOf(dotR + 2f * dens, trackR - 18f * dens))
            if (x - lastX < 22f * dens) continue
            lastX = x
            val passed = f < fracShown - 0.001f
            paint.color = if (passed) 0x40FFFFFF else 0x59FFFFFF
            canvas.drawRect(x - 0.75f * dens, ey + dotR, x + 0.75f * dens, y0, paint)
            paint.color = if (passed) 0x99FFFFFF.toInt() else 0xFFFFFFFF.toInt()
            canvas.drawCircle(x, ey, dotR, paint)
            val dotCol = when (kind) {
                "camera", "avg" -> 0xFFB3261E.toInt()
                "works", "incident" -> 0xFFE8890C.toInt()
                "services" -> 0xFF4C8DFF.toInt()
                "zone" -> 0xFF127A6C.toInt()
                else -> 0xFF8E5CF0.toInt()
            }
            paint.color = if (passed) (0x99 shl 24) or (dotCol and 0x00FFFFFF) else dotCol
            canvas.drawCircle(x, ey, dotR * 0.55f, paint)
        }
        // the destination: a red flag in its white disc at the track's end, as the main screen's bar has it
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(trackR, ey, dotR, paint)
        val poleX = trackR - 2.5f * dens
        paint.color = 0xFF3A3F47.toInt()
        canvas.drawRect(poleX - 0.8f * dens, ey - 4f * dens, poleX + 0.8f * dens, ey + 4.5f * dens, paint)
        val flag = android.graphics.Path().apply {
            moveTo(poleX, ey - 4f * dens)
            lineTo(poleX + 6f * dens, ey - 1.8f * dens)
            lineTo(poleX, ey + 0.4f * dens)
            close()
        }
        paint.color = 0xFFEA4335.toInt()
        canvas.drawPath(flag, paint)
        // where you are: a little car in side profile riding the track, nose towards the flag. White body
        // with a dark outline, so it reads over every traffic colour and over the dark glass in both
        // lights; dark glasshouse, near-black wheels. 30dp long, clamped so it never leaves the capsule:
        // at the very start and at arrival it sits a hair inside the track's ends, under the flag disc
        // (its roof stays below the disc), never covering the flag.
        val u = dens
        val ax = (trackL + fracShown * trackW).coerceIn(17f * u, maxOf(17f * u, w - 17f * u))
        val yb = cy + 5f * u // the wheels' contact line, on the track's lower edge
        // a soft shadow grounding it on the track
        paint.color = 0x40000000
        canvas.drawOval(android.graphics.RectF(ax - 15f * u, yb - 1.5f * u, ax + 15f * u, yb + 2f * u), paint)
        // the silhouette: hatch tail, roof, windscreen slope, bonnet, rounded nose, sill
        val body = android.graphics.Path().apply {
            moveTo(ax - 14f * u, yb - 3.5f * u)
            lineTo(ax - 14.5f * u, yb - 8f * u)
            quadTo(ax - 14.5f * u, yb - 9.5f * u, ax - 12.5f * u, yb - 10f * u)
            lineTo(ax - 8f * u, yb - 14f * u)
            quadTo(ax - 7.2f * u, yb - 14.8f * u, ax - 5.5f * u, yb - 14.8f * u)
            lineTo(ax + 1.5f * u, yb - 14.8f * u)
            quadTo(ax + 3f * u, yb - 14.8f * u, ax + 4f * u, yb - 13.8f * u)
            lineTo(ax + 8f * u, yb - 9.5f * u)
            lineTo(ax + 13f * u, yb - 8f * u)
            quadTo(ax + 15f * u, yb - 7.5f * u, ax + 15f * u, yb - 5.5f * u)
            quadTo(ax + 15f * u, yb - 3.5f * u, ax + 13.5f * u, yb - 3.5f * u)
            close()
        }
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawPath(body, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 1f * u
        paint.strokeJoin = android.graphics.Paint.Join.ROUND
        paint.color = 0xFF20262E.toInt()
        canvas.drawPath(body, paint)
        paint.style = android.graphics.Paint.Style.FILL
        // the glasshouse, inset from the roofline, with a pillar split
        val glass = android.graphics.Path().apply {
            moveTo(ax - 7.8f * u, yb - 10.2f * u)
            lineTo(ax - 5f * u, yb - 13.4f * u)
            lineTo(ax + 1f * u, yb - 13.4f * u)
            lineTo(ax + 5.6f * u, yb - 10.2f * u)
            close()
        }
        paint.color = 0xFF2B3A47.toInt()
        canvas.drawPath(glass, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRect(ax - 1.6f * u, yb - 13.4f * u, ax - 0.4f * u, yb - 10.2f * u, paint)
        // a blue rub strip along the flank, tying it to the route colour
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 1.4f * u
        paint.strokeCap = android.graphics.Paint.Cap.ROUND
        paint.color = 0xFF2F6BF6.toInt()
        canvas.drawLine(ax - 12f * u, yb - 6.2f * u, ax + 12.5f * u, yb - 6.2f * u, paint)
        paint.style = android.graphics.Paint.Style.FILL
        // wheels in dark arches; the spokes turn with the distance travelled along the track, so the
        // glide reads as rolling rather than sliding (three spokes each, near-free to draw)
        val wheelR = 3.2f * u
        val spin = ax / wheelR
        for (wx in floatArrayOf(ax - 8.5f * u, ax + 8.5f * u)) {
            paint.color = 0xFF20262E.toInt()
            canvas.drawCircle(wx, yb - wheelR, wheelR + 1f * u, paint)
            paint.color = 0xFF11161C.toInt()
            canvas.drawCircle(wx, yb - wheelR, wheelR, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 0.9f * u
            paint.color = 0xFFD7DEE6.toInt()
            for (k in 0..2) {
                val a = spin + k * 2.094f
                canvas.drawLine(
                    wx, yb - wheelR,
                    wx + kotlin.math.cos(a) * wheelR * 0.78f,
                    yb - wheelR + kotlin.math.sin(a) * wheelR * 0.78f, paint
                )
            }
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = 0xFFD7DEE6.toInt()
            canvas.drawCircle(wx, yb - wheelR, 1f * u, paint)
        }
    }
}

/**
 * The route mini map on the driver's display: the whole route in a small glass panel in a corner, north up
 * as an overview should be (it never turns with the car, so the shape of the journey stays put). The route
 * is fitted into the panel with a margin, longitude squeezed by the latitude so the shape is true; the part
 * already driven wears the same palette two tones darker, the rest is blue with traffic amber/red where it slows, you are a white
 * arrow with a blue heart pointing the way you face, the start a quiet white dot and the destination the red
 * flag in its disc, as on the route timeline. Same glass family as the turn card and the capsule, so the
 * three read as one set. Points arrive already sampled (ClusterSurface.updateMini); this only draws.
 */
class ClusterMiniMapView(ctx: android.content.Context) : android.view.View(ctx) {
    var pts: List<LL> = emptyList()
    /** Each point's place along the route, 0 to 1 (same length as [pts]). */
    var cumFrac: FloatArray = FloatArray(0)
    /** Traffic level of each stretch between points (0 clear, 1 slow, 2 heavy), as Route.sev has it. */
    var sev: IntArray = IntArray(0)
    var frac: Float = 0f
    /** The way the car faces, degrees from north; -999 when not known (the arrow follows the route then). */
    var heading: Double = -999.0
    var night: Boolean = false
    /** The panel fill's alpha from its transparency slider, or -1 for the day/night look it always
     *  had. Only the panel fades; the route, arrow, flag and N stay solid. */
    var bgAlpha: Int = -1
    /** The Immersive HUD accent (0: classic blue): the route, the arrow's heart and halo, the edge. */
    var accent: Int = 0
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    /** [c] darkened by [factor], channel by channel: the driven stretch's two tones down. */
    private fun darken(c: Int, factor: Float): Int {
        fun ch(shift: Int) = (((c shr shift) and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0 || pts.size < 2) return
        val dens = resources.displayMetrics.density
        // the glass panel, the card's own fills: dark and see-through in both lights, brighter edge
        val panel = android.graphics.RectF(1f, 1f, w - 1f, h - 1f)
        val rad = 16f * dens
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = if (bgAlpha >= 0) (bgAlpha shl 24) or 0x10151D else if (night) 0xA610151D.toInt() else 0xC210151D.toInt()
        canvas.drawRoundRect(panel, rad, rad, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = (1f * dens).coerceAtLeast(1f)
        paint.color = if (accent != 0) (0xB3 shl 24) or (accent and 0x00FFFFFF) else 0x38FFFFFF
        canvas.drawRoundRect(panel, rad, rad, paint)
        // fit the route inside, with room for the flag disc and the arrow at the edges; longitude is
        // squeezed by cos(latitude) so a route's shape is not stretched sideways away from the equator
        var minLat = Double.MAX_VALUE; var maxLat = -Double.MAX_VALUE
        var minLon = Double.MAX_VALUE; var maxLon = -Double.MAX_VALUE
        for (q in pts) {
            if (q.lat < minLat) minLat = q.lat; if (q.lat > maxLat) maxLat = q.lat
            if (q.lon < minLon) minLon = q.lon; if (q.lon > maxLon) maxLon = q.lon
        }
        val squeeze = kotlin.math.cos(Math.toRadians((minLat + maxLat) / 2.0)).coerceIn(0.2, 1.0)
        val spanX = maxOf(1e-9, (maxLon - minLon) * squeeze)
        val spanY = maxOf(1e-9, maxLat - minLat)
        val inset = 14f * dens
        val scale = minOf((w - 2 * inset) / spanX, (h - 2 * inset) / spanY)
        val ox = (w - (spanX * scale).toFloat()) / 2f
        val oy = (h - (spanY * scale).toFloat()) / 2f
        fun x(q: LL) = ox + ((q.lon - minLon) * squeeze * scale).toFloat()
        fun y(q: LL) = oy + ((maxLat - q.lat) * scale).toFloat()
        // a soft white casing under the route first, so it reads over the glass whatever is behind it
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeCap = android.graphics.Paint.Cap.ROUND
        paint.strokeJoin = android.graphics.Paint.Join.ROUND
        val path = android.graphics.Path()
        path.moveTo(x(pts[0]), y(pts[0]))
        for (i in 1 until pts.size) path.lineTo(x(pts[i]), y(pts[i]))
        paint.strokeWidth = 6.5f * dens; paint.color = 0x59FFFFFF
        canvas.drawPath(path, paint)
        // stretch by stretch: driven in the same palette two tones darker, then blue, amber or red with the traffic
        paint.strokeWidth = 4f * dens
        for (i in 0 until pts.size - 1) {
            val driven = (cumFrac.getOrElse(i + 1) { 1f }) <= frac
            paint.color = when {
                driven -> darken(if (accent != 0) accent else 0xFF3B82F6.toInt(), 0.42f)
                (sev.getOrElse(i) { 0 }) >= 2 -> 0xFFEF4444.toInt()
                (sev.getOrElse(i) { 0 }) == 1 -> 0xFFF59E0B.toInt()
                else -> if (accent != 0) accent else 0xFF3B82F6.toInt()
            }
            canvas.drawLine(x(pts[i]), y(pts[i]), x(pts[i + 1]), y(pts[i + 1]), paint)
        }
        paint.style = android.graphics.Paint.Style.FILL
        // the start, quietly; the destination flag in its disc, as on the timeline
        paint.color = 0xCCFFFFFF.toInt()
        canvas.drawCircle(x(pts.first()), y(pts.first()), 3f * dens, paint)
        val dx = x(pts.last()); val dy = y(pts.last())
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(dx, dy, 8f * dens, paint)
        val flag = android.graphics.Path().apply {
            moveTo(dx - 2.5f * dens, dy + 5f * dens)
            lineTo(dx - 2.5f * dens, dy - 5.5f * dens)
            lineTo(dx + 4.5f * dens, dy - 2.5f * dens)
            lineTo(dx - 2.5f * dens, dy + 0.5f * dens)
            close()
        }
        paint.color = 0xFFDC2626.toInt()
        canvas.drawPath(flag, paint)
        // you: on the route at your progress, an arrow the way you face (the route's own direction at that
        // point when the heading isn't known), white with a blue heart and a soft halo, as the timeline's car
        var seg = 0
        while (seg < cumFrac.size - 2 && cumFrac[seg + 1] < frac) seg++
        val f0 = cumFrac.getOrElse(seg) { 0f }; val f1 = cumFrac.getOrElse(seg + 1) { 1f }
        val t = if (f1 > f0) ((frac - f0) / (f1 - f0)).coerceIn(0f, 1f) else 0f
        val mx = x(pts[seg]) + (x(pts[seg + 1]) - x(pts[seg])) * t
        val my = y(pts[seg]) + (y(pts[seg + 1]) - y(pts[seg])) * t
        val routeBearing = Math.toDegrees(kotlin.math.atan2(
            (x(pts[seg + 1]) - x(pts[seg])).toDouble(), -(y(pts[seg + 1]) - y(pts[seg])).toDouble()))
        val face = if (heading > -900.0) heading else routeBearing
        paint.color = if (accent != 0) (0x59 shl 24) or (accent and 0x00FFFFFF) else 0x593B82F6
        canvas.drawCircle(mx, my, 11f * dens, paint)
        canvas.save()
        canvas.translate(mx, my)
        canvas.rotate(face.toFloat())
        val arrow = android.graphics.Path().apply {
            moveTo(0f, -8f * dens)
            lineTo(5.5f * dens, 6f * dens)
            lineTo(0f, 3f * dens)
            lineTo(-5.5f * dens, 6f * dens)
            close()
        }
        paint.color = android.graphics.Color.WHITE
        canvas.drawPath(arrow, paint)
        paint.color = if (accent != 0) accent else 0xFF2563EB.toInt()
        canvas.drawCircle(0f, 0f, 2.6f * dens, paint)
        canvas.restore()
        // north, quietly in the corner, since the panel never turns
        paint.color = 0xB3FFFFFF.toInt()
        paint.textSize = 10f * dens
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        canvas.drawText("N", 8f * dens, 15f * dens, paint)
    }
}


/**
 * One alert banner on the driver's display, wearing the app banner's look: the road
 * sign on the left, the kind's label in its colour, the text in white under it and
 * the bar along the bottom in the kind's colour, as much of it left as the engine
 * says (time, or distance to the point). A "+N" badge in the top corner counts the
 * alerts waiting behind it. Drawn whole on a canvas, as the limit sign is, because
 * this display has no Compose of its own; the sign shapes follow ui/Alerts.kt
 * (AlertSign) so the two surfaces read as the same warning. The text is one line,
 * ellipsized, except a live distance on its end, which is never cut: the words
 * before it give way instead, unit and all, as the card's distance does.
 */
class ClusterAlertBannerView(ctx: android.content.Context) : android.view.View(ctx) {
    /** The writing's size in sp, content-scaled by the width/height percents. */
    var textSp = 18f
    /** One density unit, content-scaled the same way, for padding and the sign. */
    var unit = 1f
    private var kind = ""
    private var label = ""
    private var text = ""
    private var sub = ""
    private var frac = 1f
    private var accent = 0xFFB3261E.toInt()
    private var border = 0xFFB3261E.toInt()
    private var bgAlpha = 0xD9
    private var badge = 0
    private var shownKey = ""
    private val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    /** The layout width this banner's own words need at [mainSp]/[unit] in a
     *  banner [layoutH] tall: the app banner's padding and sign, the widest of
     *  label, text and sub-line, and the badge's room when it wears one. The
     *  caller caps it; past the cap the words ellipsize as they always did. */
    fun desiredWidth(label: String, text: String, sub: String, badge: Int,
                     mainSp: Float, unit: Float, layoutH: Float): Float {
        val u = unit.coerceAtLeast(0.1f)
        val sign = (layoutH - 34f * u).coerceAtLeast(10f * u)
        val textPx = mainSp * resources.displayMetrics.scaledDensity
        paint.style = android.graphics.Paint.Style.FILL
        paint.typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        paint.textSize = textPx * 0.61f
        val labelW = paint.measureText(label) + label.length * textPx * 0.61f * 0.08f
        paint.textSize = textPx
        val mainW = paint.measureText(text)
        paint.typeface = android.graphics.Typeface.DEFAULT
        paint.textSize = textPx * 0.72f
        val subW = if (sub.isBlank()) 0f else paint.measureText(sub)
        var badgeW = 0f
        if (badge > 0) {
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            paint.textSize = textPx * 0.72f
            badgeW = paint.measureText("+$badge") + 24f * u
        }
        return 12f * u + sign + 12f * u +
            maxOf(labelW, mainW, subW) + 18f * u + badgeW
    }

    /** What to show; redraws only when something visible really changed (the bar is
     *  rounded to two-hundredths, the distance text changes as it counts down). */
    fun show(kind: String, label: String, text: String, sub: String, frac: Float,
             accent: Int, border: Int, bgAlpha: Int, badge: Int) {
        val key = "$kind|$label|$text|$sub|${(frac.coerceIn(0f, 1f) * 200).toInt()}|" +
            "$accent|$border|$bgAlpha|$badge|$textSp|$unit"
        if (key == shownKey) return
        shownKey = key
        this.kind = kind; this.label = label; this.text = text; this.sub = sub
        this.frac = frac.coerceIn(0f, 1f); this.accent = accent; this.border = border
        this.bgAlpha = bgAlpha; this.badge = badge
        invalidate()
    }

    fun setBadge(n: Int) {
        if (badge == n) return
        badge = n; shownKey = ""; invalidate()
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val u = unit.coerceAtLeast(0.1f)
        val radius = minOf(24f * u, h / 2f)
        val edge = (2.5f * u).coerceAtLeast(1f)
        val barH = (4f * u).coerceAtLeast(1f)
        // the dark fill, see-through at the card transparency, clipped to the rounded
        // shape so the bar along the bottom follows the corners
        val shape = android.graphics.Path().apply {
            addRoundRect(edge / 2f, edge / 2f, w - edge / 2f, h - edge / 2f,
                radius, radius, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(shape)
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = android.graphics.Color.argb(bgAlpha, 0x12, 0x19, 0x22)
        canvas.drawRect(0f, 0f, w, h, paint)
        // the bar: the share still to go, in the kind's colour, over its faint track
        paint.color = 0x1FFFFFFF
        canvas.drawRect(0f, h - barH, w, h, paint)
        paint.color = accent
        canvas.drawRect(0f, h - barH, w * frac, h, paint)
        canvas.restore()
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = edge
        paint.color = border
        canvas.drawPath(shape, paint)

        // the sign on the left, as tall as the banner allows
        val sign = (h - barH - 30f * u).coerceAtLeast(10f * u)
        val signX = 12f * u
        val signY = (h - barH - sign) / 2f
        drawSign(canvas, signX, signY, sign)

        // the badge, top right, its room kept out of the writing's way
        val textPx = textSp * resources.displayMetrics.scaledDensity
        var badgeW = 0f
        if (badge > 0) {
            paint.style = android.graphics.Paint.Style.FILL
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.textSize = textPx * 0.72f
            val t = "+$badge"
            badgeW = paint.measureText(t) + 16f * u
            val bh = textPx * 1.05f
            val bx = w - badgeW - 8f * u; val by = 8f * u
            paint.color = accent
            canvas.drawRoundRect(bx, by, bx + badgeW, by + bh, bh / 2f, bh / 2f, paint)
            val lum = (0.299f * android.graphics.Color.red(accent) +
                0.587f * android.graphics.Color.green(accent) +
                0.114f * android.graphics.Color.blue(accent)) / 255f
            paint.color = if (lum > 0.6f) 0xFF111111.toInt() else android.graphics.Color.WHITE
            val fm = paint.fontMetrics
            canvas.drawText(t, bx + badgeW / 2f, by + bh / 2f - (fm.ascent + fm.descent) / 2f, paint)
            badgeW += 8f * u
        }

        // the label over the text (and the small line under it, when there is one),
        // centred in the room above the bar
        val textX = signX + sign + 12f * u
        val availW = (w - textX - 18f * u - badgeW).coerceAtLeast(20f * u)
        paint.style = android.graphics.Paint.Style.FILL
        paint.textAlign = android.graphics.Paint.Align.LEFT
        paint.typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        paint.setShadowLayer(3f * u, 0f, 1f * u, 0x66000000)
        val labelPx = textPx * 0.61f
        val mainPx = if (sub.isBlank()) textPx else textPx * 0.94f
        val subPx = textPx * 0.72f
        val blockH = labelPx * 1.25f + mainPx * 1.25f +
            if (sub.isBlank()) 0f else subPx * 1.3f
        var y = (h - barH - blockH) / 2f
        paint.color = accent
        paint.textSize = labelPx
        paint.letterSpacing = 0.08f
        y += labelPx
        canvas.drawText(ellipsize(label, availW), textX, y, paint)
        paint.letterSpacing = 0f
        paint.color = android.graphics.Color.WHITE
        paint.textSize = mainPx
        y += mainPx * 1.25f
        canvas.drawText(ellipsizeKeepingDistance(text, availW), textX, y, paint)
        if (sub.isNotBlank()) {
            paint.typeface = android.graphics.Typeface.DEFAULT
            paint.color = 0xFF9FB0C2.toInt()
            paint.textSize = subPx
            y += subPx * 1.3f
            canvas.drawText(ellipsize(sub, availW), textX, y, paint)
        }
        paint.clearShadowLayer()
    }

    private fun ellipsize(t: String, availW: Float): String =
        android.text.TextUtils.ellipsize(t, paint, availW,
            android.text.TextUtils.TruncateAt.END).toString()

    /** [t] fitted to [availW] with a live distance on its end ("... · 320 m") kept
     *  whole: the words before it ellipsize, the distance and its unit never do. */
    private fun ellipsizeKeepingDistance(t: String, availW: Float): String {
        if (paint.measureText(t) <= availW) return t
        val cut = t.lastIndexOf(" · ")
        if (cut <= 0) return ellipsize(t, availW)
        val tail = t.substring(cut)
        if (tail.none { it.isDigit() }) return ellipsize(t, availW)
        val headW = availW - paint.measureText(tail)
        if (headW <= 0f) return tail.trim()
        return ellipsize(t.substring(0, cut), headW) + tail
    }

    /** The road sign for [kind] in the box at ([x], [y]) of side [s], following the
     *  app banner's signs: a limit roundel, a bend chevron, warning triangles, a
     *  camera in its warning triangle, and a coloured disc for the rest. */
    private fun drawSign(canvas: android.graphics.Canvas, x: Float, y: Float, s: Float) {
        val cx = x + s / 2f; val cy = y + s / 2f
        paint.clearShadowLayer()
        fun triangle(fill: Int, edgeCol: Int) {
            val p = android.graphics.Path().apply {
                moveTo(cx, y + s * 0.08f); lineTo(x + s * 0.95f, y + s * 0.90f)
                lineTo(x + s * 0.05f, y + s * 0.90f); close()
            }
            paint.style = android.graphics.Paint.Style.FILL; paint.color = fill
            canvas.drawPath(p, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = s * 0.09f
            paint.strokeJoin = android.graphics.Paint.Join.ROUND
            paint.color = edgeCol; canvas.drawPath(p, paint)
        }
        fun disc() {
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = (0x2E shl 24) or (accent and 0x00FFFFFF)
            canvas.drawCircle(cx, cy, s / 2f, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = (2f * unit).coerceAtLeast(1f)
            paint.color = accent; canvas.drawCircle(cx, cy, s / 2f - paint.strokeWidth / 2f, paint)
            paint.style = android.graphics.Paint.Style.FILL; paint.color = accent
        }
        fun glyph(t: String, f: Float, col: Int = accent, dy: Float = 0f) {
            paint.style = android.graphics.Paint.Style.FILL; paint.color = col
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.textSize = s * f
            val fm = paint.fontMetrics
            canvas.drawText(t, cx, cy + dy - (fm.ascent + fm.descent) / 2f, paint)
        }
        when (kind) {
            "limit" -> {
                val n = Regex("\\d+").find(text)?.value ?: ""
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, s / 2f, paint)
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.18f; paint.color = 0xFFD91B1B.toInt()
                canvas.drawCircle(cx, cy, s / 2f - paint.strokeWidth / 2f, paint)
                glyph(n, if (n.length >= 3) 0.30f else 0.40f, 0xFF111111.toInt())
            }
            "bend", "bend-l" -> {
                // the app banner's chevron sign: a yellow rounded square, not a triangle
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = 0xFFFACC15.toInt()
                canvas.drawRoundRect(x, y, x + s, y + s, s * 0.14f, s * 0.14f, paint)
                val right = kind == "bend"
                val p = android.graphics.Path().apply {
                    if (right) {
                        moveTo(x + s * 0.36f, y + s * 0.24f); lineTo(x + s * 0.64f, y + s * 0.50f)
                        lineTo(x + s * 0.36f, y + s * 0.76f)
                    } else {
                        moveTo(x + s * 0.64f, y + s * 0.24f); lineTo(x + s * 0.36f, y + s * 0.50f)
                        lineTo(x + s * 0.64f, y + s * 0.76f)
                    }
                }
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.13f
                paint.strokeJoin = android.graphics.Paint.Join.MITER
                paint.color = android.graphics.Color.BLACK; canvas.drawPath(p, paint)
            }
            "camera" -> {
                // the app banner's sign: the white warning triangle with its red edge
                // and a camera in it, not the separate camera plate this display drew
                triangle(android.graphics.Color.WHITE, 0xFFD91B1B.toInt())
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = android.graphics.Color.BLACK
                canvas.drawRoundRect(cx - s * 0.17f, cy + s * 0.02f, cx + s * 0.17f, cy + s * 0.30f,
                    s * 0.05f, s * 0.05f, paint)
                canvas.drawRoundRect(cx - s * 0.08f, cy - s * 0.05f, cx + s * 0.08f, cy + s * 0.04f,
                    s * 0.03f, s * 0.03f, paint)
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy + s * 0.16f, s * 0.085f, paint)
                paint.color = android.graphics.Color.BLACK
                canvas.drawCircle(cx, cy + s * 0.16f, s * 0.045f, paint)
            }
            "wrongway" -> {
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = 0xFFD91B1B.toInt(); canvas.drawCircle(cx, cy, s / 2f, paint)
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.05f; paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, s / 2f - paint.strokeWidth / 2f, paint)
                paint.style = android.graphics.Paint.Style.FILL
                canvas.drawRect(cx - s * 0.31f, cy - s * 0.08f, cx + s * 0.31f, cy + s * 0.08f, paint)
            }
            "stop" -> {
                fun oct(r: Float) = android.graphics.Path().apply {
                    for (i in 0 until 8) {
                        val a = Math.toRadians(22.5 + 45.0 * i)
                        val px = cx + r * Math.cos(a).toFloat()
                        val py = cy + r * Math.sin(a).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = android.graphics.Color.WHITE; canvas.drawPath(oct(s / 2f), paint)
                paint.color = 0xFFC8102E.toInt(); canvas.drawPath(oct(s * 0.43f), paint)
                glyph("STOP", 0.26f, android.graphics.Color.WHITE)
            }
            "avg" -> {
                triangle(android.graphics.Color.WHITE, 0xFFD91B1B.toInt())
                // a speedometer: the arc and its needle
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.06f; paint.color = android.graphics.Color.BLACK
                paint.strokeCap = android.graphics.Paint.Cap.ROUND
                canvas.drawArc(cx - s * 0.20f, cy - s * 0.02f, cx + s * 0.20f, cy + s * 0.38f,
                    180f, 180f, false, paint)
                canvas.drawLine(cx, cy + s * 0.18f, cx + s * 0.13f, cy + s * 0.02f, paint)
                paint.style = android.graphics.Paint.Style.FILL
                canvas.drawCircle(cx, cy + s * 0.18f, s * 0.045f, paint)
            }
            "jam" -> {
                triangle(android.graphics.Color.WHITE, 0xFFD91B1B.toInt())
                paint.style = android.graphics.Paint.Style.FILL
                paint.color = android.graphics.Color.BLACK
                for (row in 0..2) {
                    val bw = s * (0.30f - row * 0.05f)
                    val by = y + s * (0.50f + row * 0.14f)
                    canvas.drawRoundRect(cx - bw / 2f, by, cx + bw / 2f, by + s * 0.07f,
                        s * 0.035f, s * 0.035f, paint)
                }
            }
            "rail", "ford", "school", "bump", "incident", "report" -> {
                triangle(android.graphics.Color.WHITE, 0xFFD91B1B.toInt())
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.055f; paint.color = android.graphics.Color.BLACK
                paint.strokeCap = android.graphics.Paint.Cap.ROUND
                when (kind) {
                    "rail" -> {
                        canvas.drawLine(x + s * 0.30f, y + s * 0.76f, x + s * 0.70f, y + s * 0.76f, paint)
                        canvas.drawLine(x + s * 0.34f, y + s * 0.76f, x + s * 0.34f, y + s * 0.52f, paint)
                        canvas.drawLine(x + s * 0.66f, y + s * 0.76f, x + s * 0.66f, y + s * 0.52f, paint)
                        canvas.drawLine(x + s * 0.30f, y + s * 0.56f, x + s * 0.70f, y + s * 0.56f, paint)
                    }
                    "ford" -> for (row in 0..1) {
                        val wy = y + s * (0.62f + row * 0.13f)
                        val p = android.graphics.Path().apply {
                            moveTo(x + s * 0.26f, wy)
                            var wx = x + s * 0.26f
                            while (wx < x + s * 0.72f) {
                                quadTo(wx + s * 0.06f, wy - s * 0.07f, wx + s * 0.12f, wy)
                                wx += s * 0.12f
                            }
                        }
                        canvas.drawPath(p, paint)
                    }
                    "school" -> {
                        paint.style = android.graphics.Paint.Style.FILL
                        canvas.drawCircle(x + s * 0.40f, y + s * 0.45f, s * 0.055f, paint)
                        canvas.drawCircle(x + s * 0.60f, y + s * 0.55f, s * 0.045f, paint)
                        paint.style = android.graphics.Paint.Style.STROKE
                        canvas.drawLine(x + s * 0.40f, y + s * 0.53f, x + s * 0.40f, y + s * 0.80f, paint)
                        canvas.drawLine(x + s * 0.60f, y + s * 0.62f, x + s * 0.60f, y + s * 0.80f, paint)
                        canvas.drawLine(x + s * 0.40f, y + s * 0.64f, x + s * 0.60f, y + s * 0.67f, paint)
                    }
                    "bump" -> {
                        val p = android.graphics.Path().apply {
                            moveTo(x + s * 0.24f, y + s * 0.80f)
                            quadTo(cx, y + s * 0.44f, x + s * 0.76f, y + s * 0.80f); close()
                        }
                        paint.style = android.graphics.Paint.Style.FILL; canvas.drawPath(p, paint)
                    }
                    else -> glyph("!", 0.42f, android.graphics.Color.BLACK, s * 0.10f)
                }
            }
            "zone" -> {
                disc()
                // a leaf: two arcs meeting at the tip, with its stem
                val p = android.graphics.Path().apply {
                    moveTo(cx - s * 0.16f, cy + s * 0.18f)
                    quadTo(cx - s * 0.18f, cy - s * 0.14f, cx + s * 0.18f, cy - s * 0.20f)
                    quadTo(cx + s * 0.16f, cy + s * 0.14f, cx - s * 0.16f, cy + s * 0.18f)
                    close()
                }
                paint.style = android.graphics.Paint.Style.FILL; paint.color = accent
                canvas.drawPath(p, paint)
            }
            "rain" -> {
                disc()
                if (text.lowercase().startsWith("snow")) {
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeWidth = s * 0.06f; paint.color = accent
                    paint.strokeCap = android.graphics.Paint.Cap.ROUND
                    for (deg in listOf(0.0, 60.0, 120.0)) {
                        val a = Math.toRadians(deg)
                        val dx = (s * 0.20f * Math.cos(a)).toFloat()
                        val dy = (s * 0.20f * Math.sin(a)).toFloat()
                        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, paint)
                    }
                } else {
                    val p = android.graphics.Path().apply {
                        moveTo(cx, cy - s * 0.24f)
                        quadTo(cx + s * 0.20f, cy + s * 0.02f, cx + s * 0.16f, cy + s * 0.12f)
                        quadTo(cx + s * 0.10f, cy + s * 0.24f, cx, cy + s * 0.24f)
                        quadTo(cx - s * 0.10f, cy + s * 0.24f, cx - s * 0.16f, cy + s * 0.12f)
                        quadTo(cx - s * 0.20f, cy + s * 0.02f, cx, cy - s * 0.24f)
                        close()
                    }
                    paint.style = android.graphics.Paint.Style.FILL; paint.color = accent
                    canvas.drawPath(p, paint)
                }
            }
            "break" -> {
                disc()
                // a cup, its handle and the steam over it
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.06f; paint.color = accent
                paint.strokeCap = android.graphics.Paint.Cap.ROUND
                canvas.drawArc(cx + s * 0.10f, cy - s * 0.02f, cx + s * 0.26f, cy + s * 0.16f,
                    -70f, 140f, false, paint)
                paint.style = android.graphics.Paint.Style.FILL
                val p = android.graphics.Path().apply {
                    moveTo(cx - s * 0.20f, cy - s * 0.04f); lineTo(cx + s * 0.16f, cy - s * 0.04f)
                    lineTo(cx + s * 0.12f, cy + s * 0.22f); lineTo(cx - s * 0.16f, cy + s * 0.22f)
                    close()
                }
                canvas.drawPath(p, paint)
                paint.style = android.graphics.Paint.Style.STROKE
                canvas.drawLine(cx - s * 0.08f, cy - s * 0.12f, cx - s * 0.08f, cy - s * 0.22f, paint)
                canvas.drawLine(cx + s * 0.04f, cy - s * 0.12f, cx + s * 0.04f, cy - s * 0.22f, paint)
            }
            "plan" -> {
                disc()
                paint.style = android.graphics.Paint.Style.STROKE
                paint.strokeWidth = s * 0.06f; paint.color = accent
                paint.strokeCap = android.graphics.Paint.Cap.ROUND
                canvas.drawCircle(cx, cy, s * 0.22f, paint)
                canvas.drawLine(cx, cy, cx, cy - s * 0.14f, paint)
                canvas.drawLine(cx, cy, cx + s * 0.10f, cy + s * 0.06f, paint)
            }
            else -> { disc(); glyph("!", 0.44f) }
        }
    }
}

/** The round speed limit sign: white face, red ring, black number, as on the road. Over the
 *  limit a red glow pulses around it; an estimated limit is dimmed. Drawn, not a picture, so
 *  the number is always the road's own. */
class ClusterLimitSignView(ctx: android.content.Context) : android.view.View(ctx) {
    var num = 0
    var over = false
    var estimated = false
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: android.graphics.Canvas) {
        val cx = width / 2f; val cy = height / 2f
        // width and height apart: the sign is drawn round at its height and stretched
        // sideways to its width, so each percent really moves its own axis
        canvas.save()
        if (height > 0) canvas.scale(width.toFloat() / height, 1f, cx, cy)
        val r = height / 2f * 0.92f
        val a = if (estimated) 0.65f else 1f
        if (over) {
            // a breathing glow, about once a second, on the follow tick's redraws
            val ph = (android.os.SystemClock.uptimeMillis() % 1000L) / 1000f
            val pulse = 0.5f + 0.5f * kotlin.math.sin(ph * 6.28318f)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.argb((90 + 110 * pulse).toInt(), 0xE0, 0x1B, 0x1B)
            canvas.drawCircle(cx, cy, r * (1.02f + 0.06f * pulse), paint)
        }
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = android.graphics.Color.argb((255 * a).toInt(), 0xFF, 0xFF, 0xFF)
        canvas.drawCircle(cx, cy, r, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = r * 0.34f
        paint.color = android.graphics.Color.argb((255 * a).toInt(), 0xD9, 0x1B, 0x1B)
        canvas.drawCircle(cx, cy, r - paint.strokeWidth / 2f, paint)
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = android.graphics.Color.argb((255 * a).toInt(), 0x11, 0x11, 0x11)
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.textSize = r * if (num >= 100) 0.78f else 0.95f
        val fm = paint.fontMetrics
        canvas.drawText(num.toString(), cx, cy - (fm.ascent + fm.descent) / 2f, paint)
        canvas.restore()
    }
}

/** The display container: a neon rectangle on the useful area's real edges with its
 *  size and proportion written inside the top-left corner, so the picked
 *  size can be checked on the glass. Drawn only while its switch is on. */
class ClusterWindowOutlineView(ctx: android.content.Context) : android.view.View(ctx) {
    private var rect = Rect()
    private var label = ""
    private var colour = 0xFF22D3EE.toInt()
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    fun show(r: Rect, text: String, col: Int = 0xFF22D3EE.toInt()) {
        if (r == rect && text == label && col == colour) return
        rect = Rect(r); label = text; colour = col; invalidate()
    }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        if (rect.width() <= 0 || rect.height() <= 0) return
        val dens = resources.displayMetrics.density
        val inset = 3f * dens
        // the neon tube of the reference: a wide soft halo, the picked
        // colour's body and a near-white core, so the rectangle reads on
        // the glass at a glance while it is aligned to the physical display
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeJoin = android.graphics.Paint.Join.ROUND
        fun at(a: Int) = (a shl 24) or (colour and 0x00FFFFFF)
        for ((wDp, col) in listOf(10f to at(0x33), 5f to at(0x88),
                2.5f to at(0xFF), 1f to 0xFFE8FBFF.toInt())) {
            paint.strokeWidth = wDp * dens
            paint.color = col
            canvas.drawRoundRect(rect.left + inset, rect.top + inset,
                rect.right - inset, rect.bottom - inset,
                6f * dens, 6f * dens, paint)
        }
        paint.style = android.graphics.Paint.Style.FILL
        paint.typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        paint.textAlign = android.graphics.Paint.Align.LEFT
        paint.textSize = 13f * dens
        val tw = paint.measureText(label)
        val pad = 8f * dens
        val boxH = paint.textSize + pad
        paint.color = 0x99000000.toInt()
        canvas.drawRect(rect.left + inset, rect.top + inset,
            rect.left + inset + tw + pad * 2, rect.top + inset + boxH, paint)
        paint.color = android.graphics.Color.WHITE
        val fm = paint.fontMetrics
        canvas.drawText(label, rect.left + inset + pad,
            rect.top + inset + boxH / 2f - (fm.ascent + fm.descent) / 2f, paint)
    }
}

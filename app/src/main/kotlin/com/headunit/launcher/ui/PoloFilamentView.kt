package com.headunit.launcher.ui

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.IndexBuffer
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.VertexBuffer
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.headunit.launcher.Prefs
import com.headunit.launcher.ui.lighting.LightId
import com.headunit.launcher.ui.lighting.VehicleLightDetector
import com.headunit.launcher.ui.lighting.VehicleLightingController
import com.headunit.launcher.ui.lighting.VehicleLightingProfile
import com.headunit.launcher.ui.lighting.VehicleMaterialMapper
import com.headunit.launcher.ui.lighting.VehicleModelAnalyzer
import com.headunit.launcher.ui.lighting.VehicleModelInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * The imported vehicle GLB rendered by Filament (Google's PBR engine, gltfio
 * loads the .glb as it is): in the driver-display preview's waiting face and,
 * full screen, in the import confirmation before anything is saved. There is
 * no built-in model and no silent fallback - the bytes handed in are the
 * model shown, and if the engine or the model fails, [onFailed] fires once
 * and the caller says so over the waiting message instead of quietly
 * showing some other car (which is exactly how a broken import used to look
 * like nothing had happened).
 *
 * The controls are the vehicle's own, read as the menus set them: the picked
 * colour goes on the paint material (baseColorFactor), headlight/DRL/
 * taillight switch the emissive of their materials, view angle and camera
 * height place the camera (angle 0 is the side, 40 the front three-quarter,
 * 220 the rear three-quarter; the model's nose is +Z), size dollies the
 * camera, the 20 px nudges shift the framing, and the breathing size is the
 * rise and fall of the whole car. Day/night only holds the ambient light
 * back. In the confirmation ([interactive]) a drag turns the car and a
 * pinch dollies it, on top of the menu values.
 *
 * Everything lives on the main thread, as Filament asks (one thread per Engine),
 * and is let go whole when the view leaves the window: surface detached first,
 * then the model, the loaders and the Engine, in the order Filament's own
 * ModelViewer destroys them. While the preview shows the guiding face the view
 * stays composed but inactive ([active] false): no frames are rendered.
 *
 * Only one of these views may hold an Engine at a time. Filament allows a
 * single Engine instance in the process (a second create comes back empty,
 * and both loaders would share the global EntityManager besides), so the
 * import confirmation - which opens over a Vehicle page whose pinned
 * preview may already be rendering the imported model - used to fail on
 * the spot with "couldn't show the model" for a perfectly sound GLB. A new
 * view therefore retires the previous one whole, synchronously, before its
 * own Engine is created; the retired view reports nothing (it was not an
 * error) and the caller recomposes a fresh preview when the confirmation
 * closes (see VehicleConfirmGate in SettingsScreen).
 */
class PoloFilamentView(
    context: Context,
    // the model to wear first, as bytes: the saved import in the preview, the
    // picked-but-unconfirmed file in the confirmation; setState can move it
    private var modelBytes: ByteArray,
    private var vehicleKey: String,
) : TextureView(context), Choreographer.FrameCallback {

    /** Drag to turn, pinch to dolly (the import confirmation); off in the preview. */
    var interactive = false
        set(value) {
            field = value
            // the confirmation keeps full resolution under the finger; the
            // waiting faces render at three-quarter scale (see applyRenderScale)
            applyRenderScale()
            dirtyFrames = maxOf(dirtyFrames, 12)
        }
    /**
     * Fired once if Filament or the model fails, with the stage and the
     * error itself, so the caller can say why instead of a bare "couldn't
     * show it"; no fallback car either way.
     */
    var onFailed: ((String) -> Unit)? = null

    // the vehicle's values, as the preview reads them from the settings
    private var active = false
    private var colour = 0xFFF4F5F7.toInt()
    private var angleDeg = 40
    private var camHeight = 1
    private var sizePct = 100
    private var px = 0
    private var py = 0
    private var breathPct = 100
    private var night = false
    private var lightProfileJson = ""
    private val lighting = VehicleLightingController()
    private var profile: VehicleLightingProfile? = null
    private var detectedProfile: VehicleLightingProfile? = null
    private var modelInfo: VehicleModelInfo? = null
    // a model at any scale is fitted to a car's footprint and centred on the
    // ground, so the camera framing holds whatever units the GLB was in
    private var fitScale = 1.0f
    private var fitX = 0.0f
    private var fitY = 0.0f
    private var fitZ = 0.0f

    // render-on-demand: with no breathing, no blinking/breathing lights and
    // no finger on it, the scene is a still picture - a few frames after any
    // change (textures settling included), then the GPU rests until the
    // next change instead of redrawing the same car at 20 fps for ever
    private var animated = true
    private var dirtyFrames = 30
    private var frameQueued = false
    private var stateSig = ""
    private var failed = false
    private var superseded = false
    private var bloomRetried = false
    // perf etapa 3: light post-processing, read from the menus' switch;
    // off keeps the approved quality whole (bloom 384/6, HDR HIGH,
    // confirmation at full resolution)
    private var lightPost = false
    // performance profile the panel wears (quality until picked): balanced
    // and performance turn the light post-processing on by themselves, and
    // performance drops bloom whole and keeps only the beams' core shell.
    // The etapa-3 switch keeps its own value and meaning underneath.
    private var perfPanel = "quality"
    private fun readPerf() {
        val prefs = Prefs(context.applicationContext)
        perfPanel = prefs.perfProfilePanel()
        lightPost = prefs.vehicleLightPost() || perfPanel != "quality"
    }
    private var destroyed = false
    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var cameraEntity = 0
    private var lightEntity = 0
    private var indirectLight: IndirectLight? = null
    private var skybox: Skybox? = null
    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null
    private var asset: FilamentAsset? = null
    private var swapChain: SwapChain? = null
    private var uiHelper: UiHelper? = null
    private var aspect = 1010.0 / 376.0
    // the confirmation's own orbit, on top of the menu values
    private var userAngle = 0f
    private var userCam = 0f
    private var userZoom = 1f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private val pinch = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                userZoom = (userZoom * detector.scaleFactor).coerceIn(0.4f, 3f)
                placeCamera()
                return true
            }
        })
    private var lastFrameNanos = 0L
    private var startNanos = 0L

    // the material instances wearing each part, by their place in the GLB's
    // material list (gltfio hands them back in that order; the node names don't
    // carry the material, and one merged mesh wears several)
    private val paint = ArrayList<MaterialInstance>()

    // the visible beams in the air: one segmented cone per lamp side,
    // the high beam the longer throw, the low beam the shorter, wider, lower one.
    // A spotlight alone only lights surfaces (and there is no ground
    // here to catch it), so the beam the driver asked for is geometry:
    // transparent cones cloned from a BLEND material the model itself
    // carries, driven by the very levels the lighting controller
    // computes for the lenses. Each beam is three nested shells - a
    // faint wide halo, a mid shell and a bright narrow core - so a
    // sight line through the middle crosses every shell front and
    // back and gathers the most light, while one grazing the edge
    // crosses only the halo: that accumulation is the volumetric
    // diffusion, a radial gradient with no hard silhouette, and the
    // vertex alpha along the throw makes the longitudinal gradient
    // just as smooth. One primitive per shell (perf etapa 2): the
    // falloff that used to ride one material per segment is baked
    // into the vertex alpha, so four beams draw in 12 calls, not
    // 168. No custom shader anywhere.
    private class Beam(
        val entity: Int,
        val mats: Array<MaterialInstance>,
        val weights: FloatArray,
        val low: Boolean,
    ) {
        var visible = false
        var lastLevel = -1.0f
    }
    private val beams = ArrayList<Beam>()
    // the model's material instances in GLB material order, matched by
    // name (see orderedMaterials): every profile index goes through this
    private var orderedMats: Array<MaterialInstance?>? = null
    private var beamVertexBuffer: VertexBuffer? = null
    private var beamIndexBuffer: IndexBuffer? = null

    init {
        isOpaque = true
        // one Engine in the process: retire whoever holds it (the preview
        // behind the import confirmation, say) before creating ours
        live?.takeIf { it !== this }?.supersede()
        live = this
        try {
            setup()
        } catch (e: Throwable) {
            fail("engine/model load", e)
        }
    }

    /** Retired by a newer view taking the process's one Engine; not an error. */
    private fun supersede() {
        superseded = true
        frameQueued = false
        Choreographer.getInstance().removeFrameCallback(this)
        destroy()
    }

    private fun setup() {
        // Gltfio.init(), not Filament.init(): it loads libgltfio-jni (and
        // calls Filament.init() itself). With only Filament.init() the
        // engine came up but the first gltfio call - UbershaderProvider -
        // died with UnsatisfiedLinkError, for every model, in the preview
        // and in the import confirmation alike. Once per process.
        ensureNativesLoaded()
        val eng = Engine.create()
            ?: throw IllegalStateException("Filament would not create an Engine")
        engine = eng
        renderer = eng.createRenderer()
        val sc = eng.createScene()
        scene = sc
        val vw = eng.createView()
        view = vw
        cameraEntity = eng.entityManager.create()
        val cam = eng.createCamera(cameraEntity)
        camera = cam
        cam.setExposure(16.0f, 1.0f / 125.0f, 100.0f)
        vw.camera = cam
        vw.scene = sc
        // a touch of bloom, so the lit lamps glow the way the sprite's do -
        // at night only: by day it was a full-screen pass for nothing
        try { readPerf() } catch (e: Throwable) { lightPost = false }
        applyPostProcessing(vw)
        applyRenderScale()

        // near-black behind the car, as the Arrow HUD's waiting face is
        val sky = Skybox.Builder().color(0.004f, 0.004f, 0.006f, 1.0f).build(eng)
        skybox = sky
        sc.skybox = sky
        // soft studio ambient without an environment file: one spherical-harmonic
        // term plus a key light, the programmatic stand-in for the simulator's
        // room environment (an IBL KTX can replace it in a later stage)
        val indirect = IndirectLight.Builder()
            .intensity(if (night) NIGHT_AMBIENT else DAY_AMBIENT)
            .radiance(1, floatArrayOf(1.0f, 1.0f, 1.0f))
            .irradiance(1, floatArrayOf(1.0f, 1.0f, 1.0f))
            .build(eng)
        indirectLight = indirect
        sc.indirectLight = indirect
        lightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.98f, 0.94f)
            .intensity(if (night) NIGHT_KEY else DAY_KEY)
            .direction(-0.45f, -1.0f, -0.35f)
            .castShadows(false)
            .build(eng, lightEntity)
        sc.addEntity(lightEntity)

        val provider = UbershaderProvider(eng)
        materialProvider = provider
        assetLoader = AssetLoader(eng, provider, EntityManager.get())
        resourceLoader = ResourceLoader(eng, true)
        loadModel(modelBytes)
        placeCamera()

        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        uiHelper = helper
        helper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                val e = engine ?: return
                swapChain?.let { e.destroySwapChain(it) }
                swapChain = e.createSwapChain(surface, helper.swapChainFlags)
            }

            override fun onDetachedFromSurface() {
                val e = engine ?: return
                swapChain?.let {
                    e.destroySwapChain(it)
                    // don't return before Filament is done with the surface,
                    // or Android may destroy it underneath the engine
                    e.flushAndWait()
                    swapChain = null
                }
            }

            override fun onResized(width: Int, height: Int) {
                if (width <= 0 || height <= 0) return
                aspect = width.toDouble() / height.toDouble()
                view?.viewport = Viewport(0, 0, width, height)
                placeCamera()
                dirtyFrames = maxOf(dirtyFrames, 12)
                postFrame()
            }
        }
        helper.attachTo(this)
    }

    /**
     * The waiting faces (preview, driver's display) render the scene at
     * three-quarter scale and upscale: about 44% fewer fragments and bloom
     * texels for a car that sits still breathing, with no visible softness
     * at the panel's size. The import confirmation ([interactive]) keeps
     * full resolution, so the model is judged at its sharpest.
     */
    /**
     * Bloom and the HDR colour buffer, full quality unless the light
     * post-processing switch is on (perf etapa 3, an A/B he picks):
     * bloom at half the minor-axis resolution with one blur level fewer
     * and a medium HDR buffer instead of high. Strength and threshold
     * never move, so the lamps glow as much - the halo is just coarser.
     */
    private fun applyPostProcessing(vw: View) {
        try {
            vw.bloomOptions = vw.bloomOptions.apply {
                enabled = night && perfPanel != "performance"
                resolution = if (lightPost) 192 else 384
                levels = if (lightPost) 5 else 6
            }
            vw.renderQuality = vw.renderQuality.apply {
                hdrColorBuffer = if (lightPost) View.QualityLevel.MEDIUM
                    else View.QualityLevel.HIGH
            }
        } catch (e: Throwable) { }
    }

    private fun applyRenderScale() {
        val vw = view ?: return
        try {
            vw.dynamicResolutionOptions = vw.dynamicResolutionOptions.apply {
                // the confirmation keeps full resolution under the finger,
                // unless light post-processing scales it like the waiting
                // faces (perf etapa 3): 12x the panel's pixels was the
                // dearest surface in the app
                enabled = !interactive || lightPost
                homogeneousScaling = true
                minScale = 0.75f
                maxScale = 0.75f
            }
        } catch (e: Throwable) { }
    }

    /**
     * Loads [glb] as the vehicle, whole: the old model goes before the new
     * one arrives. Any failure throws to the caller, which reports it -
     * there is no other car to fall back to, by design.
     */
    private fun loadModel(glb: ByteArray) {
        val eng = engine ?: throw IllegalStateException("no engine")
        val sc = scene ?: throw IllegalStateException("no scene")
        val loader = assetLoader ?: throw IllegalStateException("no loader")
        val resources = resourceLoader ?: throw IllegalStateException("no resources")
        destroyBeams()
        asset?.let { old ->
            sc.removeEntities(old.entities)
            loader.destroyAsset(old)
        }
        asset = null
        orderedMats = null
        paint.clear()
        val buffer = ByteBuffer.allocateDirect(glb.size).order(ByteOrder.nativeOrder())
        buffer.put(glb)
        buffer.flip()
        val model = loader.createAsset(buffer)
            ?: throw IllegalStateException("vehicle GLB would not load")
        asset = model
        // loadResources hands back the loader itself in the Java API (the
        // native success flag is not exposed), so it is called for its
        // effect alone; anything it throws lands in the caller's failure
        resources.loadResources(model)
        model.releaseSourceData()
        sc.addEntities(model.entities)
        // lights the GLB declares itself (KHR_lights_punctual spots)
        // arrive always-on and answer to no control - the optics v3
        // Polo's pair even sits at the tail pointing backwards. The
        // menus own the lights here, so the model's own are put out
        // and the controller's channels plus the beams replace them
        var declaredLights = 0
        for (entity in model.entities) {
            val lm = eng.lightManager
            if (lm.hasComponent(entity)) {
                lm.setIntensity(lm.getInstance(entity), 0.0f)
                declaredLights++
            }
        }
        if (declaredLights > 0) Log.i("HorizonVehicle",
            "declared GLB lights put out: " + declaredLights)
        collectMaterials(model, glb)
        applyMaterials()
    }

    /**
     * The model's material instances in GLB material order, matched by
     * name. The order gltfio hands them back in is not the GLB's
     * material order and not a contract of the API - on the optics v3
     * Polo it follows first use in the node walk, so profile index 0
     * (the body paint) landed on the roof paint and index 7 on the
     * tyre: the wheels changed colour with the car and every light
     * channel wore the wrong piece, while earlier models happened to
     * come back in index order and hid it. Names are the contract
     * (the Filament maintainer's own guidance); duplicates match by
     * occurrence, and anything unmatched falls back to its index.
     */
    private fun orderedMaterials(model: FilamentAsset,
                                 info: VehicleModelInfo):
            Array<MaterialInstance?> {
        val instances = model.instance.materialInstances
        val byName = HashMap<String, ArrayDeque<MaterialInstance>>()
        for (instance in instances) {
            val name = try { instance.name } catch (e: Throwable) { null }
            if (!name.isNullOrEmpty())
                byName.getOrPut(name) { ArrayDeque() }.add(instance)
        }
        val used = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<MaterialInstance, Boolean>())
        // a material with no instance under its own name - an orphan
        // the GLB declares but no mesh wears, like the setas Polo's
        // amber indicator #22 - gets null, never another material's
        // instance. The old fallback handed it instances[index] in
        // gltfio's first-use order, which on that model is the alloy
        // wheel finish: the wheel was stolen from its own index,
        // every later index shifted onto the wrong piece, and a lamp
        // channel's emissive landed on the front wheel, lit salmon
        // in the import confirmation while other apps showed the
        // same GLB clean. Only when gltfio names nothing at all and
        // the counts agree is index order the contract left standing
        val indexOrder = byName.isEmpty() &&
            instances.size == info.materials.size
        val ordered = Array<MaterialInstance?>(info.materials.size) { index ->
            val named = byName[info.materials[index].name]
                ?.firstOrNull { it !in used }
            val picked = named
                ?: if (indexOrder) instances.getOrNull(index) else null
            if (picked != null) used.add(picked)
            picked
        }
        orderedMats = ordered
        Log.i("HorizonVehicle", "material instances matched by name: " +
            ordered.joinToString(", ") {
                try { it?.name ?: "(unmatched)" } catch (e: Throwable) { "?" }
            })
        return ordered
    }

    /** The rolling-gear material indices, bound to no channel ever. */
    private fun wheelIndices(info: VehicleModelInfo): Set<Int> =
        info.materials.filter { VehicleLightDetector.isWheelGear(it) }
            .map { it.index }.toSet()

    private fun collectMaterials(model: FilamentAsset, glb: ByteArray) {
        // universal lighting: analyse the GLB, detect each optical set, and let
        // a saved profile (an imported mapping) win over detection.
        // No material count or index is assumed - a different vehicle GLB gets
        // its own detection and its own profile, with no code change
        val info = VehicleModelAnalyzer.analyze(glb)
            ?: throw IllegalStateException("vehicle GLB would not analyse")
        modelInfo = info
        // fit the model to a car's footprint, centred on the ground, from
        // its world bounds (the analyser applies node transforms, so a
        // centimetre model under a 0.01 root scale still frames as a car)
        val span = maxOf(info.width, info.length)
        fitScale = if (span > 0f) (4.05f / span).coerceIn(0.0001f, 10000f) else 1.0f
        fitX = -(info.minX + info.maxX) / 2.0f * fitScale
        fitY = -info.minY * fitScale
        fitZ = -(info.minZ + info.maxZ) / 2.0f * fitScale
        val detected = VehicleLightDetector.detect(vehicleKey, info)
        // a profile saved before the paint detection learned that "lack"
        // hides inside "black" may still list plastic/chrome/leather as
        // paint, and any profile may list a wheel where no wheel
        // belongs; cleanProfile takes both out
        val saved = VehicleLightingProfile.fromJson(lightProfileJson)
            ?.takeIf { it.model == vehicleKey }
            ?.let { VehicleLightDetector.cleanProfile(it, info) }
        val inForce = saved ?: detected
        profile = inForce
        detectedProfile = detected
        // the material instances live on the asset's instance (FilamentAsset
        // itself has no getMaterialInstances in the Java API)
        val mats = orderedMaterials(model, info)
        val wheels = wheelIndices(info)
        paint.addAll(VehicleMaterialMapper.paint(inForce, mats, wheels))
        VehicleMaterialMapper.bind(lighting, inForce, mats, wheels)
        try {
            buildBeams(inForce, info, mats, model)
        } catch (e: Throwable) {
            // a beam that cannot be built is a missing decoration,
            // never a model that cannot be shown
            Log.w("HorizonVehicle", "light beams not built", e)
            destroyBeams()
        }
    }

    /** The picked colour on the paint; the lamps are the controller's. */
    private fun applyMaterials() {
        val r = srgbToLinear(((colour shr 16) and 0xFF) / 255.0f)
        val g = srgbToLinear(((colour shr 8) and 0xFF) / 255.0f)
        val b = srgbToLinear((colour and 0xFF) / 255.0f)
        for (mat in paint) {
            // a material variant without the parameter (an unlit paint,
            // say) keeps its own colour; it must not take the whole model
            // down - but say so in the log, or a paint that never takes
            // the colour looks exactly like a detection that never found it
            try {
                mat.setParameter("baseColorFactor", r, g, b, 1.0f)
            } catch (e: Throwable) {
                Log.w("HorizonVehicle", "paint baseColorFactor refused", e)
            }
            // body paint authored for a showroom IBL is often near-metal
            // (the Polo ultra hybrid's is 0.68 metallic): under this
            // scene's single key light and flat ambient a metal's colour
            // lives only in its reflections, so the picked colour barely
            // showed and looked unapplied, while a less metallic paint
            // (the Virtus, 0.41) took it beautifully. Cap the paint's
            // metalness so the colour the driver picked is the colour on
            // the body; the gloss (roughness) stays the model's own
            try {
                mat.setParameter("metallicFactor", 0.15f)
            } catch (e: Throwable) {
                Log.w("HorizonVehicle", "paint metallicFactor refused", e)
            }
        }
    }

    private fun srgbToLinear(c: Float): Float =
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    /**
     * The camera where the sprite's frame was rendered from: round the car by the
     * view angle (0 side, 40 front three-quarter, 220 rear three-quarter; the nose
     * is +Z, so the eye sits at (cos, height, sin)), at the picked height, dollied
     * by the Polo size, framing shifted by the 20 px nudges.
     */
    private fun placeCamera() {
        val cam = camera ?: return
        val fov = 35.0
        val near = 0.1
        val top = tan(Math.toRadians(fov / 2.0)) * near
        cam.setProjection(Camera.Projection.PERSPECTIVE,
            -aspect * top, aspect * top, -top, top, near, 60.0)
        val a = Math.toRadians(angleDeg + userAngle.toDouble())
        val dist = 7.6 * 100.0 / (sizePct.coerceIn(50, 200) * userZoom)
        val camT = (camHeight + userCam).coerceIn(0f, 2f)
        val eyeY = if (camT < 1f) 0.55 + 0.8 * camT else 1.35 + 1.05 * (camT - 1f)
        var eyeX = cos(a) * dist
        var eyeZ = sin(a) * dist
        var centreX = 0.0
        var centreZ = 0.0
        var centreY = 0.62
        // the nudges, in the cluster window's pixels turned into metres at the car:
        // right on the glass is the camera's right, down is down
        val visibleH = 2.0 * tan(Math.toRadians(fov / 2.0)) * dist
        val dx = px * (visibleH * aspect) / 1010.0
        val dy = py * visibleH / 376.0
        val fx = -cos(a)
        val fz = -sin(a)
        val rx = -fz
        val rz = fx
        eyeX -= rx * dx; eyeZ -= rz * dx
        centreX -= rx * dx; centreZ -= rz * dx
        centreY += dy
        cam.lookAt(eyeX, eyeY + dy, eyeZ, centreX, centreY, centreZ, 0.0, 1.0, 0.0)
    }

    /** The vehicle's values from the settings, applied straight away. */
    fun setState(active: Boolean, colour: Int, angleDeg: Int, camHeight: Int,
                 sizePct: Int, px: Int, py: Int, breathPct: Int,
                 lightModes: Map<LightId, String>,
                 lightPcts: Map<LightId, Int>, lightsBreathing: Boolean,
                 lightProfileJson: String, night: Boolean, modelBytes: ByteArray? = null,
                 vehicleKey: String? = null) {
        val vehicleChanged = vehicleKey != null && vehicleKey != this.vehicleKey &&
            modelBytes != null
        if (vehicleChanged) {
            this.vehicleKey = vehicleKey!!
            this.modelBytes = modelBytes!!
            userAngle = 0f; userCam = 0f; userZoom = 1f
        }
        val colourChanged = colour != this.colour
        val nightChanged = night != this.night
        val perfBefore = perfPanel
        val lightPostBefore = lightPost
        try { readPerf() } catch (e: Throwable) { }
        val lightPostChanged = lightPost != lightPostBefore || perfPanel != perfBefore
        val beamsCoreChanged = (perfPanel == "performance") != (perfBefore == "performance")
        val profileChanged = lightProfileJson != this.lightProfileJson
        this.active = active
        this.colour = colour
        this.angleDeg = angleDeg
        this.camHeight = camHeight
        this.sizePct = sizePct
        this.px = px
        this.py = py
        this.breathPct = breathPct
        this.night = night
        this.lightProfileJson = lightProfileJson
        animated = breathPct > 0 || lightModes.values.any {
            it == "blink" || (it == "breath" && lightsBreathing) }
        val sig = "$active|$colour|$angleDeg|$camHeight|$sizePct|$px|$py|" +
            "$breathPct|$night|$vehicleKey|$lightProfileJson|" +
            lightModes.entries.joinToString(",") { "${it.key}=${it.value}" } + "|" +
            lightPcts.entries.joinToString(",") { "${it.key}=${it.value}" } +
            "|$lightsBreathing"
        if (sig != stateSig) { stateSig = sig; dirtyFrames = maxOf(dirtyFrames, 12); postFrame() }
        lighting.setState(lightModes, lightPcts, lightsBreathing, night)
        if (failed || destroyed || superseded) return
        try {
            // a different vehicle was imported: swap the model whole; its
            // profile rides in lightProfileJson
            if (vehicleChanged) loadModel(this.modelBytes)
            if (profileChanged && !vehicleChanged) asset?.let { model ->
                // a manual mapping was saved (or reset): rebind the channels
                // in place - reset falls back to this model's own detection;
                // the model itself is never reloaded or altered
                val inForce = VehicleLightingProfile.fromJson(lightProfileJson)
                    ?.takeIf { it.model == this.vehicleKey }
                    ?.let { savedProfile ->
                        modelInfo?.let {
                            VehicleLightDetector.cleanProfile(savedProfile, it)
                        } ?: savedProfile
                    } ?: detectedProfile
                if (inForce != null) {
                    profile = inForce
                    paint.clear()
                    // never the raw gltfio order: that is first-use
                    // order, and profile indices would land on the
                    // wrong pieces (the lit-wheel bug)
                    val mats = orderedMats
                        ?: modelInfo?.let { orderedMaterials(model, it) }
                    if (mats != null) {
                        val wheels = modelInfo?.let { wheelIndices(it) }
                            ?: emptySet()
                        paint.addAll(VehicleMaterialMapper.paint(
                            inForce, mats, wheels))
                        VehicleMaterialMapper.bind(lighting, inForce, mats,
                            wheels)
                    }
                    applyMaterials()
                    try {
                        modelInfo?.let { info ->
                            if (mats != null)
                                buildBeams(inForce, info, mats, model)
                        }
                    } catch (e: Throwable) {
                        Log.w("HorizonVehicle", "light beams not rebuilt", e)
                        destroyBeams()
                    }
                }
            }
            if (colourChanged) applyMaterials()
            if (lightPostChanged) {
                if (!bloomRetried) view?.let { v -> applyPostProcessing(v) }
                applyRenderScale()
                dirtyFrames = maxOf(dirtyFrames, 12); postFrame()
            }
            if (beamsCoreChanged && !vehicleChanged && !profileChanged) {
                // core-only beams on/off: rebuild the cones with the shells
                // the profile allows, from the state already in force
                try {
                    val inForce = profile
                    val model = asset
                    val mats = orderedMats
                    if (inForce != null && model != null && mats != null)
                        modelInfo?.let { buildBeams(inForce, it, mats, model) }
                } catch (e: Throwable) {
                    Log.w("HorizonVehicle", "light beams not rebuilt for profile", e)
                    destroyBeams()
                }
                dirtyFrames = maxOf(dirtyFrames, 12); postFrame()
            }
            if (nightChanged) {
                if (!bloomRetried) try {
                    view?.let { v -> applyPostProcessing(v) }
                } catch (e: Throwable) { }
                indirectLight?.intensity = if (night) NIGHT_AMBIENT else DAY_AMBIENT
                engine?.let { eng ->
                    val lm = eng.lightManager
                    lm.setIntensity(lm.getInstance(lightEntity),
                        if (night) NIGHT_KEY else DAY_KEY)
                }
            }
            placeCamera()
        } catch (e: Throwable) {
            fail("settings", e)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return super.onTouchEvent(event)
        pinch.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x; lastTouchY = event.y
            }
            MotionEvent.ACTION_MOVE -> if (event.pointerCount == 1 &&
                !pinch.isInProgress) {
                userAngle += (event.x - lastTouchX) * 0.35f
                userCam = (userCam + (lastTouchY - event.y) * 0.004f)
                    .coerceIn(-1f, 1f)
                lastTouchX = event.x; lastTouchY = event.y
                placeCamera()
                dirtyFrames = maxOf(dirtyFrames, 12)
                postFrame()
            }
        }
        return true
    }

    private fun postFrame() {
        if (frameQueued || failed || destroyed || superseded) return
        frameQueued = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postFrame()
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(this)
        destroy()
        super.onDetachedFromWindow()
    }

    override fun doFrame(frameTimeNanos: Long) {
        frameQueued = false
        if (destroyed || failed || superseded) return
        // inactive or a still scene with nothing dirty: stop asking for
        // frames at all (setState/touch/resize post again on change)
        // instead of waking the Choreographer 60x a second for ever
        if (!active) return
        if (!interactive && !animated && dirtyFrames <= 0) return
        postFrame()
        // the breathing is slow: 20 fps is plenty while waiting (preview, driver's display)
        // and cuts the GPU work to a third; the import confirmation keeps 30 so dragging the
        // car round stays smooth under the finger
        if (frameTimeNanos - lastFrameNanos < (if (interactive) 33_000_000L else 50_000_000L)) return
        // a still scene (no breathing, no blinking lights, no finger) is
        // drawn a few frames after each change and then left alone
        lastFrameNanos = frameTimeNanos
        val helper = uiHelper ?: return
        val chain = swapChain ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        if (!helper.isReadyToRender) return
        try {
            breathe(frameTimeNanos)
            // the lights read the same monotonic clock; startNanos is set by
            // breathe() on the first frame
            lighting.update((frameTimeNanos - startNanos) / 1_000_000_000.0)
            updateBeams()
            if (rend.beginFrame(chain, frameTimeNanos)) {
                rend.render(vw)
                rend.endFrame()
                if (dirtyFrames > 0) dirtyFrames--
            }
        } catch (e: Throwable) {
            // bloom is decoration: if the first frame dies with it on (a
            // fullscreen viewport on a weaker GPU, say), drop it and keep
            // rendering rather than declaring the model unshowable
            if (!bloomRetried) {
                bloomRetried = true
                try {
                    view?.bloomOptions = view!!.bloomOptions.apply { enabled = false }
                } catch (ignored: Throwable) { fail("frame", e) }
            } else fail("frame", e)
        }
    }

    /** The breathing: the whole car rises, falls and swells a touch, on the sprite's 4.5 s. */
    private fun breathe(frameTimeNanos: Long) {
        val eng = engine ?: return
        val model = asset ?: return
        if (startNanos == 0L) startNanos = frameTimeNanos
        val t = (frameTimeNanos - startNanos) / 1_000_000_000.0
        val wave = sin(t * 2.0 * Math.PI / 4.5)
        val amount = breathPct.coerceIn(0, 200) / 100.0
        val scale = (1.0 + 0.012 * wave * amount).toFloat() * fitScale
        val lift = (0.035 * wave * amount).toFloat()
        val m = floatArrayOf(
            scale, 0f, 0f, 0f,
            0f, scale, 0f, 0f,
            0f, 0f, scale, 0f,
            fitX, fitY + lift, fitZ, 1f,
        )
        val tcm = eng.transformManager
        tcm.setTransform(tcm.getInstance(model.root), m)
    }

    /**
     * Builds the four beam cones (high beam pair, low beam pair) for the model
     * in force. The material is cloned from a transparent (alphaMode
     * BLEND) material the GLB itself carries - Filament materials are
     * compiled ahead of time and this app ships none of its own - so a
     * model with no transparent material simply gets no beam, logged,
     * with the lenses still lit by the controller. Origins come from
     * the mapped materials' bounds; the nose direction is derived from
     * where the front lamps sit against the rear ones, never assumed,
     * because models disagree about which way +Z points. Each cone is
     * parented to the model root, so the fit and the breathing carry
     * it with the car for free.
     */
    private fun buildBeams(profile: VehicleLightingProfile,
                           info: VehicleModelInfo,
                           mats: Array<MaterialInstance?>,
                           model: FilamentAsset) {
        destroyBeams()
        val eng = engine ?: return
        val sourceIndex = info.materials.firstOrNull {
            it.alphaBlend && !it.hasBaseTexture && !it.hasEmissiveTexture
        }?.index ?: info.materials.firstOrNull { it.alphaBlend }?.index
        if (sourceIndex == null || sourceIndex !in mats.indices) {
            Log.i("HorizonVehicle", "no transparent material: no light beams")
            return
        }
        val sourceMaterial = mats[sourceIndex]?.material
        if (sourceMaterial == null) {
            Log.i("HorizonVehicle", "beam material unavailable: no light beams")
            return
        }
        Log.i("HorizonVehicle", "beam material cloned from " +
            info.materials[sourceIndex].name)

        fun union(vararg ids: LightId): FloatArray? {
            var found = false
            var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE
            var z0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
            for (index in ids.flatMap { profile.materialsOf(it) }) {
                val b = info.bounds[index] ?: continue
                found = true
                if (b.minX < x0) x0 = b.minX
                if (b.minY < y0) y0 = b.minY
                if (b.minZ < z0) z0 = b.minZ
                if (b.maxX > x1) x1 = b.maxX
                if (b.maxY > y1) y1 = b.maxY
                if (b.maxZ > z1) z1 = b.maxZ
            }
            return if (found) floatArrayOf(x0, y0, z0, x1, y1, z1) else null
        }
        fun centreZ(box: FloatArray?) =
            box?.let { (it[2] + it[5]) / 2.0f }
        val frontZ = listOfNotNull(
            centreZ(union(LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R)),
            centreZ(union(LightId.LOW_BEAM_L, LightId.LOW_BEAM_R)),
            centreZ(union(LightId.DRL_L, LightId.DRL_R))).maxOrNull()
        val rearZ = listOfNotNull(
            centreZ(union(LightId.TAIL_L, LightId.TAIL_R)),
            centreZ(union(LightId.BRAKE_L, LightId.BRAKE_R))).minOrNull()
        val modelCentreZ = (info.minZ + info.maxZ) / 2.0f
        val sign = when {
            frontZ != null && rearZ != null ->
                if (frontZ >= rearZ) 1.0f else -1.0f
            frontZ != null -> if (frontZ >= modelCentreZ) 1.0f else -1.0f
            else -> 1.0f
        }
        val modelCentreX = (info.minX + info.maxX) / 2.0f

        // one shared cone per shell: unit length along +Z, radius
        // growing from the lens to the throw's end. The rings exist
        // only to carry the vertex alpha: the old per-segment
        // material falloff (1-t)^1.7 times the old vertex alpha
        // (1-t)^1.35 is the single (1-t)^3.05 baked below, so the
        // longitudinal gradient is the same curve, interpolated
        // continuously instead of stepped per segment, and each
        // shell draws as one primitive. The shells share the throw
        // but not the girth: halo widest and faintest, core
        // narrowest and brightest. Both windings are emitted, so
        // the cone reads from every angle whatever culling the
        // source material was compiled with
        val sides = 24
        val rings = 15
        // performance profile: core shell only (4 draws, not 12); the core
        // keeps its own scale and weight, so the beam narrows, never brightens
        val shellScales = if (perfPanel == "performance") floatArrayOf(0.36f)
            else floatArrayOf(1.0f, 0.66f, 0.36f)
        val shellWeights = if (perfPanel == "performance") floatArrayOf(1.0f)
            else floatArrayOf(0.20f, 0.50f, 1.0f)
        val stride = 40
        val vertexData = ByteBuffer.allocateDirect(
            shellScales.size * rings * (sides + 1) * stride)
            .order(ByteOrder.nativeOrder())
        for (shellScale in shellScales) {
          for (ring in 0 until rings) {
            val t = ring / (rings - 1).toFloat()
            // a touch of ease: the mouth opens a little faster than a
            // straight cone near the lens, the way scattered light does
            val radius = (0.20f + 0.80f *
                Math.pow(t.toDouble(), 0.9).toFloat()) * shellScale
            for (side in 0..sides) {
                val a = side / sides.toFloat() * 2.0 * Math.PI
                vertexData.putFloat((kotlin.math.cos(a) * radius).toFloat())
                vertexData.putFloat((kotlin.math.sin(a) * radius).toFloat())
                vertexData.putFloat(t)
                // tangents (identity quaternion), colour, both UV sets:
                // the ubershader variant may require any of them
                vertexData.putShort(0); vertexData.putShort(0)
                vertexData.putShort(0); vertexData.putShort(32767)
                vertexData.put(255.toByte()); vertexData.put(255.toByte())
                vertexData.put(255.toByte())
                // vertex alpha multiplies the base colour between
                // rings: strong at the lens, gone at the tip. The
                // exponent carries both old falloffs (see above)
                vertexData.put((Math.pow(1.0 - t, 3.05) * 255)
                    .toInt().toByte())
                vertexData.putFloat(side / sides.toFloat())
                vertexData.putFloat(t)
                vertexData.putFloat(side / sides.toFloat())
                vertexData.putFloat(t)
            }
          }
        }
        vertexData.flip()
        val vb = VertexBuffer.Builder()
            .vertexCount(shellScales.size * rings * (sides + 1))
            .bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0,
                VertexBuffer.AttributeType.FLOAT3, 0, stride)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0,
                VertexBuffer.AttributeType.SHORT4, 12, stride)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 0,
                VertexBuffer.AttributeType.UBYTE4, 20, stride)
            .normalized(VertexBuffer.VertexAttribute.COLOR)
            .attribute(VertexBuffer.VertexAttribute.UV0, 0,
                VertexBuffer.AttributeType.FLOAT2, 24, stride)
            .attribute(VertexBuffer.VertexAttribute.UV1, 0,
                VertexBuffer.AttributeType.FLOAT2, 32, stride)
            .build(eng)
        vb.setBufferAt(eng, 0, vertexData)
        beamVertexBuffer = vb
        val indicesPerSegment = sides * 2 * 2 * 3
        val segments = rings - 1
        val indexData = ByteBuffer.allocateDirect(
            shellScales.size * segments * indicesPerSegment * 2)
            .order(ByteOrder.nativeOrder())
        for (shell in shellScales.indices) {
            val base = shell * rings * (sides + 1)
            for (ring in 0 until segments) {
                for (side in 0 until sides) {
                    val a = base + ring * (sides + 1) + side
                    val b = a + 1
                    val c = a + sides + 1
                    val d = c + 1
                    for (index in intArrayOf(a, c, b, b, c, d,
                            a, b, c, b, d, c))
                        indexData.putShort(index.toShort())
                }
            }
        }
        indexData.flip()
        val ib = IndexBuffer.Builder()
            .indexCount(shellScales.size * segments * indicesPerSegment)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(eng)
        ib.setBuffer(eng, indexData)
        beamIndexBuffer = ib

        fun beamPair(ids: Array<LightId>, low: Boolean,
                     lengthM: Float, radiusXM: Float, radiusYM: Float,
                     pitchDeg: Double, fallbackY: Float, xFrac: Float) {
            val box = union(*ids)
            val originY = box?.let { (it[1] + it[4]) / 2.0f }
                ?: (info.minY + info.height * fallbackY)
            val front = if (sign > 0) info.maxZ else info.minZ
            val originZ = (box?.let { if (sign > 0) it[5] else it[2] }
                ?: front) - sign * 0.03f / fitScale
            val xs = if (box != null && box[3] - box[0] <= info.width * 0.5f) {
                val offset = kotlin.math.abs(
                    (box[0] + box[3]) / 2.0f - modelCentreX)
                floatArrayOf(modelCentreX - offset, modelCentreX + offset)
            } else floatArrayOf(modelCentreX - info.width * xFrac,
                modelCentreX + info.width * xFrac)
            // fitted metres into model units: the cone rides the root
            // transform, whose scale is fitScale
            val length = lengthM / fitScale
            val radiusX = radiusXM / fitScale
            val radiusY = radiusYM / fitScale
            val pitch = Math.toRadians(pitchDeg)
            val cosP = kotlin.math.cos(pitch).toFloat()
            val sinP = kotlin.math.sin(pitch).toFloat()
            for (x in xs) {
                val entity = EntityManager.get().create()
                // one material per shell, halo first so the core
                // draws over the diffusion, never under it
                val beamMats = Array(shellScales.size) {
                    val inst = sourceMaterial.createInstance()
                    // a fresh instance wears the material's defaults,
                    // not the source's values; texture slots are put
                    // away so no glass texture rides the cone
                    fun param(name: String, block: () -> Unit) {
                        try { block() } catch (e: Throwable) { }
                    }
                    param("baseColorFactor") {
                        inst.setParameter("baseColorFactor",
                            1.0f, 0.95f, 0.85f, 0.0f)
                    }
                    param("emissiveFactor") {
                        inst.setParameter("emissiveFactor", 0.0f, 0.0f, 0.0f)
                    }
                    param("metallicFactor") {
                        inst.setParameter("metallicFactor", 0.0f)
                    }
                    param("roughnessFactor") {
                        inst.setParameter("roughnessFactor", 1.0f)
                    }
                    for (slot in arrayOf("baseColorIndex", "emissiveIndex",
                            "metallicRoughnessIndex", "normalIndex", "aoIndex"))
                        param(slot) { inst.setParameter(slot, -1) }
                    inst
                }
                val builder = RenderableManager.Builder(
                    shellScales.size)
                    .boundingBox(Box(0.0f, 0.0f, 0.5f, 1.0f, 1.0f, 0.5f))
                    .castShadows(false)
                    .receiveShadows(false)
                    .culling(false)
                for (prim in beamMats.indices) {
                    // the whole shell in one draw: its segment
                    // indices already lie contiguous in the buffer
                    builder.geometry(prim,
                        RenderableManager.PrimitiveType.TRIANGLES,
                        vb, ib, prim * segments * indicesPerSegment,
                        segments * indicesPerSegment)
                    builder.material(prim, beamMats[prim])
                }
                builder.build(eng, entity)
                val tcm = eng.transformManager
                tcm.create(entity)
                tcm.setParent(tcm.getInstance(entity),
                    tcm.getInstance(model.root))
                // column-major, as breathe() mounts the root: X across,
                // Y up the cone's mouth, Z along the throw, pitched
                // down toward the road, nose sign throughout
                tcm.setTransform(tcm.getInstance(entity), floatArrayOf(
                    sign * radiusX, 0.0f, 0.0f, 0.0f,
                    0.0f, radiusY * cosP, sign * radiusY * sinP, 0.0f,
                    0.0f, -length * sinP, sign * length * cosP, 0.0f,
                    x, originY, originZ, 1.0f,
                ))
                val weights = FloatArray(beamMats.size) {
                    shellWeights[it]
                }
                beams.add(Beam(entity, beamMats, weights, low))
            }
        }
        // the high beam throws the longer, rounder beam; the low beam
        // the shorter, wider, flatter and lower one
        beamPair(arrayOf(LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R),
            low = false, lengthM = 2.0f,
            radiusXM = 0.52f, radiusYM = 0.52f, pitchDeg = 5.0,
            fallbackY = 0.45f, xFrac = 0.31f)
        beamPair(arrayOf(LightId.LOW_BEAM_L, LightId.LOW_BEAM_R),
            low = true, lengthM = 1.15f,
            radiusXM = 0.68f, radiusYM = 0.30f, pitchDeg = 8.0,
            fallbackY = 0.18f, xFrac = 0.34f)
        Log.i("HorizonVehicle", "light beams built, nose sign " + sign)
    }

    /** The beams at the controller's current levels, written only on change. */
    private fun updateBeams() {
        val sc = scene ?: return
        for (beam in beams) {
            val level = if (beam.low) lighting.lowBeamLevel
                else lighting.highBeamLevel
            val visible = level > 0.01f
            if (visible != beam.visible) {
                beam.visible = visible
                if (visible) {
                    sc.addEntity(beam.entity)
                    // force the material write below: a level that
                    // settles just over the threshold must not leave
                    // the cone wearing its initial zero alpha
                    beam.lastLevel = -1.0f
                } else sc.removeEntity(beam.entity)
            }
            if (!visible) { beam.lastLevel = level; continue }
            // a hundredth of level is invisible; writing less often
            // keeps the breathing cheap with this many materials
            if (kotlin.math.abs(level - beam.lastLevel) < 0.01f) continue
            beam.lastLevel = level
            for (i in beam.mats.indices) {
                // the falloff along the throw rides the vertex
                // alpha now; what the material carries is the
                // shell's weight, the radial gradient: core full,
                // halo a whisper, so the edge dissolves instead of
                // ending, in emissive (which the bloom picks up, so
                // the core glows) over a faint transparent body.
                // Both lamps burn warm - headlight warm white, low
                // beam deeper amber and a touch denser, the way it
                // scatters in mist
                val falloff = beam.weights[i]
                val mat = beam.mats[i]
                try {
                    if (beam.low) {
                        mat.setParameter("emissiveFactor",
                            1.05f * level * falloff,
                            0.74f * level * falloff,
                            0.36f * level * falloff)
                        mat.setParameter("baseColorFactor",
                            1.0f, 0.82f, 0.52f,
                            0.13f * level.coerceAtMost(1.5f) * falloff)
                    } else {
                        mat.setParameter("emissiveFactor",
                            1.15f * level * falloff,
                            0.92f * level * falloff,
                            0.58f * level * falloff)
                        mat.setParameter("baseColorFactor",
                            1.0f, 0.90f, 0.72f,
                            0.10f * level.coerceAtMost(1.5f) * falloff)
                    }
                } catch (e: Throwable) { }
            }
        }
    }

    /** The beams let go whole; safe with none built, safe twice. */
    private fun destroyBeams() {
        val eng = engine
        if (eng != null) {
            for (beam in beams) {
                try { scene?.removeEntity(beam.entity) } catch (e: Throwable) { }
                try { eng.destroyEntity(beam.entity) } catch (e: Throwable) { }
                try {
                    EntityManager.get().destroy(beam.entity)
                } catch (e: Throwable) { }
                for (mat in beam.mats) {
                    try { eng.destroyMaterialInstance(mat) }
                    catch (e: Throwable) { }
                }
            }
            beamVertexBuffer?.let {
                try { eng.destroyVertexBuffer(it) } catch (e: Throwable) { }
            }
            beamIndexBuffer?.let {
                try { eng.destroyIndexBuffer(it) } catch (e: Throwable) { }
            }
        }
        beams.clear()
        beamVertexBuffer = null
        beamIndexBuffer = null
    }

    private fun fail(stage: String, e: Throwable) {
        if (failed || superseded) return
        failed = true
        Choreographer.getInstance().removeFrameCallback(this)
        destroy()
        android.util.Log.e("PoloFilamentView", "vehicle render failed at " + stage, e)
        val reason = stage + ": " + e.javaClass.simpleName +
            (e.message?.takeIf { it.isNotBlank() }?.let { " - " + it.take(140) } ?: "")
        // after the current composition, so the caller swaps cleanly
        post { onFailed?.invoke(reason) }
    }

    /** Let everything go, in Filament's own order; safe to call twice. */
    private fun destroy() {
        if (live === this) live = null
        if (destroyed) return
        destroyed = true
        val eng = engine
        try {
            uiHelper?.detach()
        } catch (e: Throwable) { }
        uiHelper = null
        if (eng != null) {
            // step by step, each on its own: one throwing step must not
            // leak the Engine itself, or every later attempt to render a
            // vehicle starts with a dead Engine still holding the process
            fun step(block: () -> Unit) {
                try { block() } catch (e: Throwable) { }
            }
            // the beams' cloned instances belong to a material of the
            // provider, so they go before the asset and the provider
            step { destroyBeams() }
            step {
                asset?.let { model ->
                    scene?.removeEntities(model.entities)
                    assetLoader?.destroyAsset(model)
                }
            }
            asset = null
            step { assetLoader?.destroy() }
            step { materialProvider?.destroyMaterials() }
            step { materialProvider?.destroy() }
            step { resourceLoader?.destroy() }
            step { indirectLight?.let { eng.destroyIndirectLight(it) } }
            step { skybox?.let { eng.destroySkybox(it) } }
            if (lightEntity != 0) {
                step { eng.destroyEntity(lightEntity) }
                step { EntityManager.get().destroy(lightEntity) }
                lightEntity = 0
            }
            step { renderer?.let { eng.destroyRenderer(it) } }
            step { view?.let { eng.destroyView(it) } }
            step { scene?.let { eng.destroyScene(it) } }
            if (cameraEntity != 0) {
                step { eng.destroyCameraComponent(cameraEntity) }
                step { EntityManager.get().destroy(cameraEntity) }
                cameraEntity = 0
            }
            step { eng.destroy() }
        }
        engine = null
        renderer = null
        scene = null
        view = null
        camera = null
        swapChain = null
        assetLoader = null
        materialProvider = null
        resourceLoader = null
        indirectLight = null
        skybox = null
    }

    private companion object {
        // the one view holding the process's Filament Engine, if any
        private var live: PoloFilamentView? = null
        // Filament + gltfio native libraries, loaded once per process,
        // before any Engine or gltfio use (preview, confirmation, and the
        // cluster surface when it comes all build this view first)
        @Volatile private var nativesLoaded = false

        @Synchronized
        fun ensureNativesLoaded() {
            if (nativesLoaded) return
            Gltfio.init()
            nativesLoaded = true
        }
        // ambient and key light, day and night (the exposure is the sunny f/16 one)
        const val DAY_AMBIENT = 26000.0f
        const val NIGHT_AMBIENT = 9000.0f
        const val DAY_KEY = 65000.0f
        const val NIGHT_KEY = 22000.0f
    }
}

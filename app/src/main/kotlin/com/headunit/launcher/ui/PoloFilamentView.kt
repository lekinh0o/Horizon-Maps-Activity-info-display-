package com.headunit.launcher.ui

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.headunit.launcher.ui.lighting.LightFunction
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
    private var lightTest = ""
    private var lightHighlight = -1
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

    private var failed = false
    private var superseded = false
    private var bloomRetried = false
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
        // a touch of bloom, so the lit lamps glow the way the sprite's do
        vw.bloomOptions = vw.bloomOptions.apply { enabled = true }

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
            }
        }
        helper.attachTo(this)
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
        asset?.let { old ->
            sc.removeEntities(old.entities)
            loader.destroyAsset(old)
        }
        asset = null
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
        collectMaterials(model, glb)
        applyMaterials()
    }

    private fun collectMaterials(model: FilamentAsset, glb: ByteArray) {
        // universal lighting: analyse the GLB, detect each optical set, and let
        // a saved profile (the editor's manual mapping) win over detection.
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
        // paint; cleanPaint takes those out (a hand-mapped set is kept)
        val saved = VehicleLightingProfile.fromJson(lightProfileJson)
            ?.takeIf { it.model == vehicleKey }
            ?.let { VehicleLightDetector.cleanPaint(it, info) }
        val inForce = saved ?: detected
        profile = inForce
        detectedProfile = detected
        // the material instances live on the asset's instance (FilamentAsset
        // itself has no getMaterialInstances in the Java API), in GLB order
        val mats = model.instance.materialInstances
        paint.addAll(VehicleMaterialMapper.paint(inForce, mats))
        VehicleMaterialMapper.bind(lighting, inForce, mats)
        applyEditorState(mats)
    }

    /** Editor test/highlight, re-applied when the settings move them. */
    private fun applyEditorState(mats: Array<MaterialInstance>? = null) {
        lighting.setTestFunction(
            LightFunction.of(lightTest).takeIf { it != LightFunction.NONE })
        val instances = mats ?: asset?.instance?.materialInstances
        lighting.setHighlight(
            if (lightHighlight in (instances?.indices ?: IntRange.EMPTY))
                arrayOf(instances!![lightHighlight]) else null)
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
                 headlightMode: String, drlMode: String, taillightMode: String,
                 fogMode: String, indicatorMode: String, brake: Boolean,
                 reverse: Boolean, lightsBreathing: Boolean,
                 headlightPct: Int, drlPct: Int, taillightPct: Int,
                 lightProfileJson: String, lightTest: String, lightHighlight: Int,
                 night: Boolean, modelBytes: ByteArray? = null,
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
        val profileChanged = lightProfileJson != this.lightProfileJson
        val editorChanged = lightTest != this.lightTest ||
            lightHighlight != this.lightHighlight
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
        this.lightTest = lightTest
        this.lightHighlight = lightHighlight
        lighting.setState(headlightMode, drlMode, taillightMode, fogMode,
            indicatorMode, brake, reverse, lightsBreathing, night,
            headlightPct, drlPct, taillightPct)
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
                            VehicleLightDetector.cleanPaint(savedProfile, it)
                        } ?: savedProfile
                    } ?: detectedProfile
                if (inForce != null) {
                    profile = inForce
                    paint.clear()
                    paint.addAll(VehicleMaterialMapper.paint(
                        inForce, model.instance.materialInstances))
                    VehicleMaterialMapper.bind(
                        lighting, inForce, model.instance.materialInstances)
                    applyMaterials()
                }
            }
            if (editorChanged) applyEditorState()
            if (colourChanged) applyMaterials()
            if (nightChanged) {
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
            }
        }
        return true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!failed && !destroyed && !superseded)
            Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(this)
        destroy()
        super.onDetachedFromWindow()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (destroyed || failed || superseded) return
        Choreographer.getInstance().postFrameCallback(this)
        if (!active) return
        // the breathing is slow: 30 fps is plenty and halves the GPU work
        if (frameTimeNanos - lastFrameNanos < 33_000_000L) return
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
            if (rend.beginFrame(chain, frameTimeNanos)) {
                rend.render(vw)
                rend.endFrame()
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

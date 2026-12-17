package com.headunit.launcher.ui

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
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
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.headunit.launcher.ImportedVehicle
import com.headunit.launcher.PoloAssets
import com.headunit.launcher.Prefs
import com.headunit.launcher.ui.lighting.LightFunction
import com.headunit.launcher.ui.lighting.VehicleLightDetector
import com.headunit.launcher.ui.lighting.VehicleLightingController
import com.headunit.launcher.ui.lighting.VehicleLightingProfile
import com.headunit.launcher.ui.lighting.VehicleMaterialMapper
import com.headunit.launcher.ui.lighting.VehicleModelAnalyzer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Spike (stage 1 of the real-3D Polo): the optimised Polo GLB rendered by Filament
 * (Google's PBR engine, gltfio loads the .glb as it is) in the driver-display
 * preview's waiting face, instead of the pre-rendered breathing sprite. The sprite
 * still draws underneath and on the real display; if anything here fails (no GL,
 * the model won't load), [onFailed] fires once and the preview falls back to the
 * sprite exactly as before.
 *
 * The controls are the Polo's own, read as the sprite reads them: the picked colour
 * goes on the paint material (baseColorFactor), headlight/DRL/taillight switch the
 * emissive of their materials, view angle and camera height place the camera
 * (angle 0 is the side, 40 the front three-quarter, 220 the rear three-quarter, as
 * the sprite's frames are labelled; the model's nose is +Z), size dollies the
 * camera, the 20 px nudges shift the framing, and the breathing size is the rise
 * and fall of the whole car. Day/night only holds the ambient light back, as the
 * sprite's glow is held back by day.
 *
 * Everything lives on the main thread, as Filament asks (one thread per Engine),
 * and is let go whole when the view leaves the window: surface detached first,
 * then the model, the loaders and the Engine, in the order Filament's own
 * ModelViewer destroys them. While the preview shows the guiding face the view
 * stays composed but inactive ([active] false): no frames are rendered.
 */
class PoloFilamentView(
    context: Context,
    // which vehicle to wear first: the built-in Polo ("polo_mk6") or an
    // imported GLB ("imported_<stamp>"); setState moves it live afterwards
    private var vehicleKey: String = "polo_mk6",
) : TextureView(context), Choreographer.FrameCallback {

    /** Fired once if Filament or the model fails; the caller shows the sprite instead. */
    var onFailed: (() -> Unit)? = null

    // the Polo's values, as the preview reads them from the settings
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
    // an imported model at any scale is fitted to the Polo's footprint and
    // centred, so the camera framing holds; the built-in Polo keeps identity
    private var fitScale = 1.0f
    private var fitX = 0.0f
    private var fitY = 0.0f
    private var fitZ = 0.0f

    private var failed = false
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
    private var lastFrameNanos = 0L
    private var startNanos = 0L

    // the material instances wearing each part, by their place in the GLB's
    // material list (gltfio hands them back in that order; the node names don't
    // carry the material, and one merged mesh wears several)
    private val paint = ArrayList<MaterialInstance>()

    init {
        isOpaque = true
        try {
            setup()
        } catch (e: Throwable) {
            fail()
        }
    }

    private fun setup() {
        Filament.init()
        val eng = Engine.create()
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
        loadModel(vehicleKey)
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
     * The vehicle in force: an imported GLB when [key] names one, else the
     * built-in Polo from its base64 asset. An imported model that won't load
     * here falls back to the built-in Polo (and the key follows it, so the
     * settings and the view agree); only the Polo failing too is fatal, and
     * then the sprite underneath is the preview, as before.
     */
    private fun loadModel(key: String) {
        val eng = engine ?: throw IllegalStateException("no engine")
        val sc = scene ?: throw IllegalStateException("no scene")
        val loader = assetLoader ?: throw IllegalStateException("no loader")
        val resources = resourceLoader ?: throw IllegalStateException("no resources")
        // the old model goes whole before the new one arrives
        asset?.let { old ->
            sc.removeEntities(old.entities)
            loader.destroyAsset(old)
        }
        asset = null
        paint.clear()
        val prefs = Prefs(context)
        val imported = key != MODEL_ID && ImportedVehicle.active(prefs) &&
            ImportedVehicle.modelId(prefs) == key
        val bytes = if (imported) ImportedVehicle.bytes(context, prefs) else null
        if (bytes == null && key != MODEL_ID) {
            // the import is gone or unreadable: the built-in Polo wears the face
            vehicleKey = MODEL_ID
            loadModel(MODEL_ID)
            return
        }
        val glb = bytes ?: PoloAssets.filamentModelBytes(context)
            ?: throw IllegalStateException("Polo GLB asset missing")
        try {
            val buffer = ByteBuffer.allocateDirect(glb.size).order(ByteOrder.nativeOrder())
            buffer.put(glb)
            buffer.flip()
            val model = loader.createAsset(buffer)
                ?: throw IllegalStateException("vehicle GLB would not load")
            asset = model
            // loadResources hands back the loader itself in the Java API (the
            // native success flag is not exposed), so it is called for its
            // effect alone; anything it throws lands in the fallback below
            resources.loadResources(model)
            model.releaseSourceData()
            sc.addEntities(model.entities)
            collectMaterials(model, glb)
            applyMaterials()
        } catch (e: Throwable) {
            if (key == MODEL_ID) throw e
            // the imported model failed in the engine: back to the Polo
            asset?.let { broken ->
                try {
                    sc.removeEntities(broken.entities)
                    loader.destroyAsset(broken)
                } catch (ignored: Throwable) { }
            }
            asset = null
            vehicleKey = MODEL_ID
            loadModel(MODEL_ID)
        }
    }

    private fun collectMaterials(model: FilamentAsset, glb: ByteArray) {
        // universal lighting: analyse the GLB, detect each optical set, and let
        // a saved profile (the editor's manual mapping) win over detection.
        // No material count or index is assumed - a different vehicle GLB gets
        // its own detection and its own profile, with no code change
        val info = VehicleModelAnalyzer.analyze(glb)
            ?: throw IllegalStateException("vehicle GLB would not analyse")
        // fit an imported model to the Polo's footprint, centred on the
        // ground; the built-in Polo keeps identity, exactly as approved
        if (vehicleKey == MODEL_ID) {
            fitScale = 1.0f; fitX = 0.0f; fitY = 0.0f; fitZ = 0.0f
        } else {
            val span = maxOf(info.width, info.length)
            fitScale = if (span > 0f) (4.05f / span).coerceIn(0.001f, 1000f) else 1.0f
            fitX = -(info.minX + info.maxX) / 2.0f * fitScale
            fitY = -info.minY * fitScale
            fitZ = -(info.minZ + info.maxZ) / 2.0f * fitScale
        }
        val detected = VehicleLightDetector.detect(vehicleKey, info)
        val saved = VehicleLightingProfile.fromJson(lightProfileJson)
            ?.takeIf { it.model == vehicleKey }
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
        for (mat in paint) mat.setParameter("baseColorFactor", r, g, b, 1.0f)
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
        val a = Math.toRadians(angleDeg.toDouble())
        val dist = 7.6 * 100.0 / sizePct.coerceIn(50, 200)
        val eyeY = when (camHeight.coerceIn(0, 2)) {
            0 -> 0.55; 2 -> 2.4; else -> 1.35
        }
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

    /** The Polo's values from the settings, applied straight away. */
    fun setState(active: Boolean, colour: Int, angleDeg: Int, camHeight: Int,
                 sizePct: Int, px: Int, py: Int, breathPct: Int,
                 headlightMode: String, drlMode: String, taillightMode: String,
                 fogMode: String, indicatorMode: String, brake: Boolean,
                 reverse: Boolean, lightsBreathing: Boolean,
                 headlightPct: Int, drlPct: Int, taillightPct: Int,
                 lightProfileJson: String, lightTest: String, lightHighlight: Int,
                 night: Boolean, vehicleKey: String = MODEL_ID) {
        val vehicleChanged = vehicleKey != this.vehicleKey
        if (vehicleChanged) this.vehicleKey = vehicleKey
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
        if (failed || destroyed) return
        try {
            // a different vehicle was picked (imported, or back to the Polo):
            // swap the model whole; its profile rides in lightProfileJson
            if (vehicleChanged) loadModel(this.vehicleKey)
            if (profileChanged && !vehicleChanged) asset?.let { model ->
                // a manual mapping was saved (or reset): rebind the channels
                // in place - reset falls back to this model's own detection;
                // the model itself is never reloaded or altered
                val inForce = VehicleLightingProfile.fromJson(lightProfileJson)
                    ?.takeIf { it.model == this.vehicleKey } ?: detectedProfile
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
            fail()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!failed && !destroyed) Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(this)
        destroy()
        super.onDetachedFromWindow()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (destroyed || failed) return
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
            fail()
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

    private fun fail() {
        if (failed) return
        failed = true
        Choreographer.getInstance().removeFrameCallback(this)
        destroy()
        // after the current composition, so the preview swaps to the sprite cleanly
        post { onFailed?.invoke() }
    }

    /** Let everything go, in Filament's own order; safe to call twice. */
    private fun destroy() {
        if (destroyed) return
        destroyed = true
        val eng = engine
        try {
            uiHelper?.detach()
        } catch (e: Throwable) { }
        uiHelper = null
        if (eng != null) {
            try {
                asset?.let { model ->
                    scene?.removeEntities(model.entities)
                    assetLoader?.destroyAsset(model)
                }
                asset = null
                assetLoader?.destroy()
                materialProvider?.destroyMaterials()
                materialProvider?.destroy()
                resourceLoader?.destroy()
                indirectLight?.let { eng.destroyIndirectLight(it) }
                skybox?.let { eng.destroySkybox(it) }
                if (lightEntity != 0) {
                    eng.destroyEntity(lightEntity)
                    EntityManager.get().destroy(lightEntity)
                    lightEntity = 0
                }
                renderer?.let { eng.destroyRenderer(it) }
                view?.let { eng.destroyView(it) }
                scene?.let { eng.destroyScene(it) }
                if (cameraEntity != 0) {
                    eng.destroyCameraComponent(cameraEntity)
                    EntityManager.get().destroy(cameraEntity)
                    cameraEntity = 0
                }
                eng.destroy()
            } catch (e: Throwable) { }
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
        const val MODEL_ID = "polo_mk6"
        // ambient and key light, day and night (the exposure is the sunny f/16 one)
        const val DAY_AMBIENT = 26000.0f
        const val NIGHT_AMBIENT = 9000.0f
        const val DAY_KEY = 65000.0f
        const val NIGHT_KEY = 22000.0f
    }
}

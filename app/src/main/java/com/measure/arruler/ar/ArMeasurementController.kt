package com.measure.arruler.ar

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.WindowManager
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.InstantPlacementPoint
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException
import com.measure.arruler.math.DepthHitFilter
import com.measure.arruler.model.AppSettings
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.BadgeStyle
import com.measure.arruler.model.MeasurementTool
import com.measure.arruler.model.ScreenBadge
import com.measure.arruler.model.Vec3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

enum class SurfaceLockQuality {
    NONE,
    INSTANT_APPROX,
    FEATURE_POINT,
    PLANE,
    DEPTH
}

data class ArHudState(
    val isTracking: Boolean = false,
    val hasSurfaceHit: Boolean = false,
    val lockQuality: SurfaceLockQuality = SurfaceLockQuality.NONE,
    val isSnapped: Boolean = false,
    val isDepthSupported: Boolean = false,
    val isVirtualFallback: Boolean = false,
    val realityScene: RealityTestScene = RealityTestScene.CHAIR,
    val statusMessage: String? = "Move phone slowly to detect surfaces",
    val activeTool: MeasurementTool = MeasurementTool.LINE,
    val stepHint: String = MeasurementTool.LINE.instruction,
    val measurementCount: Int = 0,
    val hasUndoableContent: Boolean = false,
    val canClosePolygon: Boolean = false,
    val badges: List<ScreenBadge> = emptyList()
)

class ArMeasurementController(
    private val activity: Activity
) : GLSurfaceView.Renderer {

    private val sessionManager = MeasurementSessionManager()
    private val backgroundRenderer = BackgroundRenderer()
    private val measurementRenderer = MeasurementGlRenderer()
    private val realitySceneRenderer = RealitySceneRenderer(activity.applicationContext)

    private val mainHandler = Handler(Looper.getMainLooper())

    private var arSession: Session? = null
    private val arAnchors = mutableListOf<Pair<Anchor, Vec3>>()
    private val hitSmoother = DepthHitFilter.AdaptiveSmoother()
    private var installRequested = false
    private var isResumed = false

    @Volatile
    var settings: AppSettings = AppSettings()

    @Volatile
    private var isVirtualFallbackMode = false

    @Volatile
    private var activeRealityScene: RealityTestScene = RealityTestScene.CHAIR

    @Volatile
    private var isDepthSupported = false

    private var viewportWidth = 1
    private var viewportHeight = 1
    private var viewportChanged = true

    @Volatile
    private var lastCameraPos = Vec3(0f, 1.35f, 0f)

    @Volatile
    private var lastCameraForward = Vec3(0f, -0.05f, -1f).normalized()

    @Volatile
    private var lastSmoothedHit: Vec3? = null

    @Volatile
    private var lastLockQuality: SurfaceLockQuality = SurfaceLockQuality.NONE

    @Volatile
    private var lastBadges: List<ScreenBadge> = emptyList()

    // Virtual reality-photo camera controls (yaw/pitch in radians) for emulator testing
    @Volatile
    private var virtualYaw = 0f

    @Volatile
    private var virtualPitch = -0.05f

    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)

    private var glSurfaceView: GLSurfaceView? = null

    private val _hudState = MutableStateFlow(ArHudState())
    val hudState: StateFlow<ArHudState> = _hudState.asStateFlow()

    private var lastHudEmitMs = 0L

    fun attachSurfaceView(view: GLSurfaceView) {
        glSurfaceView = view
        view.preserveEGLContextOnPause = true
        view.setEGLContextClientVersion(3)
        view.setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        view.setRenderer(this)
        view.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        view.setOnTouchListener { _, event ->
            if (isVirtualFallbackMode) {
                handleVirtualTouch(event)
                true
            } else {
                false
            }
        }
    }

    private fun handleVirtualTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                lastTouchX = event.x
                lastTouchY = event.y
                virtualYaw = (virtualYaw - dx * 0.0022f).coerceIn(-0.48f, 0.48f)
                virtualPitch = (virtualPitch - dy * 0.0022f).coerceIn(-0.52f, 0.46f)
            }
        }
    }

    fun cycleRealityScene() {
        val scenes = RealityTestScene.entries
        val next = scenes[(activeRealityScene.ordinal + 1) % scenes.size]
        selectRealityScene(next)
    }

    fun selectRealityScene(scene: RealityTestScene) {
        activeRealityScene = scene
        virtualYaw = scene.initialYaw
        virtualPitch = scene.initialPitch
        sessionManager.clearAll()
        emitHudNow()
    }

    fun onResume(hasCameraPermission: Boolean) {
        isResumed = true
        if (!hasCameraPermission) {
            glSurfaceView?.onResume()
            return
        }

        if (arSession == null && !isVirtualFallbackMode) {
            try {
                val availability = ArCoreApk.getInstance().checkAvailability(activity)
                if (availability == ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE) {
                    enableVirtualFallback()
                } else {
                    when (ArCoreApk.getInstance().requestInstall(activity, !installRequested)) {
                        ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                            installRequested = true
                            return
                        }
                        ArCoreApk.InstallStatus.INSTALLED -> {
                            createArSession()
                        }
                    }
                }
            } catch (_: UnavailableException) {
                enableVirtualFallback()
            } catch (_: SecurityException) {
                return
            } catch (_: Exception) {
                enableVirtualFallback()
            }
        }

        arSession?.let { session ->
            try {
                configureSession(session)
                session.resume()
            } catch (_: CameraNotAvailableException) {
                arSession = null
                enableVirtualFallback()
            } catch (_: Exception) {
                arSession = null
                enableVirtualFallback()
            }
        }
        glSurfaceView?.onResume()
    }

    fun onPause() {
        isResumed = false
        glSurfaceView?.onPause()
        arSession?.pause()
    }

    fun onDestroy() {
        detachAllAnchors()
        arSession?.close()
        arSession = null
    }

    private fun detachAllAnchors() {
        synchronized(arAnchors) {
            arAnchors.forEach { (anchor, _) ->
                try {
                    anchor.detach()
                } catch (_: Exception) {
                }
            }
            arAnchors.clear()
        }
    }

    fun applySettings(newSettings: AppSettings) {
        val depthChanged = settings.useDepthApi != newSettings.useDepthApi
        settings = newSettings
        if (depthChanged) {
            arSession?.let { session ->
                glSurfaceView?.queueEvent {
                    try {
                        configureSession(session)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun createArSession() {
        val session = Session(activity)
        configureSession(session)
        arSession = session
        isVirtualFallbackMode = false
    }

    private fun configureSession(session: Session) {
        val config = session.config
        config.focusMode = Config.FocusMode.AUTO
        config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
        config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
        config.instantPlacementMode = Config.InstantPlacementMode.LOCAL_Y_UP

        val depthSupported = session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
        isDepthSupported = depthSupported
        config.depthMode = if (depthSupported && settings.useDepthApi) {
            Config.DepthMode.AUTOMATIC
        } else {
            Config.DepthMode.DISABLED
        }
        session.configure(config)
    }

    private fun enableVirtualFallback() {
        isVirtualFallbackMode = true
        virtualYaw = activeRealityScene.initialYaw
        virtualPitch = activeRealityScene.initialPitch
        _hudState.value = _hudState.value.copy(
            isVirtualFallback = true,
            isTracking = true,
            realityScene = activeRealityScene,
            statusMessage = null
        )
    }

    fun selectTool(tool: MeasurementTool) {
        sessionManager.selectTool(tool)
        emitHudNow()
    }

    fun addPoint(): Boolean {
        val hit = lastSmoothedHit
        val accepted = sessionManager.onAddPoint(
            hitPoint = hit,
            cameraPos = lastCameraPos,
            cameraForward = lastCameraForward,
            snapEnabled = settings.snapToPoints
        )
        if (accepted) {
            // Pin an ARCore Anchor at the placed point so ARCore maintains high SLAM stability
            if (!isVirtualFallbackMode && hit != null) {
                val session = arSession
                if (session != null) {
                    glSurfaceView?.queueEvent {
                        try {
                            val pose = Pose.makeTranslation(hit.x, hit.y, hit.z)
                            val anchor = session.createAnchor(pose)
                            synchronized(arAnchors) {
                                arAnchors.add(anchor to hit)
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            emitHudNow()
        }
        return accepted
    }

    fun closePolygon(): Boolean {
        val closed = sessionManager.closePolygon()
        if (closed) {
            emitHudNow()
        }
        return closed
    }

    fun undo(): Boolean {
        val undone = sessionManager.undo()
        if (undone) {
            emitHudNow()
        }
        return undone
    }

    fun clearAll() {
        sessionManager.clearAll()
        glSurfaceView?.queueEvent { detachAllAnchors() }
        emitHudNow()
    }

    fun currentMeasurements(): List<ArMeasurement> = sessionManager.measurements

    private fun emitHudNow() {
        val cur = _hudState.value
        _hudState.value = cur.copy(
            activeTool = sessionManager.activeTool,
            stepHint = sessionManager.currentStepHint(),
            measurementCount = sessionManager.measurements.size,
            hasUndoableContent = sessionManager.hasAnyContent(),
            canClosePolygon = sessionManager.canClosePolygon(),
            isSnapped = sessionManager.isSnappedToExisting,
            realityScene = activeRealityScene
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.14f, 0.12f, 0.22f, 1.0f)
        backgroundRenderer.createOnGlThread()
        measurementRenderer.createOnGlThread()
        realitySceneRenderer.createOnGlThread()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        viewportChanged = true
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (isVirtualFallbackMode) {
            drawVirtualFallbackFrame()
            return
        }

        val session = arSession ?: return

        try {
            if (viewportChanged) {
                val rotation = getDisplayRotation()
                session.setDisplayGeometry(rotation, viewportWidth, viewportHeight)
                viewportChanged = false
            }
            session.setCameraTextureName(backgroundRenderer.cameraTextureId)

            val frame = session.update()
            val camera = frame.camera

            backgroundRenderer.draw(frame)

            camera.getProjectionMatrix(projMatrix, 0, 0.05f, 40.0f)
            camera.getViewMatrix(viewMatrix, 0)
            Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

            val camPose = camera.pose
            val camPos = Vec3(camPose.tx(), camPose.ty(), camPose.tz())
            val zAxis = camPose.zAxis
            val camForward = Vec3(-zAxis[0], -zAxis[1], -zAxis[2]).normalized()
            lastCameraPos = camPos
            lastCameraForward = camForward

            val tracking = camera.trackingState == TrackingState.TRACKING
            if (tracking) {
                syncAnchorDrift()
            }

            val hitResult = if (tracking) performCenterHitTest(frame, camPos, camForward) else null
            val hitPoint = hitResult?.first
            val lockQuality = hitResult?.second ?: SurfaceLockQuality.NONE
            lastLockQuality = lockQuality

            val smoothed = hitSmoother.filter(hitPoint)
            lastSmoothedHit = smoothed

            if (tracking) {
                sessionManager.updateAim(
                    hitPoint = smoothed,
                    cameraPos = camPos,
                    cameraForward = camForward,
                    snapEnabled = settings.snapToPoints
                )

                if (settings.showPlaneGrid) {
                    val planes = session.getAllTrackables(Plane::class.java)
                    measurementRenderer.drawDetectedPlanes(planes, viewProjMatrix)
                }

                measurementRenderer.drawMeasurements(
                    measurements = sessionManager.measurements,
                    draft = sessionManager.draft,
                    viewProj = viewProjMatrix,
                    cameraPos = camPos,
                    aimHitPoint = smoothed,
                    isSnapped = sessionManager.isSnappedToExisting
                )
            }

            val badges = if (tracking) {
                sessionManager.buildScreenBadges(
                    viewProj = viewProjMatrix,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                    unit = settings.unit
                )
            } else {
                emptyList()
            }
            lastBadges = badges

            val statusMsg = when {
                !tracking -> "Move phone slowly to scan room"
                smoothed == null -> "Point camera at a textured surface"
                lockQuality == SurfaceLockQuality.INSTANT_APPROX -> "Move slightly for precise surface lock"
                else -> null
            }

            publishHudThrottled(
                tracking = tracking,
                hasHit = smoothed != null,
                lockQuality = lockQuality,
                statusMessage = statusMsg,
                badges = badges
            )
        } catch (_: CameraNotAvailableException) {
        } catch (_: Throwable) {
        }
    }

    private fun drawVirtualFallbackFrame() {
        val scene = activeRealityScene
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 50f, aspect, 0.05f, 30f)

        val camPos = scene.cameraPos
        val forward = Vec3(
            sin(virtualYaw) * cos(virtualPitch),
            sin(virtualPitch),
            -cos(virtualYaw) * cos(virtualPitch)
        ).normalized()
        val target = camPos + forward

        Matrix.setLookAtM(
            viewMatrix, 0,
            camPos.x, camPos.y, camPos.z,
            target.x, target.y, target.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        lastCameraPos = camPos
        lastCameraForward = forward

        val drawnPhoto = realitySceneRenderer.drawScene(scene, viewProjMatrix)
        val hit = if (drawnPhoto) {
            realitySceneRenderer.raycastScene(scene, camPos, forward)
        } else {
            measurementRenderer.drawVirtualStudioRoom(viewProjMatrix, camPos)
            realitySceneRenderer.raycastScene(scene, camPos, forward)
        }
        lastSmoothedHit = hit
        lastLockQuality = if (hit != null) SurfaceLockQuality.DEPTH else SurfaceLockQuality.NONE

        sessionManager.updateAim(
            hitPoint = hit,
            cameraPos = camPos,
            cameraForward = forward,
            snapEnabled = settings.snapToPoints
        )

        measurementRenderer.drawMeasurements(
            measurements = sessionManager.measurements,
            draft = sessionManager.draft,
            viewProj = viewProjMatrix,
            cameraPos = camPos,
            aimHitPoint = hit,
            isSnapped = sessionManager.isSnappedToExisting
        )

        val badges = sessionManager.buildScreenBadges(
            viewProj = viewProjMatrix,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            unit = settings.unit
        )
        lastBadges = badges

        publishHudThrottled(
            tracking = true,
            hasHit = hit != null,
            lockQuality = lastLockQuality,
            statusMessage = null,
            badges = badges
        )
    }

    private fun syncAnchorDrift() {
        var dx = 0f
        var dy = 0f
        var dz = 0f
        var count = 0
        synchronized(arAnchors) {
            for (i in arAnchors.indices) {
                val (anchor, prevPos) = arAnchors[i]
                if (anchor.trackingState == TrackingState.TRACKING) {
                    val p = anchor.pose
                    val cur = Vec3(p.tx(), p.ty(), p.tz())
                    dx += cur.x - prevPos.x
                    dy += cur.y - prevPos.y
                    dz += cur.z - prevPos.z
                    arAnchors[i] = anchor to cur
                    count++
                }
            }
        }
        if (count > 0) {
            val avgDelta = Vec3(dx / count, dy / count, dz / count)
            if (avgDelta.length() in 0.0005f..0.25f) {
                sessionManager.applyWorldDriftCorrection(avgDelta)
            }
        }
    }

    private fun performCenterHitTest(
        frame: Frame,
        cameraPos: Vec3,
        cameraForward: Vec3
    ): Pair<Vec3, SurfaceLockQuality>? {
        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f

        val hits = frame.hitTest(cx, cy)

        // 1) Find closest valid Plane hit (inside polygon)
        var planeHit: Vec3? = null
        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Plane &&
                trackable.trackingState == TrackingState.TRACKING &&
                trackable.isPoseInPolygon(hit.hitPose)
            ) {
                val p = hit.hitPose
                planeHit = Vec3(p.tx(), p.ty(), p.tz())
                break
            }
        }

        // 2) Sample 5-point cross-kernel Depth API hits around center reticle for spatial median denoising
        val depthSamples = mutableListOf<Vec3>()
        fun collectDepthHit(sx: Float, sy: Float) {
            val sampleHits = if (sx == cx && sy == cy) hits else frame.hitTest(sx, sy)
            for (hit in sampleHits) {
                val trackable = hit.trackable
                if (trackable is DepthPoint && trackable.trackingState == TrackingState.TRACKING) {
                    val p = hit.hitPose
                    depthSamples.add(Vec3(p.tx(), p.ty(), p.tz()))
                    break
                }
            }
        }
        collectDepthHit(cx, cy)
        if (depthSamples.isNotEmpty()) {
            val offsetPx = 8f
            collectDepthHit(cx - offsetPx, cy)
            collectDepthHit(cx + offsetPx, cy)
            collectDepthHit(cx, cy - offsetPx)
            collectDepthHit(cx, cy + offsetPx)
        }
        val denoisedDepthHit = DepthHitFilter.spatialMedianPoint(depthSamples, cameraPos, cameraForward)

        // 3) Foreground-aware Plane + Depth fusion:
        // Never shoot through a foreground object (chair/pot/box) into the floor/wall behind it!
        val fused = DepthHitFilter.fusePlaneAndDepthHit(
            cameraPos = cameraPos,
            planeHit = planeHit,
            depthHit = denoisedDepthHit
        )
        if (fused != null) {
            val quality = if (fused.second) SurfaceLockQuality.PLANE else SurfaceLockQuality.DEPTH
            return fused.first to quality
        }

        // 4) Oriented Feature Point fallback
        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Point &&
                trackable.trackingState == TrackingState.TRACKING &&
                trackable.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL
            ) {
                val p = hit.hitPose
                return Vec3(p.tx(), p.ty(), p.tz()) to SurfaceLockQuality.FEATURE_POINT
            }
        }

        // 5) Instant Placement fallback (labeled approximate until full tracking locks)
        val instantHits = frame.hitTestInstantPlacement(cx, cy, 1.8f)
        for (hit in instantHits) {
            val trackable = hit.trackable
            if (trackable is InstantPlacementPoint && trackable.trackingState == TrackingState.TRACKING) {
                val p = hit.hitPose
                val quality = if (trackable.trackingMethod == InstantPlacementPoint.TrackingMethod.FULL_TRACKING) {
                    SurfaceLockQuality.PLANE
                } else {
                    SurfaceLockQuality.INSTANT_APPROX
                }
                return Vec3(p.tx(), p.ty(), p.tz()) to quality
            }
        }

        return null
    }

    private fun publishHudThrottled(
        tracking: Boolean,
        hasHit: Boolean,
        lockQuality: SurfaceLockQuality,
        statusMessage: String?,
        badges: List<ScreenBadge>
    ) {
        val now = System.currentTimeMillis()
        if (now - lastHudEmitMs < 24L) return
        lastHudEmitMs = now

        _hudState.value = ArHudState(
            isTracking = tracking,
            hasSurfaceHit = hasHit,
            lockQuality = lockQuality,
            isSnapped = sessionManager.isSnappedToExisting,
            isDepthSupported = isDepthSupported,
            isVirtualFallback = isVirtualFallbackMode,
            realityScene = activeRealityScene,
            statusMessage = statusMessage,
            activeTool = sessionManager.activeTool,
            stepHint = sessionManager.currentStepHint(),
            measurementCount = sessionManager.measurements.size,
            hasUndoableContent = sessionManager.hasAnyContent(),
            canClosePolygon = sessionManager.canClosePolygon(),
            badges = badges
        )
    }

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): Int {
        val display: Display? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            activity.display
        } else {
            (activity.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        }
        return display?.rotation ?: Surface.ROTATION_0
    }

    fun captureAnnotatedSnapshot(onCaptured: (Bitmap?) -> Unit) {
        val view = glSurfaceView
        if (view == null || view.width <= 0 || view.height <= 0) {
            onCaptured(null)
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val badgesSnapshot = lastBadges
        try {
            PixelCopy.request(
                view,
                bitmap,
                { copyResult ->
                    if (copyResult == PixelCopy.SUCCESS) {
                        drawBadgesOntoBitmap(bitmap, badgesSnapshot)
                        onCaptured(bitmap)
                    } else {
                        bitmap.recycle()
                        onCaptured(null)
                    }
                },
                mainHandler
            )
        } catch (_: Exception) {
            bitmap.recycle()
            onCaptured(null)
        }
    }

    private fun drawBadgesOntoBitmap(bitmap: Bitmap, badges: List<ScreenBadge>) {
        if (badges.isEmpty()) return
        val canvas = Canvas(bitmap)
        val density = activity.resources.displayMetrics.density

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 14f * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            setShadowLayer(4f * density, 0f, 2f * density, Color.argb(90, 0, 0, 0))
        }

        val padH = 12f * density
        val padV = 6f * density
        val stackGap = 5f * density

        for (badge in badges) {
            val lines: List<Pair<String, BadgeStyle>> = if (badge.stackedLines.isNotEmpty()) {
                badge.stackedLines
            } else if (badge.text.isNotBlank()) {
                listOf(badge.text to badge.style)
            } else {
                continue
            }

            val fm = textPaint.fontMetrics
            val lineHeight = fm.descent - fm.ascent
            val pillHeight = lineHeight + padV * 2f
            val totalHeight = lines.size * pillHeight + (lines.size - 1) * stackGap
            var curY = badge.screenY - totalHeight * 0.5f

            for ((text, style) in lines) {
                val textWidth = textPaint.measureText(text)
                val pillWidth = textWidth + padH * 2f
                val left = (badge.screenX - pillWidth * 0.5f).coerceIn(12f, bitmap.width - pillWidth - 12f)
                val top = curY.coerceIn(12f, bitmap.height - pillHeight - 12f)
                val rect = RectF(left, top, left + pillWidth, top + pillHeight)

                if (style == BadgeStyle.YELLOW_PRIMARY) {
                    pillPaint.color = Color.rgb(255, 208, 0)
                    textPaint.color = Color.rgb(31, 28, 58)
                } else {
                    pillPaint.color = Color.rgb(98, 100, 232)
                    textPaint.color = Color.WHITE
                }

                canvas.drawRoundRect(rect, pillHeight * 0.5f, pillHeight * 0.5f, pillPaint)
                val baseline = top + padV - fm.ascent
                canvas.drawText(text, left + pillWidth * 0.5f, baseline, textPaint)

                curY += pillHeight + stackGap
            }
        }
    }
}

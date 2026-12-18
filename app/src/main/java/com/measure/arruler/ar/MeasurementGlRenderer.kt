package com.measure.arruler.ar

import android.opengl.GLES30
import com.google.ar.core.Plane
import com.google.ar.core.TrackingState
import com.measure.arruler.math.GeometryEngine
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.DraftMeasurement
import com.measure.arruler.model.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders 3D AR measurements (bold yellow ribbons, dashed distance lines, endpoint orbs,
 * angle arcs, shaded polygons, wireframe cubes, ribbed cylinders, and plane tracking grids).
 */
class MeasurementGlRenderer {

    private var colorProgram = 0
    private var uViewProj = 0
    private var uColor = 0
    private var uPointSize = 0
    private var aPosition = 0

    // Reusable dynamic float buffer for geometry submission
    private var scratchArray = FloatArray(12000)
    private var scratchCount = 0
    private var vertexBuffer: FloatBuffer = allocateFloatBuffer(12000)

    private fun allocateFloatBuffer(capacityFloats: Int): FloatBuffer =
        ByteBuffer.allocateDirect(capacityFloats * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    private fun ensureCapacity(extraFloats: Int) {
        val needed = scratchCount + extraFloats
        if (needed > scratchArray.size) {
            val nextSize = max(needed, scratchArray.size * 2)
            scratchArray = scratchArray.copyOf(nextSize)
            vertexBuffer = allocateFloatBuffer(nextSize)
        }
    }

    private fun resetBatch() {
        scratchCount = 0
    }

    private fun pushVertex(v: Vec3) {
        ensureCapacity(3)
        scratchArray[scratchCount++] = v.x
        scratchArray[scratchCount++] = v.y
        scratchArray[scratchCount++] = v.z
    }

    private fun flush(mode: Int, r: Float, g: Float, b: Float, a: Float, pointSize: Float = 8f) {
        if (scratchCount == 0) return
        vertexBuffer.position(0)
        vertexBuffer.put(scratchArray, 0, scratchCount)
        vertexBuffer.position(0)

        GLES30.glUniform4f(uColor, r, g, b, a)
        GLES30.glUniform1f(uPointSize, pointSize)
        GLES30.glVertexAttribPointer(aPosition, 3, GLES30.GL_FLOAT, false, 0, vertexBuffer)
        GLES30.glEnableVertexAttribArray(aPosition)
        GLES30.glDrawArrays(mode, 0, scratchCount / 3)
        GLES30.glDisableVertexAttribArray(aPosition)
        scratchCount = 0
    }

    fun createOnGlThread() {
        val vs = GlUtils.compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = GlUtils.compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        colorProgram = GlUtils.linkProgram(vs, fs)
        uViewProj = GLES30.glGetUniformLocation(colorProgram, "u_ViewProj")
        uColor = GLES30.glGetUniformLocation(colorProgram, "u_Color")
        uPointSize = GLES30.glGetUniformLocation(colorProgram, "u_PointSize")
        aPosition = GLES30.glGetAttribLocation(colorProgram, "a_Position")
    }

    /**
     * Renders subtle tracking dots over ARCore detected planes so users see detected surfaces.
     */
    fun drawDetectedPlanes(planes: Collection<Plane>, viewProj: FloatArray) {
        GLES30.glUseProgram(colorProgram)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProj, 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        resetBatch()
        for (plane in planes) {
            if (plane.trackingState != TrackingState.TRACKING || plane.subsumedBy != null) continue
            val pose = plane.centerPose
            val extX = min(plane.extentX * 0.5f, 2.0f)
            val extZ = min(plane.extentZ * 0.5f, 2.0f)
            if (extX < 0.05f || extZ < 0.05f) continue

            val step = 0.14f
            val local = FloatArray(3)
            val world = FloatArray(3)
            var x = -extX
            while (x <= extX) {
                var z = -extZ
                while (z <= extZ) {
                    local[0] = x
                    local[1] = 0f
                    local[2] = z
                    pose.transformPoint(local, 0, world, 0)
                    pushVertex(Vec3(world[0], world[1], world[2]))
                    z += step
                }
                x += step
            }
        }
        flush(GLES30.GL_POINTS, 1.0f, 0.96f, 0.85f, 0.42f, pointSize = 7f)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * Renders an interactive 3D living-room studio scene when running in emulator fallback mode
     * (when ARCore is absent on the emulator).
     */
    fun drawVirtualStudioRoom(viewProj: FloatArray, cameraPos: Vec3) {
        GLES30.glUseProgram(colorProgram)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProj, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Floor quad at y = 0
        resetBatch()
        pushQuad(
            Vec3(-4f, 0f, -4f),
            Vec3(4f, 0f, -4f),
            Vec3(4f, 0f, 4f),
            Vec3(-4f, 0f, 4f)
        )
        flush(GLES30.GL_TRIANGLES, 0.85f, 0.81f, 0.75f, 1f)

        // Subtle floor tile grid
        resetBatch()
        for (i in -8..8) {
            val c = i * 0.5f
            pushRibbon(Vec3(c, 0.002f, -4f), Vec3(c, 0.002f, 4f), cameraPos, 0.003f)
            pushRibbon(Vec3(-4f, 0.002f, c), Vec3(4f, 0.002f, c), cameraPos, 0.003f)
        }
        flush(GLES30.GL_TRIANGLES, 0.72f, 0.68f, 0.62f, 0.55f)

        // Back accent wall (purple/lavender matching reference screenshots!) at z = -2.2
        resetBatch()
        pushQuad(
            Vec3(-4f, 0f, -2.2f),
            Vec3(4f, 0f, -2.2f),
            Vec3(4f, 3.0f, -2.2f),
            Vec3(-4f, 3.0f, -2.2f)
        )
        flush(GLES30.GL_TRIANGLES, 0.52f, 0.35f, 0.56f, 1f)

        // Left wall at x = -2.4
        resetBatch()
        pushQuad(
            Vec3(-2.4f, 0f, -2.2f),
            Vec3(-2.4f, 0f, 3.0f),
            Vec3(-2.4f, 3.0f, 3.0f),
            Vec3(-2.4f, 3.0f, -2.2f)
        )
        flush(GLES30.GL_TRIANGLES, 0.78f, 0.75f, 0.72f, 1f)

        // Right wall at x = 2.4
        resetBatch()
        pushQuad(
            Vec3(2.4f, 0f, 3.0f),
            Vec3(2.4f, 0f, -2.2f),
            Vec3(2.4f, 3.0f, -2.2f),
            Vec3(2.4f, 3.0f, 3.0f)
        )
        flush(GLES30.GL_TRIANGLES, 0.76f, 0.73f, 0.71f, 1f)

        // Framed picture on back wall (0.70m x 0.90m)
        resetBatch()
        pushQuad(
            Vec3(-0.35f, 1.15f, -2.18f),
            Vec3(0.35f, 1.15f, -2.18f),
            Vec3(0.35f, 2.05f, -2.18f),
            Vec3(-0.35f, 2.05f, -2.18f)
        )
        flush(GLES30.GL_TRIANGLES, 0.93f, 0.91f, 0.94f, 1f)

        // Side wooden cabinet (0.80m wide x 0.45m deep x 0.75m high) centered at (-0.6, 0, -1.7)
        drawSolidBox(
            min = Vec3(-1.0f, 0f, -1.95f),
            max = Vec3(-0.2f, 0.75f, -1.50f),
            r = 0.73f, g = 0.56f, b = 0.38f
        )

        // Purple planter pot (cylinder radius 0.11m, height 0.22m) on cabinet top
        drawSolidCylinder(
            center = Vec3(-0.6f, 0.75f, -1.72f),
            radius = 0.11f,
            height = 0.22f,
            r = 0.45f, g = 0.22f, b = 0.58f
        )

        // Modern purple armchair cube-base on right (0.80m x 0.75m x 0.45m)
        drawSolidBox(
            min = Vec3(0.45f, 0f, -1.65f),
            max = Vec3(1.25f, 0.45f, -0.90f),
            r = 0.47f, g = 0.20f, b = 0.58f
        )
        drawSolidBox(
            min = Vec3(0.45f, 0.45f, -1.65f),
            max = Vec3(1.25f, 0.92f, -1.48f),
            r = 0.42f, g = 0.17f, b = 0.53f
        )

        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawSolidBox(min: Vec3, max: Vec3, r: Float, g: Float, b: Float) {
        val v000 = Vec3(min.x, min.y, min.z)
        val v100 = Vec3(max.x, min.y, min.z)
        val v101 = Vec3(max.x, min.y, max.z)
        val v001 = Vec3(min.x, min.y, max.z)
        val v010 = Vec3(min.x, max.y, min.z)
        val v110 = Vec3(max.x, max.y, min.z)
        val v111 = Vec3(max.x, max.y, max.z)
        val v011 = Vec3(min.x, max.y, max.z)

        // Front
        resetBatch()
        pushQuad(v001, v101, v111, v011)
        flush(GLES30.GL_TRIANGLES, r, g, b, 1f)

        // Top (lighter)
        resetBatch()
        pushQuad(v011, v111, v110, v010)
        flush(GLES30.GL_TRIANGLES, (r * 1.12f).coerceAtMost(1f), (g * 1.12f).coerceAtMost(1f), (b * 1.12f).coerceAtMost(1f), 1f)

        // Left & Right (slightly shaded)
        resetBatch()
        pushQuad(v000, v001, v011, v010)
        pushQuad(v101, v100, v110, v111)
        flush(GLES30.GL_TRIANGLES, r * 0.85f, g * 0.85f, b * 0.85f, 1f)
    }

    private fun drawSolidCylinder(center: Vec3, radius: Float, height: Float, r: Float, g: Float, b: Float) {
        val bottom = GeometryEngine.buildHorizontalCircle(center, radius, 24)
        val top = GeometryEngine.buildHorizontalCircle(center + Vec3(0f, height, 0f), radius, 24)
        resetBatch()
        for (i in bottom.indices) {
            val next = (i + 1) % bottom.size
            pushQuad(bottom[i], bottom[next], top[next], top[i])
        }
        flush(GLES30.GL_TRIANGLES, r, g, b, 1f)

        resetBatch()
        val topCenter = center + Vec3(0f, height, 0f)
        for (i in top.indices) {
            val next = (i + 1) % top.size
            pushVertex(topCenter)
            pushVertex(top[i])
            pushVertex(top[next])
        }
        flush(GLES30.GL_TRIANGLES, r * 0.65f, g * 0.65f, b * 0.65f, 1f)
    }

    /**
     * Renders all finalized measurements + active live draft measurement in crisp AR style.
     */
    fun drawMeasurements(
        measurements: List<ArMeasurement>,
        draft: DraftMeasurement,
        viewProj: FloatArray,
        cameraPos: Vec3,
        aimHitPoint: Vec3?,
        isSnapped: Boolean
    ) {
        GLES30.glUseProgram(colorProgram)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProj, 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        // Render AR ruler graphics cleanly on top of camera feed without depth fighting
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        // 1) Translucent fills first (polygons, cube faces, cylinder tint)
        resetBatch()
        for (m in measurements) {
            when (m) {
                is ArMeasurement.Polygon -> pushPolygonFill(m.vertices)
                is ArMeasurement.Cube -> pushCubeFill(m.baseCorners(), m.topCorners())
                else -> {}
            }
        }
        if (draft is DraftMeasurement.Polygon && draft.vertices.size >= 3) {
            val verts = draft.previewPoint?.let { draft.vertices + it } ?: draft.vertices
            pushPolygonFill(verts)
        }
        flush(GLES30.GL_TRIANGLES, 1.0f, 0.82f, 0.0f, 0.16f)

        // 2) Dashed white lines for Distance measurements (completed & live)
        resetBatch()
        for (m in measurements) {
            if (m is ArMeasurement.Distance) {
                val startNear = offsetTowardsTarget(m.cameraPos, m.target, 0.25f)
                pushDashedRibbon(startNear, m.target, cameraPos)
            }
        }
        if (draft is DraftMeasurement.Distance && draft.previewTarget != null) {
            val camBottom = draft.cameraPos + Vec3(0f, -0.18f, 0f)
            val startNear = offsetTowardsTarget(camBottom, draft.previewTarget, 0.22f)
            pushDashedRibbon(startNear, draft.previewTarget, cameraPos)
        }
        flush(GLES30.GL_TRIANGLES, 1.0f, 1.0f, 1.0f, 0.95f)

        // 3) Golden yellow lines & wireframes for all completed measurements
        resetBatch()
        for (m in measurements) {
            when (m) {
                is ArMeasurement.Line -> {
                    pushScaledRibbon(m.start, m.end, cameraPos, thicknessScale = 1.0f)
                }
                is ArMeasurement.Height -> {
                    pushScaledRibbon(m.base, m.top, cameraPos, thicknessScale = 1.05f)
                }
                is ArMeasurement.Distance -> {
                    // Target dot rendered in step 5
                }
                is ArMeasurement.Angle -> {
                    pushScaledRibbon(m.pointA, m.vertex, cameraPos, thicknessScale = 1.0f)
                    pushScaledRibbon(m.vertex, m.pointC, cameraPos, thicknessScale = 1.0f)
                    val arc = GeometryEngine.buildAngleArc(m.pointA, m.vertex, m.pointC, 20)
                    pushPolyline(arc, cameraPos, thicknessScale = 0.8f)
                }
                is ArMeasurement.Polygon -> {
                    for (i in m.vertices.indices) {
                        val a = m.vertices[i]
                        val b = m.vertices[(i + 1) % m.vertices.size]
                        pushScaledRibbon(a, b, cameraPos, thicknessScale = 1.0f)
                    }
                }
                is ArMeasurement.Cube -> {
                    pushCubeWireframe(m.baseCorners(), m.topCorners(), cameraPos)
                }
                is ArMeasurement.Cylinder -> {
                    pushCylinderWireframe(m.center, m.radius, m.height, cameraPos)
                }
            }
        }
        flush(GLES30.GL_TRIANGLES, 1.0f, 0.82f, 0.0f, 1.0f)

        // 4) Live draft preview lines (slightly brighter warm yellow)
        resetBatch()
        when (draft) {
            is DraftMeasurement.Idle, is DraftMeasurement.Distance -> {}

            is DraftMeasurement.Line -> {
                draft.previewEnd?.let { end ->
                    pushScaledRibbon(draft.start, end, cameraPos, thicknessScale = 0.95f)
                }
            }

            is DraftMeasurement.Height -> {
                draft.previewTop?.let { top ->
                    pushScaledRibbon(draft.base, top, cameraPos, thicknessScale = 1.0f)
                }
            }

            is DraftMeasurement.Angle -> {
                val v = draft.vertex
                val p = draft.previewPoint
                if (v == null) {
                    if (p != null) {
                        pushScaledRibbon(draft.pointA, p, cameraPos, thicknessScale = 0.95f)
                    }
                } else {
                    pushScaledRibbon(draft.pointA, v, cameraPos, thicknessScale = 1.0f)
                    if (p != null) {
                        pushScaledRibbon(v, p, cameraPos, thicknessScale = 0.95f)
                        val arc = GeometryEngine.buildAngleArc(draft.pointA, v, p, 20)
                        pushPolyline(arc, cameraPos, thicknessScale = 0.8f)
                    }
                }
            }

            is DraftMeasurement.Polygon -> {
                for (i in 0 until draft.vertices.size - 1) {
                    pushScaledRibbon(draft.vertices[i], draft.vertices[i + 1], cameraPos, 1.0f)
                }
                draft.previewPoint?.let { p ->
                    if (draft.vertices.isNotEmpty()) {
                        pushScaledRibbon(draft.vertices.last(), p, cameraPos, 0.9f)
                    }
                }
            }

            is DraftMeasurement.Cube -> {
                val w = draft.widthVec ?: draft.previewWidthVec
                val dp = draft.depthVec ?: draft.previewDepthVec
                val h = draft.previewHeight
                when {
                    w != null && dp != null && h != null && abs(h) > 0.005f -> {
                        val tmp = ArMeasurement.Cube(
                            origin = draft.origin,
                            widthVec = w,
                            depthVec = dp,
                            height = h
                        )
                        pushCubeWireframe(tmp.baseCorners(), tmp.topCorners(), cameraPos)
                    }
                    w != null && dp != null -> {
                        val c0 = draft.origin
                        val c1 = draft.origin + w
                        val c2 = draft.origin + w + dp
                        val c3 = draft.origin + dp
                        pushScaledRibbon(c0, c1, cameraPos, 1.0f)
                        pushScaledRibbon(c1, c2, cameraPos, 0.95f)
                        pushScaledRibbon(c2, c3, cameraPos, 0.95f)
                        pushScaledRibbon(c3, c0, cameraPos, 0.95f)
                    }
                    w != null -> {
                        pushScaledRibbon(draft.origin, draft.origin + w, cameraPos, 0.95f)
                    }
                }
            }

            is DraftMeasurement.Cylinder -> {
                val r = draft.radius ?: draft.previewRadius
                val h = draft.previewHeight
                if (r != null && r > 0.005f) {
                    if (h != null && abs(h) > 0.005f) {
                        pushCylinderWireframe(draft.center, r, h, cameraPos)
                    } else {
                        val ring = GeometryEngine.buildHorizontalCircle(draft.center, r, 36)
                        pushClosedLoop(ring, cameraPos, 0.95f)
                        if (ring.isNotEmpty()) {
                            pushScaledRibbon(draft.center, ring.first(), cameraPos, 0.8f)
                        }
                    }
                }
            }
        }
        flush(GLES30.GL_TRIANGLES, 1.0f, 0.86f, 0.15f, 0.95f)

        // 5) Endpoint anchor dots (billboarded circles in golden yellow with white glow rim)
        val dotPositions = collectAllEndpoints(measurements, draft)
        if (dotPositions.isNotEmpty()) {
            // Subtle white halo behind dots
            resetBatch()
            for (pt in dotPositions) {
                pushBillboardDisc(pt, cameraPos, radiusScale = 2.6f)
            }
            flush(GLES30.GL_TRIANGLES, 1.0f, 1.0f, 1.0f, 0.85f)

            // Crisp golden yellow endpoint dots
            resetBatch()
            for (pt in dotPositions) {
                pushBillboardDisc(pt, cameraPos, radiusScale = 2.0f)
            }
            flush(GLES30.GL_TRIANGLES, 1.0f, 0.82f, 0.0f, 1.0f)
        }

        // 6) 3D Surface aim ring at hit point (snaps golden when locked to an existing point!)
        if (aimHitPoint != null) {
            val dist = cameraPos.distanceTo(aimHitPoint).coerceIn(0.3f, 8f)
            val ringRadius = (dist * 0.014f).coerceIn(0.012f, 0.045f)
            val ring = GeometryEngine.buildHorizontalCircle(aimHitPoint, ringRadius, 28)
            resetBatch()
            pushClosedLoop(ring, cameraPos, thicknessScale = 0.65f)
            if (isSnapped) {
                flush(GLES30.GL_TRIANGLES, 1.0f, 0.82f, 0.0f, 0.95f)
            } else {
                flush(GLES30.GL_TRIANGLES, 1.0f, 1.0f, 1.0f, 0.65f)
            }
        }

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun collectAllEndpoints(
        measurements: List<ArMeasurement>,
        draft: DraftMeasurement
    ): List<Vec3> {
        val pts = mutableListOf<Vec3>()
        for (m in measurements) {
            when (m) {
                is ArMeasurement.Line -> {
                    pts.add(m.start); pts.add(m.end)
                }
                is ArMeasurement.Height -> {
                    pts.add(m.base); pts.add(m.top)
                }
                is ArMeasurement.Distance -> pts.add(m.target)
                is ArMeasurement.Angle -> {
                    pts.add(m.pointA); pts.add(m.vertex); pts.add(m.pointC)
                }
                is ArMeasurement.Polygon -> pts.addAll(m.vertices)
                is ArMeasurement.Cube -> {
                    pts.addAll(m.baseCorners())
                    pts.addAll(m.topCorners())
                }
                is ArMeasurement.Cylinder -> pts.add(m.center)
            }
        }
        when (draft) {
            is DraftMeasurement.Line -> {
                pts.add(draft.start)
                draft.previewEnd?.let { pts.add(it) }
            }
            is DraftMeasurement.Height -> {
                pts.add(draft.base)
                draft.previewTop?.let { pts.add(it) }
            }
            is DraftMeasurement.Distance -> {
                draft.previewTarget?.let { pts.add(it) }
            }
            is DraftMeasurement.Angle -> {
                pts.add(draft.pointA)
                draft.vertex?.let { pts.add(it) }
                draft.previewPoint?.let { pts.add(it) }
            }
            is DraftMeasurement.Polygon -> {
                pts.addAll(draft.vertices)
                draft.previewPoint?.let { pts.add(it) }
            }
            is DraftMeasurement.Cube -> pts.add(draft.origin)
            is DraftMeasurement.Cylinder -> pts.add(draft.center)
            DraftMeasurement.Idle -> {}
        }
        return pts
    }

    private fun pushPolygonFill(vertices: List<Vec3>) {
        if (vertices.size < 3) return
        val triangles = GeometryEngine.triangulatePolygon3D(vertices)
        for ((a, b, c) in triangles) {
            pushVertex(a)
            pushVertex(b)
            pushVertex(c)
        }
    }

    private fun pushCubeFill(base: List<Vec3>, top: List<Vec3>) {
        if (base.size < 4 || top.size < 4) return
        pushQuad(base[0], base[1], base[2], base[3])
        pushQuad(top[0], top[1], top[2], top[3])
        for (i in 0 until 4) {
            val next = (i + 1) % 4
            pushQuad(base[i], base[next], top[next], top[i])
        }
    }

    private fun pushCubeWireframe(base: List<Vec3>, top: List<Vec3>, cameraPos: Vec3) {
        if (base.size < 4 || top.size < 4) return
        for (i in 0 until 4) {
            val next = (i + 1) % 4
            pushScaledRibbon(base[i], base[next], cameraPos, 0.95f)
            pushScaledRibbon(top[i], top[next], cameraPos, 0.95f)
            pushScaledRibbon(base[i], top[i], cameraPos, 0.95f)
        }
    }

    private fun pushCylinderWireframe(center: Vec3, radius: Float, height: Float, cameraPos: Vec3) {
        val bottomRing = GeometryEngine.buildHorizontalCircle(center, radius, 40)
        val topCenter = center + Vec3(0f, height, 0f)
        val topRing = GeometryEngine.buildHorizontalCircle(topCenter, radius, 40)
        pushClosedLoop(bottomRing, cameraPos, 1.0f)
        pushClosedLoop(topRing, cameraPos, 1.0f)

        // 12 vertical golden ribs matching screenshot 16239.png!
        val ribCount = 12
        for (i in 0 until ribCount) {
            val angle = (2.0 * PI * i / ribCount).toFloat()
            val dx = radius * cos(angle)
            val dz = radius * sin(angle)
            val bPt = Vec3(center.x + dx, center.y, center.z + dz)
            val tPt = Vec3(center.x + dx, center.y + height, center.z + dz)
            pushScaledRibbon(bPt, tPt, cameraPos, 0.85f)
        }
    }

    private fun pushClosedLoop(points: List<Vec3>, cameraPos: Vec3, thicknessScale: Float) {
        if (points.size < 2) return
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            pushScaledRibbon(a, b, cameraPos, thicknessScale)
        }
    }

    private fun pushPolyline(points: List<Vec3>, cameraPos: Vec3, thicknessScale: Float) {
        if (points.size < 2) return
        for (i in 0 until points.size - 1) {
            pushScaledRibbon(points[i], points[i + 1], cameraPos, thicknessScale)
        }
    }

    private fun pushDashedRibbon(start: Vec3, end: Vec3, cameraPos: Vec3) {
        val totalLen = start.distanceTo(end)
        if (totalLen < 0.02f) return
        val dir = (end - start) / totalLen
        val dashLen = (totalLen / 22f).coerceIn(0.03f, 0.14f)
        val gapLen = dashLen * 0.75f
        var dist = 0f
        while (dist < totalLen) {
            val segEnd = min(dist + dashLen, totalLen)
            val p1 = start + dir * dist
            val p2 = start + dir * segEnd
            pushScaledRibbon(p1, p2, cameraPos, thicknessScale = 1.15f)
            dist += dashLen + gapLen
        }
    }

    private fun offsetTowardsTarget(origin: Vec3, target: Vec3, offsetMeters: Float): Vec3 {
        val d = origin.distanceTo(target)
        if (d <= offsetMeters + 0.05f) return origin
        val dir = (target - origin) / d
        return origin + dir * offsetMeters
    }

    /**
     * Distance-adaptive camera-facing ribbon so lines maintain consistent crisp visual thickness
     * regardless of whether the object is 30cm away or 5m away.
     */
    private fun pushScaledRibbon(a: Vec3, b: Vec3, cameraPos: Vec3, thicknessScale: Float) {
        val mid = a.midpoint(b)
        val dist = cameraPos.distanceTo(mid).coerceIn(0.25f, 10f)
        val halfWidth = (dist * 0.0042f * thicknessScale).coerceIn(0.0022f, 0.028f)
        pushRibbon(a, b, cameraPos, halfWidth)
    }

    private fun pushRibbon(a: Vec3, b: Vec3, cameraPos: Vec3, halfWidth: Float) {
        val seg = b - a
        if (seg.lengthSquared() < 1e-8f) return
        val toCam = (cameraPos - a.midpoint(b)).normalized()
        var side = seg.cross(toCam).normalized()
        if (side.lengthSquared() < 1e-6f) {
            side = seg.cross(Vec3.UP).normalized()
        }
        val offset = side * halfWidth
        val p0 = a - offset
        val p1 = a + offset
        val p2 = b + offset
        val p3 = b - offset
        pushQuad(p0, p1, p2, p3)
    }

    private fun pushBillboardDisc(center: Vec3, cameraPos: Vec3, radiusScale: Float) {
        val dist = cameraPos.distanceTo(center).coerceIn(0.25f, 10f)
        val radius = (dist * 0.0042f * radiusScale).coerceIn(0.005f, 0.045f)

        val forward = (cameraPos - center).normalized()
        val refUp = if (abs(forward.y) > 0.95f) Vec3(1f, 0f, 0f) else Vec3.UP
        val right = refUp.cross(forward).normalized()
        val up = forward.cross(right).normalized()

        val segs = 14
        var prevX = cos(0.0).toFloat() * radius
        var prevY = sin(0.0).toFloat() * radius
        for (i in 1..segs) {
            val angle = (2.0 * PI * i / segs).toFloat()
            val curX = cos(angle) * radius
            val curY = sin(angle) * radius
            pushVertex(center)
            pushVertex(center + right * prevX + up * prevY)
            pushVertex(center + right * curX + up * curY)
            prevX = curX
            prevY = curY
        }
    }

    private fun pushQuad(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3) {
        pushVertex(p0)
        pushVertex(p1)
        pushVertex(p2)
        pushVertex(p0)
        pushVertex(p2)
        pushVertex(p3)
    }

    companion object {
        private const val VERTEX_SHADER = """
            #version 300 es
            uniform mat4 u_ViewProj;
            uniform float u_PointSize;
            in vec3 a_Position;
            void main() {
                gl_Position = u_ViewProj * vec4(a_Position, 1.0);
                gl_PointSize = u_PointSize;
            }
        """

        private const val FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;
            uniform vec4 u_Color;
            out vec4 fragColor;
            void main() {
                fragColor = u_Color;
            }
        """
    }
}

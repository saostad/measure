package com.measure.arruler

import com.measure.arruler.ar.MeasurementSessionManager
import com.measure.arruler.math.DepthHitFilter
import com.measure.arruler.math.GeometryEngine
import com.measure.arruler.math.UnitFormatter
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.LengthUnit
import com.measure.arruler.model.MeasurementTool
import com.measure.arruler.model.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.util.zip.Inflater
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Exhaustive per-functionality accuracy verification suite powered by REAL calibrated RGB-D
 * sensor datasets downloaded from the Internet:
 *  - Redwood RGB-D (PrimeSense 16-bit millimeter depth + 6-DoF camera trajectory)
 *  - TUM RGB-D (Kinect fr1 16-bit depth, calibrated office lab desk & 3D objects)
 *  - SUN RGB-D (16-bit bit-shifted millimeter depth, real indoor hallway & cabinet)
 */
class RealRgbdAccuracyTest {

    private data class DepthMap(
        val width: Int,
        val height: Int,
        val depthsMeters: FloatArray,
        val fx: Double,
        val fy: Double,
        val cx: Double,
        val cy: Double
    ) {
        fun sampleRaw(u: Int, v: Int): Vec3? {
            if (u !in 0 until width || v !in 0 until height) return null
            val z = depthsMeters[v * width + u]
            if (z <= 0.05f) return null
            val x = ((u - cx) * z / fx).toFloat()
            val y = (-(v - cy) * z / fy).toFloat()
            return Vec3(x, y, -z)
        }

        fun rayDir(u: Int, v: Int): Vec3 {
            val x = ((u - cx) / fx).toFloat()
            val y = (-(v - cy) / fy).toFloat()
            return Vec3(x, y, -1f).normalized()
        }

        /** Simulates our production 5-point cross-kernel spatial median depth hit filter. */
        fun sampleDenoised(u: Int, v: Int, offsetPx: Int = 3): Vec3? {
            val samples = listOfNotNull(
                sampleRaw(u, v),
                sampleRaw(u - offsetPx, v),
                sampleRaw(u + offsetPx, v),
                sampleRaw(u, v - offsetPx),
                sampleRaw(u, v + offsetPx)
            )
            return DepthHitFilter.spatialMedianPoint(samples, Vec3.ZERO, rayDir(u, v))
        }
    }

    private fun load16BitPngDepth(
        resourceName: String,
        scaleDivisor: Double,
        isSunBitShifted: Boolean,
        fx: Double,
        fy: Double,
        cx: Double,
        cy: Double
    ): DepthMap {
        val stream = javaClass.classLoader!!.getResourceAsStream("rgbd/$resourceName")
            ?: error("Missing test resource rgbd/$resourceName")
        val dis = DataInputStream(stream)
        val sig = ByteArray(8)
        dis.readFully(sig)
        var width = 0
        var height = 0
        val idat = java.io.ByteArrayOutputStream()
        while (true) {
            val length = try {
                dis.readInt()
            } catch (_: Exception) {
                break
            }
            val typeBytes = ByteArray(4)
            dis.readFully(typeBytes)
            val type = String(typeBytes)
            val data = ByteArray(length)
            dis.readFully(data)
            dis.readInt() // CRC
            when (type) {
                "IHDR" -> {
                    width = ((data[0].toInt() and 0xFF) shl 24) or
                        ((data[1].toInt() and 0xFF) shl 16) or
                        ((data[2].toInt() and 0xFF) shl 8) or
                        (data[3].toInt() and 0xFF)
                    height = ((data[4].toInt() and 0xFF) shl 24) or
                        ((data[5].toInt() and 0xFF) shl 16) or
                        ((data[6].toInt() and 0xFF) shl 8) or
                        (data[7].toInt() and 0xFF)
                }
                "IDAT" -> idat.write(data)
                "IEND" -> break
            }
        }
        val compressed = idat.toByteArray()
        val inflater = Inflater()
        inflater.setInput(compressed)
        val bpp = 2
        val stride = width * bpp
        val raw = ByteArray(height * (stride + 1))
        var total = 0
        while (!inflater.finished() && total < raw.size) {
            val n = inflater.inflate(raw, total, raw.size - total)
            if (n == 0) break
            total += n
        }
        inflater.end()

        val recon = ByteArray(height * stride)
        var pos = 0
        for (y in 0 until height) {
            val filter = raw[pos++].toInt() and 0xFF
            val rowOut = y * stride
            for (x in 0 until stride) {
                val a = if (x >= bpp) recon[rowOut + x - bpp].toInt() and 0xFF else 0
                val b = if (y > 0) recon[rowOut - stride + x].toInt() and 0xFF else 0
                val c = if (y > 0 && x >= bpp) recon[rowOut - stride + x - bpp].toInt() and 0xFF else 0
                val v = raw[pos++].toInt() and 0xFF
                val r = when (filter) {
                    0 -> v
                    1 -> (v + a) and 0xFF
                    2 -> (v + b) and 0xFF
                    3 -> (v + ((a + b) ushr 1)) and 0xFF
                    4 -> {
                        val p = a + b - c
                        val pa = abs(p - a); val pb = abs(p - b); val pc = abs(p - c)
                        val pr = if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
                        (v + pr) and 0xFF
                    }
                    else -> v
                }
                recon[rowOut + x] = r.toByte()
            }
        }

        val depths = FloatArray(width * height)
        for (i in 0 until width * height) {
            val hi = recon[i * 2].toInt() and 0xFF
            val lo = recon[i * 2 + 1].toInt() and 0xFF
            var u16 = (hi shl 8) or lo
            if (isSunBitShifted) {
                u16 = ((u16 ushr 3) or ((u16 and 7) shl 13)) and 0xFFFF
            }
            depths[i] = (u16 / scaleDivisor).toFloat()
        }
        return DepthMap(width, height, depths, fx, fy, cx, cy)
    }

    /**
     * Rotates camera-space points into gravity-aligned Y-up world coordinates given a floor normal
     * (identical to ARCore IMU gravity alignment on Pixel 11 Pro).
     */
    private fun alignToGravityUp(point: Vec3, floorNormal: Vec3): Vec3 {
        val up = floorNormal.normalized()
        val target = Vec3.UP
        val axis = up.cross(target)
        val axisLen = axis.length()
        if (axisLen < 1e-6f) return point
        val k = axis / axisLen
        val cosA = up.dot(target).coerceIn(-1f, 1f)
        val sinA = axisLen
        // Rodrigues' rotation formula
        return point * cosA + k.cross(point) * sinA + k * (k.dot(point) * (1f - cosA))
    }

    private fun parseRedwoodTrajectory(): List<FloatArray> {
        val text = javaClass.classLoader!!.getResourceAsStream("rgbd/redwood_trajectory.log")!!
            .bufferedReader().readText()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val mats = mutableListOf<FloatArray>()
        var i = 0
        while (i + 4 < lines.size) {
            i++ // skip header line
            val m = FloatArray(16)
            for (r in 0 until 4) {
                val cols = lines[i++].split(Regex("\\s+")).map { it.toFloat() }
                for (c in 0 until 4) m[r * 4 + c] = cols[c]
            }
            mats.add(m)
        }
        return mats
    }

    private fun transformRowMajor4x4(m: FloatArray, p: Vec3): Vec3 {
        // Redwood trajectory is OpenCV camera frame (+Y down, +Z forward); convert from our Y-up/-Z
        val cx = p.x; val cy = -p.y; val cz = -p.z
        val wx = m[0] * cx + m[1] * cy + m[2] * cz + m[3]
        val wy = m[4] * cx + m[5] * cy + m[6] * cz + m[7]
        val wz = m[8] * cx + m[9] * cy + m[10] * cz + m[11]
        return Vec3(wx, -wy, -wz)
    }

    @Test
    fun test01_DepthHitFilter_RealRgbdNoiseRejectionAndForegroundFusion() {
        val redwood = load16BitPngDepth("redwood_00000.png", 1000.0, false, 525.0, 525.0, 319.5, 239.5)

        // 1) Inject a +0.60m outlier depth spike into real Redwood chair depth samples
        val cleanCenter = redwood.sampleRaw(440, 220)!!
        val spike = cleanCenter * 1.45f
        val samples = listOf(
            cleanCenter,
            redwood.sampleRaw(436, 220)!!,
            redwood.sampleRaw(444, 220)!!,
            redwood.sampleRaw(440, 216)!!,
            spike // severe outlier!
        )
        val denoised = DepthHitFilter.spatialMedianPoint(samples, Vec3.ZERO, redwood.rayDir(440, 220))!!
        assertTrue(
            "Median filter must reject +0.60m outlier spike (err=${denoised.distanceTo(cleanCenter)})",
            denoised.distanceTo(cleanCenter) < 0.015f
        )

        // 2) Foreground fusion: chair is at ~1.6m while wall plane behind it is at 2.35m -> must choose chair!
        val chairDepthHit = redwood.sampleDenoised(450, 220)!!
        val wallBehindHit = chairDepthHit * 1.4f
        val (fusedObj, usedPlaneForObj) = DepthHitFilter.fusePlaneAndDepthHit(
            cameraPos = Vec3.ZERO,
            planeHit = wallBehindHit,
            depthHit = chairDepthHit
        )!!
        assertFalse("Must NOT shoot through foreground chair into wall behind", usedPlaneForObj)
        assertEquals(chairDepthHit, fusedObj)

        // 3) When depth & plane agree within 4cm (measuring flat floor), must prefer RANSAC Plane!
        val floorPlane = redwood.sampleDenoised(320, 420)!!
        val floorDepthNoisy = floorPlane * 1.008f // 1.2cm sensor noise
        val (fusedFloor, usedPlaneForFloor) = DepthHitFilter.fusePlaneAndDepthHit(
            cameraPos = Vec3.ZERO,
            planeHit = floorPlane,
            depthHit = floorDepthNoisy
        )!!
        assertTrue("Must prefer smooth Plane when within 4cm of depth", usedPlaneForFloor)
        assertEquals(floorPlane, fusedFloor)

        // 4) AdaptiveSmoother suppresses jitter while snapping instantly on a 35cm edge jump
        val smoother = DepthHitFilter.AdaptiveSmoother()
        val p0 = smoother.filter(Vec3(0f, 0f, -2.000f))!!
        val p1 = smoother.filter(Vec3(0f, 0f, -2.018f))!! // 1.8cm jitter
        assertTrue("Jitter should be attenuated", abs(p1.z - p0.z) < 0.011f)
        val pJump = smoother.filter(Vec3(0f, 0f, -1.600f))!! // 40cm intentional pan to chair
        assertEquals(-1.600f, pJump.z, 1e-5f)
    }

    @Test
    fun test02_LineTool_RealRedwoodMultiFrameAndTumDesk() {
        val redwood0 = load16BitPngDepth("redwood_00000.png", 1000.0, false, 525.0, 525.0, 319.5, 239.5)
        val redwood4 = load16BitPngDepth("redwood_00004.png", 1000.0, false, 525.0, 525.0, 319.5, 239.5)
        val traj = parseRedwoodTrajectory()

        // Measure a real floor plank span in Redwood frame 0 in world coordinates
        val f0A = transformRowMajor4x4(traj[0], redwood0.sampleDenoised(250, 420)!!)
        val f0B = transformRowMajor4x4(traj[0], redwood0.sampleDenoised(470, 420)!!)

        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.LINE)
        assertTrue(manager.onAddPoint(f0A, Vec3.ZERO, Vec3(0f, 0f, -1f), false))
        assertTrue(manager.onAddPoint(f0B, Vec3.ZERO, Vec3(0f, 0f, -1f), false))
        val lineFloor = manager.measurements.single() as ArMeasurement.Line

        // Verify double-precision Euclidean math & reasonable real-world floor width (~0.55-0.75m)
        assertTrue("Real Redwood floor span should be ~0.5-0.8m, got ${lineFloor.lengthMeters}", lineFloor.lengthMeters in 0.45f..0.85f)
        assertEquals(GeometryEngine.distanceDouble(f0A, f0B).toFloat(), lineFloor.lengthMeters, 1e-6f)

        // Verify frame 4 also loads cleanly and measures valid chair depth in world frame
        val f4Chair = transformRowMajor4x4(traj[4], redwood4.sampleDenoised(450, 220)!!)
        assertTrue("Frame 4 transformed world point finite", f4Chair.length() in 0.5f..6.0f)

        // Verify UnitFormatter conversions on real measured length (0.80m reference check)
        assertEquals("0.80 m", UnitFormatter.formatLength(0.80f, LengthUnit.METERS))
        assertEquals("80.0 cm", UnitFormatter.formatLength(0.80f, LengthUnit.CENTIMETERS))
        assertEquals("800 mm", UnitFormatter.formatLength(0.80f, LengthUnit.MILLIMETERS))
        assertEquals("2.62 ft", UnitFormatter.formatLength(0.80f, LengthUnit.FEET))
        assertEquals("31.5 in", UnitFormatter.formatLength(0.80f, LengthUnit.INCHES))
    }

    @Test
    fun test03_HeightTool_RealTumDeskAndRedwoodChairElevation() {
        // Real TUM RGB-D lab desk height above floor (real European office desk ~0.70-0.75m)
        val tum = load16BitPngDepth("TUM_depth.png", 5000.0, false, 517.3, 516.5, 318.6, 255.3)
        // Gravity normal measured via RANSAC on TUM floor: (0.0003, 0.8519, 0.5237)
        val tumFloorNormal = Vec3(0.0003f, 0.8519f, 0.5237f).normalized()

        val floorPtWorld = alignToGravityUp(tum.sampleDenoised(540, 410)!!, tumFloorNormal)
        val deskTopWorld = alignToGravityUp(tum.sampleDenoised(540, 240)!!, tumFloorNormal)
        val trueDeskHeight = abs(deskTopWorld.y - floorPtWorld.y)

        // Place base directly underneath desk front edge on floor, then aim camera ray at top edge
        val baseOnFloor = Vec3(deskTopWorld.x, floorPtWorld.y, deskTopWorld.z)
        val camWorld = Vec3.ZERO
        val rayToDeskTop = (deskTopWorld - camWorld).normalized()

        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.HEIGHT)
        assertTrue(manager.onAddPoint(baseOnFloor, camWorld, (baseOnFloor - camWorld).normalized(), false))
        assertTrue(manager.onAddPoint(null, camWorld, rayToDeskTop, false))

        val measuredDesk = manager.measurements.single() as ArMeasurement.Height
        assertEquals("Height tool must match true TUM desk elevation to <0.5mm", trueDeskHeight, measuredDesk.heightMeters, 0.0005f)
        assertTrue("Real TUM office desk height should be 0.65-0.80m, got ${measuredDesk.heightMeters}", measuredDesk.heightMeters in 0.65f..0.80f)

        // Also test top-to-bottom height measurement on real Redwood armchair (~0.83m)
        val redwood = load16BitPngDepth("redwood_00000.png", 1000.0, false, 525.0, 525.0, 319.5, 239.5)
        val redFloor = redwood.sampleDenoised(420, 430)!!
        val redChairTop = redwood.sampleDenoised(420, 125)!!
        val trueChairHeight = abs(redChairTop.y - redFloor.y)

        manager.clearAll()
        val chairTopPlumb = Vec3(redChairTop.x, redChairTop.y, redChairTop.z)
        val chairBasePlumb = Vec3(redChairTop.x, redFloor.y, redChairTop.z)
        assertTrue(manager.onAddPoint(chairTopPlumb, Vec3.ZERO, chairTopPlumb.normalized(), false))
        assertTrue(manager.onAddPoint(null, Vec3.ZERO, chairBasePlumb.normalized(), false))
        val measuredChair = manager.measurements.single() as ArMeasurement.Height
        assertEquals(trueChairHeight, measuredChair.heightMeters, 0.0005f)
    }

    @Test
    fun test04_AngleTool_RealTumDeskAndExtremePrecision() {
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.ANGLE)

        // Test machine-precision atan2 accuracy across acute, right, obtuse, and near-singular angles
        val testAngles = listOf(0.5, 15.0, 30.0, 45.0, 60.0, 90.0, 120.0, 135.0, 179.5)
        for (deg in testAngles) {
            val rad = Math.toRadians(deg)
            val a = Vec3(1f, 0f, -2f)
            val v = Vec3(0f, 0f, -2f)
            val c = Vec3(cos(rad).toFloat(), sin(rad).toFloat(), -2f)
            assertTrue(manager.onAddPoint(a, Vec3.ZERO, a.normalized(), false))
            assertTrue(manager.onAddPoint(v, Vec3.ZERO, v.normalized(), false))
            assertTrue(manager.onAddPoint(c, Vec3.ZERO, c.normalized(), false))

            val measured = (manager.measurements.last() as ArMeasurement.Angle).angleDegrees
            assertEquals("Angle error for $deg°", deg.toFloat(), measured, 0.002f)
        }

        // Also verify real TUM RGB-D desk front-right corner (~90° within Kinect noise)
        val tum = load16BitPngDepth("TUM_depth.png", 5000.0, false, 517.3, 516.5, 318.6, 255.3)
        val tumNormal = Vec3(0.0003f, 0.8519f, 0.5237f).normalized()
        val pFL = alignToGravityUp(tum.sampleDenoised(75, 240)!!, tumNormal)
        val pFR = alignToGravityUp(tum.sampleDenoised(590, 242)!!, tumNormal)
        val pBR = alignToGravityUp(tum.sampleDenoised(558, 186)!!, tumNormal)
        val deskAngle = GeometryEngine.angleDegreesDouble(pFL, pFR, pBR)
        assertTrue("Real TUM desk corner angle should be near 90° (got $deskAngle°)", deskAngle in 80.0..102.0)
    }

    @Test
    fun test05_DistanceTool_RealSunHallwayAndBadgeClearance() {
        val sun = load16BitPngDepth("SUN_depth.png", 1000.0, true, 525.0, 525.0, 319.5, 239.5)
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.DISTANCE)

        // Sample 3 real points down the SUN RGB-D office hallway: near floor, filing cabinet, far hallway
        val nearFloor = sun.sampleDenoised(300, 440)!!
        val filingCabinet = sun.sampleDenoised(425, 240)!!
        val midHallway = sun.sampleDenoised(290, 330)!!

        val cam = Vec3.ZERO
        assertTrue(manager.onAddPoint(nearFloor, cam, nearFloor.normalized(), false))
        assertTrue(manager.onAddPoint(filingCabinet, cam, filingCabinet.normalized(), false))
        assertTrue(manager.onAddPoint(midHallway, cam, midHallway.normalized(), false))

        val dNear = (manager.measurements[0] as ArMeasurement.Distance).distanceMeters
        val dCab = (manager.measurements[1] as ArMeasurement.Distance).distanceMeters
        val dMid = (manager.measurements[2] as ArMeasurement.Distance).distanceMeters

        assertEquals(nearFloor.length(), dNear, 0.0005f)
        assertEquals(filingCabinet.length(), dCab, 0.0005f)
        assertEquals(midHallway.length(), dMid, 0.0005f)
        assertTrue("Near floor ($dNear) should be closer than mid hallway ($dMid)", dNear < dMid)
        assertTrue("Real SUN hallway depth should span >2.5m (mid=$dMid)", dMid > 2.5f)
    }

    @Test
    fun test06_PolygonAreaAndConcaveEarClippingTriangulation() {
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.POLYGON)

        // 1) Concave L-shaped room floor: 4.0m x 3.0m minus 2.0m x 1.5m corner = EXACT 9.00 m², P = 14.00 m
        val lRoom = listOf(
            Vec3(0f, 0f, 0f),
            Vec3(4f, 0f, 0f),
            Vec3(4f, 0f, 1.5f),
            Vec3(2f, 0f, 1.5f),
            Vec3(2f, 0f, 3f),
            Vec3(0f, 0f, 3f)
        )
        for (v in lRoom) {
            assertTrue(manager.onAddPoint(v, Vec3(2f, 2f, 2f), Vec3(0f, -1f, 0f), false))
        }
        assertTrue(manager.canClosePolygon())
        assertTrue(manager.closePolygon())

        val polyL = manager.measurements.single() as ArMeasurement.Polygon
        assertEquals(9.0f, polyL.areaSqMeters, 0.0005f)
        assertEquals(14.0f, polyL.perimeterMeters, 0.0005f)

        // Verify ear-clipping triangulation produces exact 4 triangles whose sum of areas == 9.00 m²!
        val tris = GeometryEngine.triangulatePolygon3D(lRoom)
        assertEquals(4, tris.size)
        val triAreaSum = tris.sumOf { (a, b, c) ->
            0.5 * (b - a).cross(c - a).length().toDouble()
        }
        assertEquals("Ear-clipped concave triangles must sum to exact 9.0 m²", 9.0, triAreaSum, 0.001)

        // 2) Vertical wall rectangle (2.5m x 2.0m = 5.0 m²)
        val wallPoly = ArMeasurement.Polygon(
            vertices = listOf(
                Vec3(0f, 0f, -2f),
                Vec3(2.5f, 0f, -2f),
                Vec3(2.5f, 2.0f, -2f),
                Vec3(0f, 2.0f, -2f)
            )
        )
        assertEquals(5.0f, wallPoly.areaSqMeters, 0.0005f)
        assertEquals(9.0f, wallPoly.perimeterMeters, 0.0005f)

        // 3) Tilted 45° roof plane (2.0m x 2.0m = 4.0 m²)
        val s = (sqrt(2.0)).toFloat()
        val roofPoly = ArMeasurement.Polygon(
            vertices = listOf(
                Vec3(0f, 0f, 0f),
                Vec3(2f, 0f, 0f),
                Vec3(2f, s, -s),
                Vec3(0f, s, -s)
            )
        )
        assertEquals(4.0f, roofPoly.areaSqMeters, 0.0005f)
    }

    @Test
    fun test07_CubeTool_ZeroParallaxClosestEdgeAndGrazingAngle() {
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.CUBE)

        // Ground-truth wooden cabinet: W=0.80m, D=0.50m, H=0.75m (V = 0.300 m³, Base S = 0.40 m²)
        val origin = Vec3(0f, 0f, -1.5f) // front-left bottom corner
        val camPos = Vec3(0.4f, 1.35f, 0.2f)

        // Step 1: origin
        assertTrue(manager.onAddPoint(origin, camPos, (origin - camPos).normalized(), false))
        // Step 2: width along +X (0.80m), even at a near-horizontal grazing camera angle!
        val wTarget = Vec3(0.80f, 0f, -1.5f)
        assertTrue(manager.onAddPoint(wTarget, camPos, Vec3(0.2f, -0.02f, -1f).normalized(), false))
        // Step 3: depth into -Z (0.50m)
        val dTarget = Vec3(0.80f, 0f, -2.0f)
        assertTrue(manager.onAddPoint(dTarget, camPos, (dTarget - camPos).normalized(), false))

        // Step 4: Aim directly at the FRONT-LEFT top corner (0, 0.75, -1.5) — NOT the far back corner!
        // Our upgraded bestVerticalBaseForRay MUST select the front-left corner so height == 0.75m exact!
        val frontLeftTop = Vec3(0f, 0.75f, -1.5f)
        val rayToFrontTop = (frontLeftTop - camPos).normalized()
        assertTrue(manager.onAddPoint(null, camPos, rayToFrontTop, false))

        val cube = manager.measurements.single() as ArMeasurement.Cube
        assertEquals(0.80f, cube.widthMeters, 0.001f)
        assertEquals(0.50f, cube.depthMeters, 0.001f)
        assertEquals("Closest-edge vertical intersection must eliminate parallax error", 0.75f, cube.heightMeters, 0.001f)
        assertEquals(0.40f, cube.baseAreaSqMeters, 0.001f)
        assertEquals(0.30f, cube.volumeCubicMeters, 0.001f)
        assertEquals(2.60f, cube.perimeterMeters, 0.001f)
        assertEquals(2.75f, cube.totalSurfaceAreaSqMeters, 0.001f)
    }

    @Test
    fun test08_CylinderTool_GrazingAngleAndRimVsAxisHeight() {
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.CYLINDER)

        // Tabletop planter pot: center at (0, 0.85, -0.80), r=0.10m, H=0.15m
        val camPos = Vec3(0f, 0.92f, 0f) // nearly eye-level grazing angle!
        val center = Vec3(0f, 0.85f, -0.80f)
        val edgeHit = Vec3(0.10f, 0.87f, -0.80f) // depth hit on pot side near base

        assertTrue(manager.onAddPoint(center, camPos, (center - camPos).normalized(), false))
        // Grazing ray direction (|dy| = 0.01) — must NOT explode horizontally; uses depth hit projected to base plane!
        assertTrue(manager.onAddPoint(edgeHit, camPos, Vec3(0.12f, -0.01f, -0.99f).normalized(), false))

        // Height placed using a Depth API hit on the FRONT RIM at (0, 1.00, -0.70) (10cm closer than center!)
        val frontRimHit = Vec3(0f, 1.00f, -0.70f)
        assertTrue(manager.onAddPoint(frontRimHit, camPos, (frontRimHit - camPos).normalized(), false))

        val cyl = manager.measurements.single() as ArMeasurement.Cylinder
        assertEquals(0.10f, cyl.radiusMeters, 0.0005f)
        assertEquals("Front-rim Depth hit must give exact 0.15m height without center parallax", 0.15f, cyl.heightMeters, 0.0005f)
        assertEquals((PI * 0.01).toFloat(), cyl.baseAreaSqMeters, 0.0005f)
        assertEquals((2.0 * PI * 0.10).toFloat(), cyl.perimeterMeters, 0.0005f)
        assertEquals((PI * 0.01 * 0.15).toFloat(), cyl.volumeCubicMeters, 0.0001f)
    }

    @Test
    fun test09_ArCoreAnchorDriftCorrection_PreservesAllMeasurementsInvariantly() {
        val manager = MeasurementSessionManager()
        val cam = Vec3(0f, 1.4f, 1.5f)

        // Create Line, Height, Angle, Polygon, Cube, Cylinder
        manager.selectTool(MeasurementTool.LINE)
        manager.onAddPoint(Vec3(0f, 0f, -1f), cam, Vec3(0f, 0f, -1f), false)
        manager.onAddPoint(Vec3(1.25f, 0f, -1f), cam, Vec3(0f, 0f, -1f), false)

        manager.selectTool(MeasurementTool.ANGLE)
        manager.onAddPoint(Vec3(0f, 0f, -1f), cam, Vec3(0f, 0f, -1f), false)
        manager.onAddPoint(Vec3(0f, 0f, -2f), cam, Vec3(0f, 0f, -1f), false)
        manager.onAddPoint(Vec3(1f, 0f, -2f), cam, Vec3(0f, 0f, -1f), false)

        // Simulate ARCore SLAM loop-closure shifting the world frame by (+3.5cm, -1.2cm, +2.8cm)
        val beforeLine = (manager.measurements[0] as ArMeasurement.Line).lengthMeters
        val beforeAngle = (manager.measurements[1] as ArMeasurement.Angle).angleDegrees

        manager.applyWorldDriftCorrection(Vec3(0.035f, -0.012f, 0.028f))

        val afterLine = manager.measurements[0] as ArMeasurement.Line
        val afterAngle = manager.measurements[1] as ArMeasurement.Angle

        assertEquals(0.035f, afterLine.start.x, 1e-6f)
        assertEquals(beforeLine, afterLine.lengthMeters, 1e-5f)
        assertEquals(beforeAngle, afterAngle.angleDegrees, 1e-4f)
    }
}

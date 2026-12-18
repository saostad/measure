package com.measure.arruler

import com.measure.arruler.ar.MeasurementSessionManager
import com.measure.arruler.ar.RealityTestScene
import com.measure.arruler.math.GeometryEngine
import com.measure.arruler.math.UnitFormatter
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.LengthUnit
import com.measure.arruler.model.MeasurementTool
import com.measure.arruler.model.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class GeometryAndSessionTest {

    private fun rayPlaneZ(origin: Vec3, dir: Vec3, planeZ: Float): Vec3 {
        val t = (planeZ - origin.z) / dir.z
        return origin + dir * t
    }

    @Test
    fun verticalHeightIntersectionIsExact() {
        val base = Vec3(0f, 0f, -2f)
        val camPos = Vec3(0f, 1f, 0f)
        val camDir = Vec3(0f, 1f, -1f).normalized()
        val top = GeometryEngine.closestPointOnVerticalLine(base, camPos, camDir)
        assertEquals(0f, top.x, 1e-4f)
        assertEquals(3f, top.y, 1e-4f)
        assertEquals(-2f, top.z, 1e-4f)
    }

    @Test
    fun realityScene1_ChairWidthMeasurementAccuracy() {
        // Ground-truth armchair armrests at x = -0.40m to +0.40m (width = 0.80m) on z = -1.80m
        val scene = RealityTestScene.CHAIR
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.LINE)

        val pLeft = Vec3(-0.40f, 0.52f, scene.subjectDepthZ)
        val pRight = Vec3(0.40f, 0.52f, scene.subjectDepthZ)
        val dirLeft = (pLeft - scene.cameraPos).normalized()
        val dirRight = (pRight - scene.cameraPos).normalized()

        val hit1 = rayPlaneZ(scene.cameraPos, dirLeft, scene.subjectDepthZ)
        val hit2 = rayPlaneZ(scene.cameraPos, dirRight, scene.subjectDepthZ)

        assertTrue(manager.onAddPoint(hit1, scene.cameraPos, dirLeft, false))
        assertTrue(manager.onAddPoint(hit2, scene.cameraPos, dirRight, false))

        val measured = (manager.measurements.single() as ArMeasurement.Line).lengthMeters
        assertEquals(0.80f, measured, 0.0005f) // < 0.5mm error
        assertEquals("0.80 m", UnitFormatter.formatLength(measured, LengthUnit.METERS))
    }

    @Test
    fun realityScene2_CabinetHeightMeasurementAccuracy() {
        // Ground-truth cabinet height: floor y = 0.00m to top y = 0.75m at z = -1.75m
        val scene = RealityTestScene.CABINET
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.HEIGHT)

        val base = Vec3(-0.45f, 0.00f, scene.subjectDepthZ)
        val topTarget = Vec3(-0.45f, 0.75f, scene.subjectDepthZ)
        val dirBase = (base - scene.cameraPos).normalized()
        val dirTop = (topTarget - scene.cameraPos).normalized()

        assertTrue(manager.onAddPoint(base, scene.cameraPos, dirBase, false))
        assertTrue(manager.onAddPoint(null, scene.cameraPos, dirTop, false))

        val measured = (manager.measurements.single() as ArMeasurement.Height).heightMeters
        assertEquals(0.75f, measured, 0.0005f)
        assertEquals("0.75 m", UnitFormatter.formatLength(measured, LengthUnit.METERS))
    }

    @Test
    fun realityScene3_PlanterPotCylinderAccuracy() {
        // Ground-truth ceramic planter pot: radius = 0.10m, height = 0.15m
        val scene = RealityTestScene.POT
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.CYLINDER)

        val center = Vec3(0f, scene.floorY, scene.subjectDepthZ)
        val rimPt = Vec3(0.10f, scene.floorY, scene.subjectDepthZ)
        val topPt = Vec3(0f, scene.floorY + 0.15f, scene.subjectDepthZ)

        assertTrue(manager.onAddPoint(center, scene.cameraPos, (center - scene.cameraPos).normalized(), false))
        assertTrue(manager.onAddPoint(rimPt, scene.cameraPos, (rimPt - scene.cameraPos).normalized(), false))
        assertTrue(manager.onAddPoint(topPt, scene.cameraPos, (topPt - scene.cameraPos).normalized(), false))

        val cyl = manager.measurements.single() as ArMeasurement.Cylinder
        assertEquals(0.10f, cyl.radiusMeters, 0.0005f)
        assertEquals(0.15f, cyl.heightMeters, 0.0005f)
        assertEquals((PI * 0.01).toFloat(), cyl.baseAreaSqMeters, 0.0005f)
        assertEquals((2.0 * PI * 0.10).toFloat(), cyl.perimeterMeters, 0.0005f)
        assertEquals((PI * 0.01 * 0.15).toFloat(), cyl.volumeCubicMeters, 0.0001f)
    }

    @Test
    fun realityScene4_WallFrameAngleAndAreaAccuracy() {
        // Ground-truth rectangular wall painting: 0.60m x 0.80m on z = -1.60m
        val scene = RealityTestScene.FRAME
        val manager = MeasurementSessionManager()

        val bl = Vec3(-0.30f, 1.00f, scene.subjectDepthZ)
        val br = Vec3(0.30f, 1.00f, scene.subjectDepthZ)
        val tr = Vec3(0.30f, 1.80f, scene.subjectDepthZ)
        val tl = Vec3(-0.30f, 1.80f, scene.subjectDepthZ)

        // Test 90-degree corner angle
        manager.selectTool(MeasurementTool.ANGLE)
        assertTrue(manager.onAddPoint(bl, scene.cameraPos, (bl - scene.cameraPos).normalized(), false))
        assertTrue(manager.onAddPoint(br, scene.cameraPos, (br - scene.cameraPos).normalized(), false))
        assertTrue(manager.onAddPoint(tr, scene.cameraPos, (tr - scene.cameraPos).normalized(), false))

        val angle = manager.measurements.last() as ArMeasurement.Angle
        assertEquals(90.0f, angle.angleDegrees, 0.05f)
        assertEquals("90°", UnitFormatter.formatAngle(angle.angleDegrees))

        // Test polygon area & perimeter of the same frame on a vertical wall!
        manager.selectTool(MeasurementTool.POLYGON)
        for (corner in listOf(bl, br, tr, tl)) {
            assertTrue(manager.onAddPoint(corner, scene.cameraPos, (corner - scene.cameraPos).normalized(), false))
        }
        assertTrue(manager.closePolygon())

        val poly = manager.measurements.last() as ArMeasurement.Polygon
        assertEquals(0.48f, poly.areaSqMeters, 0.0005f)
        assertEquals(2.80f, poly.perimeterMeters, 0.0005f)
    }

    @Test
    fun realityScene5_RoomHallwayDistanceAccuracy() {
        // Ground-truth distance from camera at z=0 to back accent wall at z=-3.50m
        val scene = RealityTestScene.ROOM
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.DISTANCE)

        val wallPoint = Vec3(0f, scene.cameraPos.y, scene.subjectDepthZ)
        val dir = (wallPoint - scene.cameraPos).normalized()
        assertTrue(manager.onAddPoint(wallPoint, scene.cameraPos, dir, false))

        val dist = (manager.measurements.single() as ArMeasurement.Distance).distanceMeters
        assertEquals(3.50f, dist, 0.0005f)
        assertEquals("3.50 m", UnitFormatter.formatDistanceShort(dist, LengthUnit.METERS))
    }

    @Test
    fun cubeVolumeAndUndoFlowWork() {
        val manager = MeasurementSessionManager()
        manager.selectTool(MeasurementTool.CUBE)

        val camPos = Vec3(0f, 1.5f, 2f)
        val origin = Vec3(0f, 0f, 0f)

        assertTrue(manager.onAddPoint(origin, camPos, Vec3(0f, -0.5f, -1f).normalized(), false))
        assertTrue(manager.onAddPoint(Vec3(1f, 0f, 0f), camPos, Vec3(0f, 0f, -1f), false))
        assertTrue(manager.onAddPoint(Vec3(0f, 0f, 0.5f), camPos, Vec3(0f, 0f, -1f), false))
        val corner = Vec3(1f, 0f, 0.5f)
        val camAtHeight = Vec3(1f, 0.8f, 2.5f)
        assertTrue(manager.onAddPoint(corner, camAtHeight, Vec3(0f, 0f, -1f), false))

        val cube = manager.measurements.single() as ArMeasurement.Cube
        assertEquals(1.0f, cube.widthMeters, 1e-3f)
        assertEquals(0.5f, cube.depthMeters, 1e-3f)
        assertEquals(0.8f, cube.heightMeters, 1e-3f)
        assertEquals(0.4f, cube.volumeCubicMeters, 1e-3f)

        assertTrue(manager.undo())
        assertTrue(manager.measurements.isEmpty())
    }
}

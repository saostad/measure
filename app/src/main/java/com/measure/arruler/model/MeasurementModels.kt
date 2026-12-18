package com.measure.arruler.model

import com.measure.arruler.math.GeometryEngine
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

@Serializable
enum class MeasurementTool(
    val label: String,
    val shortLabel: String,
    val instruction: String
) {
    LINE("Line", "Line", "Tap + to place start & end points"),
    HEIGHT("Height", "Height", "Tap + at floor base, then aim up to top"),
    ANGLE("Angle", "Angle", "Place 3 points: leg, corner vertex, leg"),
    DISTANCE("Distance", "Distance", "Aim at surface for live distance; tap + to pin"),
    POLYGON("Area", "Area", "Place 3+ corners, then tap Close to compute area"),
    CUBE("Cube", "Cube", "Set base width, depth, then raise height"),
    CYLINDER("Cylinder", "Cylinder", "Set center, radius edge, then raise height")
}

@Serializable
enum class LengthUnit(
    val symbol: String,
    val displayName: String,
    val areaSymbol: String,
    val volumeSymbol: String,
    val fromMetersFactor: Double
) {
    METERS("m", "Meters (m)", "m²", "m³", 1.0),
    CENTIMETERS("cm", "Centimeters (cm)", "cm²", "cm³", 100.0),
    MILLIMETERS("mm", "Millimeters (mm)", "mm²", "mm³", 1000.0),
    FEET("ft", "Feet (ft)", "ft²", "ft³", 3.280839895),
    INCHES("in", "Inches (in)", "in²", "in³", 39.37007874);

    fun next(): LengthUnit {
        val values = entries
        return values[(ordinal + 1) % values.size]
    }
}

@Serializable
data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else ZERO
    }

    fun distanceTo(o: Vec3): Float = (this - o).length()

    fun horizontalDistanceTo(o: Vec3): Float {
        val dx = x - o.x
        val dz = z - o.z
        return sqrt(dx * dx + dz * dz)
    }

    fun midpoint(o: Vec3): Vec3 = Vec3((x + o.x) * 0.5f, (y + o.y) * 0.5f, (z + o.z) * 0.5f)

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
    }
}

@Serializable
sealed class ArMeasurement {
    abstract val id: String
    abstract val tool: MeasurementTool

    @Serializable
    data class Line(
        override val id: String = UUID.randomUUID().toString(),
        val start: Vec3,
        val end: Vec3
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.LINE
        val lengthMeters: Float get() = GeometryEngine.distanceDouble(start, end).toFloat()
    }

    @Serializable
    data class Height(
        override val id: String = UUID.randomUUID().toString(),
        val base: Vec3,
        val top: Vec3
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.HEIGHT
        val heightMeters: Float get() = abs((top.y - base.y).toDouble()).toFloat()
    }

    @Serializable
    data class Distance(
        override val id: String = UUID.randomUUID().toString(),
        val cameraPos: Vec3,
        val target: Vec3
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.DISTANCE
        val distanceMeters: Float get() = GeometryEngine.distanceDouble(cameraPos, target).toFloat()
    }

    @Serializable
    data class Angle(
        override val id: String = UUID.randomUUID().toString(),
        val pointA: Vec3,
        val vertex: Vec3,
        val pointC: Vec3
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.ANGLE
        val angleDegrees: Float
            get() = GeometryEngine.angleDegreesDouble(pointA, vertex, pointC).toFloat()
        val legABMeters: Float get() = GeometryEngine.distanceDouble(vertex, pointA).toFloat()
        val legBCMeters: Float get() = GeometryEngine.distanceDouble(vertex, pointC).toFloat()
    }

    @Serializable
    data class Polygon(
        override val id: String = UUID.randomUUID().toString(),
        val vertices: List<Vec3>
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.POLYGON

        val perimeterMeters: Float
            get() {
                if (vertices.size < 2) return 0f
                var sum = 0.0
                for (i in vertices.indices) {
                    val next = vertices[(i + 1) % vertices.size]
                    sum += GeometryEngine.distanceDouble(vertices[i], next)
                }
                return sum.toFloat()
            }

        val areaSqMeters: Float
            get() = GeometryEngine.polygonArea3D(vertices).toFloat()

        fun centroid(): Vec3 {
            if (vertices.isEmpty()) return Vec3.ZERO
            var x = 0.0
            var y = 0.0
            var z = 0.0
            for (v in vertices) {
                x += v.x
                y += v.y
                z += v.z
            }
            val n = vertices.size.toDouble()
            return Vec3((x / n).toFloat(), (y / n).toFloat(), (z / n).toFloat())
        }
    }

    @Serializable
    data class Cube(
        override val id: String = UUID.randomUUID().toString(),
        val origin: Vec3,
        val widthVec: Vec3,
        val depthVec: Vec3,
        val height: Float
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.CUBE

        val widthMeters: Float get() = GeometryEngine.distanceDouble(Vec3.ZERO, widthVec).toFloat()
        val depthMeters: Float get() = GeometryEngine.distanceDouble(Vec3.ZERO, depthVec).toFloat()
        val heightMeters: Float get() = abs(height.toDouble()).toFloat()
        val baseAreaSqMeters: Float get() = (widthMeters.toDouble() * depthMeters.toDouble()).toFloat()
        val totalSurfaceAreaSqMeters: Float
            get() = (2.0 * (widthMeters.toDouble() * depthMeters + widthMeters.toDouble() * heightMeters + depthMeters.toDouble() * heightMeters)).toFloat()
        val perimeterMeters: Float get() = (2.0 * (widthMeters.toDouble() + depthMeters.toDouble())).toFloat()
        val volumeCubicMeters: Float get() = (widthMeters.toDouble() * depthMeters.toDouble() * heightMeters.toDouble()).toFloat()

        fun baseCorners(): List<Vec3> = listOf(
            origin,
            origin + widthVec,
            origin + widthVec + depthVec,
            origin + depthVec
        )

        fun topCorners(): List<Vec3> {
            val h = Vec3(0f, height, 0f)
            return baseCorners().map { it + h }
        }

        fun center(): Vec3 = origin + widthVec * 0.5f + depthVec * 0.5f + Vec3(0f, height * 0.5f, 0f)
    }

    @Serializable
    data class Cylinder(
        override val id: String = UUID.randomUUID().toString(),
        val center: Vec3,
        val radius: Float,
        val height: Float
    ) : ArMeasurement() {
        override val tool: MeasurementTool get() = MeasurementTool.CYLINDER

        val radiusMeters: Float get() = abs(radius.toDouble()).toFloat()
        val diameterMeters: Float get() = (radiusMeters.toDouble() * 2.0).toFloat()
        val heightMeters: Float get() = abs(height.toDouble()).toFloat()
        val baseAreaSqMeters: Float get() = (PI * radiusMeters.toDouble() * radiusMeters.toDouble()).toFloat()
        val totalSurfaceAreaSqMeters: Float
            get() = (2.0 * PI * radiusMeters.toDouble() * (radiusMeters.toDouble() + heightMeters.toDouble())).toFloat()
        val perimeterMeters: Float get() = (2.0 * PI * radiusMeters.toDouble()).toFloat()
        val volumeCubicMeters: Float get() = (PI * radiusMeters.toDouble() * radiusMeters.toDouble() * heightMeters.toDouble()).toFloat()
    }
}

sealed class DraftMeasurement {
    data object Idle : DraftMeasurement()

    data class Line(val start: Vec3, val previewEnd: Vec3?) : DraftMeasurement()

    data class Height(val base: Vec3, val previewTop: Vec3?) : DraftMeasurement()

    data class Distance(val cameraPos: Vec3, val previewTarget: Vec3?) : DraftMeasurement()

    data class Angle(
        val pointA: Vec3,
        val vertex: Vec3? = null,
        val previewPoint: Vec3? = null
    ) : DraftMeasurement()

    data class Polygon(
        val vertices: List<Vec3>,
        val previewPoint: Vec3? = null
    ) : DraftMeasurement()

    data class Cube(
        val origin: Vec3,
        val widthVec: Vec3? = null,
        val depthVec: Vec3? = null,
        val previewWidthVec: Vec3? = null,
        val previewDepthVec: Vec3? = null,
        val previewHeight: Float? = null
    ) : DraftMeasurement()

    data class Cylinder(
        val center: Vec3,
        val radius: Float? = null,
        val previewRadius: Float? = null,
        val previewHeight: Float? = null
    ) : DraftMeasurement()
}

data class ScreenPoint(val x: Float, val y: Float)

enum class BadgeStyle {
    YELLOW_PRIMARY,
    PURPLE_SECONDARY
}

data class ScreenBadge(
    val id: String,
    val screenX: Float,
    val screenY: Float,
    val text: String,
    val style: BadgeStyle = BadgeStyle.YELLOW_PRIMARY,
    val stackedLines: List<Pair<String, BadgeStyle>> = emptyList(),
    val isLivePreview: Boolean = false
)

@Serializable
data class AppSettings(
    val unit: LengthUnit = LengthUnit.METERS,
    val snapToPoints: Boolean = true,
    val hapticFeedback: Boolean = true,
    val showPlaneGrid: Boolean = true,
    val useDepthApi: Boolean = true
)

@Serializable
data class SavedProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val folderId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val thumbnailPath: String? = null,
    val measurements: List<ArMeasurement> = emptyList()
) {
    val totalAreaSqMeters: Float
        get() = measurements.sumOf {
            when (it) {
                is ArMeasurement.Polygon -> it.areaSqMeters.toDouble()
                is ArMeasurement.Cube -> it.baseAreaSqMeters.toDouble()
                is ArMeasurement.Cylinder -> it.baseAreaSqMeters.toDouble()
                else -> 0.0
            }
        }.toFloat()

    val totalPerimeterMeters: Float
        get() = measurements.sumOf {
            when (it) {
                is ArMeasurement.Polygon -> it.perimeterMeters.toDouble()
                is ArMeasurement.Cube -> it.perimeterMeters.toDouble()
                is ArMeasurement.Cylinder -> it.perimeterMeters.toDouble()
                is ArMeasurement.Line -> it.lengthMeters.toDouble()
                is ArMeasurement.Height -> it.heightMeters.toDouble()
                is ArMeasurement.Distance -> it.distanceMeters.toDouble()
                else -> 0.0
            }
        }.toFloat()

    val totalVolumeCubicMeters: Float
        get() = measurements.sumOf {
            when (it) {
                is ArMeasurement.Cube -> it.volumeCubicMeters.toDouble()
                is ArMeasurement.Cylinder -> it.volumeCubicMeters.toDouble()
                else -> 0.0
            }
        }.toFloat()
}

@Serializable
data class ProjectFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class ArchiveDatabase(
    val folders: List<ProjectFolder> = emptyList(),
    val projects: List<SavedProject> = emptyList()
)

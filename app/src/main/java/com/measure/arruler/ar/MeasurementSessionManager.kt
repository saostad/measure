package com.measure.arruler.ar

import com.measure.arruler.math.GeometryEngine
import com.measure.arruler.math.UnitFormatter
import com.measure.arruler.model.ArMeasurement
import com.measure.arruler.model.BadgeStyle
import com.measure.arruler.model.DraftMeasurement
import com.measure.arruler.model.LengthUnit
import com.measure.arruler.model.MeasurementTool
import com.measure.arruler.model.ScreenBadge
import com.measure.arruler.model.Vec3
import kotlin.math.abs

class MeasurementSessionManager {

    @Volatile
    var activeTool: MeasurementTool = MeasurementTool.LINE
        private set

    private val _measurements = mutableListOf<ArMeasurement>()
    val measurements: List<ArMeasurement>
        @Synchronized get() = _measurements.toList()

    @Volatile
    var draft: DraftMeasurement = DraftMeasurement.Idle
        private set

    @Volatile
    var isSnappedToExisting: Boolean = false
        private set

    @Synchronized
    fun selectTool(tool: MeasurementTool) {
        if (activeTool != tool) {
            activeTool = tool
            draft = DraftMeasurement.Idle
            isSnappedToExisting = false
        }
    }

    @Synchronized
    fun allAnchorPoints(): List<Vec3> {
        val pts = mutableListOf<Vec3>()
        for (m in _measurements) {
            when (m) {
                is ArMeasurement.Line -> {
                    pts.add(m.start)
                    pts.add(m.end)
                }
                is ArMeasurement.Height -> {
                    pts.add(m.base)
                    pts.add(m.top)
                }
                is ArMeasurement.Distance -> pts.add(m.target)
                is ArMeasurement.Angle -> {
                    pts.add(m.pointA)
                    pts.add(m.vertex)
                    pts.add(m.pointC)
                }
                is ArMeasurement.Polygon -> pts.addAll(m.vertices)
                is ArMeasurement.Cube -> {
                    pts.addAll(m.baseCorners())
                    pts.addAll(m.topCorners())
                }
                is ArMeasurement.Cylinder -> pts.add(m.center)
            }
        }
        when (val d = draft) {
            is DraftMeasurement.Line -> pts.add(d.start)
            is DraftMeasurement.Angle -> {
                pts.add(d.pointA)
                d.vertex?.let { pts.add(it) }
            }
            is DraftMeasurement.Polygon -> pts.addAll(d.vertices)
            else -> {}
        }
        return pts
    }

    private fun resolveSnappedPoint(candidate: Vec3?, snapEnabled: Boolean): Vec3? {
        if (candidate == null) {
            isSnappedToExisting = false
            return null
        }
        if (!snapEnabled) {
            isSnappedToExisting = false
            return candidate
        }
        val existing = allAnchorPoints()
        val snapped = GeometryEngine.snapToExisting(candidate, existing, snapRadiusMeters = 0.035f)
        isSnappedToExisting = (snapped !== candidate && snapped.distanceTo(candidate) > 1e-6f)
        return snapped
    }

    @Synchronized
    fun updateAim(
        hitPoint: Vec3?,
        cameraPos: Vec3,
        cameraForward: Vec3,
        snapEnabled: Boolean
    ) {
        when (activeTool) {
            MeasurementTool.DISTANCE -> {
                isSnappedToExisting = false
                draft = DraftMeasurement.Distance(cameraPos, hitPoint)
            }

            MeasurementTool.LINE -> {
                val snapped = resolveSnappedPoint(hitPoint, snapEnabled)
                val current = draft
                if (current is DraftMeasurement.Line) {
                    draft = current.copy(previewEnd = snapped)
                }
            }

            MeasurementTool.HEIGHT -> {
                val current = draft
                if (current is DraftMeasurement.Height) {
                    isSnappedToExisting = false
                    val top = GeometryEngine.closestPointOnVerticalLine(
                        lineBase = current.base,
                        rayOrigin = cameraPos,
                        rayDir = cameraForward
                    )
                    draft = current.copy(previewTop = top)
                } else {
                    resolveSnappedPoint(hitPoint, snapEnabled)
                }
            }

            MeasurementTool.ANGLE -> {
                val snapped = resolveSnappedPoint(hitPoint, snapEnabled)
                val current = draft
                if (current is DraftMeasurement.Angle) {
                    draft = current.copy(previewPoint = snapped)
                }
            }

            MeasurementTool.POLYGON -> {
                val snapped = resolveSnappedPoint(hitPoint, snapEnabled)
                val current = draft
                if (current is DraftMeasurement.Polygon) {
                    draft = current.copy(previewPoint = snapped)
                }
            }

            MeasurementTool.CUBE -> {
                val current = draft
                if (current is DraftMeasurement.Cube) {
                    isSnappedToExisting = false
                    when {
                        current.widthVec == null -> {
                            val planePt = GeometryEngine.resolveHorizontalPlanePoint(
                                planeY = current.origin.y,
                                anchorOnPlane = current.origin,
                                hitPoint = hitPoint,
                                rayOrigin = cameraPos,
                                rayDir = cameraForward
                            )
                            val previewW = planePt?.let {
                                Vec3(it.x - current.origin.x, 0f, it.z - current.origin.z)
                            }
                            draft = current.copy(previewWidthVec = previewW)
                        }
                        current.depthVec == null -> {
                            val planePt = GeometryEngine.resolveHorizontalPlanePoint(
                                planeY = current.origin.y,
                                anchorOnPlane = current.origin,
                                hitPoint = hitPoint,
                                rayOrigin = cameraPos,
                                rayDir = cameraForward
                            )
                            val previewD = planePt?.let {
                                GeometryEngine.perpendicularHorizontalDepth(
                                    origin = current.origin,
                                    widthVec = current.widthVec,
                                    target = it
                                )
                            }
                            draft = current.copy(previewDepthVec = previewD)
                        }
                        else -> {
                            val baseCorners = listOf(
                                current.origin,
                                current.origin + current.widthVec,
                                current.origin + current.widthVec + current.depthVec,
                                current.origin + current.depthVec
                            )
                            val bestCorner = GeometryEngine.bestVerticalBaseForRay(
                                candidates = baseCorners,
                                rayOrigin = cameraPos,
                                rayDir = cameraForward
                            )
                            val topPt = GeometryEngine.closestPointOnVerticalLine(
                                lineBase = bestCorner,
                                rayOrigin = cameraPos,
                                rayDir = cameraForward
                            )
                            val h = topPt.y - current.origin.y
                            draft = current.copy(previewHeight = h)
                        }
                    }
                } else {
                    resolveSnappedPoint(hitPoint, snapEnabled)
                }
            }

            MeasurementTool.CYLINDER -> {
                val current = draft
                if (current is DraftMeasurement.Cylinder) {
                    isSnappedToExisting = false
                    if (current.radius == null) {
                        val planePt = GeometryEngine.resolveHorizontalPlanePoint(
                            planeY = current.center.y,
                            anchorOnPlane = current.center,
                            hitPoint = hitPoint,
                            rayOrigin = cameraPos,
                            rayDir = cameraForward
                        )
                        val r = planePt?.let { current.center.horizontalDistanceTo(it) }
                        draft = current.copy(previewRadius = r)
                    } else {
                        val topPt = resolveCylinderHeightTop(
                            center = current.center,
                            radius = current.radius,
                            hitPoint = hitPoint,
                            cameraPos = cameraPos,
                            cameraForward = cameraForward
                        )
                        val h = topPt.y - current.center.y
                        draft = current.copy(previewHeight = h)
                    }
                } else {
                    resolveSnappedPoint(hitPoint, snapEnabled)
                }
            }
        }
    }

    /**
     * Triggered when the user taps the big yellow '+' button.
     * Returns true if a point or measurement was accepted.
     */
    @Synchronized
    fun onAddPoint(
        hitPoint: Vec3?,
        cameraPos: Vec3,
        cameraForward: Vec3,
        snapEnabled: Boolean
    ): Boolean {
        return when (activeTool) {
            MeasurementTool.LINE -> {
                val pt = resolveSnappedPoint(hitPoint, snapEnabled) ?: return false
                val current = draft
                if (current !is DraftMeasurement.Line) {
                    draft = DraftMeasurement.Line(start = pt, previewEnd = pt)
                    true
                } else {
                    if (current.start.distanceTo(pt) < 0.003f) return false
                    _measurements.add(ArMeasurement.Line(start = current.start, end = pt))
                    draft = DraftMeasurement.Idle
                    true
                }
            }

            MeasurementTool.HEIGHT -> {
                val current = draft
                if (current !is DraftMeasurement.Height) {
                    val pt = resolveSnappedPoint(hitPoint, snapEnabled) ?: return false
                    draft = DraftMeasurement.Height(base = pt, previewTop = pt)
                    true
                } else {
                    val top = GeometryEngine.closestPointOnVerticalLine(
                        lineBase = current.base,
                        rayOrigin = cameraPos,
                        rayDir = cameraForward
                    )
                    if (abs(top.y - current.base.y) < 0.005f) return false
                    _measurements.add(ArMeasurement.Height(base = current.base, top = top))
                    draft = DraftMeasurement.Idle
                    true
                }
            }

            MeasurementTool.DISTANCE -> {
                val pt = hitPoint ?: return false
                _measurements.add(ArMeasurement.Distance(cameraPos = cameraPos, target = pt))
                true
            }

            MeasurementTool.ANGLE -> {
                val pt = resolveSnappedPoint(hitPoint, snapEnabled) ?: return false
                val current = draft
                when {
                    current !is DraftMeasurement.Angle -> {
                        draft = DraftMeasurement.Angle(pointA = pt, vertex = null, previewPoint = pt)
                        true
                    }
                    current.vertex == null -> {
                        if (current.pointA.distanceTo(pt) < 0.005f) return false
                        draft = current.copy(vertex = pt, previewPoint = pt)
                        true
                    }
                    else -> {
                        if (current.vertex.distanceTo(pt) < 0.005f) return false
                        _measurements.add(
                            ArMeasurement.Angle(
                                pointA = current.pointA,
                                vertex = current.vertex,
                                pointC = pt
                            )
                        )
                        draft = DraftMeasurement.Idle
                        true
                    }
                }
            }

            MeasurementTool.POLYGON -> {
                val pt = resolveSnappedPoint(hitPoint, snapEnabled) ?: return false
                val current = draft
                if (current !is DraftMeasurement.Polygon) {
                    draft = DraftMeasurement.Polygon(vertices = listOf(pt), previewPoint = pt)
                    true
                } else {
                    val first = current.vertices.first()
                    if (current.vertices.size >= 3 && pt.distanceTo(first) < 0.04f) {
                        _measurements.add(ArMeasurement.Polygon(vertices = current.vertices))
                        draft = DraftMeasurement.Idle
                        return true
                    }
                    if (current.vertices.last().distanceTo(pt) < 0.005f) return false
                    draft = current.copy(vertices = current.vertices + pt, previewPoint = pt)
                    true
                }
            }

            MeasurementTool.CUBE -> {
                val current = draft
                when {
                    current !is DraftMeasurement.Cube -> {
                        val pt = resolveSnappedPoint(hitPoint, snapEnabled) ?: return false
                        draft = DraftMeasurement.Cube(origin = pt)
                        true
                    }
                    current.widthVec == null -> {
                        val planePt = GeometryEngine.resolveHorizontalPlanePoint(
                            planeY = current.origin.y,
                            anchorOnPlane = current.origin,
                            hitPoint = hitPoint,
                            rayOrigin = cameraPos,
                            rayDir = cameraForward
                        ) ?: return false
                        val w = Vec3(planePt.x - current.origin.x, 0f, planePt.z - current.origin.z)
                        if (w.length() < 0.01f) return false
                        draft = current.copy(widthVec = w, previewWidthVec = null)
                        true
                    }
                    current.depthVec == null -> {
                        val planePt = GeometryEngine.resolveHorizontalPlanePoint(
                            planeY = current.origin.y,
                            anchorOnPlane = current.origin,
                            hitPoint = hitPoint,
                            rayOrigin = cameraPos,
                            rayDir = cameraForward
                        ) ?: return false
                        val d = GeometryEngine.perpendicularHorizontalDepth(
                            origin = current.origin,
                            widthVec = current.widthVec,
                            target = planePt
                        )
                        if (d.length() < 0.01f) return false
                        draft = current.copy(depthVec = d, previewDepthVec = null)
                        true
                    }
                    else -> {
                        val baseCorners = listOf(
                            current.origin,
                            current.origin + current.widthVec,
                            current.origin + current.widthVec + current.depthVec,
                            current.origin + current.depthVec
                        )
                        val bestCorner = GeometryEngine.bestVerticalBaseForRay(
                            candidates = baseCorners,
                            rayOrigin = cameraPos,
                            rayDir = cameraForward
                        )
                        val topPt = GeometryEngine.closestPointOnVerticalLine(
                            lineBase = bestCorner,
                            rayOrigin = cameraPos,
                            rayDir = cameraForward
                        )
                        val h = topPt.y - current.origin.y
                        if (abs(h) < 0.005f) return false
                        _measurements.add(
                            ArMeasurement.Cube(
                                origin = current.origin,
                                widthVec = current.widthVec,
                                depthVec = current.depthVec,
                                height = h
                            )
                        )
                        draft = DraftMeasurement.Idle
                        true
                    }
                }
            }

            MeasurementTool.CYLINDER -> {
                val current = draft
                when {
                    current !is DraftMeasurement.Cylinder -> {
                        val pt = resolveSnappedPoint(hitPoint, snapEnabled) ?: return false
                        draft = DraftMeasurement.Cylinder(center = pt)
                        true
                    }
                    current.radius == null -> {
                        val planePt = GeometryEngine.resolveHorizontalPlanePoint(
                            planeY = current.center.y,
                            anchorOnPlane = current.center,
                            hitPoint = hitPoint,
                            rayOrigin = cameraPos,
                            rayDir = cameraForward
                        ) ?: return false
                        val r = current.center.horizontalDistanceTo(planePt)
                        if (r < 0.008f) return false
                        draft = current.copy(radius = r, previewRadius = null)
                        true
                    }
                    else -> {
                        val topPt = resolveCylinderHeightTop(
                            center = current.center,
                            radius = current.radius,
                            hitPoint = hitPoint,
                            cameraPos = cameraPos,
                            cameraForward = cameraForward
                        )
                        val h = topPt.y - current.center.y
                        if (abs(h) < 0.005f) return false
                        _measurements.add(
                            ArMeasurement.Cylinder(
                                center = current.center,
                                radius = current.radius,
                                height = h
                            )
                        )
                        draft = DraftMeasurement.Idle
                        true
                    }
                }
            }
        }
    }

    private fun resolveCylinderHeightTop(
        center: Vec3,
        radius: Float,
        hitPoint: Vec3?,
        cameraPos: Vec3,
        cameraForward: Vec3
    ): Vec3 {
        // If aiming directly at the cylinder's real top surface/rim (Depth API hit within 1.15*r),
        // use its exact Y elevation to avoid center-axis parallax; otherwise intersect vertical axis.
        if (hitPoint != null) {
            val horizDist = center.horizontalDistanceTo(hitPoint)
            val dy = abs(hitPoint.y - center.y)
            if (horizDist <= radius * 1.15f && dy >= 0.01f && dy <= 5.0f) {
                return Vec3(center.x, hitPoint.y, center.z)
            }
        }
        return GeometryEngine.closestPointOnVerticalLine(
            lineBase = center,
            rayOrigin = cameraPos,
            rayDir = cameraForward
        )
    }

    /**
     * Applies incremental ARCore SLAM anchor drift correction delta so placed measurements stay
     * locked to physical surfaces when walking around a room.
     */
    @Synchronized
    fun applyWorldDriftCorrection(delta: Vec3) {
        if (delta.lengthSquared() < 1e-10f) return
        for (i in _measurements.indices) {
            _measurements[i] = when (val m = _measurements[i]) {
                is ArMeasurement.Line -> m.copy(start = m.start + delta, end = m.end + delta)
                is ArMeasurement.Height -> m.copy(base = m.base + delta, top = m.top + delta)
                is ArMeasurement.Distance -> m.copy(target = m.target + delta)
                is ArMeasurement.Angle -> m.copy(
                    pointA = m.pointA + delta,
                    vertex = m.vertex + delta,
                    pointC = m.pointC + delta
                )
                is ArMeasurement.Polygon -> m.copy(vertices = m.vertices.map { it + delta })
                is ArMeasurement.Cube -> m.copy(origin = m.origin + delta)
                is ArMeasurement.Cylinder -> m.copy(center = m.center + delta)
            }
        }
        draft = when (val d = draft) {
            is DraftMeasurement.Line -> d.copy(start = d.start + delta)
            is DraftMeasurement.Height -> d.copy(base = d.base + delta)
            is DraftMeasurement.Angle -> d.copy(
                pointA = d.pointA + delta,
                vertex = d.vertex?.let { it + delta }
            )
            is DraftMeasurement.Polygon -> d.copy(vertices = d.vertices.map { it + delta })
            is DraftMeasurement.Cube -> d.copy(origin = d.origin + delta)
            is DraftMeasurement.Cylinder -> d.copy(center = d.center + delta)
            else -> d
        }
    }

    @Synchronized
    fun canClosePolygon(): Boolean {
        val d = draft
        return d is DraftMeasurement.Polygon && d.vertices.size >= 3
    }

    @Synchronized
    fun closePolygon(): Boolean {
        val d = draft
        if (d is DraftMeasurement.Polygon && d.vertices.size >= 3) {
            _measurements.add(ArMeasurement.Polygon(vertices = d.vertices))
            draft = DraftMeasurement.Idle
            return true
        }
        return false
    }

    @Synchronized
    fun undo(): Boolean {
        when (val d = draft) {
            is DraftMeasurement.Line,
            is DraftMeasurement.Height -> {
                draft = DraftMeasurement.Idle
                return true
            }
            is DraftMeasurement.Angle -> {
                draft = if (d.vertex != null) {
                    DraftMeasurement.Angle(pointA = d.pointA, vertex = null, previewPoint = d.vertex)
                } else {
                    DraftMeasurement.Idle
                }
                return true
            }
            is DraftMeasurement.Polygon -> {
                draft = if (d.vertices.size > 1) {
                    d.copy(vertices = d.vertices.dropLast(1))
                } else {
                    DraftMeasurement.Idle
                }
                return true
            }
            is DraftMeasurement.Cube -> {
                draft = when {
                    d.depthVec != null -> d.copy(depthVec = null, previewHeight = null)
                    d.widthVec != null -> d.copy(widthVec = null, previewDepthVec = null)
                    else -> DraftMeasurement.Idle
                }
                return true
            }
            is DraftMeasurement.Cylinder -> {
                draft = if (d.radius != null) {
                    d.copy(radius = null, previewHeight = null)
                } else {
                    DraftMeasurement.Idle
                }
                return true
            }
            is DraftMeasurement.Idle,
            is DraftMeasurement.Distance -> {
                if (_measurements.isNotEmpty()) {
                    _measurements.removeAt(_measurements.lastIndex)
                    return true
                }
            }
        }
        return false
    }

    @Synchronized
    fun clearAll() {
        _measurements.clear()
        draft = DraftMeasurement.Idle
        isSnappedToExisting = false
    }

    @Synchronized
    fun hasAnyContent(): Boolean {
        if (_measurements.isNotEmpty()) return true
        return draft !is DraftMeasurement.Idle && draft !is DraftMeasurement.Distance
    }

    @Synchronized
    fun currentStepHint(): String {
        return when (val d = draft) {
            is DraftMeasurement.Idle -> activeTool.instruction
            is DraftMeasurement.Line -> "Aim at end point and tap +"
            is DraftMeasurement.Height -> "Aim straight up to top and tap +"
            is DraftMeasurement.Distance -> "Tap + to pin current distance"
            is DraftMeasurement.Angle -> if (d.vertex == null) {
                "Tap + at the corner vertex"
            } else {
                "Tap + at the second leg end"
            }
            is DraftMeasurement.Polygon -> if (d.vertices.size < 3) {
                "Place corner ${d.vertices.size + 1} (min 3)"
            } else {
                "Add corner or tap Close (${d.vertices.size} pts)"
            }
            is DraftMeasurement.Cube -> when {
                d.widthVec == null -> "Set base width and tap +"
                d.depthVec == null -> "Set base depth and tap +"
                else -> "Aim vertically to set height and tap +"
            }
            is DraftMeasurement.Cylinder -> if (d.radius == null) {
                "Aim to outer edge for radius and tap +"
            } else {
                "Aim vertically to set height and tap +"
            }
        }
    }

    @Synchronized
    fun buildScreenBadges(
        viewProj: FloatArray,
        viewportWidth: Int,
        viewportHeight: Int,
        unit: LengthUnit
    ): List<ScreenBadge> {
        val badges = mutableListOf<ScreenBadge>()

        fun project(p: Vec3) = GeometryEngine.projectWorldToScreen(p, viewProj, viewportWidth, viewportHeight)

        fun projectFirstVisible(vararg candidates: Vec3) =
            candidates.firstNotNullOfOrNull { project(it) }

        // Completed measurements
        for (m in _measurements) {
            when (m) {
                is ArMeasurement.Line -> {
                    val mid = m.start.midpoint(m.end)
                    project(mid)?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = m.id,
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(m.lengthMeters, unit)
                            )
                        )
                    }
                }

                is ArMeasurement.Height -> {
                    val mid = m.base.midpoint(m.top)
                    project(mid)?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = m.id,
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(m.heightMeters, unit)
                            )
                        )
                    }
                }

                is ArMeasurement.Distance -> {
                    val lift = (m.distanceMeters * 0.065f).coerceIn(0.05f, 0.35f)
                    project(m.target + Vec3(0f, lift, 0f))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = m.id,
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatDistanceShort(m.distanceMeters, unit)
                            )
                        )
                    }
                }

                is ArMeasurement.Angle -> {
                    val anchor = GeometryEngine.angleLabelPosition(m.pointA, m.vertex, m.pointC)
                    project(anchor)?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = m.id,
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatAngle(m.angleDegrees)
                            )
                        )
                    }
                }

                is ArMeasurement.Polygon -> {
                    // Edge length badges
                    for (i in m.vertices.indices) {
                        val a = m.vertices[i]
                        val b = m.vertices[(i + 1) % m.vertices.size]
                        project(a.midpoint(b))?.let { sp ->
                            badges.add(
                                ScreenBadge(
                                    id = "${m.id}_e$i",
                                    screenX = sp.x,
                                    screenY = sp.y,
                                    text = UnitFormatter.formatLength(a.distanceTo(b), unit)
                                )
                            )
                        }
                    }
                    // Center summary stack (S & P)
                    project(m.centroid())?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "${m.id}_sum",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = "",
                                stackedLines = listOf(
                                    "S=${UnitFormatter.formatArea(m.areaSqMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "P=${UnitFormatter.formatLength(m.perimeterMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY
                                )
                            )
                        )
                    }
                }

                is ArMeasurement.Cube -> {
                    project(m.center())?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = m.id,
                                screenX = sp.x,
                                screenY = sp.y,
                                text = "",
                                stackedLines = listOf(
                                    "${UnitFormatter.formatLength(m.widthMeters, unit)} × ${UnitFormatter.formatLength(m.depthMeters, unit)}" to BadgeStyle.YELLOW_PRIMARY,
                                    "H=${UnitFormatter.formatLength(m.heightMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "S=${UnitFormatter.formatArea(m.baseAreaSqMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "V=${UnitFormatter.formatVolume(m.volumeCubicMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "P=${UnitFormatter.formatLength(m.perimeterMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY
                                )
                            )
                        )
                    }
                }

                is ArMeasurement.Cylinder -> {
                    val midY = m.center.y + m.height * 0.55f
                    val sp = projectFirstVisible(
                        Vec3(m.center.x + m.radius * 0.85f, midY, m.center.z),
                        Vec3(m.center.x, midY, m.center.z),
                        Vec3(m.center.x - m.radius * 0.85f, midY, m.center.z),
                        Vec3(m.center.x, m.center.y, m.center.z + m.radius)
                    )
                    sp?.let { pt ->
                        badges.add(
                            ScreenBadge(
                                id = m.id,
                                screenX = pt.x,
                                screenY = pt.y,
                                text = "",
                                stackedLines = listOf(
                                    UnitFormatter.formatLength(m.radiusMeters, unit) to BadgeStyle.YELLOW_PRIMARY,
                                    "H=${UnitFormatter.formatLength(m.heightMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "S=${UnitFormatter.formatArea(m.baseAreaSqMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "V=${UnitFormatter.formatVolume(m.volumeCubicMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "P=${UnitFormatter.formatLength(m.perimeterMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY
                                )
                            )
                        )
                    }
                }
            }
        }

        // Live Draft Preview badges
        when (val d = draft) {
            is DraftMeasurement.Idle -> {}

            is DraftMeasurement.Line -> {
                val end = d.previewEnd
                if (end != null && d.start.distanceTo(end) > 0.003f) {
                    project(d.start.midpoint(end))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_line",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(d.start.distanceTo(end), unit),
                                isLivePreview = true
                            )
                        )
                    }
                }
            }

            is DraftMeasurement.Height -> {
                val top = d.previewTop
                if (top != null && abs(top.y - d.base.y) > 0.005f) {
                    project(d.base.midpoint(top))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_height",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(abs(top.y - d.base.y), unit),
                                isLivePreview = true
                            )
                        )
                    }
                }
            }

            is DraftMeasurement.Distance -> {
                val target = d.previewTarget
                if (target != null) {
                    val dist = d.cameraPos.distanceTo(target)
                    val lift = (dist * 0.065f).coerceIn(0.05f, 0.35f)
                    project(target + Vec3(0f, lift, 0f))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_dist",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatDistanceShort(dist, unit),
                                isLivePreview = true
                            )
                        )
                    }
                }
            }

            is DraftMeasurement.Angle -> {
                val v = d.vertex
                val p = d.previewPoint
                if (v != null && p != null && v.distanceTo(p) > 0.005f) {
                    val tmp = ArMeasurement.Angle(pointA = d.pointA, vertex = v, pointC = p)
                    val pos = GeometryEngine.angleLabelPosition(d.pointA, v, p)
                    project(pos)?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_angle",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatAngle(tmp.angleDegrees),
                                isLivePreview = true
                            )
                        )
                    }
                } else if (v == null && p != null && d.pointA.distanceTo(p) > 0.005f) {
                    project(d.pointA.midpoint(p))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_angle_leg1",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(d.pointA.distanceTo(p), unit),
                                isLivePreview = true
                            )
                        )
                    }
                }
            }

            is DraftMeasurement.Polygon -> {
                for (i in 0 until d.vertices.size - 1) {
                    val a = d.vertices[i]
                    val b = d.vertices[i + 1]
                    project(a.midpoint(b))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_poly_$i",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(a.distanceTo(b), unit)
                            )
                        )
                    }
                }
                val p = d.previewPoint
                if (p != null && d.vertices.isNotEmpty() && d.vertices.last().distanceTo(p) > 0.005f) {
                    project(d.vertices.last().midpoint(p))?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_poly_live",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(d.vertices.last().distanceTo(p), unit),
                                isLivePreview = true
                            )
                        )
                    }
                }
            }

            is DraftMeasurement.Cube -> {
                val w = d.widthVec ?: d.previewWidthVec
                val dp = d.depthVec ?: d.previewDepthVec
                val h = d.previewHeight
                if (w != null && dp != null && h != null && abs(h) > 0.005f) {
                    val tmp = ArMeasurement.Cube(
                        origin = d.origin,
                        widthVec = w,
                        depthVec = dp,
                        height = h
                    )
                    project(tmp.center())?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_cube",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = "",
                                stackedLines = listOf(
                                    "${UnitFormatter.formatLength(tmp.widthMeters, unit)} × ${UnitFormatter.formatLength(tmp.depthMeters, unit)}" to BadgeStyle.YELLOW_PRIMARY,
                                    "H=${UnitFormatter.formatLength(tmp.heightMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "S=${UnitFormatter.formatArea(tmp.baseAreaSqMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "V=${UnitFormatter.formatVolume(tmp.volumeCubicMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY
                                ),
                                isLivePreview = true
                            )
                        )
                    }
                } else if (w != null && dp != null && dp.length() > 0.005f) {
                    val mid = d.origin + w + dp * 0.5f
                    project(mid)?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_cube_d",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(dp.length(), unit),
                                isLivePreview = true
                            )
                        )
                    }
                } else if (w != null && w.length() > 0.005f) {
                    project(d.origin + w * 0.5f)?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_cube_w",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = UnitFormatter.formatLength(w.length(), unit),
                                isLivePreview = true
                            )
                        )
                    }
                }
            }

            is DraftMeasurement.Cylinder -> {
                val r = d.radius ?: d.previewRadius
                val h = d.previewHeight
                if (r != null && r > 0.005f && h != null && abs(h) > 0.005f) {
                    val tmp = ArMeasurement.Cylinder(center = d.center, radius = r, height = h)
                    val midY = d.center.y + h * 0.55f
                    val sp = projectFirstVisible(
                        Vec3(d.center.x + r * 0.85f, midY, d.center.z),
                        Vec3(d.center.x, midY, d.center.z),
                        Vec3(d.center.x - r * 0.85f, midY, d.center.z)
                    )
                    sp?.let { pt ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_cyl",
                                screenX = pt.x,
                                screenY = pt.y,
                                text = "",
                                stackedLines = listOf(
                                    UnitFormatter.formatLength(tmp.radiusMeters, unit) to BadgeStyle.YELLOW_PRIMARY,
                                    "H=${UnitFormatter.formatLength(tmp.heightMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "S=${UnitFormatter.formatArea(tmp.baseAreaSqMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "V=${UnitFormatter.formatVolume(tmp.volumeCubicMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY,
                                    "P=${UnitFormatter.formatLength(tmp.perimeterMeters, unit)}" to BadgeStyle.PURPLE_SECONDARY
                                ),
                                isLivePreview = true
                            )
                        )
                    }
                } else if (r != null && r > 0.005f) {
                    projectFirstVisible(
                        d.center + Vec3(0f, 0.02f, 0f),
                        d.center + Vec3(r, 0.02f, 0f)
                    )?.let { sp ->
                        badges.add(
                            ScreenBadge(
                                id = "draft_cyl_r",
                                screenX = sp.x,
                                screenY = sp.y,
                                text = "r=${UnitFormatter.formatLength(r, unit)}",
                                isLivePreview = true
                            )
                        )
                    }
                }
            }
        }

        return badges
    }
}

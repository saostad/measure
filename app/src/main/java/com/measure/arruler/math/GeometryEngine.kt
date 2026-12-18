package com.measure.arruler.math

import com.measure.arruler.model.ScreenPoint
import com.measure.arruler.model.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object GeometryEngine {

    /**
     * Double-precision Euclidean distance between two 3D points.
     */
    fun distanceDouble(a: Vec3, b: Vec3): Double {
        val dx = (a.x - b.x).toDouble()
        val dy = (a.y - b.y).toDouble()
        val dz = (a.z - b.z).toDouble()
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /**
     * Numerically stable 3D angle in degrees [0, 180] at [vertex] between [pointA] and [pointC],
     * using atan2(||u1 x u2||, u1 . u2) in Double precision to avoid acos singularities near 0/180.
     */
    fun angleDegreesDouble(pointA: Vec3, vertex: Vec3, pointC: Vec3): Double {
        val ax = (pointA.x - vertex.x).toDouble()
        val ay = (pointA.y - vertex.y).toDouble()
        val az = (pointA.z - vertex.z).toDouble()
        val cx = (pointC.x - vertex.x).toDouble()
        val cy = (pointC.y - vertex.y).toDouble()
        val cz = (pointC.z - vertex.z).toDouble()

        val lenA = sqrt(ax * ax + ay * ay + az * az)
        val lenC = sqrt(cx * cx + cy * cy + cz * cz)
        if (lenA < 1e-7 || lenC < 1e-7) return 0.0

        val u1x = ax / lenA; val u1y = ay / lenA; val u1z = az / lenA
        val u2x = cx / lenC; val u2y = cy / lenC; val u2z = cz / lenC

        val dot = (u1x * u2x + u1y * u2y + u1z * u2z).coerceIn(-1.0, 1.0)
        val crossX = u1y * u2z - u1z * u2y
        val crossY = u1z * u2x - u1x * u2z
        val crossZ = u1x * u2y - u1y * u2x
        val crossLen = sqrt(crossX * crossX + crossY * crossY + crossZ * crossZ)

        return Math.toDegrees(atan2(crossLen, dot))
    }

    /**
     * Finds the point on the vertical axis passing through [lineBase] closest to the camera ray
     * ([rayOrigin], [rayDir]) in Double precision. Works accurately for both upward and downward
     * vertical measurements into open air (people, doorways, cabinets).
     */
    fun closestPointOnVerticalLine(
        lineBase: Vec3,
        rayOrigin: Vec3,
        rayDir: Vec3
    ): Vec3 {
        val dLen = sqrt(
            rayDir.x.toDouble() * rayDir.x +
                rayDir.y.toDouble() * rayDir.y +
                rayDir.z.toDouble() * rayDir.z
        )
        if (dLen < 1e-7) return lineBase

        val dx = rayDir.x / dLen
        val dy = rayDir.y / dLen
        val dz = rayDir.z / dLen

        val wx = (lineBase.x - rayOrigin.x).toDouble()
        val wy = (lineBase.y - rayOrigin.y).toDouble()
        val wz = (lineBase.z - rayOrigin.z).toDouble()

        val denom = 1.0 - dy * dy
        if (denom < 1e-4) return lineBase

        val e = wx * dx + wy * dy + wz * dz
        val s = (e - wy * dy) / denom
        if (s < 0.05) return lineBase

        val t = ((dy * e - wy) / denom).coerceIn(-15.0, 15.0)
        return Vec3(lineBase.x, (lineBase.y + t).toFloat(), lineBase.z)
    }

    /**
     * Among several candidate vertical base corners (e.g. the 4 corners of a Cube base), picks
     * the vertical axis whose horizontal offset from the camera ray is smallest (minimum angular
     * parallax), preventing foreshortening error when aiming at the top of a 3D box.
     */
    fun bestVerticalBaseForRay(
        candidates: List<Vec3>,
        rayOrigin: Vec3,
        rayDir: Vec3
    ): Vec3 {
        if (candidates.isEmpty()) return Vec3.ZERO
        val d = rayDir.normalized()
        var best = candidates[0]
        var bestPerpDist = Float.MAX_VALUE
        for (c in candidates) {
            val topOnAxis = closestPointOnVerticalLine(c, rayOrigin, d)
            val toPt = topOnAxis - rayOrigin
            val proj = toPt.dot(d)
            if (proj <= 0.05f) continue
            val closestOnRay = rayOrigin + d * proj
            val perpDist = topOnAxis.distanceTo(closestOnRay)
            if (perpDist < bestPerpDist) {
                bestPerpDist = perpDist
                best = c
            }
        }
        return best
    }

    /**
     * Intersects a ray with the horizontal plane y = [planeY].
     * Guards against grazing-angle explosions by requiring |rayDir.y| >= [minSlopeY].
     */
    fun intersectHorizontalPlane(
        planeY: Float,
        rayOrigin: Vec3,
        rayDir: Vec3,
        minSlopeY: Float = 0.08f,
        maxDistanceMeters: Float = 15f
    ): Vec3? {
        if (abs(rayDir.y) < minSlopeY) return null
        val t = (planeY - rayOrigin.y) / rayDir.y
        if (t <= 0.05f || t > maxDistanceMeters) return null
        return rayOrigin + rayDir * t
    }

    /**
     * Resolves a horizontal-plane point at y = [planeY] for Cube base or Cylinder radius:
     * uses the direct surface/depth [hitPoint] when it lies near the plane (prevents grazing-angle
     * blowups when measuring tabletop objects at eye level!), otherwise falls back to ray-plane intersection.
     */
    fun resolveHorizontalPlanePoint(
        planeY: Float,
        anchorOnPlane: Vec3,
        hitPoint: Vec3?,
        rayOrigin: Vec3,
        rayDir: Vec3
    ): Vec3? {
        if (hitPoint != null &&
            abs(hitPoint.y - planeY) <= 0.35f &&
            hitPoint.horizontalDistanceTo(anchorOnPlane) <= 6.0f
        ) {
            return Vec3(hitPoint.x, planeY, hitPoint.z)
        }
        return intersectHorizontalPlane(planeY, rayOrigin, rayDir)
            ?: hitPoint?.let { Vec3(it.x, planeY, it.z) }
    }

    /**
     * Given a cube base edge [widthVec] (in XZ plane) and a target point [target], computes the
     * perpendicular horizontal depth vector starting from [origin].
     */
    fun perpendicularHorizontalDepth(
        origin: Vec3,
        widthVec: Vec3,
        target: Vec3
    ): Vec3 {
        val horizontalWidth = Vec3(widthVec.x, 0f, widthVec.z)
        val wLen = horizontalWidth.length()
        if (wLen < 1e-4f) return Vec3.ZERO
        val wDir = horizontalWidth / wLen
        val perpDir = Vec3(-wDir.z, 0f, wDir.x)
        val delta = Vec3(target.x - origin.x, 0f, target.z - origin.z)
        val signedDepth = delta.dot(perpDir)
        return perpDir * signedDepth
    }

    /**
     * Computes exact area of a 3D planar simple polygon (convex OR concave, horizontal floor OR
     * vertical wall OR tilted plane) by computing the Newell best-fit plane normal, projecting
     * vertices into the 2D plane basis, and applying the Double-precision 2D Shoelace formula.
     */
    fun polygonArea3D(vertices: List<Vec3>): Double {
        if (vertices.size < 3) return 0.0
        val projected = projectPolygonToBestFit2D(vertices) ?: return 0.0
        var sum = 0.0
        val n = projected.size
        for (i in 0 until n) {
            val (x1, y1) = projected[i]
            val (x2, y2) = projected[(i + 1) % n]
            sum += (x1 * y2 - x2 * y1)
        }
        return abs(sum) * 0.5
    }

    /**
     * Triangulates any simple 3D polygon (convex OR concave L-shaped / U-shaped rooms!) using
     * 2D Ear-Clipping on its best-fit Newell plane. Returns triangles as triples of original 3D vertices.
     */
    fun triangulatePolygon3D(vertices: List<Vec3>): List<Triple<Vec3, Vec3, Vec3>> {
        if (vertices.size < 3) return emptyList()
        if (vertices.size == 3) return listOf(Triple(vertices[0], vertices[1], vertices[2]))

        val pts2D = projectPolygonToBestFit2D(vertices)
            ?: return fanFallback(vertices)

        // Ensure counter-clockwise winding in 2D
        var signedArea2 = 0.0
        for (i in pts2D.indices) {
            val (x1, y1) = pts2D[i]
            val (x2, y2) = pts2D[(i + 1) % pts2D.size]
            signedArea2 += (x1 * y2 - x2 * y1)
        }
        val indices = if (signedArea2 >= 0.0) {
            vertices.indices.toMutableList()
        } else {
            vertices.indices.reversed().toMutableList()
        }

        val triangles = mutableListOf<Triple<Vec3, Vec3, Vec3>>()
        var guard = indices.size * indices.size

        while (indices.size > 3 && guard-- > 0) {
            var earFound = false
            val m = indices.size
            for (i in 0 until m) {
                val prevIdx = indices[(i - 1 + m) % m]
                val currIdx = indices[i]
                val nextIdx = indices[(i + 1) % m]

                val a = pts2D[prevIdx]
                val b = pts2D[currIdx]
                val c = pts2D[nextIdx]

                // Must be a convex vertex (positive cross product in CCW)
                if (cross2D(a, b, c) <= 1e-9) continue

                // Must not contain any other vertex inside triangle (a, b, c)
                var containsOther = false
                for (j in 0 until m) {
                    val testIdx = indices[j]
                    if (testIdx == prevIdx || testIdx == currIdx || testIdx == nextIdx) continue
                    if (pointInTriangle2D(pts2D[testIdx], a, b, c)) {
                        containsOther = true
                        break
                    }
                }
                if (!containsOther) {
                    triangles.add(Triple(vertices[prevIdx], vertices[currIdx], vertices[nextIdx]))
                    indices.removeAt(i)
                    earFound = true
                    break
                }
            }
            if (!earFound) break
        }

        if (indices.size == 3) {
            triangles.add(Triple(vertices[indices[0]], vertices[indices[1]], vertices[indices[2]]))
        }
        return if (triangles.isEmpty()) fanFallback(vertices) else triangles
    }

    private fun fanFallback(vertices: List<Vec3>): List<Triple<Vec3, Vec3, Vec3>> {
        val out = mutableListOf<Triple<Vec3, Vec3, Vec3>>()
        for (i in 1 until vertices.size - 1) {
            out.add(Triple(vertices[0], vertices[i], vertices[i + 1]))
        }
        return out
    }

    private fun projectPolygonToBestFit2D(vertices: List<Vec3>): List<Pair<Double, Double>>? {
        val n = vertices.size
        if (n < 3) return null

        var cx = 0.0; var cy = 0.0; var cz = 0.0
        for (v in vertices) {
            cx += v.x; cy += v.y; cz += v.z
        }
        cx /= n; cy /= n; cz /= n

        // Newell normal
        var nx = 0.0; var ny = 0.0; var nz = 0.0
        for (i in 0 until n) {
            val cur = vertices[i]
            val nxt = vertices[(i + 1) % n]
            nx += (cur.y - nxt.y).toDouble() * (cur.z + nxt.z).toDouble()
            ny += (cur.z - nxt.z).toDouble() * (cur.x + nxt.x).toDouble()
            nz += (cur.x - nxt.x).toDouble() * (cur.y + nxt.y).toDouble()
        }
        val nLen = sqrt(nx * nx + ny * ny + nz * nz)
        if (nLen < 1e-9) return null
        nx /= nLen; ny /= nLen; nz /= nLen

        // Construct orthonormal basis (u, v) perpendicular to normal n
        val refX = if (abs(ny) < 0.9) 0.0 else 1.0
        val refY = if (abs(ny) < 0.9) 1.0 else 0.0
        val refZ = 0.0
        var ux = refY * nz - refZ * ny
        var uy = refZ * nx - refX * nz
        var uz = refX * ny - refY * nx
        val uLen = sqrt(ux * ux + uy * uy + uz * uz)
        if (uLen < 1e-9) return null
        ux /= uLen; uy /= uLen; uz /= uLen

        val vx = ny * uz - nz * uy
        val vy = nz * ux - nx * uz
        val vz = nx * uy - ny * ux

        return vertices.map { p ->
            val dx = p.x - cx
            val dy = p.y - cy
            val dz = p.z - cz
            val u = dx * ux + dy * uy + dz * uz
            val v = dx * vx + dy * vy + dz * vz
            u to v
        }
    }

    private fun cross2D(a: Pair<Double, Double>, b: Pair<Double, Double>, c: Pair<Double, Double>): Double =
        (b.first - a.first) * (c.second - a.second) - (b.second - a.second) * (c.first - a.first)

    private fun pointInTriangle2D(
        p: Pair<Double, Double>,
        a: Pair<Double, Double>,
        b: Pair<Double, Double>,
        c: Pair<Double, Double>
    ): Boolean {
        val c1 = cross2D(a, b, p)
        val c2 = cross2D(b, c, p)
        val c3 = cross2D(c, a, p)
        val hasNeg = (c1 < -1e-9) || (c2 < -1e-9) || (c3 < -1e-9)
        val hasPos = (c1 > 1e-9) || (c2 > 1e-9) || (c3 > 1e-9)
        return !(hasNeg && hasPos)
    }

    /**
     * Generates 3D polyline points for the angle arc at [vertex] between [pointA] and [pointC].
     */
    fun buildAngleArc(
        pointA: Vec3,
        vertex: Vec3,
        pointC: Vec3,
        segments: Int = 20
    ): List<Vec3> {
        val v1 = pointA - vertex
        val v2 = pointC - vertex
        val len1 = v1.length()
        val len2 = v2.length()
        if (len1 < 1e-4f || len2 < 1e-4f) return emptyList()

        val u1 = v1 / len1
        val u2 = v2 / len2
        val cosTheta = u1.dot(u2).coerceIn(-1f, 1f)
        val totalAngle = Math.toRadians(angleDegreesDouble(pointA, vertex, pointC)).toFloat()
        if (totalAngle < 1e-3f) return emptyList()

        val radius = min(min(len1, len2) * 0.28f, 0.16f).coerceAtLeast(0.02f)

        val proj = u2 - u1 * cosTheta
        val projLen = proj.length()
        if (projLen < 1e-4f) return emptyList()
        val ortho = proj / projLen

        val points = ArrayList<Vec3>(segments + 1)
        for (i in 0..segments) {
            val frac = i.toFloat() / segments.toFloat()
            val theta = totalAngle * frac
            val dir = u1 * cos(theta) + ortho * sin(theta)
            points.add(vertex + dir * radius)
        }
        return points
    }

    fun angleLabelPosition(pointA: Vec3, vertex: Vec3, pointC: Vec3): Vec3 {
        val v1 = pointA - vertex
        val v2 = pointC - vertex
        val minLeg = min(v1.length(), v2.length())
        val bisector = (v1.normalized() + v2.normalized()).normalized()
        if (bisector.lengthSquared() < 1e-4f) return vertex + Vec3(0f, 0.06f, 0f)
        val offset = min(minLeg * 0.38f, 0.22f).coerceAtLeast(0.05f)
        return vertex + bisector * offset
    }

    fun buildHorizontalCircle(
        center: Vec3,
        radius: Float,
        segments: Int = 40
    ): List<Vec3> {
        if (radius <= 1e-4f) return emptyList()
        val pts = ArrayList<Vec3>(segments)
        for (i in 0 until segments) {
            val angle = (2.0 * PI * i / segments).toFloat()
            pts.add(
                Vec3(
                    center.x + radius * cos(angle),
                    center.y,
                    center.z + radius * sin(angle)
                )
            )
        }
        return pts
    }

    fun projectWorldToScreen(
        world: Vec3,
        viewProj: FloatArray,
        viewportWidth: Int,
        viewportHeight: Int
    ): ScreenPoint? {
        if (viewProj.size < 16 || viewportWidth <= 0 || viewportHeight <= 0) return null

        val cx = viewProj[0] * world.x + viewProj[4] * world.y + viewProj[8] * world.z + viewProj[12]
        val cy = viewProj[1] * world.x + viewProj[5] * world.y + viewProj[9] * world.z + viewProj[13]
        val cz = viewProj[2] * world.x + viewProj[6] * world.y + viewProj[10] * world.z + viewProj[14]
        val cw = viewProj[3] * world.x + viewProj[7] * world.y + viewProj[11] * world.z + viewProj[15]

        if (cw <= 0.001f) return null
        val ndcZ = cz / cw
        if (ndcZ < -1.0f || ndcZ > 1.0f) return null

        val ndcX = cx / cw
        val ndcY = cy / cw
        if (ndcX < -1.6f || ndcX > 1.6f || ndcY < -1.6f || ndcY > 1.6f) return null

        val screenX = (ndcX + 1f) * 0.5f * viewportWidth
        val screenY = (1f - ndcY) * 0.5f * viewportHeight
        return ScreenPoint(screenX, screenY)
    }

    fun snapToExisting(
        candidate: Vec3,
        existingPoints: List<Vec3>,
        snapRadiusMeters: Float = 0.035f
    ): Vec3 {
        var best: Vec3? = null
        var bestDist = snapRadiusMeters
        for (pt in existingPoints) {
            val d = candidate.distanceTo(pt)
            if (d < bestDist) {
                bestDist = d
                best = pt
            }
        }
        return best ?: candidate
    }
}

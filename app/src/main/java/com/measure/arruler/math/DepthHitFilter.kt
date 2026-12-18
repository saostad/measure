package com.measure.arruler.math

import com.measure.arruler.model.Vec3
import kotlin.math.abs

/**
 * Spatial and temporal depth denoising + plane/depth fusion for high-precision ARCore Depth API
 * and real RGB-D sensors.
 */
object DepthHitFilter {

    /**
     * Given a set of candidate 3D hit samples taken in a small screen-space cross kernel around
     * the center reticle (e.g., center + 4 neighbors), rejects depth spikes/outliers by taking
     * the spatial median distance along the camera ray and returning the corresponding 3D point.
     */
    fun spatialMedianPoint(
        samples: List<Vec3>,
        cameraPos: Vec3,
        centerRayDir: Vec3
    ): Vec3? {
        if (samples.isEmpty()) return null
        if (samples.size == 1) return samples[0]

        val dir = centerRayDir.normalized()
        val projectedDepths = samples.map { (it - cameraPos).dot(dir) }
            .filter { it > 0.05f && it < 30f }
            .sorted()

        if (projectedDepths.isEmpty()) return null

        val medianDepth = if (projectedDepths.size % 2 == 1) {
            projectedDepths[projectedDepths.size / 2]
        } else {
            val mid = projectedDepths.size / 2
            (projectedDepths[mid - 1] + projectedDepths[mid]) * 0.5f
        }

        // Also reject severe outliers (> 5cm from median) and average inliers for sub-mm smoothness
        val inliers = projectedDepths.filter { abs(it - medianDepth) <= 0.05f }
        val refinedDepth = if (inliers.isNotEmpty()) {
            inliers.sum() / inliers.size.toFloat()
        } else {
            medianDepth
        }

        return cameraPos + dir * refinedDepth
    }

    /**
     * Fuses a RANSAC-smoothed ARCore Plane hit with a Depth API DepthPoint hit.
     * - If the DepthPoint hit is meaningfully closer (> 4cm in front of the plane), the user is
     *   aiming at a foreground 3D object (chair, pot, cabinet) in front of the floor/wall -> use DepthPoint.
     * - If they agree within 4cm or the Plane is closer, prefer the Plane hit (virtually zero jitter).
     */
    fun fusePlaneAndDepthHit(
        cameraPos: Vec3,
        planeHit: Vec3?,
        depthHit: Vec3?,
        foregroundThresholdMeters: Float = 0.04f
    ): Pair<Vec3, Boolean>? {
        if (planeHit == null && depthHit == null) return null
        if (planeHit != null && depthHit == null) return planeHit to true
        if (planeHit == null && depthHit != null) return depthHit to false

        val planeDist = cameraPos.distanceTo(planeHit!!)
        val depthDist = cameraPos.distanceTo(depthHit!!)
        return if (depthDist < planeDist - foregroundThresholdMeters) {
            depthHit to false
        } else {
            planeHit to true
        }
    }

    /**
     * Adaptive temporal smoother: filters out sub-centimeter sensor jitter while snapping
     * immediately on intentional pan/depth jumps (> 4.5cm) with zero lag.
     */
    class AdaptiveSmoother(
        private val jumpThresholdMeters: Float = 0.045f,
        private val minAlpha: Float = 0.30f,
        private val maxAlpha: Float = 0.72f
    ) {
        private var current: Vec3? = null

        fun reset() {
            current = null
        }

        fun filter(raw: Vec3?): Vec3? {
            if (raw == null) return null
            val prev = current
            if (prev == null) {
                current = raw
                return raw
            }
            val dist = prev.distanceTo(raw)
            if (dist >= jumpThresholdMeters) {
                current = raw
                return raw
            }
            val ratio = (dist / jumpThresholdMeters).coerceIn(0f, 1f)
            val alpha = minAlpha + (maxAlpha - minAlpha) * ratio
            val next = prev * (1f - alpha) + raw * alpha
            current = next
            return next
        }
    }
}

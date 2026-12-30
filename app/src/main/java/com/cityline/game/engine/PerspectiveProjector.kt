package com.cityline.game.engine

import com.cityline.game.model.ProjectedPoint
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin 3D -> 2.5D perspective camera projector.
 * Adapts to any portrait aspect ratio so the city avenue fills ~74% width at the runner's plane
 * while buildings line both sidewalks cleanly.
 */
class PerspectiveProjector {

    companion object {
        const val PLAYER_Z = 3.2f
        const val NEAR_Z = 0.45f
        const val FAR_Z = 90f
        const val HORIZON_RATIO = 0.345f
        const val PLAYER_GROUND_RATIO = 0.785f
    }

    var viewportWidth: Float = 1080f
        private set
    var viewportHeight: Float = 2400f
        private set

    var horizonY: Float = viewportHeight * HORIZON_RATIO
        private set

    private var focalLength: Float = 1280f
    private var baseCamY: Float = 2.45f

    var camX: Float = 0f
    var camY: Float = baseCamY
    var rollRad: Float = 0f
    var shakeX: Float = 0f
    var shakeY: Float = 0f

    fun configure(width: Float, height: Float) {
        if (width <= 1f || height <= 1f) return
        viewportWidth = width
        viewportHeight = height
        horizonY = height * HORIZON_RATIO
        // Street half-width (1.0 world unit) spans 37% of viewport width at PLAYER_Z
        val scaleAtPlayer = width * 0.37f
        focalLength = scaleAtPlayer * PLAYER_Z
        baseCamY = ((PLAYER_GROUND_RATIO - HORIZON_RATIO) * height) / scaleAtPlayer
        camY = baseCamY
    }

    fun updateCamera(
        playerX: Float,
        playerY: Float,
        bankAngle: Float,
        shakeOffsetX: Float,
        shakeOffsetY: Float
    ) {
        camX = playerX * 0.32f
        camY = baseCamY + playerY * 0.34f
        rollRad = -bankAngle * 0.036f
        shakeX = shakeOffsetX
        shakeY = shakeOffsetY
    }

    fun project(wx: Float, wy: Float, wz: Float): ProjectedPoint {
        if (wz <= NEAR_Z) return ProjectedPoint(0f, 0f, 0f, visible = false)
        val scale = focalLength / wz
        val rawX = (wx - camX) * scale
        val rawY = (camY - wy) * scale
        val cx = viewportWidth * 0.5f + shakeX
        val cy = horizonY + shakeY

        if (rollRad == 0f) {
            return ProjectedPoint(cx + rawX, cy + rawY, scale, true)
        }
        val c = cos(rollRad)
        val s = sin(rollRad)
        return ProjectedPoint(
            sx = cx + rawX * c - rawY * s,
            sy = cy + rawX * s + rawY * c,
            scale = scale,
            visible = true
        )
    }

    fun screenDxToWorldDx(dxPixels: Float): Float {
        val scaleAtPlayer = (viewportWidth * 0.37f).coerceAtLeast(1f)
        return (dxPixels / scaleAtPlayer) * 1.18f
    }
}

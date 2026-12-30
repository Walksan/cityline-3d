package com.cityline.game.model

/**
 * 3D world-space vector.
 * Keeping simulation in 3D coordinates ensures future 3D renderer migration
 * only replaces the renderer layer without touching physics or gameplay.
 */
data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
)

data class ProjectedPoint(
    val sx: Float,
    val sy: Float,
    val scale: Float,
    val visible: Boolean
)

package com.cityline.game.gl

import java.nio.ByteBuffer

object NativeEngineBridge {
    init {
        System.loadLibrary("cityline_native")
    }

    @JvmStatic
    external fun nativeCreate(): Long

    @JvmStatic
    external fun nativeDestroy(handle: Long)

    @JvmStatic
    external fun nativeSurfaceCreated(handle: Long)

    @JvmStatic
    external fun nativeSurfaceChanged(handle: Long, width: Int, height: Int)

    @JvmStatic
    external fun nativeUploadTexture(
        handle: Long,
        slot: Int,
        channelKind: Int,
        width: Int,
        height: Int,
        rgbaBuffer: ByteBuffer
    )

    @JvmStatic
    external fun nativeEmitBurst(
        handle: Long,
        kind: Int,
        x: Float,
        y: Float,
        z: Float,
        colA: Int,
        colB: Int
    )

    @JvmStatic
    external fun nativeEmitPhysicsImpact(
        handle: Long,
        kind: Int,
        x: Float,
        y: Float,
        z: Float,
        vx: Float,
        vy: Float,
        vz: Float,
        colA: Int,
        colB: Int
    )

    @JvmStatic
    external fun nativeRenderFrame(
        handle: Long,
        header: FloatArray,
        palette: IntArray,
        buildings: FloatArray,
        bCount: Int,
        props: FloatArray,
        pCount: Int,
        obstacles: FloatArray,
        oCount: Int,
        coins: FloatArray,
        cCount: Int,
        powerUps: FloatArray,
        puCount: Int,
        ramps: FloatArray,
        rCount: Int,
        rings: FloatArray,
        ringCount: Int,
        outGateProj: FloatArray
    ): Int
}

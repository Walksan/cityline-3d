package com.cityline.game.gl

/**
 * JNI bridge to the native C++20 OpenGL ES 3.0 multi-pass HDR Bloom & 600-particle engine
 * compiled into libcityline_native.so.
 */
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
        outGateProj: FloatArray
    ): Int
}

#include <jni.h>
#include "native_renderer.hpp"

using cityline::NativeCityRenderer;

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeCreate(JNIEnv*, jclass) {
    auto* renderer = new NativeCityRenderer();
    return reinterpret_cast<jlong>(renderer);
}

JNIEXPORT void JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (renderer) {
        renderer->destroy();
        delete renderer;
    }
}

JNIEXPORT void JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeSurfaceCreated(JNIEnv*, jclass, jlong handle) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (renderer) renderer->onSurfaceCreated();
}

JNIEXPORT void JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeSurfaceChanged(JNIEnv*, jclass, jlong handle, jint w, jint h) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (renderer) renderer->onSurfaceChanged(w, h);
}

JNIEXPORT void JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeUploadTexture(
    JNIEnv* env, jclass, jlong handle,
    jint slot, jint channelKind, jint width, jint height,
    jobject directBuffer
) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (!renderer || !directBuffer) return;
    auto* pixels = static_cast<const uint8_t*>(env->GetDirectBufferAddress(directBuffer));
    if (pixels) {
        renderer->uploadTexture(slot, channelKind, width, height, pixels);
    }
}

JNIEXPORT void JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeEmitBurst(
    JNIEnv*, jclass, jlong handle, jint kind, jfloat x, jfloat y, jfloat z, jint colA, jint colB
) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (renderer) renderer->emitEventBurst(kind, x, y, z, colA, colB);
}

JNIEXPORT void JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeEmitPhysicsImpact(
    JNIEnv*, jclass, jlong handle, jint kind,
    jfloat x, jfloat y, jfloat z,
    jfloat vx, jfloat vy, jfloat vz,
    jint colA, jint colB
) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (renderer) renderer->emitPhysicsImpact(kind, x, y, z, vx, vy, vz, colA, colB);
}

JNIEXPORT jint JNICALL
Java_com_cityline_game_gl_NativeEngineBridge_nativeRenderFrame(
    JNIEnv* env, jclass, jlong handle,
    jfloatArray jHeader,
    jintArray jPalette,
    jfloatArray jBuildings, jint bCount,
    jfloatArray jProps, jint pCount,
    jfloatArray jObstacles, jint oCount,
    jfloatArray jCoins, jint cCount,
    jfloatArray jPowerUps, jint puCount,
    jfloatArray jRamps, jint rCount,
    jfloatArray jRings, jint ringCount,
    jfloatArray jOutGateProj
) {
    auto* renderer = reinterpret_cast<NativeCityRenderer*>(handle);
    if (!renderer) return 0;

    jfloat* header = env->GetFloatArrayElements(jHeader, nullptr);
    jint* palette = env->GetIntArrayElements(jPalette, nullptr);
    jfloat* buildings = env->GetFloatArrayElements(jBuildings, nullptr);
    jfloat* props = env->GetFloatArrayElements(jProps, nullptr);
    jfloat* obstacles = env->GetFloatArrayElements(jObstacles, nullptr);
    jfloat* coins = env->GetFloatArrayElements(jCoins, nullptr);
    jfloat* powerUps = env->GetFloatArrayElements(jPowerUps, nullptr);
    jfloat* ramps = env->GetFloatArrayElements(jRamps, nullptr);
    jfloat* rings = env->GetFloatArrayElements(jRings, nullptr);
    jfloat* outGateProj = env->GetFloatArrayElements(jOutGateProj, nullptr);

    renderer->renderFrame(
        header, palette,
        buildings, bCount,
        props, pCount,
        obstacles, oCount,
        coins, cCount,
        powerUps, puCount,
        ramps, rCount,
        rings, ringCount,
        outGateProj
    );

    env->ReleaseFloatArrayElements(jHeader, header, JNI_ABORT);
    env->ReleaseIntArrayElements(jPalette, palette, JNI_ABORT);
    env->ReleaseFloatArrayElements(jBuildings, buildings, JNI_ABORT);
    env->ReleaseFloatArrayElements(jProps, props, JNI_ABORT);
    env->ReleaseFloatArrayElements(jObstacles, obstacles, JNI_ABORT);
    env->ReleaseFloatArrayElements(jCoins, coins, JNI_ABORT);
    env->ReleaseFloatArrayElements(jPowerUps, powerUps, JNI_ABORT);
    env->ReleaseFloatArrayElements(jRamps, ramps, JNI_ABORT);
    env->ReleaseFloatArrayElements(jRings, rings, JNI_ABORT);
    env->ReleaseFloatArrayElements(jOutGateProj, outGateProj, 0);

    return renderer->activeParticleCount();
}

} // extern "C"

package com.cityline.game.gl

import android.opengl.GLSurfaceView
import com.cityline.game.engine.GameEngine
import com.cityline.game.engine.PerspectiveProjector
import com.cityline.game.model.GamePhase
import com.cityline.game.model.HudSnapshot
import com.cityline.game.model.ProjectedGateSign
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Zero-allocation Kotlin-to-C++20 GL renderer adapter.
 * Packs the live 3D simulation state into pre-allocated flat arrays and delegates
 * all OpenGL ES 3.0 geometry, multi-pass HDR Bloom, ACES filmic tone mapping,
 * dynamic reflections, and 600-particle physics to libcityline_native.so!
 */
class City3DRenderer(
    private val engine: GameEngine,
    private val onHudSnapshot: (HudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private var nativeHandle: Long = 0L

    // Pre-allocated flat transfer buffers (zero per-frame GC churn!)
    private val headerBuf = FloatArray(32)
    private val paletteBuf = IntArray(25)
    private val buildingsBuf = FloatArray(64 * 7)
    private val propsBuf = FloatArray(64 * 3)
    private val obstaclesBuf = FloatArray(48 * 9)
    private val coinsBuf = FloatArray(96 * 5)
    private val powerUpsBuf = FloatArray(16 * 5)
    private val outGateProj = FloatArray(9)

    private var lastFrameNanos = 0L
    private var fpsFrameCount = 0
    private var fpsAccumSec = 0f
    private var lastPublishedHud: HudSnapshot? = null
    private var hudPublishTimer = 0f

    private var prevRunCoins = 0
    private var prevPuzzles = 0
    private var prevShield = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        if (nativeHandle == 0L) {
            nativeHandle = NativeEngineBridge.nativeCreate()
        }
        NativeEngineBridge.nativeSurfaceCreated(nativeHandle)
        lastFrameNanos = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (nativeHandle != 0L) {
            NativeEngineBridge.nativeSurfaceChanged(nativeHandle, width.coerceAtLeast(1), height.coerceAtLeast(1))
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (nativeHandle == 0L) return

        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 1f / 60f else ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        lastFrameNanos = now

        fpsFrameCount++
        fpsAccumSec += dt
        if (fpsAccumSec >= 0.45f) {
            engine.liveFps = (fpsFrameCount / fpsAccumSec).toInt().coerceIn(1, 144)
            fpsFrameCount = 0
            fpsAccumSec = 0f
        }

        engine.update(dt)

        // Trigger rich native C++ 3D particle explosions on key gameplay beats!
        val p = engine.player
        val pal = engine.currentPalette
        if (engine.runCoins > prevRunCoins) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 0, p.x, p.y + 0.30f, PerspectiveProjector.PLAYER_Z, 0xFFFFD43B.toInt(), 0xFFFFF5CC.toInt())
        }
        if (engine.puzzlesSolved > prevPuzzles) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 2, 0f, 0.9f, PerspectiveProjector.PLAYER_Z + 3f, 0xFFFFB703.toInt(), 0xFF2EC4B6.toInt())
        }
        if (p.shieldCount < prevShield && engine.phase == GamePhase.PLAYING) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 1, p.x, p.y + 0.4f, PerspectiveProjector.PLAYER_Z, pal.vehicleBodyA, pal.barricadeYellow)
        }
        prevRunCoins = engine.runCoins
        prevPuzzles = engine.puzzlesSolved
        prevShield = p.shieldCount

        // Pack header (32 floats)
        val tGate = engine.activeTransitGate
        val bGate = engine.activeBorderGate
        headerBuf[0] = dt
        headerBuf[1] = engine.worldTime
        headerBuf[2] = engine.roadScroll
        headerBuf[3] = engine.speed
        headerBuf[4] = p.x
        headerBuf[5] = p.y
        headerBuf[6] = PerspectiveProjector.PLAYER_Z
        headerBuf[7] = p.bankAngle
        headerBuf[8] = p.pitchAngle
        headerBuf[9] = p.hoverPhase
        headerBuf[10] = if (p.isSliding) 1f else 0f
        headerBuf[11] = p.shieldCount.toFloat()
        headerBuf[12] = if (p.hasTurbo) 1f else 0f
        headerBuf[13] = p.invulnerableTimer
        headerBuf[14] = engine.profile.selectedCraft.chassisStyle.toFloat()
        headerBuf[15] = engine.currentCityId.ordinal.toFloat()
        headerBuf[16] = engine.settings.graphicsQuality.ordinal.toFloat()
        headerBuf[17] = engine.settings.cameraMode.ordinal.toFloat()
        headerBuf[18] = engine.rainIntensity
        headerBuf[19] = engine.blackoutIntensity
        headerBuf[20] = engine.shakeIntensity
        headerBuf[21] = engine.screenFlashAlpha
        headerBuf[22] = engine.screenFlashColor.toFloat()
        headerBuf[23] = tGate?.z ?: -10f
        headerBuf[24] = bGate?.z ?: -10f
        headerBuf[25] = if (bGate != null && bGate.opened) bGate.openProgress * 1.4f else 0f
        headerBuf[26] = if (bGate?.opened == true) 1f else 0f
        headerBuf[27] = if (engine.treasureDrone.active) 1f else 0f
        headerBuf[28] = engine.treasureDrone.x
        headerBuf[29] = engine.treasureDrone.y
        headerBuf[30] = engine.treasureDrone.z
        headerBuf[31] = if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.TITLE) 1f else 0f

        // Pack 25 city palette ints + active craft thruster color
        paletteBuf[0] = pal.skyTop
        paletteBuf[1] = pal.skyMid
        paletteBuf[2] = pal.skyHorizon
        paletteBuf[3] = pal.sunColor
        paletteBuf[4] = pal.skylineFar
        paletteBuf[5] = pal.skylineNear
        paletteBuf[6] = pal.buildingWallA
        paletteBuf[7] = pal.buildingWallB
        paletteBuf[8] = pal.buildingSideShade
        paletteBuf[9] = pal.buildingRoof
        paletteBuf[10] = pal.windowLit
        paletteBuf[11] = pal.windowDark
        paletteBuf[12] = pal.awningAccent
        paletteBuf[13] = pal.sidewalk
        paletteBuf[14] = pal.curb
        paletteBuf[15] = pal.asphaltBase
        paletteBuf[16] = pal.asphaltAlt
        paletteBuf[17] = pal.laneMarking
        paletteBuf[18] = pal.vehicleBodyA
        paletteBuf[19] = pal.vehicleBodyB
        paletteBuf[20] = pal.barricadeYellow
        paletteBuf[21] = pal.gantrySteel
        paletteBuf[22] = pal.uiAccent
        paletteBuf[23] = engine.screenFlashColor
        paletteBuf[24] = engine.profile.selectedCraft.thrusterColor

        // Pack buildings
        var bCount = 0
        for (b in engine.buildings) {
            if (bCount >= 64) break
            val off = bCount * 7
            buildingsBuf[off] = b.x
            buildingsBuf[off + 1] = b.z
            buildingsBuf[off + 2] = b.width
            buildingsBuf[off + 3] = b.height
            buildingsBuf[off + 4] = b.depth
            buildingsBuf[off + 5] = b.wallVariant.toFloat()
            buildingsBuf[off + 6] = if (b.hasAwning) 1f else 0f
            bCount++
        }

        // Pack street props
        var pCount = 0
        for (prop in engine.streetProps) {
            if (pCount >= 64) break
            val off = pCount * 3
            propsBuf[off] = prop.x
            propsBuf[off + 1] = prop.z
            propsBuf[off + 2] = if (prop.isTree) 1f else 0f
            pCount++
        }

        // Pack obstacles
        var oCount = 0
        for (o in engine.obstacles) {
            if (o.shattered || oCount >= 48) continue
            val off = oCount * 9
            obstaclesBuf[off] = o.kind.ordinal.toFloat()
            obstaclesBuf[off + 1] = o.x
            obstaclesBuf[off + 2] = o.z
            obstaclesBuf[off + 3] = o.halfWidth
            obstaclesBuf[off + 4] = o.height
            obstaclesBuf[off + 5] = o.bottomClearance
            obstaclesBuf[off + 6] = o.depth
            obstaclesBuf[off + 7] = o.colorVariant.toFloat()
            obstaclesBuf[off + 8] = 0f
            oCount++
        }

        // Pack coins
        var cCount = 0
        for (c in engine.coins) {
            if (c.collected || cCount >= 96) continue
            val off = cCount * 5
            coinsBuf[off] = c.x
            coinsBuf[off + 1] = c.y
            coinsBuf[off + 2] = c.z
            coinsBuf[off + 3] = c.phase
            coinsBuf[off + 4] = c.value.toFloat()
            cCount++
        }

        // Pack power-ups
        var puCount = 0
        for (pu in engine.powerUps) {
            if (pu.collected || puCount >= 16) continue
            val off = puCount * 5
            powerUpsBuf[off] = pu.type.ordinal.toFloat()
            powerUpsBuf[off + 1] = pu.x
            powerUpsBuf[off + 2] = pu.y
            powerUpsBuf[off + 3] = pu.z
            powerUpsBuf[off + 4] = pu.phase
            puCount++
        }

        // Invoke native C++20 multi-pass OpenGL ES 3.0 HDR Bloom renderer!
        NativeEngineBridge.nativeRenderFrame(
            nativeHandle,
            headerBuf,
            paletteBuf,
            buildingsBuf, bCount,
            propsBuf, pCount,
            obstaclesBuf, oCount,
            coinsBuf, cCount,
            powerUpsBuf, puCount,
            outGateProj
        )

        // Read back projected 3D highway gate signboard screen coordinates
        if (tGate != null && !tGate.resolved && outGateProj[2] > 0.1f) {
            engine.projectedGateSigns = tGate.lanes.mapIndexedNotNull { idx, lane ->
                val nx = outGateProj[idx * 3]
                val ny = outGateProj[idx * 3 + 1]
                val sc = outGateProj[idx * 3 + 2]
                if (sc > 0.1f) ProjectedGateSign(nx, ny, sc, lane.label, lane.symbol) else null
            }
        } else {
            engine.projectedGateSigns = emptyList()
        }

        // Publish HUD snapshot cleanly to Compose
        hudPublishTimer += dt
        if (hudPublishTimer >= 0.032f || engine.projectedGateSigns.isNotEmpty()) {
            hudPublishTimer = 0f
            val snap = engine.buildHudSnapshot()
            if (snap != lastPublishedHud) {
                lastPublishedHud = snap
                onHudSnapshot(snap)
            }
        }
    }

    fun release() {
        if (nativeHandle != 0L) {
            NativeEngineBridge.nativeDestroy(nativeHandle)
            nativeHandle = 0L
        }
    }
}

package com.cityline.game.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLSurfaceView
import com.cityline.game.engine.GameEngine
import com.cityline.game.engine.PerspectiveProjector
import com.cityline.game.model.GamePhase
import com.cityline.game.model.HudSnapshot
import com.cityline.game.model.ObstacleKind
import com.cityline.game.model.ProjectedGateSign
import java.nio.ByteBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Zero-allocation Kotlin-to-C++20 GL renderer adapter.
 * Uploads all 39 1024x1024 PBR textures (Albedo + Normal + Roughness/Emissive/AO)
 * directly to C++ OpenGL ES 3.0 VRAM on surface creation and streams live frame state
 * to libcityline_native.so at 60-120fps.
 */
class City3DRenderer(
    private val context: Context,
    private val engine: GameEngine,
    private val onHudSnapshot: (HudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private var nativeHandle: Long = 0L

    private val headerBuf = FloatArray(67)
    private val paletteBuf = IntArray(28)
    private val buildingsBuf = FloatArray(64 * 14)
    private val propsBuf = FloatArray(64 * 3)
    private val obstaclesBuf = FloatArray(48 * 14)
    private val coinsBuf = FloatArray(96 * 5)
    private val powerUpsBuf = FloatArray(16 * 5)
    private val rampsBuf = FloatArray(12 * 5)
    private val ringsBuf = FloatArray(24 * 5)
    private val outGateProj = FloatArray(9)

    private var lastFrameNanos = 0L
    private var fpsFrameCount = 0
    private var fpsAccumSec = 0f
    private var lastPublishedHud: HudSnapshot? = null
    private var hudPublishTimer = 0f

    private var prevRunCoins = 0
    private var prevPuzzles = 0
    private var prevShield = 0
    private var prevSkyRings = 0
    private var prevBossesEscaped = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        if (nativeHandle == 0L) {
            nativeHandle = NativeEngineBridge.nativeCreate()
        }
        NativeEngineBridge.nativeSurfaceCreated(nativeHandle)
        uploadAllPbrTextures()
        lastFrameNanos = 0L
    }

    private fun uploadAllPbrTextures() {
        val slotNames = arrayOf(
            "asphalt",       // 0
            "sidewalk",      // 1
            "bldg_istanbul", // 2
            "bldg_tokyo",    // 3
            "bldg_paris",    // 4
            "bldg_newyork",  // 5
            "bldg_cairo",    // 6
            "bldg_london",   // 7
            "bldg_dubai",      // 8
            "craft_hull",      // 9
            "container_steel", // 10
            "park_grass",      // 11
            "water_ocean"      // 12
        )
        val suffixes = arrayOf("albedo", "normal", "pbr")
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        // Single reusable 4MB direct ByteBuffer keeps peak load memory minimal!
        var pixelBuf = ByteBuffer.allocateDirect(1024 * 1024 * 4)

        val assets = context.assets
        for (slot in slotNames.indices) {
            for (ch in suffixes.indices) {
                val path = "textures/${slotNames[slot]}_${suffixes[ch]}.jpg"
                runCatching {
                    assets.open(path).use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use
                        val needed = bmp.width * bmp.height * 4
                        if (pixelBuf.capacity() < needed) {
                            pixelBuf = ByteBuffer.allocateDirect(needed)
                        }
                        pixelBuf.clear()
                        bmp.copyPixelsToBuffer(pixelBuf)
                        pixelBuf.rewind()
                        NativeEngineBridge.nativeUploadTexture(
                            nativeHandle,
                            slot,
                            ch,
                            bmp.width,
                            bmp.height,
                            pixelBuf
                        )
                        bmp.recycle()
                    }
                }
            }
        }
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

        val p = engine.player
        val pal = engine.currentPalette
        if (engine.runCoins > prevRunCoins) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 0, p.x, p.y + 0.30f, PerspectiveProjector.PLAYER_Z, 0xFFFFD43B.toInt(), 0xFFFFF5CC.toInt())
        }
        if (engine.puzzlesSolved > prevPuzzles) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 2, 0f, 0.9f, PerspectiveProjector.PLAYER_Z + 3f, 0xFFFFB703.toInt(), 0xFF2EC4B6.toInt())
        }
        if (engine.runSkyRingsPassed > prevSkyRings) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 2, p.x, p.y + 0.35f, PerspectiveProjector.PLAYER_Z, 0xFFFFD43B.toInt(), 0xFF38BDF8.toInt())
        }
        if (engine.runBossesEscaped > prevBossesEscaped) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 2, 0f, 1.1f, PerspectiveProjector.PLAYER_Z + 2f, 0xFFFFD166.toInt(), 0xFF2EC4B6.toInt())
        }
        if (p.shieldCount < prevShield && engine.phase == GamePhase.PLAYING) {
            NativeEngineBridge.nativeEmitBurst(nativeHandle, 1, p.x, p.y + 0.4f, PerspectiveProjector.PLAYER_Z, pal.vehicleBodyA, pal.barricadeYellow)
        }
        while (engine.pendingImpactEvents.isNotEmpty()) {
            val ev = engine.pendingImpactEvents.removeFirst()
            NativeEngineBridge.nativeEmitPhysicsImpact(
                nativeHandle,
                ev.kind.ordinal,
                ev.x, ev.y, ev.z,
                ev.vx, ev.vy, ev.vz,
                ev.colA, ev.colB
            )
        }
        prevRunCoins = engine.runCoins
        prevPuzzles = engine.puzzlesSolved
        prevShield = p.shieldCount
        prevSkyRings = engine.runSkyRingsPassed
        prevBossesEscaped = engine.runBossesEscaped

        val tGate = engine.activeTransitGate
        val bGate = engine.activeBorderGate
        val boss = engine.bossDrone
        val cr = engine.crashState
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
        headerBuf[22] = engine.floodLevel
        headerBuf[23] = tGate?.z ?: -10f
        headerBuf[24] = bGate?.z ?: -10f
        headerBuf[25] = if (bGate != null && bGate.opened) bGate.openProgress * 1.4f else 0f
        headerBuf[26] = if (bGate?.opened == true) 1f else 0f
        headerBuf[27] = if (engine.treasureDrone.active) 1f else 0f
        headerBuf[28] = engine.treasureDrone.x
        headerBuf[29] = engine.treasureDrone.y
        headerBuf[30] = engine.treasureDrone.z
        headerBuf[31] = if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.TITLE) 1f else 0f
        headerBuf[32] = if (engine.hangarShowcaseActive && engine.phase == GamePhase.TITLE) 1f else 0f
        headerBuf[33] = engine.hangarPreviewCraft.chassisStyle.toFloat()
        headerBuf[34] = engine.hangarYawDeg
        headerBuf[35] = if (boss.active) 1f else 0f
        headerBuf[36] = boss.x
        headerBuf[37] = boss.y
        headerBuf[38] = boss.z
        headerBuf[39] = boss.lockTimer
        headerBuf[40] = boss.targetLaneX
        headerBuf[41] = engine.currentZone.ordinal.toFloat()
        headerBuf[42] = engine.spawningZone.ordinal.toFloat()
        headerBuf[43] = engine.zoneTransitionZ
        headerBuf[44] = if (cr.active) 1f else 0f
        headerBuf[45] = cr.x
        headerBuf[46] = cr.y
        headerBuf[47] = cr.z
        headerBuf[48] = cr.pitchDeg
        headerBuf[49] = cr.yawDeg
        headerBuf[50] = cr.rollDeg
        headerBuf[51] = cr.elapsed
        headerBuf[52] = cr.timeScale
        headerBuf[53] = cr.vx
        headerBuf[54] = cr.vz
        headerBuf[55] = engine.earthquakeIntensity
        headerBuf[56] = engine.currentUniverse.ordinal.toFloat()
        headerBuf[57] = engine.activeDimensionPortal?.z ?: -10f
        headerBuf[58] = engine.activeDimensionPortal?.targetUniverse?.ordinal?.toFloat() ?: 0f
        headerBuf[59] = engine.portalWarpTimer
        headerBuf[60] = if (engine.ghostVisible && engine.phase == GamePhase.PLAYING) 1f else 0f
        headerBuf[61] = engine.ghostX
        headerBuf[62] = engine.ghostY
        headerBuf[63] = engine.ghostZ
        headerBuf[64] = engine.ghostBank
        headerBuf[65] = if (engine.ghostSliding) 1f else 0f
        headerBuf[66] = engine.ghostCraft.chassisStyle.toFloat()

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
        paletteBuf[24] = engine.profile.activeThrusterHex(engine.profile.selectedCraft)
        paletteBuf[25] = engine.hangarPreviewGlow.resolveFor(engine.hangarPreviewCraft)
        paletteBuf[26] = engine.profile.selectedPaint.tintHex
        paletteBuf[27] = engine.hangarPreviewPaint.tintHex

        var bCount = 0
        for (b in engine.buildings) {
            if (bCount >= 64) break
            val off = bCount * 14
            buildingsBuf[off] = b.x
            buildingsBuf[off + 1] = b.z
            buildingsBuf[off + 2] = b.width
            buildingsBuf[off + 3] = b.height
            buildingsBuf[off + 4] = b.depth
            buildingsBuf[off + 5] = b.wallVariant.toFloat()
            buildingsBuf[off + 6] = if (b.hasAwning) 1f else 0f
            buildingsBuf[off + 7] = b.zone.ordinal.toFloat()
            buildingsBuf[off + 8] = b.archetype.toFloat()
            buildingsBuf[off + 9] = b.collapseAngle
            buildingsBuf[off + 10] = b.collapsePitch
            buildingsBuf[off + 11] = b.collapseSink
            buildingsBuf[off + 12] = b.collapseMode.toFloat()
            buildingsBuf[off + 13] = b.collapseShakeX
            bCount++
        }

        var pCount = 0
        for (prop in engine.streetProps) {
            if (pCount >= 64) break
            val off = pCount * 3
            propsBuf[off] = prop.x
            propsBuf[off + 1] = prop.z
            propsBuf[off + 2] = prop.propKind.toFloat()
            pCount++
        }

        var oCount = 0
        for (o in engine.obstacles) {
            if ((o.shattered && !o.isPhysicsActive) || oCount >= 48) continue
            val off = oCount * 14
            obstaclesBuf[off] = o.kind.ordinal.toFloat()
            obstaclesBuf[off + 1] = o.x
            obstaclesBuf[off + 2] = o.z
            obstaclesBuf[off + 3] = o.halfWidth
            obstaclesBuf[off + 4] = o.height
            obstaclesBuf[off + 5] = o.bottomClearance
            obstaclesBuf[off + 6] = o.depth
            obstaclesBuf[off + 7] = o.colorVariant.toFloat()
            obstaclesBuf[off + 8] = when (o.kind) {
                ObstacleKind.WRECKING_BALL -> o.baseX
                ObstacleKind.STEAM_VENT, ObstacleKind.RAIL_CROSSING -> o.activeState
                ObstacleKind.COLLAPSED_RUBBLE -> if (o.activeState >= 0.5f) o.collapseProgress else -1f
                else -> 0f
            }
            obstaclesBuf[off + 9] = o.py
            obstaclesBuf[off + 10] = o.rotX
            obstaclesBuf[off + 11] = o.rotY
            obstaclesBuf[off + 12] = o.rotZ
            obstaclesBuf[off + 13] = if (o.kind == ObstacleKind.COLLAPSED_RUBBLE) o.collapseFromSide else 0f
            oCount++
        }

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

        var rCount = 0
        for (r in engine.jumpRamps) {
            if (rCount >= 12) break
            val off = rCount * 5
            rampsBuf[off] = r.x
            rampsBuf[off + 1] = r.z
            rampsBuf[off + 2] = r.halfWidth
            rampsBuf[off + 3] = r.height
            rampsBuf[off + 4] = r.length
            rCount++
        }

        var ringCount = 0
        for (rg in engine.skyRings) {
            if (rg.collected || ringCount >= 24) continue
            val off = ringCount * 5
            ringsBuf[off] = rg.x
            ringsBuf[off + 1] = rg.y
            ringsBuf[off + 2] = rg.z
            ringsBuf[off + 3] = rg.radius
            ringsBuf[off + 4] = rg.phase
            ringCount++
        }

        NativeEngineBridge.nativeRenderFrame(
            nativeHandle,
            headerBuf,
            paletteBuf,
            buildingsBuf, bCount,
            propsBuf, pCount,
            obstaclesBuf, oCount,
            coinsBuf, cCount,
            powerUpsBuf, puCount,
            rampsBuf, rCount,
            ringsBuf, ringCount,
            outGateProj
        )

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

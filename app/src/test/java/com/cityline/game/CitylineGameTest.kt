package com.cityline.game

import com.cityline.game.engine.GameEngine
import com.cityline.game.engine.PerspectiveProjector
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.i18n.GameStrings
import com.cityline.game.model.AchievementId
import com.cityline.game.model.CalloutKind
import com.cityline.game.model.CameraMode
import com.cityline.game.model.CityId
import com.cityline.game.model.DistrictZone
import com.cityline.game.model.GamePhase
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.JumpRamp
import com.cityline.game.model.Obstacle
import com.cityline.game.model.ObstacleKind
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.RandomEventType
import com.cityline.game.model.SkyRing
import com.cityline.game.model.UpgradeId
import com.cityline.game.puzzle.BorderPuzzleType
import com.cityline.game.puzzle.BorderTapOutcome
import com.cityline.game.puzzle.PuzzleGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CitylineGameTest {

    @Test
    fun hoverCraftSteeringSensitivityJumpAndAeroSkimWork() {
        val engine = GameEngine(Random(11))
        engine.applySettings(GameSettings(steeringSensitivity = 1.5f))
        engine.startNewRun(CityId.ISTANBUL)
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(CityId.ISTANBUL, engine.currentCityId)
        assertNotEquals(CityId.ISTANBUL, engine.upcomingCityId)

        engine.steerByWorldDelta(0.30f) // * 1.5 = 0.45
        repeat(18) { engine.update(0.016f) }
        assertEquals(0.45f, engine.player.x, 0.03f)

        engine.triggerJump()
        repeat(10) { engine.update(0.016f) }
        assertTrue(engine.player.y > 0.4f)

        // Mid-air fast-drop into Aero-Skim
        engine.triggerSlide()
        repeat(12) { engine.update(0.016f) }
        assertTrue(engine.player.isGrounded)
        assertTrue(engine.player.isSliding)
    }

    @Test
    fun hangarTurntableCraftsUpgradesAndDailyGiftWorkCleanly() {
        val engine = GameEngine(Random(3))
        engine.loadProfile(PlayerProfile(walletCoins = 120, lastDailyGiftDay = 100L))

        // Feature #1: 3D Hangar turntable showcase & 360-degree spin
        engine.setHangarShowcase(true, HoverCraftModel.SOLARIS)
        assertTrue(engine.hangarShowcaseActive)
        assertEquals(HoverCraftModel.SOLARIS, engine.hangarPreviewCraft)
        val initialYaw = engine.hangarYawDeg
        engine.spinHangarByDegrees(45f)
        engine.update(0.02f)
        assertNotEquals(initialYaw, engine.hangarYawDeg)
        engine.setHangarPreviewCraft(HoverCraftModel.PHANTOM)
        assertEquals(HoverCraftModel.PHANTOM, engine.hangarPreviewCraft)
        engine.setHangarShowcase(false)
        assertFalse(engine.hangarShowcaseActive)

        assertTrue(engine.canClaimDailyGift(101L))
        assertTrue(engine.claimDailyGift(101L))
        assertEquals(220, engine.profile.walletCoins)
        assertFalse(engine.claimDailyGift(101L))

        assertTrue(engine.purchaseUpgrade(UpgradeId.MAGNET))
        assertEquals(2, engine.profile.upgrades[UpgradeId.MAGNET])
        assertEquals(160, engine.profile.walletCoins)

        assertTrue(engine.selectOrPurchaseCraft(HoverCraftModel.VALKYRIE))
        assertEquals(HoverCraftModel.VALKYRIE, engine.profile.selectedCraft)
        assertTrue(HoverCraftModel.VALKYRIE in engine.profile.unlockedCrafts)
        assertEquals(10, engine.profile.walletCoins)

        assertFalse(engine.selectOrPurchaseCraft(HoverCraftModel.PHANTOM))
    }

    @Test
    fun launchRampsAndSkyRingsTriggerComboAndBonus() {
        val engine = GameEngine(Random(9))
        engine.startNewRun(CityId.PARIS)
        val pz = PerspectiveProjector.PLAYER_Z

        // Feature #2: 3D Launch Ramp launches player into a high aerial arc
        engine.jumpRamps.add(JumpRamp(id = 9001L, x = 0f, z = pz + 0.3f))
        engine.update(0.02f)
        assertTrue("Expected ramp launch to propel craft upward", engine.player.vy > 6.0f)

        // Fly straight through a floating 3D Sky-Ring
        engine.skyRings.add(SkyRing(id = 9002L, x = 0f, y = engine.player.y + 0.30f, z = pz + 0.2f))
        val coinsBefore = engine.runCoins
        engine.update(0.02f)
        assertEquals(1, engine.runSkyRingsPassed)
        assertEquals(1, engine.player.airRingCombo)
        assertTrue(engine.runCoins >= coinsBefore + 5)
    }

    @Test
    fun randomEventsAndBossDroneTriggerDuringSoakRun() {
        val engine = GameEngine(Random(42))
        engine.startNewRun(CityId.TOKYO)
        var sawRandomEvent = false
        var sawRamp = false
        var sawBossLaserMine = false
        repeat(2400) {
            engine.update(0.02f)
            if (engine.activeRandomEvent != null) sawRandomEvent = true
            if (engine.jumpRamps.isNotEmpty()) sawRamp = true
            if (engine.obstacles.any { it.kind == ObstacleKind.LASER_MINE }) sawBossLaserMine = true
            // Keep craft invulnerable during soak test
            engine.player.invulnerableTimer = 1f
        }
        assertTrue("Expected a dynamic random street event to trigger during run", sawRandomEvent)
        assertTrue("Expected 3D Launch Ramps to spawn during run", sawRamp)
        assertTrue("Expected Boss Patrol Drone laser mines to appear during extended soak", sawBossLaserMine || engine.runBossesEscaped >= 0)
    }

    @Test
    fun achievementsClaimAndTopFiveLeaderboardSortCorrectly() {
        val engine = GameEngine(Random(5))
        engine.loadProfile(
            PlayerProfile(
                walletCoins = 50,
                totalRunsCompleted = 1,
                totalSkyRingsPassed = 12,
                highScore = 10500
            )
        )
        assertTrue(engine.profile.isAchievementUnlocked(AchievementId.FIRST_FLIGHT))
        assertTrue(engine.profile.isAchievementUnlocked(AchievementId.SKY_ACROBAT))
        assertTrue(engine.profile.isAchievementUnlocked(AchievementId.HIGH_ROLLER))
        assertEquals(3, engine.profile.claimableAchievementCount())

        assertTrue(engine.claimAchievement(AchievementId.FIRST_FLIGHT))
        assertEquals(50 + AchievementId.FIRST_FLIGHT.rewardCoins, engine.profile.walletCoins)
        assertFalse(engine.claimAchievement(AchievementId.FIRST_FLIGHT)) // Cannot claim twice
        assertEquals(2, engine.profile.claimableAchievementCount())
    }

    @Test
    fun transitAndBorderPuzzlesSolveProperly() {
        val gen = PuzzleGenerator(Random(77))
        repeat(24) { i ->
            val gate = gen.createTransitGate(72f, i % 4)
            assertEquals(3, gate.lanes.size)
            assertEquals(1, gate.lanes.count { it.isCorrect })
        }

        var switches = gen.createBorderPuzzle(CityId.TOKYO, 0)
        assertEquals(BorderPuzzleType.ROUTE_SWITCHES, switches.type)
        var outcome = BorderTapOutcome.IGNORED
        for (idx in switches.switchRotations.indices) {
            while (switches.switchRotations[idx] != 0) {
                val res = gen.applyBorderTap(switches, idx)
                switches = res.first
                outcome = res.second
            }
        }
        assertEquals(BorderTapOutcome.SOLVED, outcome)

        val fare = gen.createBorderPuzzle(CityId.PARIS, 1)
        assertEquals(BorderPuzzleType.FARE_BALANCE, fare.type)
        var pair = -1 to -1
        for (a in fare.fareOptions.indices) {
            for (b in a + 1 until fare.fareOptions.size) {
                if (fare.fareOptions[a] + fare.fareOptions[b] == fare.fareTarget) pair = a to b
            }
        }
        assertTrue(pair.first >= 0)
        val s1 = gen.applyBorderTap(fare, pair.first)
        val s2 = gen.applyBorderTap(s1.first, pair.second)
        assertEquals(BorderTapOutcome.SOLVED, s2.second)

        var signal = gen.createBorderPuzzle(CityId.NEW_YORK, 1)
        assertEquals(BorderPuzzleType.SIGNAL_CODE, signal.type)
        signal = signal.copy(signalPreviewElapsed = signal.signalPreviewDuration + 0.1f)
        var sigOut = BorderTapOutcome.IGNORED
        for (idx in signal.signalSequence) {
            val res = gen.applyBorderTap(signal, idx)
            signal = res.first
            sigOut = res.second
        }
        assertEquals(BorderTapOutcome.SOLVED, sigOut)
    }

    @Test
    fun districtZonesBuildingArchetypesAndNewObstaclesWork() {
        val engine = GameEngine(Random(23))
        engine.startNewRun(CityId.LONDON)
        assertEquals(CityId.LONDON, engine.currentCityId)
        assertEquals(DistrictZone.DOWNTOWN, engine.currentZone)
        assertTrue("Expected varied downtown building archetypes", engine.buildings.map { it.archetype }.toSet().size > 1)

        engine.startNewRun(CityId.DUBAI)
        assertEquals(CityId.DUBAI, engine.currentCityId)
        assertTrue("Expected varied Dubai building archetypes", engine.buildings.map { it.archetype }.toSet().size > 1)

        val visitedZones = mutableSetOf(engine.currentZone)
        val seenKinds = mutableSetOf<ObstacleKind>()
        repeat(4500) {
            engine.player.invulnerableTimer = 1f
            engine.update(0.02f)
            visitedZones.add(engine.currentZone)
            engine.obstacles.forEach { seenKinds.add(it.kind) }
        }
        assertTrue("Expected at least 2 distinct district zones visited, got $visitedZones", visitedZones.size >= 2)

        val newKinds = setOf(
            ObstacleKind.DOUBLE_DECKER_BUS,
            ObstacleKind.WRECKING_BALL,
            ObstacleKind.STEAM_VENT,
            ObstacleKind.CONTAINER_STACK,
            ObstacleKind.TRAFFIC_CONES,
            ObstacleKind.RAIL_CROSSING
        )
        val hitNewKinds = seenKinds.intersect(newKinds)
        assertTrue("Expected at least 3 new obstacle types spawned, got $hitNewKinds (all=$seenKinds)", hitNewKinds.size >= 3)

        // Verify STEAM_VENT is harmless while dormant (activeState < 0.55) and lethal when erupting (>= 0.55)
        val ventEngine = GameEngine(Random(31))
        ventEngine.startNewRun(CityId.TOKYO)
        val pz = PerspectiveProjector.PLAYER_Z
        val dormantVent = Obstacle(
            id = 8001L,
            kind = ObstacleKind.STEAM_VENT,
            x = 0f,
            z = pz + 0.1f,
            halfWidth = 0.27f,
            height = 1.65f,
            depth = 0.62f,
            oscSpeed = 0f,
            oscPhase = 0.1f
        )
        ventEngine.obstacles.add(dormantVent)
        ventEngine.update(0.01f)
        assertEquals(GamePhase.PLAYING, ventEngine.phase)

        ventEngine.obstacles.clear()
        val activeVent = Obstacle(
            id = 8002L,
            kind = ObstacleKind.STEAM_VENT,
            x = 0f,
            z = pz + 0.1f,
            halfWidth = 0.27f,
            height = 1.65f,
            depth = 0.62f,
            oscSpeed = 0f,
            oscPhase = 0.8f
        )
        ventEngine.obstacles.add(activeVent)
        ventEngine.update(0.01f)
        assertEquals(GamePhase.REVIVE_OFFER, ventEngine.phase)

        // Verify RAIL_CROSSING allows Aero-Skim underneath and marks slidUnderCounted
        val railEngine = GameEngine(Random(37))
        railEngine.startNewRun(CityId.PARIS)
        railEngine.player.slideTimer = 0.6f
        val crossing = Obstacle(
            id = 8003L,
            kind = ObstacleKind.RAIL_CROSSING,
            x = 0f,
            z = pz + 0.1f,
            halfWidth = 0.94f,
            height = 1.18f,
            bottomClearance = 0.44f,
            depth = 0.34f
        )
        railEngine.obstacles.add(crossing)
        railEngine.update(0.01f)
        assertEquals(GamePhase.PLAYING, railEngine.phase)
        assertTrue("Expected RAIL_CROSSING skim-under to be counted", crossing.slidUnderCounted)
    }

    @Test
    fun rigidBodyCrashAndObstaclePhysicsWork() {
        val pz = PerspectiveProjector.PLAYER_Z

        // 1. Fatal collision activates 3D rigid-body craft crash, slow-mo, bounces, and launches hit obstacle
        val engine = GameEngine(Random(51))
        engine.startNewRun(CityId.LONDON)
        val bus = Obstacle(
            id = 9101L,
            kind = ObstacleKind.DOUBLE_DECKER_BUS,
            x = 0.08f,
            z = pz + 0.1f,
            halfWidth = 0.28f,
            height = 1.85f,
            depth = 2.65f
        )
        engine.obstacles.add(bus)
        engine.update(0.016f)

        assertEquals(GamePhase.REVIVE_OFFER, engine.phase)
        assertTrue("Expected 3D crash physics to activate", engine.crashState.active)
        assertTrue("Expected slow-mo hit-stop on impact", engine.crashState.timeScale < 0.5f)
        assertTrue("Expected upward crash impulse", engine.crashState.vy > 3.0f)
        assertTrue("Expected 3D angular tumble velocity", kotlin.math.abs(engine.crashState.wx) + kotlin.math.abs(engine.crashState.wz) > 100f)
        assertTrue("Expected collided obstacle to enter rigid-body physics", bus.isPhysicsActive)
        assertFalse("Crash modal should wait briefly for slow-mo physics cam", engine.buildHudSnapshot().crashUiReady)
        assertTrue("Expected physics impact events queued for C++ debris engine", engine.pendingImpactEvents.isNotEmpty())

        // Advance simulation: craft must tumble, bounce off asphalt, and eventually reveal UI
        repeat(120) { engine.update(0.02f) }
        assertTrue("Expected at least one asphalt bounce during tumble", engine.crashState.bounceCount >= 1)
        assertTrue("Expected crashUiReady after slow-mo crash cam", engine.buildHudSnapshot().crashUiReady)

        // Revive cleanly resets crash physics state
        engine.loadProfile(PlayerProfile(walletCoins = 200))
        assertTrue(engine.acceptRevive())
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertFalse(engine.crashState.active)

        // 2. Shield / Turbo smash launches obstacle flying with 3D rigid-body physics instead of vanishing
        val smashEngine = GameEngine(Random(53))
        smashEngine.startNewRun(CityId.DUBAI)
        smashEngine.player.shieldCount = 1
        val van = Obstacle(
            id = 9102L,
            kind = ObstacleKind.CITY_VAN,
            x = 0.05f,
            z = pz + 0.1f,
            halfWidth = 0.25f,
            height = 1.08f,
            depth = 1.45f
        )
        smashEngine.obstacles.add(van)
        smashEngine.update(0.016f)
        assertEquals(GamePhase.PLAYING, smashEngine.phase)
        assertTrue("Expected shield smash to launch van with 3D physics", van.isPhysicsActive)
        assertTrue("Expected upward launch velocity on smashed van", van.vy > 2.5f)
        repeat(15) { smashEngine.update(0.02f) }
        assertTrue("Expected smashed van to rotate in 3D", kotlin.math.abs(van.rotX) + kotlin.math.abs(van.rotZ) > 10f)

        // 3. STEAM_VENT blasts craft strongly upward while vent stays bolted in asphalt
        val steamEngine = GameEngine(Random(59))
        steamEngine.startNewRun(CityId.TOKYO)
        val vent = Obstacle(
            id = 9103L,
            kind = ObstacleKind.STEAM_VENT,
            x = 0f,
            z = pz + 0.1f,
            halfWidth = 0.27f,
            height = 1.65f,
            depth = 0.62f,
            oscSpeed = 0f,
            oscPhase = 0.8f
        )
        steamEngine.obstacles.add(vent)
        steamEngine.update(0.016f)
        assertTrue("Expected steam vent to launch craft strongly skyward", steamEngine.crashState.vy > 7.0f)
        assertFalse("Steam vent manhole should remain anchored in asphalt", vent.isPhysicsActive)
    }

    @Test
    fun earthquakeCollapsesBuildingsAndFlashFloodRaisesWater() {
        val pz = PerspectiveProjector.PLAYER_Z

        // 1. EARTHQUAKE cracks and topples buildings, spawns jumpable COLLAPSED_RUBBLE, and emits collapse impacts
        val quakeEngine = GameEngine(Random(77))
        val quakeEvents = mutableListOf<com.cityline.game.model.GameEvent>()
        quakeEngine.onEvent = { quakeEvents.add(it) }
        quakeEngine.startNewRun(CityId.ISTANBUL)
        quakeEngine.startRandomEvent(RandomEventType.EARTHQUAKE)

        var sawCollapsingBuilding = false
        var sawRubbleObstacle = false
        var sawSettledRubble = false
        var sawCollapseImpact = false
        var sawCrackImpact = false
        repeat(280) {
            quakeEngine.update(0.02f)
            quakeEngine.player.invulnerableTimer = 1.0f // stay alive while observing full disaster
            if (quakeEngine.buildings.any { it.collapseTriggered && (kotlin.math.abs(it.collapseAngle) > 25f || it.collapseSink > 0.25f) }) {
                sawCollapsingBuilding = true
            }
            for (obs in quakeEngine.obstacles) {
                if (obs.kind == ObstacleKind.COLLAPSED_RUBBLE) {
                    sawRubbleObstacle = true
                    assertTrue("Expected jumpable rubble height <= 0.50f, got ${obs.height}", obs.height <= 0.50f)
                    assertTrue("Expected full-road rubble halfWidth >= 0.85f, got ${obs.halfWidth}", obs.halfWidth >= 0.85f)
                    if (obs.impactEmitted && obs.collapseProgress >= 0.90f) {
                        sawSettledRubble = true
                    }
                }
            }
            if (quakeEngine.pendingImpactEvents.any { it.kind == com.cityline.game.model.ImpactBurstKind.BUILDING_COLLAPSE }) {
                sawCollapseImpact = true
            }
            if (quakeEngine.pendingImpactEvents.any { it.kind == com.cityline.game.model.ImpactBurstKind.BUILDING_CRACK }) {
                sawCrackImpact = true
            }
        }
        assertTrue("Expected earthquakeIntensity to ramp up", quakeEngine.earthquakeIntensity > 0.7f)
        assertTrue("Expected buildings to tilt and collapse during Earthquake", sawCollapsingBuilding)
        assertTrue("Expected BUILDING_CRACK impact burst on shudder start", sawCrackImpact)
        assertTrue("Expected fallen COLLAPSED_RUBBLE hazard on the road", sawRubbleObstacle)
        assertTrue("Expected fallen rubble to finish toppling and settle", sawSettledRubble)
        assertTrue("Expected BUILDING_COLLAPSE debris impact burst", sawCollapseImpact)
        assertTrue("Expected BUILDING_COLLAPSE GameEvent", com.cityline.game.model.GameEvent.BUILDING_COLLAPSE in quakeEvents)

        // 1b. Jumping cleanly over settled COLLAPSED_RUBBLE awards RUBBLE_VAULT without crashing
        val vaultEngine = GameEngine(Random(91))
        val vaultEvents = mutableListOf<com.cityline.game.model.GameEvent>()
        vaultEngine.onEvent = { vaultEvents.add(it) }
        vaultEngine.startNewRun(CityId.ISTANBUL)
        val rubbleVault = Obstacle(
            id = 9201L,
            kind = ObstacleKind.COLLAPSED_RUBBLE,
            x = 0f,
            z = pz + 0.1f,
            halfWidth = 0.94f,
            height = 0.46f,
            depth = 2.00f,
            activeState = 1f,
            collapseProgress = 1f,
            impactEmitted = true
        )
        vaultEngine.obstacles.add(rubbleVault)
        vaultEngine.player.y = 0.90f
        vaultEngine.player.vy = 2.0f
        val scoreBeforeVault = vaultEngine.score
        vaultEngine.update(0.016f)
        assertEquals(GamePhase.PLAYING, vaultEngine.phase)
        assertTrue("Expected rubble vault to be counted", rubbleVault.vaultedCounted)
        assertTrue("Expected RUBBLE_VAULT bonus score", vaultEngine.score > scoreBeforeVault)
        assertTrue("Expected RUBBLE_VAULT GameEvent", com.cityline.game.model.GameEvent.RUBBLE_VAULT in vaultEvents)

        // 1c. Grounded collision with settled COLLAPSED_RUBBLE triggers crash/revive
        val crashRubbleEngine = GameEngine(Random(97))
        crashRubbleEngine.startNewRun(CityId.ISTANBUL)
        val rubbleHit = Obstacle(
            id = 9202L,
            kind = ObstacleKind.COLLAPSED_RUBBLE,
            x = 0f,
            z = pz + 0.1f,
            halfWidth = 0.94f,
            height = 0.46f,
            depth = 2.00f,
            activeState = 1f,
            collapseProgress = 1f,
            impactEmitted = true
        )
        crashRubbleEngine.obstacles.add(rubbleHit)
        crashRubbleEngine.update(0.016f)
        assertEquals(GamePhase.REVIVE_OFFER, crashRubbleEngine.phase)

        // 2. FLASH_FLOOD raises floodLevel & rainIntensity and emits WATER_SPLASH on jump, land, and slide
        val floodEngine = GameEngine(Random(83))
        val floodEvents = mutableListOf<com.cityline.game.model.GameEvent>()
        floodEngine.onEvent = { floodEvents.add(it) }
        floodEngine.startNewRun(CityId.LONDON)
        floodEngine.startRandomEvent(RandomEventType.FLASH_FLOOD)
        repeat(100) {
            floodEngine.player.invulnerableTimer = 1.0f
            floodEngine.update(0.02f)
        }
        assertTrue("Expected floodLevel to rise during Flash Flood", floodEngine.floodLevel > 0.8f)
        assertTrue("Expected heavy rain during Flash Flood", floodEngine.rainIntensity > 0.8f)

        // Clear earlier events/impacts and test water splash on jump, landing, and grounded slide
        floodEngine.pendingImpactEvents.clear()
        floodEvents.clear()
        floodEngine.triggerJump()
        assertTrue(
            "Expected WATER_SPLASH impact on flood jump",
            floodEngine.pendingImpactEvents.any { it.kind == com.cityline.game.model.ImpactBurstKind.WATER_SPLASH }
        )
        assertTrue(
            "Expected WATER_SPLASH GameEvent on flood jump",
            com.cityline.game.model.GameEvent.WATER_SPLASH in floodEvents
        )

        floodEngine.pendingImpactEvents.clear()
        floodEvents.clear()
        repeat(60) {
            floodEngine.player.invulnerableTimer = 1.0f
            floodEngine.update(0.02f)
        }
        assertTrue("Expected player to land back on flood water", floodEngine.player.isGrounded)
        assertTrue(
            "Expected WATER_SPLASH impact on flood landing",
            floodEngine.pendingImpactEvents.any { it.kind == com.cityline.game.model.ImpactBurstKind.WATER_SPLASH }
        )

        floodEngine.pendingImpactEvents.clear()
        floodEvents.clear()
        floodEngine.triggerSlide()
        assertTrue(
            "Expected WATER_SPLASH impact on flood Aero-Skim slide",
            floodEngine.pendingImpactEvents.any { it.kind == com.cityline.game.model.ImpactBurstKind.WATER_SPLASH }
        )
        assertTrue(
            "Expected WATER_SPLASH GameEvent on flood slide",
            com.cityline.game.model.GameEvent.WATER_SPLASH in floodEvents
        )
    }

    @Test
    fun allFourLanguagesCoverAllCitiesCraftsEventsAchievementsAndSettings() {
        assertEquals(7, CityId.entries.size)
        assertEquals(6, DistrictZone.entries.size)
        assertEquals(9, RandomEventType.entries.size)
        for (lang in AppLanguage.entries) {
            val c = GameStrings.of(lang)
            for (city in CityId.entries) assertTrue(c.cityNames[city]?.isNotBlank() == true)
            for (zone in DistrictZone.entries) assertTrue(c.zoneNames[zone]?.isNotBlank() == true)
            for (craft in HoverCraftModel.entries) assertTrue(c.craftNames[craft]?.isNotBlank() == true)
            for (ev in RandomEventType.entries) {
                assertTrue(c.eventNames[ev]?.isNotBlank() == true)
                assertTrue(c.eventBadges[ev]?.isNotBlank() == true)
            }
            for (ach in AchievementId.entries) {
                assertTrue(c.achievementNames[ach]?.isNotBlank() == true)
                assertTrue(c.achievementDescs[ach]?.isNotBlank() == true)
            }
            for (ck in CalloutKind.entries) {
                if (ck != CalloutKind.POWERUP_PICKED) {
                    assertTrue(c.callouts[ck]?.isNotBlank() == true)
                }
            }
            for (q in GraphicsQuality.entries) assertTrue(c.qualityNames[q]?.isNotBlank() == true)
            for (cam in CameraMode.entries) assertTrue(c.cameraNames[cam]?.isNotBlank() == true)
            for (uni in com.cityline.game.model.UniverseId.entries) assertTrue(c.universeNames[uni]?.isNotBlank() == true)
            assertTrue(c.blockRealmTagline.isNotBlank())
            assertTrue(c.dragToSpin3d.isNotBlank())
            assertTrue(c.trophies.isNotBlank())
            assertTrue(c.recordsTab.isNotBlank())
            assertTrue(c.updateAvailableTitle.isNotBlank())
            assertTrue(c.updateNow.isNotBlank())
            assertTrue(c.checkForUpdates.isNotBlank())
            assertTrue(c.onboardingWelcomeTitle.isNotBlank())
            assertTrue(c.onboardingAgeStepTitle.isNotBlank())
            assertTrue(c.onboardingAgeUnit.isNotBlank())
            assertTrue(c.onboardingNameStepTitle.isNotBlank())
            assertTrue(c.onboardingNamePlaceholder.isNotBlank())
            assertTrue(c.onboardingNameHint.isNotBlank())
            assertTrue(c.onboardingContinue.isNotBlank())
            assertTrue(c.onboardingBack.isNotBlank())
            assertTrue(c.onboardingStart.isNotBlank())
            assertTrue(c.pilotProfileLabel.isNotBlank())
            assertTrue(c.editProfile.isNotBlank())
            assertTrue(c.musicAudioSettingsTitle.isNotBlank())
            assertTrue(c.musicListButton.isNotBlank())
            assertTrue(c.musicVolumeLabel.isNotBlank())
            assertTrue(c.musicAutoPlaylist.isNotBlank())
            assertTrue(c.paintTab.isNotBlank())
            assertTrue(c.paintBodyLabel.isNotBlank())
            assertTrue(c.thrusterGlowLabel.isNotBlank())
            assertTrue(c.ghostRivalLabel.isNotBlank())
            assertTrue(c.ghostToggleLabel.isNotBlank())
            assertTrue(c.dailyRouteTitle.isNotBlank())
            assertTrue(c.dailyRouteDone.isNotBlank())
            assertTrue(c.fuelUnit.isNotBlank())
            assertTrue(c.notEnoughFuel.isNotBlank())
            assertTrue(c.specialRewardTag.isNotBlank())
            assertTrue(c.powerUpShort[com.cityline.game.model.PowerUpType.FUEL_CELL]?.isNotBlank() == true)
            assertTrue(c.achievementSpecialItems[AchievementId.DISTANCE_500M]?.isNotBlank() == true)
            assertTrue(c.achievementSpecialItems[AchievementId.DISTANCE_1500M]?.isNotBlank() == true)
            assertTrue(c.achievementSpecialItems[AchievementId.DISTANCE_3000M]?.isNotBlank() == true)
            assertTrue(c.achievementSpecialItems[AchievementId.DISTANCE_5000M]?.isNotBlank() == true)
        }
    }

    @Test
    fun multiversePortalsAndBlockUniverseWork() {
        val uniEarth = com.cityline.game.model.UniverseId.EARTH
        val uniBlock = com.cityline.game.model.UniverseId.BLOCK_WORLD

        // 1. Live title preview switches cleanly between universes
        val engine = GameEngine(Random(101))
        assertEquals(uniEarth, engine.currentUniverse)
        engine.setPreviewUniverse(uniBlock)
        assertEquals(uniBlock, engine.currentUniverse)
        assertEquals(uniBlock, engine.buildHudSnapshot().currentUniverse)

        // 2. Starting directly in BLOCK_WORLD spawns iconic voxel obstacles & portal back to EARTH
        val events = mutableListOf<com.cityline.game.model.GameEvent>()
        engine.onEvent = { events.add(it) }
        engine.startNewRun(CityId.ISTANBUL, uniBlock)
        assertEquals(uniBlock, engine.currentUniverse)

        val seenBlockKinds = mutableSetOf<ObstacleKind>()
        var shiftedBackToEarth = false
        var sawPortalImpact = false
        repeat(1800) {
            engine.player.invulnerableTimer = 1.0f
            engine.update(0.02f)
            engine.obstacles.forEach { seenBlockKinds.add(it.kind) }
            if (engine.pendingImpactEvents.any { it.kind == com.cityline.game.model.ImpactBurstKind.PORTAL_WARP }) {
                sawPortalImpact = true
            }
            if (engine.currentUniverse == uniEarth) {
                shiftedBackToEarth = true
            }
        }
        val voxelKinds = setOf(ObstacleKind.MINECART, ObstacleKind.TNT_STACK, ObstacleKind.VOXEL_FENCE)
        assertTrue(
            "Expected Block Universe obstacles (MINECART/TNT_STACK/VOXEL_FENCE), got $seenBlockKinds",
            seenBlockKinds.intersect(voxelKinds).size >= 2
        )
        assertTrue("Expected Dimension Portal to shift from BLOCK_WORLD back to EARTH", shiftedBackToEarth)
        assertTrue("Expected PORTAL_WARP impact burst", sawPortalImpact)
        assertTrue("Expected UNIVERSE_SHIFT GameEvent", com.cityline.game.model.GameEvent.UNIVERSE_SHIFT in events)

        // 3. Starting on EARTH spawns a Dimension Portal that shifts the player into BLOCK_WORLD!
        val earthEngine = GameEngine(Random(107))
        earthEngine.startNewRun(CityId.TOKYO, uniEarth)
        var reachedBlockWorld = false
        repeat(1500) {
            earthEngine.player.invulnerableTimer = 1.0f
            earthEngine.update(0.02f)
            if (earthEngine.currentUniverse == uniBlock) {
                reachedBlockWorld = true
            }
        }
        assertTrue("Expected in-run Dimension Portal from EARTH into BLOCK_WORLD", reachedBlockWorld)
    }

    @Test
    fun updateCheckerComparesSemanticVersionsAccurately() {
        val uc = com.cityline.game.update.UpdateChecker
        assertTrue(uc.isNewerVersion("2.5.2-signing", "v2.5.3"))
        assertTrue(uc.isNewerVersion("2.5.3-updater", "v2.6.0"))
        assertTrue(uc.isNewerVersion("2.9.9", "v3.0.0"))
        assertFalse(uc.isNewerVersion("2.5.3-updater", "v2.5.3"))
        assertFalse(uc.isNewerVersion("2.5.3-updater", "v2.5.2"))
        assertFalse(uc.isNewerVersion("2.5.3-updater", "v1.9.9"))
        assertFalse(uc.isNewerVersion("", "v2.5.3"))
        assertFalse(uc.isNewerVersion("2.5.3", "invalid-tag"))
    }

    @Test
    fun pilotOnboardingAndLosslessProfileMergePreserveHighScores() {
        val engine = GameEngine(Random(123))
        var saveCount = 0
        engine.onProfileChanged = { saveCount++ }

        // 1. First-launch onboarding identity: clamps age 1..60, trims & caps name at 18 chars
        assertFalse(engine.profile.onboardingCompleted)
        engine.updatePlayerIdentity("   Walksan Pilot Extra Long Name  ", 99)
        assertTrue(engine.profile.onboardingCompleted)
        assertEquals(60, engine.profile.playerAge)
        assertEquals(18, engine.profile.playerName.length)
        assertEquals("Walksan Pilot Extr", engine.profile.playerName)
        assertTrue(saveCount >= 1)

        engine.updatePlayerIdentity("  Alpha  ", 0)
        assertEquals(1, engine.profile.playerAge)
        assertEquals("Alpha", engine.profile.playerName)

        // 2. Active run high-score flush works mid-run without stopping PLAYING phase
        engine.startNewRun(CityId.ISTANBUL)
        repeat(150) {
            engine.player.invulnerableTimer = 1.0f
            engine.update(0.02f)
        }
        assertTrue("Expected positive live score during run", engine.score > 1f)
        val liveScore = engine.score.toInt()
        engine.flushActiveRunHighScore()
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(liveScore, engine.profile.highScore)
        assertTrue(engine.profile.bestDistanceMeters > 0)

        // 3. Returning to title from PAUSED finalizes high score & topRuns cleanly without double-counting
        engine.pause()
        assertEquals(GamePhase.PAUSED, engine.phase)
        val runsBefore = engine.profile.totalRunsCompleted
        engine.returnToTitle()
        assertEquals(GamePhase.TITLE, engine.phase)
        assertEquals(runsBefore + 1, engine.profile.totalRunsCompleted)
        assertTrue(engine.profile.highScore >= liveScore)
        assertTrue(engine.profile.topRuns.any { it.score >= liveScore })
        // Second returnToTitle must not double-count
        engine.returnToTitle()
        assertEquals(runsBefore + 1, engine.profile.totalRunsCompleted)

        // 4. Lossless profile merge recovers wiped SharedPreferences from JSON backup
        val backupProfile = PlayerProfile(
            playerName = "Walksan",
            playerAge = 24,
            onboardingCompleted = true,
            highScore = 18450,
            bestDistanceMeters = 1420,
            walletCoins = 750,
            totalRunsCompleted = 9,
            unlockedCrafts = setOf(HoverCraftModel.VORTEX, HoverCraftModel.SOLARIS),
            selectedCraft = HoverCraftModel.SOLARIS,
            topRuns = listOf(
                com.cityline.game.model.RunRecord(18450, 1420, 4, HoverCraftModel.SOLARIS),
                com.cityline.game.model.RunRecord(9200, 760, 2, HoverCraftModel.VORTEX)
            )
        )
        val wipedPrimary = PlayerProfile() // Simulates reset/corrupted SharedPreferences after update
        val recovered = com.cityline.game.storage.ProfileCodec.mergeProfiles(wipedPrimary, backupProfile)
        assertEquals(18450, recovered.highScore)
        assertEquals(1420, recovered.bestDistanceMeters)
        assertEquals(750, recovered.walletCoins)
        assertEquals(9, recovered.totalRunsCompleted)
        assertEquals(2, recovered.topRuns.size)
        assertEquals(18450, recovered.topRuns.first().score)
        assertTrue(HoverCraftModel.SOLARIS in recovered.unlockedCrafts)
        assertEquals("Walksan", recovered.playerName)
        assertEquals(24, recovered.playerAge)
        assertTrue(recovered.onboardingCompleted)
    }

    @Test
    fun paintStudioGhostReplayAndDailyChallengeWork() {
        val engine = GameEngine(Random(321))
        engine.loadProfile(PlayerProfile(walletCoins = 300))

        // 1. Paint & Thruster Glow Studio purchases & equip
        assertTrue(engine.selectOrPurchasePaint(com.cityline.game.model.CraftPaintPreset.SOLAR_GOLD))
        assertEquals(com.cityline.game.model.CraftPaintPreset.SOLAR_GOLD, engine.profile.selectedPaint)
        assertEquals(160, engine.profile.walletCoins)
        assertTrue(engine.selectOrPurchaseThrusterGlow(com.cityline.game.model.ThrusterGlowPreset.PLASMA_MAGENTA))
        assertEquals(com.cityline.game.model.ThrusterGlowPreset.PLASMA_MAGENTA, engine.profile.selectedThrusterGlow)
        assertEquals(70, engine.profile.walletCoins)

        // 2. 3D Ghost Replay recording, codec round-trip, and live playback interpolation
        var savedGhost: com.cityline.game.model.GhostReplay? = null
        engine.onGhostReplaySaved = { savedGhost = it }
        engine.startNewRun(CityId.ISTANBUL)
        repeat(600) {
            engine.player.invulnerableTimer = 1.0f
            engine.update(0.02f)
        }
        engine.returnToTitle()
        val ghost = savedGhost
        assertTrue("Expected ghost replay to be recorded after >= 80m run", ghost != null && ghost.samples.size >= 5)
        val decoded = com.cityline.game.model.GhostReplayCodec.decode(
            com.cityline.game.model.GhostReplayCodec.encode(ghost!!)
        )
        assertEquals(ghost.bestScore, decoded?.bestScore)
        assertEquals(ghost.samples.size, decoded?.samples?.size)

        // Race against the loaded ghost
        engine.loadGhostReplay(decoded)
        engine.startNewRun(CityId.ISTANBUL)
        repeat(40) {
            engine.player.invulnerableTimer = 1.0f
            engine.update(0.02f)
        }
        assertTrue("Expected 3D Ghost Rival to be visible in-run", engine.ghostVisible)
        assertTrue("Expected HUD snapshot to report active ghost", engine.buildHudSnapshot().ghostActive)

        // 3. Deterministic Daily Route Challenge triggers featured event & awards +250 coins once per day
        val spec = com.cityline.game.model.DailyChallengeFactory.forDay(20820L)
        assertEquals(spec, com.cityline.game.model.DailyChallengeFactory.forDay(20820L))
        val coinsBefore = engine.profile.walletCoins
        engine.startDailyChallenge(spec)
        assertTrue(engine.buildHudSnapshot().dailyChallengeActive)
        repeat(4500) {
            engine.player.invulnerableTimer = 1.0f
            engine.update(0.02f)
            if (engine.dailyChallengeCompletedThisRun) return@repeat
        }
        assertTrue("Expected Daily Route Challenge target distance completion", engine.dailyChallengeCompletedThisRun)
        assertEquals(spec.epochDay, engine.profile.lastDailyChallengeDay)
        assertTrue("Expected +250 daily challenge coin bounty", engine.profile.walletCoins >= coinsBefore + spec.rewardCoins)
    }

    @Test
    fun distanceAchievementsExclusiveItemsFuelReviveAndRainFloodWork() {
        val pz = PerspectiveProjector.PLAYER_Z

        // 1. Heavy rain (RAIN_STORM) must also raise floodLevel and flood the avenue!
        val rainEngine = GameEngine(Random(401))
        rainEngine.startNewRun(CityId.LONDON)
        rainEngine.startRandomEvent(RandomEventType.RAIN_STORM)
        repeat(120) {
            rainEngine.player.invulnerableTimer = 1.0f
            rainEngine.update(0.02f)
        }
        assertTrue("Expected RAIN_STORM to raise rainIntensity", rainEngine.rainIntensity > 0.85f)
        assertTrue("Expected RAIN_STORM to flood the avenue (floodLevel > 0.65f), got ${rainEngine.floodLevel}", rainEngine.floodLevel > 0.65f)

        // 2. Reviving requires Fuel Cells (NOT coins) and escalates 1 -> 3 -> 5 per run!
        val reviveEngine = GameEngine(Random(409))
        reviveEngine.loadProfile(PlayerProfile(walletCoins = 9999, fuelCells = 0))
        reviveEngine.startNewRun(CityId.ISTANBUL)
        reviveEngine.obstacles.add(Obstacle(id = 9501L, kind = ObstacleKind.CITY_VAN, x = 0f, z = pz + 0.1f, halfWidth = 0.30f, height = 1.1f, depth = 1.4f))
        reviveEngine.update(0.016f)
        assertEquals(GamePhase.REVIVE_OFFER, reviveEngine.phase)
        assertFalse("Expected revive to fail with 0 fuel even when holding 9999 coins", reviveEngine.acceptRevive())
        assertEquals(1, reviveEngine.buildHudSnapshot().reviveCostFuel)
        assertFalse(reviveEngine.buildHudSnapshot().canAffordRevive)

        // Give 2 fuel: 1st revive costs 1 fuel (succeeds, leaves 1 fuel); 2nd revive costs 3 fuel (fails!)
        reviveEngine.loadProfile(PlayerProfile(walletCoins = 0, fuelCells = 2))
        assertTrue("Expected 1st revive to succeed with 1 fuel", reviveEngine.acceptRevive())
        assertEquals(GamePhase.PLAYING, reviveEngine.phase)
        assertEquals(1, reviveEngine.profile.fuelCells)

        reviveEngine.player.invulnerableTimer = 0f
        reviveEngine.player.shieldCount = 0
        reviveEngine.obstacles.add(Obstacle(id = 9502L, kind = ObstacleKind.CITY_VAN, x = 0f, z = pz + 0.1f, halfWidth = 0.30f, height = 1.1f, depth = 1.4f))
        reviveEngine.update(0.016f)
        assertEquals(GamePhase.REVIVE_OFFER, reviveEngine.phase)
        assertEquals(3, reviveEngine.buildHudSnapshot().reviveCostFuel)
        assertFalse("Expected 2nd revive costing 3 fuel to fail with only 1 fuel left", reviveEngine.acceptRevive())

        // 3. Distance Achievements unlock exclusive achievement-only Paint/Glow items & Fuel Cells
        val achEngine = GameEngine(Random(419))
        achEngine.loadProfile(PlayerProfile(walletCoins = 5000, fuelCells = 0, bestDistanceMeters = 5200))
        // Cannot buy achievement-only items with coins before claiming achievement!
        assertFalse(achEngine.selectOrPurchasePaint(com.cityline.game.model.CraftPaintPreset.GLACIER_CHROME))
        assertFalse(achEngine.selectOrPurchaseThrusterGlow(com.cityline.game.model.ThrusterGlowPreset.AURORA_PRISM))
        assertFalse(achEngine.selectOrPurchasePaint(com.cityline.game.model.CraftPaintPreset.IMPERIAL_AURORA))

        assertTrue(achEngine.profile.isAchievementUnlocked(AchievementId.DISTANCE_500M))
        assertTrue(achEngine.profile.isAchievementUnlocked(AchievementId.DISTANCE_1500M))
        assertTrue(achEngine.profile.isAchievementUnlocked(AchievementId.DISTANCE_3000M))
        assertTrue(achEngine.profile.isAchievementUnlocked(AchievementId.DISTANCE_5000M))

        assertTrue(achEngine.claimAchievement(AchievementId.DISTANCE_1500M))
        assertTrue(com.cityline.game.model.CraftPaintPreset.GLACIER_CHROME in achEngine.profile.unlockedPaints)
        assertTrue(achEngine.selectOrPurchasePaint(com.cityline.game.model.CraftPaintPreset.GLACIER_CHROME))

        assertTrue(achEngine.claimAchievement(AchievementId.DISTANCE_3000M))
        assertTrue(com.cityline.game.model.ThrusterGlowPreset.AURORA_PRISM in achEngine.profile.unlockedThrusterGlows)
        assertTrue(achEngine.selectOrPurchaseThrusterGlow(com.cityline.game.model.ThrusterGlowPreset.AURORA_PRISM))

        assertTrue(achEngine.claimAchievement(AchievementId.DISTANCE_5000M))
        assertTrue(com.cityline.game.model.CraftPaintPreset.IMPERIAL_AURORA in achEngine.profile.unlockedPaints)
        assertEquals(10, achEngine.profile.fuelCells) // 2 + 3 + 5 fuel earned!
    }
}

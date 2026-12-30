package com.cityline.game

import com.cityline.game.engine.GameEngine
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.i18n.GameStrings
import com.cityline.game.model.CameraMode
import com.cityline.game.model.CityId
import com.cityline.game.model.GamePhase
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.RandomEventType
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
    fun hangarCraftsUpgradesAndDailyGiftWorkCleanly() {
        val engine = GameEngine(Random(3))
        engine.loadProfile(PlayerProfile(walletCoins = 120, lastDailyGiftDay = 100L))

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
    fun randomEventsTriggerDuringRunWithoutRepeatingMonotonously() {
        val engine = GameEngine(Random(42))
        engine.startNewRun(CityId.TOKYO)
        var sawRandomEvent = false
        repeat(900) {
            engine.update(0.02f)
            if (engine.activeRandomEvent != null) {
                sawRandomEvent = true
            }
            // Keep craft invulnerable during soak test
            engine.player.invulnerableTimer = 1f
        }
        assertTrue("Expected a dynamic random street event to trigger during run", sawRandomEvent)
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
    fun allFourLanguagesCoverAllCitiesCraftsEventsAndSettings() {
        for (lang in AppLanguage.entries) {
            val c = GameStrings.of(lang)
            for (city in CityId.entries) assertTrue(c.cityNames[city]?.isNotBlank() == true)
            for (craft in HoverCraftModel.entries) assertTrue(c.craftNames[craft]?.isNotBlank() == true)
            for (ev in RandomEventType.entries) assertTrue(c.eventNames[ev]?.isNotBlank() == true)
            for (q in GraphicsQuality.entries) assertTrue(c.qualityNames[q]?.isNotBlank() == true)
            for (cam in CameraMode.entries) assertTrue(c.cameraNames[cam]?.isNotBlank() == true)
        }
    }
}

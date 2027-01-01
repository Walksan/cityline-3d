package com.cityline.game.storage

import android.content.Context
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.model.AchievementId
import com.cityline.game.model.CameraMode
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.MissionFactory
import com.cityline.game.model.MissionItem
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.RunRecord
import com.cityline.game.model.UpgradeId

class GameStorage(context: Context) {
    private val prefs = context.getSharedPreferences("cityline_3d_prefs", Context.MODE_PRIVATE)

    var language: AppLanguage
        get() = AppLanguage.fromCode(prefs.getString("language", null))
        set(value) = prefs.edit().putString("language", value.code).apply()

    fun loadSettings(): GameSettings {
        val quality = runCatching {
            GraphicsQuality.valueOf(prefs.getString("gfx_quality", GraphicsQuality.HIGH.name)!!)
        }.getOrDefault(GraphicsQuality.HIGH)
        val camera = runCatching {
            CameraMode.valueOf(prefs.getString("cam_mode", CameraMode.DYNAMIC.name)!!)
        }.getOrDefault(CameraMode.DYNAMIC)
        return GameSettings(
            graphicsQuality = quality,
            cameraMode = camera,
            steeringSensitivity = prefs.getFloat("steer_sens", 1.0f).coerceIn(0.6f, 1.8f),
            showTelemetry = prefs.getBoolean("show_telemetry", true),
            soundEnabled = prefs.getBoolean("sound_enabled", true),
            hapticsEnabled = prefs.getBoolean("haptics_enabled", true)
        )
    }

    fun saveSettings(settings: GameSettings) {
        prefs.edit()
            .putString("gfx_quality", settings.graphicsQuality.name)
            .putString("cam_mode", settings.cameraMode.name)
            .putFloat("steer_sens", settings.steeringSensitivity)
            .putBoolean("show_telemetry", settings.showTelemetry)
            .putBoolean("sound_enabled", settings.soundEnabled)
            .putBoolean("haptics_enabled", settings.hapticsEnabled)
            .apply()
    }

    fun loadProfile(): PlayerProfile {
        val setLevel = prefs.getInt("mission_set_level", 1).coerceAtLeast(1)
        val defaultMissions = MissionFactory.createSet(setLevel)
        val loadedMissions = defaultMissions.mapIndexed { idx, def ->
            val savedKind = prefs.getString("m_${idx}_kind", null)
            if (savedKind == def.kind.name) {
                MissionItem(
                    kind = def.kind,
                    target = prefs.getInt("m_${idx}_target", def.target),
                    progress = prefs.getInt("m_${idx}_prog", 0)
                )
            } else def
        }

        val upgrades = UpgradeId.entries.associateWith { id ->
            prefs.getInt("upg_${id.name}", 1).coerceIn(1, id.maxLevel)
        }

        val unlockedRaw = prefs.getStringSet("unlocked_crafts", setOf(HoverCraftModel.VORTEX.id))
            ?: setOf(HoverCraftModel.VORTEX.id)
        val unlocked = unlockedRaw.map { HoverCraftModel.fromId(it) }.toSet() + HoverCraftModel.VORTEX
        val selected = HoverCraftModel.fromId(prefs.getString("selected_craft", HoverCraftModel.VORTEX.id))

        val claimedRaw = prefs.getStringSet("claimed_achievements", emptySet()) ?: emptySet()
        val claimed = claimedRaw.mapNotNull { name ->
            runCatching { AchievementId.valueOf(name) }.getOrNull()
        }.toSet()

        val topRuns = mutableListOf<RunRecord>()
        val runCount = prefs.getInt("top_runs_count", 0).coerceIn(0, 5)
        for (i in 0 until runCount) {
            val sc = prefs.getInt("tr_${i}_score", 0)
            if (sc > 0) {
                topRuns.add(
                    RunRecord(
                        score = sc,
                        distanceMeters = prefs.getInt("tr_${i}_dist", 0),
                        citiesVisited = prefs.getInt("tr_${i}_cities", 1),
                        craft = HoverCraftModel.fromId(prefs.getString("tr_${i}_craft", HoverCraftModel.VORTEX.id))
                    )
                )
            }
        }

        return PlayerProfile(
            highScore = prefs.getInt("high_score", 0),
            bestDistanceMeters = prefs.getInt("best_distance", 0),
            walletCoins = prefs.getInt("wallet_coins", 0),
            totalPuzzlesSolved = prefs.getInt("total_puzzles", 0),
            totalRunsCompleted = prefs.getInt("total_runs", 0),
            totalSkyRingsPassed = prefs.getInt("total_rings", 0),
            totalCloseCalls = prefs.getInt("total_grazes", 0),
            totalBossesEscaped = prefs.getInt("total_bosses", 0),
            unlockedCitiesCount = prefs.getInt("unlocked_cities", 1).coerceIn(1, com.cityline.game.model.CityId.entries.size),
            missionSetLevel = setLevel,
            missions = loadedMissions,
            upgrades = upgrades,
            unlockedCrafts = unlocked,
            selectedCraft = if (selected in unlocked) selected else HoverCraftModel.VORTEX,
            claimedAchievements = claimed,
            topRuns = topRuns,
            lastDailyGiftDay = prefs.getLong("last_daily_day", 0L)
        )
    }

    fun saveProfile(profile: PlayerProfile) {
        val editor = prefs.edit()
            .putInt("high_score", profile.highScore)
            .putInt("best_distance", profile.bestDistanceMeters)
            .putInt("wallet_coins", profile.walletCoins)
            .putInt("total_puzzles", profile.totalPuzzlesSolved)
            .putInt("total_runs", profile.totalRunsCompleted)
            .putInt("total_rings", profile.totalSkyRingsPassed)
            .putInt("total_grazes", profile.totalCloseCalls)
            .putInt("total_bosses", profile.totalBossesEscaped)
            .putInt("unlocked_cities", profile.unlockedCitiesCount)
            .putInt("mission_set_level", profile.missionSetLevel)
            .putStringSet("unlocked_crafts", profile.unlockedCrafts.map { it.id }.toSet())
            .putString("selected_craft", profile.selectedCraft.id)
            .putStringSet("claimed_achievements", profile.claimedAchievements.map { it.name }.toSet())
            .putLong("last_daily_day", profile.lastDailyGiftDay)

        profile.missions.forEachIndexed { idx, m ->
            editor.putString("m_${idx}_kind", m.kind.name)
            editor.putInt("m_${idx}_target", m.target)
            editor.putInt("m_${idx}_prog", m.progress)
        }
        profile.upgrades.forEach { (id, level) ->
            editor.putInt("upg_${id.name}", level)
        }
        val top5 = profile.topRuns.take(5)
        editor.putInt("top_runs_count", top5.size)
        top5.forEachIndexed { idx, r ->
            editor.putInt("tr_${idx}_score", r.score)
            editor.putInt("tr_${idx}_dist", r.distanceMeters)
            editor.putInt("tr_${idx}_cities", r.citiesVisited)
            editor.putString("tr_${idx}_craft", r.craft.id)
        }
        editor.apply()
    }
}

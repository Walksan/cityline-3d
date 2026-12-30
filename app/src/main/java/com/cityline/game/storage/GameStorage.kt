package com.cityline.game.storage

import android.content.Context
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.model.CameraMode
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.MissionFactory
import com.cityline.game.model.MissionItem
import com.cityline.game.model.PlayerProfile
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
            } else {
                def
            }
        }

        val upgrades = UpgradeId.entries.associateWith { id ->
            prefs.getInt("upg_${id.name}", 1).coerceIn(1, id.maxLevel)
        }

        val unlockedRaw = prefs.getStringSet("unlocked_crafts", setOf(HoverCraftModel.VORTEX.id))
            ?: setOf(HoverCraftModel.VORTEX.id)
        val unlocked = unlockedRaw.map { HoverCraftModel.fromId(it) }.toSet() + HoverCraftModel.VORTEX
        val selected = HoverCraftModel.fromId(prefs.getString("selected_craft", HoverCraftModel.VORTEX.id))

        return PlayerProfile(
            highScore = prefs.getInt("high_score", 0),
            bestDistanceMeters = prefs.getInt("best_distance", 0),
            walletCoins = prefs.getInt("wallet_coins", 0),
            totalPuzzlesSolved = prefs.getInt("total_puzzles", 0),
            unlockedCitiesCount = prefs.getInt("unlocked_cities", 1).coerceIn(1, 5),
            missionSetLevel = setLevel,
            missions = loadedMissions,
            upgrades = upgrades,
            unlockedCrafts = unlocked,
            selectedCraft = if (selected in unlocked) selected else HoverCraftModel.VORTEX,
            lastDailyGiftDay = prefs.getLong("last_daily_day", 0L)
        )
    }

    fun saveProfile(profile: PlayerProfile) {
        val editor = prefs.edit()
            .putInt("high_score", profile.highScore)
            .putInt("best_distance", profile.bestDistanceMeters)
            .putInt("wallet_coins", profile.walletCoins)
            .putInt("total_puzzles", profile.totalPuzzlesSolved)
            .putInt("unlocked_cities", profile.unlockedCitiesCount)
            .putInt("mission_set_level", profile.missionSetLevel)
            .putStringSet("unlocked_crafts", profile.unlockedCrafts.map { it.id }.toSet())
            .putString("selected_craft", profile.selectedCraft.id)
            .putLong("last_daily_day", profile.lastDailyGiftDay)

        profile.missions.forEachIndexed { idx, m ->
            editor.putString("m_${idx}_kind", m.kind.name)
            editor.putInt("m_${idx}_target", m.target)
            editor.putInt("m_${idx}_prog", m.progress)
        }
        profile.upgrades.forEach { (id, level) ->
            editor.putInt("upg_${id.name}", level)
        }
        editor.apply()
    }
}

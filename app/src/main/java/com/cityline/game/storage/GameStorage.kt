package com.cityline.game.storage

import android.content.Context
import com.cityline.game.i18n.AppLanguage
import com.cityline.game.model.AchievementId
import com.cityline.game.model.CameraMode
import com.cityline.game.model.CityId
import com.cityline.game.model.CraftPaintPreset
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GhostReplay
import com.cityline.game.model.GhostReplayCodec
import com.cityline.game.model.GraphicsQuality
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.MissionFactory
import com.cityline.game.model.MissionItem
import com.cityline.game.model.MissionKind
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.RunRecord
import com.cityline.game.model.ThrusterGlowPreset
import com.cityline.game.model.UpgradeId
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Pure-Kotlin JSON codec & lossless profile merger for crash-proof dual persistence.
 * Survives app updates, abrupt process kills during APK installation, and XML corruption!
 */
object ProfileCodec {
    fun toJson(profile: PlayerProfile): String {
        val obj = JSONObject()
        obj.put("player_name", profile.playerName)
        obj.put("player_age", profile.playerAge)
        obj.put("onboarding_done", profile.onboardingCompleted)
        obj.put("high_score", profile.highScore)
        obj.put("best_distance", profile.bestDistanceMeters)
        obj.put("wallet_coins", profile.walletCoins)
        obj.put("fuel_cells", profile.fuelCells)
        obj.put("total_puzzles", profile.totalPuzzlesSolved)
        obj.put("total_runs", profile.totalRunsCompleted)
        obj.put("total_rings", profile.totalSkyRingsPassed)
        obj.put("total_grazes", profile.totalCloseCalls)
        obj.put("total_bosses", profile.totalBossesEscaped)
        obj.put("unlocked_cities", profile.unlockedCitiesCount)
        obj.put("mission_set_level", profile.missionSetLevel)
        obj.put("selected_craft", profile.selectedCraft.id)
        obj.put("selected_paint", profile.selectedPaint.id)
        obj.put("selected_glow", profile.selectedThrusterGlow.id)
        obj.put("last_daily_day", profile.lastDailyGiftDay)
        obj.put("last_daily_challenge_day", profile.lastDailyChallengeDay)

        val craftsArr = JSONArray()
        profile.unlockedCrafts.forEach { craftsArr.put(it.id) }
        obj.put("unlocked_crafts", craftsArr)

        val paintsArr = JSONArray()
        profile.unlockedPaints.forEach { paintsArr.put(it.id) }
        obj.put("unlocked_paints", paintsArr)

        val glowsArr = JSONArray()
        profile.unlockedThrusterGlows.forEach { glowsArr.put(it.id) }
        obj.put("unlocked_glows", glowsArr)

        val achArr = JSONArray()
        profile.claimedAchievements.forEach { achArr.put(it.name) }
        obj.put("claimed_achievements", achArr)

        val upgObj = JSONObject()
        profile.upgrades.forEach { (id, lvl) -> upgObj.put(id.name, lvl) }
        obj.put("upgrades", upgObj)

        val missArr = JSONArray()
        profile.missions.forEach { m ->
            missArr.put(
                JSONObject()
                    .put("kind", m.kind.name)
                    .put("target", m.target)
                    .put("progress", m.progress)
            )
        }
        obj.put("missions", missArr)

        val runsArr = JSONArray()
        profile.topRuns.take(5).forEach { r ->
            runsArr.put(
                JSONObject()
                    .put("score", r.score)
                    .put("dist", r.distanceMeters)
                    .put("cities", r.citiesVisited)
                    .put("craft", r.craft.id)
            )
        }
        obj.put("top_runs", runsArr)
        return obj.toString()
    }

    fun fromJson(raw: String): PlayerProfile? = runCatching {
        val obj = JSONObject(raw)
        val setLevel = obj.optInt("mission_set_level", 1).coerceAtLeast(1)
        val defaultMissions = MissionFactory.createSet(setLevel)
        val missArr = obj.optJSONArray("missions")
        val loadedMissions = defaultMissions.mapIndexed { idx, def ->
            val mObj = missArr?.optJSONObject(idx)
            val savedKind = mObj?.optString("kind", "")
            if (savedKind == def.kind.name) {
                MissionItem(
                    kind = def.kind,
                    target = mObj.optInt("target", def.target),
                    progress = mObj.optInt("progress", 0)
                )
            } else def
        }

        val upgObj = obj.optJSONObject("upgrades")
        val upgrades = UpgradeId.entries.associateWith { id ->
            (upgObj?.optInt(id.name, 1) ?: 1).coerceIn(1, id.maxLevel)
        }

        val craftsSet = mutableSetOf(HoverCraftModel.VORTEX)
        val craftsArr = obj.optJSONArray("unlocked_crafts")
        if (craftsArr != null) {
            for (i in 0 until craftsArr.length()) {
                craftsSet.add(HoverCraftModel.fromId(craftsArr.optString(i)))
            }
        }
        val selected = HoverCraftModel.fromId(obj.optString("selected_craft", HoverCraftModel.VORTEX.id))

        val paintsSet = mutableSetOf(CraftPaintPreset.FACTORY, CraftPaintPreset.CRIMSON_ALPHA)
        val paintsArr = obj.optJSONArray("unlocked_paints")
        if (paintsArr != null) {
            for (i in 0 until paintsArr.length()) {
                paintsSet.add(CraftPaintPreset.fromId(paintsArr.optString(i)))
            }
        }
        val selectedPaint = CraftPaintPreset.fromId(obj.optString("selected_paint", CraftPaintPreset.FACTORY.id))

        val glowsSet = mutableSetOf(ThrusterGlowPreset.STOCK, ThrusterGlowPreset.ICE_CYAN)
        val glowsArr = obj.optJSONArray("unlocked_glows")
        if (glowsArr != null) {
            for (i in 0 until glowsArr.length()) {
                glowsSet.add(ThrusterGlowPreset.fromId(glowsArr.optString(i)))
            }
        }
        val selectedGlow = ThrusterGlowPreset.fromId(obj.optString("selected_glow", ThrusterGlowPreset.STOCK.id))

        val claimed = mutableSetOf<AchievementId>()
        val achArr = obj.optJSONArray("claimed_achievements")
        if (achArr != null) {
            for (i in 0 until achArr.length()) {
                runCatching { AchievementId.valueOf(achArr.optString(i)) }.getOrNull()?.let { claimed.add(it) }
            }
        }

        val topRuns = mutableListOf<RunRecord>()
        val runsArr = obj.optJSONArray("top_runs")
        if (runsArr != null) {
            for (i in 0 until minOf(5, runsArr.length())) {
                val rObj = runsArr.optJSONObject(i) ?: continue
                val sc = rObj.optInt("score", 0)
                if (sc > 0) {
                    topRuns.add(
                        RunRecord(
                            score = sc,
                            distanceMeters = rObj.optInt("dist", 0),
                            citiesVisited = rObj.optInt("cities", 1),
                            craft = HoverCraftModel.fromId(rObj.optString("craft", HoverCraftModel.VORTEX.id))
                        )
                    )
                }
            }
        }

        PlayerProfile(
            playerName = obj.optString("player_name", "").trim(),
            playerAge = obj.optInt("player_age", 0).coerceIn(0, 60),
            onboardingCompleted = obj.optBoolean("onboarding_done", false),
            highScore = obj.optInt("high_score", 0).coerceAtLeast(0),
            bestDistanceMeters = obj.optInt("best_distance", 0).coerceAtLeast(0),
            walletCoins = obj.optInt("wallet_coins", 0).coerceAtLeast(0),
            fuelCells = obj.optInt("fuel_cells", 2).coerceAtLeast(0),
            totalPuzzlesSolved = obj.optInt("total_puzzles", 0).coerceAtLeast(0),
            totalRunsCompleted = obj.optInt("total_runs", 0).coerceAtLeast(0),
            totalSkyRingsPassed = obj.optInt("total_rings", 0).coerceAtLeast(0),
            totalCloseCalls = obj.optInt("total_grazes", 0).coerceAtLeast(0),
            totalBossesEscaped = obj.optInt("total_bosses", 0).coerceAtLeast(0),
            unlockedCitiesCount = obj.optInt("unlocked_cities", 1).coerceIn(1, CityId.entries.size),
            missionSetLevel = setLevel,
            missions = loadedMissions,
            upgrades = upgrades,
            unlockedCrafts = craftsSet,
            selectedCraft = if (selected in craftsSet) selected else HoverCraftModel.VORTEX,
            unlockedPaints = paintsSet,
            selectedPaint = if (selectedPaint in paintsSet) selectedPaint else CraftPaintPreset.FACTORY,
            unlockedThrusterGlows = glowsSet,
            selectedThrusterGlow = if (selectedGlow in glowsSet) selectedGlow else ThrusterGlowPreset.STOCK,
            claimedAchievements = claimed,
            topRuns = topRuns.sortedByDescending { it.score }.take(5),
            lastDailyGiftDay = obj.optLong("last_daily_day", 0L),
            lastDailyChallengeDay = obj.optLong("last_daily_challenge_day", 0L)
        )
    }.getOrNull()

    /**
     * Lossless merge of two profile snapshots (e.g., SharedPreferences + JSON backup).
     * Never loses high scores, top records, unlocked crafts, paints, upgrades, or pilot identity!
     */
    fun mergeProfiles(primary: PlayerProfile, backup: PlayerProfile?): PlayerProfile {
        if (backup == null) return primary
        val mergedRuns = (primary.topRuns + backup.topRuns)
            .distinctBy { Triple(it.score, it.distanceMeters, it.craft) }
            .sortedByDescending { it.score }
            .take(5)
        val mergedBestScore = maxOf(
            primary.highScore,
            backup.highScore,
            mergedRuns.firstOrNull()?.score ?: 0
        )
        val mergedBestDist = maxOf(
            primary.bestDistanceMeters,
            backup.bestDistanceMeters,
            mergedRuns.maxOfOrNull { it.distanceMeters } ?: 0
        )
        val mergedCrafts = primary.unlockedCrafts + backup.unlockedCrafts + HoverCraftModel.VORTEX
        val mergedPaints = primary.unlockedPaints + backup.unlockedPaints + CraftPaintPreset.FACTORY + CraftPaintPreset.CRIMSON_ALPHA
        val mergedGlows = primary.unlockedThrusterGlows + backup.unlockedThrusterGlows + ThrusterGlowPreset.STOCK + ThrusterGlowPreset.ICE_CYAN
        val mergedUpgrades = UpgradeId.entries.associateWith { id ->
            maxOf(primary.upgrades[id] ?: 1, backup.upgrades[id] ?: 1).coerceIn(1, id.maxLevel)
        }
        val mergedMissionLvl = maxOf(primary.missionSetLevel, backup.missionSetLevel)
        val mergedMissions = when {
            primary.missionSetLevel > backup.missionSetLevel -> primary.missions
            backup.missionSetLevel > primary.missionSetLevel -> backup.missions
            else -> primary.missions.mapIndexed { idx, pm ->
                val bm = backup.missions.getOrNull(idx)
                if (bm != null && bm.kind == pm.kind) {
                    pm.copy(progress = maxOf(pm.progress, bm.progress))
                } else pm
            }
        }
        val name = primary.playerName.ifBlank { backup.playerName }
        val age = if (primary.playerAge > 0) primary.playerAge else backup.playerAge
        val onboarded = primary.onboardingCompleted || backup.onboardingCompleted
        val selected = if (primary.selectedCraft in mergedCrafts) primary.selectedCraft else HoverCraftModel.VORTEX
        val selPaint = if (primary.selectedPaint != CraftPaintPreset.FACTORY || backup.selectedPaint == CraftPaintPreset.FACTORY) {
            if (primary.selectedPaint in mergedPaints) primary.selectedPaint else CraftPaintPreset.FACTORY
        } else backup.selectedPaint
        val selGlow = if (primary.selectedThrusterGlow != ThrusterGlowPreset.STOCK || backup.selectedThrusterGlow == ThrusterGlowPreset.STOCK) {
            if (primary.selectedThrusterGlow in mergedGlows) primary.selectedThrusterGlow else ThrusterGlowPreset.STOCK
        } else backup.selectedThrusterGlow

        return PlayerProfile(
            playerName = name,
            playerAge = age,
            onboardingCompleted = onboarded,
            highScore = mergedBestScore,
            bestDistanceMeters = mergedBestDist,
            walletCoins = maxOf(primary.walletCoins, backup.walletCoins),
            fuelCells = maxOf(primary.fuelCells, backup.fuelCells),
            totalPuzzlesSolved = maxOf(primary.totalPuzzlesSolved, backup.totalPuzzlesSolved),
            totalRunsCompleted = maxOf(primary.totalRunsCompleted, backup.totalRunsCompleted),
            totalSkyRingsPassed = maxOf(primary.totalSkyRingsPassed, backup.totalSkyRingsPassed),
            totalCloseCalls = maxOf(primary.totalCloseCalls, backup.totalCloseCalls),
            totalBossesEscaped = maxOf(primary.totalBossesEscaped, backup.totalBossesEscaped),
            unlockedCitiesCount = maxOf(primary.unlockedCitiesCount, backup.unlockedCitiesCount),
            missionSetLevel = mergedMissionLvl,
            missions = mergedMissions,
            upgrades = mergedUpgrades,
            unlockedCrafts = mergedCrafts,
            selectedCraft = selected,
            unlockedPaints = mergedPaints,
            selectedPaint = selPaint,
            unlockedThrusterGlows = mergedGlows,
            selectedThrusterGlow = selGlow,
            claimedAchievements = primary.claimedAchievements + backup.claimedAchievements,
            topRuns = mergedRuns,
            lastDailyGiftDay = maxOf(primary.lastDailyGiftDay, backup.lastDailyGiftDay),
            lastDailyChallengeDay = maxOf(primary.lastDailyChallengeDay, backup.lastDailyChallengeDay)
        )
    }
}

class GameStorage(context: Context) {
    private val appCtx = context.applicationContext
    private val prefs = appCtx.getSharedPreferences("cityline_3d_prefs", Context.MODE_PRIVATE)
    private val backupFile = File(appCtx.filesDir, "cityline_profile_backup.json")
    private val backupTmpFile = File(appCtx.filesDir, "cityline_profile_backup.json.tmp")
    private val ghostFile = File(appCtx.filesDir, "cityline_ghost_replay.txt")
    private val ghostTmpFile = File(appCtx.filesDir, "cityline_ghost_replay.txt.tmp")

    var language: AppLanguage
        get() = AppLanguage.fromCode(prefs.getString("language", null))
        set(value) {
            synchronized(this) {
                prefs.edit().putString("language", value.code).commit()
            }
        }

    @Synchronized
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
            hapticsEnabled = prefs.getBoolean("haptics_enabled", true),
            musicEnabled = prefs.getBoolean("music_enabled", true),
            musicVolume = prefs.getFloat("music_volume", 0.7f).coerceIn(0f, 1f),
            selectedMusicTrackId = prefs.getString("selected_music_track", "auto") ?: "auto",
            ghostEnabled = prefs.getBoolean("ghost_enabled", true)
        )
    }

    @Synchronized
    fun saveSettings(settings: GameSettings) {
        prefs.edit()
            .putString("gfx_quality", settings.graphicsQuality.name)
            .putString("cam_mode", settings.cameraMode.name)
            .putFloat("steer_sens", settings.steeringSensitivity)
            .putBoolean("show_telemetry", settings.showTelemetry)
            .putBoolean("sound_enabled", settings.soundEnabled)
            .putBoolean("haptics_enabled", settings.hapticsEnabled)
            .putBoolean("music_enabled", settings.musicEnabled)
            .putFloat("music_volume", settings.musicVolume.coerceIn(0f, 1f))
            .putString("selected_music_track", settings.selectedMusicTrackId)
            .putBoolean("ghost_enabled", settings.ghostEnabled)
            .commit()
    }

    @Synchronized
    fun loadGhostReplay(): GhostReplay? = runCatching {
        if (ghostFile.exists()) GhostReplayCodec.decode(ghostFile.readText()) else null
    }.getOrNull()

    @Synchronized
    fun saveGhostReplay(replay: GhostReplay) {
        runCatching {
            val payload = GhostReplayCodec.encode(replay).toByteArray(Charsets.UTF_8)
            FileOutputStream(ghostTmpFile).use { fos ->
                fos.write(payload)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!ghostTmpFile.renameTo(ghostFile)) {
                ghostFile.writeBytes(payload)
            }
        }
    }

    @Synchronized
    fun loadProfile(): PlayerProfile {
        val prefProfile = loadProfileFromPrefs()
        val jsonProfile = runCatching {
            if (backupFile.exists()) ProfileCodec.fromJson(backupFile.readText()) else null
        }.getOrNull()

        val merged = ProfileCodec.mergeProfiles(prefProfile, jsonProfile)
        // Heal whichever store fell behind (e.g. after an interrupted APK update)
        if (merged != prefProfile || jsonProfile == null || merged != jsonProfile) {
            writePrefs(merged)
            writeBackupFile(merged)
        }
        return merged
    }

    @Synchronized
    fun saveProfile(profile: PlayerProfile) {
        writePrefs(profile)
        writeBackupFile(profile)
    }

    private fun loadProfileFromPrefs(): PlayerProfile {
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

        val unlockedPaintsRaw = prefs.getStringSet(
            "unlocked_paints",
            setOf(CraftPaintPreset.FACTORY.id, CraftPaintPreset.CRIMSON_ALPHA.id)
        ) ?: setOf(CraftPaintPreset.FACTORY.id, CraftPaintPreset.CRIMSON_ALPHA.id)
        val unlockedPaints = unlockedPaintsRaw.map { CraftPaintPreset.fromId(it) }.toSet() +
            CraftPaintPreset.FACTORY + CraftPaintPreset.CRIMSON_ALPHA
        val selectedPaint = CraftPaintPreset.fromId(prefs.getString("selected_paint", CraftPaintPreset.FACTORY.id))

        val unlockedGlowsRaw = prefs.getStringSet(
            "unlocked_glows",
            setOf(ThrusterGlowPreset.STOCK.id, ThrusterGlowPreset.ICE_CYAN.id)
        ) ?: setOf(ThrusterGlowPreset.STOCK.id, ThrusterGlowPreset.ICE_CYAN.id)
        val unlockedGlows = unlockedGlowsRaw.map { ThrusterGlowPreset.fromId(it) }.toSet() +
            ThrusterGlowPreset.STOCK + ThrusterGlowPreset.ICE_CYAN
        val selectedGlow = ThrusterGlowPreset.fromId(prefs.getString("selected_glow", ThrusterGlowPreset.STOCK.id))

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
            playerName = prefs.getString("player_name", "").orEmpty().trim(),
            playerAge = prefs.getInt("player_age", 0).coerceIn(0, 60),
            onboardingCompleted = prefs.getBoolean("onboarding_done", false),
            highScore = prefs.getInt("high_score", 0),
            bestDistanceMeters = prefs.getInt("best_distance", 0),
            walletCoins = prefs.getInt("wallet_coins", 0),
            fuelCells = prefs.getInt("fuel_cells", 2).coerceAtLeast(0),
            totalPuzzlesSolved = prefs.getInt("total_puzzles", 0),
            totalRunsCompleted = prefs.getInt("total_runs", 0),
            totalSkyRingsPassed = prefs.getInt("total_rings", 0),
            totalCloseCalls = prefs.getInt("total_grazes", 0),
            totalBossesEscaped = prefs.getInt("total_bosses", 0),
            unlockedCitiesCount = prefs.getInt("unlocked_cities", 1).coerceIn(1, CityId.entries.size),
            missionSetLevel = setLevel,
            missions = loadedMissions,
            upgrades = upgrades,
            unlockedCrafts = unlocked,
            selectedCraft = if (selected in unlocked) selected else HoverCraftModel.VORTEX,
            unlockedPaints = unlockedPaints,
            selectedPaint = if (selectedPaint in unlockedPaints) selectedPaint else CraftPaintPreset.FACTORY,
            unlockedThrusterGlows = unlockedGlows,
            selectedThrusterGlow = if (selectedGlow in unlockedGlows) selectedGlow else ThrusterGlowPreset.STOCK,
            claimedAchievements = claimed,
            topRuns = topRuns,
            lastDailyGiftDay = prefs.getLong("last_daily_day", 0L),
            lastDailyChallengeDay = prefs.getLong("last_daily_challenge_day", 0L)
        )
    }

    private fun writePrefs(profile: PlayerProfile) {
        val editor = prefs.edit()
            .putString("player_name", profile.playerName)
            .putInt("player_age", profile.playerAge)
            .putBoolean("onboarding_done", profile.onboardingCompleted)
            .putInt("high_score", profile.highScore)
            .putInt("best_distance", profile.bestDistanceMeters)
            .putInt("wallet_coins", profile.walletCoins)
            .putInt("fuel_cells", profile.fuelCells)
            .putInt("total_puzzles", profile.totalPuzzlesSolved)
            .putInt("total_runs", profile.totalRunsCompleted)
            .putInt("total_rings", profile.totalSkyRingsPassed)
            .putInt("total_grazes", profile.totalCloseCalls)
            .putInt("total_bosses", profile.totalBossesEscaped)
            .putInt("unlocked_cities", profile.unlockedCitiesCount)
            .putInt("mission_set_level", profile.missionSetLevel)
            .putStringSet("unlocked_crafts", profile.unlockedCrafts.map { it.id }.toSet())
            .putString("selected_craft", profile.selectedCraft.id)
            .putStringSet("unlocked_paints", profile.unlockedPaints.map { it.id }.toSet())
            .putString("selected_paint", profile.selectedPaint.id)
            .putStringSet("unlocked_glows", profile.unlockedThrusterGlows.map { it.id }.toSet())
            .putString("selected_glow", profile.selectedThrusterGlow.id)
            .putStringSet("claimed_achievements", profile.claimedAchievements.map { it.name }.toSet())
            .putLong("last_daily_day", profile.lastDailyGiftDay)
            .putLong("last_daily_challenge_day", profile.lastDailyChallengeDay)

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
        // Synchronous commit guarantees writes reach disk before APK updates stop the process!
        editor.commit()
    }

    private fun writeBackupFile(profile: PlayerProfile) {
        runCatching {
            val payload = ProfileCodec.toJson(profile).toByteArray(Charsets.UTF_8)
            FileOutputStream(backupTmpFile).use { fos ->
                fos.write(payload)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!backupTmpFile.renameTo(backupFile)) {
                backupFile.writeBytes(payload)
                backupTmpFile.delete()
            }
        }
    }
}

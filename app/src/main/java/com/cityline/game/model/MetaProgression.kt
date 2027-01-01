package com.cityline.game.model

enum class PowerUpType {
    MAGNET,
    SPRING_BOOTS,
    SCORE_2X,
    SHIELD,
    TURBO
}

enum class UpgradeId(val maxLevel: Int = 5) {
    MAGNET,
    SPRING_BOOTS,
    SCORE_2X,
    SHIELD;

    fun costForNextLevel(currentLevel: Int): Int = when (currentLevel) {
        1 -> 60
        2 -> 130
        3 -> 240
        4 -> 400
        else -> 0
    }

    fun durationSeconds(level: Int): Float {
        val lvl = level.coerceIn(1, maxLevel)
        return when (this) {
            MAGNET -> 7.5f + (lvl - 1) * 2.2f
            SPRING_BOOTS -> 7.5f + (lvl - 1) * 2.2f
            SCORE_2X -> 8.0f + (lvl - 1) * 2.4f
            SHIELD -> 10.0f + (lvl - 1) * 2.5f
        }
    }
}

enum class HoverCraftModel(
    val id: String,
    val chassisStyle: Int,
    val cost: Int,
    val hullColor: Int,
    val wingColor: Int,
    val canopyColor: Int,
    val thrusterColor: Int
) {
    VORTEX(
        id = "vortex",
        chassisStyle = 0,
        cost = 0,
        hullColor = 0xFFF4F6FA.toInt(),
        wingColor = 0xFFE6513B.toInt(),
        canopyColor = 0xFF1D3557.toInt(),
        thrusterColor = 0xFF38BDF8.toInt()
    ),
    VALKYRIE(
        id = "valkyrie",
        chassisStyle = 1,
        cost = 150,
        hullColor = 0xFF1E3A5F.toInt(),
        wingColor = 0xFFFFB703.toInt(),
        canopyColor = 0xFF90E0EF.toInt(),
        thrusterColor = 0xFFFF9F1C.toInt()
    ),
    PHANTOM(
        id = "phantom",
        chassisStyle = 2,
        cost = 350,
        hullColor = 0xFF232B38.toInt(),
        wingColor = 0xFF2EC4B6.toInt(),
        canopyColor = 0xFF0F172A.toInt(),
        thrusterColor = 0xFF2EC4B6.toInt()
    ),
    SOLARIS(
        id = "solaris",
        chassisStyle = 3,
        cost = 600,
        hullColor = 0xFFFFB703.toInt(),
        wingColor = 0xFF182638.toInt(),
        canopyColor = 0xFFE63946.toInt(),
        thrusterColor = 0xFFFFF3B0.toInt()
    );

    companion object {
        fun fromId(id: String?): HoverCraftModel =
            entries.firstOrNull { it.id == id } ?: VORTEX
    }
}

enum class GraphicsQuality {
    LOW,
    MEDIUM,
    HIGH
}

enum class CameraMode {
    DYNAMIC,
    CLOSE,
    WIDE
}

data class GameSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val cameraMode: CameraMode = CameraMode.DYNAMIC,
    val steeringSensitivity: Float = 1.0f,
    val showTelemetry: Boolean = true,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val musicVolume: Float = 0.7f,
    val selectedMusicTrackId: String = "auto"
)

enum class MissionKind {
    COLLECT_COINS,
    RUN_DISTANCE,
    SLIDE_UNDER,
    JUMP_COUNT,
    SOLVE_GATES,
    CLOSE_CALLS,
    SURVIVE_EVENTS,
    PASS_SKY_RINGS
}

data class MissionItem(
    val kind: MissionKind,
    val target: Int,
    val progress: Int
) {
    val completed: Boolean get() = progress >= target
    val fraction: Float get() = (progress.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f)
}

object MissionFactory {
    const val SET_REWARD_COINS = 120
    const val DAILY_GIFT_COINS = 100

    fun createSet(setLevel: Int): List<MissionItem> {
        val s = setLevel.coerceAtLeast(1)
        return when ((s - 1) % 3) {
            0 -> listOf(
                MissionItem(MissionKind.COLLECT_COINS, 45 + (s - 1) * 25, 0),
                MissionItem(MissionKind.RUN_DISTANCE, 350 + (s - 1) * 180, 0),
                MissionItem(MissionKind.PASS_SKY_RINGS, 3 + (s - 1) * 2, 0)
            )
            1 -> listOf(
                MissionItem(MissionKind.JUMP_COUNT, 7 + (s - 1) * 3, 0),
                MissionItem(MissionKind.SOLVE_GATES, 2 + (s - 1) / 2, 0),
                MissionItem(MissionKind.SURVIVE_EVENTS, 1 + (s - 1) / 2, 0)
            )
            else -> listOf(
                MissionItem(MissionKind.SLIDE_UNDER, 4 + (s - 1) * 2, 0),
                MissionItem(MissionKind.CLOSE_CALLS, 3 + (s - 1) * 2, 0),
                MissionItem(MissionKind.RUN_DISTANCE, 480 + (s - 1) * 200, 0)
            )
        }
    }
}

/**
 * Eight persistent Achievements with claimable Coin rewards!
 */
enum class AchievementId(val target: Int, val rewardCoins: Int) {
    FIRST_FLIGHT(1, 50),
    SKY_ACROBAT(10, 100),
    GRAZE_MASTER(15, 100),
    GATE_GENIUS(10, 150),
    BOSS_ESCAPER(2, 150),
    WORLD_TRAVELER(5, 200),
    HANGAR_COLLECTOR(3, 200),
    HIGH_ROLLER(10000, 250)
}

/**
 * Top local leaderboard record entry.
 */
data class RunRecord(
    val score: Int,
    val distanceMeters: Int,
    val citiesVisited: Int,
    val craft: HoverCraftModel
)

data class PlayerProfile(
    val playerName: String = "",
    val playerAge: Int = 0,
    val onboardingCompleted: Boolean = false,
    val highScore: Int = 0,
    val bestDistanceMeters: Int = 0,
    val walletCoins: Int = 0,
    val totalPuzzlesSolved: Int = 0,
    val totalRunsCompleted: Int = 0,
    val totalSkyRingsPassed: Int = 0,
    val totalCloseCalls: Int = 0,
    val totalBossesEscaped: Int = 0,
    val unlockedCitiesCount: Int = 1,
    val missionSetLevel: Int = 1,
    val missions: List<MissionItem> = MissionFactory.createSet(1),
    val upgrades: Map<UpgradeId, Int> = UpgradeId.entries.associateWith { 1 },
    val unlockedCrafts: Set<HoverCraftModel> = setOf(HoverCraftModel.VORTEX),
    val selectedCraft: HoverCraftModel = HoverCraftModel.VORTEX,
    val claimedAchievements: Set<AchievementId> = emptySet(),
    val topRuns: List<RunRecord> = emptyList(),
    val lastDailyGiftDay: Long = 0L
) {
    val baseMultiplier: Int get() = missionSetLevel.coerceAtLeast(1)

    fun achievementProgress(id: AchievementId): Int = when (id) {
        AchievementId.FIRST_FLIGHT -> totalRunsCompleted
        AchievementId.SKY_ACROBAT -> totalSkyRingsPassed
        AchievementId.GRAZE_MASTER -> totalCloseCalls
        AchievementId.GATE_GENIUS -> totalPuzzlesSolved
        AchievementId.BOSS_ESCAPER -> totalBossesEscaped
        AchievementId.WORLD_TRAVELER -> unlockedCitiesCount
        AchievementId.HANGAR_COLLECTOR -> unlockedCrafts.size
        AchievementId.HIGH_ROLLER -> highScore
    }.coerceAtMost(id.target)

    fun isAchievementUnlocked(id: AchievementId): Boolean = achievementProgress(id) >= id.target

    fun claimableAchievementCount(): Int =
        AchievementId.entries.count { isAchievementUnlocked(it) && it !in claimedAchievements }
}

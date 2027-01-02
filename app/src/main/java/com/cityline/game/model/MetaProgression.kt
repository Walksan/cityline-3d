package com.cityline.game.model

enum class PowerUpType {
    MAGNET,
    SPRING_BOOTS,
    SCORE_2X,
    SHIELD,
    TURBO,
    FUEL_CELL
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

/**
 * Live 3D Paint Studio finishes (tints PBR hover-craft hull in both 3D Hangar and in-run!).
 * Exclusive achievementOnly finishes can ONLY be earned via Distance Achievements!
 */
enum class CraftPaintPreset(
    val id: String,
    val cost: Int,
    val tintHex: Int,
    val swatchHex: Int,
    val achievementOnly: Boolean = false,
    val requiredDistanceMeters: Int = 0
) {
    FACTORY("factory", 0, 0xFFFFFFFF.toInt(), 0xFFE8EEF5.toInt()),
    CRIMSON_ALPHA("crimson_alpha", 0, 0xFFFF6B73.toInt(), 0xFFE63946.toInt()),
    COBALT_AERO("cobalt_aero", 80, 0xFF6CD4FF.toInt(), 0xFF219EBC.toInt()),
    EMERALD_PULSE("emerald_pulse", 100, 0xFF5CE6B0.toInt(), 0xFF10B981.toInt()),
    SOLAR_GOLD("solar_gold", 140, 0xFFFFDC73.toInt(), 0xFFFFB703.toInt()),
    NEON_VIOLET("neon_violet", 160, 0xFFD49BFF.toInt(), 0xFF8B5CF6.toInt()),
    STEALTH_TITAN("stealth_titan", 180, 0xFF8FA0B8.toInt(), 0xFF334155.toInt()),
    HYPER_CORAL("hyper_coral", 220, 0xFFFF935C.toInt(), 0xFFFF5A1F.toInt()),
    GLACIER_CHROME("glacier_chrome", 0, 0xFFB8F2FF.toInt(), 0xFF7DD3FC.toInt(), achievementOnly = true, requiredDistanceMeters = 1500),
    IMPERIAL_AURORA("imperial_aurora", 0, 0xFFFFE57F.toInt(), 0xFFF59E0B.toInt(), achievementOnly = true, requiredDistanceMeters = 5000);

    companion object {
        fun fromId(id: String?): CraftPaintPreset =
            entries.firstOrNull { it.id == id } ?: FACTORY
    }
}

/**
 * Live 3D Thruster & Repulsor Glow presets (colors twin jet flames, ground aura, and Hangar ring!).
 * Exclusive achievementOnly glows can ONLY be earned via Distance Achievements!
 */
enum class ThrusterGlowPreset(
    val id: String,
    val cost: Int,
    val glowHex: Int?,
    val achievementOnly: Boolean = false,
    val requiredDistanceMeters: Int = 0
) {
    STOCK("stock", 0, null),
    ICE_CYAN("ice_cyan", 0, 0xFF38BDF8.toInt()),
    SOLAR_AMBER("solar_amber", 60, 0xFFFFB703.toInt()),
    PLASMA_MAGENTA("plasma_magenta", 90, 0xFFFF3CAC.toInt()),
    EMERALD_ION("emerald_ion", 90, 0xFF10B981.toInt()),
    CRIMSON_FLAME("crimson_flame", 120, 0xFFFF3B30.toInt()),
    AURORA_PRISM("aurora_prism", 0, 0xFF00F5D4.toInt(), achievementOnly = true, requiredDistanceMeters = 3000);

    fun resolveFor(craft: HoverCraftModel): Int = glowHex ?: craft.thrusterColor

    companion object {
        fun fromId(id: String?): ThrusterGlowPreset =
            entries.firstOrNull { it.id == id } ?: STOCK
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
    val selectedMusicTrackId: String = "auto",
    val ghostEnabled: Boolean = true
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
 * Twelve persistent Achievements with Coin, Fuel, and exclusive Special Item rewards!
 * Distance milestones unlock exclusive achievement-only 3D Paint/Glow items & Fuel Cells.
 */
enum class AchievementId(
    val target: Int,
    val rewardCoins: Int,
    val rewardFuel: Int = 0,
    val specialPaint: CraftPaintPreset? = null,
    val specialGlow: ThrusterGlowPreset? = null
) {
    FIRST_FLIGHT(1, 50, rewardFuel = 1),
    DISTANCE_500M(500, 100, rewardFuel = 2),
    DISTANCE_1500M(1500, 180, rewardFuel = 2, specialPaint = CraftPaintPreset.GLACIER_CHROME),
    DISTANCE_3000M(3000, 260, rewardFuel = 3, specialGlow = ThrusterGlowPreset.AURORA_PRISM),
    DISTANCE_5000M(5000, 400, rewardFuel = 5, specialPaint = CraftPaintPreset.IMPERIAL_AURORA),
    SKY_ACROBAT(10, 100),
    GRAZE_MASTER(15, 100),
    GATE_GENIUS(10, 150),
    BOSS_ESCAPER(2, 150, rewardFuel = 1),
    WORLD_TRAVELER(5, 200, rewardFuel = 1),
    HANGAR_COLLECTOR(3, 200),
    HIGH_ROLLER(10000, 250, rewardFuel = 2);

    val hasSpecialItem: Boolean get() = specialPaint != null || specialGlow != null || rewardFuel >= 2
}

/**
 * Compact 3D Ghost Replay sample recorded during a run so you can race your own best run!
 */
data class GhostSample(
    val timeSec: Float,
    val distanceMeters: Float,
    val x: Float,
    val y: Float,
    val bank: Float,
    val sliding: Boolean
)

data class GhostReplay(
    val bestScore: Int,
    val bestDistanceMeters: Int,
    val craft: HoverCraftModel,
    val samples: List<GhostSample>
)

object GhostReplayCodec {
    fun encode(replay: GhostReplay): String {
        val sb = StringBuilder(replay.samples.size * 28 + 48)
        sb.append("G1|")
            .append(replay.bestScore).append('|')
            .append(replay.bestDistanceMeters).append('|')
            .append(replay.craft.id).append('\n')
        for (s in replay.samples) {
            sb.append((s.timeSec * 100f).toInt()).append(',')
                .append((s.distanceMeters * 10f).toInt()).append(',')
                .append((s.x * 1000f).toInt()).append(',')
                .append((s.y * 1000f).toInt()).append(',')
                .append((s.bank * 100f).toInt()).append(',')
                .append(if (s.sliding) '1' else '0').append('\n')
        }
        return sb.toString()
    }

    fun decode(raw: String): GhostReplay? = runCatching {
        val lines = raw.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 3) return null
        val header = lines[0].split('|')
        if (header.size < 4 || header[0] != "G1") return null
        val bestScore = header[1].toIntOrNull() ?: return null
        val bestDist = header[2].toIntOrNull() ?: return null
        val craft = HoverCraftModel.fromId(header[3])
        val samples = ArrayList<GhostSample>(lines.size - 1)
        for (i in 1 until lines.size) {
            val parts = lines[i].split(',')
            if (parts.size < 6) continue
            samples.add(
                GhostSample(
                    timeSec = (parts[0].toIntOrNull() ?: 0) / 100f,
                    distanceMeters = (parts[1].toIntOrNull() ?: 0) / 10f,
                    x = (parts[2].toIntOrNull() ?: 0) / 1000f,
                    y = (parts[3].toIntOrNull() ?: 0) / 1000f,
                    bank = (parts[4].toIntOrNull() ?: 0) / 100f,
                    sliding = parts[5] == "1"
                )
            )
        }
        if (samples.size < 2) return null
        GhostReplay(bestScore, bestDist, craft, samples)
    }.getOrNull()
}

/**
 * Deterministic Daily Route Challenge: fixed seed, city/universe, featured disaster/event, and coin bounty!
 */
data class DailyChallengeSpec(
    val epochDay: Long,
    val seed: Long,
    val universe: UniverseId,
    val startCity: CityId,
    val featuredEvent: RandomEventType,
    val targetDistanceMeters: Int,
    val rewardCoins: Int = 250
)

object DailyChallengeFactory {
    private val showcaseEvents = listOf(
        RandomEventType.FLASH_FLOOD,
        RandomEventType.EARTHQUAKE,
        RandomEventType.DRONE_PURSUIT,
        RandomEventType.RAIN_STORM,
        RandomEventType.TAILWIND_SURGE,
        RandomEventType.CITY_BLACKOUT
    )

    fun forDay(epochDay: Long): DailyChallengeSpec {
        val day = epochDay.coerceAtLeast(1L)
        val seed = day * 7919L + 104729L
        val hash = ((day * 2654435761L) ushr 16) and 0x7FFFFFFFL
        val isBlockDay = (day % 4L == 0L)
        val universe = if (isBlockDay) UniverseId.BLOCK_WORLD else UniverseId.EARTH
        val city = CityId.entries[(hash % CityId.entries.size).toInt()]
        val event = showcaseEvents[((hash / 7L) % showcaseEvents.size).toInt()]
        val targetDist = 520 + ((hash / 13L) % 6L).toInt() * 60
        return DailyChallengeSpec(
            epochDay = day,
            seed = seed,
            universe = universe,
            startCity = city,
            featuredEvent = event,
            targetDistanceMeters = targetDist,
            rewardCoins = 250
        )
    }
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
    val fuelCells: Int = 2,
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
    val unlockedPaints: Set<CraftPaintPreset> = setOf(CraftPaintPreset.FACTORY, CraftPaintPreset.CRIMSON_ALPHA),
    val selectedPaint: CraftPaintPreset = CraftPaintPreset.FACTORY,
    val unlockedThrusterGlows: Set<ThrusterGlowPreset> = setOf(ThrusterGlowPreset.STOCK, ThrusterGlowPreset.ICE_CYAN),
    val selectedThrusterGlow: ThrusterGlowPreset = ThrusterGlowPreset.STOCK,
    val claimedAchievements: Set<AchievementId> = emptySet(),
    val topRuns: List<RunRecord> = emptyList(),
    val lastDailyGiftDay: Long = 0L,
    val lastDailyChallengeDay: Long = 0L
) {
    val baseMultiplier: Int get() = missionSetLevel.coerceAtLeast(1)

    fun activeThrusterHex(craft: HoverCraftModel = selectedCraft): Int =
        selectedThrusterGlow.resolveFor(craft)

    fun achievementProgress(id: AchievementId): Int = when (id) {
        AchievementId.FIRST_FLIGHT -> totalRunsCompleted
        AchievementId.DISTANCE_500M,
        AchievementId.DISTANCE_1500M,
        AchievementId.DISTANCE_3000M,
        AchievementId.DISTANCE_5000M -> bestDistanceMeters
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

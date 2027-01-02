package com.cityline.game.engine

import com.cityline.game.model.AchievementId
import com.cityline.game.model.ActivePowerUpStatus
import com.cityline.game.model.ActiveRandomEvent
import com.cityline.game.model.BorderGate
import com.cityline.game.model.BossDroneState
import com.cityline.game.model.CalloutKind
import com.cityline.game.model.Cities
import com.cityline.game.model.CityId
import com.cityline.game.model.CityPalette
import com.cityline.game.model.Coin
import com.cityline.game.model.CraftPaintPreset
import com.cityline.game.model.CrashPhysicsState
import com.cityline.game.model.DailyChallengeSpec
import com.cityline.game.model.DimensionPortal
import com.cityline.game.model.DistrictZone
import com.cityline.game.model.GameEvent
import com.cityline.game.model.GamePhase
import com.cityline.game.model.GameSettings
import com.cityline.game.model.GhostReplay
import com.cityline.game.model.GhostSample
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.HudSnapshot
import com.cityline.game.model.ImpactBurstKind
import com.cityline.game.model.JumpRamp
import com.cityline.game.model.MissionFactory
import com.cityline.game.model.MissionKind
import com.cityline.game.model.Obstacle
import com.cityline.game.model.ObstacleKind
import com.cityline.game.model.Particle
import com.cityline.game.model.ParticleShape
import com.cityline.game.model.PhysicsImpactEvent
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.PlayerState
import com.cityline.game.model.PowerUpPickup
import com.cityline.game.model.PowerUpType
import com.cityline.game.model.ProjectedGateSign
import com.cityline.game.model.RandomEventType
import com.cityline.game.model.RunRecord
import com.cityline.game.model.SkyRing
import com.cityline.game.model.StreetBuilding
import com.cityline.game.model.StreetProp
import com.cityline.game.model.ThrusterGlowPreset
import com.cityline.game.model.TrailPoint
import com.cityline.game.model.TreasureDrone
import com.cityline.game.model.UniverseId
import com.cityline.game.model.UpgradeId
import com.cityline.game.model.WorldCallout
import com.cityline.game.puzzle.ActiveBorderPuzzle
import com.cityline.game.puzzle.ActiveTransitGate
import com.cityline.game.puzzle.BorderTapOutcome
import com.cityline.game.puzzle.PuzzleGenerator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure-Kotlin 3D-space Hover-Craft City Runner Engine.
 * Supports:
 * - 3D Hangar 360-degree live turntable showcase
 * - 3D Launch Ramps & Aerial Sky-Ring combo chains
 * - Boss Event: 3D Red-Blue Interceptor Patrol Drone with laser lock-on plasma mines
 * - 7 Random Street Events & Non-Looping 5-City World Tour
 * - Persistent Achievements & Top-5 Local Leaderboard
 */
class GameEngine(
    initialRandom: Random = Random.Default,
    private val puzzleGenerator: PuzzleGenerator = PuzzleGenerator(initialRandom)
) {
    private val baseRandom: Random = initialRandom
    private var random: Random = initialRandom

    companion object {
        const val PLAYER_MAX_X = 0.84f
        const val PLAYER_HALF_WIDTH = 0.16f
        const val CRAFT_NORMAL_HEIGHT = 0.54f
        const val CRAFT_SKIM_HEIGHT = 0.24f

        const val JUMP_VELOCITY = 5.85f
        const val BOOTS_JUMP_VELOCITY = 7.55f
        const val RAMP_LAUNCH_VELOCITY = 8.45f
        const val FAST_DROP_VELOCITY = -16.0f
        const val GRAVITY = -16.8f
        const val SKIM_DURATION = 0.68f

        const val BASE_SPEED = 18.8f
        const val MAX_SPEED = 37.5f
    }

    var profile: PlayerProfile = PlayerProfile()
        private set

    var settings: GameSettings = GameSettings()
        private set

    var phase: GamePhase = GamePhase.TITLE
        private set

    val player = PlayerState()
    val obstacles = mutableListOf<Obstacle>()
    val jumpRamps = mutableListOf<JumpRamp>()
    val skyRings = mutableListOf<SkyRing>()
    val coins = mutableListOf<Coin>()
    val powerUps = mutableListOf<PowerUpPickup>()
    val particles = mutableListOf<Particle>()
    val trail = ArrayDeque<TrailPoint>(18)
    val buildings = mutableListOf<StreetBuilding>()
    val streetProps = mutableListOf<StreetProp>()
    val treasureDrone = TreasureDrone()
    val bossDrone = BossDroneState()
    val crashState = CrashPhysicsState()
    val pendingImpactEvents = ArrayDeque<PhysicsImpactEvent>()

    // Live 3D Hangar Showcase turntable & Paint Studio state!
    var hangarShowcaseActive: Boolean = false
        private set
    var hangarPreviewCraft: HoverCraftModel = HoverCraftModel.VORTEX
        private set
    var hangarPreviewPaint: CraftPaintPreset = CraftPaintPreset.FACTORY
        private set
    var hangarPreviewGlow: ThrusterGlowPreset = ThrusterGlowPreset.STOCK
        private set
    var hangarYawDeg: Float = 28f
        private set
    private var hangarYawVel: Float = 0f

    // 3D Ghost Replay rival state (recorded from your best run and raced live in 3D!)
    var savedGhostReplay: GhostReplay? = null
        private set
    var ghostVisible: Boolean = false
        private set
    var ghostX: Float = 0f
        private set
    var ghostY: Float = 0f
        private set
    var ghostZ: Float = 0f
        private set
    var ghostBank: Float = 0f
        private set
    var ghostSliding: Boolean = false
        private set
    var ghostCraft: HoverCraftModel = HoverCraftModel.VORTEX
        private set
    var ghostDeltaMeters: Int = 0
        private set
    private var runElapsedSec: Float = 0f
    private var ghostSampleAccum: Float = 0f
    private val ghostRecording = ArrayList<GhostSample>(256)

    // Deterministic Daily Route Challenge state
    var activeDailyChallenge: DailyChallengeSpec? = null
        private set
    var dailyChallengeCompletedThisRun: Boolean = false
        private set
    private var dailyChallengeEventTriggered: Boolean = false

    var activeTransitGate: ActiveTransitGate? = null
        private set
    var activeBorderGate: BorderGate? = null
        private set
    var activeDimensionPortal: DimensionPortal? = null
        private set
    var activeBorderPuzzle: ActiveBorderPuzzle? = null
        private set
    var activeRandomEvent: ActiveRandomEvent? = null
        private set
    var activeCallout: WorldCallout? = null
        private set

    var currentUniverse: UniverseId = UniverseId.EARTH
        private set
    var portalWarpTimer: Float = 0f
        private set
    private var nextPortalDist = 175f

    var projectedGateSigns: List<ProjectedGateSign> = emptyList()
    var liveFps: Int = 60

    var worldTime: Float = 0f
        private set
    var roadScroll: Float = 0f
        private set
    var speed: Float = BASE_SPEED
        private set
    var distanceMeters: Float = 0f
        private set
    var score: Float = 0f
        private set
    var runCoins: Int = 0
        private set
    var puzzlesSolved: Int = 0
        private set
    var runSkyRingsPassed: Int = 0
        private set
    var runCloseCalls: Int = 0
        private set
    var runBossesEscaped: Int = 0
        private set
    var citiesVisitedThisRun: Int = 1
        private set
    var isNewRecord: Boolean = false
        private set

    var rainIntensity: Float = 0f
        private set
    var blackoutIntensity: Float = 0f
        private set
    var tailwindIntensity: Float = 0f
        private set
    var floodLevel: Float = 0f
        private set
    var earthquakeIntensity: Float = 0f
        private set
    private var disasterCollapseTimer: Float = 0f

    var currentZone: DistrictZone = DistrictZone.DOWNTOWN
        private set
    var spawningZone: DistrictZone = DistrictZone.DOWNTOWN
        private set
    var zoneTransitionZ: Float = 200f
        private set
    private var nextZoneDist = 72f
    private val zoneBag = ArrayDeque<DistrictZone>()
    private var leftBuildingWrapCounter = 0
    private var rightBuildingWrapCounter = 0
    private var propWrapCounter = 0

    private var currentCityIdx = 0
    private var nextCityIdx = 0
    private var queuedNextCityIdx = 1
    private var cityBlend = 1f
    private var legStartDistance = 0f
    private var currentLegLength = 300f
    private val cityBag = ArrayDeque<Int>()

    val currentPalette: CityPalette
        get() = Cities.lerp(Cities.byIndex(currentCityIdx), Cities.byIndex(nextCityIdx), cityBlend)
    val currentCityId: CityId
        get() = Cities.byIndex(nextCityIdx).id
    val upcomingCityId: CityId
        get() = Cities.byIndex(queuedNextCityIdx).id

    private var revivesUsedThisRun = 0
    private var reviveCountdown = 5.0f
    private val currentReviveFuelCost: Int
        get() = 1 + revivesUsedThisRun * 2

    var shakeIntensity: Float = 0f
        private set
    var screenFlashAlpha: Float = 0f
        private set
    var screenFlashColor: Int = 0xFFFFFFFF.toInt()
        private set

    private var hasSteered = false
    private var hasJumped = false
    private var hasSlid = false
    private var showJumpHintFlag = false
    private var showSlideHintFlag = false
    private var jumpBufferTimer = 0f
    private var slideQueuedOnLand = false

    private var missionDistanceCarry = 0f
    private var runFinalized = true
    private var lastMissionSaveTime = 0f

    private var nextEntityId = 1L
    private var spawnAccumulator = 0f
    private var patternCooldown = 0f
    private var nextTransitGateDist = 140f
    private var nextBorderGateDist = 300f
    private var nextRandomEventDist = 90f
    private var lastRandomEventType: RandomEventType? = null
    private var powerUpCooldownM = 85f
    private var rampCooldownM = 58f
    private var trailSampleTimer = 0f
    private var roadworkToggle = false
    private var gauntletStep = 0

    var onEvent: ((GameEvent) -> Unit)? = null
    var onProfileChanged: ((PlayerProfile) -> Unit)? = null
    var onGhostReplaySaved: ((GhostReplay) -> Unit)? = null

    init {
        refillZoneBag(exclude = DistrictZone.DOWNTOWN)
        seedCityScenery()
        refillCityBag(excludeIdx = 0)
        queuedNextCityIdx = drawNextCityIndex(current = 0)
    }

    fun loadProfile(loaded: PlayerProfile) {
        profile = loaded
        hangarPreviewCraft = loaded.selectedCraft
        hangarPreviewPaint = loaded.selectedPaint
        hangarPreviewGlow = loaded.selectedThrusterGlow
    }

    fun loadGhostReplay(replay: GhostReplay?) {
        savedGhostReplay = replay
    }

    fun applySettings(newSettings: GameSettings) {
        settings = newSettings
    }

    // --- 3D Hangar Interactive Showcase & Paint Studio Controls ---
    fun setHangarShowcase(active: Boolean, previewCraft: HoverCraftModel = profile.selectedCraft) {
        hangarShowcaseActive = active
        hangarPreviewCraft = previewCraft
        hangarPreviewPaint = profile.selectedPaint
        hangarPreviewGlow = profile.selectedThrusterGlow
        if (active) {
            hangarYawVel = 0f
        }
    }

    fun setHangarPreviewCraft(craft: HoverCraftModel) {
        hangarPreviewCraft = craft
        hangarYawVel = 110f // Crisp showcase flourish spin when switching crafts!
    }

    fun setHangarPreviewPaint(paint: CraftPaintPreset) {
        hangarPreviewPaint = paint
        hangarYawVel = 70f
    }

    fun setHangarPreviewGlow(glow: ThrusterGlowPreset) {
        hangarPreviewGlow = glow
        hangarYawVel = -70f
    }

    fun spinHangarByDegrees(deltaDeg: Float) {
        if (!hangarShowcaseActive) return
        hangarYawDeg = (hangarYawDeg + deltaDeg) % 360f
        hangarYawVel = (deltaDeg * 14f).coerceIn(-360f, 360f)
    }

    // --- Economy, Achievements & Daily Gift ---
    fun canClaimDailyGift(currentEpochDay: Long): Boolean =
        currentEpochDay > profile.lastDailyGiftDay

    fun claimDailyGift(currentEpochDay: Long): Boolean {
        if (!canClaimDailyGift(currentEpochDay)) return false
        profile = profile.copy(
            walletCoins = profile.walletCoins + MissionFactory.DAILY_GIFT_COINS,
            fuelCells = profile.fuelCells + 1,
            lastDailyGiftDay = currentEpochDay
        )
        onProfileChanged?.invoke(profile)
        return true
    }

    fun claimAchievement(id: AchievementId): Boolean {
        if (!profile.isAchievementUnlocked(id) || id in profile.claimedAchievements) return false
        val nextPaints = id.specialPaint?.let { profile.unlockedPaints + it } ?: profile.unlockedPaints
        val nextGlows = id.specialGlow?.let { profile.unlockedThrusterGlows + it } ?: profile.unlockedThrusterGlows
        profile = profile.copy(
            walletCoins = profile.walletCoins + id.rewardCoins,
            fuelCells = profile.fuelCells + id.rewardFuel,
            unlockedPaints = nextPaints,
            unlockedThrusterGlows = nextGlows,
            claimedAchievements = profile.claimedAchievements + id
        )
        onProfileChanged?.invoke(profile)
        onEvent?.invoke(GameEvent.ACHIEVEMENT_CLAIMED)
        return true
    }

    fun purchaseUpgrade(id: UpgradeId): Boolean {
        val currentLvl = profile.upgrades[id] ?: 1
        if (currentLvl >= id.maxLevel) return false
        val cost = id.costForNextLevel(currentLvl)
        if (profile.walletCoins < cost) return false
        val updated = profile.upgrades.toMutableMap().apply { put(id, currentLvl + 1) }
        profile = profile.copy(walletCoins = profile.walletCoins - cost, upgrades = updated)
        onProfileChanged?.invoke(profile)
        return true
    }

    fun selectOrPurchaseCraft(craft: HoverCraftModel): Boolean {
        hangarPreviewCraft = craft
        if (craft in profile.unlockedCrafts) {
            profile = profile.copy(selectedCraft = craft)
            onProfileChanged?.invoke(profile)
            return true
        }
        if (profile.walletCoins < craft.cost) return false
        profile = profile.copy(
            walletCoins = profile.walletCoins - craft.cost,
            unlockedCrafts = profile.unlockedCrafts + craft,
            selectedCraft = craft
        )
        onProfileChanged?.invoke(profile)
        return true
    }

    fun selectOrPurchasePaint(paint: CraftPaintPreset): Boolean {
        hangarPreviewPaint = paint
        if (paint in profile.unlockedPaints) {
            profile = profile.copy(selectedPaint = paint)
            onProfileChanged?.invoke(profile)
            return true
        }
        if (paint.achievementOnly) return false
        if (profile.walletCoins < paint.cost) return false
        profile = profile.copy(
            walletCoins = profile.walletCoins - paint.cost,
            unlockedPaints = profile.unlockedPaints + paint,
            selectedPaint = paint
        )
        onProfileChanged?.invoke(profile)
        return true
    }

    fun selectOrPurchaseThrusterGlow(glow: ThrusterGlowPreset): Boolean {
        hangarPreviewGlow = glow
        if (glow in profile.unlockedThrusterGlows) {
            profile = profile.copy(selectedThrusterGlow = glow)
            onProfileChanged?.invoke(profile)
            return true
        }
        if (glow.achievementOnly) return false
        if (profile.walletCoins < glow.cost) return false
        profile = profile.copy(
            walletCoins = profile.walletCoins - glow.cost,
            unlockedThrusterGlows = profile.unlockedThrusterGlows + glow,
            selectedThrusterGlow = glow
        )
        onProfileChanged?.invoke(profile)
        return true
    }

    fun startDailyChallenge(spec: DailyChallengeSpec) {
        random = Random(spec.seed)
        startNewRun(startCity = spec.startCity, startUniverse = spec.universe, keepRandom = true)
        activeDailyChallenge = spec
        dailyChallengeCompletedThisRun = (profile.lastDailyChallengeDay >= spec.epochDay)
        dailyChallengeEventTriggered = false
    }

    fun updatePlayerIdentity(rawName: String, rawAge: Int) {
        val cleanName = rawName.trim().take(18)
        val clampedAge = rawAge.coerceIn(1, 60)
        profile = profile.copy(
            playerName = cleanName,
            playerAge = clampedAge,
            onboardingCompleted = true
        )
        onProfileChanged?.invoke(profile)
    }

    /**
     * Safely persists a live record-breaking score/distance when the app pauses
     * or starts an in-app APK update mid-run, without ending the current run.
     */
    fun flushActiveRunHighScore() {
        if (phase == GamePhase.TITLE || phase == GamePhase.GAME_OVER) return
        val curScore = score.toInt()
        val curDist = distanceMeters.toInt()
        if (curScore > profile.highScore || curDist > profile.bestDistanceMeters) {
            val newBest = maxOf(profile.highScore, curScore)
            if (curScore > profile.highScore) isNewRecord = true
            profile = profile.copy(
                highScore = newBest,
                bestDistanceMeters = maxOf(profile.bestDistanceMeters, curDist)
            )
            onProfileChanged?.invoke(profile)
        }
    }

    fun setPreviewUniverse(universe: UniverseId) {
        if (phase != GamePhase.TITLE || currentUniverse == universe) return
        currentUniverse = universe
        currentZone = DistrictZone.DOWNTOWN
        spawningZone = DistrictZone.DOWNTOWN
        zoneTransitionZ = 200f
        seedCityScenery()
    }

    fun startNewRun(
        startCity: CityId? = null,
        startUniverse: UniverseId = UniverseId.EARTH,
        keepRandom: Boolean = false
    ) {
        if ((phase == GamePhase.PAUSED || phase == GamePhase.REVIVE_OFFER || phase == GamePhase.PLAYING) && !runFinalized) {
            finalizeRunStats()
        }
        if (!keepRandom) {
            random = baseRandom
            activeDailyChallenge = null
            dailyChallengeCompletedThisRun = false
            dailyChallengeEventTriggered = false
        }
        runFinalized = false
        hangarShowcaseActive = false
        hangarPreviewCraft = profile.selectedCraft
        hangarPreviewPaint = profile.selectedPaint
        hangarPreviewGlow = profile.selectedThrusterGlow
        runElapsedSec = 0f
        ghostSampleAccum = 0f
        ghostRecording.clear()
        ghostRecording.add(GhostSample(0f, 0f, 0f, 0f, 0f, false))
        ghostVisible = false
        ghostDeltaMeters = 0
        ghostCraft = savedGhostReplay?.craft ?: profile.selectedCraft
        phase = GamePhase.PLAYING
        currentUniverse = startUniverse
        portalWarpTimer = 0f
        player.x = 0f
        player.targetX = 0f
        player.vx = 0f
        player.y = 0f
        player.vy = 0f
        player.isGrounded = true
        player.slideTimer = 0f
        player.bankAngle = 0f
        player.pitchAngle = 0f
        player.shieldCount = if ((profile.upgrades[UpgradeId.SHIELD] ?: 1) >= 3) 1 else 0
        player.invulnerableTimer = 0f
        player.hoverPhase = 0f
        player.magnetTimer = 0f
        player.bootsTimer = 0f
        player.score2xTimer = 0f
        player.turboTimer = 0f
        player.airRingCombo = 0

        obstacles.clear()
        jumpRamps.clear()
        skyRings.clear()
        coins.clear()
        powerUps.clear()
        particles.clear()
        trail.clear()
        treasureDrone.active = false
        bossDrone.active = false
        bossDrone.lockTimer = 0f
        crashState.active = false
        crashState.elapsed = 0f
        crashState.bounceCount = 0
        crashState.timeScale = 1f
        crashState.groundedSettled = false
        pendingImpactEvents.clear()

        activeTransitGate = null
        activeBorderGate = null
        activeDimensionPortal = null
        activeBorderPuzzle = null
        activeRandomEvent = null
        activeCallout = null
        projectedGateSigns = emptyList()

        rainIntensity = 0f
        blackoutIntensity = 0f
        tailwindIntensity = 0f
        floodLevel = 0f
        earthquakeIntensity = 0f
        disasterCollapseTimer = 0f

        speed = BASE_SPEED
        distanceMeters = 0f
        missionDistanceCarry = 0f
        score = 0f
        runCoins = 0
        puzzlesSolved = 0
        runSkyRingsPassed = 0
        runCloseCalls = 0
        runBossesEscaped = 0
        citiesVisitedThisRun = 1
        revivesUsedThisRun = 0
        isNewRecord = false

        val startIdx = startCity?.ordinal ?: random.nextInt(Cities.ALL.size)
        currentCityIdx = startIdx
        nextCityIdx = startIdx
        cityBlend = 1f
        refillCityBag(excludeIdx = startIdx)
        queuedNextCityIdx = drawNextCityIndex(current = startIdx)

        currentZone = DistrictZone.DOWNTOWN
        spawningZone = DistrictZone.DOWNTOWN
        zoneTransitionZ = 200f
        nextZoneDist = 66f + random.nextFloat() * 24f
        refillZoneBag(exclude = DistrictZone.DOWNTOWN)
        seedCityScenery()

        legStartDistance = 0f
        currentLegLength = 285f + random.nextFloat() * 55f
        nextTransitGateDist = 125f + random.nextFloat() * 35f
        nextBorderGateDist = currentLegLength
        nextPortalDist = if (startUniverse == UniverseId.EARTH) {
            175f + random.nextFloat() * 45f
        } else {
            245f + random.nextFloat() * 55f
        }
        nextRandomEventDist = 72f + random.nextFloat() * 35f
        powerUpCooldownM = 75f
        rampCooldownM = 50f

        shakeIntensity = 0f
        screenFlashAlpha = 0f
        jumpBufferTimer = 0f
        slideQueuedOnLand = false
        spawnAccumulator = 0f
        patternCooldown = 10f

        spawnCoinArc(startZ = 18f, count = 7, startX = 0f, endX = 0.45f, height = 0.32f)
    }

    fun returnToTitle() {
        if ((phase == GamePhase.REVIVE_OFFER || phase == GamePhase.PAUSED || phase == GamePhase.PLAYING) && !runFinalized) {
            finalizeRunStats()
        }
        phase = GamePhase.TITLE
        obstacles.clear()
        jumpRamps.clear()
        skyRings.clear()
        coins.clear()
        powerUps.clear()
        treasureDrone.active = false
        bossDrone.active = false
        crashState.active = false
        crashState.elapsed = 0f
        crashState.bounceCount = 0
        crashState.timeScale = 1f
        crashState.groundedSettled = false
        pendingImpactEvents.clear()
        activeTransitGate = null
        activeBorderGate = null
        activeDimensionPortal = null
        activeBorderPuzzle = null
        activeRandomEvent = null
        activeCallout = null
        projectedGateSigns = emptyList()
        portalWarpTimer = 0f
        rainIntensity = 0f
        blackoutIntensity = 0f
        tailwindIntensity = 0f
        floodLevel = 0f
        earthquakeIntensity = 0f
        disasterCollapseTimer = 0f
        currentZone = DistrictZone.DOWNTOWN
        spawningZone = DistrictZone.DOWNTOWN
        zoneTransitionZ = 200f
        seedCityScenery()
        player.x = 0f
        player.targetX = 0f
        player.y = 0f
        player.vy = 0f
        player.isGrounded = true
        player.slideTimer = 0f
        player.bankAngle = 0f
        player.pitchAngle = 0f
        speed = BASE_SPEED * 0.55f
    }

    fun pause() {
        if (phase == GamePhase.PLAYING) phase = GamePhase.PAUSED
    }

    fun resume() {
        if (phase == GamePhase.PAUSED) phase = GamePhase.PLAYING
    }

    fun steerByWorldDelta(dxWorld: Float) {
        if (phase != GamePhase.PLAYING) return
        val scaled = dxWorld * settings.steeringSensitivity
        player.targetX = (player.targetX + scaled).coerceIn(-PLAYER_MAX_X, PLAYER_MAX_X)
        if (abs(scaled) > 0.014f) hasSteered = true
    }

    fun triggerJump() {
        if (phase != GamePhase.PLAYING) return
        hasJumped = true
        showJumpHintFlag = false
        if (player.isGrounded) {
            performJump()
        } else {
            jumpBufferTimer = 0.16f
        }
    }

    fun triggerSlide() {
        if (phase != GamePhase.PLAYING) return
        hasSlid = true
        showSlideHintFlag = false
        if (player.isGrounded) {
            player.slideTimer = SKIM_DURATION
            emitWaterSplash(player.x, PerspectiveProjector.PLAYER_Z, 1.25f)
            onEvent?.invoke(GameEvent.SLIDE)
        } else {
            player.vy = FAST_DROP_VELOCITY
            slideQueuedOnLand = true
        }
    }

    private fun performJump() {
        player.slideTimer = 0f
        val baseVel = if (player.hasBoots) BOOTS_JUMP_VELOCITY else JUMP_VELOCITY
        val tailwindBoost = if (activeRandomEvent?.type == RandomEventType.TAILWIND_SURGE) 1.15f else 1f
        player.vy = baseVel * tailwindBoost
        player.isGrounded = false
        jumpBufferTimer = 0f
        emitWaterSplash(player.x, PerspectiveProjector.PLAYER_Z, 0.85f)
        advanceMission(MissionKind.JUMP_COUNT, 1)
        if (player.hasBoots) score += 20 * effectiveMultiplier()
        onEvent?.invoke(GameEvent.JUMP)
    }

    private fun emitWaterSplash(x: Float, z: Float, intensity: Float) {
        if (floodLevel <= 0.15f || currentZone == DistrictZone.TUNNEL) return
        queueImpactEvent(
            ImpactBurstKind.WATER_SPLASH,
            x, 0.08f, z,
            player.vx * 0.5f, intensity * 4.0f, 0f,
            0xFFEAF8FF.toInt(), 0xFF38BDF8.toInt()
        )
        onEvent?.invoke(GameEvent.WATER_SPLASH)
    }

    private fun launchFromRamp() {
        player.slideTimer = 0f
        player.vy = RAMP_LAUNCH_VELOCITY
        player.isGrounded = false
        player.airRingCombo = 0
        jumpBufferTimer = 0f
        shakeIntensity = 0.28f
        score += 45 * effectiveMultiplier()
        showCallout(CalloutKind.RAMP_LAUNCH, "")
        onEvent?.invoke(GameEvent.RAMP_LAUNCH)
    }

    fun onBorderPuzzleTap(index: Int) {
        if (phase != GamePhase.BORDER_PUZZLE) return
        val current = activeBorderPuzzle ?: return
        val (updated, outcome) = puzzleGenerator.applyBorderTap(current, index)
        activeBorderPuzzle = updated
        when (outcome) {
            BorderTapOutcome.IGNORED -> Unit
            BorderTapOutcome.PROGRESSED -> onEvent?.invoke(GameEvent.PUZZLE_TAP)
            BorderTapOutcome.WRONG_INPUT -> {
                shakeIntensity = 0.35f
                onEvent?.invoke(GameEvent.PUZZLE_FAIL)
            }
            BorderTapOutcome.SOLVED -> resolveBorderPuzzle(solved = true)
        }
    }

    fun acceptRevive(): Boolean {
        if (phase != GamePhase.REVIVE_OFFER) return false
        val cost = currentReviveFuelCost
        if (profile.fuelCells < cost) return false
        profile = profile.copy(fuelCells = (profile.fuelCells - cost).coerceAtLeast(0))
        onProfileChanged?.invoke(profile)
        revivesUsedThisRun++
        phase = GamePhase.PLAYING
        crashState.active = false
        crashState.elapsed = 0f
        crashState.timeScale = 1f
        crashState.groundedSettled = false
        pendingImpactEvents.clear()
        player.x = 0f
        player.targetX = 0f
        player.y = 0f
        player.vy = 0f
        player.isGrounded = true
        player.slideTimer = 0f
        player.bankAngle = 0f
        player.pitchAngle = 0f
        player.invulnerableTimer = 2.4f
        player.shieldCount = 1
        speed = (BASE_SPEED + distanceMeters * 0.009f).coerceIn(BASE_SPEED, MAX_SPEED * 0.85f)
        obstacles.removeAll { it.z < 30f || it.isPhysicsActive }
        patternCooldown = 14f
        screenFlashColor = 0xFF22C55E.toInt()
        screenFlashAlpha = 0.35f
        onEvent?.invoke(GameEvent.REVIVE_USED)
        return true
    }

    fun declineRevive() {
        if (phase != GamePhase.REVIVE_OFFER) return
        finalizeRunStats()
        phase = GamePhase.GAME_OVER
        onEvent?.invoke(GameEvent.GAME_OVER)
    }

    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        worldTime += dt

        shakeIntensity = (shakeIntensity - dt * 2.5f).coerceAtLeast(0f)
        screenFlashAlpha = (screenFlashAlpha - dt * 2.4f).coerceAtLeast(0f)
        if (cityBlend < 1f) cityBlend = (cityBlend + dt * 0.45f).coerceAtMost(1f)

        val evType = activeRandomEvent?.type
        val targetRain = if (evType == RandomEventType.RAIN_STORM || evType == RandomEventType.FLASH_FLOOD) 1f else 0f
        val targetBlackout = if (evType == RandomEventType.CITY_BLACKOUT) 1f else 0f
        val targetTailwind = if (evType == RandomEventType.TAILWIND_SURGE) 1f else 0f
        // Heavy rainstorms accumulate standing floodwater across the avenue; flash floods surge to full depth!
        val targetFlood = when (evType) {
            RandomEventType.FLASH_FLOOD -> 1.0f
            RandomEventType.RAIN_STORM -> 0.80f
            else -> 0f
        }
        val targetQuake = if (evType == RandomEventType.EARTHQUAKE) 1f else 0f
        rainIntensity += (targetRain - rainIntensity) * min(1f, dt * 2.4f)
        blackoutIntensity += (targetBlackout - blackoutIntensity) * min(1f, dt * 2.2f)
        tailwindIntensity += (targetTailwind - tailwindIntensity) * min(1f, dt * 2.5f)
        floodLevel += (targetFlood - floodLevel) * min(1f, dt * 1.65f)
        earthquakeIntensity += (targetQuake - earthquakeIntensity) * min(1f, dt * 2.2f)

        activeCallout?.let { c ->
            c.age += dt
            if (c.age >= c.duration) activeCallout = null
        }

        when (phase) {
            GamePhase.TITLE -> updateTitleAmbient(dt)
            GamePhase.PLAYING -> updatePlaying(dt)
            GamePhase.BORDER_PUZZLE -> updateBorderPuzzle(dt)
            GamePhase.REVIVE_OFFER -> {
                updateCrashPhysics(dt)
                if (!crashState.active || crashState.elapsed >= 0.90f) {
                    reviveCountdown = (reviveCountdown - dt).coerceAtLeast(0f)
                    if (reviveCountdown <= 0f) declineRevive()
                }
            }
            GamePhase.GAME_OVER -> updateCrashPhysics(dt)
            GamePhase.PAUSED -> Unit
        }
    }

    private fun updateTitleAmbient(dt: Float) {
        if (hangarShowcaseActive) {
            // Smooth 360° interactive turntable inertia + gentle auto-orbit
            val idleSpin = 22f
            hangarYawVel *= (1f - min(1f, dt * 4.2f))
            val angularSpeed = if (abs(hangarYawVel) > 6f) hangarYawVel else idleSpin
            hangarYawDeg = (hangarYawDeg + angularSpeed * dt) % 360f
            player.hoverPhase += dt * 3.8f
            player.x = 0f
            player.bankAngle = 0f
            player.pitchAngle = 0f
            updateCityScenery(dt, 4.5f)
            return
        }
        val ambientSpeed = 12.5f
        roadScroll += ambientSpeed * dt
        player.hoverPhase += dt * 4.2f
        player.x = sin(worldTime * 0.65f) * 0.22f
        player.bankAngle = cos(worldTime * 0.65f) * 0.35f
        player.pitchAngle = sin(worldTime * 1.4f) * 0.04f
        updateCityScenery(dt, ambientSpeed)
    }

    private fun updatePlaying(dt: Float) {
        if (player.magnetTimer > 0f) player.magnetTimer = (player.magnetTimer - dt).coerceAtLeast(0f)
        if (player.bootsTimer > 0f) player.bootsTimer = (player.bootsTimer - dt).coerceAtLeast(0f)
        if (player.score2xTimer > 0f) player.score2xTimer = (player.score2xTimer - dt).coerceAtLeast(0f)
        if (player.turboTimer > 0f) player.turboTimer = (player.turboTimer - dt).coerceAtLeast(0f)
        if (player.invulnerableTimer > 0f) player.invulnerableTimer = (player.invulnerableTimer - dt).coerceAtLeast(0f)
        if (player.slideTimer > 0f) player.slideTimer = (player.slideTimer - dt).coerceAtLeast(0f)

        updateRandomEvent(dt)

        val baseTarget = (BASE_SPEED + distanceMeters * 0.0115f + citiesVisitedThisRun * 0.7f).coerceAtMost(MAX_SPEED)
        val eventSpeedMul = when (activeRandomEvent?.type) {
            RandomEventType.TAILWIND_SURGE -> 1.22f
            RandomEventType.DRONE_PURSUIT -> 1.12f
            RandomEventType.FLASH_FLOOD -> 0.94f
            else -> 1f
        }
        val targetSpeed = (if (player.hasTurbo) baseTarget * 1.46f else baseTarget) * eventSpeedMul
        speed += (targetSpeed - speed) * min(1f, dt * 3.0f)

        val dz = speed * dt
        val distDelta = dz * 0.48f
        roadScroll += dz
        distanceMeters += distDelta
        runElapsedSec += dt

        // 3D Ghost Replay: record compact samples & evaluate live holographic rival!
        updateGhostRecordingAndPlayback(dt)

        // Daily Route Challenge: launch featured event early and award bounty on crossing target distance!
        activeDailyChallenge?.let { dc ->
            if (!dailyChallengeEventTriggered && distanceMeters >= 55f && activeRandomEvent == null) {
                dailyChallengeEventTriggered = true
                startRandomEvent(dc.featuredEvent)
            }
            if (!dailyChallengeCompletedThisRun && distanceMeters >= dc.targetDistanceMeters) {
                dailyChallengeCompletedThisRun = true
                if (profile.lastDailyChallengeDay < dc.epochDay) {
                    profile = profile.copy(
                        walletCoins = profile.walletCoins + dc.rewardCoins,
                        fuelCells = profile.fuelCells + 2,
                        lastDailyChallengeDay = dc.epochDay
                    )
                    onProfileChanged?.invoke(profile)
                }
                score += 600f * effectiveMultiplier()
                screenFlashAlpha = 0.35f
                screenFlashColor = 0xFFFFD166.toInt()
                onEvent?.invoke(GameEvent.MISSION_SET_COMPLETE)
            }
        }

        // Seamless district zone marching: ground shader split & scenery wraps share exact zoneTransitionZ
        if (spawningZone != currentZone) {
            zoneTransitionZ -= dz
            if (zoneTransitionZ <= PerspectiveProjector.PLAYER_Z) {
                currentZone = spawningZone
                zoneTransitionZ = 200f
                showCallout(CalloutKind.ZONE_ENTERED, currentZone.name)
                onEvent?.invoke(GameEvent.ZONE_CHANGED)
            }
        } else if (distanceMeters >= nextZoneDist && activeBorderGate == null && activeDimensionPortal == null &&
            (currentUniverse == UniverseId.BLOCK_WORLD || (nextBorderGateDist - distanceMeters) > 36f)
        ) {
            spawningZone = drawNextZone(currentZone)
            zoneTransitionZ = 93.0f
            nextZoneDist = distanceMeters + 105f + random.nextFloat() * 38f
        }

        val stormBonus = when (activeRandomEvent?.type) {
            RandomEventType.EARTHQUAKE, RandomEventType.FLASH_FLOOD -> 1.75f
            RandomEventType.RAIN_STORM -> 1.5f
            else -> 1f
        }
        score += dz * 0.75f * effectiveMultiplier() * stormBonus

        missionDistanceCarry += distDelta
        if (missionDistanceCarry >= 1f) {
            val whole = missionDistanceCarry.toInt()
            missionDistanceCarry -= whole
            advanceMission(MissionKind.RUN_DISTANCE, whole)
        }

        // Environmental forces during Rain Storm, Flash Flood, and Earthquake
        activeRandomEvent?.let { ev ->
            when (ev.type) {
                RandomEventType.RAIN_STORM -> {
                    val gust = ev.windDirection * 0.24f * (0.6f + 0.4f * sin(worldTime * 3.2f))
                    player.targetX = (player.targetX + gust * dt).coerceIn(-PLAYER_MAX_X, PLAYER_MAX_X)
                }
                RandomEventType.FLASH_FLOOD -> {
                    if (player.y < 0.25f) {
                        val currentDrift = ev.windDirection * 0.28f * (0.65f + 0.35f * sin(worldTime * 3.8f))
                        player.targetX = (player.targetX + currentDrift * dt).coerceIn(-PLAYER_MAX_X, PLAYER_MAX_X)
                    }
                }
                RandomEventType.EARTHQUAKE -> {
                    val pulse = 0.22f + 0.16f * abs(sin(worldTime * 7.5f))
                    shakeIntensity = maxOf(shakeIntensity, pulse)
                }
                else -> Unit
            }
        }

        val prevX = player.x
        player.x += (player.targetX - player.x) * min(1f, dt * 21f)
        player.vx = if (dt > 0.0001f) (player.x - prevX) / dt else 0f
        val desiredBank = ((player.targetX - player.x) * 2.8f + player.vx * 0.20f).coerceIn(-1f, 1f)
        player.bankAngle += (desiredBank - player.bankAngle) * min(1f, dt * 13f)

        // Vertical jump / ramp-soar / fast-drop physics
        val gravity = if (activeRandomEvent?.type == RandomEventType.TAILWIND_SURGE) GRAVITY * 0.68f else GRAVITY
        if (jumpBufferTimer > 0f) jumpBufferTimer = (jumpBufferTimer - dt).coerceAtLeast(0f)
        if (!player.isGrounded) {
            player.vy += gravity * dt
            player.y += player.vy * dt
            if (player.y <= 0f) {
                val impactVy = abs(player.vy)
                player.y = 0f
                player.vy = 0f
                player.isGrounded = true
                player.airRingCombo = 0
                if (floodLevel > 0.15f && currentZone != DistrictZone.TUNNEL) {
                    emitWaterSplash(player.x, PerspectiveProjector.PLAYER_Z, (impactVy / 7.5f).coerceIn(0.75f, 1.55f))
                    if (impactVy > 4.0f) shakeIntensity = maxOf(shakeIntensity, 0.18f)
                }
                onEvent?.invoke(GameEvent.LAND)
                if (slideQueuedOnLand) {
                    slideQueuedOnLand = false
                    player.slideTimer = SKIM_DURATION
                    onEvent?.invoke(GameEvent.SLIDE)
                } else if (jumpBufferTimer > 0f) {
                    performJump()
                }
            }
        } else {
            player.hoverPhase += dt * (4.5f + speed * 0.14f)
        }

        val desiredPitch = when {
            !player.isGrounded -> (player.vy * 0.055f).coerceIn(-0.42f, 0.38f)
            player.isSliding -> -0.18f
            else -> 0.02f * sin(player.hoverPhase)
        }
        player.pitchAngle += (desiredPitch - player.pitchAngle) * min(1f, dt * 14f)

        trailSampleTimer += dt
        if (trailSampleTimer >= 0.026f) {
            trailSampleTimer = 0f
            val ty = if (player.isSliding) 0.12f else player.y + 0.22f
            trail.addFirst(TrailPoint(player.x, ty, PerspectiveProjector.PLAYER_Z, 0f))
            while (trail.size > 14) trail.removeLast()
        }
        for (i in trail.indices) {
            val tp = trail[i]
            trail[i] = tp.copy(z = tp.z - dz * 0.50f, age = tp.age + dt)
        }

        if (portalWarpTimer > 0f) {
            portalWarpTimer = (portalWarpTimer - dt * 1.35f).coerceAtLeast(0f)
        }

        updateCityScenery(dt, speed)
        updateSpawning(dz, distDelta)
        updateRampsAndSkyRings(dz)
        updateObstacles(dt, dz)
        updateCoins(dt, dz)
        updatePowerUps(dz)
        updateTransitGate(dz)
        updateBorderGate(dt, dz)
        updateDimensionPortal(dz)
    }

    private fun updateRandomEvent(dt: Float) {
        val current = activeRandomEvent
        if (current != null) {
            val rem = current.remainingSec - dt

            if (current.type == RandomEventType.TREASURE_DRONE) {
                treasureDrone.active = true
                treasureDrone.x = sin(worldTime * 2.4f) * 0.68f
                treasureDrone.y = 1.45f + sin(worldTime * 5.2f) * 0.12f
                treasureDrone.z = 16.5f
                treasureDrone.dropTimer -= dt
                if (treasureDrone.dropTimer <= 0f) {
                    treasureDrone.dropTimer = 0.26f
                    coins.add(Coin(nextEntityId++, treasureDrone.x, 0.32f, treasureDrone.z, phase = worldTime, value = 2))
                }
            } else if (current.type == RandomEventType.DRONE_PURSUIT) {
                // BOSS EVENT: 3D Interceptor Patrol Drone tracking, locking laser, and dropping plasma mines!
                bossDrone.active = true
                bossDrone.z = 12.2f + sin(worldTime * 1.8f) * 1.1f
                bossDrone.y = 2.05f + sin(worldTime * 4.5f) * 0.14f

                if (bossDrone.lockTimer > 0f) {
                    // Locked onto lane with red laser reticle telegraph -> glide cleanly toward targetLaneX
                    bossDrone.x += (bossDrone.targetLaneX - bossDrone.x) * min(1f, dt * 8f)
                    bossDrone.lockTimer -= dt
                    if (bossDrone.lockTimer <= 0f) {
                        // Drop glowing plasma hazard mine onto that lane!
                        obstacles.add(
                            Obstacle(
                                id = nextEntityId++,
                                kind = ObstacleKind.LASER_MINE,
                                x = bossDrone.targetLaneX,
                                z = bossDrone.z + 1.5f,
                                halfWidth = 0.26f,
                                height = 0.42f,
                                depth = 0.46f
                            )
                        )
                        shakeIntensity = 0.22f
                        onEvent?.invoke(GameEvent.BOSS_LOCK_FIRE)
                        bossDrone.attackCooldown = 1.25f
                    }
                } else {
                    // Pursue player laterally until ready to lock on
                    bossDrone.x += (player.x - bossDrone.x) * min(1f, dt * 3.4f)
                    bossDrone.attackCooldown -= dt
                    if (bossDrone.attackCooldown <= 0f && rem > 1.2f) {
                        bossDrone.targetLaneX = player.x.coerceIn(-0.66f, 0.66f)
                        bossDrone.lockTimer = 0.78f
                    }
                }
            } else if (current.type == RandomEventType.EARTHQUAKE) {
                disasterCollapseTimer -= dt
                if (disasterCollapseTimer <= 0f && rem > 1.4f) {
                    disasterCollapseTimer = 0.85f + random.nextFloat() * 0.45f
                    triggerRandomBuildingCollapse()
                }
            }

            if (rem <= 0f) {
                val finishedType = current.type
                activeRandomEvent = null
                treasureDrone.active = false
                bossDrone.active = false
                bossDrone.lockTimer = 0f
                advanceMission(MissionKind.SURVIVE_EVENTS, 1)

                if (finishedType == RandomEventType.DRONE_PURSUIT) {
                    runBossesEscaped++
                    val bossBonus = 400 * effectiveMultiplier()
                    score += bossBonus
                    runCoins += 35
                    advanceMission(MissionKind.COLLECT_COINS, 35)
                    player.shieldCount = (player.shieldCount + 1).coerceAtMost(2)
                    screenFlashColor = 0xFFFFD166.toInt()
                    screenFlashAlpha = 0.36f
                    showCallout(CalloutKind.BOSS_ESCAPED, "+$bossBonus")
                    onEvent?.invoke(GameEvent.BOSS_ESCAPED)
                } else {
                    val baseBonus = if (finishedType == RandomEventType.EARTHQUAKE || finishedType == RandomEventType.FLASH_FLOOD) 250 else 150
                    val bonus = baseBonus * effectiveMultiplier()
                    score += bonus
                    if (finishedType == RandomEventType.ROADWORK_GAUNTLET) {
                        player.shieldCount = (player.shieldCount + 1).coerceAtMost(2)
                    }
                    showCallout(CalloutKind.EVENT_CLEARED, "+$bonus")
                    onEvent?.invoke(GameEvent.RANDOM_EVENT_CLEAR)
                }
                nextRandomEventDist = distanceMeters + 100f + random.nextFloat() * 55f
            } else {
                activeRandomEvent = current.copy(remainingSec = rem)
            }
            return
        }

        if (distanceMeters >= nextRandomEventDist && activeBorderGate == null && activeTransitGate == null && activeDimensionPortal == null) {
            val disasters = listOf(RandomEventType.EARTHQUAKE, RandomEventType.FLASH_FLOOD).filter { it != lastRandomEventType }
            val chosen = if (disasters.isNotEmpty() && random.nextFloat() < 0.45f) {
                disasters.random(random)
            } else {
                RandomEventType.entries.filter { it != lastRandomEventType }.random(random)
            }
            startRandomEvent(chosen)
        }
    }

    internal fun startRandomEvent(chosen: RandomEventType) {
        lastRandomEventType = chosen
        val dur = when (chosen) {
            RandomEventType.TREASURE_DRONE -> 9.0f
            RandomEventType.DRONE_PURSUIT -> 13.0f
            RandomEventType.EARTHQUAKE -> 13.0f
            RandomEventType.FLASH_FLOOD -> 13.0f
            RandomEventType.ROADWORK_GAUNTLET -> 10.5f
            else -> 11.5f
        }
        val windDir = if (random.nextBoolean()) 1f else -1f
        activeRandomEvent = ActiveRandomEvent(chosen, dur, dur, windDir)
        when (chosen) {
            RandomEventType.TREASURE_DRONE -> {
                treasureDrone.active = true
                treasureDrone.dropTimer = 0.2f
            }
            RandomEventType.DRONE_PURSUIT -> {
                bossDrone.active = true
                bossDrone.x = 0f
                bossDrone.attackCooldown = 1.2f
                bossDrone.lockTimer = 0f
            }
            RandomEventType.EARTHQUAKE -> {
                disasterCollapseTimer = 0.35f
                shakeIntensity = maxOf(shakeIntensity, 0.72f)
                screenFlashColor = 0xFFD97706.toInt()
                screenFlashAlpha = 0.24f
                onEvent?.invoke(GameEvent.DISASTER_EARTHQUAKE)
            }
            RandomEventType.FLASH_FLOOD -> {
                shakeIntensity = maxOf(shakeIntensity, 0.36f)
                screenFlashColor = 0xFF0EA5E9.toInt()
                screenFlashAlpha = 0.24f
                onEvent?.invoke(GameEvent.DISASTER_FLOOD)
            }
            else -> Unit
        }
        showCallout(CalloutKind.EVENT_STARTED, chosen.name)
        onEvent?.invoke(GameEvent.RANDOM_EVENT_START)
    }

    private fun triggerRandomBuildingCollapse() {
        val roll = random.nextFloat()
        var mode = when {
            roll < 0.58f -> 0 // Inward snap onto all 3 road lanes as jumpable fallen skyscraper!
            roll < 0.82f -> 1 // Outward topple away from road
            else -> 2         // Vertical pancake implosion
        }

        val target: StreetBuilding? = if (mode == 0) {
            val inwardCands = buildings.filter { b ->
                !b.collapseTriggered &&
                    b.z in 42f..72f &&
                    b.zone != DistrictZone.BRIDGE &&
                    b.zone != DistrictZone.TUNNEL &&
                    obstacles.none { it.kind == ObstacleKind.COLLAPSED_RUBBLE && abs(it.z - b.z) < 18.0f }
            }
            if (inwardCands.isNotEmpty()) {
                inwardCands.random(random)
            } else {
                mode = if (random.nextBoolean()) 1 else 2
                buildings.filter {
                    !it.collapseTriggered &&
                        it.z in 28f..68f &&
                        it.zone != DistrictZone.BRIDGE &&
                        it.zone != DistrictZone.TUNNEL
                }.randomOrNull(random)
            }
        } else {
            buildings.filter {
                !it.collapseTriggered &&
                    it.z in 28f..68f &&
                    it.zone != DistrictZone.BRIDGE &&
                    it.zone != DistrictZone.TUNNEL
            }.randomOrNull(random)
        }

        val b = target ?: return
        b.collapseTriggered = true
        b.collapsePhase = 1
        b.collapseMode = mode
        b.collapseTimer = 0f
        b.collapseBounce = 0f
        b.collapseShakeX = 0f
        b.impactEmitted = false
        b.linkedObstacleId = 0L

        if (mode == 0) {
            val fromSide = if (b.x < 0f) -1f else 1f
            // rotateZ(+deg) tilts +Y left (-X); rotateZ(-deg) tilts +Y right (+X)
            b.collapseDir = fromSide
            b.collapseVel = 14f
            b.collapsePitch = 0f

            // Clear pre-existing hazards within ±5.5m so the jump-over zone is 100% fair!
            obstacles.removeAll { it.kind != ObstacleKind.COLLAPSED_RUBBLE && abs(it.z - b.z) < 5.5f }

            val obsId = nextEntityId++
            obstacles.add(
                Obstacle(
                    id = obsId,
                    kind = ObstacleKind.COLLAPSED_RUBBLE,
                    x = 0f,
                    z = b.z,
                    halfWidth = 0.94f,
                    height = 0.46f,
                    depth = 2.00f,
                    colorVariant = b.wallVariant,
                    activeState = 0f, // Waits during 0.36s seismic shudder before snapping!
                    collapseFromSide = fromSide,
                    collapseProgress = 0f,
                    collapseFallVel = 0.12f,
                    impactEmitted = false
                )
            )
            b.linkedObstacleId = obsId

            if (!hasJumped) showJumpHintFlag = true
            // Intuitive golden coin arc guiding player smoothly over the fallen building!
            coins.add(Coin(nextEntityId++, 0f, 0.88f, b.z - 1.3f, phase = 0f, value = 2))
            coins.add(Coin(nextEntityId++, 0f, 1.02f, b.z, phase = 0.5f, value = 2))
            coins.add(Coin(nextEntityId++, 0f, 0.88f, b.z + 1.3f, phase = 1.0f, value = 2))

            queueImpactEvent(
                ImpactBurstKind.BUILDING_CRACK,
                b.x - b.collapseDir * 0.5f,
                1.2f,
                b.z,
                0f, 1.8f, 0f,
                currentPalette.buildingWallA,
                0xFFD4C5A9.toInt()
            )
            onEvent?.invoke(GameEvent.BUILDING_CRACK)
        } else {
            b.collapseDir = if (b.x < 0f) 1f else -1f
            b.collapseVel = 12f
            b.collapsePitch = (random.nextFloat() - 0.5f) * 18f
            queueImpactEvent(
                ImpactBurstKind.BUILDING_CRACK,
                b.x,
                1.0f,
                b.z,
                0f, 1.6f, 0f,
                currentPalette.buildingWallA,
                0xFFD4C5A9.toInt()
            )
            onEvent?.invoke(GameEvent.BUILDING_CRACK)
        }
    }

    private fun updateRampsAndSkyRings(dz: Float) {
        val playerZ = PerspectiveProjector.PLAYER_Z

        val rampIter = jumpRamps.iterator()
        while (rampIter.hasNext()) {
            val r = rampIter.next()
            r.z -= dz
            if (r.z < -3.0f) {
                rampIter.remove()
                continue
            }
            if (!r.triggered && abs(r.z - playerZ) < (r.length * 0.42f) && abs(player.x - r.x) < (r.halfWidth + PLAYER_HALF_WIDTH)) {
                if (player.y < 0.55f) {
                    r.triggered = true
                    launchFromRamp()
                }
            }
        }

        val ringIter = skyRings.iterator()
        while (ringIter.hasNext()) {
            val ring = ringIter.next()
            ring.z -= dz
            if (ring.z < -2.0f || ring.collected) {
                ringIter.remove()
                continue
            }
            if (abs(ring.z - playerZ) < 0.95f) {
                val dx = abs(player.x - ring.x)
                val dy = abs((player.y + 0.30f) - ring.y)
                if (dx < ring.radius + 0.16f && dy < ring.radius + 0.22f) {
                    ring.collected = true
                    player.airRingCombo++
                    runSkyRingsPassed++
                    advanceMission(MissionKind.PASS_SKY_RINGS, 1)
                    val bonus = 60 * player.airRingCombo * effectiveMultiplier()
                    score += bonus
                    runCoins += 5
                    advanceMission(MissionKind.COLLECT_COINS, 5)
                    showCallout(CalloutKind.SKY_RING_COMBO, "×${player.airRingCombo}  +$bonus")
                    onEvent?.invoke(GameEvent.SKY_RING_PASSED)
                    ringIter.remove()
                }
            }
        }
    }

    private fun updateBorderPuzzle(dt: Float) {
        val puzzle = activeBorderPuzzle ?: run {
            phase = GamePhase.PLAYING
            return
        }
        val slowDt = dt * 0.07f
        roadScroll += speed * slowDt
        updateCityScenery(slowDt, speed)

        val nextFlash = (puzzle.errorFlashTimer - dt).coerceAtLeast(0f)
        val updated = if (puzzle.isPreviewingSignal) {
            puzzle.copy(signalPreviewElapsed = puzzle.signalPreviewElapsed + dt, errorFlashTimer = nextFlash)
        } else {
            puzzle.copy(remainingTimeSec = (puzzle.remainingTimeSec - dt).coerceAtLeast(0f), errorFlashTimer = nextFlash)
        }
        activeBorderPuzzle = updated
        if (!updated.isPreviewingSignal && updated.remainingTimeSec <= 0f) {
            resolveBorderPuzzle(solved = false)
        }
    }

    private fun resolveBorderPuzzle(solved: Boolean) {
        val puzzle = activeBorderPuzzle
        activeBorderPuzzle = null
        phase = GamePhase.PLAYING

        val gate = activeBorderGate
        if (gate != null) {
            gate.opened = true
            gate.openProgress = 0.01f
        }

        currentCityIdx = nextCityIdx
        nextCityIdx = queuedNextCityIdx
        queuedNextCityIdx = drawNextCityIndex(current = nextCityIdx)
        cityBlend = 0f
        legStartDistance = distanceMeters
        currentLegLength = 290f + random.nextFloat() * 70f
        nextBorderGateDist = distanceMeters + currentLegLength
        nextTransitGateDist = distanceMeters + currentLegLength * 0.48f
        if (spawningZone != DistrictZone.DOWNTOWN) {
            spawningZone = DistrictZone.DOWNTOWN
            zoneTransitionZ = 93.0f
        }
        nextZoneDist = distanceMeters + 78f + random.nextFloat() * 28f
        citiesVisitedThisRun++

        val unlockedCount = maxOf(profile.unlockedCitiesCount, citiesVisitedThisRun.coerceAtMost(Cities.ALL.size))
        if (unlockedCount != profile.unlockedCitiesCount) {
            profile = profile.copy(unlockedCitiesCount = unlockedCount)
            onProfileChanged?.invoke(profile)
        }

        if (solved) {
            puzzlesSolved++
            advanceMission(MissionKind.SOLVE_GATES, 1)
            val bonusScore = 300 * effectiveMultiplier()
            val bonusCoins = 25
            score += bonusScore
            runCoins += bonusCoins
            advanceMission(MissionKind.COLLECT_COINS, bonusCoins)
            player.invulnerableTimer = 1.8f
            shakeIntensity = 0.45f
            screenFlashColor = 0xFFFFD166.toInt()
            screenFlashAlpha = 0.35f
            showCallout(CalloutKind.CITY_ARRIVED, puzzle?.nextCity?.code.orEmpty())
            onEvent?.invoke(GameEvent.PUZZLE_SUCCESS)
            onEvent?.invoke(GameEvent.CITY_TRANSITION)
        } else {
            shakeIntensity = 0.6f
            screenFlashColor = 0xFFE63946.toInt()
            screenFlashAlpha = 0.35f
            player.invulnerableTimer = 1.6f
            speed = (speed * 0.80f).coerceAtLeast(BASE_SPEED)
            showCallout(CalloutKind.CITY_ARRIVED, puzzle?.nextCity?.code.orEmpty())
            onEvent?.invoke(GameEvent.PUZZLE_FAIL)
            onEvent?.invoke(GameEvent.CITY_TRANSITION)
        }

        obstacles.removeAll { it.z < 28f }
        patternCooldown = 14f
    }

    private fun refillCityBag(excludeIdx: Int) {
        cityBag.clear()
        Cities.ALL.indices.filter { it != excludeIdx }.shuffled(random).forEach { cityBag.addLast(it) }
    }

    private fun drawNextCityIndex(current: Int): Int {
        if (cityBag.isEmpty()) refillCityBag(excludeIdx = current)
        val picked = cityBag.removeFirst()
        return if (picked == current) (current + 1) % Cities.ALL.size else picked
    }

    private fun refillZoneBag(exclude: DistrictZone) {
        zoneBag.clear()
        DistrictZone.entries.filter { it != exclude }.shuffled(random).forEach { zoneBag.addLast(it) }
    }

    private fun drawNextZone(current: DistrictZone): DistrictZone {
        if (zoneBag.isEmpty()) refillZoneBag(exclude = current)
        val picked = zoneBag.removeFirst()
        return if (picked == current) DistrictZone.entries[(current.ordinal + 1) % DistrictZone.entries.size] else picked
    }

    private fun updateSpawning(dz: Float, distDelta: Float) {
        powerUpCooldownM -= distDelta
        rampCooldownM -= distDelta

        if (distanceMeters >= nextPortalDist && activeDimensionPortal == null && activeBorderGate == null && activeTransitGate == null) {
            val targetUni = if (currentUniverse == UniverseId.EARTH) UniverseId.BLOCK_WORLD else UniverseId.EARTH
            activeDimensionPortal = DimensionPortal(id = nextEntityId++, targetUniverse = targetUni, z = 84f)
            patternCooldown = 36f
            return
        }

        if (currentUniverse == UniverseId.EARTH && distanceMeters >= nextBorderGateDist &&
            activeBorderGate == null && activeTransitGate == null && activeDimensionPortal == null
        ) {
            activeBorderGate = BorderGate(id = nextEntityId++, nextCity = upcomingCityId, z = 82f)
            patternCooldown = 40f
            return
        }

        if (distanceMeters >= nextTransitGateDist && activeTransitGate == null && activeBorderGate == null && activeDimensionPortal == null) {
            nextTransitGateDist = distanceMeters + 165f + random.nextFloat() * 45f
            val diff = (citiesVisitedThisRun - 1).coerceIn(0, 4)
            activeTransitGate = puzzleGenerator.createTransitGate(z = 78f, difficulty = diff)
            patternCooldown = 34f
            return
        }

        if (patternCooldown > 0f) {
            patternCooldown -= dz
            return
        }

        val ev = activeRandomEvent?.type
        val spacing = when (ev) {
            RandomEventType.RUSH_CONVOY -> 13.8f
            RandomEventType.ROADWORK_GAUNTLET -> 15.2f
            RandomEventType.TREASURE_DRONE, RandomEventType.DRONE_PURSUIT -> 21.5f
            else -> (20.2f - distanceMeters * 0.0042f).coerceIn(13.2f, 20.2f)
        }

        spawnAccumulator += dz
        if (spawnAccumulator >= spacing) {
            spawnAccumulator = 0f
            // Spawn exciting 3D Launch Ramp + Sky-Rings aerial sequence (never inside closed Tunnel!)
            if (rampCooldownM <= 0f && ev != RandomEventType.ROADWORK_GAUNTLET && spawningZone != DistrictZone.TUNNEL) {
                val baseCd = 88f + random.nextFloat() * 48f
                rampCooldownM = if (spawningZone == DistrictZone.PARK) baseCd * 0.8f else baseCd
                spawnRampAndSkyRings(startZ = 78f)
                patternCooldown = 16f
                return
            }

            when (ev) {
                RandomEventType.RUSH_CONVOY -> if (currentUniverse == UniverseId.BLOCK_WORLD) spawnMinecartPattern(78f, moving = true) else spawnRushConvoyPattern(78f)
                RandomEventType.ROADWORK_GAUNTLET -> spawnRoadworkGauntletPattern(78f)
                else -> if (currentUniverse == UniverseId.BLOCK_WORLD) spawnBlockUniversePattern(78f) else spawnCityObstaclePattern(78f)
            }
        }
    }

    /**
     * Spawns a glowing 3D Launch Ramp leading smoothly over a vehicle (or voxel TNT/Minecart)
     * straight through 3 floating 3D Golden Sky-Rings!
     */
    private fun spawnRampAndSkyRings(startZ: Float) {
        val rx = listOf(-0.54f, 0f, 0.54f).random(random)
        jumpRamps.add(JumpRamp(id = nextEntityId++, x = rx, z = startZ))

        val obstacleKind = if (currentUniverse == UniverseId.BLOCK_WORLD) {
            if (random.nextBoolean()) ObstacleKind.TNT_STACK else ObstacleKind.MINECART
        } else {
            ObstacleKind.CITY_VAN
        }
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = obstacleKind,
                x = rx,
                z = startZ + 5.8f,
                halfWidth = if (obstacleKind == ObstacleKind.TNT_STACK) 0.30f else 0.26f,
                height = if (obstacleKind == ObstacleKind.TNT_STACK) 0.98f else 1.04f,
                depth = if (obstacleKind == ObstacleKind.TNT_STACK) 0.98f else 1.50f,
                colorVariant = random.nextInt(2)
            )
        )

        // 3 floating aerial Sky-Rings curved along the launch arc!
        val ringXs = listOf(rx, rx * 0.65f, rx * 0.35f)
        val ringYs = listOf(1.52f, 2.08f, 1.48f)
        val ringZs = listOf(startZ + 4.8f, startZ + 10.2f, startZ + 15.6f)
        for (i in 0 until 3) {
            skyRings.add(
                SkyRing(
                    id = nextEntityId++,
                    x = ringXs[i],
                    y = ringYs[i],
                    z = ringZs[i],
                    phase = i * 0.8f
                )
            )
            coins.add(Coin(nextEntityId++, ringXs[i], ringYs[i], ringZs[i], phase = i * 0.6f, value = 2))
        }
    }

    private fun spawnRushConvoyPattern(startZ: Float) {
        val lane = listOf(-0.58f, 0f, 0.58f).random(random)
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.MOVING_TRAM,
                x = lane, z = startZ,
                halfWidth = 0.25f, height = 1.12f, depth = 1.55f,
                colorVariant = random.nextInt(2),
                baseX = lane * 0.5f, oscAmp = 0.42f, oscSpeed = 2.1f, oscPhase = random.nextFloat() * 6.28f
            )
        )
        val coinLane = if (lane > 0f) -0.58f else 0.58f
        spawnCoinArc(startZ - 2f, count = 5, startX = coinLane, endX = coinLane, height = 0.30f)
    }

    private fun spawnRoadworkGauntletPattern(startZ: Float) {
        when (gauntletStep++ % 5) {
            0 -> {
                obstacles.add(Obstacle(nextEntityId++, ObstacleKind.LOW_BARRICADE, 0f, z = startZ, halfWidth = 0.92f, height = 0.36f, depth = 0.35f))
                if (!hasJumped) showJumpHintFlag = true
                coins.add(Coin(nextEntityId++, 0f, 0.85f, startZ, phase = 0f, value = 2))
            }
            1 -> {
                obstacles.add(Obstacle(nextEntityId++, ObstacleKind.OVERHEAD_SIGN, 0f, z = startZ, halfWidth = 0.94f, height = 1.48f, bottomClearance = 0.44f, depth = 0.38f))
                if (!hasSlid) showSlideHintFlag = true
                spawnCoinArc(startZ - 2f, count = 3, startX = 0f, endX = 0f, height = 0.16f)
            }
            2 -> spawnTrafficCones(startZ, forceWide = true)
            3 -> spawnRailCrossing(startZ)
            else -> spawnWreckingBall(startZ)
        }
        roadworkToggle = !roadworkToggle
    }

    private fun spawnDoubleDeckerBus(startZ: Float) {
        val lane = listOf(-0.56f, 0f, 0.56f).random(random)
        val colorVar = if (currentCityId == CityId.LONDON) 0 else random.nextInt(2)
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.DOUBLE_DECKER_BUS,
                x = lane,
                z = startZ,
                halfWidth = 0.28f,
                height = 1.85f,
                depth = 2.65f,
                colorVariant = colorVar
            )
        )
        val safeX = when {
            lane < -0.2f -> 0.56f
            lane > 0.2f -> -0.56f
            else -> if (random.nextBoolean()) -0.56f else 0.56f
        }
        spawnCoinArc(startZ - 3f, count = 5, startX = safeX, endX = safeX, height = 0.30f)
        maybeSpawnPowerUp(safeX, startZ + 11f)
    }

    private fun spawnWreckingBall(startZ: Float) {
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.WRECKING_BALL,
                x = 0f,
                z = startZ,
                halfWidth = 0.22f,
                height = 0.92f,
                bottomClearance = 0.29f,
                depth = 0.48f,
                colorVariant = 0,
                baseX = 0f,
                oscAmp = 0.62f,
                oscSpeed = 2.15f + (distanceMeters * 0.0008f).coerceAtMost(0.9f),
                oscPhase = random.nextFloat() * 6.28f
            )
        )
        if (!hasSlid) showSlideHintFlag = true
        spawnCoinArc(startZ - 2f, count = 4, startX = 0f, endX = 0f, height = 0.16f)
    }

    private fun spawnSteamVents(startZ: Float) {
        val lanes = listOf(-0.56f, 0f, 0.56f).shuffled(random)
        val count = if (distanceMeters > 80f && random.nextFloat() < 0.65f) 2 else 1
        for (i in 0 until count) {
            obstacles.add(
                Obstacle(
                    id = nextEntityId++,
                    kind = ObstacleKind.STEAM_VENT,
                    x = lanes[i],
                    z = startZ,
                    halfWidth = 0.27f,
                    height = 1.65f,
                    depth = 0.62f,
                    colorVariant = i,
                    oscSpeed = 0.38f,
                    oscPhase = if (i == 0) 0f else 0.5f
                )
            )
        }
        val safeX = lanes.last()
        spawnCoinArc(startZ - 2.5f, count = 4, startX = safeX, endX = safeX, height = 0.30f)
    }

    private fun spawnContainerStack(startZ: Float) {
        val side = if (random.nextBoolean()) -0.52f else 0.52f
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.CONTAINER_STACK,
                x = side,
                z = startZ,
                halfWidth = 0.44f,
                height = 1.78f,
                depth = 2.75f,
                colorVariant = random.nextInt(4)
            )
        )
        val safeX = -side * 1.12f
        spawnCoinArc(startZ - 3f, count = 5, startX = safeX, endX = safeX, height = 0.30f)
        maybeSpawnPowerUp(safeX, startZ + 11f)
    }

    private fun spawnTrafficCones(startZ: Float, forceWide: Boolean = false) {
        val wide = forceWide || random.nextBoolean()
        val cx = if (wide) 0f else (if (random.nextBoolean()) -0.40f else 0.40f)
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.TRAFFIC_CONES,
                x = cx,
                z = startZ,
                halfWidth = if (wide) 0.88f else 0.48f,
                height = 0.40f,
                depth = 0.36f,
                colorVariant = if (wide) 1 else 0
            )
        )
        if (!hasJumped) showJumpHintFlag = true
        for (i in 0 until 3) {
            coins.add(Coin(nextEntityId++, cx, if (i == 1) 0.90f else 0.58f, startZ - 2.0f + i * 2.0f, phase = i * 0.5f))
        }
    }

    private fun spawnRailCrossing(startZ: Float) {
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.RAIL_CROSSING,
                x = 0f,
                z = startZ,
                halfWidth = 0.94f,
                height = 1.18f,
                bottomClearance = 0.44f,
                depth = 0.34f,
                colorVariant = 0
            )
        )
        if (!hasSlid) showSlideHintFlag = true
        spawnCoinArc(startZ - 3f, count = 4, startX = 0f, endX = 0f, height = 0.16f)
    }

    private fun spawnClassicVan(startZ: Float) {
        val vx = random.nextFloat() * 1.2f - 0.6f
        obstacles.add(Obstacle(nextEntityId++, ObstacleKind.CITY_VAN, vx, z = startZ, halfWidth = 0.25f, height = 1.08f, depth = 1.45f, colorVariant = random.nextInt(2)))
        val safeX = if (vx > 0f) -0.56f else 0.56f
        spawnCoinArc(startZ - 4f, count = 5, startX = safeX * 0.7f, endX = safeX, height = 0.30f)
        maybeSpawnPowerUp(safeX, startZ + 10f)
    }

    private fun spawnGapVans(startZ: Float) {
        val gapCenter = random.nextFloat() * 0.58f - 0.29f
        val leftW = (gapCenter - 0.40f) - (-0.98f)
        val rightW = 0.98f - (gapCenter + 0.40f)
        if (leftW > 0.24f) obstacles.add(Obstacle(nextEntityId++, ObstacleKind.CITY_VAN, -0.98f + leftW * 0.5f, z = startZ, halfWidth = (leftW * 0.5f).coerceAtMost(0.28f), height = 1.12f, depth = 1.4f, colorVariant = 0))
        if (rightW > 0.24f) obstacles.add(Obstacle(nextEntityId++, ObstacleKind.CITY_VAN, 0.98f - rightW * 0.5f, z = startZ, halfWidth = (rightW * 0.5f).coerceAtMost(0.28f), height = 1.12f, depth = 1.4f, colorVariant = 1))
        spawnCoinArc(startZ - 2f, count = 4, startX = gapCenter, endX = gapCenter, height = 0.30f)
        maybeSpawnPowerUp(gapCenter, startZ + 11f)
    }

    private fun spawnStaggeredVans(startZ: Float) {
        val firstSide = if (random.nextBoolean()) -0.52f else 0.52f
        obstacles.add(Obstacle(nextEntityId++, ObstacleKind.CITY_VAN, firstSide, z = startZ, halfWidth = 0.25f, height = 1.1f, depth = 1.35f, colorVariant = 0))
        obstacles.add(Obstacle(nextEntityId++, ObstacleKind.CITY_VAN, -firstSide * 0.9f, z = startZ + 12f, halfWidth = 0.25f, height = 1.1f, depth = 1.35f, colorVariant = 1))
        spawnCoinArc(startZ, count = 6, startX = -firstSide * 0.7f, endX = firstSide * 0.7f, height = 0.30f)
        patternCooldown = 8f
    }

    private fun spawnMovingTram(startZ: Float) {
        obstacles.add(
            Obstacle(
                nextEntityId++, ObstacleKind.MOVING_TRAM, 0f, z = startZ,
                halfWidth = 0.26f, height = 1.16f, depth = 1.55f, colorVariant = 1,
                baseX = 0f, oscAmp = 0.54f,
                oscSpeed = 1.9f + (distanceMeters * 0.001f).coerceAtMost(1.3f),
                oscPhase = random.nextFloat() * (PI * 2).toFloat()
            )
        )
    }

    private fun spawnLowBarricade(startZ: Float) {
        val wide = random.nextBoolean()
        val bx = if (wide) 0f else (if (random.nextBoolean()) -0.36f else 0.36f)
        obstacles.add(Obstacle(nextEntityId++, ObstacleKind.LOW_BARRICADE, bx, z = startZ, halfWidth = if (wide) 0.90f else 0.52f, height = 0.36f, depth = 0.35f))
        if (!hasJumped) showJumpHintFlag = true
        for (i in 0 until 3) coins.add(Coin(nextEntityId++, bx, if (i == 1) 0.88f else 0.56f, startZ - 2.2f + i * 2.2f, phase = i * 0.5f))
    }

    private fun spawnOverheadSign(startZ: Float) {
        val wide = random.nextBoolean()
        val sx = if (wide) 0f else (if (random.nextBoolean()) -0.35f else 0.35f)
        obstacles.add(Obstacle(nextEntityId++, ObstacleKind.OVERHEAD_SIGN, sx, z = startZ, halfWidth = if (wide) 0.94f else 0.56f, height = 1.48f, bottomClearance = 0.44f, depth = 0.38f))
        if (!hasSlid) showSlideHintFlag = true
        spawnCoinArc(startZ - 3f, count = 4, startX = sx, endX = sx, height = 0.16f)
    }

    private fun spawnCityObstaclePattern(startZ: Float) {
        val allowTram = distanceMeters > 70f
        when (spawningZone) {
            DistrictZone.DOWNTOWN -> {
                val roll = random.nextInt(if (allowTram) 11 else 10)
                when (roll) {
                    0 -> spawnClassicVan(startZ)
                    1 -> spawnLowBarricade(startZ)
                    2 -> spawnOverheadSign(startZ)
                    3 -> spawnGapVans(startZ)
                    4 -> spawnStaggeredVans(startZ)
                    5 -> spawnDoubleDeckerBus(startZ)
                    6 -> spawnWreckingBall(startZ)
                    7 -> spawnTrafficCones(startZ)
                    8 -> spawnRailCrossing(startZ)
                    9 -> spawnSteamVents(startZ)
                    else -> spawnMovingTram(startZ)
                }
            }
            DistrictZone.BRIDGE -> {
                when (random.nextInt(if (allowTram) 7 else 6)) {
                    0, 1 -> spawnDoubleDeckerBus(startZ)
                    2 -> spawnGapVans(startZ)
                    3 -> spawnRailCrossing(startZ)
                    4 -> spawnOverheadSign(startZ)
                    5 -> spawnTrafficCones(startZ)
                    else -> spawnMovingTram(startZ)
                }
            }
            DistrictZone.TUNNEL -> {
                when (random.nextInt(if (allowTram) 6 else 5)) {
                    0, 1 -> spawnSteamVents(startZ)
                    2 -> spawnRailCrossing(startZ)
                    3 -> spawnLowBarricade(startZ)
                    4 -> spawnOverheadSign(startZ)
                    else -> spawnMovingTram(startZ)
                }
            }
            DistrictZone.HARBOR -> {
                when (random.nextInt(7)) {
                    0, 1, 2 -> spawnContainerStack(startZ)
                    3 -> spawnWreckingBall(startZ)
                    4 -> spawnSteamVents(startZ)
                    5 -> spawnTrafficCones(startZ)
                    else -> spawnRailCrossing(startZ)
                }
            }
            DistrictZone.PARK -> {
                when (random.nextInt(if (allowTram) 6 else 5)) {
                    0 -> spawnTrafficCones(startZ)
                    1 -> spawnDoubleDeckerBus(startZ)
                    2 -> spawnLowBarricade(startZ)
                    3 -> spawnOverheadSign(startZ)
                    4 -> spawnStaggeredVans(startZ)
                    else -> spawnMovingTram(startZ)
                }
            }
            DistrictZone.BAZAAR -> {
                when (random.nextInt(6)) {
                    0 -> spawnTrafficCones(startZ)
                    1 -> spawnRailCrossing(startZ)
                    2 -> spawnLowBarricade(startZ)
                    3 -> spawnOverheadSign(startZ)
                    4 -> spawnClassicVan(startZ)
                    else -> spawnWreckingBall(startZ)
                }
            }
        }
    }

    private fun spawnMinecartPattern(startZ: Float, moving: Boolean = false) {
        val lane = listOf(-0.56f, 0f, 0.56f).random(random)
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.MINECART,
                x = lane,
                z = startZ,
                halfWidth = 0.28f,
                height = 0.96f,
                depth = 1.48f,
                colorVariant = random.nextInt(3),
                baseX = if (moving) lane * 0.45f else lane,
                oscAmp = if (moving) 0.48f else 0f,
                oscSpeed = if (moving) 2.0f + (distanceMeters * 0.0008f).coerceAtMost(1.1f) else 0f,
                oscPhase = random.nextFloat() * 6.28f
            )
        )
        val safeX = if (lane > 0f) -0.56f else 0.56f
        spawnCoinArc(startZ - 3f, count = 5, startX = safeX, endX = safeX, height = 0.32f)
        maybeSpawnPowerUp(safeX, startZ + 11f)
    }

    private fun spawnTntStackPattern(startZ: Float) {
        val twoLanes = random.nextBoolean()
        if (twoLanes) {
            val openLane = listOf(-0.56f, 0f, 0.56f).random(random)
            for (lane in listOf(-0.56f, 0f, 0.56f)) {
                if (lane == openLane) continue
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.TNT_STACK,
                        x = lane,
                        z = startZ,
                        halfWidth = 0.30f,
                        height = 1.00f,
                        depth = 1.00f,
                        colorVariant = random.nextInt(2)
                    )
                )
            }
            spawnCoinArc(startZ - 2.5f, count = 5, startX = openLane, endX = openLane, height = 0.32f)
            maybeSpawnPowerUp(openLane, startZ + 11f)
        } else {
            val lane = listOf(-0.56f, 0f, 0.56f).random(random)
            obstacles.add(
                Obstacle(
                    id = nextEntityId++,
                    kind = ObstacleKind.TNT_STACK,
                    x = lane,
                    z = startZ,
                    halfWidth = 0.30f,
                    height = 1.00f,
                    depth = 1.00f,
                    colorVariant = 1
                )
            )
            obstacles.add(
                Obstacle(
                    id = nextEntityId++,
                    kind = ObstacleKind.TNT_STACK,
                    x = -lane,
                    z = startZ + 10.5f,
                    halfWidth = 0.30f,
                    height = 1.00f,
                    depth = 1.00f,
                    colorVariant = 0
                )
            )
            spawnCoinArc(startZ, count = 5, startX = -lane * 0.7f, endX = lane * 0.7f, height = 0.32f)
            patternCooldown = 7f
        }
    }

    private fun spawnVoxelFencePattern(startZ: Float) {
        val wide = random.nextFloat() < 0.65f
        val fx = if (wide) 0f else (if (random.nextBoolean()) -0.38f else 0.38f)
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.VOXEL_FENCE,
                x = fx,
                z = startZ,
                halfWidth = if (wide) 0.94f else 0.54f,
                height = 0.44f,
                depth = 0.38f,
                colorVariant = random.nextInt(2)
            )
        )
        if (!hasJumped) showJumpHintFlag = true
        for (i in 0 until 3) {
            coins.add(Coin(nextEntityId++, fx, if (i == 1) 0.94f else 0.62f, startZ - 2.0f + i * 2.0f, phase = i * 0.5f, value = 2))
        }
    }

    private fun spawnBlockUniversePattern(startZ: Float) {
        val roll = random.nextInt(8)
        when (roll) {
            0, 1 -> spawnMinecartPattern(startZ, moving = roll == 1 && distanceMeters > 55f)
            2, 3 -> spawnTntStackPattern(startZ)
            4, 5 -> spawnVoxelFencePattern(startZ)
            6 -> spawnOverheadSign(startZ)
            else -> if (random.nextBoolean()) spawnSteamVents(startZ) else spawnWreckingBall(startZ)
        }
    }

    private fun spawnCoinArc(startZ: Float, count: Int, startX: Float, endX: Float, height: Float) {
        for (i in 0 until count) {
            val t = if (count <= 1) 0f else i.toFloat() / (count - 1)
            val x = (startX + (endX - startX) * t).coerceIn(-0.82f, 0.82f)
            coins.add(Coin(nextEntityId++, x, height, startZ + i * 2.5f, phase = i * 0.45f))
        }
    }

    private fun maybeSpawnPowerUp(x: Float, z: Float) {
        if (powerUpCooldownM > 0f) return
        powerUpCooldownM = 110f + random.nextFloat() * 55f
        val regularTypes = listOf(
            PowerUpType.MAGNET,
            PowerUpType.SPRING_BOOTS,
            PowerUpType.SCORE_2X,
            PowerUpType.SHIELD,
            PowerUpType.TURBO
        )
        val picked = if (distanceMeters >= 90f && random.nextFloat() < 0.14f) {
            PowerUpType.FUEL_CELL
        } else {
            regularTypes.random(random)
        }
        powerUps.add(PowerUpPickup(nextEntityId++, picked, x.coerceIn(-0.72f, 0.72f), 0.42f, z, phase = random.nextFloat() * 6f))
    }

    private fun updateObstacles(dt: Float, dz: Float) {
        val playerZ = PerspectiveProjector.PLAYER_Z
        val playerBottom = player.y
        val playerTop = player.y + if (player.isSliding) CRAFT_SKIM_HEIGHT else CRAFT_NORMAL_HEIGHT

        val iter = obstacles.iterator()
        while (iter.hasNext()) {
            val obs = iter.next()
            if (obs.isPhysicsActive) {
                if (!updateSinglePhysicsObstacle(obs, dt, dz)) {
                    iter.remove()
                }
                continue
            }

            obs.z -= dz
            if ((obs.kind == ObstacleKind.MOVING_TRAM || obs.kind == ObstacleKind.WRECKING_BALL ||
                    (obs.kind == ObstacleKind.MINECART && obs.oscAmp > 0.01f)) && !obs.shattered
            ) {
                obs.x = obs.baseX + sin(worldTime * obs.oscSpeed + obs.oscPhase) * obs.oscAmp
            } else if (obs.kind == ObstacleKind.STEAM_VENT && !obs.shattered) {
                val raw = (worldTime * obs.oscSpeed + obs.oscPhase) % 1f
                val p = if (raw < 0f) raw + 1f else raw
                obs.activeState = when {
                    p < 0.42f -> 0f
                    p < 0.58f -> ((p - 0.42f) / 0.16f) * 0.50f
                    else -> 0.55f + ((p - 0.58f) / 0.42f) * 0.45f
                }
            } else if (obs.kind == ObstacleKind.RAIL_CROSSING && !obs.shattered) {
                obs.activeState = ((46f - obs.z) / 22f).coerceIn(0f, 1f)
            } else if (obs.kind == ObstacleKind.COLLAPSED_RUBBLE && !obs.shattered) {
                if (obs.activeState >= 0.5f) {
                    if (!obs.impactEmitted) {
                        val accel = 1.75f + 4.8f * sin(obs.collapseProgress.coerceIn(0f, 1f) * (PI.toFloat() * 0.5f))
                        obs.collapseFallVel += accel * dt
                        obs.collapseProgress = (obs.collapseProgress + obs.collapseFallVel * dt).coerceAtMost(1f)
                        if (obs.collapseProgress >= 1f) {
                            obs.impactEmitted = true
                            obs.collapseBounceAmp = 0.07f
                            shakeIntensity = maxOf(shakeIntensity, 0.72f)
                            screenFlashColor = 0xFFD97706.toInt()
                            screenFlashAlpha = maxOf(screenFlashAlpha, 0.18f)
                            queueImpactEvent(
                                ImpactBurstKind.BUILDING_COLLAPSE,
                                0f, 0.45f, obs.z,
                                -obs.collapseFromSide * 4.2f, 5.8f, 1.5f,
                                currentPalette.buildingWallA,
                                0xFFD4C5A9.toInt()
                            )
                            onEvent?.invoke(GameEvent.BUILDING_COLLAPSE)
                        }
                    } else {
                        obs.collapseBounceAmp *= exp(-dt * 7.8f)
                        obs.collapseProgress = 1f - abs(sin(worldTime * 22f)) * obs.collapseBounceAmp
                    }
                }
            }
            if (obs.z < -3.0f) {
                iter.remove()
                continue
            }
            if (obs.shattered) continue

            // Steam vents are harmless while dormant or in warning telegraph phase
            if (obs.kind == ObstacleKind.STEAM_VENT && obs.activeState < 0.55f) continue
            // Falling upper building trunk is still high in mid-air until 72% toppled
            if (obs.kind == ObstacleKind.COLLAPSED_RUBBLE && obs.collapseProgress < 0.72f) continue

            val zHalf = obs.depth * 0.5f + 0.24f
            if (abs(obs.z - playerZ) < zHalf) {
                val lateralDist = abs(player.x - obs.x)
                val hitHalfW = obs.halfWidth + PLAYER_HALF_WIDTH * 0.78f
                val verticalOverlap = playerBottom < (obs.height - 0.05f) && playerTop > (obs.bottomClearance + 0.04f)

                val isSkimObstacle = obs.kind == ObstacleKind.OVERHEAD_SIGN ||
                    obs.kind == ObstacleKind.RAIL_CROSSING ||
                    obs.kind == ObstacleKind.WRECKING_BALL

                if (lateralDist < hitHalfW && verticalOverlap) {
                    handleObstacleHit(obs)
                } else if (obs.kind == ObstacleKind.COLLAPSED_RUBBLE && !obs.vaultedCounted &&
                    lateralDist < hitHalfW && playerBottom >= obs.height - 0.06f
                ) {
                    obs.vaultedCounted = true
                    val bonus = 60 * effectiveMultiplier()
                    score += bonus
                    runCoins += 3
                    advanceMission(MissionKind.COLLECT_COINS, 3)
                    showCallout(CalloutKind.RUBBLE_VAULT, "+$bonus")
                    onEvent?.invoke(GameEvent.RUBBLE_VAULT)
                    queueImpactEvent(
                        ImpactBurstKind.GROUND_BOUNCE,
                        player.x, obs.height + 0.04f, obs.z,
                        0f, 2.2f, 2.0f,
                        0xFFFFD43B.toInt(), 0xFFD4C5A9.toInt()
                    )
                } else if (isSkimObstacle && !obs.slidUnderCounted &&
                    lateralDist < hitHalfW && player.isSliding && playerTop <= obs.bottomClearance + 0.06f
                ) {
                    obs.slidUnderCounted = true
                    advanceMission(MissionKind.SLIDE_UNDER, 1)
                    score += 30 * effectiveMultiplier()
                } else if (!obs.grazed && verticalOverlap && lateralDist < hitHalfW + 0.22f) {
                    obs.grazed = true
                    runCloseCalls++
                    val bonus = 25 * effectiveMultiplier()
                    score += bonus
                    advanceMission(MissionKind.CLOSE_CALLS, 1)
                    showCallout(CalloutKind.CLOSE_CALL, "+$bonus")
                    onEvent?.invoke(GameEvent.CLOSE_CALL)
                }
            }
        }
    }

    private fun queueImpactEvent(
        kind: ImpactBurstKind,
        x: Float,
        y: Float,
        z: Float,
        vx: Float,
        vy: Float,
        vz: Float,
        colA: Int,
        colB: Int
    ) {
        while (pendingImpactEvents.size >= 16) pendingImpactEvents.removeFirst()
        pendingImpactEvents.addLast(PhysicsImpactEvent(kind, x, y, z, vx, vy, vz, colA, colB))
    }

    private fun obstacleMass(kind: ObstacleKind): Float = when (kind) {
        ObstacleKind.TRAFFIC_CONES -> 0.25f
        ObstacleKind.LOW_BARRICADE -> 0.45f
        ObstacleKind.VOXEL_FENCE -> 0.55f
        ObstacleKind.LASER_MINE -> 0.50f
        ObstacleKind.RAIL_CROSSING -> 0.85f
        ObstacleKind.TNT_STACK -> 0.90f
        ObstacleKind.OVERHEAD_SIGN -> 1.15f
        ObstacleKind.MINECART -> 1.45f
        ObstacleKind.CITY_VAN -> 1.65f
        ObstacleKind.MOVING_TRAM -> 2.10f
        ObstacleKind.WRECKING_BALL -> 3.60f
        ObstacleKind.CONTAINER_STACK -> 4.20f
        ObstacleKind.DOUBLE_DECKER_BUS -> 4.60f
        ObstacleKind.COLLAPSED_RUBBLE -> 3.40f
        ObstacleKind.STEAM_VENT -> 99.0f
    }

    private fun obstacleColors(obs: Obstacle): Pair<Int, Int> {
        val pal = currentPalette
        return when (obs.kind) {
            ObstacleKind.TRAFFIC_CONES -> 0xFFFF6B1A.toInt() to 0xFFFFF8E8.toInt()
            ObstacleKind.LOW_BARRICADE -> pal.barricadeYellow to pal.gantrySteel
            ObstacleKind.VOXEL_FENCE -> 0xFFC6955A.toInt() to 0xFF89909A.toInt()
            ObstacleKind.TNT_STACK -> 0xFFDF3830.toInt() to 0xFFFFB703.toInt()
            ObstacleKind.MINECART -> 0xFF6B7380.toInt() to 0xFF22E58A.toInt()
            ObstacleKind.OVERHEAD_SIGN -> pal.awningAccent to 0xFFFFD43B.toInt()
            ObstacleKind.LASER_MINE -> 0xFFFF2A3C.toInt() to 0xFFFF9F1C.toInt()
            ObstacleKind.DOUBLE_DECKER_BUS -> (if (obs.colorVariant == 0) 0xFFD62828.toInt() else pal.vehicleBodyB) to 0xFFF4F6FA.toInt()
            ObstacleKind.WRECKING_BALL -> 0xFF242B36.toInt() to 0xFFFF9F1C.toInt()
            ObstacleKind.STEAM_VENT -> 0xFFE0F7FF.toInt() to 0xFFFFB703.toInt()
            ObstacleKind.CONTAINER_STACK -> {
                val c = when (obs.colorVariant and 3) {
                    0 -> 0xFFC83E37.toInt()
                    1 -> 0xFF1D6F8A.toInt()
                    2 -> 0xFFD98A2B.toInt()
                    else -> 0xFF2B4C6F.toInt()
                }
                c to 0xFFFFB703.toInt()
            }
            ObstacleKind.RAIL_CROSSING -> 0xFFE63946.toInt() to 0xFFF8FAFC.toInt()
            ObstacleKind.COLLAPSED_RUBBLE -> pal.buildingWallA to 0xFFD4C5A9.toInt()
            else -> (if (obs.colorVariant == 0) pal.vehicleBodyA else pal.vehicleBodyB) to 0xFFFFD43B.toInt()
        }
    }

    private fun launchObstaclePhysics(obs: Obstacle, impactSpeed: Float, lateralOffset: Float, heavySmash: Boolean) {
        obs.shattered = true
        val (colA, colB) = obstacleColors(obs)

        if (obs.kind == ObstacleKind.STEAM_VENT) {
            queueImpactEvent(ImpactBurstKind.STEAM_BLAST, obs.x, 0.45f, obs.z, 0f, 8.0f, 0f, colA, colB)
            return
        }

        val mass = obstacleMass(obs.kind)
        val invMass = (1.0f / mass).coerceIn(0.18f, 3.6f)
        val invRoot = sqrt(invMass)
        val pushDir = when {
            abs(lateralOffset) > 0.04f -> if (lateralOffset > 0f) -1f else 1f
            else -> if (random.nextBoolean()) 1f else -1f
        }

        obs.isPhysicsActive = true
        obs.physicsLife = 3.2f
        obs.bounceCount = 0

        if (heavySmash) {
            // Turbo or Shield kinetic blast launches even heavy vehicles/containers tumbling off the road!
            obs.vx = pushDir * (3.2f + abs(lateralOffset) * 4.8f) * invRoot.coerceIn(0.65f, 1.9f)
            obs.vy = (5.0f + impactSpeed * 0.14f) * invRoot.coerceIn(0.68f, 1.85f)
            obs.vz = (impactSpeed * 0.72f + 7.5f) * invRoot.coerceIn(0.45f, 1.55f)
        } else {
            // Real 3D inelastic-elastic momentum transfer: J = (1 + e) * v_rel / (1/m1 + 1/m2)
            val j = (1.45f * impactSpeed * 0.36f) / (1.0f + invMass)
            val deltaV = j * invMass
            obs.vx = pushDir * (1.25f + abs(lateralOffset) * 3.8f + deltaV * 0.36f)
            obs.vy = (2.1f + deltaV * 0.56f).coerceIn(1.3f, 9.2f)
            obs.vz = (deltaV * 0.88f).coerceIn(1.4f, 13.5f)
        }

        val spinScale = invRoot.coerceIn(0.45f, 2.2f)
        obs.wx = (175f + random.nextFloat() * 145f) * spinScale
        obs.wy = pushDir * (130f + abs(lateralOffset) * 290f) * spinScale
        obs.wz = -pushDir * (155f + random.nextFloat() * 165f) * spinScale

        queueImpactEvent(
            ImpactBurstKind.OBSTACLE_SMASH,
            obs.x,
            obs.py + obs.height * 0.45f,
            obs.z,
            obs.vx,
            obs.vy,
            obs.vz,
            colA,
            colB
        )
    }

    private fun startCraftCrashPhysics(obs: Obstacle) {
        val offset = player.x - obs.x
        val deflectDir = when {
            abs(offset) > 0.04f -> if (offset > 0f) 1f else -1f
            else -> if (random.nextBoolean()) 1f else -1f
        }
        val speedNorm = (speed / BASE_SPEED).coerceIn(0.85f, 2.0f)

        crashState.active = true
        crashState.elapsed = 0f
        crashState.x = player.x
        crashState.y = player.y + 0.08f
        crashState.z = PerspectiveProjector.PLAYER_Z
        crashState.pitchDeg = player.pitchAngle * 35f
        crashState.yawDeg = 0f
        crashState.rollDeg = -player.bankAngle * 28f
        crashState.bounceCount = 0
        crashState.timeScale = 0.26f // Dramatic hit-stop slow-motion that eases back to 1.0x!
        crashState.groundedSettled = false

        when (obs.kind) {
            ObstacleKind.STEAM_VENT -> {
                crashState.vx = deflectDir * 1.45f
                crashState.vy = 9.8f
                crashState.vz = 3.2f * speedNorm
                crashState.wx = -520f
                crashState.wy = deflectDir * 360f
                crashState.wz = -deflectDir * 440f
            }
            ObstacleKind.LASER_MINE -> {
                crashState.vx = deflectDir * 2.85f
                crashState.vy = 8.4f
                crashState.vz = -1.6f
                crashState.wx = 480f
                crashState.wy = deflectDir * 420f
                crashState.wz = -deflectDir * 510f
            }
            ObstacleKind.WRECKING_BALL -> {
                crashState.vx = deflectDir * 5.2f
                crashState.vy = 5.4f
                crashState.vz = 1.8f
                crashState.wx = -240f
                crashState.wy = deflectDir * 460f
                crashState.wz = -deflectDir * 640f
            }
            ObstacleKind.LOW_BARRICADE, ObstacleKind.TRAFFIC_CONES -> {
                crashState.vx = deflectDir * (1.85f + abs(offset) * 2.4f)
                crashState.vy = 6.2f
                crashState.vz = 6.2f * speedNorm
                crashState.wx = -510f
                crashState.wy = deflectDir * 260f
                crashState.wz = -deflectDir * 340f
            }
            ObstacleKind.OVERHEAD_SIGN, ObstacleKind.RAIL_CROSSING -> {
                crashState.vx = deflectDir * 2.1f
                crashState.vy = 4.6f
                crashState.vz = 2.4f * speedNorm
                crashState.wx = 440f
                crashState.wy = deflectDir * 310f
                crashState.wz = -deflectDir * 290f
            }
            ObstacleKind.DOUBLE_DECKER_BUS, ObstacleKind.CONTAINER_STACK -> {
                crashState.vx = deflectDir * (3.1f + abs(offset) * 2.6f)
                crashState.vy = 5.9f
                crashState.vz = -2.1f
                crashState.wx = 390f
                crashState.wy = deflectDir * 380f
                crashState.wz = -deflectDir * 460f
            }
            else -> {
                crashState.vx = deflectDir * (2.6f + abs(offset) * 3.2f)
                crashState.vy = 6.6f
                crashState.vz = 3.6f * speedNorm
                crashState.wx = -390f
                crashState.wy = deflectDir * 340f
                crashState.wz = -deflectDir * 430f
            }
        }

        val craft = profile.selectedCraft
        queueImpactEvent(
            ImpactBurstKind.CRAFT_CRASH,
            crashState.x,
            crashState.y + 0.24f,
            crashState.z,
            crashState.vx,
            crashState.vy,
            crashState.vz,
            craft.hullColor,
            craft.wingColor
        )
        launchObstaclePhysics(obs, speed, offset, heavySmash = false)
    }

    private fun updateSinglePhysicsObstacle(obs: Obstacle, dt: Float, roadDz: Float): Boolean {
        obs.physicsLife -= dt
        obs.vy -= 19.2f * dt
        val airDrag = 1f - min(1f, dt * 0.45f)
        obs.vx *= airDrag
        obs.vz *= 1f - min(1f, dt * 0.55f)

        obs.x += obs.vx * dt
        obs.py += obs.vy * dt
        obs.z += (obs.vz * dt) - roadDz

        obs.rotX += obs.wx * dt
        obs.rotY += obs.wy * dt
        obs.rotZ += obs.wz * dt

        if (obs.py <= 0f) {
            obs.py = 0f
            if (abs(obs.vy) > 1.3f) {
                obs.vy = -obs.vy * 0.44f
                obs.vx *= 0.76f
                obs.vz *= 0.78f
                obs.wx *= 0.72f
                obs.wy *= 0.75f
                obs.wz *= 0.72f
                obs.bounceCount++
                if (obs.bounceCount <= 3) {
                    if (floodLevel > 0.2f && currentZone != DistrictZone.TUNNEL) {
                        queueImpactEvent(
                            ImpactBurstKind.WATER_SPLASH,
                            obs.x, 0.08f, obs.z,
                            obs.vx * 0.5f, 3.6f, obs.vz * 0.4f,
                            0xFFEAF8FF.toInt(), 0xFF38BDF8.toInt()
                        )
                    } else {
                        queueImpactEvent(
                            ImpactBurstKind.GROUND_BOUNCE,
                            obs.x, 0.08f, obs.z,
                            obs.vx, 2.0f, obs.vz,
                            0xFFFFB703.toInt(), 0xFFFFF5CC.toInt()
                        )
                    }
                }
            } else {
                obs.vy = 0f
                val fric = exp(-dt * 4.5f)
                obs.vx *= fric
                obs.vz *= fric
                obs.wx *= fric
                obs.wy *= fric
                obs.wz *= fric
            }
        }

        if (abs(obs.x) > 1.38f) {
            val s = if (obs.x > 0f) 1f else -1f
            obs.x = s * 1.38f
            obs.vx = -obs.vx * 0.55f
            obs.wy += s * 120f
        }

        return obs.physicsLife > 0f && obs.z > -6.0f && obs.z < 98.0f
    }

    private fun updateCrashPhysics(rawDt: Float) {
        if (!crashState.active) return
        crashState.elapsed += rawDt
        crashState.timeScale = (0.26f + (crashState.elapsed / 0.88f) * 0.74f).coerceIn(0.26f, 1.0f)
        val pdt = rawDt * crashState.timeScale

        // Smoothly decelerate world momentum instead of freezing on crash
        speed *= exp(-pdt * 2.4f)
        val dz = speed * pdt
        roadScroll += dz
        updateCityScenery(pdt, speed)

        // Rigid-body integration for tumbling hover-craft
        crashState.vy -= 19.6f * pdt
        val airDrag = 1f - min(1f, pdt * 0.42f)
        crashState.vx *= airDrag
        crashState.vz *= airDrag

        crashState.x += crashState.vx * pdt
        crashState.y += crashState.vy * pdt
        crashState.z = (crashState.z + crashState.vz * pdt).coerceIn(1.2f, 11.5f)

        crashState.pitchDeg += crashState.wx * pdt
        crashState.yawDeg += crashState.wy * pdt
        crashState.rollDeg += crashState.wz * pdt

        // Asphalt floor collision with restitution, scrape torque & bounce sparks
        if (crashState.y <= 0.04f) {
            crashState.y = 0.04f
            if (abs(crashState.vy) > 1.15f) {
                crashState.vy = -crashState.vy * 0.46f
                crashState.vx *= 0.74f
                crashState.vz *= 0.76f
                crashState.wx = crashState.wx * 0.68f - crashState.vz * 18f
                crashState.wz = crashState.wz * 0.68f - crashState.vx * 22f
                crashState.wy *= 0.76f
                crashState.bounceCount++
                shakeIntensity = maxOf(shakeIntensity, (0.46f / crashState.bounceCount).coerceAtLeast(0.14f))
                if (floodLevel > 0.2f && currentZone != DistrictZone.TUNNEL) {
                    queueImpactEvent(
                        ImpactBurstKind.WATER_SPLASH,
                        crashState.x, 0.08f, crashState.z,
                        crashState.vx * 0.6f, 4.4f, crashState.vz * 0.4f,
                        0xFFEAF8FF.toInt(), 0xFF38BDF8.toInt()
                    )
                } else {
                    queueImpactEvent(
                        ImpactBurstKind.GROUND_BOUNCE,
                        crashState.x, 0.08f, crashState.z,
                        crashState.vx, 2.4f, crashState.vz,
                        0xFFFFB703.toInt(), 0xFFFF595E.toInt()
                    )
                }
                onEvent?.invoke(GameEvent.CRASH_BOUNCE)
            } else {
                crashState.vy = 0f
                crashState.groundedSettled = true
                val fric = exp(-pdt * 4.4f)
                crashState.vx *= fric
                crashState.vz *= fric
                crashState.wx *= fric
                crashState.wy *= fric
                crashState.wz *= fric
                // Settle onto nearest flat or inverted rest orientation
                val restPitch = (crashState.pitchDeg / 180f).roundToInt() * 180f
                val restRoll = (crashState.rollDeg / 180f).roundToInt() * 180f
                crashState.pitchDeg += (restPitch - crashState.pitchDeg) * min(1f, pdt * 6.5f)
                crashState.rollDeg += (restRoll - crashState.rollDeg) * min(1f, pdt * 6.5f)
            }
        }

        // Side curb / building corridor rebound so craft never clips into facades
        if (abs(crashState.x) > 1.16f) {
            val wallSign = if (crashState.x > 0f) 1f else -1f
            crashState.x = wallSign * 1.16f
            crashState.vx = -crashState.vx * 0.56f
            crashState.wy += wallSign * 140f
            crashState.wz -= wallSign * 120f
            queueImpactEvent(
                ImpactBurstKind.GROUND_BOUNCE,
                crashState.x, crashState.y + 0.15f, crashState.z,
                crashState.vx, 1.8f, crashState.vz,
                0xFFFFD43B.toInt(), 0xFFFF6B35.toInt()
            )
            onEvent?.invoke(GameEvent.CRASH_BOUNCE)
        }

        // Continue simulating all physics-active obstacles alongside the tumbling craft!
        val iter = obstacles.iterator()
        while (iter.hasNext()) {
            val obs = iter.next()
            if (obs.isPhysicsActive) {
                if (!updateSinglePhysicsObstacle(obs, pdt, dz)) iter.remove()
            } else {
                obs.z -= dz
                if (obs.z < -4.0f) iter.remove()
            }
        }
    }

    private fun handleObstacleHit(obs: Obstacle) {
        if (player.hasTurbo || player.invulnerableTimer > 0f) {
            launchObstaclePhysics(obs, speed, player.x - obs.x, heavySmash = true)
            score += 40 * effectiveMultiplier()
            shakeIntensity = 0.34f
            onEvent?.invoke(GameEvent.OBSTACLE_SMASH)
            return
        }
        if (player.shieldCount > 0) {
            player.shieldCount--
            player.invulnerableTimer = 1.7f
            launchObstaclePhysics(obs, speed, player.x - obs.x, heavySmash = true)
            shakeIntensity = 0.72f
            screenFlashColor = 0xFF38BDF8.toInt()
            screenFlashAlpha = 0.36f
            showCallout(CalloutKind.SHIELD_SAVED, "")
            onEvent?.invoke(GameEvent.SHIELD_BREAK)
            return
        }

        shakeIntensity = 0.94f
        screenFlashColor = 0xFFE63946.toInt()
        screenFlashAlpha = 0.50f
        startCraftCrashPhysics(obs)

        if (revivesUsedThisRun < 2) {
            phase = GamePhase.REVIVE_OFFER
            reviveCountdown = 5.0f
            onEvent?.invoke(GameEvent.CRASH_OFFER_REVIVE)
        } else {
            finalizeRunStats()
            phase = GamePhase.GAME_OVER
            onEvent?.invoke(GameEvent.GAME_OVER)
        }
    }

    private fun finalizeRunStats() {
        if (runFinalized) return
        runFinalized = true
        val finalScore = score.toInt()
        val finalDist = distanceMeters.toInt()
        var newBest = profile.highScore
        if (finalScore > newBest) {
            newBest = finalScore
            isNewRecord = true
        }
        val updatedRuns = if (finalScore > 0) {
            (profile.topRuns + RunRecord(finalScore, finalDist, citiesVisitedThisRun, profile.selectedCraft))
                .sortedByDescending { it.score }
                .take(5)
        } else profile.topRuns

        profile = profile.copy(
            highScore = newBest,
            bestDistanceMeters = maxOf(profile.bestDistanceMeters, finalDist),
            walletCoins = profile.walletCoins + runCoins,
            totalPuzzlesSolved = profile.totalPuzzlesSolved + puzzlesSolved,
            totalRunsCompleted = profile.totalRunsCompleted + 1,
            totalSkyRingsPassed = profile.totalSkyRingsPassed + runSkyRingsPassed,
            totalCloseCalls = profile.totalCloseCalls + runCloseCalls,
            totalBossesEscaped = profile.totalBossesEscaped + runBossesEscaped,
            unlockedCitiesCount = maxOf(profile.unlockedCitiesCount, citiesVisitedThisRun.coerceAtMost(Cities.ALL.size)),
            topRuns = updatedRuns
        )
        onProfileChanged?.invoke(profile)

        // Save 3D Ghost Replay when beating previous ghost or completing first solid run (>= 80m)
        val prevGhost = savedGhostReplay
        if (ghostRecording.size >= 4 && finalDist >= 80 &&
            (prevGhost == null || finalScore >= prevGhost.bestScore || finalDist > prevGhost.bestDistanceMeters)
        ) {
            ghostRecording.add(
                GhostSample(
                    timeSec = runElapsedSec,
                    distanceMeters = distanceMeters,
                    x = player.x,
                    y = player.y,
                    bank = player.bankAngle,
                    sliding = player.isSliding
                )
            )
            val newGhost = GhostReplay(
                bestScore = finalScore,
                bestDistanceMeters = finalDist,
                craft = profile.selectedCraft,
                samples = ghostRecording.toList()
            )
            savedGhostReplay = newGhost
            onGhostReplaySaved?.invoke(newGhost)
        }
    }

    private fun updateGhostRecordingAndPlayback(dt: Float) {
        ghostSampleAccum += dt
        if (ghostSampleAccum >= 0.22f && ghostRecording.size < 650) {
            ghostSampleAccum = 0f
            ghostRecording.add(
                GhostSample(
                    timeSec = runElapsedSec,
                    distanceMeters = distanceMeters,
                    x = player.x,
                    y = player.y,
                    bank = player.bankAngle,
                    sliding = player.isSliding
                )
            )
        }

        val replay = savedGhostReplay
        if (!settings.ghostEnabled || replay == null || replay.samples.size < 2) {
            ghostVisible = false
            ghostDeltaMeters = 0
            return
        }

        val samples = replay.samples
        val last = samples.last()
        if (runElapsedSec >= last.timeSec) {
            // Player outlasted the ghost!
            ghostDeltaMeters = (distanceMeters - last.distanceMeters).roundToInt()
            ghostVisible = false
            return
        }

        // Binary search for current time bracket
        var lo = 0
        var hi = samples.size - 1
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (samples[mid].timeSec <= runElapsedSec) lo = mid else hi = mid
        }
        val a = samples[lo]
        val b = samples[hi]
        val span = (b.timeSec - a.timeSec).coerceAtLeast(0.001f)
        val t = ((runElapsedSec - a.timeSec) / span).coerceIn(0f, 1f)

        val gDist = a.distanceMeters + (b.distanceMeters - a.distanceMeters) * t
        ghostX = a.x + (b.x - a.x) * t
        ghostY = a.y + (b.y - a.y) * t
        ghostBank = a.bank + (b.bank - a.bank) * t
        ghostSliding = if (t < 0.5f) a.sliding else b.sliding
        ghostCraft = replay.craft
        ghostDeltaMeters = (distanceMeters - gDist).roundToInt()

        // Convert distance delta into 3D track Z coordinate relative to PLAYER_Z!
        val relZ = PerspectiveProjector.PLAYER_Z + (gDist - distanceMeters) * 1.45f
        ghostZ = relZ
        ghostVisible = relZ in -1.2f..46.0f
    }

    private fun updateCoins(dt: Float, dz: Float) {
        val playerZ = PerspectiveProjector.PLAYER_Z
        val coinMult = if (activeRandomEvent?.type == RandomEventType.CITY_BLACKOUT) 2 else 1
        val iter = coins.iterator()
        while (iter.hasNext()) {
            val c = iter.next()
            c.z -= dz
            if (player.hasMagnet && c.z in 1.2f..18.5f) {
                val dx = player.x - c.x
                val dy = (player.y + 0.30f) - c.y
                val dzToP = playerZ - c.z
                val dist = hypot(dx, dy) + abs(dzToP) * 0.25f
                val pull = min(1f, dt * (11.5f + 16f / (dist + 1f)))
                c.x += dx * pull
                c.y += dy * pull
                c.z += dzToP * pull * 0.65f
            }
            if (c.z < -1.5f || c.collected) {
                iter.remove()
                continue
            }
            if (abs(c.z - playerZ) < 0.80f && abs(player.x - c.x) < 0.38f && abs((player.y + 0.28f) - c.y) < 0.58f) {
                c.collected = true
                val earned = c.value * coinMult
                runCoins += earned
                score += 12 * earned * effectiveMultiplier()
                advanceMission(MissionKind.COLLECT_COINS, earned)
                onEvent?.invoke(GameEvent.COIN_COLLECTED)
                iter.remove()
            }
        }
    }

    private fun updatePowerUps(dz: Float) {
        val playerZ = PerspectiveProjector.PLAYER_Z
        val iter = powerUps.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.z -= dz
            if (p.z < -1.5f || p.collected) {
                iter.remove()
                continue
            }
            if (abs(p.z - playerZ) < 0.85f && abs(player.x - p.x) < 0.42f && abs((player.y + 0.30f) - p.y) < 0.65f) {
                p.collected = true
                activatePowerUp(p.type)
                onEvent?.invoke(GameEvent.POWERUP_COLLECTED)
                iter.remove()
            }
        }
    }

    private fun activatePowerUp(type: PowerUpType) {
        when (type) {
            PowerUpType.MAGNET -> {
                val dur = UpgradeId.MAGNET.durationSeconds(profile.upgrades[UpgradeId.MAGNET] ?: 1)
                player.magnetMax = dur; player.magnetTimer = dur
            }
            PowerUpType.SPRING_BOOTS -> {
                val dur = UpgradeId.SPRING_BOOTS.durationSeconds(profile.upgrades[UpgradeId.SPRING_BOOTS] ?: 1)
                player.bootsMax = dur; player.bootsTimer = dur
            }
            PowerUpType.SCORE_2X -> {
                val dur = UpgradeId.SCORE_2X.durationSeconds(profile.upgrades[UpgradeId.SCORE_2X] ?: 1)
                player.score2xMax = dur; player.score2xTimer = dur
            }
            PowerUpType.SHIELD -> {
                player.shieldCount = (player.shieldCount + 1).coerceAtMost(2)
            }
            PowerUpType.TURBO -> {
                player.turboMax = 4.4f; player.turboTimer = 4.4f; player.invulnerableTimer = 4.7f; shakeIntensity = 0.4f
            }
            PowerUpType.FUEL_CELL -> {
                profile = profile.copy(fuelCells = profile.fuelCells + 1)
                onProfileChanged?.invoke(profile)
                screenFlashColor = 0xFF22C55E.toInt()
                screenFlashAlpha = 0.22f
            }
        }
        showCallout(CalloutKind.POWERUP_PICKED, type.name)
    }

    private fun updateTransitGate(dz: Float) {
        val gate = activeTransitGate ?: return
        gate.z -= dz
        val playerZ = PerspectiveProjector.PLAYER_Z
        if (!gate.resolved && gate.z <= playerZ + 0.35f) {
            gate.resolved = true
            val chosen = gate.lanes.minByOrNull { abs(it.laneX - player.x) }
            val correct = chosen?.isCorrect == true
            gate.passedCorrect = correct
            if (correct) {
                puzzlesSolved++
                advanceMission(MissionKind.SOLVE_GATES, 1)
                val bonus = 160 * effectiveMultiplier()
                score += bonus
                runCoins += 15
                advanceMission(MissionKind.COLLECT_COINS, 15)
                screenFlashColor = 0xFFFFD166.toInt()
                screenFlashAlpha = 0.28f
                showCallout(CalloutKind.GATE_CLEARED, "+$bonus")
                onEvent?.invoke(GameEvent.PUZZLE_SUCCESS)
            } else {
                shakeIntensity = 0.5f
                screenFlashColor = 0xFFE63946.toInt()
                screenFlashAlpha = 0.32f
                speed = (speed * 0.84f).coerceAtLeast(BASE_SPEED)
                showCallout(CalloutKind.GATE_MISSED, "")
                onEvent?.invoke(GameEvent.PUZZLE_FAIL)
            }
        }
        if (gate.z < -3.0f) {
            activeTransitGate = null
            projectedGateSigns = emptyList()
        }
    }

    private fun updateBorderGate(dt: Float, dz: Float) {
        val gate = activeBorderGate ?: return
        gate.z -= dz
        if (gate.opened) {
            gate.openProgress = (gate.openProgress + dt * 2.5f).coerceAtMost(1f)
            if (gate.z < -4.0f) activeBorderGate = null
            return
        }
        if (!gate.triggered && gate.z <= PerspectiveProjector.PLAYER_Z + 5.2f) {
            gate.triggered = true
            val diff = (citiesVisitedThisRun - 1).coerceIn(0, 4)
            activeBorderPuzzle = puzzleGenerator.createBorderPuzzle(gate.nextCity, diff)
            phase = GamePhase.BORDER_PUZZLE
            onEvent?.invoke(GameEvent.PUZZLE_OPEN)
        }
    }

    private fun updateDimensionPortal(dz: Float) {
        val portal = activeDimensionPortal ?: return
        portal.z -= dz
        if (!portal.triggered && portal.z <= PerspectiveProjector.PLAYER_Z + 0.65f) {
            portal.triggered = true
            enterUniverse(portal.targetUniverse)
        }
        if (portal.z < -4.5f) {
            activeDimensionPortal = null
        }
    }

    internal fun enterUniverse(target: UniverseId) {
        currentUniverse = target
        portalWarpTimer = 1.0f
        player.invulnerableTimer = maxOf(player.invulnerableTimer, 1.6f)
        obstacles.removeAll { it.z < 28f }
        patternCooldown = 14f

        val bonus = 200 * effectiveMultiplier()
        score += bonus
        runCoins += 10
        advanceMission(MissionKind.COLLECT_COINS, 10)

        shakeIntensity = maxOf(shakeIntensity, 0.55f)
        screenFlashColor = if (target == UniverseId.BLOCK_WORLD) 0xFFA855F7.toInt() else 0xFF38BDF8.toInt()
        screenFlashAlpha = 0.52f

        queueImpactEvent(
            ImpactBurstKind.PORTAL_WARP,
            player.x,
            player.y + 0.55f,
            PerspectiveProjector.PLAYER_Z,
            0f,
            3.6f,
            4.5f,
            0xFFA855F7.toInt(),
            0xFF38BDF8.toInt()
        )
        showCallout(CalloutKind.UNIVERSE_SHIFT, target.name)
        onEvent?.invoke(GameEvent.UNIVERSE_SHIFT)

        currentZone = DistrictZone.DOWNTOWN
        spawningZone = DistrictZone.DOWNTOWN
        zoneTransitionZ = 200f
        nextZoneDist = distanceMeters + 78f + random.nextFloat() * 30f
        seedCityScenery()

        nextPortalDist = distanceMeters + 225f + random.nextFloat() * 65f
        if (target == UniverseId.EARTH && nextBorderGateDist < distanceMeters + 120f) {
            nextBorderGateDist = distanceMeters + 150f + random.nextFloat() * 45f
        }
    }

    private fun advanceMission(kind: MissionKind, delta: Int) {
        if (delta <= 0) return
        var changed = false
        var justCompletedOne = false
        val updated = profile.missions.map { m ->
            if (m.kind == kind && !m.completed) {
                changed = true
                val nextProg = (m.progress + delta).coerceAtMost(m.target)
                if (nextProg >= m.target) justCompletedOne = true
                m.copy(progress = nextProg)
            } else m
        }
        if (!changed) return

        if (updated.all { it.completed }) {
            val nextSet = profile.missionSetLevel + 1
            profile = profile.copy(
                missionSetLevel = nextSet,
                walletCoins = profile.walletCoins + MissionFactory.SET_REWARD_COINS,
                fuelCells = profile.fuelCells + 1,
                missions = MissionFactory.createSet(nextSet)
            )
            showCallout(CalloutKind.MISSION_COMPLETE, "+${MissionFactory.SET_REWARD_COINS}")
            onEvent?.invoke(GameEvent.MISSION_SET_COMPLETE)
            lastMissionSaveTime = worldTime
            onProfileChanged?.invoke(profile)
        } else {
            profile = profile.copy(missions = updated)
            if (justCompletedOne || (worldTime - lastMissionSaveTime) >= 3.5f) {
                lastMissionSaveTime = worldTime
                onProfileChanged?.invoke(profile)
            }
        }
    }

    private fun pickDowntownArchetype(city: CityId, slotIndex: Int): Int {
        // City-flavored architectural mix while preventing boring repeating boxes!
        val pool = when (city) {
            CityId.ISTANBUL -> intArrayOf(0, 2, 3, 2, 5, 0, 3, 6)
            CityId.TOKYO -> intArrayOf(1, 4, 6, 4, 0, 1, 5, 6)
            CityId.PARIS -> intArrayOf(3, 2, 0, 3, 5, 2, 3, 0)
            CityId.NEW_YORK -> intArrayOf(1, 0, 4, 6, 1, 5, 4, 0)
            CityId.CAIRO -> intArrayOf(2, 0, 5, 2, 3, 0, 2, 5)
            CityId.LONDON -> intArrayOf(3, 2, 4, 3, 0, 6, 5, 3)
            CityId.DUBAI -> intArrayOf(4, 1, 6, 4, 1, 5, 4, 6)
        }
        val offset = random.nextInt(3)
        return pool[(slotIndex + offset) % pool.size]
    }

    private fun configureScenerySlot(b: StreetBuilding, side: Float, zone: DistrictZone, slotIdx: Int) {
        b.zone = zone
        b.collapseAngle = 0f
        b.collapsePitch = 0f
        b.collapseSink = 0f
        b.collapseVel = 0f
        b.collapseDir = 0f
        b.collapseTriggered = false
        b.impactEmitted = false
        b.collapsePhase = 0
        b.collapseMode = 0
        b.collapseTimer = 0f
        b.collapseBounce = 0f
        b.collapseShakeX = 0f
        b.linkedObstacleId = 0L
        when (zone) {
            DistrictZone.DOWNTOWN -> {
                val arch = pickDowntownArchetype(currentCityId, slotIdx)
                val isHighRise = currentCityId == CityId.TOKYO || currentCityId == CityId.NEW_YORK || currentCityId == CityId.DUBAI
                val width = 1.25f + random.nextFloat() * 0.80f
                val baseH = if (isHighRise) (3.2f + random.nextFloat() * 5.0f) else (2.4f + random.nextFloat() * 3.6f)
                val height = when (arch) {
                    1, 4, 6 -> baseH * 1.18f
                    5 -> (baseH * 0.55f).coerceAtLeast(1.9f)
                    2 -> (baseH * 0.82f).coerceIn(2.6f, 5.2f)
                    else -> baseH
                }
                b.width = width
                b.height = height
                b.depth = 4.0f + random.nextFloat() * 1.1f
                b.x = side * (1.58f + width * 0.5f)
                b.wallVariant = random.nextInt(2)
                b.hasAwning = random.nextFloat() < 0.65f
                b.hasSignboard = random.nextFloat() < 0.5f
                b.archetype = arch
            }
            DistrictZone.BRIDGE -> {
                b.archetype = slotIdx % 4
                b.width = 1.4f
                b.height = 7.5f
                b.depth = 5.55f
                b.x = side * 1.45f
                b.wallVariant = slotIdx % 2
                b.hasAwning = false
                b.hasSignboard = false
            }
            DistrictZone.TUNNEL -> {
                b.archetype = slotIdx % 3
                b.width = 1.0f
                b.height = 4.5f
                b.depth = 5.65f
                b.x = side * 1.55f
                b.wallVariant = slotIdx % 2
                b.hasAwning = false
                b.hasSignboard = false
            }
            DistrictZone.HARBOR -> {
                val width = 1.35f + random.nextFloat() * 0.75f
                b.archetype = slotIdx % 4
                b.width = width
                b.height = 1.8f + random.nextFloat() * 2.8f
                b.depth = 4.2f + random.nextFloat() * 0.8f
                b.x = side * (1.52f + width * 0.5f)
                b.wallVariant = random.nextInt(4)
                b.hasAwning = false
                b.hasSignboard = false
            }
            DistrictZone.PARK -> {
                b.archetype = slotIdx % 4
                b.width = 1.5f
                b.height = 2.6f + random.nextFloat() * 1.8f
                b.depth = 4.5f
                b.x = side * 2.15f
                b.wallVariant = slotIdx % 2
                b.hasAwning = false
                b.hasSignboard = false
            }
            DistrictZone.BAZAAR -> {
                val width = 1.30f + random.nextFloat() * 0.45f
                b.archetype = slotIdx % 4
                b.width = width
                b.height = 2.1f + random.nextFloat() * 1.3f
                b.depth = 4.3f + random.nextFloat() * 0.6f
                b.x = side * (1.42f + width * 0.5f)
                b.wallVariant = random.nextInt(3)
                b.hasAwning = true
                b.hasSignboard = true
            }
        }
    }

    private fun pickPropKind(zone: DistrictZone, idx: Int): Int = when (zone) {
        DistrictZone.DOWNTOWN -> if (idx % 2 == 0) 1 else 0
        DistrictZone.BRIDGE -> 5
        DistrictZone.TUNNEL -> 6
        DistrictZone.HARBOR -> 3
        DistrictZone.PARK -> if (idx % 2 == 0) 1 else 2
        DistrictZone.BAZAAR -> 4
    }

    private fun seedCityScenery() {
        buildings.clear()
        streetProps.clear()
        val countPerSide = 18
        val stepZ = 5.4f
        var slotCounter = 0
        for (i in 0 until countPerSide) {
            val z = 3.0f + i * stepZ
            for (side in listOf(-1f, 1f)) {
                val b = StreetBuilding(
                    x = side * 2.2f,
                    z = z + (if (side > 0) 2.4f else 0f),
                    width = 1.5f,
                    height = 3.5f,
                    depth = 4.5f,
                    wallVariant = 0,
                    hasAwning = true
                )
                configureScenerySlot(b, side, currentZone, slotCounter++)
                buildings.add(b)
            }
            if (i % 2 == 0) {
                val kindL = pickPropKind(currentZone, i / 2)
                val kindR = pickPropKind(currentZone, i / 2 + 1)
                streetProps.add(StreetProp(x = -1.20f, z = z, isTree = kindL == 1 || kindL == 2, propKind = kindL))
                streetProps.add(StreetProp(x = 1.20f, z = z + 2.7f, isTree = kindR == 1 || kindR == 2, propKind = kindR))
            }
        }
        leftBuildingWrapCounter = countPerSide
        rightBuildingWrapCounter = countPerSide
        propWrapCounter = countPerSide
    }

    private fun updateCityScenery(dt: Float, forwardSpeed: Float) {
        val dz = forwardSpeed * dt
        val loopLen = 18 * 5.4f
        for (b in buildings) {
            b.z -= dz
            if (b.collapseTriggered) {
                b.collapseTimer += dt
                when (b.collapsePhase) {
                    1 -> {
                        // Phase 1: Seismic shudder & base fracture crack (0.36s warning!)
                        b.collapseShakeX = sin(worldTime * 48f + b.z) * 0.085f
                        b.collapseAngle = b.collapseDir * (b.collapseTimer / 0.36f) * 9.5f + sin(worldTime * 38f) * 2.2f
                        if (b.collapseTimer >= 0.36f) {
                            b.collapsePhase = 2
                            b.collapseTimer = 0f
                            b.collapseShakeX = 0f
                            if (b.collapseMode == 0) {
                                obstacles.firstOrNull { it.id == b.linkedObstacleId }?.let { linked ->
                                    linked.activeState = 1f
                                }
                            }
                        }
                    }
                    2 -> {
                        when (b.collapseMode) {
                            0 -> {
                                // Inward snap: lower stump remains cleanly beside the sidewalk (~32% height)
                                b.collapseAngle = b.collapseDir * 14f
                                val targetSink = b.height * 0.68f
                                b.collapseSink += (targetSink - b.collapseSink) * min(1f, dt * 8.5f)
                            }
                            1 -> {
                                // Outward gravity inverted-pendulum topple away from the avenue
                                val angRad = abs(b.collapseAngle) * (PI.toFloat() / 180f)
                                b.collapseVel = (b.collapseVel + (105f + 260f * sin(angRad)) * dt).coerceAtMost(210f)
                                b.collapseAngle = (b.collapseAngle + b.collapseDir * b.collapseVel * dt).coerceIn(-86f, 86f)
                                if (abs(b.collapseAngle) >= 84f) {
                                    b.collapsePhase = 3
                                    b.collapseBounce = 4.2f
                                    if (!b.impactEmitted) {
                                        b.impactEmitted = true
                                        shakeIntensity = maxOf(shakeIntensity, 0.54f)
                                        queueImpactEvent(
                                            ImpactBurstKind.BUILDING_COLLAPSE,
                                            b.x - b.collapseDir * 1.4f,
                                            0.55f,
                                            b.z,
                                            -b.collapseDir * 3.4f,
                                            5.0f,
                                            1.1f,
                                            currentPalette.buildingWallA,
                                            0xFFD4C5A9.toInt()
                                        )
                                        onEvent?.invoke(GameEvent.BUILDING_COLLAPSE)
                                    }
                                }
                            }
                            else -> {
                                // Vertical pancake implosion
                                b.collapseShakeX = sin(worldTime * 40f) * 0.06f
                                b.collapseVel = (b.collapseVel + 14.5f * dt).coerceAtMost(16f)
                                b.collapseSink = (b.collapseSink + b.collapseVel * dt).coerceAtMost(b.height * 0.84f)
                                b.collapseAngle = sin(worldTime * 16f) * 7f
                                if (b.collapseSink >= b.height * 0.35f && !b.impactEmitted) {
                                    b.impactEmitted = true
                                    shakeIntensity = maxOf(shakeIntensity, 0.52f)
                                    queueImpactEvent(
                                        ImpactBurstKind.BUILDING_COLLAPSE,
                                        b.x,
                                        0.55f,
                                        b.z,
                                        0f,
                                        4.6f,
                                        1.0f,
                                        currentPalette.buildingWallA,
                                        0xFFD4C5A9.toInt()
                                    )
                                    onEvent?.invoke(GameEvent.BUILDING_COLLAPSE)
                                }
                            }
                        }
                    }
                    3 -> {
                        // Post-slam damped rebound settle
                        b.collapseBounce *= exp(-dt * 7.5f)
                        if (b.collapseMode == 1) {
                            b.collapseAngle = b.collapseDir * (86f - abs(sin(worldTime * 20f)) * b.collapseBounce)
                        }
                    }
                }
            }
            if (b.z < -4.0f) {
                b.z += loopLen
                val side = if (b.x < 0f) -1f else 1f
                val idx = if (side < 0f) leftBuildingWrapCounter++ else rightBuildingWrapCounter++
                configureScenerySlot(b, side, spawningZone, idx)
            }
        }
        for (prop in streetProps) {
            prop.z -= dz
            if (prop.z < -2.0f) {
                prop.z += loopLen
                val kind = pickPropKind(spawningZone, propWrapCounter++)
                prop.propKind = kind
                prop.isTree = (kind == 1 || kind == 2)
            }
        }
    }

    private fun showCallout(kind: CalloutKind, value: String) {
        activeCallout = WorldCallout(kind = kind, valueText = value)
    }

    fun effectiveMultiplier(): Int {
        val base = profile.baseMultiplier
        return if (player.hasScore2x) base * 2 else base
    }

    fun buildHudSnapshot(): HudSnapshot {
        val activePows = buildList {
            if (player.hasTurbo) add(ActivePowerUpStatus(PowerUpType.TURBO, player.turboTimer, player.turboMax))
            if (player.hasMagnet) add(ActivePowerUpStatus(PowerUpType.MAGNET, player.magnetTimer, player.magnetMax))
            if (player.hasBoots) add(ActivePowerUpStatus(PowerUpType.SPRING_BOOTS, player.bootsTimer, player.bootsMax))
            if (player.hasScore2x) add(ActivePowerUpStatus(PowerUpType.SCORE_2X, player.score2xTimer, player.score2xMax))
        }
        val legProg = ((distanceMeters - legStartDistance) / currentLegLength.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val transitVisible = activeTransitGate?.takeIf { !it.resolved && it.z > PerspectiveProjector.PLAYER_Z }

        return HudSnapshot(
            phase = phase,
            score = score.toInt(),
            highScore = profile.highScore,
            runCoins = runCoins,
            walletCoins = profile.walletCoins,
            fuelCells = profile.fuelCells,
            distanceMeters = distanceMeters.toInt(),
            bestDistanceMeters = profile.bestDistanceMeters,
            effectiveMultiplier = effectiveMultiplier(),
            missionSetLevel = profile.missionSetLevel,
            shieldCount = player.shieldCount,
            puzzlesSolved = puzzlesSolved,
            currentUniverse = currentUniverse,
            currentCity = currentCityId,
            nextCity = upcomingCityId,
            currentZone = currentZone,
            cityLegProgress = legProg,
            citiesVisitedThisRun = citiesVisitedThisRun,
            activePowerUps = activePows,
            activeRandomEvent = activeRandomEvent,
            activeTransitGate = transitVisible,
            projectedGateSigns = if (transitVisible != null) projectedGateSigns else emptyList(),
            activeBorderPuzzle = activeBorderPuzzle,
            reviveCostFuel = currentReviveFuelCost,
            reviveCountdownSec = reviveCountdown,
            canAffordRevive = profile.fuelCells >= currentReviveFuelCost,
            showSteerHint = phase == GamePhase.PLAYING && !hasSteered && distanceMeters < 45f,
            showJumpHint = phase == GamePhase.PLAYING && showJumpHintFlag && !hasJumped,
            showSlideHint = phase == GamePhase.PLAYING && showSlideHintFlag && !hasSlid,
            calloutKind = activeCallout?.kind,
            calloutValue = activeCallout?.valueText.orEmpty(),
            isNewRecord = isNewRecord,
            crashUiReady = !crashState.active || crashState.elapsed >= 0.90f,
            speedKmh = (speed * 3.1f).toInt(),
            fps = liveFps,
            ghostActive = settings.ghostEnabled && savedGhostReplay != null && phase == GamePhase.PLAYING,
            ghostDeltaMeters = ghostDeltaMeters,
            dailyChallengeActive = activeDailyChallenge != null,
            dailyChallengeTargetMeters = activeDailyChallenge?.targetDistanceMeters ?: 0,
            dailyChallengeCompleted = dailyChallengeCompletedThisRun,
            dailyChallengeReward = activeDailyChallenge?.rewardCoins ?: 0
        )
    }
}

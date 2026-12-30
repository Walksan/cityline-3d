package com.cityline.game.engine

import com.cityline.game.model.ActivePowerUpStatus
import com.cityline.game.model.ActiveRandomEvent
import com.cityline.game.model.BorderGate
import com.cityline.game.model.CalloutKind
import com.cityline.game.model.Cities
import com.cityline.game.model.CityId
import com.cityline.game.model.CityPalette
import com.cityline.game.model.Coin
import com.cityline.game.model.GameEvent
import com.cityline.game.model.GamePhase
import com.cityline.game.model.GameSettings
import com.cityline.game.model.HoverCraftModel
import com.cityline.game.model.HudSnapshot
import com.cityline.game.model.MissionFactory
import com.cityline.game.model.MissionKind
import com.cityline.game.model.Obstacle
import com.cityline.game.model.ObstacleKind
import com.cityline.game.model.Particle
import com.cityline.game.model.ParticleShape
import com.cityline.game.model.PlayerProfile
import com.cityline.game.model.PlayerState
import com.cityline.game.model.PowerUpPickup
import com.cityline.game.model.PowerUpType
import com.cityline.game.model.ProjectedGateSign
import com.cityline.game.model.RandomEventType
import com.cityline.game.model.StreetBuilding
import com.cityline.game.model.StreetProp
import com.cityline.game.model.TrailPoint
import com.cityline.game.model.TreasureDrone
import com.cityline.game.model.UpgradeId
import com.cityline.game.model.WorldCallout
import com.cityline.game.puzzle.ActiveBorderPuzzle
import com.cityline.game.puzzle.ActiveTransitGate
import com.cityline.game.puzzle.BorderTapOutcome
import com.cityline.game.puzzle.PuzzleGenerator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin 3D-space Hover-Craft City Runner Engine.
 * Features non-looping randomized city tours, 6 dynamic random street events,
 * hover-craft banking/pitch physics, jump + aero-skim + fast-drop,
 * upgrades, hangar crafts, missions, and urban transit puzzles.
 */
class GameEngine(
    private val random: Random = Random.Default,
    private val puzzleGenerator: PuzzleGenerator = PuzzleGenerator(random)
) {
    companion object {
        const val PLAYER_MAX_X = 0.84f
        const val PLAYER_HALF_WIDTH = 0.16f
        const val CRAFT_NORMAL_HEIGHT = 0.54f
        const val CRAFT_SKIM_HEIGHT = 0.24f

        const val JUMP_VELOCITY = 5.85f
        const val BOOTS_JUMP_VELOCITY = 7.55f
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
    val coins = mutableListOf<Coin>()
    val powerUps = mutableListOf<PowerUpPickup>()
    val particles = mutableListOf<Particle>()
    val trail = ArrayDeque<TrailPoint>(18)
    val buildings = mutableListOf<StreetBuilding>()
    val streetProps = mutableListOf<StreetProp>()
    val treasureDrone = TreasureDrone()

    var activeTransitGate: ActiveTransitGate? = null
        private set
    var activeBorderGate: BorderGate? = null
        private set
    var activeBorderPuzzle: ActiveBorderPuzzle? = null
        private set
    var activeRandomEvent: ActiveRandomEvent? = null
        private set
    var activeCallout: WorldCallout? = null
        private set

    // Screen-projected 3D gate sign positions updated by City3DRenderer each frame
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
    var citiesVisitedThisRun: Int = 1
        private set
    var isNewRecord: Boolean = false
        private set

    // Smooth atmospheric modifiers driven by Random Events
    var rainIntensity: Float = 0f
        private set
    var blackoutIntensity: Float = 0f
        private set
    var tailwindIntensity: Float = 0f
        private set

    // Non-looping shuffled city route!
    private var currentCityIdx = 0
    private var nextCityIdx = 0
    private var queuedNextCityIdx = 1
    private var cityBlend = 1f
    private var legStartDistance = 0f
    private var currentLegLength = 300f
    private val cityBag = ArrayDeque<Int>()

    val currentPalette: CityPalette
        get() = Cities.lerp(
            Cities.byIndex(currentCityIdx),
            Cities.byIndex(nextCityIdx),
            cityBlend
        )
    val currentCityId: CityId
        get() = Cities.byIndex(nextCityIdx).id
    val upcomingCityId: CityId
        get() = Cities.byIndex(queuedNextCityIdx).id

    // Revive state
    private var revivesUsedThisRun = 0
    private var reviveCountdown = 5.0f
    private val currentReviveCost: Int
        get() = if (revivesUsedThisRun == 0) 40 else 80

    // Juice
    var shakeIntensity: Float = 0f
        private set
    var screenFlashAlpha: Float = 0f
        private set
    var screenFlashColor: Int = 0xFFFFFFFF.toInt()
        private set

    // Tutorial hints
    private var hasSteered = false
    private var hasJumped = false
    private var hasSlid = false
    private var showJumpHintFlag = false
    private var showSlideHintFlag = false
    private var jumpBufferTimer = 0f
    private var slideQueuedOnLand = false

    private var missionDistanceCarry = 0f

    // Spawners
    private var nextEntityId = 1L
    private var spawnAccumulator = 0f
    private var patternCooldown = 0f
    private var nextTransitGateDist = 140f
    private var nextBorderGateDist = 300f
    private var nextRandomEventDist = 95f
    private var lastRandomEventType: RandomEventType? = null
    private var powerUpCooldownM = 90f
    private var trailSampleTimer = 0f
    private var thrusterEmitTimer = 0f
    private var roadworkToggle = false

    var onEvent: ((GameEvent) -> Unit)? = null
    var onProfileChanged: ((PlayerProfile) -> Unit)? = null

    init {
        seedCityScenery()
        refillCityBag(excludeIdx = 0)
        queuedNextCityIdx = drawNextCityIndex(current = 0)
    }

    fun loadProfile(loaded: PlayerProfile) {
        profile = loaded
    }

    fun applySettings(newSettings: GameSettings) {
        settings = newSettings
    }

    fun canClaimDailyGift(currentEpochDay: Long): Boolean {
        return currentEpochDay > profile.lastDailyGiftDay
    }

    fun claimDailyGift(currentEpochDay: Long): Boolean {
        if (!canClaimDailyGift(currentEpochDay)) return false
        profile = profile.copy(
            walletCoins = profile.walletCoins + MissionFactory.DAILY_GIFT_COINS,
            lastDailyGiftDay = currentEpochDay
        )
        onProfileChanged?.invoke(profile)
        return true
    }

    fun purchaseUpgrade(id: UpgradeId): Boolean {
        val currentLvl = profile.upgrades[id] ?: 1
        if (currentLvl >= id.maxLevel) return false
        val cost = id.costForNextLevel(currentLvl)
        if (profile.walletCoins < cost) return false
        val updatedUpgrades = profile.upgrades.toMutableMap().apply { put(id, currentLvl + 1) }
        profile = profile.copy(
            walletCoins = profile.walletCoins - cost,
            upgrades = updatedUpgrades
        )
        onProfileChanged?.invoke(profile)
        return true
    }

    fun selectOrPurchaseCraft(craft: HoverCraftModel): Boolean {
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

    fun startNewRun(startCity: CityId? = null) {
        phase = GamePhase.PLAYING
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

        obstacles.clear()
        coins.clear()
        powerUps.clear()
        particles.clear()
        trail.clear()
        treasureDrone.active = false

        activeTransitGate = null
        activeBorderGate = null
        activeBorderPuzzle = null
        activeRandomEvent = null
        activeCallout = null
        projectedGateSigns = emptyList()

        rainIntensity = 0f
        blackoutIntensity = 0f
        tailwindIntensity = 0f

        speed = BASE_SPEED
        distanceMeters = 0f
        missionDistanceCarry = 0f
        score = 0f
        runCoins = 0
        puzzlesSolved = 0
        citiesVisitedThisRun = 1
        revivesUsedThisRun = 0
        isNewRecord = false

        // Non-looping dynamic city route! Start at chosen city (or Istanbul on first run, randomized thereafter)
        val startIdx = startCity?.ordinal ?: random.nextInt(Cities.ALL.size)
        currentCityIdx = startIdx
        nextCityIdx = startIdx
        cityBlend = 1f
        refillCityBag(excludeIdx = startIdx)
        queuedNextCityIdx = drawNextCityIndex(current = startIdx)

        legStartDistance = 0f
        currentLegLength = 285f + random.nextFloat() * 55f
        nextTransitGateDist = 125f + random.nextFloat() * 35f
        nextBorderGateDist = currentLegLength
        nextRandomEventDist = 75f + random.nextFloat() * 40f
        powerUpCooldownM = 75f

        shakeIntensity = 0f
        screenFlashAlpha = 0f
        jumpBufferTimer = 0f
        slideQueuedOnLand = false
        spawnAccumulator = 0f
        patternCooldown = 10f

        spawnCoinArc(startZ = 18f, count = 7, startX = 0f, endX = 0.45f, height = 0.32f)
    }

    fun returnToTitle() {
        if (phase == GamePhase.REVIVE_OFFER) finalizeRunStats()
        phase = GamePhase.TITLE
        obstacles.clear()
        coins.clear()
        powerUps.clear()
        treasureDrone.active = false
        activeTransitGate = null
        activeBorderGate = null
        activeBorderPuzzle = null
        activeRandomEvent = null
        activeCallout = null
        projectedGateSigns = emptyList()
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
            onEvent?.invoke(GameEvent.SLIDE)
            spawnDustBurst(player.x, 0.05f, PerspectiveProjector.PLAYER_Z, 5)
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
        advanceMission(MissionKind.JUMP_COUNT, 1)
        if (player.hasBoots) score += 20 * effectiveMultiplier()
        onEvent?.invoke(GameEvent.JUMP)
        spawnThrusterBurst(player.x, 0.12f, PerspectiveProjector.PLAYER_Z, 8)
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
        val cost = currentReviveCost
        val totalAvailable = profile.walletCoins + runCoins
        if (totalAvailable < cost) return false

        if (runCoins >= cost) {
            runCoins -= cost
        } else {
            val fromWallet = cost - runCoins
            runCoins = 0
            profile = profile.copy(walletCoins = (profile.walletCoins - fromWallet).coerceAtLeast(0))
            onProfileChanged?.invoke(profile)
        }

        revivesUsedThisRun++
        phase = GamePhase.PLAYING
        player.invulnerableTimer = 2.4f
        player.shieldCount = 1
        obstacles.removeAll { it.z < 30f }
        patternCooldown = 14f
        screenFlashColor = 0xFF38BDF8.toInt()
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
        if (cityBlend < 1f) {
            cityBlend = (cityBlend + dt * 0.45f).coerceAtMost(1f)
        }

        // Smooth atmospheric transitions for active random events
        val evType = activeRandomEvent?.type
        val targetRain = if (evType == RandomEventType.RAIN_STORM) 1f else 0f
        val targetBlackout = if (evType == RandomEventType.CITY_BLACKOUT) 1f else 0f
        val targetTailwind = if (evType == RandomEventType.TAILWIND_SURGE) 1f else 0f
        rainIntensity += (targetRain - rainIntensity) * min(1f, dt * 2.4f)
        blackoutIntensity += (targetBlackout - blackoutIntensity) * min(1f, dt * 2.2f)
        tailwindIntensity += (targetTailwind - tailwindIntensity) * min(1f, dt * 2.5f)

        activeCallout?.let { c ->
            c.age += dt
            if (c.age >= c.duration) activeCallout = null
        }

        when (phase) {
            GamePhase.TITLE -> updateTitleAmbient(dt)
            GamePhase.PLAYING -> updatePlaying(dt)
            GamePhase.BORDER_PUZZLE -> updateBorderPuzzle(dt)
            GamePhase.REVIVE_OFFER -> {
                updateParticles(dt, 0f)
                reviveCountdown = (reviveCountdown - dt).coerceAtLeast(0f)
                if (reviveCountdown <= 0f) declineRevive()
            }
            GamePhase.PAUSED -> Unit
            GamePhase.GAME_OVER -> updateParticles(dt, 0f)
        }
    }

    private fun updateTitleAmbient(dt: Float) {
        val ambientSpeed = 12.5f
        roadScroll += ambientSpeed * dt
        player.hoverPhase += dt * 4.2f
        player.x = sin(worldTime * 0.65f) * 0.22f
        player.bankAngle = cos(worldTime * 0.65f) * 0.35f
        player.pitchAngle = sin(worldTime * 1.4f) * 0.04f
        updateCityScenery(dt, ambientSpeed)
        updateParticles(dt, ambientSpeed)
    }

    private fun updatePlaying(dt: Float) {
        if (player.magnetTimer > 0f) player.magnetTimer = (player.magnetTimer - dt).coerceAtLeast(0f)
        if (player.bootsTimer > 0f) player.bootsTimer = (player.bootsTimer - dt).coerceAtLeast(0f)
        if (player.score2xTimer > 0f) player.score2xTimer = (player.score2xTimer - dt).coerceAtLeast(0f)
        if (player.turboTimer > 0f) player.turboTimer = (player.turboTimer - dt).coerceAtLeast(0f)
        if (player.invulnerableTimer > 0f) player.invulnerableTimer = (player.invulnerableTimer - dt).coerceAtLeast(0f)
        if (player.slideTimer > 0f) player.slideTimer = (player.slideTimer - dt).coerceAtLeast(0f)

        // Update active random event timer & effects
        updateRandomEvent(dt)

        val baseTarget = (BASE_SPEED + distanceMeters * 0.0115f + citiesVisitedThisRun * 0.7f)
            .coerceAtMost(MAX_SPEED)
        val eventSpeedMul = if (activeRandomEvent?.type == RandomEventType.TAILWIND_SURGE) 1.22f else 1f
        val targetSpeed = (if (player.hasTurbo) baseTarget * 1.46f else baseTarget) * eventSpeedMul
        speed += (targetSpeed - speed) * min(1f, dt * 3.0f)

        val dz = speed * dt
        val distDelta = dz * 0.48f
        roadScroll += dz
        distanceMeters += distDelta

        val stormBonus = if (activeRandomEvent?.type == RandomEventType.RAIN_STORM) 1.5f else 1f
        score += dz * 0.75f * effectiveMultiplier() * stormBonus

        missionDistanceCarry += distDelta
        if (missionDistanceCarry >= 1f) {
            val whole = missionDistanceCarry.toInt()
            missionDistanceCarry -= whole
            advanceMission(MissionKind.RUN_DISTANCE, whole)
        }

        // Crosswind nudge during Rain Storm (adds tactile unpredictability!)
        activeRandomEvent?.let { ev ->
            if (ev.type == RandomEventType.RAIN_STORM) {
                val gust = ev.windDirection * 0.24f * (0.6f + 0.4f * sin(worldTime * 3.2f))
                player.targetX = (player.targetX + gust * dt).coerceIn(-PLAYER_MAX_X, PLAYER_MAX_X)
            }
        }

        // Smooth hover-craft lateral steering & realistic roll banking
        val prevX = player.x
        player.x += (player.targetX - player.x) * min(1f, dt * 21f)
        player.vx = if (dt > 0.0001f) (player.x - prevX) / dt else 0f
        val desiredBank = ((player.targetX - player.x) * 2.8f + player.vx * 0.20f).coerceIn(-1f, 1f)
        player.bankAngle += (desiredBank - player.bankAngle) * min(1f, dt * 13f)

        // Vertical hover-jump / fast-drop physics
        val gravity = if (activeRandomEvent?.type == RandomEventType.TAILWIND_SURGE) GRAVITY * 0.68f else GRAVITY
        if (jumpBufferTimer > 0f) jumpBufferTimer = (jumpBufferTimer - dt).coerceAtLeast(0f)
        if (!player.isGrounded) {
            player.vy += gravity * dt
            player.y += player.vy * dt
            if (player.y <= 0f) {
                player.y = 0f
                player.vy = 0f
                player.isGrounded = true
                onEvent?.invoke(GameEvent.LAND)
                spawnDustBurst(player.x, 0.04f, PerspectiveProjector.PLAYER_Z, 5)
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

        // Dynamic hover-craft pitch (nose up on climb, nose down on dive/skim)
        val desiredPitch = when {
            !player.isGrounded -> (player.vy * 0.055f).coerceIn(-0.42f, 0.36f)
            player.isSliding -> -0.18f
            else -> 0.02f * sin(player.hoverPhase)
        }
        player.pitchAngle += (desiredPitch - player.pitchAngle) * min(1f, dt * 14f)

        // Thruster exhaust particles & aero ribbon
        thrusterEmitTimer += dt
        if (thrusterEmitTimer >= 0.04f) {
            thrusterEmitTimer = 0f
            val craft = profile.selectedCraft
            particles.add(
                Particle(
                    x = player.x + (random.nextFloat() - 0.5f) * 0.12f,
                    y = player.y + if (player.isSliding) 0.10f else 0.19f,
                    z = PerspectiveProjector.PLAYER_Z - 0.36f,
                    vx = (random.nextFloat() - 0.5f) * 0.35f,
                    vy = (random.nextFloat() - 0.5f) * 0.25f,
                    vz = -4.5f,
                    size = if (player.hasTurbo) 0.09f else 0.055f,
                    color = if (player.hasTurbo) 0xFFFF9F1C.toInt() else craft.thrusterColor,
                    life = 0f,
                    maxLife = 0.22f,
                    shape = ParticleShape.THRUSTER
                )
            )
        }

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

        updateCityScenery(dt, speed)
        updateSpawning(dz, distDelta)
        updateObstacles(dt, dz)
        updateCoins(dt, dz)
        updatePowerUps(dz)
        updateTransitGate(dz)
        updateBorderGate(dt, dz)
        updateParticles(dt, speed * 0.38f)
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
                    coins.add(
                        Coin(
                            id = nextEntityId++,
                            x = treasureDrone.x,
                            y = 0.32f,
                            z = treasureDrone.z,
                            phase = worldTime,
                            value = 2
                        )
                    )
                }
            }

            if (rem <= 0f) {
                // Event survived! Reward the player
                val finishedType = current.type
                activeRandomEvent = null
                treasureDrone.active = false
                advanceMission(MissionKind.SURVIVE_EVENTS, 1)
                val bonus = 150 * effectiveMultiplier()
                score += bonus
                if (finishedType == RandomEventType.ROADWORK_GAUNTLET) {
                    player.shieldCount = (player.shieldCount + 1).coerceAtMost(2)
                }
                showCallout(CalloutKind.EVENT_CLEARED, "+$bonus")
                onEvent?.invoke(GameEvent.RANDOM_EVENT_CLEAR)
                nextRandomEventDist = distanceMeters + 110f + random.nextFloat() * 65f
            } else {
                activeRandomEvent = current.copy(remainingSec = rem)
            }
            return
        }

        // Trigger a fresh random event unpredictably when no gate is blocking
        if (distanceMeters >= nextRandomEventDist && activeBorderGate == null && activeTransitGate == null) {
            val candidates = RandomEventType.entries.filter { it != lastRandomEventType }
            val chosen = candidates.random(random)
            lastRandomEventType = chosen
            val dur = when (chosen) {
                RandomEventType.TREASURE_DRONE -> 9.0f
                RandomEventType.ROADWORK_GAUNTLET -> 10.5f
                else -> 11.5f
            }
            val windDir = if (random.nextBoolean()) 1f else -1f
            activeRandomEvent = ActiveRandomEvent(chosen, dur, dur, windDir)
            if (chosen == RandomEventType.TREASURE_DRONE) {
                treasureDrone.active = true
                treasureDrone.dropTimer = 0.2f
            }
            showCallout(CalloutKind.EVENT_STARTED, chosen.name)
            onEvent?.invoke(GameEvent.RANDOM_EVENT_START)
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
        updateParticles(dt * 0.35f, speed * 0.06f)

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

        // Advance to the dynamically selected next city & pick a fresh non-looping destination!
        currentCityIdx = nextCityIdx
        nextCityIdx = queuedNextCityIdx
        queuedNextCityIdx = drawNextCityIndex(current = nextCityIdx)
        cityBlend = 0f
        legStartDistance = distanceMeters
        currentLegLength = 290f + random.nextFloat() * 70f
        nextBorderGateDist = distanceMeters + currentLegLength
        nextTransitGateDist = distanceMeters + currentLegLength * 0.48f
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
            spawnConfettiBurst(gate?.z ?: (PerspectiveProjector.PLAYER_Z + 5f))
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
        val others = Cities.ALL.indices.filter { it != excludeIdx }.shuffled(random)
        others.forEach { cityBag.addLast(it) }
    }

    private fun drawNextCityIndex(current: Int): Int {
        if (cityBag.isEmpty()) refillCityBag(excludeIdx = current)
        val picked = cityBag.removeFirst()
        return if (picked == current) {
            (current + 1) % Cities.ALL.size
        } else picked
    }

    private fun updateSpawning(dz: Float, distDelta: Float) {
        powerUpCooldownM -= distDelta

        if (distanceMeters >= nextBorderGateDist && activeBorderGate == null && activeTransitGate == null) {
            // Gracefully pause any active event as we approach the border gate
            activeBorderGate = BorderGate(
                id = nextEntityId++,
                nextCity = upcomingCityId,
                z = 82f
            )
            patternCooldown = 40f
            return
        }

        if (distanceMeters >= nextTransitGateDist && activeTransitGate == null && activeBorderGate == null) {
            nextTransitGateDist = nextBorderGateDist + 140f // Next transit gate will be reset after border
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
            RandomEventType.TREASURE_DRONE -> 22.0f
            else -> (20.2f - distanceMeters * 0.0042f).coerceIn(13.2f, 20.2f)
        }

        spawnAccumulator += dz
        if (spawnAccumulator >= spacing) {
            spawnAccumulator = 0f
            when (ev) {
                RandomEventType.RUSH_CONVOY -> spawnRushConvoyPattern(78f)
                RandomEventType.ROADWORK_GAUNTLET -> spawnRoadworkGauntletPattern(78f)
                else -> spawnCityObstaclePattern(78f)
            }
        }
    }

    private fun spawnRushConvoyPattern(startZ: Float) {
        val lane = listOf(-0.58f, 0f, 0.58f).random(random)
        obstacles.add(
            Obstacle(
                id = nextEntityId++,
                kind = ObstacleKind.MOVING_TRAM,
                x = lane,
                z = startZ,
                halfWidth = 0.25f,
                height = 1.12f,
                depth = 1.55f,
                colorVariant = random.nextInt(2),
                baseX = lane * 0.5f,
                oscAmp = 0.42f,
                oscSpeed = 2.1f,
                oscPhase = random.nextFloat() * 6.28f
            )
        )
        val coinLane = if (lane > 0f) -0.58f else 0.58f
        spawnCoinArc(startZ - 2f, count = 5, startX = coinLane, endX = coinLane, height = 0.30f)
    }

    private fun spawnRoadworkGauntletPattern(startZ: Float) {
        roadworkToggle = !roadworkToggle
        if (roadworkToggle) {
            obstacles.add(
                Obstacle(
                    id = nextEntityId++,
                    kind = ObstacleKind.LOW_BARRICADE,
                    x = 0f,
                    z = startZ,
                    halfWidth = 0.92f,
                    height = 0.36f,
                    depth = 0.35f
                )
            )
            if (!hasJumped) showJumpHintFlag = true
            coins.add(Coin(nextEntityId++, 0f, 0.85f, startZ, phase = 0f, value = 2))
        } else {
            obstacles.add(
                Obstacle(
                    id = nextEntityId++,
                    kind = ObstacleKind.OVERHEAD_SIGN,
                    x = 0f,
                    z = startZ,
                    halfWidth = 0.94f,
                    height = 1.48f,
                    bottomClearance = 0.44f,
                    depth = 0.38f
                )
            )
            if (!hasSlid) showSlideHintFlag = true
            spawnCoinArc(startZ - 2f, count = 3, startX = 0f, endX = 0f, height = 0.16f)
        }
    }

    private fun spawnCityObstaclePattern(startZ: Float) {
        val allowTram = distanceMeters > 90f
        val roll = random.nextInt(if (allowTram) 6 else 5)
        when (roll) {
            0 -> {
                val vx = random.nextFloat() * 1.2f - 0.6f
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.CITY_VAN,
                        x = vx,
                        z = startZ,
                        halfWidth = 0.25f,
                        height = 1.08f,
                        depth = 1.45f,
                        colorVariant = random.nextInt(2)
                    )
                )
                val safeX = if (vx > 0f) -0.56f else 0.56f
                spawnCoinArc(startZ - 4f, count = 5, startX = safeX * 0.7f, endX = safeX, height = 0.30f)
                maybeSpawnPowerUp(safeX, startZ + 10f)
            }
            1 -> {
                val wide = random.nextBoolean()
                val bx = if (wide) 0f else (if (random.nextBoolean()) -0.36f else 0.36f)
                val hw = if (wide) 0.90f else 0.52f
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.LOW_BARRICADE,
                        x = bx,
                        z = startZ,
                        halfWidth = hw,
                        height = 0.36f,
                        depth = 0.35f
                    )
                )
                if (!hasJumped) showJumpHintFlag = true
                for (i in 0 until 3) {
                    val oz = startZ - 2.2f + i * 2.2f
                    val oy = if (i == 1) 0.88f else 0.56f
                    coins.add(Coin(nextEntityId++, bx, oy, oz, phase = i * 0.5f))
                }
            }
            2 -> {
                val wide = random.nextBoolean()
                val sx = if (wide) 0f else (if (random.nextBoolean()) -0.35f else 0.35f)
                val hw = if (wide) 0.94f else 0.56f
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.OVERHEAD_SIGN,
                        x = sx,
                        z = startZ,
                        halfWidth = hw,
                        height = 1.48f,
                        bottomClearance = 0.44f,
                        depth = 0.38f
                    )
                )
                if (!hasSlid) showSlideHintFlag = true
                spawnCoinArc(startZ - 3f, count = 4, startX = sx, endX = sx, height = 0.16f)
            }
            3 -> {
                val gapCenter = random.nextFloat() * 0.58f - 0.29f
                val gapHalf = 0.40f
                val leftW = (gapCenter - gapHalf) - (-0.98f)
                val rightW = 0.98f - (gapCenter + gapHalf)
                if (leftW > 0.24f) {
                    obstacles.add(
                        Obstacle(
                            id = nextEntityId++,
                            kind = ObstacleKind.CITY_VAN,
                            x = -0.98f + leftW * 0.5f,
                            z = startZ,
                            halfWidth = (leftW * 0.5f).coerceAtMost(0.28f),
                            height = 1.12f,
                            depth = 1.4f,
                            colorVariant = 0
                        )
                    )
                }
                if (rightW > 0.24f) {
                    obstacles.add(
                        Obstacle(
                            id = nextEntityId++,
                            kind = ObstacleKind.CITY_VAN,
                            x = 0.98f - rightW * 0.5f,
                            z = startZ,
                            halfWidth = (rightW * 0.5f).coerceAtMost(0.28f),
                            height = 1.12f,
                            depth = 1.4f,
                            colorVariant = 1
                        )
                    )
                }
                spawnCoinArc(startZ - 2f, count = 4, startX = gapCenter, endX = gapCenter, height = 0.30f)
                maybeSpawnPowerUp(gapCenter, startZ + 11f)
            }
            4 -> {
                val firstSide = if (random.nextBoolean()) -0.52f else 0.52f
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.CITY_VAN,
                        x = firstSide,
                        z = startZ,
                        halfWidth = 0.25f,
                        height = 1.1f,
                        depth = 1.35f,
                        colorVariant = 0
                    )
                )
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.CITY_VAN,
                        x = -firstSide * 0.9f,
                        z = startZ + 12f,
                        halfWidth = 0.25f,
                        height = 1.1f,
                        depth = 1.35f,
                        colorVariant = 1
                    )
                )
                spawnCoinArc(startZ, count = 6, startX = -firstSide * 0.7f, endX = firstSide * 0.7f, height = 0.30f)
                patternCooldown = 8f
            }
            else -> {
                obstacles.add(
                    Obstacle(
                        id = nextEntityId++,
                        kind = ObstacleKind.MOVING_TRAM,
                        x = 0f,
                        z = startZ,
                        halfWidth = 0.26f,
                        height = 1.16f,
                        depth = 1.55f,
                        colorVariant = 1,
                        baseX = 0f,
                        oscAmp = 0.54f,
                        oscSpeed = 1.9f + (distanceMeters * 0.001f).coerceAtMost(1.3f),
                        oscPhase = random.nextFloat() * (PI * 2).toFloat()
                    )
                )
            }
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
        powerUps.add(
            PowerUpPickup(
                id = nextEntityId++,
                type = PowerUpType.entries.random(random),
                x = x.coerceIn(-0.72f, 0.72f),
                y = 0.42f,
                z = z,
                phase = random.nextFloat() * 6f
            )
        )
    }

    private fun updateObstacles(dt: Float, dz: Float) {
        val playerZ = PerspectiveProjector.PLAYER_Z
        val playerBottom = player.y
        val playerTop = player.y + if (player.isSliding) CRAFT_SKIM_HEIGHT else CRAFT_NORMAL_HEIGHT

        val iter = obstacles.iterator()
        while (iter.hasNext()) {
            val obs = iter.next()
            obs.z -= dz
            if (obs.kind == ObstacleKind.MOVING_TRAM && !obs.shattered) {
                obs.x = obs.baseX + sin(worldTime * obs.oscSpeed + obs.oscPhase) * obs.oscAmp
            }
            if (obs.z < -3.0f) {
                iter.remove()
                continue
            }
            if (obs.shattered) continue

            val zHalf = obs.depth * 0.5f + 0.24f
            if (abs(obs.z - playerZ) < zHalf) {
                val lateralDist = abs(player.x - obs.x)
                val hitHalfW = obs.halfWidth + PLAYER_HALF_WIDTH * 0.78f
                val verticalOverlap = playerBottom < (obs.height - 0.05f) && playerTop > (obs.bottomClearance + 0.04f)

                if (lateralDist < hitHalfW && verticalOverlap) {
                    handleObstacleHit(obs)
                } else if (obs.kind == ObstacleKind.OVERHEAD_SIGN && !obs.slidUnderCounted &&
                    lateralDist < hitHalfW && player.isSliding && playerTop <= obs.bottomClearance + 0.06f
                ) {
                    obs.slidUnderCounted = true
                    advanceMission(MissionKind.SLIDE_UNDER, 1)
                    score += 30 * effectiveMultiplier()
                } else if (!obs.grazed && verticalOverlap && lateralDist < hitHalfW + 0.22f) {
                    obs.grazed = true
                    val bonus = 25 * effectiveMultiplier()
                    score += bonus
                    advanceMission(MissionKind.CLOSE_CALLS, 1)
                    showCallout(CalloutKind.CLOSE_CALL, "+$bonus")
                    spawnCoinSparks(player.x, player.y + 0.30f, playerZ, 8)
                    onEvent?.invoke(GameEvent.CLOSE_CALL)
                }
            }
        }
    }

    private fun handleObstacleHit(obs: Obstacle) {
        if (player.hasTurbo || player.invulnerableTimer > 0f) {
            obs.shattered = true
            score += 40 * effectiveMultiplier()
            shakeIntensity = 0.30f
            spawnVehicleDebris(obs)
            return
        }

        if (player.shieldCount > 0) {
            player.shieldCount--
            player.invulnerableTimer = 1.7f
            obs.shattered = true
            shakeIntensity = 0.70f
            screenFlashColor = 0xFF38BDF8.toInt()
            screenFlashAlpha = 0.36f
            showCallout(CalloutKind.SHIELD_SAVED, "")
            spawnVehicleDebris(obs)
            onEvent?.invoke(GameEvent.SHIELD_BREAK)
            return
        }

        shakeIntensity = 0.92f
        screenFlashColor = 0xFFE63946.toInt()
        screenFlashAlpha = 0.5f
        spawnVehicleDebris(obs)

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
        val finalScore = score.toInt()
        val finalDist = distanceMeters.toInt()
        var newBest = profile.highScore
        if (finalScore > newBest) {
            newBest = finalScore
            isNewRecord = true
        }
        profile = profile.copy(
            highScore = newBest,
            bestDistanceMeters = maxOf(profile.bestDistanceMeters, finalDist),
            walletCoins = profile.walletCoins + runCoins,
            totalPuzzlesSolved = profile.totalPuzzlesSolved + puzzlesSolved,
            unlockedCitiesCount = maxOf(profile.unlockedCitiesCount, citiesVisitedThisRun.coerceAtMost(Cities.ALL.size))
        )
        onProfileChanged?.invoke(profile)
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
                spawnCoinSparks(c.x, c.y, c.z, 5)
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
                spawnCoinSparks(p.x, p.y, p.z, 12)
                onEvent?.invoke(GameEvent.POWERUP_COLLECTED)
                iter.remove()
            }
        }
    }

    private fun activatePowerUp(type: PowerUpType) {
        when (type) {
            PowerUpType.MAGNET -> {
                val dur = UpgradeId.MAGNET.durationSeconds(profile.upgrades[UpgradeId.MAGNET] ?: 1)
                player.magnetMax = dur
                player.magnetTimer = dur
            }
            PowerUpType.SPRING_BOOTS -> {
                val dur = UpgradeId.SPRING_BOOTS.durationSeconds(profile.upgrades[UpgradeId.SPRING_BOOTS] ?: 1)
                player.bootsMax = dur
                player.bootsTimer = dur
            }
            PowerUpType.SCORE_2X -> {
                val dur = UpgradeId.SCORE_2X.durationSeconds(profile.upgrades[UpgradeId.SCORE_2X] ?: 1)
                player.score2xMax = dur
                player.score2xTimer = dur
            }
            PowerUpType.SHIELD -> {
                player.shieldCount = (player.shieldCount + 1).coerceAtMost(2)
            }
            PowerUpType.TURBO -> {
                player.turboMax = 4.4f
                player.turboTimer = 4.4f
                player.invulnerableTimer = 4.7f
                shakeIntensity = 0.4f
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
                spawnConfettiBurst(playerZ + 1.5f)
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

    private fun advanceMission(kind: MissionKind, delta: Int) {
        if (delta <= 0) return
        var changed = false
        val updated = profile.missions.map { m ->
            if (m.kind == kind && !m.completed) {
                changed = true
                m.copy(progress = (m.progress + delta).coerceAtMost(m.target))
            } else m
        }
        if (!changed) return

        if (updated.all { it.completed }) {
            val nextSet = profile.missionSetLevel + 1
            profile = profile.copy(
                missionSetLevel = nextSet,
                walletCoins = profile.walletCoins + MissionFactory.SET_REWARD_COINS,
                missions = MissionFactory.createSet(nextSet)
            )
            showCallout(CalloutKind.MISSION_COMPLETE, "+${MissionFactory.SET_REWARD_COINS}")
            onEvent?.invoke(GameEvent.MISSION_SET_COMPLETE)
        } else {
            profile = profile.copy(missions = updated)
        }
        onProfileChanged?.invoke(profile)
    }

    private fun seedCityScenery() {
        buildings.clear()
        streetProps.clear()
        val countPerSide = 18
        val stepZ = 5.4f
        for (i in 0 until countPerSide) {
            val z = 3.0f + i * stepZ
            for (side in listOf(-1f, 1f)) {
                val width = 1.25f + random.nextFloat() * 0.75f
                buildings.add(
                    StreetBuilding(
                        x = side * (1.58f + width * 0.5f),
                        z = z + (if (side > 0) 2.4f else 0f),
                        width = width,
                        height = 2.4f + random.nextFloat() * 4.2f,
                        depth = 4.0f + random.nextFloat() * 1.1f,
                        wallVariant = (i + if (side > 0) 1 else 0) % 2,
                        hasAwning = random.nextFloat() < 0.65f,
                        windowCols = 3,
                        windowRows = 4,
                        hasSignboard = random.nextFloat() < 0.5f
                    )
                )
            }
            if (i % 2 == 0) {
                streetProps.add(StreetProp(x = -1.20f, z = z, isTree = i % 4 == 0))
                streetProps.add(StreetProp(x = 1.20f, z = z + 2.7f, isTree = i % 4 == 2))
            }
        }
    }

    private fun updateCityScenery(dt: Float, forwardSpeed: Float) {
        val dz = forwardSpeed * dt
        val loopLen = 18 * 5.4f
        for (b in buildings) {
            b.z -= dz
            if (b.z < -4.0f) b.z += loopLen
        }
        for (prop in streetProps) {
            prop.z -= dz
            if (prop.z < -2.0f) prop.z += loopLen
        }
    }

    private fun updateParticles(dt: Float, forwardSpeed: Float) {
        val iter = particles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life += dt
            if (p.life >= p.maxLife || p.z < -1.0f) {
                iter.remove()
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += (p.vz - forwardSpeed) * dt
            if (p.shape != ParticleShape.DUST && p.shape != ParticleShape.THRUSTER) {
                p.vy -= 6.5f * dt
            }
        }
    }

    private fun spawnDustBurst(x: Float, y: Float, z: Float, count: Int) {
        repeat(count) {
            particles.add(
                Particle(
                    x = x + (random.nextFloat() - 0.5f) * 0.2f,
                    y = y, z = z,
                    vx = (random.nextFloat() - 0.5f) * 1.4f,
                    vy = 0.45f + random.nextFloat() * 1.1f,
                    vz = -0.8f + random.nextFloat() * 1.2f,
                    size = 0.05f + random.nextFloat() * 0.03f,
                    color = 0xFFE8DFD3.toInt(),
                    life = 0f, maxLife = 0.34f,
                    shape = ParticleShape.DUST
                )
            )
        }
    }

    private fun spawnThrusterBurst(x: Float, y: Float, z: Float, count: Int) {
        val col = profile.selectedCraft.thrusterColor
        repeat(count) {
            particles.add(
                Particle(
                    x = x + (random.nextFloat() - 0.5f) * 0.22f,
                    y = y, z = z - 0.25f,
                    vx = (random.nextFloat() - 0.5f) * 1.6f,
                    vy = -0.6f + random.nextFloat() * 0.8f,
                    vz = -3.5f,
                    size = 0.07f + random.nextFloat() * 0.04f,
                    color = col,
                    life = 0f, maxLife = 0.28f,
                    shape = ParticleShape.THRUSTER
                )
            )
        }
    }

    private fun spawnCoinSparks(x: Float, y: Float, z: Float, count: Int) {
        repeat(count) { idx ->
            particles.add(
                Particle(
                    x = x, y = y, z = z,
                    vx = (random.nextFloat() - 0.5f) * 3.0f,
                    vy = 1.1f + random.nextFloat() * 2.8f,
                    vz = (random.nextFloat() - 0.5f) * 1.8f,
                    size = 0.06f + random.nextFloat() * 0.035f,
                    color = if (idx % 2 == 0) 0xFFFFC300.toInt() else 0xFFFFF5CC.toInt(),
                    life = 0f, maxLife = 0.42f,
                    shape = ParticleShape.COIN_SPARK
                )
            )
        }
    }

    private fun spawnVehicleDebris(obs: Obstacle) {
        val pal = currentPalette
        repeat(16) { idx ->
            particles.add(
                Particle(
                    x = obs.x + (random.nextFloat() - 0.5f) * obs.halfWidth * 1.4f,
                    y = 0.25f + random.nextFloat() * obs.height * 0.7f,
                    z = obs.z,
                    vx = (random.nextFloat() - 0.5f) * 4.8f,
                    vy = 1.8f + random.nextFloat() * 3.6f,
                    vz = 2.0f + random.nextFloat() * 4.0f,
                    size = 0.09f + random.nextFloat() * 0.06f,
                    color = if (idx % 2 == 0) pal.vehicleBodyA else pal.barricadeYellow,
                    life = 0f, maxLife = 0.62f,
                    shape = ParticleShape.DEBRIS
                )
            )
        }
    }

    private fun spawnConfettiBurst(z: Float) {
        val cols = intArrayOf(0xFFFFB703.toInt(), 0xFFE63946.toInt(), 0xFF2EC4B6.toInt(), 0xFF3A86FF.toInt(), 0xFFFFFFFF.toInt())
        repeat(28) { idx ->
            particles.add(
                Particle(
                    x = (random.nextFloat() - 0.5f) * 1.9f,
                    y = 0.5f + random.nextFloat() * 2.0f,
                    z = z,
                    vx = (random.nextFloat() - 0.5f) * 4.6f,
                    vy = 1.4f + random.nextFloat() * 3.8f,
                    vz = 1.2f + random.nextFloat() * 4.0f,
                    size = 0.08f + random.nextFloat() * 0.055f,
                    color = cols[idx % cols.size],
                    life = 0f, maxLife = 0.85f,
                    shape = ParticleShape.CONFETTI
                )
            )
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
        val totalCoinsAvailable = profile.walletCoins + runCoins

        return HudSnapshot(
            phase = phase,
            score = score.toInt(),
            highScore = profile.highScore,
            runCoins = runCoins,
            walletCoins = profile.walletCoins,
            distanceMeters = distanceMeters.toInt(),
            bestDistanceMeters = profile.bestDistanceMeters,
            effectiveMultiplier = effectiveMultiplier(),
            missionSetLevel = profile.missionSetLevel,
            shieldCount = player.shieldCount,
            puzzlesSolved = puzzlesSolved,
            currentCity = currentCityId,
            nextCity = upcomingCityId,
            cityLegProgress = legProg,
            citiesVisitedThisRun = citiesVisitedThisRun,
            activePowerUps = activePows,
            activeRandomEvent = activeRandomEvent,
            activeTransitGate = transitVisible,
            projectedGateSigns = if (transitVisible != null) projectedGateSigns else emptyList(),
            activeBorderPuzzle = activeBorderPuzzle,
            reviveCostCoins = currentReviveCost,
            reviveCountdownSec = reviveCountdown,
            canAffordRevive = totalCoinsAvailable >= currentReviveCost,
            showSteerHint = phase == GamePhase.PLAYING && !hasSteered && distanceMeters < 45f,
            showJumpHint = phase == GamePhase.PLAYING && showJumpHintFlag && !hasJumped,
            showSlideHint = phase == GamePhase.PLAYING && showSlideHintFlag && !hasSlid,
            calloutKind = activeCallout?.kind,
            calloutValue = activeCallout?.valueText.orEmpty(),
            isNewRecord = isNewRecord,
            speedKmh = (speed * 3.1f).toInt(),
            fps = liveFps
        )
    }
}

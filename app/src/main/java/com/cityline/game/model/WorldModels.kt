package com.cityline.game.model

import com.cityline.game.puzzle.ActiveBorderPuzzle
import com.cityline.game.puzzle.ActiveTransitGate
import com.cityline.game.puzzle.TransitSymbol

enum class GamePhase {
    TITLE,
    PLAYING,
    BORDER_PUZZLE,
    REVIVE_OFFER,
    PAUSED,
    GAME_OVER
}

enum class UniverseId(val code: String) {
    EARTH("EARTH"),
    BLOCK_WORLD("VOXEL")
}

enum class DistrictZone {
    DOWNTOWN,
    BRIDGE,
    TUNNEL,
    HARBOR,
    PARK,
    BAZAAR
}

enum class ObstacleKind {
    CITY_VAN,          // 3D delivery van / taxi / bus
    LOW_BARRICADE,     // Striped roadwork barricade -> Hover-Jump over
    OVERHEAD_SIGN,     // High transit gantry -> Swipe down to Aero-Skim under
    MOVING_TRAM,       // Weaving city shuttle / tram
    LASER_MINE,        // Glowing plasma hazard dropped by Boss Patrol Drone!
    DOUBLE_DECKER_BUS, // Tall two-story bus -> steer around
    WRECKING_BALL,     // Swinging overhead crane pendulum -> dodge or skim under
    STEAM_VENT,        // Periodic lethal vertical steam jet -> time or avoid
    CONTAINER_STACK,   // Massive 2-lane harbor cargo stack -> steer to open lane
    TRAFFIC_CONES,     // Low highway cone row -> Hover-Jump over
    RAIL_CROSSING,     // Closing rail crossing boom barrier -> Aero-Skim under
    COLLAPSED_RUBBLE,  // Fallen building concrete & rebar pile during Earthquake!
    MINECART,          // Block Universe: chunky iron ore cart gliding along tracks!
    TNT_STACK,         // Block Universe: pulsing explosive crate block!
    VOXEL_FENCE        // Block Universe: low timber & cobble wall -> Hover-Jump over!
}

enum class RandomEventType {
    RAIN_STORM,        // 3D rain streaks, glossy wet asphalt, crosswind, +50% score
    RUSH_CONVOY,       // Rapid shuttle wave with dense golden coin lanes
    TREASURE_DRONE,    // Flying golden cargo drone dropping bonus coins ahead
    TAILWIND_SURGE,    // Golden wind tunnel: boosted speed & low-gravity soaring jumps
    ROADWORK_GAUNTLET, // Fast jump/skim construction rhythm + bonus Shield on clear
    CITY_BLACKOUT,     // Dramatic night blackout, bright headlights & glowing windows, 2× coins
    DRONE_PURSUIT,     // BOSS EVENT: Red-Blue 3D Patrol Drone locking & dropping plasma mines!
    EARTHQUAKE,        // NATURAL DISASTER: Seismic tremor toppling buildings onto road & sidewalks!
    FLASH_FLOOD        // NATURAL DISASTER: Rising rushing realistic floodwater & drifting hazards!
}

data class ActiveRandomEvent(
    val type: RandomEventType,
    val remainingSec: Float,
    val totalSec: Float,
    val windDirection: Float = 0f
) {
    val fraction: Float get() = (remainingSec / totalSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
}

data class TreasureDrone(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 1.65f,
    var z: Float = 15f,
    var dropTimer: Float = 0f
)

/**
 * Boss Event 3D Patrol / Interceptor Drone with flashing red-blue strobes
 * and ground laser target lock telegraphing incoming plasma mines!
 */
data class BossDroneState(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 2.05f,
    var z: Float = 12.0f,
    var attackCooldown: Float = 1.6f,
    var lockTimer: Float = 0f,      // > 0 means locked onto targetLaneX with glowing red laser beam!
    var targetLaneX: Float = 0f
)

/**
 * 3D Sloped Launch Ramp on the city avenue -> launches craft cleanly into aerial sky-rings!
 */
data class JumpRamp(
    val id: Long,
    var x: Float,
    var z: Float,
    val halfWidth: Float = 0.34f,
    val length: Float = 2.6f,
    val height: Float = 0.65f,
    var triggered: Boolean = false
)

/**
 * Floating 3D Golden Aerial Ring suspended above ramps for soaring combo chains!
 */
data class SkyRing(
    val id: Long,
    var x: Float,
    var y: Float,
    var z: Float,
    val radius: Float = 0.56f,
    var collected: Boolean = false,
    val phase: Float = 0f
)

data class Obstacle(
    val id: Long,
    val kind: ObstacleKind,
    var x: Float,
    var y: Float = 0f,
    var z: Float,
    val halfWidth: Float,
    val height: Float,
    val bottomClearance: Float = 0f,
    val depth: Float,
    val colorVariant: Int = 0,
    val baseX: Float = x,
    val oscAmp: Float = 0f,
    val oscSpeed: Float = 0f,
    val oscPhase: Float = 0f,
    var grazed: Boolean = false,
    var slidUnderCounted: Boolean = false,
    var shattered: Boolean = false,
    var activeState: Float = 0f,
    // Real-time 3D rigid-body physics state after impact/smash
    var isPhysicsActive: Boolean = false,
    var py: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var rotX: Float = 0f,
    var rotY: Float = 0f,
    var rotZ: Float = 0f,
    var wx: Float = 0f,
    var wy: Float = 0f,
    var wz: Float = 0f,
    var physicsLife: Float = 0f,
    var bounceCount: Int = 0,
    var vaultedCounted: Boolean = false,
    var collapseFromSide: Float = 0f,
    var collapseProgress: Float = 1f,
    var collapseFallVel: Float = 0f,
    var collapseBounceAmp: Float = 0f,
    var impactEmitted: Boolean = false
)

enum class ImpactBurstKind {
    CRAFT_CRASH,
    OBSTACLE_SMASH,
    GROUND_BOUNCE,
    STEAM_BLAST,
    BUILDING_COLLAPSE,
    WATER_SPLASH,
    BUILDING_CRACK,
    PORTAL_WARP
}

data class PhysicsImpactEvent(
    val kind: ImpactBurstKind,
    val x: Float,
    val y: Float,
    val z: Float,
    val vx: Float,
    val vy: Float,
    val vz: Float,
    val colA: Int,
    val colB: Int
)

/**
 * Full 3D rigid-body tumble, bounce, friction & slow-motion state for the player's
 * Hover-Craft upon fatal obstacle collision.
 */
data class CrashPhysicsState(
    var active: Boolean = false,
    var elapsed: Float = 0f,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var pitchDeg: Float = 0f,
    var yawDeg: Float = 0f,
    var rollDeg: Float = 0f,
    var wx: Float = 0f,
    var wy: Float = 0f,
    var wz: Float = 0f,
    var bounceCount: Int = 0,
    var timeScale: Float = 1f,
    var groundedSettled: Boolean = false
)

data class Coin(
    val id: Long,
    var x: Float,
    var y: Float,
    var z: Float,
    var collected: Boolean = false,
    val phase: Float = 0f,
    val value: Int = 1
)

data class PowerUpPickup(
    val id: Long,
    val type: PowerUpType,
    var x: Float,
    var y: Float,
    var z: Float,
    var collected: Boolean = false,
    val phase: Float = 0f
)

data class BorderGate(
    val id: Long,
    val nextCity: CityId,
    var z: Float,
    var triggered: Boolean = false,
    var opened: Boolean = false,
    var openProgress: Float = 0f
)

data class DimensionPortal(
    val id: Long,
    val targetUniverse: UniverseId,
    var z: Float,
    var triggered: Boolean = false
)

data class StreetBuilding(
    var x: Float,
    var z: Float,
    var width: Float,
    var height: Float,
    var depth: Float,
    var wallVariant: Int,
    var hasAwning: Boolean,
    val windowCols: Int = 3,
    val windowRows: Int = 4,
    var hasSignboard: Boolean = false,
    var zone: DistrictZone = DistrictZone.DOWNTOWN,
    var archetype: Int = 0,
    var collapseAngle: Float = 0f,
    var collapsePitch: Float = 0f,
    var collapseSink: Float = 0f,
    var collapseVel: Float = 0f,
    var collapseDir: Float = 0f,
    var collapseTriggered: Boolean = false,
    var impactEmitted: Boolean = false,
    var collapsePhase: Int = 0,
    var collapseMode: Int = 0,
    var collapseTimer: Float = 0f,
    var collapseBounce: Float = 0f,
    var collapseShakeX: Float = 0f,
    var linkedObstacleId: Long = 0L
)

data class StreetProp(
    var x: Float,
    var z: Float,
    var isTree: Boolean,
    var propKind: Int = if (isTree) 1 else 0
)

enum class ParticleShape {
    COIN_SPARK,
    DEBRIS,
    DUST,
    CONFETTI,
    THRUSTER
}

data class Particle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var size: Float,
    var color: Int,
    var life: Float,
    val maxLife: Float,
    val shape: ParticleShape = ParticleShape.COIN_SPARK
)

data class TrailPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val age: Float
)

enum class CalloutKind {
    CLOSE_CALL,
    GATE_CLEARED,
    GATE_MISSED,
    SHIELD_SAVED,
    MISSION_COMPLETE,
    CITY_ARRIVED,
    POWERUP_PICKED,
    EVENT_STARTED,
    EVENT_CLEARED,
    RAMP_LAUNCH,
    SKY_RING_COMBO,
    BOSS_ESCAPED,
    ZONE_ENTERED,
    RUBBLE_VAULT,
    UNIVERSE_SHIFT
}

data class WorldCallout(
    val kind: CalloutKind,
    val valueText: String,
    var age: Float = 0f,
    val duration: Float = 1.6f
)

data class ActivePowerUpStatus(
    val type: PowerUpType,
    val remainingSec: Float,
    val maxSec: Float
) {
    val fraction: Float get() = (remainingSec / maxSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
}

data class ProjectedGateSign(
    val normX: Float,
    val normY: Float,
    val scale: Float,
    val label: String,
    val symbol: TransitSymbol?
)

data class PlayerState(
    var x: Float = 0f,
    var targetX: Float = 0f,
    var vx: Float = 0f,
    var y: Float = 0f,
    var vy: Float = 0f,
    var isGrounded: Boolean = true,
    var slideTimer: Float = 0f,
    var bankAngle: Float = 0f,
    var pitchAngle: Float = 0f,
    var shieldCount: Int = 0,
    var invulnerableTimer: Float = 0f,
    var hoverPhase: Float = 0f,
    var magnetTimer: Float = 0f,
    var magnetMax: Float = 8f,
    var bootsTimer: Float = 0f,
    var bootsMax: Float = 8f,
    var score2xTimer: Float = 0f,
    var score2xMax: Float = 8f,
    var turboTimer: Float = 0f,
    var turboMax: Float = 5f,
    var airRingCombo: Int = 0
) {
    val isSliding: Boolean get() = slideTimer > 0f && isGrounded
    val hasBoots: Boolean get() = bootsTimer > 0f
    val hasMagnet: Boolean get() = magnetTimer > 0f
    val hasScore2x: Boolean get() = score2xTimer > 0f
    val hasTurbo: Boolean get() = turboTimer > 0f
}

data class HudSnapshot(
    val phase: GamePhase = GamePhase.TITLE,
    val score: Int = 0,
    val highScore: Int = 0,
    val runCoins: Int = 0,
    val walletCoins: Int = 0,
    val fuelCells: Int = 0,
    val distanceMeters: Int = 0,
    val bestDistanceMeters: Int = 0,
    val effectiveMultiplier: Int = 1,
    val missionSetLevel: Int = 1,
    val shieldCount: Int = 0,
    val puzzlesSolved: Int = 0,
    val currentUniverse: UniverseId = UniverseId.EARTH,
    val currentCity: CityId = CityId.ISTANBUL,
    val nextCity: CityId = CityId.TOKYO,
    val currentZone: DistrictZone = DistrictZone.DOWNTOWN,
    val cityLegProgress: Float = 0f,
    val citiesVisitedThisRun: Int = 1,
    val activePowerUps: List<ActivePowerUpStatus> = emptyList(),
    val activeRandomEvent: ActiveRandomEvent? = null,
    val activeTransitGate: ActiveTransitGate? = null,
    val projectedGateSigns: List<ProjectedGateSign> = emptyList(),
    val activeBorderPuzzle: ActiveBorderPuzzle? = null,
    val reviveCostFuel: Int = 1,
    val reviveCountdownSec: Float = 5f,
    val canAffordRevive: Boolean = false,
    val showSteerHint: Boolean = true,
    val showJumpHint: Boolean = false,
    val showSlideHint: Boolean = false,
    val calloutKind: CalloutKind? = null,
    val calloutValue: String = "",
    val isNewRecord: Boolean = false,
    val crashUiReady: Boolean = true,
    val speedKmh: Int = 58,
    val fps: Int = 60,
    val ghostActive: Boolean = false,
    val ghostDeltaMeters: Int = 0,
    val dailyChallengeActive: Boolean = false,
    val dailyChallengeTargetMeters: Int = 0,
    val dailyChallengeCompleted: Boolean = false,
    val dailyChallengeReward: Int = 0
)

enum class GameEvent {
    COIN_COLLECTED,
    POWERUP_COLLECTED,
    JUMP,
    RAMP_LAUNCH,
    SKY_RING_PASSED,
    SLIDE,
    LAND,
    CLOSE_CALL,
    PUZZLE_OPEN,
    PUZZLE_TAP,
    PUZZLE_SUCCESS,
    PUZZLE_FAIL,
    SHIELD_BREAK,
    MISSION_SET_COMPLETE,
    CITY_TRANSITION,
    ZONE_CHANGED,
    RANDOM_EVENT_START,
    RANDOM_EVENT_CLEAR,
    BOSS_LOCK_FIRE,
    BOSS_ESCAPED,
    ACHIEVEMENT_CLAIMED,
    REVIVE_USED,
    OBSTACLE_SMASH,
    CRASH_BOUNCE,
    DISASTER_EARTHQUAKE,
    BUILDING_COLLAPSE,
    DISASTER_FLOOD,
    WATER_SPLASH,
    BUILDING_CRACK,
    RUBBLE_VAULT,
    UNIVERSE_SHIFT,
    CRASH_OFFER_REVIVE,
    GAME_OVER
}

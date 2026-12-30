package com.cityline.game.puzzle

import com.cityline.game.model.CityId

/**
 * Six crisp international city-transit pictograms rendered via vector geometry.
 */
enum class TransitSymbol {
    METRO,      // Ring + horizontal line (underground station sign)
    BRIDGE,     // Archway + cable pillars
    DEPARTURE,  // Crisp forward chevron arrow
    EXPRESS,    // Twin stacked forward chevrons
    INTERCHANGE,// Concentric transit diamond
    TERMINAL    // Crossed track grid square
}

enum class TransitGateKind {
    MATCH_SYMBOL,
    SOLVE_PLATFORM,
    PICK_HIGHEST,
    PICK_LOWEST
}

data class TransitGateLane(
    val laneX: Float,
    val label: String,
    val symbol: TransitSymbol?,
    val isCorrect: Boolean
)

/**
 * Overhead city highway/metro split gate ahead on the avenue.
 * Steer smoothly into the matching lane without breaking momentum.
 */
data class ActiveTransitGate(
    val id: Long,
    var z: Float,
    val kind: TransitGateKind,
    val clueExpression: String,
    val clueSymbol: TransitSymbol?,
    val lanes: List<TransitGateLane>,
    var resolved: Boolean = false,
    var passedCorrect: Boolean = false
)

enum class BorderPuzzleType {
    ROUTE_SWITCHES, // Align 3 track switch arrows straight ahead
    FARE_BALANCE,   // Select 2 ticket tokens whose sum equals the boarding fare
    SIGNAL_CODE     // Repeat the flashing transit lamp sequence
}

/**
 * Checkpoint puzzle encountered at the border between two world cities.
 */
data class ActiveBorderPuzzle(
    val id: Long,
    val nextCity: CityId,
    val type: BorderPuzzleType,
    val totalTimeSec: Float,
    val remainingTimeSec: Float,
    val difficulty: Int,
    // SIGNAL_CODE
    val signalSymbols: List<TransitSymbol> = emptyList(),
    val signalSequence: List<Int> = emptyList(),
    val signalPreviewElapsed: Float = 0f,
    val signalPreviewDuration: Float = 0f,
    val signalInputProgress: Int = 0,
    // ROUTE_SWITCHES (0 = aligned North, 1..3 = 90/180/270 deg)
    val switchRotations: List<Int> = emptyList(),
    // FARE_BALANCE
    val fareTarget: Int = 0,
    val fareOptions: List<Int> = emptyList(),
    val fareSelectedIndices: List<Int> = emptyList(),
    val errorFlashTimer: Float = 0f
) {
    val isPreviewingSignal: Boolean
        get() = type == BorderPuzzleType.SIGNAL_CODE && signalPreviewElapsed < signalPreviewDuration

    val activePreviewTileIndex: Int
        get() {
            if (!isPreviewingSignal || signalSequence.isEmpty()) return -1
            val stepDur = signalPreviewDuration / signalSequence.size
            val idx = (signalPreviewElapsed / stepDur).toInt().coerceIn(0, signalSequence.lastIndex)
            val localFrac = (signalPreviewElapsed - idx * stepDur) / stepDur
            return if (localFrac < 0.78f) signalSequence[idx] else -1
        }

    val timeFraction: Float
        get() = (remainingTimeSec / totalTimeSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
}

enum class BorderTapOutcome {
    IGNORED,
    PROGRESSED,
    WRONG_INPUT,
    SOLVED
}

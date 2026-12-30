package com.cityline.game.puzzle

import com.cityline.game.model.CityId
import kotlin.random.Random

class PuzzleGenerator(private val random: Random = Random.Default) {

    private var nextId = 1L
    private var borderCycle = 0

    fun createTransitGate(z: Float, difficulty: Int): ActiveTransitGate {
        val id = nextId++
        val laneXs = listOf(-0.64f, 0f, 0.64f)
        return when (random.nextInt(4)) {
            0 -> {
                val chosen = TransitSymbol.entries.shuffled(random).take(3)
                val targetIdx = random.nextInt(3)
                ActiveTransitGate(
                    id = id,
                    z = z,
                    kind = TransitGateKind.MATCH_SYMBOL,
                    clueExpression = "",
                    clueSymbol = chosen[targetIdx],
                    lanes = laneXs.mapIndexed { idx, x ->
                        TransitGateLane(x, "", chosen[idx], idx == targetIdx)
                    }
                )
            }
            1 -> {
                val useSub = difficulty >= 1 && random.nextBoolean()
                val a: Int
                val b: Int
                val answer: Int
                val expr: String
                if (useSub) {
                    a = random.nextInt(12, 22 + difficulty * 3)
                    b = random.nextInt(3, a - 2)
                    answer = a - b
                    expr = "$a − $b"
                } else {
                    a = random.nextInt(3, 10 + difficulty * 2)
                    b = random.nextInt(3, 9 + difficulty * 2)
                    answer = a + b
                    expr = "$a + $b"
                }
                val distractors = mutableSetOf<Int>()
                while (distractors.size < 2) {
                    val delta = listOf(-3, -2, -1, 1, 2, 3, 4).random(random)
                    val candidate = (answer + delta).coerceAtLeast(1)
                    if (candidate != answer) distractors.add(candidate)
                }
                val values = (listOf(answer) + distractors).shuffled(random)
                ActiveTransitGate(
                    id = id,
                    z = z,
                    kind = TransitGateKind.SOLVE_PLATFORM,
                    clueExpression = expr,
                    clueSymbol = null,
                    lanes = laneXs.mapIndexed { idx, x ->
                        TransitGateLane(x, values[idx].toString(), null, values[idx] == answer)
                    }
                )
            }
            2 -> {
                val nums = distinctNumbers(3, 12, 52 + difficulty * 8)
                val maxVal = nums.max()
                ActiveTransitGate(
                    id = id,
                    z = z,
                    kind = TransitGateKind.PICK_HIGHEST,
                    clueExpression = "MAX",
                    clueSymbol = null,
                    lanes = laneXs.mapIndexed { idx, x ->
                        TransitGateLane(x, nums[idx].toString(), null, nums[idx] == maxVal)
                    }
                )
            }
            else -> {
                val nums = distinctNumbers(3, 10, 48 + difficulty * 8)
                val minVal = nums.min()
                ActiveTransitGate(
                    id = id,
                    z = z,
                    kind = TransitGateKind.PICK_LOWEST,
                    clueExpression = "MIN",
                    clueSymbol = null,
                    lanes = laneXs.mapIndexed { idx, x ->
                        TransitGateLane(x, nums[idx].toString(), null, nums[idx] == minVal)
                    }
                )
            }
        }
    }

    fun createBorderPuzzle(nextCity: CityId, difficulty: Int): ActiveBorderPuzzle {
        val id = nextId++
        val type = when (borderCycle++ % 3) {
            0 -> BorderPuzzleType.ROUTE_SWITCHES
            1 -> BorderPuzzleType.FARE_BALANCE
            else -> BorderPuzzleType.SIGNAL_CODE
        }

        return when (type) {
            BorderPuzzleType.ROUTE_SWITCHES -> {
                val rotations = MutableList(3) { random.nextInt(1, 4) }
                val dur = (10.0f - difficulty * 0.35f).coerceAtLeast(7.0f)
                ActiveBorderPuzzle(
                    id = id,
                    nextCity = nextCity,
                    type = type,
                    totalTimeSec = dur,
                    remainingTimeSec = dur,
                    difficulty = difficulty,
                    switchRotations = rotations
                )
            }
            BorderPuzzleType.FARE_BALANCE -> {
                var options: List<Int>
                var target: Int
                var attempts = 0
                while (true) {
                    attempts++
                    val picked = distinctNumbers(4, 2, 11 + difficulty * 2)
                    val i1 = random.nextInt(4)
                    var i2 = random.nextInt(4)
                    while (i2 == i1) i2 = random.nextInt(4)
                    val sum = picked[i1] + picked[i2]
                    var pairs = 0
                    for (a in 0 until 4) {
                        for (b in a + 1 until 4) {
                            if (picked[a] + picked[b] == sum) pairs++
                        }
                    }
                    if (pairs == 1 || attempts > 20) {
                        options = picked
                        target = sum
                        break
                    }
                }
                val dur = (10.5f - difficulty * 0.35f).coerceAtLeast(7.2f)
                ActiveBorderPuzzle(
                    id = id,
                    nextCity = nextCity,
                    type = type,
                    totalTimeSec = dur,
                    remainingTimeSec = dur,
                    difficulty = difficulty,
                    fareTarget = target,
                    fareOptions = options
                )
            }
            BorderPuzzleType.SIGNAL_CODE -> {
                val symbols = TransitSymbol.entries.shuffled(random).take(4)
                val len = if (difficulty >= 2) 4 else 3
                val seq = List(len) { random.nextInt(4) }
                val previewDur = len * 0.6f
                val dur = (10.5f - difficulty * 0.35f).coerceAtLeast(7.5f)
                ActiveBorderPuzzle(
                    id = id,
                    nextCity = nextCity,
                    type = type,
                    totalTimeSec = dur,
                    remainingTimeSec = dur,
                    difficulty = difficulty,
                    signalSymbols = symbols,
                    signalSequence = seq,
                    signalPreviewDuration = previewDur
                )
            }
        }
    }

    fun applyBorderTap(
        puzzle: ActiveBorderPuzzle,
        index: Int
    ): Pair<ActiveBorderPuzzle, BorderTapOutcome> {
        return when (puzzle.type) {
            BorderPuzzleType.ROUTE_SWITCHES -> {
                if (index !in puzzle.switchRotations.indices) {
                    puzzle to BorderTapOutcome.IGNORED
                } else {
                    val updated = puzzle.switchRotations.toMutableList()
                    updated[index] = (updated[index] + 1) % 4
                    val solved = updated.all { it == 0 }
                    puzzle.copy(switchRotations = updated) to if (solved) {
                        BorderTapOutcome.SOLVED
                    } else {
                        BorderTapOutcome.PROGRESSED
                    }
                }
            }
            BorderPuzzleType.FARE_BALANCE -> {
                if (index !in puzzle.fareOptions.indices) {
                    puzzle to BorderTapOutcome.IGNORED
                } else {
                    val cur = puzzle.fareSelectedIndices
                    if (index in cur) {
                        puzzle.copy(fareSelectedIndices = cur - index) to BorderTapOutcome.PROGRESSED
                    } else if (cur.isEmpty()) {
                        puzzle.copy(fareSelectedIndices = listOf(index)) to BorderTapOutcome.PROGRESSED
                    } else {
                        val first = cur.first()
                        if (puzzle.fareOptions[first] + puzzle.fareOptions[index] == puzzle.fareTarget) {
                            puzzle.copy(fareSelectedIndices = listOf(first, index)) to BorderTapOutcome.SOLVED
                        } else {
                            puzzle.copy(
                                fareSelectedIndices = emptyList(),
                                errorFlashTimer = 0.35f,
                                remainingTimeSec = (puzzle.remainingTimeSec - 1.1f).coerceAtLeast(0.1f)
                            ) to BorderTapOutcome.WRONG_INPUT
                        }
                    }
                }
            }
            BorderPuzzleType.SIGNAL_CODE -> {
                if (puzzle.isPreviewingSignal || index !in puzzle.signalSymbols.indices) {
                    puzzle to BorderTapOutcome.IGNORED
                } else {
                    val expected = puzzle.signalSequence[puzzle.signalInputProgress]
                    if (index == expected) {
                        val next = puzzle.signalInputProgress + 1
                        if (next >= puzzle.signalSequence.size) {
                            puzzle.copy(signalInputProgress = next) to BorderTapOutcome.SOLVED
                        } else {
                            puzzle.copy(signalInputProgress = next) to BorderTapOutcome.PROGRESSED
                        }
                    } else {
                        puzzle.copy(
                            signalInputProgress = 0,
                            errorFlashTimer = 0.35f,
                            remainingTimeSec = (puzzle.remainingTimeSec - 1.1f).coerceAtLeast(0.1f)
                        ) to BorderTapOutcome.WRONG_INPUT
                    }
                }
            }
        }
    }

    private fun distinctNumbers(count: Int, minVal: Int, maxVal: Int): List<Int> {
        val set = LinkedHashSet<Int>()
        while (set.size < count) {
            set.add(random.nextInt(minVal, maxVal + 1))
        }
        return set.toList()
    }
}

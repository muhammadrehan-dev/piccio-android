package com.piccio.app.core.games

import kotlin.random.Random

/**
 * Pure-Kotlin Offline 2-to-4 Player Ludo Engine + Smart AI Bots.
 * Matches the exact 52-cell outer track + safe stars + home stretch coordinate system.
 */
object OfflineLudoEngine {

    const val HUMAN_ID = "human_ludo"
    private val SAFE_OUTER_INDICES = setOf(0, 8, 13, 21, 26, 34, 39, 47)
    private val ALL_COLORS = listOf("red", "green", "yellow", "blue")

    fun startOffsetFor(color: String): Int = when (color.lowercase()) {
        "green" -> 13
        "yellow" -> 26
        "blue" -> 39
        else -> 0
    }

    data class OfflineLudoState(
        val phase: String = "lobby", // lobby | playing | finished
        val players: List<LudoPlayerDto> = emptyList(),
        val turnIndex: Int = 0,
        val lastDice: Int? = null,
        val awaitingMove: Boolean = false,
        val consecutiveSixes: Int = 0,
        val winnerId: String? = null,
        val statusText: String = "Pick your color and bots to begin",
    ) {
        val currentPlayer: LudoPlayerDto?
            get() = players.getOrNull(turnIndex)
        val isHumanTurn: Boolean
            get() = phase == "playing" && currentPlayer?.userId == HUMAN_ID
    }

    private val BOT_NAMES = listOf("Bot Leo", "Bot Maya", "Bot Kai")

    fun startMatch(humanName: String, humanColor: String, botCount: Int): OfflineLudoState {
        val chosen = humanColor.lowercase().takeIf { it in ALL_COLORS } ?: "red"
        val bots = botCount.coerceIn(1, 3)

        // Spread colors nicely across opposite corners for 2-player games (Red vs Yellow, Green vs Blue)
        val remainingColors = when (bots) {
            1 -> {
                val opp = when (chosen) {
                    "red" -> "yellow"
                    "yellow" -> "red"
                    "green" -> "blue"
                    else -> "green"
                }
                listOf(opp)
            }
            else -> ALL_COLORS.filter { it != chosen }.take(bots)
        }

        val players = mutableListOf(
            LudoPlayerDto(
                userId = HUMAN_ID,
                username = humanName.ifBlank { "You" },
                color = chosen,
                startOffset = startOffsetFor(chosen),
                tokens = listOf(-1, -1, -1, -1),
            ),
        )
        remainingColors.forEachIndexed { idx, c ->
            players.add(
                LudoPlayerDto(
                    userId = "ludo_bot_$idx",
                    username = BOT_NAMES[idx],
                    color = c,
                    startOffset = startOffsetFor(c),
                    tokens = listOf(-1, -1, -1, -1),
                ),
            )
        }

        return OfflineLudoState(
            phase = "playing",
            players = players,
            turnIndex = 0,
            lastDice = null,
            awaitingMove = false,
            consecutiveSixes = 0,
            winnerId = null,
            statusText = "Your turn — roll the dice!",
        )
    }

    fun movableTokenIndices(player: LudoPlayerDto, dice: Int): List<Int> {
        if (dice !in 1..6) return emptyList()
        return player.tokens.mapIndexedNotNull { idx, pos ->
            when {
                pos == -1 && dice == 6 -> idx
                pos in 0..55 && pos + dice <= 56 -> idx
                else -> null
            }
        }
    }

    fun rollDice(state: OfflineLudoState, rng: Random = Random, forcedValue: Int? = null): OfflineLudoState {
        if (state.phase != "playing" || state.awaitingMove) return state
        val player = state.currentPlayer ?: return state
        val dice = forcedValue?.coerceIn(1, 6) ?: rng.nextInt(1, 7)

        val nextSixes = if (dice == 6) state.consecutiveSixes + 1 else 0
        if (nextSixes >= 3) {
            val nextIdx = (state.turnIndex + 1) % state.players.size
            val nextPlayer = state.players[nextIdx]
            return state.copy(
                turnIndex = nextIdx,
                lastDice = dice,
                awaitingMove = false,
                consecutiveSixes = 0,
                statusText = "${player.username} rolled three 6s — turn forfeited! ${nextPlayer.username}'s turn",
            )
        }

        val movable = movableTokenIndices(player, dice)
        if (movable.isEmpty()) {
            val nextIdx = (state.turnIndex + 1) % state.players.size
            val nextPlayer = state.players[nextIdx]
            return state.copy(
                turnIndex = nextIdx,
                lastDice = dice,
                awaitingMove = false,
                consecutiveSixes = 0,
                statusText = "${player.username} rolled $dice (no moves) • ${nextPlayer.username}'s turn",
            )
        }

        return state.copy(
            lastDice = dice,
            awaitingMove = true,
            consecutiveSixes = nextSixes,
            statusText = if (player.userId == HUMAN_ID) {
                "You rolled $dice — tap a highlighted pawn!"
            } else {
                "${player.username} rolled $dice"
            },
        )
    }

    fun moveToken(state: OfflineLudoState, tokenIndex: Int): OfflineLudoState {
        if (state.phase != "playing" || !state.awaitingMove) return state
        val dice = state.lastDice ?: return state
        val pIdx = state.turnIndex
        val player = state.players.getOrNull(pIdx) ?: return state
        val movable = movableTokenIndices(player, dice)
        if (tokenIndex !in movable) return state

        val oldStep = player.tokens[tokenIndex]
        val newStep = if (oldStep == -1) 0 else oldStep + dice

        val updatedPlayers = state.players.toMutableList()
        val updatedTokens = player.tokens.toMutableList()
        updatedTokens[tokenIndex] = newStep
        updatedPlayers[pIdx] = player.copy(tokens = updatedTokens)

        // Check captures on non-safe outer track squares (0..50)
        var capturedSomeone = false
        var captureNote = ""
        if (newStep in 0..50) {
            val landedOuter = (player.startOffset + newStep) % 52
            if (landedOuter !in SAFE_OUTER_INDICES) {
                for (otherIdx in updatedPlayers.indices) {
                    if (otherIdx == pIdx) continue
                    val opp = updatedPlayers[otherIdx]
                    val oppTokens = opp.tokens.toMutableList()
                    var changed = false
                    for (t in oppTokens.indices) {
                        val s = oppTokens[t]
                        if (s in 0..50 && (opp.startOffset + s) % 52 == landedOuter) {
                            oppTokens[t] = -1
                            changed = true
                            capturedSomeone = true
                            captureNote = "${player.username} captured ${opp.username}!"
                        }
                    }
                    if (changed) {
                        updatedPlayers[otherIdx] = opp.copy(tokens = oppTokens)
                    }
                }
            }
        }

        // Check win (all 4 tokens at 56)
        if (updatedTokens.all { it >= 56 }) {
            return state.copy(
                phase = "finished",
                players = updatedPlayers,
                awaitingMove = false,
                winnerId = player.userId,
                statusText = "${player.username} won the Ludo match!",
            )
        }

        val reachedHome = newStep == 56
        val bonusTurn = dice == 6 || capturedSomeone || reachedHome
        val nextIdx = if (bonusTurn) pIdx else (pIdx + 1) % updatedPlayers.size
        val nextPlayer = updatedPlayers[nextIdx]
        val nextSixes = if (bonusTurn && dice == 6) state.consecutiveSixes else 0

        val status = when {
            capturedSomeone -> "$captureNote Bonus roll for ${player.username}!"
            reachedHome -> "${player.username} reached Home! Bonus roll!"
            bonusTurn -> "${player.username} rolled a 6 — bonus roll!"
            else -> "${nextPlayer.username}'s turn"
        }

        return state.copy(
            players = updatedPlayers,
            turnIndex = nextIdx,
            awaitingMove = false,
            consecutiveSixes = nextSixes,
            statusText = status,
        )
    }

    /**
     * Smart AI Token Selection for Offline Ludo Bots.
     */
    fun chooseBotToken(state: OfflineLudoState): Int? {
        val player = state.currentPlayer ?: return null
        val dice = state.lastDice ?: return null
        val movable = movableTokenIndices(player, dice)
        if (movable.isEmpty()) return null
        if (movable.size == 1) return movable.first()

        return movable.maxByOrNull { idx ->
            val oldStep = player.tokens[idx]
            val newStep = if (oldStep == -1) 0 else oldStep + dice
            var score = 0

            // 1. Reaching home (56)
            if (newStep == 56) score += 600
            // 2. Capturing an opponent on outer track
            if (newStep in 0..50) {
                val landedOuter = (player.startOffset + newStep) % 52
                if (landedOuter !in SAFE_OUTER_INDICES) {
                    val hitsEnemy = state.players.any { opp ->
                        opp.userId != player.userId && opp.tokens.any { s ->
                            s in 0..50 && (opp.startOffset + s) % 52 == landedOuter
                        }
                    }
                    if (hitsEnemy) score += 450
                } else {
                    // Landing on a safe star
                    score += 140
                }
            }
            // 3. Entering safe home stretch (51..55)
            if (oldStep <= 50 && newStep in 51..55) score += 240
            // 4. Deploying a pawn out of base on a 6
            if (oldStep == -1 && newStep == 0) score += 200
            // 5. Escaping danger (enemy within 1..6 steps behind)
            if (oldStep in 0..50) {
                val curOuter = (player.startOffset + oldStep) % 52
                if (curOuter !in SAFE_OUTER_INDICES) {
                    val threatened = state.players.any { opp ->
                        opp.userId != player.userId && opp.tokens.any { s ->
                            if (s !in 0..50) false else {
                                val oppOuter = (opp.startOffset + s) % 52
                                val dist = (curOuter - oppOuter + 52) % 52
                                dist in 1..6
                            }
                        }
                    }
                    if (threatened) score += 110
                }
            }
            // 6. Prefer advancing further pawns slightly
            score + newStep
        }
    }
}

package com.piccio.app.core.games

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-Kotlin Offline Texas Hold'em Poker Engine + 7-Card Hand Evaluator + AI Bot Opponents.
 * Zero network needed — designed for smooth offline practice on any Android device.
 */
object OfflinePokerEngine {

    const val HUMAN_ID = "human_player"
    const val STARTING_CHIPS = 20_000L
    const val SMALL_BLIND = 10L
    const val BIG_BLIND = 20L

    enum class PokerAction { FOLD, CHECK, CALL, RAISE, ALL_IN }

    enum class BotStyle { TIGHT, BALANCED, AGGRESSIVE }

    data class OfflinePokerSeat(
        val id: String,
        val name: String,
        val isHuman: Boolean,
        val style: BotStyle = BotStyle.BALANCED,
        val chips: Long = STARTING_CHIPS,
        val bet: Long = 0L,
        val totalContributed: Long = 0L,
        val folded: Boolean = false,
        val allIn: Boolean = false,
        val holeCards: List<String> = emptyList(),
        val lastActionText: String? = null,
    ) {
        fun toDto(): PokerPlayerDto = PokerPlayerDto(
            userId = id,
            username = name,
            chips = chips,
            bet = bet,
            folded = folded,
            allIn = allIn,
            holeCards = holeCards.ifEmpty { null },
        )
    }

    data class OfflinePokerState(
        val phase: String = "waiting", // waiting | preflop | flop | turn | river | showdown
        val seats: List<OfflinePokerSeat>,
        val deck: List<String> = emptyList(),
        val community: List<String> = emptyList(),
        val pot: Long = 0L,
        val currentBet: Long = 0L,
        val minRaise: Long = BIG_BLIND,
        val dealerIndex: Int = 0,
        val turnIndex: Int = -1,
        val actedIds: Set<String> = emptySet(),
        val winners: List<String> = emptyList(),
        val winningHand: String? = null,
        val handLog: List<String> = emptyList(),
    ) {
        val turnPlayer: OfflinePokerSeat?
            get() = seats.getOrNull(turnIndex)
        val humanSeat: OfflinePokerSeat
            get() = seats.first { it.isHuman }
        val isHumanTurn: Boolean
            get() = phase in listOf("preflop", "flop", "turn", "river") && turnPlayer?.isHuman == true
    }

    private val BOT_PROFILES = listOf(
        Triple("bot_alex", "Alex", BotStyle.BALANCED),
        Triple("bot_zara", "Zara", BotStyle.AGGRESSIVE),
        Triple("bot_omar", "Omar", BotStyle.TIGHT),
        Triple("bot_maya", "Maya", BotStyle.BALANCED),
        Triple("bot_leo", "Leo", BotStyle.AGGRESSIVE),
    )

    fun createTable(humanName: String, botCount: Int = 3): OfflinePokerState {
        val count = botCount.coerceIn(1, BOT_PROFILES.size)
        val seats = mutableListOf(
            OfflinePokerSeat(
                id = HUMAN_ID,
                name = humanName.ifBlank { "You" },
                isHuman = true,
                chips = STARTING_CHIPS,
            ),
        )
        BOT_PROFILES.take(count).forEach { (id, name, style) ->
            seats.add(OfflinePokerSeat(id = id, name = name, isHuman = false, style = style, chips = STARTING_CHIPS))
        }
        return OfflinePokerState(
            phase = "waiting",
            seats = seats,
            dealerIndex = 0,
            handLog = listOf("Welcome to Offline Poker! Tap Start Hand to deal."),
        )
    }

    fun rebuyHuman(state: OfflinePokerState): OfflinePokerState {
        val updated = state.seats.map { s ->
            if (s.isHuman && s.chips <= 0L) s.copy(chips = STARTING_CHIPS) else s
        }
        return state.copy(
            seats = updated,
            handLog = (state.handLog + "You rebought $STARTING_CHIPS practice chips.").takeLast(30),
        )
    }

    private fun freshDeck(rng: Random): MutableList<String> {
        val ranks = listOf("2", "3", "4", "5", "6", "7", "8", "9", "T", "J", "Q", "K", "A")
        val suits = listOf("h", "d", "c", "s")
        val deck = ArrayList<String>(52)
        for (r in ranks) for (s in suits) deck.add("$r$s")
        deck.shuffle(rng)
        return deck
    }

    fun startNewHand(state: OfflinePokerState, rng: Random = Random): OfflinePokerState {
        // Automatically top up busted bots so offline practice never stalls
        val refreshed = state.seats.map { s ->
            val baseChips = if (!s.isHuman && s.chips < BIG_BLIND) STARTING_CHIPS else s.chips
            s.copy(
                chips = baseChips,
                bet = 0L,
                totalContributed = 0L,
                folded = baseChips <= 0L,
                allIn = false,
                holeCards = emptyList(),
                lastActionText = null,
            )
        }
        val activeIndices = refreshed.indices.filter { !refreshed[it].folded }
        if (activeIndices.size < 2) {
            return state.copy(
                phase = "waiting",
                seats = refreshed,
                handLog = (state.handLog + "Rebuy chips to start the next hand.").takeLast(30),
            )
        }

        val deck = freshDeck(rng)
        val n = refreshed.size
        val nextDealer = findNextActiveIndex(refreshed, state.dealerIndex)
        val sbIdx = if (activeIndices.size == 2) nextDealer else findNextActiveIndex(refreshed, nextDealer)
        val bbIdx = findNextActiveIndex(refreshed, sbIdx)

        val dealt = refreshed.map { s ->
            if (!s.folded) {
                val c1 = deck.removeAt(0)
                val c2 = deck.removeAt(0)
                s.copy(holeCards = listOf(c1, c2))
            } else s
        }.toMutableList()

        // Post Small Blind & Big Blind
        var pot = 0L
        val sbSeat = dealt[sbIdx]
        val sbAmt = min(SMALL_BLIND, sbSeat.chips)
        dealt[sbIdx] = sbSeat.copy(
            chips = sbSeat.chips - sbAmt,
            bet = sbAmt,
            totalContributed = sbAmt,
            allIn = sbSeat.chips - sbAmt == 0L,
            lastActionText = "SB $sbAmt",
        )
        pot += sbAmt

        val bbSeat = dealt[bbIdx]
        val bbAmt = min(BIG_BLIND, bbSeat.chips)
        dealt[bbIdx] = bbSeat.copy(
            chips = bbSeat.chips - bbAmt,
            bet = bbAmt,
            totalContributed = bbAmt,
            allIn = bbSeat.chips - bbAmt == 0L,
            lastActionText = "BB $bbAmt",
        )
        pot += bbAmt

        val firstToAct = findNextCanActIndex(dealt, bbIdx)
        val log = listOf("New hand dealt • Blinds $SMALL_BLIND/$BIG_BLIND")

        val initial = OfflinePokerState(
            phase = "preflop",
            seats = dealt,
            deck = deck,
            community = emptyList(),
            pot = pot,
            currentBet = max(sbAmt, bbAmt),
            minRaise = BIG_BLIND,
            dealerIndex = nextDealer,
            turnIndex = firstToAct,
            actedIds = emptySet(),
            winners = emptyList(),
            winningHand = null,
            handLog = (state.handLog + log).takeLast(30),
        )
        return if (firstToAct < 0 || countCanAct(dealt) <= 1 && dealt.none { !it.folded && !it.allIn && it.bet < initial.currentBet }) {
            runOutToShowdown(initial)
        } else {
            initial
        }
    }

    fun applyAction(
        state: OfflinePokerState,
        action: PokerAction,
        raiseToAmount: Long = 0L,
    ): OfflinePokerState {
        if (state.phase !in listOf("preflop", "flop", "turn", "river")) return state
        val idx = state.turnIndex
        if (idx !in state.seats.indices) return state

        val seats = state.seats.toMutableList()
        val p = seats[idx]
        if (p.folded || p.allIn) return advanceTurnOrStreet(state)

        var pot = state.pot
        var currentBet = state.currentBet
        var minRaise = state.minRaise
        var acted = state.actedIds.toMutableSet()
        val toCall = max(0L, currentBet - p.bet)

        val logLine: String
        when (action) {
            PokerAction.FOLD -> {
                seats[idx] = p.copy(folded = true, lastActionText = "Fold")
                acted.add(p.id)
                logLine = "${p.name} folded"
            }

            PokerAction.CHECK -> {
                if (toCall > 0L) {
                    // Fallback to call if check requested illegally
                    val pay = min(toCall, p.chips)
                    seats[idx] = p.copy(
                        chips = p.chips - pay,
                        bet = p.bet + pay,
                        totalContributed = p.totalContributed + pay,
                        allIn = p.chips - pay == 0L,
                        lastActionText = if (p.chips - pay == 0L) "All-In" else "Call $pay",
                    )
                    pot += pay
                    acted.add(p.id)
                    logLine = "${p.name} called $pay"
                } else {
                    seats[idx] = p.copy(lastActionText = "Check")
                    acted.add(p.id)
                    logLine = "${p.name} checked"
                }
            }

            PokerAction.CALL -> {
                val pay = min(toCall, p.chips)
                seats[idx] = p.copy(
                    chips = p.chips - pay,
                    bet = p.bet + pay,
                    totalContributed = p.totalContributed + pay,
                    allIn = p.chips - pay == 0L,
                    lastActionText = if (pay == 0L) "Check" else if (p.chips - pay == 0L) "All-In" else "Call $pay",
                )
                pot += pay
                acted.add(p.id)
                logLine = if (pay == 0L) "${p.name} checked" else "${p.name} called $pay"
            }

            PokerAction.RAISE -> {
                val minTarget = max(currentBet + minRaise, BIG_BLIND)
                val targetTotal = raiseToAmount.coerceIn(minTarget, p.bet + p.chips)
                val pay = max(0L, targetTotal - p.bet).coerceAtMost(p.chips)
                val newBet = p.bet + pay
                val raiseDelta = newBet - currentBet
                if (raiseDelta > 0L) {
                    minRaise = max(minRaise, raiseDelta)
                    currentBet = newBet
                    acted = mutableSetOf(p.id) // Everyone else must respond to the raise
                } else {
                    acted.add(p.id)
                }
                seats[idx] = p.copy(
                    chips = p.chips - pay,
                    bet = newBet,
                    totalContributed = p.totalContributed + pay,
                    allIn = p.chips - pay == 0L,
                    lastActionText = if (p.chips - pay == 0L) "All-In $newBet" else "Raise $newBet",
                )
                pot += pay
                logLine = "${p.name} raised to $newBet"
            }

            PokerAction.ALL_IN -> {
                val pay = p.chips
                val newBet = p.bet + pay
                if (newBet > currentBet) {
                    val raiseDelta = newBet - currentBet
                    minRaise = max(minRaise, raiseDelta)
                    currentBet = newBet
                    acted = mutableSetOf(p.id)
                } else {
                    acted.add(p.id)
                }
                seats[idx] = p.copy(
                    chips = 0L,
                    bet = newBet,
                    totalContributed = p.totalContributed + pay,
                    allIn = true,
                    lastActionText = "All-In",
                )
                pot += pay
                logLine = "${p.name} went All-In ($newBet)!"
            }
        }

        val updated = state.copy(
            seats = seats,
            pot = pot,
            currentBet = currentBet,
            minRaise = minRaise,
            actedIds = acted,
            handLog = (state.handLog + logLine).takeLast(30),
        )
        return advanceTurnOrStreet(updated)
    }

    private fun advanceTurnOrStreet(state: OfflinePokerState): OfflinePokerState {
        val alive = state.seats.filter { !it.folded }
        if (alive.size == 1) {
            val sole = alive.first()
            val awarded = state.seats.map { s ->
                if (s.id == sole.id) s.copy(chips = s.chips + state.pot, bet = 0L) else s.copy(bet = 0L)
            }
            return state.copy(
                phase = "showdown",
                seats = awarded,
                pot = state.pot,
                currentBet = 0L,
                turnIndex = -1,
                winners = listOf(sole.id),
                winningHand = "Opponents folded",
                handLog = (state.handLog + "${sole.name} won ${state.pot} chips!").takeLast(30),
            )
        }

        val activeCanAct = state.seats.filter { !it.folded && !it.allIn }
        val roundDone = activeCanAct.all { it.id in state.actedIds && it.bet == state.currentBet }

        if (!roundDone) {
            val nextTurn = findNextNeedActionIndex(state.seats, state.turnIndex, state.currentBet, state.actedIds)
            if (nextTurn >= 0) return state.copy(turnIndex = nextTurn)
        }

        // Street finished -> move to next street or showdown
        val resetBets = state.seats.map { it.copy(bet = 0L, lastActionText = if (it.folded) "Fold" else null) }
        val deck = state.deck.toMutableList()
        val comm = state.community.toMutableList()

        val nextPhase = when (state.phase) {
            "preflop" -> {
                repeat(3) { if (deck.isNotEmpty()) comm.add(deck.removeAt(0)) }
                "flop"
            }
            "flop" -> {
                if (deck.isNotEmpty()) comm.add(deck.removeAt(0))
                "turn"
            }
            "turn" -> {
                if (deck.isNotEmpty()) comm.add(deck.removeAt(0))
                "river"
            }
            else -> return resolveShowdown(state.copy(seats = resetBets))
        }

        val nextStreetState = state.copy(
            phase = nextPhase,
            seats = resetBets,
            deck = deck,
            community = comm,
            currentBet = 0L,
            minRaise = BIG_BLIND,
            actedIds = emptySet(),
            handLog = (state.handLog + "--- ${nextPhase.uppercase()} ---").takeLast(30),
        )

        // If fewer than 2 players can still make betting decisions, run out board to showdown
        if (countCanAct(resetBets) < 2) {
            return runOutToShowdown(nextStreetState)
        }

        val firstPostFlop = findNextCanActIndex(resetBets, state.dealerIndex)
        return nextStreetState.copy(turnIndex = firstPostFlop)
    }

    private fun runOutToShowdown(state: OfflinePokerState): OfflinePokerState {
        val deck = state.deck.toMutableList()
        val comm = state.community.toMutableList()
        while (comm.size < 5 && deck.isNotEmpty()) {
            comm.add(deck.removeAt(0))
        }
        val cleanSeats = state.seats.map { it.copy(bet = 0L) }
        return resolveShowdown(state.copy(seats = cleanSeats, deck = deck, community = comm))
    }

    private fun resolveShowdown(state: OfflinePokerState): OfflinePokerState {
        val contenders = state.seats.filter { !it.folded }
        val evaluated = contenders.map { seat ->
            seat to evaluateBest5(seat.holeCards + state.community)
        }
        val bestScore = evaluated.maxOfOrNull { it.second.score } ?: 0L
        val winnerPairs = evaluated.filter { it.second.score == bestScore }
        val winnerIds = winnerPairs.map { it.first.id }
        val bestLabel = winnerPairs.firstOrNull()?.second?.label ?: "High Card"

        val share = if (winnerIds.isNotEmpty()) state.pot / winnerIds.size else 0L
        val remainder = if (winnerIds.isNotEmpty()) state.pot % winnerIds.size else 0L
        val finalSeats = state.seats.map { s ->
            val wIdx = winnerIds.indexOf(s.id)
            if (wIdx >= 0) {
                s.copy(chips = s.chips + share + if (wIdx == 0) remainder else 0L, bet = 0L)
            } else {
                s.copy(bet = 0L)
            }
        }
        val winnerNames = winnerPairs.joinToString(", ") { it.first.name }
        return state.copy(
            phase = "showdown",
            seats = finalSeats,
            currentBet = 0L,
            turnIndex = -1,
            winners = winnerIds,
            winningHand = bestLabel,
            handLog = (state.handLog + "$winnerNames won ${state.pot} with $bestLabel!").takeLast(30),
        )
    }

    // =========================================================================
    // SMART AI POKER BOT DECISION ENGINE
    // =========================================================================

    fun chooseBotDecision(state: OfflinePokerState, rng: Random = Random): Pair<PokerAction, Long> {
        val bot = state.turnPlayer ?: return PokerAction.CHECK to 0L
        val toCall = max(0L, state.currentBet - bot.bet)
        val strength = estimateHandStrength(bot.holeCards, state.community)
        val styleBoost = when (bot.style) {
            BotStyle.TIGHT -> -0.07
            BotStyle.BALANCED -> 0.0
            BotStyle.AGGRESSIVE -> 0.08
        }
        val effective = (strength + styleBoost + rng.nextDouble(-0.08, 0.08)).coerceIn(0.0, 1.0)
        val potRatio = if (state.pot + toCall > 0L) toCall.toDouble() / (state.pot + toCall).toDouble() else 0.0

        // Free check?
        if (toCall == 0L) {
            return when {
                effective >= 0.72 && bot.chips > state.minRaise -> {
                    val raiseAmt = (state.pot / 2L).coerceAtLeast(BIG_BLIND * 2).coerceAtMost(bot.chips)
                    PokerAction.RAISE to (bot.bet + raiseAmt)
                }
                effective >= 0.56 && rng.nextDouble() < 0.35 && bot.chips > BIG_BLIND -> {
                    PokerAction.RAISE to (bot.bet + BIG_BLIND * 2)
                }
                else -> PokerAction.CHECK to 0L
            }
        }

        // Facing a bet
        return when {
            effective >= 0.84 && bot.chips > toCall + state.minRaise && rng.nextDouble() < 0.65 -> {
                val target = (state.currentBet + max(state.minRaise, state.pot / 2L)).coerceAtMost(bot.bet + bot.chips)
                PokerAction.RAISE to target
            }
            effective >= 0.45 || (effective >= potRatio * 0.85 && toCall <= bot.chips / 3L) -> {
                if (toCall >= bot.chips) PokerAction.ALL_IN to 0L else PokerAction.CALL to 0L
            }
            toCall <= BIG_BLIND && effective >= 0.28 -> PokerAction.CALL to 0L
            else -> PokerAction.FOLD to 0L
        }
    }

    private fun estimateHandStrength(hole: List<String>, community: List<String>): Double {
        if (hole.size < 2) return 0.35
        if (community.isEmpty()) {
            val r1 = rankValue(hole[0])
            val r2 = rankValue(hole[1])
            val high = max(r1, r2)
            val low = min(r1, r2)
            val suited = hole[0].last() == hole[1].last()
            val pair = r1 == r2
            return when {
                pair && high >= 11 -> 0.90
                pair && high >= 7 -> 0.74
                pair -> 0.62
                high == 14 && low >= 12 -> 0.84
                high == 14 && (low >= 10 || suited) -> 0.70
                high >= 12 && low >= 10 -> 0.65
                suited && high - low <= 2 && high >= 7 -> 0.56
                high >= 12 -> 0.48
                else -> 0.30
            }
        }
        val eval = evaluateBest5(hole + community)
        return when (eval.category) {
            9, 8 -> 0.99
            7 -> 0.96
            6 -> 0.92
            5 -> 0.86
            4 -> 0.82
            3 -> 0.76
            2 -> 0.68
            1 -> if (eval.primaryRank >= 11) 0.58 else 0.46
            else -> 0.24
        }
    }

    // =========================================================================
    // EXACT 5-TO-7 CARD TEXAS HOLD'EM HAND EVALUATOR
    // =========================================================================

    data class HandRank(
        val category: Int,    // 0..9
        val primaryRank: Int, // 2..14
        val score: Long,
        val label: String,
    )

    fun evaluateBest5(cards: List<String>): HandRank {
        if (cards.size < 5) {
            val hi = cards.maxOfOrNull { rankValue(it) } ?: 2
            return HandRank(0, hi, hi.toLong(), "High Card")
        }
        var best: HandRank? = null
        val n = cards.size
        val picked = ArrayList<String>(5)
        for (a in 0 until n - 4) {
            for (b in a + 1 until n - 3) {
                for (c in b + 1 until n - 2) {
                    for (d in c + 1 until n - 1) {
                        for (e in d + 1 until n) {
                            picked.clear()
                            picked.add(cards[a])
                            picked.add(cards[b])
                            picked.add(cards[c])
                            picked.add(cards[d])
                            picked.add(cards[e])
                            val r = evaluate5(picked)
                            if (best == null || r.score > best.score) best = r
                        }
                    }
                }
            }
        }
        return best ?: HandRank(0, 2, 0L, "High Card")
    }

    private fun evaluate5(cards: List<String>): HandRank {
        val ranks = cards.map { rankValue(it) }.sortedDescending()
        val suits = cards.map { it.last().lowercaseChar() }
        val isFlush = suits.all { it == suits[0] }

        // Check Straight (including Ace-low A-5-4-3-2)
        val distinct = ranks.distinct()
        var straightHigh = -1
        if (distinct.size == 5) {
            if (distinct[0] - distinct[4] == 4) {
                straightHigh = distinct[0]
            } else if (distinct == listOf(14, 5, 4, 3, 2)) {
                straightHigh = 5
            }
        }
        val isStraight = straightHigh > 0

        // Group counts sorted by (count desc, rank desc)
        val groups = ranks.groupingBy { it }.eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key })

        fun pack(cat: Int, kickers: List<Int>): Long {
            var s = cat.toLong()
            for (i in 0 until 5) {
                s = (s shl 4) or (kickers.getOrElse(i) { 0 }.toLong() and 0xF)
            }
            return s
        }

        return when {
            isFlush && isStraight && straightHigh == 14 ->
                HandRank(9, 14, pack(9, listOf(14)), "Royal Flush")
            isFlush && isStraight ->
                HandRank(8, straightHigh, pack(8, listOf(straightHigh)), "Straight Flush")
            groups[0].value == 4 ->
                HandRank(7, groups[0].key, pack(7, listOf(groups[0].key, groups[1].key)), "Four of a Kind")
            groups[0].value == 3 && groups[1].value == 2 ->
                HandRank(6, groups[0].key, pack(6, listOf(groups[0].key, groups[1].key)), "Full House")
            isFlush ->
                HandRank(5, ranks[0], pack(5, ranks), "Flush")
            isStraight ->
                HandRank(4, straightHigh, pack(4, listOf(straightHigh)), "Straight")
            groups[0].value == 3 -> {
                val kickers = listOf(groups[0].key) + groups.drop(1).map { it.key }
                HandRank(3, groups[0].key, pack(3, kickers), "Three of a Kind")
            }
            groups[0].value == 2 && groups[1].value == 2 -> {
                val kickers = listOf(groups[0].key, groups[1].key, groups[2].key)
                HandRank(2, groups[0].key, pack(2, kickers), "Two Pair")
            }
            groups[0].value == 2 -> {
                val kickers = listOf(groups[0].key) + groups.drop(1).map { it.key }
                HandRank(1, groups[0].key, pack(1, kickers), "One Pair")
            }
            else ->
                HandRank(0, ranks[0], pack(0, ranks), "High Card")
        }
    }

    private fun rankValue(card: String): Int = when (card.firstOrNull()?.uppercaseChar()) {
        'A' -> 14
        'K' -> 13
        'Q' -> 12
        'J' -> 11
        'T' -> 10
        '9' -> 9
        '8' -> 8
        '7' -> 7
        '6' -> 6
        '5' -> 5
        '4' -> 4
        '3' -> 3
        '2' -> 2
        else -> 2
    }

    private fun findNextActiveIndex(seats: List<OfflinePokerSeat>, from: Int): Int {
        val n = seats.size
        for (step in 1..n) {
            val i = (from + step) % n
            if (!seats[i].folded) return i
        }
        return -1
    }

    private fun findNextCanActIndex(seats: List<OfflinePokerSeat>, from: Int): Int {
        val n = seats.size
        for (step in 1..n) {
            val i = (from + step) % n
            if (!seats[i].folded && !seats[i].allIn) return i
        }
        return -1
    }

    private fun findNextNeedActionIndex(
        seats: List<OfflinePokerSeat>,
        from: Int,
        currentBet: Long,
        actedIds: Set<String>,
    ): Int {
        val n = seats.size
        for (step in 1..n) {
            val i = (from + step) % n
            val s = seats[i]
            if (!s.folded && !s.allIn && (s.id !in actedIds || s.bet < currentBet)) return i
        }
        return -1
    }

    private fun countCanAct(seats: List<OfflinePokerSeat>): Int = seats.count { !it.folded && !it.allIn }
}

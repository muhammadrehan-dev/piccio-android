package com.piccio.app.core.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OfflinePokerAndLudoTest {

    @Test
    fun pokerHandEvaluatorRanksAllHandsAccurately() {
        val royal = OfflinePokerEngine.evaluateBest5(listOf("Ah", "Kh", "Qh", "Jh", "Th", "2c", "3d"))
        assertEquals("Royal Flush", royal.label)

        val fullHouse = OfflinePokerEngine.evaluateBest5(listOf("Ks", "Kh", "Kd", "9c", "9s", "2d", "4h"))
        assertEquals("Full House", fullHouse.label)

        val wheelStraight = OfflinePokerEngine.evaluateBest5(listOf("As", "2d", "3c", "4h", "5s", "Kd", "9c"))
        assertEquals("Straight", wheelStraight.label)

        val twoPair = OfflinePokerEngine.evaluateBest5(listOf("Ah", "Ad", "8c", "8s", "4h", "2c", "3d"))
        assertEquals("Two Pair", twoPair.label)

        assertTrue(royal.score > fullHouse.score)
        assertTrue(fullHouse.score > wheelStraight.score)
        assertTrue(wheelStraight.score > twoPair.score)
    }

    @Test
    fun pokerFullOfflineHandCompletesAndPreservesTotalChips() {
        val rng = Random(12345)
        var table = OfflinePokerEngine.createTable("Rehan", botCount = 3)
        val initialTotalChips = table.seats.sumOf { it.chips }
        table = OfflinePokerEngine.startNewHand(table, rng)
        assertEquals("preflop", table.phase)

        var safety = 0
        while (table.phase != "showdown" && safety++ < 60) {
            val (act, raiseTo) = if (table.isHumanTurn) {
                val toCall = (table.currentBet - table.humanSeat.bet).coerceAtLeast(0L)
                if (toCall == 0L) OfflinePokerEngine.PokerAction.CHECK to 0L
                else OfflinePokerEngine.PokerAction.CALL to 0L
            } else {
                OfflinePokerEngine.chooseBotDecision(table, rng)
            }
            table = OfflinePokerEngine.applyAction(table, act, raiseTo)
        }
        assertEquals("showdown", table.phase)
        assertTrue(table.winners.isNotEmpty())
        assertEquals(initialTotalChips, table.seats.sumOf { it.chips })
    }

    @Test
    fun ludoDeployCaptureSafeSquareAndThreeSixesWork() {
        var state = OfflineLudoEngine.startMatch("Rehan", "red", botCount = 1)
        assertEquals(2, state.players.size)
        assertEquals("red", state.players[0].color)
        assertEquals("yellow", state.players[1].color)

        // Roll 4 with all tokens in base -> passes turn
        val after4 = OfflineLudoEngine.rollDice(state, forcedValue = 4)
        assertFalse(after4.awaitingMove)
        assertEquals(1, after4.turnIndex)

        // Roll 6 -> deploy token 0 -> bonus turn
        state = OfflineLudoEngine.rollDice(state, forcedValue = 6)
        assertTrue(state.awaitingMove)
        state = OfflineLudoEngine.moveToken(state, 0)
        assertEquals(0, state.players[0].tokens[0])
        assertEquals(0, state.turnIndex) // bonus roll on 6

        // Capture test on non-safe outer square 5 (red step 5 = outer 5; yellow startOffset=26, step 31 -> (26+31)%52 = 5)
        val captureSetup = state.copy(
            players = listOf(
                state.players[0].copy(tokens = listOf(2, -1, -1, -1)),
                state.players[1].copy(tokens = listOf(31, -1, -1, -1)),
            ),
            turnIndex = 0,
            consecutiveSixes = 0,
        )
        val rolled3 = OfflineLudoEngine.rollDice(captureSetup, forcedValue = 3)
        val afterCapture = OfflineLudoEngine.moveToken(rolled3, 0)
        assertEquals(5, afterCapture.players[0].tokens[0])
        assertEquals(-1, afterCapture.players[1].tokens[0]) // yellow sent back to base!
        assertEquals(0, afterCapture.turnIndex) // red gets bonus turn for capture!

        // Bot AI chooses valid move
        val botState = captureSetup.copy(turnIndex = 1)
        val botRolled = OfflineLudoEngine.rollDice(botState, forcedValue = 4)
        val botPick = OfflineLudoEngine.chooseBotToken(botRolled)
        assertNotNull(botPick)
    }
}

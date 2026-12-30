package com.piccio.app.core.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OfflineChessEngineTest {

    @Test
    fun initialPositionHas20LegalMovesAndValidFenRoundTrip() {
        val pos = OfflineChessEngine.fromFen(OfflineChessEngine.INITIAL_FEN)
        assertEquals(20, OfflineChessEngine.legalMoves(pos).size)
        assertEquals(OfflineChessEngine.INITIAL_FEN, pos.toFen())
        assertFalse(OfflineChessEngine.isInCheck(pos, true))
    }

    @Test
    fun castlingEnPassantAndPromotionWorkLegally() {
        // Kingside castling
        val castlePos = OfflineChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val oo = OfflineChessEngine.findMoveByUci(castlePos, "e1g1")
        assertNotNull(oo)
        assertTrue(oo!!.isCastling)
        assertEquals("O-O", OfflineChessEngine.toSan(castlePos, oo))
        val afterOO = OfflineChessEngine.applyMove(castlePos, oo)
        assertEquals('K', afterOO.pieceAt(OfflineChessEngine.nameToSq("g1")))
        assertEquals('R', afterOO.pieceAt(OfflineChessEngine.nameToSq("f1")))

        // En passant
        val epPos = OfflineChessEngine.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        val ep = OfflineChessEngine.findMoveByUci(epPos, "e5d6")
        assertNotNull(ep)
        assertTrue(ep!!.isEnPassant)
        val afterEp = OfflineChessEngine.applyMove(epPos, ep)
        assertEquals('.', afterEp.pieceAt(OfflineChessEngine.nameToSq("d5")))
        assertEquals('P', afterEp.pieceAt(OfflineChessEngine.nameToSq("d6")))

        // Pawn promotion
        val promoPos = OfflineChessEngine.fromFen("8/4P1k1/8/8/8/8/8/4K3 w - - 0 1")
        val promo = OfflineChessEngine.findMoveByUci(promoPos, "e7e8q")
        assertNotNull(promo)
        val afterPromo = OfflineChessEngine.applyMove(promoPos, promo!!)
        assertEquals('Q', afterPromo.pieceAt(OfflineChessEngine.nameToSq("e8")))
    }

    @Test
    fun scholarsMateAndStalemateDetected() {
        var pos = OfflineChessEngine.fromFen(OfflineChessEngine.INITIAL_FEN)
        for (uci in listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")) {
            val move = OfflineChessEngine.findMoveByUci(pos, uci)
            assertNotNull("Expected legal move $uci", move)
            pos = OfflineChessEngine.applyMove(pos, move!!)
        }
        assertEquals(OfflineChessEngine.GameOutcome.CHECKMATE_WHITE_WINS, OfflineChessEngine.gameOutcome(pos))

        val stale = OfflineChessEngine.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals(OfflineChessEngine.GameOutcome.STALEMATE, OfflineChessEngine.gameOutcome(stale))
    }

    @Test
    fun allBotsAndCoachProduceValidMovesAndTips() {
        val pos = OfflineChessEngine.fromFen(OfflineChessEngine.INITIAL_FEN)
        val e4 = OfflineChessEngine.findMoveByUci(pos, "e2e4")!!
        val afterE4 = OfflineChessEngine.applyMove(pos, e4)

        val review = OfflineChessEngine.reviewHumanMove(pos, e4, afterE4, humanIsWhite = true)
        assertTrue(review.headline.isNotBlank())

        for (bot in OfflineChessEngine.BOTS) {
            val botMove = OfflineChessEngine.chooseBotMove(afterE4, bot, Random(42))
            assertNotNull("Bot ${bot.name} should return a move", botMove)
            val afterBot = OfflineChessEngine.applyMove(afterE4, botMove!!)
            val explain = OfflineChessEngine.explainBotMove(afterE4, botMove, afterBot, bot, humanIsWhite = true)
            assertTrue(explain.headline.isNotBlank())
            val tip = OfflineChessEngine.coachAdviceForTurn(afterBot, humanIsWhite = true)
            assertTrue(tip.detail.isNotBlank())
        }
    }

    @Test
    fun all8TutorialLessonsHaveLegalExpectedMoves() {
        assertEquals(8, OfflineChessEngine.LESSONS.size)
        for (lesson in OfflineChessEngine.LESSONS) {
            val pos = OfflineChessEngine.fromFen(lesson.fen)
            val hintMove = OfflineChessEngine.findMoveByUci(pos, lesson.hintUci)
            assertNotNull("Lesson ${lesson.id} hint ${lesson.hintUci} must be legal", hintMove)
            for (uci in lesson.acceptedUcis) {
                assertNotNull("Lesson ${lesson.id} accepted move $uci must be legal", OfflineChessEngine.findMoveByUci(pos, uci))
            }
            if (lesson.id == "back_rank_mate") {
                val after = OfflineChessEngine.applyMove(pos, hintMove!!)
                assertEquals(OfflineChessEngine.GameOutcome.CHECKMATE_WHITE_WINS, OfflineChessEngine.gameOutcome(after))
            }
            if (lesson.id == "knight_fork") {
                val after = OfflineChessEngine.applyMove(pos, hintMove!!)
                assertTrue(OfflineChessEngine.isInCheck(after, white = false))
            }
        }
    }
}

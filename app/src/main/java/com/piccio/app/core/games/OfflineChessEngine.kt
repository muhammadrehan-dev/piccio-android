package com.piccio.app.core.games

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Complete pure-Kotlin FIDE Chess Engine, Offline Bot AI (4 difficulty personalities),
 * Friendly Chess.com-style Coach commentator, and Interactive Playable Tutorials.
 *
 * Indexing: sq = rankRow * 8 + fileCol, where rankRow 0 = Rank 8 (top), rankRow 7 = Rank 1 (bottom),
 * fileCol 0 = 'a', fileCol 7 = 'h'.
 */
object OfflineChessEngine {

    const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    const val CASTLE_WK = 1
    const val CASTLE_WQ = 2
    const val CASTLE_BK = 4
    const val CASTLE_BQ = 8

    data class ChessMove(
        val from: Int,
        val to: Int,
        val promotion: Char? = null, // lowercase: 'q', 'r', 'b', 'n'
        val isEnPassant: Boolean = false,
        val isCastling: Boolean = false,
        val captured: Char = '.',
    ) {
        val uci: String
            get() = buildString {
                append(sqToName(from))
                append(sqToName(to))
                if (promotion != null) append(promotion.lowercaseChar())
            }
    }

    enum class GameOutcome(val label: String, val isOver: Boolean) {
        ACTIVE("Active", false),
        CHECKMATE_WHITE_WINS("Checkmate • White wins", true),
        CHECKMATE_BLACK_WINS("Checkmate • Black wins", true),
        STALEMATE("Draw by Stalemate", true),
        DRAW_INSUFFICIENT("Draw • Insufficient Material", true),
        DRAW_50_MOVE("Draw • 50-Move Rule", true),
    }

    data class ChessPosition(
        val board: CharArray,
        val whiteToMove: Boolean = true,
        val castlingRights: Int = CASTLE_WK or CASTLE_WQ or CASTLE_BK or CASTLE_BQ,
        val enPassantSq: Int = -1,
        val halfMoveClock: Int = 0,
        val fullMoveNumber: Int = 1,
    ) {
        fun pieceAt(sq: Int): Char = if (sq in 0..63) board[sq] else '.'

        fun toFen(): String {
            val sb = StringBuilder()
            for (r in 0..7) {
                var empty = 0
                for (c in 0..7) {
                    val p = board[r * 8 + c]
                    if (p == '.') {
                        empty++
                    } else {
                        if (empty > 0) {
                            sb.append(empty)
                            empty = 0
                        }
                        sb.append(p)
                    }
                }
                if (empty > 0) sb.append(empty)
                if (r < 7) sb.append('/')
            }
            sb.append(if (whiteToMove) " w " else " b ")
            val castle = buildString {
                if ((castlingRights and CASTLE_WK) != 0) append('K')
                if ((castlingRights and CASTLE_WQ) != 0) append('Q')
                if ((castlingRights and CASTLE_BK) != 0) append('k')
                if ((castlingRights and CASTLE_BQ) != 0) append('q')
            }
            sb.append(castle.ifEmpty { "-" })
            sb.append(' ')
            sb.append(if (enPassantSq in 0..63) sqToName(enPassantSq) else "-")
            sb.append(' ')
            sb.append(halfMoveClock)
            sb.append(' ')
            sb.append(fullMoveNumber)
            return sb.toString()
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ChessPosition) return false
            return board.contentEquals(other.board) &&
                whiteToMove == other.whiteToMove &&
                castlingRights == other.castlingRights &&
                enPassantSq == other.enPassantSq
        }

        override fun hashCode(): Int {
            var h = board.contentHashCode()
            h = 31 * h + whiteToMove.hashCode()
            h = 31 * h + castlingRights
            h = 31 * h + enPassantSq
            return h
        }
    }

    fun fromFen(fen: String?): ChessPosition {
        val clean = fen?.trim().takeUnless { it.isNullOrBlank() } ?: INITIAL_FEN
        val parts = clean.split(Regex("\\s+"))
        val board = CharArray(64) { '.' }
        val rows = parts[0].split('/')
        for (r in 0 until min(8, rows.size)) {
            var c = 0
            for (ch in rows[r]) {
                if (c >= 8) break
                if (ch.isDigit()) {
                    c += ch.digitToInt()
                } else {
                    board[r * 8 + c] = ch
                    c++
                }
            }
        }
        val whiteToMove = parts.getOrNull(1)?.lowercase() != "b"
        val castleStr = parts.getOrNull(2).orEmpty()
        var cr = 0
        if ('K' in castleStr) cr = cr or CASTLE_WK
        if ('Q' in castleStr) cr = cr or CASTLE_WQ
        if ('k' in castleStr) cr = cr or CASTLE_BK
        if ('q' in castleStr) cr = cr or CASTLE_BQ
        val ep = parts.getOrNull(3)?.let { if (it.length == 2) nameToSq(it) else -1 } ?: -1
        val half = parts.getOrNull(4)?.toIntOrNull() ?: 0
        val full = parts.getOrNull(5)?.toIntOrNull() ?: 1
        return ChessPosition(board, whiteToMove, cr, ep, half, full)
    }

    fun sqToName(sq: Int): String {
        val r = sq / 8
        val c = sq % 8
        return "${'a' + c}${8 - r}"
    }

    fun nameToSq(name: String): Int {
        if (name.length < 2) return -1
        val c = name[0].lowercaseChar() - 'a'
        val rank = name[1].digitToIntOrNull() ?: return -1
        val r = 8 - rank
        return if (r in 0..7 && c in 0..7) r * 8 + c else -1
    }

    fun isWhitePiece(p: Char): Boolean = p in 'A'..'Z'
    fun isBlackPiece(p: Char): Boolean = p in 'a'..'z'
    fun isOwnPiece(p: Char, white: Boolean): Boolean = if (white) isWhitePiece(p) else isBlackPiece(p)
    fun isEnemyPiece(p: Char, white: Boolean): Boolean = if (white) isBlackPiece(p) else isWhitePiece(p)

    fun pieceValue(p: Char): Int = when (p.lowercaseChar()) {
        'p' -> 100
        'n' -> 320
        'b' -> 330
        'r' -> 500
        'q' -> 900
        'k' -> 20000
        else -> 0
    }

    fun piecePoints(p: Char): Int = when (p.lowercaseChar()) {
        'p' -> 1
        'n', 'b' -> 3
        'r' -> 5
        'q' -> 9
        else -> 0
    }

    fun pieceName(p: Char): String = when (p.lowercaseChar()) {
        'p' -> "Pawn"
        'n' -> "Knight"
        'b' -> "Bishop"
        'r' -> "Rook"
        'q' -> "Queen"
        'k' -> "King"
        else -> "Piece"
    }

    fun findKing(board: CharArray, white: Boolean): Int {
        val target = if (white) 'K' else 'k'
        for (i in 0..63) {
            if (board[i] == target) return i
        }
        return -1
    }

    private val KNIGHT_OFFSETS = arrayOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1,
    )
    private val BISHOP_DIRS = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val ROOK_DIRS = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val ALL_DIRS = arrayOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1, 0 to 1,
        1 to -1, 1 to 0, 1 to 1,
    )

    fun isSquareAttacked(board: CharArray, sq: Int, byWhite: Boolean): Boolean {
        val r = sq / 8
        val c = sq % 8

        // Pawn attacks
        val pawnRow = if (byWhite) r + 1 else r - 1
        val pawnChar = if (byWhite) 'P' else 'p'
        if (pawnRow in 0..7) {
            if (c - 1 >= 0 && board[pawnRow * 8 + c - 1] == pawnChar) return true
            if (c + 1 <= 7 && board[pawnRow * 8 + c + 1] == pawnChar) return true
        }

        // Knight attacks
        val knightChar = if (byWhite) 'N' else 'n'
        for ((dr, dc) in KNIGHT_OFFSETS) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == knightChar) return true
        }

        // King attacks
        val kingChar = if (byWhite) 'K' else 'k'
        for ((dr, dc) in ALL_DIRS) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == kingChar) return true
        }

        // Bishop / Queen diagonal rays
        val bishopChar = if (byWhite) 'B' else 'b'
        val queenChar = if (byWhite) 'Q' else 'q'
        for ((dr, dc) in BISHOP_DIRS) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr * 8 + nc]
                if (p != '.') {
                    if (p == bishopChar || p == queenChar) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }

        // Rook / Queen orthogonal rays
        val rookChar = if (byWhite) 'R' else 'r'
        for ((dr, dc) in ROOK_DIRS) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr * 8 + nc]
                if (p != '.') {
                    if (p == rookChar || p == queenChar) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }

        return false
    }

    fun isInCheck(pos: ChessPosition, white: Boolean = pos.whiteToMove): Boolean {
        val kSq = findKing(pos.board, white)
        return kSq >= 0 && isSquareAttacked(pos.board, kSq, !white)
    }

    fun applyMove(pos: ChessPosition, move: ChessMove): ChessPosition {
        val next = pos.board.copyOf()
        val moving = next[move.from]
        val capturedPiece = if (move.isEnPassant) {
            val epCapSq = (move.from / 8) * 8 + (move.to % 8)
            val cp = next[epCapSq]
            next[epCapSq] = '.'
            cp
        } else {
            next[move.to]
        }

        next[move.from] = '.'
        next[move.to] = if (move.promotion != null) {
            if (pos.whiteToMove) move.promotion.uppercaseChar() else move.promotion.lowercaseChar()
        } else {
            moving
        }

        // Castling rook shift
        if (move.isCastling) {
            when (move.to) {
                62 -> { // White O-O: h1 -> f1
                    next[63] = '.'
                    next[61] = 'R'
                }
                58 -> { // White O-O-O: a1 -> d1
                    next[56] = '.'
                    next[59] = 'R'
                }
                6 -> { // Black O-O: h8 -> f8
                    next[7] = '.'
                    next[5] = 'r'
                }
                2 -> { // Black O-O-O: a8 -> d8
                    next[0] = '.'
                    next[3] = 'r'
                }
            }
        }

        // Update castling rights
        var cr = pos.castlingRights
        if (move.from == 60 || move.to == 60) cr = cr and (CASTLE_WK or CASTLE_WQ).inv()
        if (move.from == 63 || move.to == 63) cr = cr and CASTLE_WK.inv()
        if (move.from == 56 || move.to == 56) cr = cr and CASTLE_WQ.inv()
        if (move.from == 4 || move.to == 4) cr = cr and (CASTLE_BK or CASTLE_BQ).inv()
        if (move.from == 7 || move.to == 7) cr = cr and CASTLE_BK.inv()
        if (move.from == 0 || move.to == 0) cr = cr and CASTLE_BQ.inv()

        // Update en passant square
        val newEp = if (moving.lowercaseChar() == 'p' && abs(move.from / 8 - move.to / 8) == 2) {
            ((move.from / 8 + move.to / 8) / 2) * 8 + (move.from % 8)
        } else {
            -1
        }

        val resetHalf = moving.lowercaseChar() == 'p' || capturedPiece != '.'
        val nextHalf = if (resetHalf) 0 else pos.halfMoveClock + 1
        val nextFull = if (pos.whiteToMove) pos.fullMoveNumber else pos.fullMoveNumber + 1

        return ChessPosition(
            board = next,
            whiteToMove = !pos.whiteToMove,
            castlingRights = cr,
            enPassantSq = newEp,
            halfMoveClock = nextHalf,
            fullMoveNumber = nextFull,
        )
    }

    fun legalMoves(pos: ChessPosition): List<ChessMove> {
        val pseudo = generatePseudoLegalMoves(pos)
        val legal = ArrayList<ChessMove>(pseudo.size)
        val moverWhite = pos.whiteToMove
        for (m in pseudo) {
            val next = applyMove(pos, m)
            if (!isInCheck(next, moverWhite)) {
                legal.add(m)
            }
        }
        return legal
    }

    fun legalMovesFrom(pos: ChessPosition, fromSq: Int): List<ChessMove> {
        if (fromSq !in 0..63) return emptyList()
        if (!isOwnPiece(pos.board[fromSq], pos.whiteToMove)) return emptyList()
        return legalMoves(pos).filter { it.from == fromSq }
    }

    fun findMoveByUci(pos: ChessPosition, uci: String): ChessMove? {
        val lower = uci.trim().lowercase()
        return legalMoves(pos).firstOrNull { it.uci == lower }
    }

    private fun generatePseudoLegalMoves(pos: ChessPosition): List<ChessMove> {
        val moves = ArrayList<ChessMove>(40)
        val white = pos.whiteToMove
        val board = pos.board

        for (sq in 0..63) {
            val p = board[sq]
            if (!isOwnPiece(p, white)) continue
            val r = sq / 8
            val c = sq % 8

            when (p.lowercaseChar()) {
                'p' -> {
                    val dir = if (white) -1 else 1
                    val startRow = if (white) 6 else 1
                    val promoRow = if (white) 0 else 7

                    // Forward 1
                    val r1 = r + dir
                    if (r1 in 0..7) {
                        val to1 = r1 * 8 + c
                        if (board[to1] == '.') {
                            if (r1 == promoRow) {
                                for (pr in charArrayOf('q', 'r', 'b', 'n')) {
                                    moves.add(ChessMove(sq, to1, promotion = pr))
                                }
                            } else {
                                moves.add(ChessMove(sq, to1))
                                // Forward 2 from start rank
                                if (r == startRow) {
                                    val to2 = (r + dir * 2) * 8 + c
                                    if (board[to2] == '.') {
                                        moves.add(ChessMove(sq, to2))
                                    }
                                }
                            }
                        }
                        // Diagonal captures + En Passant
                        for (dc in intArrayOf(-1, 1)) {
                            val nc = c + dc
                            if (nc !in 0..7) continue
                            val toCap = r1 * 8 + nc
                            val target = board[toCap]
                            if (isEnemyPiece(target, white)) {
                                if (r1 == promoRow) {
                                    for (pr in charArrayOf('q', 'r', 'b', 'n')) {
                                        moves.add(ChessMove(sq, toCap, promotion = pr, captured = target))
                                    }
                                } else {
                                    moves.add(ChessMove(sq, toCap, captured = target))
                                }
                            } else if (toCap == pos.enPassantSq) {
                                val epPawn = board[r * 8 + nc]
                                moves.add(ChessMove(sq, toCap, isEnPassant = true, captured = epPawn))
                            }
                        }
                    }
                }
                'n' -> {
                    for ((dr, dc) in KNIGHT_OFFSETS) {
                        val nr = r + dr
                        val nc = c + dc
                        if (nr in 0..7 && nc in 0..7) {
                            val to = nr * 8 + nc
                            val target = board[to]
                            if (!isOwnPiece(target, white)) {
                                moves.add(ChessMove(sq, to, captured = target))
                            }
                        }
                    }
                }
                'b' -> addSlidingMoves(board, sq, white, BISHOP_DIRS, moves)
                'r' -> addSlidingMoves(board, sq, white, ROOK_DIRS, moves)
                'q' -> addSlidingMoves(board, sq, white, ALL_DIRS, moves)
                'k' -> {
                    for ((dr, dc) in ALL_DIRS) {
                        val nr = r + dr
                        val nc = c + dc
                        if (nr in 0..7 && nc in 0..7) {
                            val to = nr * 8 + nc
                            val target = board[to]
                            if (!isOwnPiece(target, white)) {
                                moves.add(ChessMove(sq, to, captured = target))
                            }
                        }
                    }
                    // Castling (only when not currently in check & transit squares unattacked)
                    if (white && sq == 60 && !isSquareAttacked(board, 60, false)) {
                        if ((pos.castlingRights and CASTLE_WK) != 0 &&
                            board[63] == 'R' && board[61] == '.' && board[62] == '.' &&
                            !isSquareAttacked(board, 61, false) && !isSquareAttacked(board, 62, false)
                        ) {
                            moves.add(ChessMove(60, 62, isCastling = true))
                        }
                        if ((pos.castlingRights and CASTLE_WQ) != 0 &&
                            board[56] == 'R' && board[57] == '.' && board[58] == '.' && board[59] == '.' &&
                            !isSquareAttacked(board, 59, false) && !isSquareAttacked(board, 58, false)
                        ) {
                            moves.add(ChessMove(60, 58, isCastling = true))
                        }
                    } else if (!white && sq == 4 && !isSquareAttacked(board, 4, true)) {
                        if ((pos.castlingRights and CASTLE_BK) != 0 &&
                            board[7] == 'r' && board[5] == '.' && board[6] == '.' &&
                            !isSquareAttacked(board, 5, true) && !isSquareAttacked(board, 6, true)
                        ) {
                            moves.add(ChessMove(4, 6, isCastling = true))
                        }
                        if ((pos.castlingRights and CASTLE_BQ) != 0 &&
                            board[0] == 'r' && board[1] == '.' && board[2] == '.' && board[3] == '.' &&
                            !isSquareAttacked(board, 3, true) && !isSquareAttacked(board, 2, true)
                        ) {
                            moves.add(ChessMove(4, 2, isCastling = true))
                        }
                    }
                }
            }
        }
        return moves
    }

    private fun addSlidingMoves(
        board: CharArray,
        from: Int,
        white: Boolean,
        dirs: Array<Pair<Int, Int>>,
        out: MutableList<ChessMove>,
    ) {
        val r = from / 8
        val c = from % 8
        for ((dr, dc) in dirs) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val to = nr * 8 + nc
                val target = board[to]
                if (target == '.') {
                    out.add(ChessMove(from, to))
                } else {
                    if (isEnemyPiece(target, white)) {
                        out.add(ChessMove(from, to, captured = target))
                    }
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }

    fun gameOutcome(pos: ChessPosition): GameOutcome {
        val moves = legalMoves(pos)
        if (moves.isEmpty()) {
            return if (isInCheck(pos, pos.whiteToMove)) {
                if (pos.whiteToMove) GameOutcome.CHECKMATE_BLACK_WINS else GameOutcome.CHECKMATE_WHITE_WINS
            } else {
                GameOutcome.STALEMATE
            }
        }
        if (pos.halfMoveClock >= 100) return GameOutcome.DRAW_50_MOVE
        if (isInsufficientMaterial(pos.board)) return GameOutcome.DRAW_INSUFFICIENT
        return GameOutcome.ACTIVE
    }

    private fun isInsufficientMaterial(board: CharArray): Boolean {
        var whiteMinors = 0
        var blackMinors = 0
        for (p in board) {
            when (p.lowercaseChar()) {
                'p', 'r', 'q' -> return false
                'b', 'n' -> if (p.isUpperCase()) whiteMinors++ else blackMinors++
            }
        }
        return whiteMinors <= 1 && blackMinors <= 1 && (whiteMinors + blackMinors) <= 1
    }

    /**
     * Generates Standard Algebraic Notation (e.g. "Nf3", "exd5", "O-O", "e8=Q#", "Bxc6+").
     */
    fun toSan(pos: ChessPosition, move: ChessMove): String {
        val after = applyMove(pos, move)
        val suffix = when {
            legalMoves(after).isEmpty() && isInCheck(after, after.whiteToMove) -> "#"
            isInCheck(after, after.whiteToMove) -> "+"
            else -> ""
        }
        if (move.isCastling) {
            val base = if (move.to % 8 == 6) "O-O" else "O-O-O"
            return "$base$suffix"
        }
        val piece = pos.board[move.from]
        val isCapture = move.captured != '.' || move.isEnPassant
        val dest = sqToName(move.to)
        val sb = StringBuilder()

        if (piece.lowercaseChar() == 'p') {
            if (isCapture) {
                sb.append('a' + (move.from % 8))
                sb.append('x')
            }
            sb.append(dest)
            if (move.promotion != null) {
                sb.append('=').append(move.promotion.uppercaseChar())
            }
        } else {
            sb.append(piece.uppercaseChar())
            // Disambiguation if another identical piece can reach the same square
            val peers = legalMoves(pos).filter {
                it.from != move.from && it.to == move.to && pos.board[it.from] == piece
            }
            if (peers.isNotEmpty()) {
                val sameFile = peers.any { it.from % 8 == move.from % 8 }
                val sameRank = peers.any { it.from / 8 == move.from / 8 }
                if (!sameFile) {
                    sb.append('a' + (move.from % 8))
                } else if (!sameRank) {
                    sb.append(8 - (move.from / 8))
                } else {
                    sb.append(sqToName(move.from))
                }
            }
            if (isCapture) sb.append('x')
            sb.append(dest)
        }
        sb.append(suffix)
        return sb.toString()
    }

    /**
     * Captured pieces & material advantage just like Chess.com player strips.
     */
    data class MaterialSummary(
        val capturedByWhite: List<Char>, // lowercase black pieces White captured
        val capturedByBlack: List<Char>, // uppercase white pieces Black captured
        val whiteAdvantage: Int,         // positive if White leads, negative if Black leads
    )

    fun materialSummary(pos: ChessPosition): MaterialSummary {
        val startWhite = mutableMapOf('Q' to 1, 'R' to 2, 'B' to 2, 'N' to 2, 'P' to 8)
        val startBlack = mutableMapOf('q' to 1, 'r' to 2, 'b' to 2, 'n' to 2, 'p' to 8)
        var whiteScore = 0
        var blackScore = 0
        for (p in pos.board) {
            if (p == '.') continue
            if (isWhitePiece(p)) {
                whiteScore += piecePoints(p)
                if (startWhite.containsKey(p)) startWhite[p] = max(0, (startWhite[p] ?: 0) - 1)
            } else {
                blackScore += piecePoints(p)
                if (startBlack.containsKey(p)) startBlack[p] = max(0, (startBlack[p] ?: 0) - 1)
            }
        }
        val capByWhite = mutableListOf<Char>()
        for (ch in listOf('q', 'r', 'b', 'n', 'p')) {
            repeat(startBlack[ch] ?: 0) { capByWhite.add(ch) }
        }
        val capByBlack = mutableListOf<Char>()
        for (ch in listOf('Q', 'R', 'B', 'N', 'P')) {
            repeat(startWhite[ch] ?: 0) { capByBlack.add(ch) }
        }
        return MaterialSummary(
            capturedByWhite = capByWhite,
            capturedByBlack = capByBlack,
            whiteAdvantage = whiteScore - blackScore,
        )
    }

    // =========================================================================
    // POSITIONAL EVALUATION + ALPHA-BETA BOT ENGINE
    // =========================================================================

    private val PAWN_PST = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5,  5, 10, 26, 26, 10,  5,  5,
        0,  0,  0, 22, 22,  0,  0,  0,
        5, -5,-10,  0,  0,-10, -5,  5,
        5, 10, 10,-20,-20, 10, 10,  5,
        0,  0,  0,  0,  0,  0,  0,  0,
    )
    private val KNIGHT_PST = intArrayOf(
        -50,-40,-30,-30,-30,-30,-40,-50,
        -40,-20,  0,  0,  0,  0,-20,-40,
        -30,  0, 12, 16, 16, 12,  0,-30,
        -30,  5, 16, 22, 22, 16,  5,-30,
        -30,  0, 16, 22, 22, 16,  0,-30,
        -30,  5, 12, 16, 16, 12,  5,-30,
        -40,-20,  0,  5,  5,  0,-20,-40,
        -50,-40,-30,-30,-30,-30,-40,-50,
    )
    private val BISHOP_PST = intArrayOf(
        -20,-10,-10,-10,-10,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  8, 12, 12,  8,  0,-10,
        -10,  6,  6, 12, 12,  6,  6,-10,
        -10,  0, 12, 12, 12, 12,  0,-10,
        -10, 10, 10, 10, 10, 10, 10,-10,
        -10,  6,  0,  0,  0,  0,  6,-10,
        -20,-10,-10,-10,-10,-10,-10,-20,
    )
    private val ROOK_PST = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        6, 12, 12, 12, 12, 12, 12,  6,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        0,  0,  4,  8,  8,  4,  0,  0,
    )
    private val QUEEN_PST = intArrayOf(
        -20,-10,-10, -5, -5,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5,  5,  5,  5,  0,-10,
        -5,  0,  5,  5,  5,  5,  0, -5,
        0,  0,  5,  5,  5,  5,  0, -5,
        -10,  5,  5,  5,  5,  5,  0,-10,
        -10,  0,  5,  0,  0,  0,  0,-10,
        -20,-10,-10, -5, -5,-10,-10,-20,
    )
    private val KING_MID_PST = intArrayOf(
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -20,-30,-30,-40,-40,-30,-30,-20,
        -10,-20,-20,-20,-20,-20,-20,-10,
        20, 20,  0,  0,  0,  0, 20, 20,
        20, 32, 12,  0,  0, 12, 32, 20,
    )

    /**
     * Static centipawn evaluation from White's perspective (+ = White better, - = Black better).
     */
    fun evaluateCentipawns(pos: ChessPosition): Int {
        var score = 0
        for (sq in 0..63) {
            val p = pos.board[sq]
            if (p == '.') continue
            val isW = isWhitePiece(p)
            val pstIdx = if (isW) sq else (7 - sq / 8) * 8 + (sq % 8)
            val pst = when (p.lowercaseChar()) {
                'p' -> PAWN_PST[pstIdx]
                'n' -> KNIGHT_PST[pstIdx]
                'b' -> BISHOP_PST[pstIdx]
                'r' -> ROOK_PST[pstIdx]
                'q' -> QUEEN_PST[pstIdx]
                'k' -> KING_MID_PST[pstIdx]
                else -> 0
            }
            val total = pieceValue(p) + pst
            score += if (isW) total else -total
        }
        return score
    }

    private fun orderMoves(pos: ChessPosition, moves: List<ChessMove>): List<ChessMove> {
        return moves.sortedByDescending { m ->
            var s = 0
            if (m.captured != '.') {
                s += 10 * pieceValue(m.captured) - pieceValue(pos.board[m.from])
            }
            if (m.promotion != null) s += 800
            if (m.isCastling) s += 60
            // Slight preference for central squares
            val toR = m.to / 8
            val toC = m.to % 8
            if (toR in 3..4 && toC in 3..4) s += 15
            s
        }
    }

    private fun alphaBeta(
        pos: ChessPosition,
        depth: Int,
        alphaInit: Int,
        betaInit: Int,
        ply: Int,
    ): Int {
        val moves = legalMoves(pos)
        if (moves.isEmpty()) {
            return if (isInCheck(pos, pos.whiteToMove)) {
                if (pos.whiteToMove) -(100000 - ply) else (100000 - ply)
            } else {
                0
            }
        }
        if (pos.halfMoveClock >= 100 || isInsufficientMaterial(pos.board)) return 0
        if (depth <= 0) return evaluateCentipawns(pos)

        val ordered = orderMoves(pos, moves)
        var alpha = alphaInit
        var beta = betaInit

        if (pos.whiteToMove) {
            var best = -200000
            for (m in ordered) {
                val score = alphaBeta(applyMove(pos, m), depth - 1, alpha, beta, ply + 1)
                if (score > best) best = score
                if (best > alpha) alpha = best
                if (beta <= alpha) break
            }
            return best
        } else {
            var best = 200000
            for (m in ordered) {
                val score = alphaBeta(applyMove(pos, m), depth - 1, alpha, beta, ply + 1)
                if (score < best) best = score
                if (best < beta) beta = best
                if (beta <= alpha) break
            }
            return best
        }
    }

    /**
     * Finds the strongest move + centipawn score (from White's perspective) for the current side.
     */
    fun findBestMove(pos: ChessPosition, depth: Int = 2): Pair<ChessMove, Int>? {
        val moves = legalMoves(pos)
        if (moves.isEmpty()) return null
        val ordered = orderMoves(pos, moves)
        var bestMove = ordered.first()
        var bestScore = if (pos.whiteToMove) -200000 else 200000
        var alpha = -200000
        var beta = 200000

        for (m in ordered) {
            val score = alphaBeta(applyMove(pos, m), max(0, depth - 1), alpha, beta, 1)
            if (pos.whiteToMove) {
                if (score > bestScore) {
                    bestScore = score
                    bestMove = m
                }
                if (score > alpha) alpha = score
            } else {
                if (score < bestScore) {
                    bestScore = score
                    bestMove = m
                }
                if (score < beta) beta = score
            }
        }
        return bestMove to bestScore
    }

    // =========================================================================
    // OFFLINE BOT PERSONALITIES (CHESS.COM-STYLE FRIENDLY ROSTER)
    // =========================================================================

    data class ChessBotProfile(
        val id: String,
        val name: String,
        val title: String,
        val elo: Int,
        val tagline: String,
        val greeting: String,
        val avatarHex: Long,
        val searchDepth: Int,
        val blunderChance: Double,
        val noiseCp: Int,
    )

    val BOTS: List<ChessBotProfile> = listOf(
        ChessBotProfile(
            id = "maya",
            name = "Coach Maya",
            title = "Beginner Coach",
            elo = 400,
            tagline = "Super friendly guide — explains every move and lets you practice tactics.",
            greeting = "Hey! I'm Maya. Take your time — tap Hint anytime if you want to see a good move and why it works!",
            avatarHex = 0xFF22C55E,
            searchDepth = 1,
            blunderChance = 0.38,
            noiseCp = 160,
        ),
        ChessBotProfile(
            id = "leo",
            name = "Coach Leo",
            title = "Casual Mate",
            elo = 800,
            tagline = "Plays sound opening principles and teaches you forks, pins, and safety.",
            greeting = "Ready for a fun game? Control the center early and keep an eye on undefended pieces!",
            avatarHex = 0xFF0A84FF,
            searchDepth = 2,
            blunderChance = 0.16,
            noiseCp = 75,
        ),
        ChessBotProfile(
            id = "nora",
            name = "Nora",
            title = "Club Strategist",
            elo = 1200,
            tagline = "Punishes hanging pieces and plays sharp tactical ideas.",
            greeting = "Let's play a real club match! I'll still tell you what my moves threaten so you can spot defenses.",
            avatarHex = 0xFFF59E0B,
            searchDepth = 2,
            blunderChance = 0.04,
            noiseCp = 22,
        ),
        ChessBotProfile(
            id = "kai",
            name = "Master Kai",
            title = "Sharp Challenger",
            elo = 1600,
            tagline = "Deep tactical search with strong positional play. Bring your A-game!",
            greeting = "No holding back today! Watch your King safety and calculate two moves ahead.",
            avatarHex = 0xFF8B5CF6,
            searchDepth = 3,
            blunderChance = 0.0,
            noiseCp = 6,
        ),
    )

    fun chooseBotMove(pos: ChessPosition, bot: ChessBotProfile, rng: Random = Random): ChessMove? {
        val moves = legalMoves(pos)
        if (moves.isEmpty()) return null
        if (moves.size == 1) return moves.first()

        // Beginner bots occasionally play a playable non-optimal move so learners can practice winning tactics
        if (bot.blunderChance > 0.0 && rng.nextDouble() < bot.blunderChance) {
            val nonSilly = moves.filter { m ->
                // Still avoid walking a Queen directly onto an obviously attacked square 100% blindly
                pos.board[m.from].lowercaseChar() != 'q' || !isSquareAttacked(applyMove(pos, m).board, m.to, !pos.whiteToMove)
            }
            val pool = nonSilly.ifEmpty { moves }
            return pool[rng.nextInt(pool.size)]
        }

        val ordered = orderMoves(pos, moves)
        val scored = ordered.map { m ->
            val raw = alphaBeta(applyMove(pos, m), max(0, bot.searchDepth - 1), -200000, 200000, 1)
            val jitter = if (bot.noiseCp > 0) rng.nextInt(-bot.noiseCp, bot.noiseCp + 1) else 0
            m to (raw + jitter)
        }
        return if (pos.whiteToMove) {
            scored.maxByOrNull { it.second }?.first
        } else {
            scored.minByOrNull { it.second }?.first
        }
    }

    // =========================================================================
    // FRIENDLY CHESS COACH: "WHAT TO DO NOW" & "WHAT DOES THAT MEAN?"
    // =========================================================================

    enum class MoveQuality(val badge: String, val label: String, val colorHex: Long) {
        BEST("!", "Best Move", 0xFF81B64C),
        EXCELLENT("✓", "Excellent", 0xFF96BC4B),
        GOOD("•", "Good Move", 0xFF38BDF8),
        BOOK("B", "Book Move", 0xFFD5A47D),
        INACCURACY("?!", "Inaccuracy", 0xFFF7C631),
        MISTAKE("?", "Mistake", 0xFFE58F2A),
        BLUNDER("??", "Blunder", 0xFFFA412D),
        NONE("", "", 0xFF81B64C),
    }

    data class CoachMessage(
        val headline: String,
        val detail: String,
        val whatItMeansTitle: String? = null,
        val whatItMeansBody: String? = null,
        val quality: MoveQuality = MoveQuality.NONE,
        val suggestedMove: ChessMove? = null,
        val evalCpWhite: Int = 0,
    )

    /**
     * Generates a plain-English friendly tip explaining WHAT TO DO NOW in the current position.
     */
    fun coachAdviceForTurn(pos: ChessPosition, humanIsWhite: Boolean): CoachMessage {
        val evalNow = evaluateCentipawns(pos)
        val bestPair = findBestMove(pos, depth = 2)
        val bestMove = bestPair?.first
        val bestSan = bestMove?.let { toSan(pos, it) }
        val inCheck = isInCheck(pos, humanIsWhite)

        if (inCheck && bestMove != null && bestSan != null) {
            return CoachMessage(
                headline = "You're in Check! Defend your King now.",
                detail = "An enemy piece is attacking your King. Use the ABC rule: Avoid (move your King), Block the path, or Capture the attacker. Try $bestSan!",
                whatItMeansTitle = "What does Check mean?",
                whatItMeansBody = "Check means your King is directly under attack. Chess rules require you to escape check immediately — you can't make any other move until your King is safe.",
                suggestedMove = bestMove,
                evalCpWhite = bestPair.second,
            )
        }

        // Check if we have a mate-in-1!
        val legal = legalMoves(pos)
        val mateMove = legal.firstOrNull { m ->
            val after = applyMove(pos, m)
            legalMoves(after).isEmpty() && isInCheck(after, after.whiteToMove)
        }
        if (mateMove != null) {
            val san = toSan(pos, mateMove)
            return CoachMessage(
                headline = "Checkmate in 1 is on the board!",
                detail = "You can win right now! Look at your ${pieceName(pos.board[mateMove.from])} on ${sqToName(mateMove.from)} — moving it to ${sqToName(mateMove.to)} ($san) traps the enemy King!",
                whatItMeansTitle = "What does Checkmate mean?",
                whatItMeansBody = "Checkmate means the opponent's King is in check and has zero legal ways to escape (cannot move away, block, or capture the attacker). That wins the game immediately!",
                suggestedMove = mateMove,
                evalCpWhite = if (humanIsWhite) 10000 else -10000,
            )
        }

        // Check if one of the human's valuable pieces is currently hanging (attacked & undefended)
        val hangingSq = findHangingPiece(pos, humanIsWhite)
        if (hangingSq != null && bestMove != null && bestSan != null) {
            val pName = pieceName(pos.board[hangingSq])
            return CoachMessage(
                headline = "Watch out — your $pName on ${sqToName(hangingSq)} is in danger!",
                detail = "It's being attacked and has no defender backing it up. Move it to a safe square or protect it with another piece. Best idea: $bestSan.",
                whatItMeansTitle = "What is a 'Hanging Piece'?",
                whatItMeansBody = "A hanging piece is an undefended piece that the opponent can capture for free next turn. Always scan for opponent attacks before deciding your move!",
                suggestedMove = bestMove,
                evalCpWhite = bestPair?.second ?: evalNow,
            )
        }

        // Check if opponent left a free piece to capture
        val freeCapture = legal.filter { it.captured != '.' && piecePoints(it.captured) >= 1 }
            .maxByOrNull { m ->
                val after = applyMove(pos, m)
                val defended = isSquareAttacked(after.board, m.to, !humanIsWhite)
                if (!defended) piecePoints(m.captured) * 100 else (piecePoints(m.captured) - piecePoints(pos.board[m.from])) * 100
            }
        if (freeCapture != null) {
            val after = applyMove(pos, freeCapture)
            val gain = if (!isSquareAttacked(after.board, freeCapture.to, !humanIsWhite)) {
                piecePoints(freeCapture.captured)
            } else {
                piecePoints(freeCapture.captured) - piecePoints(pos.board[freeCapture.from])
            }
            if (gain >= 2) {
                val san = toSan(pos, freeCapture)
                return CoachMessage(
                    headline = "Free material available!",
                    detail = "Look at ${sqToName(freeCapture.to)} — their ${pieceName(freeCapture.captured)} can be captured cleanly with $san (+$gain points)!",
                    whatItMeansTitle = "What are Piece Values?",
                    whatItMeansBody = "Pawn = 1, Knight = 3, Bishop = 3, Rook = 5, Queen = 9. Winning more points than you lose gives you a huge edge toward checkmate!",
                    suggestedMove = freeCapture,
                    evalCpWhite = bestPair?.second ?: evalNow,
                )
            }
        }

        // Castling opportunity
        val castleMove = legal.firstOrNull { it.isCastling }
        if (castleMove != null && pos.fullMoveNumber in 4..14) {
            return CoachMessage(
                headline = "Great time to Castle your King!",
                detail = "Your King can castle (${toSan(pos, castleMove)}) right now — tucking it behind pawns and bringing your Rook into the action.",
                whatItMeansTitle = "What does Castling mean?",
                whatItMeansBody = "Castling is a special move where your King slides 2 squares toward a Rook, and the Rook jumps over the King. It protects your King and activates your Rook in a single turn!",
                suggestedMove = castleMove,
                evalCpWhite = bestPair?.second ?: evalNow,
            )
        }

        // Opening guidance
        if (pos.fullMoveNumber <= 5 && bestMove != null && bestSan != null) {
            return CoachMessage(
                headline = "Opening Principle: Develop & Control the Center",
                detail = describeSuggestedMove(pos, bestMove, bestSan),
                whatItMeansTitle = "Why control the center?",
                whatItMeansBody = "The 4 center squares (e4, d4, e5, d5) are the highway of the chessboard. Pieces in the center reach way more squares than pieces stuck on the edge!",
                suggestedMove = bestMove,
                evalCpWhite = bestPair?.second ?: evalNow,
            )
        }

        // General tactical/positional guidance
        if (bestMove != null && bestSan != null) {
            return CoachMessage(
                headline = "Your turn — here's a solid plan",
                detail = describeSuggestedMove(pos, bestMove, bestSan),
                whatItMeansTitle = "How to choose a good move?",
                whatItMeansBody = "Use the 3-step checklist every turn: 1) Check if any of your pieces are under attack. 2) Look for Checks, Captures, and Threats. 3) Improve your least active piece!",
                suggestedMove = bestMove,
                evalCpWhite = bestPair.second,
            )
        }

        return CoachMessage(
            headline = "Make your move!",
            detail = "Tap any of your pieces to see green legal move dots on the board.",
            evalCpWhite = evalNow,
        )
    }

    /**
     * Evaluates the move the human just played and gives Chess.com-style friendly feedback.
     */
    fun reviewHumanMove(
        before: ChessPosition,
        played: ChessMove,
        after: ChessPosition,
        humanIsWhite: Boolean,
    ): CoachMessage {
        val san = toSan(before, played)
        val bestBefore = findBestMove(before, depth = 2)
        val evalAfter = findBestMove(after, depth = 1)?.second ?: evaluateCentipawns(after)

        val bestForHuman = bestBefore?.let { if (humanIsWhite) it.second else -it.second } ?: 0
        val actualForHuman = if (humanIsWhite) evalAfter else -evalAfter
        val cpLoss = max(0, bestForHuman - actualForHuman)

        val isOpeningBook = before.fullMoveNumber <= 3 && san in setOf(
            "e4", "d4", "c4", "Nf3", "e5", "d5", "c5", "e6", "c6", "Nf6", "Nc6", "Nc3", "Bc4", "Bb5",
        )

        val quality = when {
            bestBefore?.first?.uci == played.uci -> MoveQuality.BEST
            isOpeningBook && cpLoss <= 40 -> MoveQuality.BOOK
            cpLoss <= 25 -> MoveQuality.BEST
            cpLoss <= 65 -> MoveQuality.EXCELLENT
            cpLoss <= 125 -> MoveQuality.GOOD
            cpLoss <= 220 -> MoveQuality.INACCURACY
            cpLoss <= 380 -> MoveQuality.MISTAKE
            else -> MoveQuality.BLUNDER
        }

        val movingName = pieceName(before.board[played.from])
        val headline = when {
            gameOutcome(after).isOver && (
                (humanIsWhite && gameOutcome(after) == GameOutcome.CHECKMATE_WHITE_WINS) ||
                    (!humanIsWhite && gameOutcome(after) == GameOutcome.CHECKMATE_BLACK_WINS)
                ) -> "CHECKMATE! Brilliant finish with $san!"
            played.isCastling -> "${quality.label}! Safely castled ($san)"
            played.promotion != null -> "Promoted to ${pieceName(played.promotion)} ($san)!"
            quality == MoveQuality.BEST -> "Best move! ($san)"
            quality == MoveQuality.BOOK -> "Classic opening move! ($san)"
            quality == MoveQuality.EXCELLENT -> "Strong move! ($san)"
            quality == MoveQuality.GOOD -> "Solid move ($san)"
            quality == MoveQuality.INACCURACY -> "Small inaccuracy ($san)"
            quality == MoveQuality.MISTAKE -> "Careful — Mistake ($san)"
            else -> "Oops — Blunder ($san)!"
        }

        val bestSan = bestBefore?.first?.let { toSan(before, it) }
        val detail = when {
            played.isCastling -> "Nice! Your King is tucked safely on the side and your Rook is now connected to the center."
            played.captured != '.' && quality in listOf(MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD) ->
                "Clean capture! You took their ${pieceName(played.captured)} on ${sqToName(played.to)}."
            isInCheck(after, !humanIsWhite) && quality in listOf(MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD) ->
                "Nice check! Putting pressure on their King forces them to respond defensively."
            quality == MoveQuality.BLUNDER || quality == MoveQuality.MISTAKE -> {
                val hangCheck = isSquareAttacked(after.board, played.to, !humanIsWhite)
                if (hangCheck && piecePoints(before.board[played.from]) >= 3) {
                    "Watch out! Your $movingName on ${sqToName(played.to)} can be captured right away. ${if (bestSan != null) "$bestSan was safer." else ""} Tap Takeback to try again!"
                } else {
                    "That gives the opponent a big opening. ${if (bestSan != null) "$bestSan kept a much stronger position." else ""} You can tap Takeback anytime to retry!"
                }
            }
            quality == MoveQuality.INACCURACY ->
                "Playable, though ${if (bestSan != null) "$bestSan was a touch more active" else "a slightly more active square was available"}."
            else -> "Good coordination with your $movingName on ${sqToName(played.to)}!"
        }

        val meaningTitle = when {
            quality == MoveQuality.BLUNDER -> "What is a Blunder (??)?"
            quality == MoveQuality.INACCURACY -> "What is an Inaccuracy (?!)?"
            played.isCastling -> "Why is Castling so good?"
            else -> null
        }
        val meaningBody = when {
            quality == MoveQuality.BLUNDER -> "A blunder is a big slip that loses material (like a free piece) or allows a major attack. Every grandmaster started by making blunders — Takeback is here so you can learn fast!"
            quality == MoveQuality.INACCURACY -> "An inaccuracy isn't a disaster, it just misses a slightly stronger move that wins more space or initiative."
            played.isCastling -> "A King stuck in the center gets attacked from all sides once pawns open up. Castling early builds a pawn shield around your King."
            else -> null
        }

        return CoachMessage(
            headline = headline,
            detail = detail,
            whatItMeansTitle = meaningTitle,
            whatItMeansBody = meaningBody,
            quality = quality,
            evalCpWhite = evalAfter,
        )
    }

    /**
     * Explains the Bot's move in friendly human language ("What did the bot do & what does it mean?").
     */
    fun explainBotMove(
        before: ChessPosition,
        botMove: ChessMove,
        after: ChessPosition,
        bot: ChessBotProfile,
        humanIsWhite: Boolean,
    ): CoachMessage {
        val san = toSan(before, botMove)
        val movedPiece = pieceName(before.board[botMove.from])
        val toSqName = sqToName(botMove.to)
        val evalNow = evaluateCentipawns(after)
        val bestReply = findBestMove(after, depth = 2)
        val humanInCheck = isInCheck(after, humanIsWhite)
        val outcome = gameOutcome(after)

        if (outcome.isOver) {
            return CoachMessage(
                headline = when (outcome) {
                    GameOutcome.STALEMATE -> "Draw by Stalemate!"
                    GameOutcome.DRAW_INSUFFICIENT, GameOutcome.DRAW_50_MOVE -> outcome.label
                    else -> "${bot.name} delivered Checkmate ($san)!"
                },
                detail = if (outcome == GameOutcome.STALEMATE) {
                    "You have no legal moves left, but your King isn't in check — so it's a tie!"
                } else {
                    "Good fight! Tap New Game to rematch or Takeback to see how you could have defended."
                },
                whatItMeansTitle = if (outcome == GameOutcome.STALEMATE) "What is Stalemate?" else "How to prevent Checkmate?",
                whatItMeansBody = if (outcome == GameOutcome.STALEMATE) {
                    "Stalemate happens when the player to move is NOT in check, yet has zero legal moves. Even if one side is down a Queen, stalemate ends in a Draw!"
                } else {
                    "Always give your King escape squares ('luft') by pushing a pawn in front of your castled King, and keep defenders near your back rank."
                },
                evalCpWhite = evalNow,
            )
        }

        if (humanInCheck) {
            val replySan = bestReply?.first?.let { toSan(after, it) }
            return CoachMessage(
                headline = "${bot.name} played $san — CHECK!",
                detail = "That $movedPiece is attacking your King! Escape by moving your King, blocking, or capturing the $movedPiece.${if (replySan != null) " Coach tip: $replySan works well." else ""}",
                whatItMeansTitle = "What does Check (+) mean?",
                whatItMeansBody = "The '+' symbol in $san means your King is under direct attack. You must resolve check on this exact turn before doing anything else.",
                suggestedMove = bestReply?.first,
                evalCpWhite = evalNow,
            )
        }

        val hangingAfter = findHangingPiece(after, humanIsWhite)
        val botThreats = if (hangingAfter != null) {
            " Watch out: your ${pieceName(after.board[hangingAfter])} on ${sqToName(hangingAfter)} is now undefended and under attack!"
        } else {
            ""
        }

        val reason = when {
            botMove.isCastling -> "${bot.name} castled ($san) to tuck their King into safety and activate their Rook."
            botMove.captured != '.' -> "${bot.name} captured your ${pieceName(botMove.captured)} on $toSqName with $san.$botThreats"
            botMove.promotion != null -> "${bot.name} promoted a pawn to a ${pieceName(botMove.promotion)} ($san)!$botThreats"
            before.fullMoveNumber <= 6 && movedPiece in setOf("Knight", "Bishop") ->
                "${bot.name} developed their $movedPiece to $toSqName ($san) to fight for the center.$botThreats"
            before.fullMoveNumber <= 4 && movedPiece == "Pawn" && toSqName in setOf("e4", "d4", "e5", "d5") ->
                "${bot.name} pushed $san to claim central space and open diagonals for their pieces.$botThreats"
            else -> "${bot.name} moved $movedPiece to $toSqName ($san).$botThreats"
        }

        val whatNextHint = bestReply?.first?.let { m ->
            " Tap Hint if you want to see a strong reply!"
        }.orEmpty()

        return CoachMessage(
            headline = "${bot.name} played $san",
            detail = "$reason$whatNextHint",
            whatItMeansTitle = if (hangingAfter != null) "What should I do when attacked?" else "How to read '$san'?",
            whatItMeansBody = if (hangingAfter != null) {
                "When an enemy piece threatens yours, check 4 options: 1) Move your piece to safety. 2) Defend it with another piece. 3) Capture the attacker. 4) Counter-attack a bigger piece!"
            } else {
                explainNotation(san, movedPiece, toSqName, botMove.captured != '.', botMove.isCastling)
            },
            suggestedMove = bestReply?.first,
            evalCpWhite = evalNow,
        )
    }

    private fun explainNotation(san: String, pieceName: String, toSq: String, isCapture: Boolean, isCastling: Boolean): String {
        if (isCastling) {
            return "'O-O' means Kingside castling (short side) and 'O-O-O' means Queenside castling (long side)."
        }
        return buildString {
            append("In chess notation, '$san' describes the move: ")
            if (pieceName == "Pawn") {
                append("pawns have no capital letter — just the destination square '$toSq'")
            } else {
                append("the capital letter stands for $pieceName (K=King, Q=Queen, R=Rook, B=Bishop, N=Knight) moving to '$toSq'")
            }
            if (isCapture) append(", and 'x' means it captured a piece")
            if (san.endsWith("+")) append(", and '+' means Check")
            if (san.endsWith("#")) append(", and '#' means Checkmate")
            append(".")
        }
    }

    private fun describeSuggestedMove(pos: ChessPosition, move: ChessMove, san: String): String {
        val pName = pieceName(pos.board[move.from])
        val toSq = sqToName(move.to)
        return when {
            move.isCastling -> "Try $san — castling keeps your King safe behind pawns and activates your Rook."
            move.captured != '.' -> "Try $san — your $pName can capture their ${pieceName(move.captured)} on $toSq!"
            move.promotion != null -> "Push your pawn to $toSq ($san) to promote it into a powerful Queen!"
            pName in setOf("Knight", "Bishop") && (move.from / 8 == 7 || move.from / 8 == 0) ->
                "Try $san — develops your $pName off the back rank toward the center!"
            toSq in setOf("e4", "d4", "e5", "d5") ->
                "Try $san — claims key center control and opens paths for your other pieces."
            else -> "Try $san — improves your $pName to an active square on $toSq."
        }
    }

    private fun findHangingPiece(pos: ChessPosition, forWhite: Boolean): Int? {
        var worstSq: Int? = null
        var worstVal = 0
        for (sq in 0..63) {
            val p = pos.board[sq]
            if (!isOwnPiece(p, forWhite) || p.lowercaseChar() == 'k') continue
            val pts = piecePoints(p)
            if (pts < 3) continue
            val attacked = isSquareAttacked(pos.board, sq, !forWhite)
            if (!attacked) continue
            val defended = isSquareAttacked(pos.board, sq, forWhite)
            if (!defended && pts > worstVal) {
                worstVal = pts
                worstSq = sq
            }
        }
        return worstSq
    }

    // =========================================================================
    // INTERACTIVE HANDS-ON CHESS TUTORIALS (8 PLAYABLE LESSONS)
    // =========================================================================

    data class TutorialStep(
        val id: String,
        val title: String,
        val category: String,
        val fen: String,
        val playerIsWhite: Boolean = true,
        val whatItMeans: String,
        val prompt: String,
        val acceptedUcis: Set<String>, // empty = any checkmate or legal goal checked via predicate
        val hintUci: String,
        val successMessage: String,
        val wrongMoveTip: String,
    )

    val LESSONS: List<TutorialStep> = listOf(
        TutorialStep(
            id = "center_pawn",
            title = "1. Claim the Center",
            category = "Opening Basics",
            fen = INITIAL_FEN,
            whatItMeans = "Pawns move forward 1 square, or 2 squares on their very first move! Controlling the 4 center squares (e4, d4, e5, d5) lets your Bishop and Queen join the game fast.",
            prompt = "Push your King's Pawn (e2) two squares forward to e4!",
            acceptedUcis = setOf("e2e4", "d2d4"),
            hintUci = "e2e4",
            successMessage = "Awesome! e4 claims the center immediately and opens diagonals for both your Queen and light-squared Bishop.",
            wrongMoveTip = "Try tapping the pawn directly in front of your White King on e2, then tap e4 (two squares ahead)!",
        ),
        TutorialStep(
            id = "knight_jump",
            title = "2. The L-Shaped Knight",
            category = "Piece Movement",
            fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
            whatItMeans = "Knights move in an 'L' shape (2 squares in one direction, then 1 square sideways) — and they're the ONLY piece that can jump over other pieces!",
            prompt = "Develop your Knight from g1 to f3 to attack Black's unprotected e5 pawn!",
            acceptedUcis = setOf("g1f3"),
            hintUci = "g1f3",
            successMessage = "Brilliant! Nf3 develops your Knight toward the center AND threatens to capture the e5 pawn next turn.",
            wrongMoveTip = "Tap the Knight on g1 (bottom right) — notice the green dot on f3! Knights jump in an L-shape.",
        ),
        TutorialStep(
            id = "free_capture",
            title = "3. Win a Free Piece",
            category = "Capturing & Value",
            fen = "4k3/8/8/3b4/8/8/3R4/4K3 w - - 0 1",
            whatItMeans = "Rooks slide any distance straight up, down, left, or right. Always check if an opponent's piece is 'hanging' (undefended) so you can capture it for free!",
            prompt = "Black left their Bishop undefended on d5! Capture it with your Rook on d2.",
            acceptedUcis = setOf("d2d5"),
            hintUci = "d2d5",
            successMessage = "Clean capture! You won a Bishop (+3 points) for zero cost. Always look for free captures first!",
            wrongMoveTip = "Your Rook on d2 sits on the same straight vertical file as Black's Bishop on d5 — slide straight up to d5!",
        ),
        TutorialStep(
            id = "escape_check",
            title = "4. Escape Check (ABC Rule)",
            category = "King Safety",
            fen = "4k3/8/8/8/1b6/8/2P5/4K3 w - - 0 1",
            whatItMeans = "Your King is in CHECK from Black's Bishop on b4! To escape check, remember ABC: Avoid (move King), Block the line, or Capture the attacker.",
            prompt = "Block the check AND attack the Bishop at the same time by pushing your c2 pawn to c3!",
            acceptedUcis = setOf("c2c3"),
            hintUci = "c2c3",
            successMessage = "Masterful! Moving c2 to c3 blocks the diagonal check AND forces Black's Bishop to retreat.",
            wrongMoveTip = "Moving the King works too, but blocking with the pawn on c2 -> c3 is even stronger because it attacks the Bishop!",
        ),
        TutorialStep(
            id = "back_rank_mate",
            title = "5. Back-Rank Checkmate",
            category = "Checkmate",
            fen = "6k1/5ppp/8/8/8/8/8/3R2K1 w - - 0 1",
            whatItMeans = "Checkmate means the King is in check with ZERO escape squares. Here Black's own pawns on f7, g7, h7 trap their King on the 8th rank!",
            prompt = "Slide your Rook all the way up to d8 to deliver Checkmate in 1!",
            acceptedUcis = setOf("d1d8"),
            hintUci = "d1d8",
            successMessage = "CHECKMATE! Black's King is attacked across the entire 8th rank and blocked by its own pawns. That's the famous Back-Rank Mate!",
            wrongMoveTip = "Tap your Rook on d1 and slide it all the way to the top row (d8) to attack the Black King!",
        ),
        TutorialStep(
            id = "castling_move",
            title = "6. Special Move: Castling",
            category = "Special Rules",
            fen = "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4",
            whatItMeans = "Castling lets your King slide 2 squares toward a Rook, while the Rook hops over it! You can castle when neither has moved, the squares between are empty, and you aren't in check.",
            prompt = "Castle Kingside (O-O): tap your King on e1, then tap g1!",
            acceptedUcis = setOf("e1g1"),
            hintUci = "e1g1",
            successMessage = "Textbook castling! Notice how your King jumped to g1 behind three pawns and your Rook hopped onto f1 automatically!",
            wrongMoveTip = "Tap your White King on e1 — you'll see a legal move dot two squares right on g1. Tap g1 to castle!",
        ),
        TutorialStep(
            id = "pawn_promotion",
            title = "7. Pawn Promotion",
            category = "Special Rules",
            fen = "8/4P1k1/8/8/8/8/8/4K3 w - - 0 1",
            whatItMeans = "When a Pawn marches all the way to the opposite end of the board (rank 8 for White), it transforms ('promotes') into a Queen, Rook, Bishop, or Knight!",
            prompt = "Push your e7 pawn to e8 and choose a Queen!",
            acceptedUcis = setOf("e7e8q"),
            hintUci = "e7e8q",
            successMessage = "Boom! Your humble 1-point pawn just turned into a 9-point Queen. Now winning the endgame is easy!",
            wrongMoveTip = "Tap the pawn on e7, move it to e8, and pick Queen from the promotion popup!",
        ),
        TutorialStep(
            id = "knight_fork",
            title = "8. Tactic: The Royal Fork",
            category = "Tactics",
            fen = "4k3/8/8/1N1q4/8/8/8/4K3 w - - 0 1",
            whatItMeans = "A FORK is when one piece attacks TWO enemy pieces at the exact same time! Because the King is in check, Black MUST move the King — letting you win the Queen for free next turn!",
            prompt = "Jump your Knight from b5 to c7 to fork BOTH the Black King (e8) and Queen (d5)!",
            acceptedUcis = setOf("b5c7"),
            hintUci = "b5c7",
            successMessage = "ROYAL FORK! Your Knight on c7 gives Check to the King on e8 AND attacks the Queen on d5 simultaneously. Black must save the King, and you win the Queen!",
            wrongMoveTip = "Look at your Knight on b5 — which L-shape square puts Black's King (e8) in check while also pointing at the Queen (d5)? Tap c7!",
        ),
    )
}

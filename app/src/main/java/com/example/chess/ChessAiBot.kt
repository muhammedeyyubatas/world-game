package com.example.chess

import com.example.engine.BotDifficulty
import com.example.engine.RoomStatus
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

object ChessAiBot {

    private val PAWN_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 25, 25, 10, 5, 5,
        0, 0, 0, 20, 20, 0, 0, 0,
        5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30,
        -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 10, 10, 10, 10, 0, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -20, -10, -10, -10, -10, -10, -10, -20
    )

    private val ROOK_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        0, 0, 0, 5, 5, 0, 0, 0
    )

    private val QUEEN_PST = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -5, 0, 5, 5, 5, 5, 0, -5,
        0, 0, 5, 5, 5, 5, 0, -5,
        -10, 5, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 0, 0, 0, 0, -10,
        -20, -10, -10, -5, -5, -10, -10, -20
    )

    private val KING_PST = intArrayOf(
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20,
        20, 30, 10, 0, 0, 10, 30, 20
    )

    fun chooseMove(state: ChessGameState, difficulty: BotDifficulty): ChessMove? {
        val legal = orderMoves(state.board, ChessEngine.getLegalMoves(state))
        if (legal.isEmpty()) return null

        val maximizingWhite = state.currentTurn == ChessColor.WHITE
        val depth = when (difficulty) {
            BotDifficulty.EASY -> 1
            BotDifficulty.MEDIUM -> 2
            BotDifficulty.HARD -> 3
        }
        val noise = when (difficulty) {
            BotDifficulty.EASY -> 120
            BotDifficulty.MEDIUM -> 18
            BotDifficulty.HARD -> 0
        }

        var bestMove = legal.first()
        var bestScore = if (maximizingWhite) Int.MIN_VALUE else Int.MAX_VALUE
        var alpha = -1_000_000
        var beta = 1_000_000

        for (move in legal) {
            val next = ChessEngine.applyMove(state, move, state.turnStartedAtMs) ?: continue
            val rawScore = minimax(next, depth - 1, alpha, beta, !maximizingWhite)
            val jitter = if (noise > 0) Random.nextInt(-noise, noise + 1) else 0
            val score = rawScore + jitter
            if (maximizingWhite) {
                if (score > bestScore) {
                    bestScore = score
                    bestMove = move
                }
                alpha = max(alpha, rawScore)
            } else {
                if (score < bestScore) {
                    bestScore = score
                    bestMove = move
                }
                beta = min(beta, rawScore)
            }
        }
        return bestMove
    }

    private fun minimax(
        state: ChessGameState,
        depth: Int,
        alphaInit: Int,
        betaInit: Int,
        maximizingWhite: Boolean
    ): Int {
        if (state.status == RoomStatus.FINISHED) {
            return when (state.winner) {
                1 -> 100_000 + depth * 100
                2 -> -100_000 - depth * 100
                else -> 0
            }
        }
        if (depth <= 0) {
            return evaluateBoard(state.board)
        }

        val legal = orderMoves(state.board, ChessEngine.getLegalMoves(state))
        if (legal.isEmpty()) return evaluateBoard(state.board)

        var alpha = alphaInit
        var beta = betaInit

        return if (maximizingWhite) {
            var best = -1_000_000
            for (move in legal) {
                val next = ChessEngine.applyMove(state, move, state.turnStartedAtMs) ?: continue
                best = max(best, minimax(next, depth - 1, alpha, beta, false))
                alpha = max(alpha, best)
                if (beta <= alpha) break
            }
            best
        } else {
            var best = 1_000_000
            for (move in legal) {
                val next = ChessEngine.applyMove(state, move, state.turnStartedAtMs) ?: continue
                best = min(best, minimax(next, depth - 1, alpha, beta, true))
                beta = min(beta, best)
                if (beta <= alpha) break
            }
            best
        }
    }

    private fun orderMoves(board: String, moves: List<ChessMove>): List<ChessMove> {
        return moves.sortedByDescending { m ->
            var score = 0
            val victim = ChessEngine.pieceAt(board, m.toRow, m.toCol)
            val attacker = ChessEngine.pieceAt(board, m.fromRow, m.fromCol)
            if (victim != null) {
                score += victim.type.materialValue * 100 - (attacker?.type?.materialValue ?: 0) * 10
            }
            if (m.promotion != null) {
                score += m.promotion.materialValue * 90
            }
            score
        }
    }

    private fun evaluateBoard(board: String): Int {
        var score = 0
        for (i in 0 until 64) {
            val piece = ChessPiece.fromChar(board[i]) ?: continue
            val row = i / 8
            val col = i % 8
            val pstIdx = if (piece.color == ChessColor.WHITE) row * 8 + col else (7 - row) * 8 + col
            val baseVal = when (piece.type) {
                ChessPieceType.PAWN -> 100 + PAWN_PST[pstIdx]
                ChessPieceType.KNIGHT -> 320 + KNIGHT_PST[pstIdx]
                ChessPieceType.BISHOP -> 330 + BISHOP_PST[pstIdx]
                ChessPieceType.ROOK -> 500 + ROOK_PST[pstIdx]
                ChessPieceType.QUEEN -> 900 + QUEEN_PST[pstIdx]
                ChessPieceType.KING -> KING_PST[pstIdx]
            }
            if (piece.color == ChessColor.WHITE) score += baseVal else score -= baseVal
        }
        return score
    }
}

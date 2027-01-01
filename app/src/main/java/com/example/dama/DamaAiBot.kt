package com.example.dama

import com.example.engine.BotDifficulty
import kotlin.random.Random

/**
 * Offline AI Bot for Turkish Checkers (Türk Daması) using Alpha-Beta Minimax.
 */
object DamaAiBot {

    private const val WIN_SCORE = 100_000

    fun chooseMove(state: DamaGameState, difficulty: BotDifficulty): DamaTurnMove? {
        val legal = DamaEngine.getLegalMoves(state.board, state.currentTurn)
        if (legal.isEmpty()) return null
        if (legal.size == 1) return legal.first()

        val aiColor = state.currentTurn
        val depth = when (difficulty) {
            BotDifficulty.EASY -> 1
            BotDifficulty.MEDIUM -> 3
            BotDifficulty.HARD -> 4
        }

        val ordered = orderMoves(legal)
        var bestScore = Int.MIN_VALUE
        val scoredMoves = mutableListOf<Pair<DamaTurnMove, Int>>()

        for (move in ordered) {
            val score = minimax(
                board = move.resultingBoard,
                turn = aiColor.opposite(),
                aiColor = aiColor,
                depth = depth - 1,
                alpha = Int.MIN_VALUE + 1,
                beta = Int.MAX_VALUE - 1,
                maximizing = false
            )
            scoredMoves.add(move to score)
            if (score > bestScore) {
                bestScore = score
            }
        }

        return when (difficulty) {
            BotDifficulty.EASY -> {
                val sorted = scoredMoves.sortedByDescending { it.second }
                val poolSize = sorted.size.coerceAtMost(4)
                sorted[Random.nextInt(poolSize)].first
            }
            BotDifficulty.MEDIUM -> {
                val top = scoredMoves.filter { it.second >= bestScore - 35 }
                top[Random.nextInt(top.size)].first
            }
            BotDifficulty.HARD -> {
                val bestList = scoredMoves.filter { it.second == bestScore }
                bestList[Random.nextInt(bestList.size)].first
            }
        }
    }

    private fun minimax(
        board: String,
        turn: DamaColor,
        aiColor: DamaColor,
        depth: Int,
        alpha: Int,
        beta: Int,
        maximizing: Boolean
    ): Int {
        val summary = DamaEngine.countPieces(board)
        val turnPieces = if (turn == DamaColor.WHITE) summary.whiteTotal else summary.blackTotal
        if (turnPieces == 0) {
            return if (turn == aiColor) -WIN_SCORE - depth else WIN_SCORE + depth
        }
        if (summary.whiteTotal == 1 && summary.blackTotal == 1) {
            return 0
        }

        val legal = DamaEngine.getLegalMoves(board, turn)
        if (legal.isEmpty()) {
            return if (turn == aiColor) -WIN_SCORE - depth else WIN_SCORE + depth
        }
        if (depth <= 0) {
            return evaluateBoard(board, aiColor)
        }

        var a = alpha
        var b = beta
        val ordered = orderMoves(legal)

        if (maximizing) {
            var best = Int.MIN_VALUE + 1
            for (move in ordered) {
                val score = minimax(
                    board = move.resultingBoard,
                    turn = turn.opposite(),
                    aiColor = aiColor,
                    depth = depth - 1,
                    alpha = a,
                    beta = b,
                    maximizing = false
                )
                if (score > best) best = score
                if (best > a) a = best
                if (b <= a) break
            }
            return best
        } else {
            var best = Int.MAX_VALUE - 1
            for (move in ordered) {
                val score = minimax(
                    board = move.resultingBoard,
                    turn = turn.opposite(),
                    aiColor = aiColor,
                    depth = depth - 1,
                    alpha = a,
                    beta = b,
                    maximizing = true
                )
                if (score < best) best = score
                if (best < b) b = best
                if (b <= a) break
            }
            return best
        }
    }

    private fun orderMoves(moves: List<DamaTurnMove>): List<DamaTurnMove> {
        return moves.sortedByDescending { move ->
            val captureBonus = move.capturedCount * 100
            val centerBonus = 4 - kotlin.math.abs(move.to.col - 3)
            captureBonus + centerBonus
        }
    }

    private fun evaluateBoard(board: String, aiColor: DamaColor): Int {
        var score = 0
        for (i in 0 until 64) {
            val c = board[i]
            if (c == '.') continue
            val row = i / 8
            val col = i % 8
            val centerBonus = when (col) {
                3, 4 -> 14
                2, 5 -> 9
                1, 6 -> 4
                else -> 0
            }
            val pieceValue = when (c) {
                'w' -> 100 + (6 - row) * 9 + centerBonus
                'W' -> 420 + centerBonus * 2
                'b' -> -(100 + (row - 1) * 9 + centerBonus)
                'B' -> -(420 + centerBonus * 2)
                else -> 0
            }
            score += pieceValue
        }
        return if (aiColor == DamaColor.WHITE) score else -score
    }
}

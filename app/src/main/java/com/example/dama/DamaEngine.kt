package com.example.dama

import com.example.engine.RoomStatus

/**
 * Pure Kotlin official Turkish Checkers (Türk Daması) engine.
 *
 * Rules enforced:
 * - 8x8 board, 16 pieces per side (Black on rows 1-2, White on rows 5-6).
 * - Normal piece moves 1 square orthogonally forward, left, or right (never backward, never diagonal).
 * - Normal piece captures orthogonally forward, left, or right by jumping over an adjacent enemy
 *   onto the immediately adjacent empty square behind it.
 * - Mandatory maximum-capture rule: if any capture exists, only capture chains that capture the
 *   maximum possible number of enemy pieces are legal.
 * - Captured pieces are removed immediately during a multi-capture chain.
 * - Promotion to Dama (Flying King) occurs upon finishing a move/capture on the opponent's back rank.
 * - Dama (King) slides orthogonally any number of empty squares in all 4 directions, and captures
 *   by jumping over a single enemy piece along an orthogonal line and landing on any empty square
 *   beyond it (no immediate 180-degree reversal on the next jump of a multi-capture chain).
 * - Win/Draw: Opponent eliminated (0 pieces), opponent blocked (0 legal moves), or 1-vs-1 draw.
 */
object DamaEngine {

    // Row 0: ........ (White promotion rank)
    // Row 1: bbbbbbbb
    // Row 2: bbbbbbbb
    // Row 3: ........
    // Row 4: ........
    // Row 5: wwwwwwww
    // Row 6: wwwwwwww
    // Row 7: ........ (Black promotion rank)
    const val INITIAL_BOARD =
        "........" +
        "bbbbbbbb" +
        "bbbbbbbb" +
        "........" +
        "........" +
        "wwwwwwww" +
        "wwwwwwww" +
        "........"

    private val ALL_ORTHO_DIRS = arrayOf(
        -1 to 0, // Up (White forward)
        1 to 0,  // Down (Black forward)
        0 to -1, // Left
        0 to 1   // Right
    )

    private val WHITE_MAN_DIRS = arrayOf(
        -1 to 0, // Forward
        0 to -1, // Left
        0 to 1   // Right
    )

    private val BLACK_MAN_DIRS = arrayOf(
        1 to 0,  // Forward
        0 to -1, // Left
        0 to 1   // Right
    )

    fun pieceAt(board: String, row: Int, col: Int): DamaPiece? {
        if (row !in 0..7 || col !in 0..7 || board.length != 64) return null
        return DamaPiece.fromChar(board[row * 8 + col])
    }

    fun countPieces(board: String): DamaPieceSummary {
        var wMen = 0
        var wKings = 0
        var bMen = 0
        var bKings = 0
        for (c in board) {
            when (c) {
                'w' -> wMen++
                'W' -> wKings++
                'b' -> bMen++
                'B' -> bKings++
            }
        }
        return DamaPieceSummary(wMen, wKings, bMen, bKings)
    }

    /**
     * Generates all legal full-turn moves for [color] on [board], strictly enforcing the
     * mandatory maximum-capture rule.
     */
    fun getLegalMoves(board: String, color: DamaColor): List<DamaTurnMove> {
        if (board.length != 64) return emptyList()
        val chars = board.toCharArray()
        val allCaptures = mutableListOf<DamaTurnMove>()
        var globalMaxCaptures = 0

        for (r in 0..7) {
            for (c in 0..7) {
                val p = DamaPiece.fromChar(chars[r * 8 + c]) ?: continue
                if (p.color != color) continue
                val startSq = DamaSquare(r, c)
                val pieceChains = mutableListOf<DamaTurnMove>()
                dfsCaptures(
                    chars = chars,
                    startSq = startSq,
                    curRow = r,
                    curCol = c,
                    piece = p,
                    lastDr = 0,
                    lastDc = 0,
                    stepsSoFar = mutableListOf(),
                    outMoves = pieceChains
                )
                for (move in pieceChains) {
                    if (move.capturedCount > globalMaxCaptures) {
                        globalMaxCaptures = move.capturedCount
                        allCaptures.clear()
                        allCaptures.add(move)
                    } else if (move.capturedCount == globalMaxCaptures && move.capturedCount > 0) {
                        allCaptures.add(move)
                    }
                }
            }
        }

        if (globalMaxCaptures > 0) {
            return allCaptures
        }

        // No captures available -> generate quiet orthogonal moves
        val quietMoves = mutableListOf<DamaTurnMove>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = DamaPiece.fromChar(chars[r * 8 + c]) ?: continue
                if (p.color != color) continue
                val from = DamaSquare(r, c)
                if (!p.isKing) {
                    val dirs = if (color == DamaColor.WHITE) WHITE_MAN_DIRS else BLACK_MAN_DIRS
                    for ((dr, dc) in dirs) {
                        val nr = r + dr
                        val nc = c + dc
                        if (nr in 0..7 && nc in 0..7 && chars[nr * 8 + nc] == '.') {
                            val nextChars = chars.copyOf()
                            nextChars[r * 8 + c] = '.'
                            val promoted = shouldPromote(p, nr)
                            nextChars[nr * 8 + nc] = if (promoted) {
                                DamaPiece(color, isKing = true).toChar()
                            } else {
                                p.toChar()
                            }
                            val to = DamaSquare(nr, nc)
                            quietMoves.add(
                                DamaTurnMove(
                                    from = from,
                                    to = to,
                                    steps = listOf(DamaJumpStep(from, to, captured = null)),
                                    capturedCount = 0,
                                    resultingBoard = String(nextChars)
                                )
                            )
                        }
                    }
                } else {
                    for ((dr, dc) in ALL_ORTHO_DIRS) {
                        var nr = r + dr
                        var nc = c + dc
                        while (nr in 0..7 && nc in 0..7 && chars[nr * 8 + nc] == '.') {
                            val nextChars = chars.copyOf()
                            nextChars[r * 8 + c] = '.'
                            nextChars[nr * 8 + nc] = p.toChar()
                            val to = DamaSquare(nr, nc)
                            quietMoves.add(
                                DamaTurnMove(
                                    from = from,
                                    to = to,
                                    steps = listOf(DamaJumpStep(from, to, captured = null)),
                                    capturedCount = 0,
                                    resultingBoard = String(nextChars)
                                )
                            )
                            nr += dr
                            nc += dc
                        }
                    }
                }
            }
        }
        return quietMoves
    }

    fun getLegalMoves(state: DamaGameState): List<DamaTurnMove> {
        if (state.status != RoomStatus.PLAYING) return emptyList()
        return getLegalMoves(state.board, state.currentTurn)
    }

    private fun shouldPromote(piece: DamaPiece, landingRow: Int): Boolean {
        if (piece.isKing) return false
        return (piece.color == DamaColor.WHITE && landingRow == 0) ||
            (piece.color == DamaColor.BLACK && landingRow == 7)
    }

    private fun dfsCaptures(
        chars: CharArray,
        startSq: DamaSquare,
        curRow: Int,
        curCol: Int,
        piece: DamaPiece,
        lastDr: Int,
        lastDc: Int,
        stepsSoFar: MutableList<DamaJumpStep>,
        outMoves: MutableList<DamaTurnMove>
    ) {
        var foundContinuation = false
        val fromSq = DamaSquare(curRow, curCol)

        if (!piece.isKing) {
            val dirs = if (piece.color == DamaColor.WHITE) WHITE_MAN_DIRS else BLACK_MAN_DIRS
            for ((dr, dc) in dirs) {
                val midR = curRow + dr
                val midC = curCol + dc
                val landR = curRow + 2 * dr
                val landC = curCol + 2 * dc
                if (landR !in 0..7 || landC !in 0..7) continue
                val midPiece = DamaPiece.fromChar(chars[midR * 8 + midC]) ?: continue
                if (midPiece.color == piece.color) continue
                if (chars[landR * 8 + landC] != '.') continue

                foundContinuation = true
                val origFrom = chars[curRow * 8 + curCol]
                val origMid = chars[midR * 8 + midC]
                chars[curRow * 8 + curCol] = '.'
                chars[midR * 8 + midC] = '.'
                chars[landR * 8 + landC] = piece.toChar()

                stepsSoFar.add(
                    DamaJumpStep(
                        from = fromSq,
                        to = DamaSquare(landR, landC),
                        captured = DamaSquare(midR, midC)
                    )
                )
                dfsCaptures(
                    chars = chars,
                    startSq = startSq,
                    curRow = landR,
                    curCol = landC,
                    piece = piece,
                    lastDr = dr,
                    lastDc = dc,
                    stepsSoFar = stepsSoFar,
                    outMoves = outMoves
                )
                stepsSoFar.removeAt(stepsSoFar.lastIndex)

                chars[landR * 8 + landC] = '.'
                chars[midR * 8 + midC] = origMid
                chars[curRow * 8 + curCol] = origFrom
            }
        } else {
            for ((dr, dc) in ALL_ORTHO_DIRS) {
                // Dama cannot immediately reverse 180 degrees during a multi-capture chain
                if (lastDr != 0 || lastDc != 0) {
                    if (dr == -lastDr && dc == -lastDc) continue
                }
                var scanR = curRow + dr
                var scanC = curCol + dc
                while (scanR in 0..7 && scanC in 0..7 && chars[scanR * 8 + scanC] == '.') {
                    scanR += dr
                    scanC += dc
                }
                if (scanR !in 0..7 || scanC !in 0..7) continue
                val targetPiece = DamaPiece.fromChar(chars[scanR * 8 + scanC]) ?: continue
                if (targetPiece.color == piece.color) continue

                val enemyR = scanR
                val enemyC = scanC
                val origFrom = chars[curRow * 8 + curCol]
                val origEnemy = chars[enemyR * 8 + enemyC]

                var landR = enemyR + dr
                var landC = enemyC + dc
                while (landR in 0..7 && landC in 0..7 && chars[landR * 8 + landC] == '.') {
                    foundContinuation = true
                    chars[curRow * 8 + curCol] = '.'
                    chars[enemyR * 8 + enemyC] = '.'
                    chars[landR * 8 + landC] = piece.toChar()

                    stepsSoFar.add(
                        DamaJumpStep(
                            from = fromSq,
                            to = DamaSquare(landR, landC),
                            captured = DamaSquare(enemyR, enemyC)
                        )
                    )
                    dfsCaptures(
                        chars = chars,
                        startSq = startSq,
                        curRow = landR,
                        curCol = landC,
                        piece = piece,
                        lastDr = dr,
                        lastDc = dc,
                        stepsSoFar = stepsSoFar,
                        outMoves = outMoves
                    )
                    stepsSoFar.removeAt(stepsSoFar.lastIndex)

                    chars[landR * 8 + landC] = '.'
                    chars[enemyR * 8 + enemyC] = origEnemy
                    chars[curRow * 8 + curCol] = origFrom

                    landR += dr
                    landC += dc
                }
            }
        }

        if (!foundContinuation && stepsSoFar.isNotEmpty()) {
            val finalChars = chars.copyOf()
            if (shouldPromote(piece, curRow)) {
                finalChars[curRow * 8 + curCol] = DamaPiece(piece.color, isKing = true).toChar()
            }
            outMoves.add(
                DamaTurnMove(
                    from = startSq,
                    to = DamaSquare(curRow, curCol),
                    steps = stepsSoFar.toList(),
                    capturedCount = stepsSoFar.size,
                    resultingBoard = String(finalChars)
                )
            )
        }
    }

    /**
     * Applies a single visual jump step to a board string (used for live step-by-step animation
     * while the player is in the middle of a multi-capture sequence).
     */
    fun applyIntermediateStep(board: String, step: DamaJumpStep): String {
        if (board.length != 64) return board
        val chars = board.toCharArray()
        val moving = chars[step.from.index]
        chars[step.from.index] = '.'
        step.captured?.let { chars[it.index] = '.' }
        chars[step.to.index] = moving
        return String(chars)
    }

    fun deductElapsedTime(state: DamaGameState, nowMs: Long): Pair<Long, Long> {
        if (state.status != RoomStatus.PLAYING ||
            state.timeControl == DamaTimeControl.UNLIMITED ||
            state.turnStartedAtMs <= 0L
        ) {
            return state.whiteTimeLeftMs to state.blackTimeLeftMs
        }
        val elapsed = (nowMs - state.turnStartedAtMs).coerceAtLeast(0L)
        return if (state.currentTurn == DamaColor.WHITE) {
            (state.whiteTimeLeftMs - elapsed).coerceAtLeast(0L) to state.blackTimeLeftMs
        } else {
            state.whiteTimeLeftMs to (state.blackTimeLeftMs - elapsed).coerceAtLeast(0L)
        }
    }

    fun applyMove(state: DamaGameState, move: DamaTurnMove, nowMs: Long): DamaGameState? {
        if (state.status != RoomStatus.PLAYING) return null
        val (newWTime, newBTime) = deductElapsedTime(state, nowMs)
        val mover = state.currentTurn
        val nextTurn = mover.opposite()
        val nextBoard = move.resultingBoard
        val summary = countPieces(nextBoard)

        val opponentTotal = if (nextTurn == DamaColor.WHITE) summary.whiteTotal else summary.blackTotal
        val moverWinnerCode = if (mover == DamaColor.WHITE) 1 else 2

        val (nextStatus, winner, winReason) = when {
            opponentTotal == 0 -> Triple(RoomStatus.FINISHED, moverWinnerCode, DamaWinReason.ELIMINATION)
            summary.whiteTotal == 1 && summary.blackTotal == 1 ->
                Triple(RoomStatus.FINISHED, 3, DamaWinReason.DRAW_ONE_VS_ONE)
            getLegalMoves(nextBoard, nextTurn).isEmpty() ->
                Triple(RoomStatus.FINISHED, moverWinnerCode, DamaWinReason.BLOCKED)
            else -> Triple(RoomStatus.PLAYING, 0, DamaWinReason.NONE)
        }

        return state.copy(
            board = nextBoard,
            currentTurn = nextTurn,
            whiteTimeLeftMs = newWTime,
            blackTimeLeftMs = newBTime,
            turnStartedAtMs = if (nextStatus == RoomStatus.PLAYING) nowMs else state.turnStartedAtMs,
            lastMoveFrom = move.from.algebraic,
            lastMoveTo = move.to.algebraic,
            moveCount = state.moveCount + 1,
            status = nextStatus,
            winner = winner,
            winReason = winReason
        )
    }

    fun resetForRematch(state: DamaGameState, nowMs: Long): DamaGameState {
        val initialTime = state.timeControl.millis
        return state.copy(
            status = RoomStatus.PLAYING,
            hostIsWhite = !state.hostIsWhite,
            board = INITIAL_BOARD,
            currentTurn = DamaColor.WHITE,
            whiteTimeLeftMs = initialTime,
            blackTimeLeftMs = initialTime,
            turnStartedAtMs = nowMs,
            lastMoveFrom = "",
            lastMoveTo = "",
            moveCount = 0,
            winner = 0,
            winReason = DamaWinReason.NONE,
            rematchHostRequested = false,
            rematchGuestRequested = false
        )
    }
}

package com.example.chess

import com.example.engine.RoomStatus
import kotlin.math.abs

data class CapturedSummary(
    val capturedByWhite: List<ChessPieceType>, // Black pieces captured by White
    val capturedByBlack: List<ChessPieceType>, // White pieces captured by Black
    val whiteAdvantage: Int // positive if White is ahead, negative if Black is ahead
)

object ChessEngine {

    const val INITIAL_BOARD =
        "rnbqkbnr" +
        "pppppppp" +
        "........" +
        "........" +
        "........" +
        "........" +
        "PPPPPPPP" +
        "RNBQKBNR"

    private val KNIGHT_OFFSETS = arrayOf(
        intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
        intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1)
    )

    private val KING_OFFSETS = arrayOf(
        intArrayOf(-1, -1), intArrayOf(-1, 0), intArrayOf(-1, 1),
        intArrayOf(0, -1), intArrayOf(0, 1),
        intArrayOf(1, -1), intArrayOf(1, 0), intArrayOf(1, 1)
    )

    private val ROOK_DIRS = arrayOf(
        intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1)
    )

    private val BISHOP_DIRS = arrayOf(
        intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1)
    )

    fun pieceAt(board: String, row: Int, col: Int): ChessPiece? {
        if (row !in 0..7 || col !in 0..7 || board.length != 64) return null
        return ChessPiece.fromChar(board[row * 8 + col])
    }

    fun findKing(board: String, color: ChessColor): ChessSquare? {
        val target = if (color == ChessColor.WHITE) 'K' else 'k'
        val idx = board.indexOf(target)
        if (idx < 0) return null
        return ChessSquare(idx / 8, idx % 8)
    }

    fun isSquareAttacked(board: String, row: Int, col: Int, byColor: ChessColor): Boolean {
        // Pawn attacks
        val pawnRow = if (byColor == ChessColor.WHITE) row + 1 else row - 1
        val pawnChar = if (byColor == ChessColor.WHITE) 'P' else 'p'
        if (pawnRow in 0..7) {
            if (col - 1 >= 0 && board[pawnRow * 8 + col - 1] == pawnChar) return true
            if (col + 1 <= 7 && board[pawnRow * 8 + col + 1] == pawnChar) return true
        }

        // Knight attacks
        val knightChar = if (byColor == ChessColor.WHITE) 'N' else 'n'
        for (d in KNIGHT_OFFSETS) {
            val r = row + d[0]
            val c = col + d[1]
            if (r in 0..7 && c in 0..7 && board[r * 8 + c] == knightChar) return true
        }

        // King attacks
        val kingChar = if (byColor == ChessColor.WHITE) 'K' else 'k'
        for (d in KING_OFFSETS) {
            val r = row + d[0]
            val c = col + d[1]
            if (r in 0..7 && c in 0..7 && board[r * 8 + c] == kingChar) return true
        }

        // Rook / Queen orthogonal attacks
        val rookChar = if (byColor == ChessColor.WHITE) 'R' else 'r'
        val queenChar = if (byColor == ChessColor.WHITE) 'Q' else 'q'
        for (d in ROOK_DIRS) {
            var r = row + d[0]
            var c = col + d[1]
            while (r in 0..7 && c in 0..7) {
                val ch = board[r * 8 + c]
                if (ch != '.') {
                    if (ch == rookChar || ch == queenChar) return true
                    break
                }
                r += d[0]
                c += d[1]
            }
        }

        // Bishop / Queen diagonal attacks
        val bishopChar = if (byColor == ChessColor.WHITE) 'B' else 'b'
        for (d in BISHOP_DIRS) {
            var r = row + d[0]
            var c = col + d[1]
            while (r in 0..7 && c in 0..7) {
                val ch = board[r * 8 + c]
                if (ch != '.') {
                    if (ch == bishopChar || ch == queenChar) return true
                    break
                }
                r += d[0]
                c += d[1]
            }
        }

        return false
    }

    fun isInCheck(board: String, color: ChessColor): Boolean {
        val king = findKing(board, color) ?: return false
        return isSquareAttacked(board, king.row, king.col, color.opposite())
    }

    fun getLegalMoves(state: ChessGameState): List<ChessMove> {
        if (state.board.length != 64) return emptyList()
        val moves = ArrayList<ChessMove>(40)
        for (r in 0..7) {
            for (c in 0..7) {
                val piece = pieceAt(state.board, r, c)
                if (piece != null && piece.color == state.currentTurn) {
                    collectLegalMovesFrom(state, r, c, piece, moves)
                }
            }
        }
        return moves
    }

    fun getLegalMovesFrom(state: ChessGameState, row: Int, col: Int): List<ChessMove> {
        val piece = pieceAt(state.board, row, col) ?: return emptyList()
        if (piece.color != state.currentTurn) return emptyList()
        val moves = ArrayList<ChessMove>(20)
        collectLegalMovesFrom(state, row, col, piece, moves)
        return moves
    }

    private fun collectLegalMovesFrom(
        state: ChessGameState,
        r: Int,
        c: Int,
        piece: ChessPiece,
        out: MutableList<ChessMove>
    ) {
        val pseudo = ArrayList<ChessMove>(24)
        val board = state.board
        val color = piece.color
        val enemy = color.opposite()

        when (piece.type) {
            ChessPieceType.PAWN -> {
                val dir = if (color == ChessColor.WHITE) -1 else 1
                val startRow = if (color == ChessColor.WHITE) 6 else 1
                val promoRow = if (color == ChessColor.WHITE) 0 else 7
                val nr = r + dir
                if (nr in 0..7) {
                    // Forward 1
                    if (board[nr * 8 + c] == '.') {
                        addPawnMove(pseudo, r, c, nr, c, promoRow)
                        // Forward 2 from start rank
                        val nr2 = r + 2 * dir
                        if (r == startRow && nr2 in 0..7 && board[nr2 * 8 + c] == '.') {
                            pseudo.add(ChessMove(r, c, nr2, c))
                        }
                    }
                    // Diagonal captures + en passant
                    val epSq = ChessSquare.fromAlgebraic(state.enPassant)
                    for (dc in intArrayOf(-1, 1)) {
                        val nc = c + dc
                        if (nc !in 0..7) continue
                        val target = pieceAt(board, nr, nc)
                        if (target != null && target.color == enemy) {
                            addPawnMove(pseudo, r, c, nr, nc, promoRow)
                        } else if (epSq != null && epSq.row == nr && epSq.col == nc) {
                            pseudo.add(ChessMove(r, c, nr, nc))
                        }
                    }
                }
            }

            ChessPieceType.KNIGHT -> {
                for (d in KNIGHT_OFFSETS) {
                    val nr = r + d[0]
                    val nc = c + d[1]
                    if (nr in 0..7 && nc in 0..7) {
                        val target = pieceAt(board, nr, nc)
                        if (target == null || target.color == enemy) {
                            pseudo.add(ChessMove(r, c, nr, nc))
                        }
                    }
                }
            }

            ChessPieceType.BISHOP -> addSlidingMoves(board, r, c, enemy, BISHOP_DIRS, pseudo)
            ChessPieceType.ROOK -> addSlidingMoves(board, r, c, enemy, ROOK_DIRS, pseudo)
            ChessPieceType.QUEEN -> {
                addSlidingMoves(board, r, c, enemy, ROOK_DIRS, pseudo)
                addSlidingMoves(board, r, c, enemy, BISHOP_DIRS, pseudo)
            }

            ChessPieceType.KING -> {
                for (d in KING_OFFSETS) {
                    val nr = r + d[0]
                    val nc = c + d[1]
                    if (nr in 0..7 && nc in 0..7) {
                        val target = pieceAt(board, nr, nc)
                        if (target == null || target.color == enemy) {
                            pseudo.add(ChessMove(r, c, nr, nc))
                        }
                    }
                }
                // Castling
                val homeRow = if (color == ChessColor.WHITE) 7 else 0
                if (r == homeRow && c == 4 && !isSquareAttacked(board, homeRow, 4, enemy)) {
                    val kingSideFlag = if (color == ChessColor.WHITE) 'K' else 'k'
                    val queenSideFlag = if (color == ChessColor.WHITE) 'Q' else 'q'
                    val rookChar = if (color == ChessColor.WHITE) 'R' else 'r'
                    if (kingSideFlag in state.castling &&
                        board[homeRow * 8 + 7] == rookChar &&
                        board[homeRow * 8 + 5] == '.' &&
                        board[homeRow * 8 + 6] == '.' &&
                        !isSquareAttacked(board, homeRow, 5, enemy) &&
                        !isSquareAttacked(board, homeRow, 6, enemy)
                    ) {
                        pseudo.add(ChessMove(homeRow, 4, homeRow, 6))
                    }
                    if (queenSideFlag in state.castling &&
                        board[homeRow * 8 + 0] == rookChar &&
                        board[homeRow * 8 + 1] == '.' &&
                        board[homeRow * 8 + 2] == '.' &&
                        board[homeRow * 8 + 3] == '.' &&
                        !isSquareAttacked(board, homeRow, 3, enemy) &&
                        !isSquareAttacked(board, homeRow, 2, enemy)
                    ) {
                        pseudo.add(ChessMove(homeRow, 4, homeRow, 2))
                    }
                }
            }
        }

        for (m in pseudo) {
            val nextBoard = applyMoveToBoard(board, m, state.enPassant)
            if (!isInCheck(nextBoard, color)) {
                out.add(m)
            }
        }
    }

    private fun addPawnMove(
        out: MutableList<ChessMove>,
        r: Int,
        c: Int,
        nr: Int,
        nc: Int,
        promoRow: Int
    ) {
        if (nr == promoRow) {
            out.add(ChessMove(r, c, nr, nc, ChessPieceType.QUEEN))
            out.add(ChessMove(r, c, nr, nc, ChessPieceType.ROOK))
            out.add(ChessMove(r, c, nr, nc, ChessPieceType.BISHOP))
            out.add(ChessMove(r, c, nr, nc, ChessPieceType.KNIGHT))
        } else {
            out.add(ChessMove(r, c, nr, nc))
        }
    }

    private fun addSlidingMoves(
        board: String,
        r: Int,
        c: Int,
        enemy: ChessColor,
        dirs: Array<IntArray>,
        out: MutableList<ChessMove>
    ) {
        for (d in dirs) {
            var nr = r + d[0]
            var nc = c + d[1]
            while (nr in 0..7 && nc in 0..7) {
                val target = pieceAt(board, nr, nc)
                if (target == null) {
                    out.add(ChessMove(r, c, nr, nc))
                } else {
                    if (target.color == enemy) {
                        out.add(ChessMove(r, c, nr, nc))
                    }
                    break
                }
                nr += d[0]
                nc += d[1]
            }
        }
    }

    fun applyMoveToBoard(board: String, move: ChessMove, enPassant: String): String {
        val chars = board.toCharArray()
        val fromIdx = move.fromRow * 8 + move.fromCol
        val toIdx = move.toRow * 8 + move.toCol
        val movingChar = chars[fromIdx]
        val piece = ChessPiece.fromChar(movingChar) ?: return board

        // En passant capture removes the passed pawn
        val epSq = ChessSquare.fromAlgebraic(enPassant)
        if (piece.type == ChessPieceType.PAWN && epSq != null &&
            move.toRow == epSq.row && move.toCol == epSq.col && chars[toIdx] == '.'
        ) {
            chars[move.fromRow * 8 + move.toCol] = '.'
        }

        // Castling rook move
        if (piece.type == ChessPieceType.KING && abs(move.toCol - move.fromCol) == 2) {
            val homeRow = move.fromRow
            if (move.toCol == 6) {
                chars[homeRow * 8 + 5] = chars[homeRow * 8 + 7]
                chars[homeRow * 8 + 7] = '.'
            } else if (move.toCol == 2) {
                chars[homeRow * 8 + 3] = chars[homeRow * 8 + 0]
                chars[homeRow * 8 + 0] = '.'
            }
        }

        chars[fromIdx] = '.'
        chars[toIdx] = if (move.promotion != null) {
            move.promotion.toChar(piece.color)
        } else {
            movingChar
        }
        return String(chars)
    }

    fun applyMove(state: ChessGameState, move: ChessMove, nowMs: Long): ChessGameState? {
        if (state.status != RoomStatus.PLAYING) return null
        val legal = getLegalMovesFrom(state, move.fromRow, move.fromCol)
        val matched = legal.firstOrNull {
            it.toRow == move.toRow && it.toCol == move.toCol &&
                (it.promotion == move.promotion || (it.promotion == ChessPieceType.QUEEN && move.promotion == null))
        } ?: return null

        val movingPiece = pieceAt(state.board, matched.fromRow, matched.fromCol) ?: return null
        val capturedPiece = pieceAt(state.board, matched.toRow, matched.toCol)
        val isEpCapture = movingPiece.type == ChessPieceType.PAWN &&
            matched.fromCol != matched.toCol && capturedPiece == null

        val nextBoard = applyMoveToBoard(state.board, matched, state.enPassant)

        // Update castling rights
        var nextCastling = state.castling
        if (movingPiece.type == ChessPieceType.KING) {
            nextCastling = if (movingPiece.color == ChessColor.WHITE) {
                nextCastling.replace("K", "").replace("Q", "")
            } else {
                nextCastling.replace("k", "").replace("q", "")
            }
        }
        if (matched.fromRow == 7 && matched.fromCol == 7 || matched.toRow == 7 && matched.toCol == 7) {
            nextCastling = nextCastling.replace("K", "")
        }
        if (matched.fromRow == 7 && matched.fromCol == 0 || matched.toRow == 7 && matched.toCol == 0) {
            nextCastling = nextCastling.replace("Q", "")
        }
        if (matched.fromRow == 0 && matched.fromCol == 7 || matched.toRow == 0 && matched.toCol == 7) {
            nextCastling = nextCastling.replace("k", "")
        }
        if (matched.fromRow == 0 && matched.fromCol == 0 || matched.toRow == 0 && matched.toCol == 0) {
            nextCastling = nextCastling.replace("q", "")
        }

        // En passant square after 2-step pawn advance
        val nextEnPassant = if (movingPiece.type == ChessPieceType.PAWN && abs(matched.toRow - matched.fromRow) == 2) {
            ChessSquare((matched.fromRow + matched.toRow) / 2, matched.fromCol).toAlgebraic()
        } else {
            ""
        }

        val nextHalfMove = if (movingPiece.type == ChessPieceType.PAWN || capturedPiece != null || isEpCapture) {
            0
        } else {
            state.halfMoveClock + 1
        }

        val (nextWhiteMs, nextBlackMs) = deductElapsedTime(state, nowMs)
        val nextTurn = state.currentTurn.opposite()

        var nextState = state.copy(
            board = nextBoard,
            currentTurn = nextTurn,
            castling = nextCastling,
            enPassant = nextEnPassant,
            halfMoveClock = nextHalfMove,
            whiteTimeLeftMs = nextWhiteMs,
            blackTimeLeftMs = nextBlackMs,
            turnStartedAtMs = nowMs,
            lastMoveFrom = matched.from.toAlgebraic(),
            lastMoveTo = matched.to.toAlgebraic(),
            moveCount = state.moveCount + 1
        )

        // Check game termination
        val nextLegal = getLegalMoves(nextState)
        if (nextLegal.isEmpty()) {
            val inCheck = isInCheck(nextBoard, nextTurn)
            nextState = if (inCheck) {
                nextState.copy(
                    status = RoomStatus.FINISHED,
                    winner = if (state.currentTurn == ChessColor.WHITE) 1 else 2,
                    winReason = ChessWinReason.CHECKMATE
                )
            } else {
                nextState.copy(
                    status = RoomStatus.FINISHED,
                    winner = 3,
                    winReason = ChessWinReason.STALEMATE
                )
            }
        } else if (isInsufficientMaterial(nextBoard)) {
            nextState = nextState.copy(
                status = RoomStatus.FINISHED,
                winner = 3,
                winReason = ChessWinReason.DRAW_MATERIAL
            )
        } else if (nextHalfMove >= 100) {
            nextState = nextState.copy(
                status = RoomStatus.FINISHED,
                winner = 3,
                winReason = ChessWinReason.DRAW_50
            )
        }

        return nextState
    }

    fun isInsufficientMaterial(board: String): Boolean {
        val whitePieces = mutableListOf<Pair<ChessPieceType, Int>>()
        val blackPieces = mutableListOf<Pair<ChessPieceType, Int>>()
        for (i in 0 until 64) {
            val p = ChessPiece.fromChar(board[i]) ?: continue
            if (p.type == ChessPieceType.KING) continue
            if (p.type == ChessPieceType.PAWN || p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN) {
                return false
            }
            val squareParity = ((i / 8) + (i % 8)) % 2
            if (p.color == ChessColor.WHITE) whitePieces.add(p.type to squareParity)
            else blackPieces.add(p.type to squareParity)
        }
        val total = whitePieces.size + blackPieces.size
        if (total == 0) return true // K vs K
        if (total == 1) return true // K+B vs K or K+N vs K
        if (whitePieces.size == 1 && blackPieces.size == 1 &&
            whitePieces[0].first == ChessPieceType.BISHOP &&
            blackPieces[0].first == ChessPieceType.BISHOP &&
            whitePieces[0].second == blackPieces[0].second
        ) {
            return true // K+B vs K+B on same-colored squares
        }
        return false
    }

    fun deductElapsedTime(state: ChessGameState, nowMs: Long): Pair<Long, Long> {
        if (state.timeControl == ChessTimeControl.UNLIMITED || state.turnStartedAtMs <= 0L) {
            return state.whiteTimeLeftMs to state.blackTimeLeftMs
        }
        val elapsed = (nowMs - state.turnStartedAtMs).coerceAtLeast(0L)
        return if (state.currentTurn == ChessColor.WHITE) {
            (state.whiteTimeLeftMs - elapsed).coerceAtLeast(0L) to state.blackTimeLeftMs
        } else {
            state.whiteTimeLeftMs to (state.blackTimeLeftMs - elapsed).coerceAtLeast(0L)
        }
    }

    fun resetForRematch(state: ChessGameState, nowMs: Long): ChessGameState {
        val initMs = state.timeControl.millis
        return state.copy(
            status = RoomStatus.PLAYING,
            hostIsWhite = !state.hostIsWhite,
            board = INITIAL_BOARD,
            currentTurn = ChessColor.WHITE,
            castling = "KQkq",
            enPassant = "",
            halfMoveClock = 0,
            whiteTimeLeftMs = initMs,
            blackTimeLeftMs = initMs,
            turnStartedAtMs = nowMs,
            lastMoveFrom = "",
            lastMoveTo = "",
            moveCount = 0,
            winner = 0,
            winReason = ChessWinReason.NONE,
            rematchHostRequested = false,
            rematchGuestRequested = false
        )
    }

    fun getCapturedSummary(board: String): CapturedSummary {
        val startCounts = mapOf(
            ChessPieceType.QUEEN to 1,
            ChessPieceType.ROOK to 2,
            ChessPieceType.BISHOP to 2,
            ChessPieceType.KNIGHT to 2,
            ChessPieceType.PAWN to 8
        )
        val whiteOnBoard = mutableMapOf<ChessPieceType, Int>()
        val blackOnBoard = mutableMapOf<ChessPieceType, Int>()
        var whiteMat = 0
        var blackMat = 0
        for (ch in board) {
            val p = ChessPiece.fromChar(ch) ?: continue
            if (p.color == ChessColor.WHITE) {
                whiteOnBoard[p.type] = (whiteOnBoard[p.type] ?: 0) + 1
                whiteMat += p.type.materialValue
            } else {
                blackOnBoard[p.type] = (blackOnBoard[p.type] ?: 0) + 1
                blackMat += p.type.materialValue
            }
        }
        val order = listOf(
            ChessPieceType.QUEEN,
            ChessPieceType.ROOK,
            ChessPieceType.BISHOP,
            ChessPieceType.KNIGHT,
            ChessPieceType.PAWN
        )
        val capByWhite = mutableListOf<ChessPieceType>()
        val capByBlack = mutableListOf<ChessPieceType>()
        for (type in order) {
            val expected = startCounts[type] ?: 0
            val missingBlack = (expected - (blackOnBoard[type] ?: 0)).coerceAtLeast(0)
            val missingWhite = (expected - (whiteOnBoard[type] ?: 0)).coerceAtLeast(0)
            repeat(missingBlack) { capByWhite.add(type) }
            repeat(missingWhite) { capByBlack.add(type) }
        }
        return CapturedSummary(
            capturedByWhite = capByWhite,
            capturedByBlack = capByBlack,
            whiteAdvantage = whiteMat - blackMat
        )
    }
}

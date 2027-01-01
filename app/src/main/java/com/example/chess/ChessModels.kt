package com.example.chess

import com.example.engine.BoardTheme
import com.example.engine.BotDifficulty
import com.example.engine.ConnectionMode
import com.example.engine.EmojiReaction
import com.example.engine.PlayerRole
import com.example.engine.RoomStatus

enum class ChessTimeControl(
    val seconds: Int,
    val labelTr: String,
    val shortLabelTr: String
) {
    THREE_MIN(180, "3 Dakika", "3 dk"),
    FIVE_MIN(300, "5 Dakika", "5 dk"),
    TEN_MIN(600, "10 Dakika", "10 dk"),
    UNLIMITED(0, "Süresiz", "Süresiz");

    val millis: Long get() = seconds * 1000L

    companion object {
        fun fromSeconds(sec: Int): ChessTimeControl =
            entries.firstOrNull { it.seconds == sec } ?: FIVE_MIN
    }
}

enum class ChessColor(val code: String, val labelTr: String) {
    WHITE("W", "Beyaz"),
    BLACK("B", "Siyah");

    fun opposite(): ChessColor = if (this == WHITE) BLACK else WHITE

    companion object {
        fun fromCode(raw: String?): ChessColor = if (raw == "B") BLACK else WHITE
    }
}

enum class ChessPieceType(val materialValue: Int, val labelTr: String) {
    PAWN(1, "Piyon"),
    KNIGHT(3, "At"),
    BISHOP(3, "Fil"),
    ROOK(5, "Kale"),
    QUEEN(9, "Vezir"),
    KING(0, "Şah");

    fun toChar(color: ChessColor): Char {
        val c = when (this) {
            PAWN -> 'P'
            KNIGHT -> 'N'
            BISHOP -> 'B'
            ROOK -> 'R'
            QUEEN -> 'Q'
            KING -> 'K'
        }
        return if (color == ChessColor.WHITE) c else c.lowercaseChar()
    }
}

data class ChessPiece(
    val color: ChessColor,
    val type: ChessPieceType
) {
    fun toChar(): Char = type.toChar(color)

    companion object {
        fun fromChar(ch: Char): ChessPiece? = when (ch) {
            'P' -> ChessPiece(ChessColor.WHITE, ChessPieceType.PAWN)
            'N' -> ChessPiece(ChessColor.WHITE, ChessPieceType.KNIGHT)
            'B' -> ChessPiece(ChessColor.WHITE, ChessPieceType.BISHOP)
            'R' -> ChessPiece(ChessColor.WHITE, ChessPieceType.ROOK)
            'Q' -> ChessPiece(ChessColor.WHITE, ChessPieceType.QUEEN)
            'K' -> ChessPiece(ChessColor.WHITE, ChessPieceType.KING)
            'p' -> ChessPiece(ChessColor.BLACK, ChessPieceType.PAWN)
            'n' -> ChessPiece(ChessColor.BLACK, ChessPieceType.KNIGHT)
            'b' -> ChessPiece(ChessColor.BLACK, ChessPieceType.BISHOP)
            'r' -> ChessPiece(ChessColor.BLACK, ChessPieceType.ROOK)
            'q' -> ChessPiece(ChessColor.BLACK, ChessPieceType.QUEEN)
            'k' -> ChessPiece(ChessColor.BLACK, ChessPieceType.KING)
            else -> null
        }
    }
}

data class ChessSquare(val row: Int, val col: Int) {
    fun isInBounds(): Boolean = row in 0..7 && col in 0..7
    fun toIndex(): Int = row * 8 + col
    fun toAlgebraic(): String = "${'a' + col}${8 - row}"

    companion object {
        fun fromAlgebraic(sq: String): ChessSquare? {
            if (sq.length != 2) return null
            val col = sq[0] - 'a'
            val row = 8 - (sq[1] - '0')
            if (row !in 0..7 || col !in 0..7) return null
            return ChessSquare(row, col)
        }
    }
}

data class ChessMove(
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val promotion: ChessPieceType? = null
) {
    val from: ChessSquare get() = ChessSquare(fromRow, fromCol)
    val to: ChessSquare get() = ChessSquare(toRow, toCol)
}

enum class ChessWinReason(val labelTr: String) {
    NONE(""),
    CHECKMATE("Şah Mat"),
    STALEMATE("Pat — Beraberlik"),
    DRAW_MATERIAL("Yetersiz Taş — Beraberlik"),
    DRAW_50("50 Hamle Kuralı — Beraberlik"),
    TIMEOUT("Süre Doldu"),
    RESIGN("Rakip Oyundan Çekildi");

    companion object {
        fun fromRaw(raw: String?): ChessWinReason =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class ChessGameState(
    val roomCode: String = "",
    val connectionMode: ConnectionMode = ConnectionMode.OFFLINE_BOT,
    val localRole: PlayerRole = PlayerRole.HOST,
    val status: RoomStatus = RoomStatus.WAITING,
    val timeControl: ChessTimeControl = ChessTimeControl.FIVE_MIN,
    val theme: BoardTheme = BoardTheme.MINIMAL_NORDIC,
    val botDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
    val hostId: String = "",
    val hostName: String = "Oyuncu",
    val hostReady: Boolean = false,
    val guestId: String = "",
    val guestName: String = "",
    val guestReady: Boolean = false,
    val hostIsWhite: Boolean = true,
    val board: String = ChessEngine.INITIAL_BOARD,
    val currentTurn: ChessColor = ChessColor.WHITE,
    val castling: String = "KQkq",
    val enPassant: String = "",
    val halfMoveClock: Int = 0,
    val whiteTimeLeftMs: Long = 300_000L,
    val blackTimeLeftMs: Long = 300_000L,
    val turnStartedAtMs: Long = 0L,
    val lastMoveFrom: String = "",
    val lastMoveTo: String = "",
    val moveCount: Int = 0,
    val winner: Int = 0, // 0=none, 1=White, 2=Black, 3=Draw
    val winReason: ChessWinReason = ChessWinReason.NONE,
    val rematchHostRequested: Boolean = false,
    val rematchGuestRequested: Boolean = false,
    val spectatorCount: Int = 0,
    val lastReaction: EmojiReaction? = null,
    val shareUrl: String = ""
) {
    val myColor: ChessColor?
        get() = when (localRole) {
            PlayerRole.HOST -> if (hostIsWhite) ChessColor.WHITE else ChessColor.BLACK
            PlayerRole.GUEST -> if (hostIsWhite) ChessColor.BLACK else ChessColor.WHITE
            PlayerRole.SPECTATOR -> null
        }

    val isMyTurn: Boolean
        get() = status == RoomStatus.PLAYING && myColor == currentTurn

    val whitePlayerName: String
        get() = if (hostIsWhite) hostName else guestName.ifBlank { "Rakip" }

    val blackPlayerName: String
        get() = if (hostIsWhite) guestName.ifBlank { "Rakip" } else hostName
}

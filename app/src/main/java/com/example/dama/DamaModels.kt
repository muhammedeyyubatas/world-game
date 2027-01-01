package com.example.dama

import com.example.engine.BoardTheme
import com.example.engine.BotDifficulty
import com.example.engine.ConnectionMode
import com.example.engine.EmojiReaction
import com.example.engine.PlayerRole
import com.example.engine.RoomStatus

enum class DamaTimeControl(val seconds: Int, val labelTr: String, val shortLabel: String) {
    THREE_MIN(180, "3 Dakika", "3 dk"),
    FIVE_MIN(300, "5 Dakika", "5 dk"),
    TEN_MIN(600, "10 Dakika", "10 dk"),
    UNLIMITED(0, "Süresiz", "Süresiz");

    val millis: Long get() = seconds * 1000L

    companion object {
        fun fromSeconds(seconds: Int): DamaTimeControl =
            entries.firstOrNull { it.seconds == seconds } ?: FIVE_MIN
    }
}

enum class DamaColor(val code: String, val labelTr: String) {
    WHITE("W", "Beyaz"),
    BLACK("B", "Siyah");

    fun opposite(): DamaColor = if (this == WHITE) BLACK else WHITE

    companion object {
        fun fromCode(raw: String): DamaColor =
            if (raw.equals("B", ignoreCase = true)) BLACK else WHITE
    }
}

data class DamaPiece(
    val color: DamaColor,
    val isKing: Boolean
) {
    fun toChar(): Char = when {
        color == DamaColor.WHITE && isKing -> 'W'
        color == DamaColor.WHITE -> 'w'
        isKing -> 'B'
        else -> 'b'
    }

    companion object {
        fun fromChar(c: Char): DamaPiece? = when (c) {
            'w' -> DamaPiece(DamaColor.WHITE, isKing = false)
            'W' -> DamaPiece(DamaColor.WHITE, isKing = true)
            'b' -> DamaPiece(DamaColor.BLACK, isKing = false)
            'B' -> DamaPiece(DamaColor.BLACK, isKing = true)
            else -> null
        }
    }
}

data class DamaSquare(val row: Int, val col: Int) {
    val index: Int get() = row * 8 + col
    val algebraic: String get() = "${'a' + col}${8 - row}"

    companion object {
        fun fromAlgebraic(sq: String): DamaSquare? {
            if (sq.length != 2) return null
            val col = sq[0] - 'a'
            val rank = sq[1] - '0'
            val row = 8 - rank
            if (row !in 0..7 || col !in 0..7) return null
            return DamaSquare(row, col)
        }
    }
}

data class DamaJumpStep(
    val from: DamaSquare,
    val to: DamaSquare,
    val captured: DamaSquare? = null
)

data class DamaTurnMove(
    val from: DamaSquare,
    val to: DamaSquare,
    val steps: List<DamaJumpStep>,
    val capturedCount: Int,
    val resultingBoard: String
)

enum class DamaWinReason(val labelTr: String) {
    NONE(""),
    ELIMINATION("Tüm Taşlar Alındı"),
    BLOCKED("Hamle Kalmadı"),
    DRAW_ONE_VS_ONE("Berabere (1 Taş - 1 Taş)"),
    TIMEOUT("Süre Doldu"),
    RESIGN("Teslim Oldu");

    companion object {
        fun fromRaw(raw: String): DamaWinReason =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class DamaPieceSummary(
    val whiteMen: Int,
    val whiteKings: Int,
    val blackMen: Int,
    val blackKings: Int
) {
    val whiteTotal: Int get() = whiteMen + whiteKings
    val blackTotal: Int get() = blackMen + blackKings
}

data class DamaGameState(
    val roomCode: String = "",
    val connectionMode: ConnectionMode = ConnectionMode.OFFLINE_BOT,
    val localRole: PlayerRole = PlayerRole.HOST,
    val status: RoomStatus = RoomStatus.WAITING,
    val timeControl: DamaTimeControl = DamaTimeControl.FIVE_MIN,
    val theme: BoardTheme = BoardTheme.MINIMAL_NORDIC,
    val botDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
    val hostId: String = "",
    val hostName: String = "Oyuncu 1",
    val hostReady: Boolean = false,
    val guestId: String = "",
    val guestName: String = "",
    val guestReady: Boolean = false,
    val hostIsWhite: Boolean = true,
    val board: String = DamaEngine.INITIAL_BOARD,
    val currentTurn: DamaColor = DamaColor.WHITE,
    val whiteTimeLeftMs: Long = 300_000L,
    val blackTimeLeftMs: Long = 300_000L,
    val turnStartedAtMs: Long = 0L,
    val lastMoveFrom: String = "",
    val lastMoveTo: String = "",
    val moveCount: Int = 0,
    val winner: Int = 0, // 0 = none, 1 = White, 2 = Black, 3 = Draw
    val winReason: DamaWinReason = DamaWinReason.NONE,
    val rematchHostRequested: Boolean = false,
    val rematchGuestRequested: Boolean = false,
    val spectatorCount: Int = 0,
    val lastReaction: EmojiReaction? = null,
    val shareUrl: String = ""
) {
    val whitePlayerName: String
        get() = if (hostIsWhite) hostName else guestName.ifBlank { "Rakip" }

    val blackPlayerName: String
        get() = if (hostIsWhite) guestName.ifBlank { "Rakip" } else hostName

    val myColor: DamaColor?
        get() = when (localRole) {
            PlayerRole.HOST -> if (hostIsWhite) DamaColor.WHITE else DamaColor.BLACK
            PlayerRole.GUEST -> if (hostIsWhite) DamaColor.BLACK else DamaColor.WHITE
            PlayerRole.SPECTATOR -> null
        }

    val isMyTurn: Boolean
        get() = status == RoomStatus.PLAYING && myColor == currentTurn

    val isDraw: Boolean get() = winner == 3
}

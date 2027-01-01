package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.ChessColor
import com.example.chess.ChessEngine
import com.example.chess.ChessGameState
import com.example.chess.ChessMove
import com.example.chess.ChessPiece
import com.example.chess.ChessPieceType
import com.example.chess.ChessSquare
import com.example.engine.EmojiReaction
import com.example.engine.RoomStatus
import com.example.ui.theme.LocalBoardPalette
import kotlin.math.hypot

@Composable
fun ChessBoardCanvas(
    gameState: ChessGameState,
    selectedSquare: ChessSquare?,
    legalMoves: List<ChessMove>,
    floatingReactions: List<EmojiReaction>,
    is3dEnabled: Boolean,
    onSquareTap: (Int, Int) -> Unit,
    onPieceDragStart: (Int, Int) -> Boolean,
    onPieceDragDrop: (fromRow: Int, fromCol: Int, toRow: Int, toCol: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBoardPalette.current
    val flip = gameState.myColor == ChessColor.BLACK
    val textMeasurer = rememberTextMeasurer()

    val lastFrom = remember(gameState.lastMoveFrom) { ChessSquare.fromAlgebraic(gameState.lastMoveFrom) }
    val lastTo = remember(gameState.lastMoveTo) { ChessSquare.fromAlgebraic(gameState.lastMoveTo) }
    val checkedKingSquare = remember(gameState.board, gameState.currentTurn, gameState.status) {
        if (gameState.status != RoomStatus.WAITING && ChessEngine.isInCheck(gameState.board, gameState.currentTurn)) {
            ChessEngine.findKing(gameState.board, gameState.currentTurn)
        } else null
    }
    val targetMap = remember(legalMoves) {
        legalMoves.associateBy { ChessSquare(it.toRow, it.toCol) }
    }

    var draggingFrom by remember { mutableStateOf<ChessSquare?>(null) }
    var draggingPiece by remember { mutableStateOf<ChessPiece?>(null) }
    var dragFingerOffset by remember { mutableStateOf(Offset.Zero) }
    var dragHoverSquare by remember { mutableStateOf<ChessSquare?>(null) }

    val latestState by rememberUpdatedState(gameState)
    val latestIs3d by rememberUpdatedState(is3dEnabled)
    val latestOnTap by rememberUpdatedState(onSquareTap)
    val latestOnDragStart by rememberUpdatedState(onPieceDragStart)
    val latestOnDragDrop by rememberUpdatedState(onPieceDragDrop)

    val reusablePath = remember { Path() }

    val containerModifier = if (is3dEnabled) {
        modifier
            .aspectRatio(1.02f)
            .testTag("chess_board_canvas")
            .semantics { contentDescription = "8x8 Satranç tahtası (3B görünüm)" }
    } else {
        modifier
            .aspectRatio(1f)
            .shadow(10.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(palette.frameOuter)
            .testTag("chess_board_canvas")
            .semantics { contentDescription = "8x8 Satranç tahtası" }
    }

    Box(modifier = containerModifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop * 0.65f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val st = latestState
                        val isFlip = st.myColor == ChessColor.BLACK
                        val proj = BoardProjection(
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            is3d = latestIs3d,
                            padRatio2d = 0.036f
                        )

                        fun toSquare(pos: Offset): ChessSquare? {
                            val norm = proj.unproject(pos.x, pos.y)
                            if (norm.x < 0f || norm.y < 0f || norm.x >= 1f || norm.y >= 1f) return null
                            val vc = (norm.x * 8f).toInt().coerceIn(0, 7)
                            val vr = (norm.y * 8f).toInt().coerceIn(0, 7)
                            val r = if (isFlip) 7 - vr else vr
                            val c = if (isFlip) 7 - vc else vc
                            return ChessSquare(r, c)
                        }

                        val startPos = down.position
                        val startSq = toSquare(startPos)
                        var currentPos = startPos
                        var movedBeyondSlop = false
                        var dragStarted = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                if (dragStarted && startSq != null) {
                                    val dropSq = toSquare(currentPos)
                                    draggingFrom = null
                                    draggingPiece = null
                                    dragHoverSquare = null
                                    if (dropSq != null) {
                                        latestOnDragDrop(startSq.row, startSq.col, dropSq.row, dropSq.col)
                                    }
                                } else {
                                    draggingFrom = null
                                    draggingPiece = null
                                    dragHoverSquare = null
                                    toSquare(currentPos)?.let { sq ->
                                        latestOnTap(sq.row, sq.col)
                                    }
                                }
                                break
                            }
                            currentPos = change.position
                            if (!movedBeyondSlop && hypot(
                                    (currentPos.x - startPos.x).toDouble(),
                                    (currentPos.y - startPos.y).toDouble()
                                ) > slop
                            ) {
                                movedBeyondSlop = true
                                if (startSq != null && latestOnDragStart(startSq.row, startSq.col)) {
                                    val p = ChessEngine.pieceAt(st.board, startSq.row, startSq.col)
                                    if (p != null) {
                                        dragStarted = true
                                        draggingFrom = startSq
                                        draggingPiece = p
                                        dragFingerOffset = currentPos
                                        dragHoverSquare = toSquare(currentPos)
                                    }
                                }
                            }
                            if (dragStarted && change.positionChanged()) {
                                change.consume()
                                dragFingerOffset = currentPos
                                dragHoverSquare = toSquare(currentPos)
                            }
                        }
                    }
                }
        ) {
            val proj = BoardProjection(
                width = size.width,
                height = size.height,
                is3d = is3dEnabled,
                padRatio2d = 0.036f
            )

            // 1. Crafted outer frame / 3D extruded wooden-stone slab
            drawBoardBaseFrame(proj, palette, reusablePath)

            // 2. Draw all 64 squares (tiles + highlights + coordinates) BEFORE upright 3D pieces
            for (visRow in 0..7) {
                for (visCol in 0..7) {
                    val boardRow = if (flip) 7 - visRow else visRow
                    val boardCol = if (flip) 7 - visCol else visCol
                    val sq = ChessSquare(boardRow, boardCol)
                    val isLight = (boardRow + boardCol) % 2 == 0
                    val nx0 = visCol / 8f
                    val ny0 = visRow / 8f
                    val nx1 = (visCol + 1) / 8f
                    val ny1 = (visRow + 1) / 8f

                    proj.fillQuadPath(nx0, ny0, nx1, ny1, reusablePath)
                    drawPath(reusablePath, if (isLight) palette.chessLight else palette.chessDark)

                    // Last move highlight
                    if (sq == lastFrom || sq == lastTo) {
                        drawPath(reusablePath, palette.chessLastMoveSquare)
                    }

                    // Selected square highlight
                    if (sq == selectedSquare) {
                        drawPath(reusablePath, palette.chessSelectedSquare)
                    }

                    // Hovered magnetic target ring during drag
                    if (draggingFrom != null && sq == dragHoverSquare && sq in targetMap) {
                        drawPath(reusablePath, palette.validMoveDot.copy(alpha = 0.34f))
                        drawPath(reusablePath, palette.validMoveDot, style = Stroke(width = 3.5f))
                    }

                    // Checked King radial crimson danger glow
                    if (sq == checkedKingSquare) {
                        val center = proj.project(nx0 + 0.0625f, ny0 + 0.0625f)
                        val cw = proj.cellWidthAt(ny0 + 0.0625f, 8)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(palette.chessCheckColor, Color.Transparent),
                                center = center,
                                radius = cw * 0.62f
                            ),
                            radius = cw * 0.62f,
                            center = center
                        )
                    }

                    // Subtle algebraic rank & file labels on edges
                    val labelColor = if (isLight) palette.chessDark else palette.chessLight
                    val cellW = proj.cellWidthAt(ny0 + 0.0625f, 8)
                    val tl = proj.project(nx0, ny0)
                    val br = proj.project(nx1, ny1)
                    if (visCol == 0) {
                        drawText(
                            textMeasurer = textMeasurer,
                            text = "${8 - boardRow}",
                            topLeft = Offset(tl.x + cellW * 0.08f, tl.y + cellW * 0.04f),
                            style = TextStyle(
                                color = labelColor.copy(alpha = 0.88f),
                                fontSize = (cellW * 0.20f).coerceAtLeast(8f).toSp(),
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (visRow == 7) {
                        val fileLabel = "${'a' + boardCol}"
                        val measured = textMeasurer.measure(
                            fileLabel,
                            style = TextStyle(
                                fontSize = (cellW * 0.20f).coerceAtLeast(8f).toSp(),
                                fontWeight = FontWeight.Bold
                            )
                        )
                        drawText(
                            textMeasurer = textMeasurer,
                            text = fileLabel,
                            topLeft = Offset(
                                br.x - measured.size.width - cellW * 0.09f,
                                br.y - measured.size.height - cellW * 0.04f
                            ),
                            style = TextStyle(
                                color = labelColor.copy(alpha = 0.88f),
                                fontSize = (cellW * 0.20f).coerceAtLeast(8f).toSp(),
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    // Legal move indicators on empty squares (drawn under pieces)
                    val piece = ChessEngine.pieceAt(gameState.board, boardRow, boardCol)
                    if (sq in targetMap && piece == null) {
                        val center = proj.project(nx0 + 0.0625f, ny0 + 0.0625f)
                        val dotR = cellW * 0.16f
                        if (is3dEnabled) {
                            drawOval(
                                color = palette.validMoveDot.copy(alpha = 0.86f),
                                topLeft = Offset(center.x - dotR, center.y - dotR * 0.72f),
                                size = Size(dotR * 2f, dotR * 1.44f)
                            )
                        } else {
                            drawCircle(
                                color = palette.validMoveDot.copy(alpha = 0.84f),
                                radius = dotR,
                                center = center
                            )
                        }
                    }
                }
            }

            // Crisp inner grid border
            proj.fillQuadPath(0f, 0f, 1f, 1f, reusablePath)
            drawPath(reusablePath, palette.frameOuter.copy(alpha = 0.65f), style = Stroke(width = 1.8f))

            // 3. Draw pieces back-to-front (Painter's Algorithm visRow 0..7 so 3D front pieces overlap rear pieces)
            for (visRow in 0..7) {
                for (visCol in 0..7) {
                    val boardRow = if (flip) 7 - visRow else visRow
                    val boardCol = if (flip) 7 - visCol else visCol
                    val sq = ChessSquare(boardRow, boardCol)
                    val piece = ChessEngine.pieceAt(gameState.board, boardRow, boardCol) ?: continue

                    val nxCenter = (visCol + 0.5f) / 8f
                    val nyCenter = (visRow + 0.5f) / 8f
                    val center = proj.project(nxCenter, nyCenter)
                    val cellW = proj.cellWidthAt(nyCenter, 8)
                    val isBeingDragged = sq == draggingFrom

                    // Capture target ring around enemy piece
                    if (sq in targetMap) {
                        val ringR = cellW * 0.44f
                        if (is3dEnabled) {
                            drawOval(
                                color = palette.validMoveDot.copy(alpha = 0.90f),
                                topLeft = Offset(center.x - ringR, center.y - ringR * 0.68f),
                                size = Size(ringR * 2f, ringR * 1.36f),
                                style = Stroke(width = cellW * 0.085f)
                            )
                        } else {
                            drawCircle(
                                color = palette.validMoveDot.copy(alpha = 0.88f),
                                radius = ringR,
                                center = center,
                                style = Stroke(width = cellW * 0.09f)
                            )
                        }
                    }

                    val fillColor = if (piece.color == ChessColor.WHITE) palette.chessWhiteFill else palette.chessBlackFill
                    val strokeColor = if (piece.color == ChessColor.WHITE) palette.chessWhiteStroke else palette.chessBlackStroke

                    if (is3dEnabled) {
                        // Upright depth-scaled 3D piece anchored cleanly to square floor
                        val pieceSize = cellW * 1.08f
                        val anchorTopLeft = Offset(
                            center.x - pieceSize * 0.5f,
                            center.y - pieceSize * 0.78f
                        )
                        drawChessPiece(
                            piece = piece,
                            topLeft = anchorTopLeft,
                            cellSize = pieceSize,
                            fillColor = if (isBeingDragged) fillColor.copy(alpha = 0.30f) else fillColor,
                            strokeColor = if (isBeingDragged) strokeColor.copy(alpha = 0.30f) else strokeColor,
                            is3d = true,
                            isLifted = false
                        )
                    } else {
                        val tl = proj.project(visCol / 8f, visRow / 8f)
                        drawChessPiece(
                            piece = piece,
                            topLeft = tl,
                            cellSize = cellW,
                            fillColor = if (isBeingDragged) fillColor.copy(alpha = 0.28f) else fillColor,
                            strokeColor = if (isBeingDragged) strokeColor.copy(alpha = 0.28f) else strokeColor,
                            is3d = false,
                            isLifted = false
                        )
                    }
                }
            }

            // 4. Floating lifted piece above the player's finger during drag
            val activeDragPiece = draggingPiece
            if (activeDragPiece != null && draggingFrom != null) {
                val cellW = proj.cellWidthAt(0.55f, 8)
                val liftedSize = cellW * 1.24f
                // Ground shadow directly under finger
                drawOval(
                    color = Color.Black.copy(alpha = 0.26f),
                    topLeft = Offset(dragFingerOffset.x - cellW * 0.34f, dragFingerOffset.y - cellW * 0.12f),
                    size = Size(cellW * 0.68f, cellW * 0.28f)
                )
                val liftedTopLeft = Offset(
                    dragFingerOffset.x - liftedSize * 0.5f,
                    dragFingerOffset.y - liftedSize * 0.98f
                )
                drawChessPiece(
                    piece = activeDragPiece,
                    topLeft = liftedTopLeft,
                    cellSize = liftedSize,
                    fillColor = if (activeDragPiece.color == ChessColor.WHITE) palette.chessWhiteFill else palette.chessBlackFill,
                    strokeColor = if (activeDragPiece.color == ChessColor.WHITE) palette.chessWhiteStroke else palette.chessBlackStroke,
                    is3d = is3dEnabled,
                    isLifted = true
                )
            }
        }

        // Floating Emoji Reactions Overlay
        if (floatingReactions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                floatingReactions.forEach { reaction ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.cardSurface.copy(alpha = 0.92f),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = "${reaction.emoji} ${reaction.sender}",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom crisp Staunton-inspired vector silhouettes drawn directly on Canvas with layered
 * specular highlights and 3D pedestal shading so pieces look richly detailed in both 2D and 3D.
 */
fun DrawScope.drawChessPiece(
    piece: ChessPiece,
    topLeft: Offset,
    cellSize: Float,
    fillColor: Color,
    strokeColor: Color,
    is3d: Boolean = false,
    isLifted: Boolean = false
) {
    val x0 = topLeft.x
    val y0 = topLeft.y
    val s = cellSize
    val stroke = Stroke(width = (s * 0.046f).coerceAtLeast(1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round)

    val isWhite = piece.color == ChessColor.WHITE
    val litFill = if (isWhite) {
        Color.White.copy(alpha = fillColor.alpha)
    } else {
        Color(
            red = (fillColor.red + 0.16f).coerceAtMost(1f),
            green = (fillColor.green + 0.16f).coerceAtMost(1f),
            blue = (fillColor.blue + 0.18f).coerceAtMost(1f),
            alpha = fillColor.alpha
        )
    }
    val shadedFill = if (isWhite) {
        Color(
            red = (fillColor.red * 0.84f),
            green = (fillColor.green * 0.84f),
            blue = (fillColor.blue * 0.82f),
            alpha = fillColor.alpha
        )
    } else {
        Color(
            red = (fillColor.red * 0.72f),
            green = (fillColor.green * 0.72f),
            blue = (fillColor.blue * 0.72f),
            alpha = fillColor.alpha
        )
    }

    val pieceBrush = Brush.horizontalGradient(
        colors = listOf(shadedFill, litFill, fillColor, shadedFill),
        startX = x0 + s * 0.18f,
        endX = x0 + s * 0.82f
    )

    // Grounded directional shadow
    if (!isLifted) {
        if (is3d) {
            drawOval(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(x0 + s * 0.18f, y0 + s * 0.76f),
                size = Size(s * 0.72f, s * 0.22f)
            )
            // 3D turned wooden/ivory elliptical pedestal base
            drawOval(
                brush = pieceBrush,
                topLeft = Offset(x0 + s * 0.20f, y0 + s * 0.77f),
                size = Size(s * 0.60f, s * 0.16f)
            )
            drawOval(
                color = strokeColor,
                topLeft = Offset(x0 + s * 0.20f, y0 + s * 0.77f),
                size = Size(s * 0.60f, s * 0.16f),
                style = Stroke(width = stroke.width * 0.85f)
            )
        } else {
            drawOval(
                color = Color.Black.copy(alpha = 0.20f),
                topLeft = Offset(x0 + s * 0.18f, y0 + s * 0.80f),
                size = Size(s * 0.64f, s * 0.13f)
            )
        }
    }

    fun pt(nx: Float, ny: Float) = Offset(x0 + s * nx, y0 + s * ny)

    when (piece.type) {
        ChessPieceType.PAWN -> {
            val body = Path().apply {
                moveTo(x0 + s * 0.25f, y0 + s * 0.84f)
                lineTo(x0 + s * 0.75f, y0 + s * 0.84f)
                lineTo(x0 + s * 0.71f, y0 + s * 0.74f)
                quadraticTo(x0 + s * 0.61f, y0 + s * 0.65f, x0 + s * 0.59f, y0 + s * 0.48f)
                lineTo(x0 + s * 0.64f, y0 + s * 0.44f)
                lineTo(x0 + s * 0.36f, y0 + s * 0.44f)
                lineTo(x0 + s * 0.41f, y0 + s * 0.48f)
                quadraticTo(x0 + s * 0.39f, y0 + s * 0.65f, x0 + s * 0.29f, y0 + s * 0.74f)
                close()
            }
            drawPath(body, pieceBrush, style = Fill)
            drawPath(body, strokeColor, style = stroke)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(litFill, fillColor, shadedFill),
                    center = pt(0.45f, 0.27f),
                    radius = s * 0.22f
                ),
                radius = s * 0.155f,
                center = pt(0.50f, 0.31f)
            )
            drawCircle(strokeColor, radius = s * 0.155f, center = pt(0.50f, 0.31f), style = stroke)
            drawLine(strokeColor, pt(0.32f, 0.75f), pt(0.68f, 0.75f), strokeWidth = stroke.width * 0.75f)
        }

        ChessPieceType.ROOK -> {
            val rook = Path().apply {
                moveTo(x0 + s * 0.22f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.78f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.74f, y0 + s * 0.74f)
                lineTo(x0 + s * 0.67f, y0 + s * 0.68f)
                lineTo(x0 + s * 0.67f, y0 + s * 0.38f)
                lineTo(x0 + s * 0.74f, y0 + s * 0.32f)
                lineTo(x0 + s * 0.74f, y0 + s * 0.17f)
                lineTo(x0 + s * 0.62f, y0 + s * 0.17f)
                lineTo(x0 + s * 0.62f, y0 + s * 0.25f)
                lineTo(x0 + s * 0.55f, y0 + s * 0.25f)
                lineTo(x0 + s * 0.55f, y0 + s * 0.17f)
                lineTo(x0 + s * 0.45f, y0 + s * 0.17f)
                lineTo(x0 + s * 0.45f, y0 + s * 0.25f)
                lineTo(x0 + s * 0.38f, y0 + s * 0.25f)
                lineTo(x0 + s * 0.38f, y0 + s * 0.17f)
                lineTo(x0 + s * 0.26f, y0 + s * 0.17f)
                lineTo(x0 + s * 0.26f, y0 + s * 0.32f)
                lineTo(x0 + s * 0.33f, y0 + s * 0.38f)
                lineTo(x0 + s * 0.33f, y0 + s * 0.68f)
                lineTo(x0 + s * 0.26f, y0 + s * 0.74f)
                close()
            }
            drawPath(rook, pieceBrush, style = Fill)
            drawPath(rook, strokeColor, style = stroke)
            drawLine(strokeColor, pt(0.32f, 0.71f), pt(0.68f, 0.71f), strokeWidth = stroke.width * 0.8f)
            drawLine(strokeColor, pt(0.34f, 0.38f), pt(0.66f, 0.38f), strokeWidth = stroke.width * 0.75f)
        }

        ChessPieceType.KNIGHT -> {
            val knight = Path().apply {
                moveTo(x0 + s * 0.22f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.78f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.75f, y0 + s * 0.73f)
                quadraticTo(x0 + s * 0.77f, y0 + s * 0.44f, x0 + s * 0.64f, y0 + s * 0.24f)
                lineTo(x0 + s * 0.56f, y0 + s * 0.14f)
                lineTo(x0 + s * 0.50f, y0 + s * 0.21f)
                lineTo(x0 + s * 0.43f, y0 + s * 0.15f)
                lineTo(x0 + s * 0.39f, y0 + s * 0.24f)
                quadraticTo(x0 + s * 0.25f, y0 + s * 0.34f, x0 + s * 0.21f, y0 + s * 0.48f)
                quadraticTo(x0 + s * 0.23f, y0 + s * 0.56f, x0 + s * 0.33f, y0 + s * 0.53f)
                lineTo(x0 + s * 0.47f, y0 + s * 0.45f)
                quadraticTo(x0 + s * 0.44f, y0 + s * 0.58f, x0 + s * 0.30f, y0 + s * 0.73f)
                close()
            }
            drawPath(knight, pieceBrush, style = Fill)
            drawPath(knight, strokeColor, style = stroke)
            drawCircle(strokeColor, radius = s * 0.032f, center = pt(0.39f, 0.35f))
            drawLine(strokeColor, pt(0.29f, 0.74f), pt(0.74f, 0.74f), strokeWidth = stroke.width * 0.75f)
        }

        ChessPieceType.BISHOP -> {
            val bishop = Path().apply {
                moveTo(x0 + s * 0.23f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.77f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.72f, y0 + s * 0.74f)
                lineTo(x0 + s * 0.62f, y0 + s * 0.66f)
                quadraticTo(x0 + s * 0.72f, y0 + s * 0.45f, x0 + s * 0.50f, y0 + s * 0.22f)
                quadraticTo(x0 + s * 0.28f, y0 + s * 0.45f, x0 + s * 0.38f, y0 + s * 0.66f)
                lineTo(x0 + s * 0.28f, y0 + s * 0.74f)
                close()
            }
            drawPath(bishop, pieceBrush, style = Fill)
            drawPath(bishop, strokeColor, style = stroke)
            drawCircle(litFill, radius = s * 0.065f, center = pt(0.50f, 0.16f))
            drawCircle(strokeColor, radius = s * 0.065f, center = pt(0.50f, 0.16f), style = stroke)
            drawLine(strokeColor, pt(0.45f, 0.46f), pt(0.58f, 0.34f), strokeWidth = stroke.width * 0.9f, cap = StrokeCap.Round)
            drawLine(strokeColor, pt(0.37f, 0.68f), pt(0.63f, 0.68f), strokeWidth = stroke.width * 0.8f)
        }

        ChessPieceType.QUEEN -> {
            val queen = Path().apply {
                moveTo(x0 + s * 0.21f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.79f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.74f, y0 + s * 0.73f)
                lineTo(x0 + s * 0.82f, y0 + s * 0.30f)
                lineTo(x0 + s * 0.64f, y0 + s * 0.52f)
                lineTo(x0 + s * 0.63f, y0 + s * 0.22f)
                lineTo(x0 + s * 0.50f, y0 + s * 0.49f)
                lineTo(x0 + s * 0.37f, y0 + s * 0.22f)
                lineTo(x0 + s * 0.36f, y0 + s * 0.52f)
                lineTo(x0 + s * 0.18f, y0 + s * 0.30f)
                lineTo(x0 + s * 0.26f, y0 + s * 0.73f)
                close()
            }
            drawPath(queen, pieceBrush, style = Fill)
            drawPath(queen, strokeColor, style = stroke)
            val pearls = listOf(pt(0.18f, 0.25f), pt(0.37f, 0.17f), pt(0.63f, 0.17f), pt(0.82f, 0.25f))
            pearls.forEach { p ->
                drawCircle(litFill, radius = s * 0.048f, center = p)
                drawCircle(strokeColor, radius = s * 0.048f, center = p, style = stroke)
            }
            drawLine(strokeColor, pt(0.28f, 0.73f), pt(0.72f, 0.73f), strokeWidth = stroke.width * 0.85f)
        }

        ChessPieceType.KING -> {
            drawLine(strokeColor, pt(0.50f, 0.10f), pt(0.50f, 0.28f), strokeWidth = stroke.width * 1.2f, cap = StrokeCap.Round)
            drawLine(strokeColor, pt(0.41f, 0.17f), pt(0.59f, 0.17f), strokeWidth = stroke.width * 1.2f, cap = StrokeCap.Round)

            val king = Path().apply {
                moveTo(x0 + s * 0.22f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.78f, y0 + s * 0.85f)
                lineTo(x0 + s * 0.74f, y0 + s * 0.72f)
                quadraticTo(x0 + s * 0.85f, y0 + s * 0.44f, x0 + s * 0.68f, y0 + s * 0.33f)
                quadraticTo(x0 + s * 0.56f, y0 + s * 0.28f, x0 + s * 0.50f, y0 + s * 0.38f)
                quadraticTo(x0 + s * 0.44f, y0 + s * 0.28f, x0 + s * 0.32f, y0 + s * 0.33f)
                quadraticTo(x0 + s * 0.15f, y0 + s * 0.44f, x0 + s * 0.26f, y0 + s * 0.72f)
                close()
            }
            drawPath(king, pieceBrush, style = Fill)
            drawPath(king, strokeColor, style = stroke)
            drawLine(strokeColor, pt(0.27f, 0.72f), pt(0.73f, 0.72f), strokeWidth = stroke.width * 0.85f)
            drawLine(strokeColor, pt(0.50f, 0.39f), pt(0.50f, 0.71f), strokeWidth = stroke.width * 0.75f)
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dama.DamaColor
import com.example.dama.DamaEngine
import com.example.dama.DamaGameState
import com.example.dama.DamaPiece
import com.example.dama.DamaSquare
import com.example.engine.EmojiReaction
import com.example.ui.theme.LocalBoardPalette
import kotlin.math.hypot

@Composable
fun DamaBoardCanvas(
    gameState: DamaGameState,
    displayedBoard: String,
    selectedSquare: DamaSquare?,
    legalNextTargets: Set<DamaSquare>,
    forcedSourceSquares: Set<DamaSquare>,
    isMandatoryCapture: Boolean,
    floatingReactions: List<EmojiReaction>,
    is3dEnabled: Boolean,
    onSquareTap: (Int, Int) -> Unit,
    onPieceDragStart: (Int, Int) -> Boolean,
    onPieceDragDrop: (fromRow: Int, fromCol: Int, toRow: Int, toCol: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBoardPalette.current
    val flip = gameState.myColor == DamaColor.BLACK
    val lastFrom = remember(gameState.lastMoveFrom) { DamaSquare.fromAlgebraic(gameState.lastMoveFrom) }
    val lastTo = remember(gameState.lastMoveTo) { DamaSquare.fromAlgebraic(gameState.lastMoveTo) }

    var draggingFrom by remember { mutableStateOf<DamaSquare?>(null) }
    var draggingPiece by remember { mutableStateOf<DamaPiece?>(null) }
    var dragFingerOffset by remember { mutableStateOf(Offset.Zero) }
    var dragHoverSquare by remember { mutableStateOf<DamaSquare?>(null) }

    val latestBoard by rememberUpdatedState(displayedBoard)
    val latestFlip by rememberUpdatedState(flip)
    val latestIs3d by rememberUpdatedState(is3dEnabled)
    val latestOnTap by rememberUpdatedState(onSquareTap)
    val latestOnDragStart by rememberUpdatedState(onPieceDragStart)
    val latestOnDragDrop by rememberUpdatedState(onPieceDragDrop)

    val reusablePath = remember { Path() }

    Box(
        modifier = modifier
            .aspectRatio(if (is3dEnabled) 1.02f else 1f)
            .testTag("dama_board_canvas")
            .semantics {
                contentDescription = if (is3dEnabled) "8x8 Türk Daması tahtası (3B görünüm)" else "8x8 Türk Daması tahtası"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop * 0.65f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val isFlip = latestFlip
                        val proj = BoardProjection(
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            is3d = latestIs3d,
                            padRatio2d = 0.036f
                        )

                        fun toSquare(pos: Offset): DamaSquare? {
                            val norm = proj.unproject(pos.x, pos.y)
                            if (norm.x < 0f || norm.y < 0f || norm.x >= 1f || norm.y >= 1f) return null
                            val vc = (norm.x * 8f).toInt().coerceIn(0, 7)
                            val vr = (norm.y * 8f).toInt().coerceIn(0, 7)
                            val r = if (isFlip) 7 - vr else vr
                            val c = if (isFlip) 7 - vc else vc
                            return DamaSquare(r, c)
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
                                    val p = DamaEngine.pieceAt(latestBoard, startSq.row, startSq.col)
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

            // 1. Crafted outer frame / 3D slab
            drawBoardBaseFrame(proj, palette, reusablePath)

            // 2. 8x8 Squares, highlights, and legal destination markers
            for (visRow in 0..7) {
                for (visCol in 0..7) {
                    val r = if (flip) 7 - visRow else visRow
                    val c = if (flip) 7 - visCol else visCol
                    val sq = DamaSquare(r, c)
                    val nx0 = visCol / 8f
                    val ny0 = visRow / 8f
                    val nx1 = (visCol + 1) / 8f
                    val ny1 = (visRow + 1) / 8f
                    val isLight = (r + c) % 2 == 0

                    proj.fillQuadPath(nx0, ny0, nx1, ny1, reusablePath)
                    drawPath(reusablePath, if (isLight) palette.chessLight else palette.chessDark)

                    if (sq == lastFrom || sq == lastTo) {
                        drawPath(reusablePath, palette.chessLastMoveSquare)
                    }

                    if (sq == selectedSquare) {
                        drawPath(reusablePath, palette.chessSelectedSquare)
                    }

                    if (draggingFrom != null && sq == dragHoverSquare && sq in legalNextTargets) {
                        drawPath(reusablePath, palette.validMoveDot.copy(alpha = 0.34f))
                        drawPath(reusablePath, palette.validMoveDot, style = Stroke(width = 3.5f))
                    }

                    val center = proj.project(nx0 + 0.0625f, ny0 + 0.0625f)
                    val cellW = proj.cellWidthAt(ny0 + 0.0625f, 8)

                    // Forced capture halo around mandatory capturing pieces
                    if (sq in forcedSourceSquares && sq != selectedSquare) {
                        drawPath(reusablePath, palette.accent.copy(alpha = 0.22f))
                        val haloR = cellW * 0.43f
                        if (is3dEnabled) {
                            drawOval(
                                color = palette.accent,
                                topLeft = Offset(center.x - haloR, center.y - haloR * 0.68f),
                                size = Size(haloR * 2f, haloR * 1.36f),
                                style = Stroke(width = cellW * 0.06f)
                            )
                        } else {
                            drawCircle(
                                color = palette.accent,
                                radius = haloR,
                                center = center,
                                style = Stroke(width = cellW * 0.06f)
                            )
                        }
                    }

                    // Legal destination markers
                    if (sq in legalNextTargets) {
                        if (isMandatoryCapture) {
                            val outerR = cellW * 0.35f
                            val innerR = cellW * 0.11f
                            if (is3dEnabled) {
                                drawOval(
                                    color = palette.validMoveDot.copy(alpha = 0.22f),
                                    topLeft = Offset(center.x - outerR, center.y - outerR * 0.68f),
                                    size = Size(outerR * 2f, outerR * 1.36f)
                                )
                                drawOval(
                                    color = palette.validMoveDot,
                                    topLeft = Offset(center.x - outerR * 0.94f, center.y - outerR * 0.64f),
                                    size = Size(outerR * 1.88f, outerR * 1.28f),
                                    style = Stroke(width = cellW * 0.07f)
                                )
                                drawOval(
                                    color = palette.validMoveDot,
                                    topLeft = Offset(center.x - innerR, center.y - innerR * 0.68f),
                                    size = Size(innerR * 2f, innerR * 1.36f)
                                )
                            } else {
                                drawCircle(
                                    color = palette.validMoveDot.copy(alpha = 0.22f),
                                    radius = outerR,
                                    center = center
                                )
                                drawCircle(
                                    color = palette.validMoveDot,
                                    radius = outerR * 0.94f,
                                    center = center,
                                    style = Stroke(width = cellW * 0.075f)
                                )
                                drawCircle(
                                    color = palette.validMoveDot,
                                    radius = innerR,
                                    center = center
                                )
                            }
                        } else {
                            val dotR = cellW * 0.16f
                            if (is3dEnabled) {
                                drawOval(
                                    color = palette.validMoveDot.copy(alpha = 0.85f),
                                    topLeft = Offset(center.x - dotR, center.y - dotR * 0.68f),
                                    size = Size(dotR * 2f, dotR * 1.36f)
                                )
                            } else {
                                drawCircle(
                                    color = palette.validMoveDot.copy(alpha = 0.85f),
                                    radius = dotR,
                                    center = center
                                )
                            }
                        }
                    }
                }
            }

            // Crisp inner border around 8x8 grid
            proj.fillQuadPath(0f, 0f, 1f, 1f, reusablePath)
            drawPath(reusablePath, palette.frameOuter.copy(alpha = 0.65f), style = Stroke(width = 1.8f))

            // 3. Draw Dama discs back-to-front (Painter's Algorithm visRow 0..7)
            for (visRow in 0..7) {
                for (visCol in 0..7) {
                    val r = if (flip) 7 - visRow else visRow
                    val c = if (flip) 7 - visCol else visCol
                    val sq = DamaSquare(r, c)
                    val piece = DamaEngine.pieceAt(displayedBoard, r, c) ?: continue

                    val nyCenter = (visRow + 0.5f) / 8f
                    val center = proj.project((visCol + 0.5f) / 8f, nyCenter)
                    val cellW = proj.cellWidthAt(nyCenter, 8)
                    val isBeingDragged = sq == draggingFrom

                    drawDamaDisc(
                        piece = piece,
                        center = center,
                        cellSize = cellW,
                        whiteFill = palette.chessWhiteFill,
                        whiteStroke = palette.chessWhiteStroke,
                        blackFill = palette.chessBlackFill,
                        blackStroke = palette.chessBlackStroke,
                        crownGold = Color(0xFFE8B949),
                        is3d = is3dEnabled,
                        alphaMultiplier = if (isBeingDragged) 0.28f else 1f,
                        isLifted = false
                    )
                }
            }

            // 4. Floating lifted Dama disc above finger while dragging
            val activeDragPiece = draggingPiece
            if (activeDragPiece != null && draggingFrom != null) {
                val cellW = proj.cellWidthAt(0.55f, 8)
                drawOval(
                    color = Color.Black.copy(alpha = 0.28f),
                    topLeft = Offset(dragFingerOffset.x - cellW * 0.36f, dragFingerOffset.y - cellW * 0.14f),
                    size = Size(cellW * 0.72f, cellW * 0.32f)
                )
                val liftedCenter = Offset(dragFingerOffset.x, dragFingerOffset.y - cellW * 0.54f)
                drawDamaDisc(
                    piece = activeDragPiece,
                    center = liftedCenter,
                    cellSize = cellW * 1.15f,
                    whiteFill = palette.chessWhiteFill,
                    whiteStroke = palette.chessWhiteStroke,
                    blackFill = palette.chessBlackFill,
                    blackStroke = palette.chessBlackStroke,
                    crownGold = Color(0xFFE8B949),
                    is3d = is3dEnabled,
                    alphaMultiplier = 1f,
                    isLifted = true
                )
            }
        }

        // Floating live emoji reactions
        floatingReactions.forEachIndexed { idx, reaction ->
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.cardSurfaceElevated.copy(alpha = 0.94f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = (14 + idx * 42).dp, end = 14.dp)
            ) {
                Text(
                    text = "${reaction.emoji} ${reaction.sender}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawDamaDisc(
    piece: DamaPiece,
    center: Offset,
    cellSize: Float,
    whiteFill: Color,
    whiteStroke: Color,
    blackFill: Color,
    blackStroke: Color,
    crownGold: Color,
    is3d: Boolean,
    alphaMultiplier: Float,
    isLifted: Boolean
) {
    val radius = cellSize * 0.37f
    val isWhite = piece.color == DamaColor.WHITE
    val baseFill = (if (isWhite) whiteFill else blackFill).copy(alpha = alphaMultiplier)
    val rimStroke = (if (isWhite) whiteStroke else blackStroke).copy(alpha = alphaMultiplier)
    val sideFill = if (isWhite) {
        Color(0xFFC5BDAF).copy(alpha = alphaMultiplier)
    } else {
        Color(0xFF0A0F18).copy(alpha = alphaMultiplier)
    }
    val topHighlight = (if (isWhite) Color.White else Color.White.copy(alpha = 0.28f)).copy(alpha = alphaMultiplier)
    val grooveColor = (if (isWhite) rimStroke.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.20f))
        .copy(alpha = 0.24f * alphaMultiplier)
    val gold = crownGold.copy(alpha = alphaMultiplier)

    if (!is3d) {
        if (!isLifted) {
            drawCircle(
                color = Color.Black.copy(alpha = 0.28f * alphaMultiplier),
                radius = radius * 1.03f,
                center = Offset(center.x + cellSize * 0.025f, center.y + cellSize * 0.045f)
            )
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(topHighlight, baseFill, baseFill),
                center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
                radius = radius * 1.35f
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            color = if (piece.isKing) gold else rimStroke.copy(alpha = 0.80f * alphaMultiplier),
            radius = radius,
            center = center,
            style = Stroke(width = cellSize * (if (piece.isKing) 0.055f else 0.036f))
        )
        drawCircle(
            color = grooveColor,
            radius = radius * 0.74f,
            center = center,
            style = Stroke(width = cellSize * 0.025f)
        )
        drawCircle(
            color = grooveColor,
            radius = radius * 0.48f,
            center = center,
            style = Stroke(width = cellSize * 0.02f)
        )
        if (piece.isKing) {
            drawCrownEmblem(center, radius * 0.92f, radius * 0.64f, gold, cellSize, alphaMultiplier)
        }
        return
    }

    // 3D Extruded Cylindrical Wooden Disc (double-stacked height for Flying Dama King!)
    val rx = radius * 1.04f
    val ry = radius * 0.66f
    val discThickness = cellSize * (if (piece.isKing) 0.26f else 0.16f)

    // Ground shadow
    if (!isLifted) {
        drawOval(
            color = Color.Black.copy(alpha = 0.30f * alphaMultiplier),
            topLeft = Offset(center.x - rx * 0.92f, center.y - ry * 0.62f),
            size = Size(rx * 2.15f, ry * 1.62f)
        )
    }

    // Helper to draw a single 3D disc layer
    fun drawLayer(layerCenterY: Float, layerThickness: Float) {
        // Bottom elliptical rim + extruded side skirt
        drawOval(
            color = sideFill,
            topLeft = Offset(center.x - rx, layerCenterY - ry),
            size = Size(rx * 2f, ry * 2f)
        )
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(sideFill, baseFill, sideFill),
                startX = center.x - rx,
                endX = center.x + rx
            ),
            topLeft = Offset(center.x - rx, layerCenterY - layerThickness),
            size = Size(rx * 2f, layerThickness)
        )
        // Top beveled disc face
        val topY = layerCenterY - layerThickness
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(topHighlight, baseFill, baseFill),
                center = Offset(center.x - rx * 0.28f, topY - ry * 0.28f),
                radius = rx * 1.4f
            ),
            topLeft = Offset(center.x - rx, topY - ry),
            size = Size(rx * 2f, ry * 2f)
        )
        drawOval(
            color = if (piece.isKing) gold else rimStroke.copy(alpha = 0.80f * alphaMultiplier),
            topLeft = Offset(center.x - rx, topY - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = cellSize * (if (piece.isKing) 0.048f else 0.030f))
        )
        // Turned concentric wood groove on top face
        drawOval(
            color = grooveColor,
            topLeft = Offset(center.x - rx * 0.72f, topY - ry * 0.72f),
            size = Size(rx * 1.44f, ry * 1.44f),
            style = Stroke(width = cellSize * 0.020f)
        )
    }

    if (piece.isKing) {
        // Double-stacked royal Dama king disc!
        drawLayer(center.y + cellSize * 0.04f, discThickness * 0.52f)
        drawLayer(center.y + cellSize * 0.04f - discThickness * 0.52f, discThickness * 0.52f)
        val crownCenter = Offset(center.x, center.y + cellSize * 0.04f - discThickness)
        drawCrownEmblem(crownCenter, rx * 0.90f, ry * 0.95f, gold, cellSize, alphaMultiplier)
    } else {
        drawLayer(center.y + cellSize * 0.04f, discThickness)
    }
}

private fun DrawScope.drawCrownEmblem(
    center: Offset,
    cw: Float,
    ch: Float,
    crownGold: Color,
    cellSize: Float,
    alphaMultiplier: Float
) {
    val left = center.x - cw / 2f
    val right = center.x + cw / 2f
    val bottom = center.y + ch * 0.48f
    val top = center.y - ch * 0.48f

    val crown = Path().apply {
        moveTo(left + cw * 0.08f, bottom)
        lineTo(left, top + ch * 0.18f)
        lineTo(center.x - cw * 0.22f, center.y + ch * 0.04f)
        lineTo(center.x, top)
        lineTo(center.x + cw * 0.22f, center.y + ch * 0.04f)
        lineTo(right, top + ch * 0.18f)
        lineTo(right - cw * 0.08f, bottom)
        close()
    }
    drawPath(path = crown, color = crownGold)
    drawPath(
        path = crown,
        color = Color(0xFF6B4806).copy(alpha = alphaMultiplier),
        style = Stroke(
            width = cellSize * 0.024f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

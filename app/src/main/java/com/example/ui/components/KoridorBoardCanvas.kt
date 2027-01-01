package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.example.engine.EmojiReaction
import com.example.engine.GameState
import com.example.engine.KoridorEngine
import com.example.engine.PlayerRole
import com.example.engine.Position
import com.example.engine.RoomStatus
import com.example.engine.Wall
import com.example.engine.WallOrientation
import com.example.engine.WallValidationResult
import com.example.ui.BoardInputMode
import com.example.ui.theme.LocalBoardPalette
import kotlin.math.hypot
import kotlin.math.roundToInt

// Normalized layout constants inside the 9x9 Koridor grid [0..1]
private const val KORIDOR_GAP_RATIO = 0.024f
private const val KORIDOR_CELL_RATIO = (1f - KORIDOR_GAP_RATIO * 8f) / 9f
private const val KORIDOR_STEP_RATIO = KORIDOR_CELL_RATIO + KORIDOR_GAP_RATIO

@Composable
fun KoridorBoardCanvas(
    gameState: GameState,
    inputMode: BoardInputMode,
    pendingWall: Wall?,
    pendingWallValidation: WallValidationResult,
    floatingReactions: List<EmojiReaction>,
    is3dEnabled: Boolean,
    onCellTap: (row: Int, col: Int) -> Unit,
    onWallIntersectionTap: (row: Int, col: Int) -> Unit,
    onWallSlidePreview: (row: Int, col: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBoardPalette.current
    val flip = gameState.localRole == PlayerRole.GUEST

    val validMoves = remember(
        gameState.p1Pos, gameState.p2Pos, gameState.walls,
        gameState.currentTurn, gameState.status, gameState.localRole, inputMode
    ) {
        if (gameState.isMyTurn && inputMode == BoardInputMode.PAWN) {
            KoridorEngine.getValidPawnMoves(gameState, gameState.myPlayerNumber)
        } else emptyList()
    }

    val lastPawnOrigin = remember(gameState.lastMoveType, gameState.lastMoveDetail) {
        KoridorEngine.parseLastPawnOrigin(gameState)
    }
    val lastWall = remember(gameState.lastMoveType, gameState.lastMoveDetail) {
        KoridorEngine.parseLastWall(gameState)
    }

    // Spring-animated pawn coordinates for silky smooth tabletop glide
    val p1AnimRow by animateFloatAsState(
        targetValue = gameState.p1Pos.row.toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "p1Row"
    )
    val p1AnimCol by animateFloatAsState(
        targetValue = gameState.p1Pos.col.toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "p1Col"
    )
    val p2AnimRow by animateFloatAsState(
        targetValue = gameState.p2Pos.row.toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "p2Row"
    )
    val p2AnimCol by animateFloatAsState(
        targetValue = gameState.p2Pos.col.toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "p2Col"
    )

    // Live tactile drag state (for dragging pawn smoothly across board)
    var isDraggingPawn by remember { mutableStateOf(false) }
    var dragFingerOffset by remember { mutableStateOf(Offset.Zero) }
    var dragHoverCell by remember { mutableStateOf<Position?>(null) }

    val latestState by rememberUpdatedState(gameState)
    val latestInputMode by rememberUpdatedState(inputMode)
    val latestValidMoves by rememberUpdatedState(validMoves)
    val latestIs3d by rememberUpdatedState(is3dEnabled)
    val latestOnCellTap by rememberUpdatedState(onCellTap)
    val latestOnWallTap by rememberUpdatedState(onWallIntersectionTap)
    val latestOnWallSlide by rememberUpdatedState(onWallSlidePreview)

    val reusablePath = remember { Path() }

    val containerModifier = if (is3dEnabled) {
        modifier
            .aspectRatio(1.02f)
            .testTag("koridor_board_canvas")
            .semantics { contentDescription = "9x9 Koridor oyun tahtası (3B görünüm)" }
    } else {
        modifier
            .aspectRatio(1f)
            .shadow(12.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(palette.frameOuter)
            .testTag("koridor_board_canvas")
            .semantics { contentDescription = "9x9 Koridor oyun tahtası" }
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
                        if (!st.isMyTurn || st.status != RoomStatus.PLAYING) {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.all { !it.pressed }) break
                            }
                            return@awaitEachGesture
                        }

                        val isFlip = st.localRole == PlayerRole.GUEST
                        val mode = latestInputMode
                        val proj = BoardProjection(
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            is3d = latestIs3d,
                            padRatio2d = 0.046f
                        )

                        fun toCell(pos: Offset): Position? {
                            val norm = proj.unproject(pos.x, pos.y)
                            val sc = (norm.x / KORIDOR_STEP_RATIO).toInt()
                            val sr = (norm.y / KORIDOR_STEP_RATIO).toInt()
                            if (sr !in 0..8 || sc !in 0..8) return null
                            val r = if (isFlip) 8 - sr else sr
                            val c = if (isFlip) 8 - sc else sc
                            return Position(r, c)
                        }

                        fun toWallIntersection(pos: Offset): Pair<Int, Int> {
                            val norm = proj.unproject(pos.x, pos.y)
                            val sc = ((norm.x - KORIDOR_CELL_RATIO) / KORIDOR_STEP_RATIO)
                                .roundToInt().coerceIn(0, 7)
                            val sr = ((norm.y - KORIDOR_CELL_RATIO) / KORIDOR_STEP_RATIO)
                                .roundToInt().coerceIn(0, 7)
                            val r = if (isFlip) 7 - sr else sr
                            val c = if (isFlip) 7 - sc else sc
                            return r to c
                        }

                        val startPos = down.position
                        var movedBeyondSlop = false

                        if (mode == BoardInputMode.PAWN) {
                            val myPos = if (st.myPlayerNumber == 1) st.p1Pos else st.p2Pos
                            val touchedCell = toCell(startPos)
                            val canDragMyPawn = touchedCell == myPos
                            var currentOffset = startPos

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    if (movedBeyondSlop && isDraggingPawn) {
                                        val hover = dragHoverCell
                                        isDraggingPawn = false
                                        dragHoverCell = null
                                        if (hover != null && hover in latestValidMoves) {
                                            latestOnCellTap(hover.row, hover.col)
                                        }
                                    } else {
                                        isDraggingPawn = false
                                        dragHoverCell = null
                                        toCell(currentOffset)?.let { cell ->
                                            latestOnCellTap(cell.row, cell.col)
                                        }
                                    }
                                    break
                                }
                                currentOffset = change.position
                                if (!movedBeyondSlop && hypot(
                                        (currentOffset.x - startPos.x).toDouble(),
                                        (currentOffset.y - startPos.y).toDouble()
                                    ) > slop
                                ) {
                                    movedBeyondSlop = true
                                    if (canDragMyPawn) {
                                        isDraggingPawn = true
                                    }
                                }
                                if (isDraggingPawn && change.positionChanged()) {
                                    change.consume()
                                    dragFingerOffset = currentOffset
                                    val candidate = toCell(currentOffset)
                                    dragHoverCell = if (candidate != null && candidate in latestValidMoves) {
                                        candidate
                                    } else null
                                }
                            }
                        } else {
                            // WALL_H or WALL_V: tap previews / double-tap confirms; slide smoothly glides ghost preview!
                            var currentOffset = startPos
                            var lastSlideKey: Pair<Int, Int>? = null
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    if (!movedBeyondSlop) {
                                        val (wr, wc) = toWallIntersection(currentOffset)
                                        latestOnWallTap(wr, wc)
                                    }
                                    break
                                }
                                currentOffset = change.position
                                if (!movedBeyondSlop && hypot(
                                        (currentOffset.x - startPos.x).toDouble(),
                                        (currentOffset.y - startPos.y).toDouble()
                                    ) > slop
                                ) {
                                    movedBeyondSlop = true
                                    val (wr, wc) = toWallIntersection(currentOffset)
                                    lastSlideKey = wr to wc
                                    latestOnWallSlide(wr, wc)
                                }
                                if (movedBeyondSlop && change.positionChanged()) {
                                    change.consume()
                                    val pair = toWallIntersection(currentOffset)
                                    if (pair != lastSlideKey) {
                                        lastSlideKey = pair
                                        latestOnWallSlide(pair.first, pair.second)
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val proj = BoardProjection(
                width = size.width,
                height = size.height,
                is3d = is3dEnabled,
                padRatio2d = 0.046f
            )

            // 1. Crafted outer frame / 3D extruded slab
            drawBoardBaseFrame(proj, palette, reusablePath)

            // 2. Recessed groove tray (in 2D mode; 3D already drew groove tray inside drawBoardBaseFrame)
            if (!is3dEnabled) {
                val w = size.minDimension
                val pad = w * 0.046f
                val inner = w - pad * 2f
                drawRoundRect(
                    color = palette.grooveBg,
                    topLeft = Offset((size.width - w) * 0.5f + pad - 5f, (size.height - w) * 0.5f + pad - 5f),
                    size = Size(inner + 10f, inner + 10f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }

            fun normCellStart(screenIdx: Float): Float = screenIdx * KORIDOR_STEP_RATIO
            fun toScreenRow(r: Float) = if (flip) 8f - r else r
            fun toScreenCol(c: Float) = if (flip) 8f - c else c

            // 3. 9x9 tiles (drawn back-to-front in screen row order)
            for (sr in 0..8) {
                for (sc in 0..8) {
                    val r = if (flip) 8 - sr else sr
                    val c = if (flip) 8 - sc else sc
                    val nx0 = normCellStart(sc.toFloat())
                    val ny0 = normCellStart(sr.toFloat())
                    val nx1 = nx0 + KORIDOR_CELL_RATIO
                    val ny1 = ny0 + KORIDOR_CELL_RATIO

                    val tileColor = when {
                        r == 0 -> palette.tileGoalP1
                        r == 8 -> palette.tileGoalP2
                        (r + c) % 2 == 0 -> palette.tileLight
                        else -> palette.tileDark
                    }

                    if (!is3dEnabled) {
                        val tl = proj.project(nx0, ny0)
                        val br = proj.project(nx1, ny1)
                        val cellW = br.x - tl.x
                        val cellH = br.y - tl.y
                        drawRoundRect(
                            color = tileColor,
                            topLeft = tl,
                            size = Size(cellW, cellH),
                            cornerRadius = CornerRadius(cellW * 0.14f, cellW * 0.14f)
                        )
                        // Subtle inner tile highlight edge for extra craft detail
                        drawRoundRect(
                            color = Color.White.copy(alpha = if (palette.isDarkUi) 0.06f else 0.45f),
                            topLeft = Offset(tl.x + 1f, tl.y + 1f),
                            size = Size(cellW - 2f, cellH - 2f),
                            cornerRadius = CornerRadius(cellW * 0.12f, cellW * 0.12f),
                            style = Stroke(width = 1f)
                        )
                    } else {
                        proj.fillQuadPath(nx0, ny0, nx1, ny1, reusablePath)
                        drawPath(reusablePath, tileColor)
                        drawPath(
                            reusablePath,
                            Color.White.copy(alpha = if (palette.isDarkUi) 0.07f else 0.32f),
                            style = Stroke(width = 0.9f)
                        )
                    }

                    // Goal strip on P1 goal (r==0) and P2 goal (r==8)
                    if (r == 0 || r == 8) {
                        val barColor = if (r == 0) palette.p1Base.copy(alpha = 0.42f) else palette.p2Base.copy(alpha = 0.42f)
                        val nearTop = (r == 0 && !flip) || (r == 8 && flip)
                        val by0 = if (nearTop) ny0 + KORIDOR_CELL_RATIO * 0.05f else ny1 - KORIDOR_CELL_RATIO * 0.14f
                        val by1 = by0 + KORIDOR_CELL_RATIO * 0.09f
                        proj.fillQuadPath(
                            nx0 + KORIDOR_CELL_RATIO * 0.16f, by0,
                            nx1 - KORIDOR_CELL_RATIO * 0.16f, by1,
                            reusablePath
                        )
                        drawPath(reusablePath, barColor)
                    }

                    // Last pawn move origin halo
                    if (lastPawnOrigin != null && lastPawnOrigin.row == r && lastPawnOrigin.col == c) {
                        proj.fillQuadPath(
                            nx0 + 0.004f, ny0 + 0.004f,
                            nx1 - 0.004f, ny1 - 0.004f,
                            reusablePath
                        )
                        drawPath(reusablePath, palette.lastMoveHalo, style = Stroke(width = 3f))
                    }
                }
            }

            // 4. Wall intersection guide dots when in wall mode
            if (gameState.isMyTurn && inputMode != BoardInputMode.PAWN) {
                for (sr in 0..7) {
                    for (sc in 0..7) {
                        val nx = sc * KORIDOR_STEP_RATIO + KORIDOR_CELL_RATIO + KORIDOR_GAP_RATIO * 0.5f
                        val ny = sr * KORIDOR_STEP_RATIO + KORIDOR_CELL_RATIO + KORIDOR_GAP_RATIO * 0.5f
                        val center = proj.project(nx, ny)
                        val dotR = (proj.cellWidthAt(ny, 9) * 0.095f).coerceAtLeast(2.8f)
                        drawCircle(
                            color = palette.accent.copy(alpha = 0.36f),
                            radius = dotR,
                            center = center
                        )
                    }
                }
            }

            // 5. Valid pawn move highlights + magnetic hover ring during pawn drag
            for (move in validMoves) {
                val sr = toScreenRow(move.row.toFloat())
                val sc = toScreenCol(move.col.toFloat())
                val nx0 = normCellStart(sc)
                val ny0 = normCellStart(sr)
                val nx1 = nx0 + KORIDOR_CELL_RATIO
                val ny1 = ny0 + KORIDOR_CELL_RATIO
                val isHovered = dragHoverCell == move

                proj.fillQuadPath(nx0 + 0.003f, ny0 + 0.003f, nx1 - 0.003f, ny1 - 0.003f, reusablePath)
                drawPath(
                    reusablePath,
                    palette.validMoveDot.copy(alpha = if (isHovered) 0.42f else 0.20f)
                )
                if (isHovered) {
                    drawPath(reusablePath, palette.validMoveDot, style = Stroke(width = 3.5f))
                }
                val center = proj.project(nx0 + KORIDOR_CELL_RATIO * 0.5f, ny0 + KORIDOR_CELL_RATIO * 0.5f)
                val rDot = proj.cellWidthAt(ny0 + KORIDOR_CELL_RATIO * 0.5f, 9) * (if (isHovered) 0.24f else 0.18f)
                if (is3dEnabled) {
                    drawOval(
                        color = palette.validMoveDot,
                        topLeft = Offset(center.x - rDot, center.y - rDot * 0.72f),
                        size = Size(rDot * 2f, rDot * 1.44f)
                    )
                } else {
                    drawCircle(color = palette.validMoveDot, radius = rDot, center = center)
                }
            }

            // 6. Depth-sorted 3D / 2D Walls + Pawns (Painter's Algorithm back-to-front)
            val p1ScreenRow = toScreenRow(p1AnimRow)
            val p1ScreenCol = toScreenCol(p1AnimCol)
            val p2ScreenRow = toScreenRow(p2AnimRow)
            val p2ScreenCol = toScreenCol(p2AnimCol)

            // Placed walls sorted back-to-front by screen row
            val sortedWalls = gameState.walls.sortedBy { w ->
                val sr = if (flip) 7 - w.row else w.row
                sr
            }
            for (wall in sortedWalls) {
                val isLast = lastWall == wall
                drawProjectedWall(
                    wall = wall,
                    flip = flip,
                    proj = proj,
                    reusablePath = reusablePath,
                    topFill = if (isLast) palette.wallBevel else palette.wallFill,
                    frontFace = palette.wallShadow,
                    border = if (isLast) palette.lastMoveHalo else palette.wallShadow,
                    isHighlighted = isLast,
                    isGhost = false
                )
            }

            // Ghost preview wall (with glowing placement outline)
            if (pendingWall != null && inputMode != BoardInputMode.PAWN) {
                val valid = pendingWallValidation == WallValidationResult.VALID
                val fillCol = if (valid) palette.previewValid else palette.previewInvalid
                drawProjectedWall(
                    wall = pendingWall,
                    flip = flip,
                    proj = proj,
                    reusablePath = reusablePath,
                    topFill = fillCol,
                    frontFace = fillCol.copy(alpha = 0.62f),
                    border = Color.White.copy(alpha = 0.92f),
                    isHighlighted = true,
                    isGhost = true
                )
            }

            // Pawns sorted back-to-front so front pawn overlaps back pawn naturally in 3D
            val drawP1First = p1ScreenRow <= p2ScreenRow
            val myPlayer = gameState.myPlayerNumber
            val p1Dragged = isDraggingPawn && myPlayer == 1
            val p2Dragged = isDraggingPawn && myPlayer == 2

            fun renderPawn(player: Int) {
                val sr = if (player == 1) p1ScreenRow else p2ScreenRow
                val sc = if (player == 1) p1ScreenCol else p2ScreenCol
                val dragged = if (player == 1) p1Dragged else p2Dragged
                if (dragged) return // Drawn lifted on top of everything below!
                val nx = normCellStart(sc) + KORIDOR_CELL_RATIO * 0.5f
                val ny = normCellStart(sr) + KORIDOR_CELL_RATIO * 0.5f
                val center = proj.project(nx, ny)
                val cellW = proj.cellWidthAt(ny, 9)
                drawCraftPawn(
                    center = center,
                    cell = cellW,
                    base = if (player == 1) palette.p1Base else palette.p2Base,
                    highlight = if (player == 1) palette.p1Highlight else palette.p2Highlight,
                    rim = if (player == 1) palette.p1Rim else palette.p2Rim,
                    isActive = gameState.status == RoomStatus.PLAYING && gameState.currentTurn == player,
                    accentRing = palette.accent,
                    is3d = is3dEnabled,
                    isLifted = false
                )
            }

            if (drawP1First) {
                renderPawn(1)
                renderPawn(2)
            } else {
                renderPawn(2)
                renderPawn(1)
            }

            // Floating lifted pawn following player's finger while dragging
            if (isDraggingPawn && (myPlayer == 1 || myPlayer == 2)) {
                val cellW = proj.cellWidthAt(0.55f, 9)
                // Ground shadow at finger position
                drawOval(
                    color = Color.Black.copy(alpha = 0.28f),
                    topLeft = Offset(dragFingerOffset.x - cellW * 0.34f, dragFingerOffset.y - cellW * 0.14f),
                    size = Size(cellW * 0.68f, cellW * 0.34f)
                )
                val liftedCenter = Offset(dragFingerOffset.x, dragFingerOffset.y - cellW * 0.52f)
                drawCraftPawn(
                    center = liftedCenter,
                    cell = cellW * 1.14f,
                    base = if (myPlayer == 1) palette.p1Base else palette.p2Base,
                    highlight = if (myPlayer == 1) palette.p1Highlight else palette.p2Highlight,
                    rim = if (myPlayer == 1) palette.p1Rim else palette.p2Rim,
                    isActive = true,
                    accentRing = palette.accent,
                    is3d = is3dEnabled,
                    isLifted = true
                )
            }
        }

        // Floating Emoji Reactions Overlay
        if (floatingReactions.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                val latest = floatingReactions.last()
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = "${latest.emoji}  ${latest.sender}",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawProjectedWall(
    wall: Wall,
    flip: Boolean,
    proj: BoardProjection,
    reusablePath: Path,
    topFill: Color,
    frontFace: Color,
    border: Color,
    isHighlighted: Boolean,
    isGhost: Boolean
) {
    val sr = if (flip) 7 - wall.row else wall.row
    val sc = if (flip) 7 - wall.col else wall.col

    val nx0: Float
    val ny0: Float
    val nx1: Float
    val ny1: Float

    val inset = KORIDOR_GAP_RATIO * 0.08f
    if (wall.orientation == WallOrientation.H) {
        nx0 = sc * KORIDOR_STEP_RATIO
        nx1 = nx0 + KORIDOR_CELL_RATIO * 2f + KORIDOR_GAP_RATIO
        ny0 = sr * KORIDOR_STEP_RATIO + KORIDOR_CELL_RATIO + inset
        ny1 = ny0 + KORIDOR_GAP_RATIO - inset * 2f
    } else {
        nx0 = sc * KORIDOR_STEP_RATIO + KORIDOR_CELL_RATIO + inset
        nx1 = nx0 + KORIDOR_GAP_RATIO - inset * 2f
        ny0 = sr * KORIDOR_STEP_RATIO
        ny1 = ny0 + KORIDOR_CELL_RATIO * 2f + KORIDOR_GAP_RATIO
    }

    if (!proj.is3d) {
        val tl = proj.project(nx0, ny0)
        val br = proj.project(nx1, ny1)
        val sz = Size((br.x - tl.x).coerceAtLeast(5f), (br.y - tl.y).coerceAtLeast(5f))
        drawRoundRect(
            color = Color.Black.copy(alpha = if (isGhost) 0.22f else 0.36f),
            topLeft = Offset(tl.x + 1.5f, tl.y + 2.5f),
            size = sz,
            cornerRadius = CornerRadius(5f, 5f)
        )
        drawRoundRect(
            color = topFill,
            topLeft = tl,
            size = sz,
            cornerRadius = CornerRadius(5f, 5f)
        )
        // Specular bevel highlight on top edge of 2D wall
        drawRoundRect(
            color = Color.White.copy(alpha = 0.26f),
            topLeft = Offset(tl.x + 1f, tl.y + 1f),
            size = Size((sz.width - 2f).coerceAtLeast(1f), (sz.height * 0.38f).coerceAtLeast(1.5f)),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = border,
            topLeft = tl,
            size = sz,
            cornerRadius = CornerRadius(5f, 5f),
            style = Stroke(width = if (isHighlighted) 2.5f else 1.2f)
        )
        return
    }

    // 3D Extruded Prism Wall!
    val b00 = proj.project(nx0, ny0)
    val b10 = proj.project(nx1, ny0)
    val b11 = proj.project(nx1, ny1)
    val b01 = proj.project(nx0, ny1)

    val avgNy = (ny0 + ny1) * 0.5f
    val wallH = proj.cellWidthAt(avgNy, 9) * (if (isGhost) 0.42f else 0.36f)
    val t00 = Offset(b00.x, b00.y - wallH)
    val t10 = Offset(b10.x, b10.y - wallH)
    val t11 = Offset(b11.x, b11.y - wallH)
    val t01 = Offset(b01.x, b01.y - wallH)

    // Ground cast shadow
    val shOff = wallH * 0.28f
    reusablePath.reset()
    reusablePath.moveTo(b00.x + shOff, b00.y + shOff * 0.5f)
    reusablePath.lineTo(b10.x + shOff, b10.y + shOff * 0.5f)
    reusablePath.lineTo(b11.x + shOff, b11.y + shOff * 0.5f)
    reusablePath.lineTo(b01.x + shOff, b01.y + shOff * 0.5f)
    reusablePath.close()
    drawPath(reusablePath, Color.Black.copy(alpha = if (isGhost) 0.16f else 0.28f))

    // Visible side wall face (right side if left of center, left side if right of center)
    if (wall.orientation == WallOrientation.V) {
        val showRight = (nx0 + nx1) * 0.5f < 0.5f
        reusablePath.reset()
        if (showRight) {
            reusablePath.moveTo(b10.x, b10.y)
            reusablePath.lineTo(b11.x, b11.y)
            reusablePath.lineTo(t11.x, t11.y)
            reusablePath.lineTo(t10.x, t10.y)
        } else {
            reusablePath.moveTo(b00.x, b00.y)
            reusablePath.lineTo(b01.x, b01.y)
            reusablePath.lineTo(t01.x, t01.y)
            reusablePath.lineTo(t00.x, t00.y)
        }
        reusablePath.close()
        drawPath(reusablePath, frontFace.copy(alpha = if (isGhost) 0.72f else 0.92f))
    }

    // Front vertical face
    reusablePath.reset()
    reusablePath.moveTo(b01.x, b01.y)
    reusablePath.lineTo(b11.x, b11.y)
    reusablePath.lineTo(t11.x, t11.y)
    reusablePath.lineTo(t01.x, t01.y)
    reusablePath.close()
    drawPath(reusablePath, frontFace)

    // Top beveled face
    reusablePath.reset()
    reusablePath.moveTo(t00.x, t00.y)
    reusablePath.lineTo(t10.x, t10.y)
    reusablePath.lineTo(t11.x, t11.y)
    reusablePath.lineTo(t01.x, t01.y)
    reusablePath.close()
    drawPath(reusablePath, topFill)
    drawPath(reusablePath, border, style = Stroke(width = if (isHighlighted) 2.2f else 1.1f))
}

private fun DrawScope.drawCraftPawn(
    center: Offset,
    cell: Float,
    base: Color,
    highlight: Color,
    rim: Color,
    isActive: Boolean,
    accentRing: Color,
    is3d: Boolean,
    isLifted: Boolean
) {
    val radius = cell * 0.35f

    if (!is3d) {
        if (isActive && !isLifted) {
            drawCircle(
                color = accentRing,
                radius = radius + cell * 0.09f,
                center = center,
                style = Stroke(width = 3.5f)
            )
        }
        if (!isLifted) {
            drawCircle(
                color = Color.Black.copy(alpha = 0.34f),
                radius = radius * 1.03f,
                center = Offset(center.x + cell * 0.02f, center.y + cell * 0.06f)
            )
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(highlight, base, rim),
                center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
                radius = radius * 1.35f
            ),
            radius = radius,
            center = center
        )
        // Inner crafted finial ring for richer 2D tabletop feel
        drawCircle(
            color = highlight.copy(alpha = 0.52f),
            radius = radius * 0.50f,
            center = Offset(center.x - radius * 0.06f, center.y - radius * 0.06f),
            style = Stroke(width = 1.6f)
        )
        drawCircle(
            color = rim.copy(alpha = 0.75f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.8f)
        )
        return
    }

    // 3D Upright Sculpted Koridor Pawn (Pedestal + Tapered Body + Crown Sphere + Cast Shadow)
    val baseRx = radius * 1.02f
    val baseRy = radius * 0.62f
    val pawnHeight = cell * 0.64f

    if (isActive && !isLifted) {
        drawOval(
            color = accentRing,
            topLeft = Offset(center.x - baseRx * 1.24f, center.y - baseRy * 1.24f),
            size = Size(baseRx * 2.48f, baseRy * 2.48f),
            style = Stroke(width = 3.2f)
        )
    }

    // Directional tabletop shadow
    if (!isLifted) {
        drawOval(
            color = Color.Black.copy(alpha = 0.32f),
            topLeft = Offset(center.x - baseRx * 0.85f, center.y - baseRy * 0.55f),
            size = Size(baseRx * 2.15f, baseRy * 1.65f)
        )
    }

    // Pedestal base rim
    drawOval(
        brush = Brush.horizontalGradient(
            colors = listOf(rim, base, rim),
            startX = center.x - baseRx,
            endX = center.x + baseRx
        ),
        topLeft = Offset(center.x - baseRx, center.y - baseRy),
        size = Size(baseRx * 2f, baseRy * 2f)
    )

    // Tapered upright wooden/ceramic neck
    val bodyPath = Path().apply {
        moveTo(center.x - baseRx * 0.82f, center.y - baseRy * 0.12f)
        lineTo(center.x + baseRx * 0.82f, center.y - baseRy * 0.12f)
        lineTo(center.x + radius * 0.42f, center.y - pawnHeight * 0.68f)
        lineTo(center.x - radius * 0.42f, center.y - pawnHeight * 0.68f)
        close()
    }
    drawPath(
        path = bodyPath,
        brush = Brush.horizontalGradient(
            colors = listOf(rim, highlight, base, rim),
            startX = center.x - baseRx,
            endX = center.x + baseRx
        )
    )

    // Sculpted sphere head
    val headCenter = Offset(center.x, center.y - pawnHeight * 0.82f)
    val headR = radius * 0.66f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(highlight, base, rim),
            center = Offset(headCenter.x - headR * 0.32f, headCenter.y - headR * 0.32f),
            radius = headR * 1.45f
        ),
        radius = headR,
        center = headCenter
    )
    drawCircle(
        color = rim.copy(alpha = 0.72f),
        radius = headR,
        center = headCenter,
        style = Stroke(width = 1.4f)
    )
}

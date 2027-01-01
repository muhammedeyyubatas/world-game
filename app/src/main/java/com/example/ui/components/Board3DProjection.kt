package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.ui.theme.BoardPalette
import kotlin.math.min

/**
 * Lightweight, zero-allocation fixed-angle projective 3D geometry helper for Compose Canvas.
 *
 * When [is3d] is false, acts as a crisp orthographic 2D board mapping.
 * When [is3d] is true, applies true perspective vertical foreshortening + horizontal trapezoid
 * taper with an exact closed-form inverse [unproject] so tap & drag hit-testing stay pixel-exact
 * at 60–120 FPS.
 */
class BoardProjection(
    val width: Float,
    val height: Float,
    val is3d: Boolean,
    val padRatio2d: Float = 0.036f
) {
    private val minDim = min(width, height)

    // 2D orthographic bounds
    private val pad2d = minDim * padRatio2d
    private val inner2d = (minDim - pad2d * 2f).coerceAtLeast(1f)
    private val left2d = (width - inner2d) * 0.5f
    private val top2d = (height - inner2d) * 0.5f

    // 3D fixed-angle perspective parameters (tuned for comfortable handheld tabletop view)
    private val perspK = 0.28f
    private val topY3d = height * 0.095f
    private val bottomY3d = height * 0.875f
    private val boardHeight3d = (bottomY3d - topY3d).coerceAtLeast(1f)
    private val topHalfW3d = width * 0.365f
    private val bottomHalfW3d = width * 0.465f
    private val centerX = width * 0.5f
    val slabThickness3d: Float = height * 0.056f

    private fun forwardT(ny: Float): Float {
        val denom = 1f + perspK * (1f - ny)
        return if (denom > 0.001f) ny / denom else ny
    }

    private fun inverseNy(t: Float): Float {
        val denom = 1f + t * perspK
        return if (denom > 0.001f) (t * (1f + perspK)) / denom else t
    }

    /**
     * Projects normalized board coordinates [nx], [ny] in [0f, 1f] to screen pixels.
     * Supports slight extrapolation outside [0, 1] for board outer frames.
     */
    fun project(nx: Float, ny: Float): Offset {
        if (!is3d) {
            return Offset(
                x = left2d + nx * inner2d,
                y = top2d + ny * inner2d
            )
        }
        val t = forwardT(ny)
        val y = topY3d + t * boardHeight3d
        val halfW = topHalfW3d + t * (bottomHalfW3d - topHalfW3d)
        val x = centerX + (nx - 0.5f) * 2f * halfW
        return Offset(x, y)
    }

    /**
     * Exact closed-form inverse projection from screen pixels to normalized board coordinates.
     */
    fun unproject(px: Float, py: Float): Offset {
        if (!is3d) {
            return Offset(
                x = (px - left2d) / inner2d,
                y = (py - top2d) / inner2d
            )
        }
        val t = (py - topY3d) / boardHeight3d
        val ny = inverseNy(t)
        val halfW = (topHalfW3d + t * (bottomHalfW3d - topHalfW3d)).coerceAtLeast(1f)
        val nx = 0.5f + (px - centerX) / (2f * halfW)
        return Offset(nx, ny)
    }

    /**
     * Perspective scale multiplier at board depth [ny] (0 = back edge, 1 = front edge).
     */
    fun depthScale(ny: Float): Float {
        if (!is3d) return 1f
        val t = forwardT(ny.coerceIn(0f, 1f))
        val halfW = topHalfW3d + t * (bottomHalfW3d - topHalfW3d)
        val avgHalfW = (topHalfW3d + bottomHalfW3d) * 0.5f
        return halfW / avgHalfW
    }

    /**
     * Approximate horizontal pixel span of one cell at board depth [ny] for an [nCells]x[nCells] grid.
     */
    fun cellWidthAt(ny: Float, nCells: Int): Float {
        if (!is3d) return inner2d / nCells
        val t = forwardT(ny.coerceIn(0f, 1f))
        val fullW = (topHalfW3d + t * (bottomHalfW3d - topHalfW3d)) * 2f
        return fullW / nCells
    }

    /**
     * Populates a reusable [Path] with the projected quad for normalized rect [nx0, ny0]..[nx1, ny1].
     */
    fun fillQuadPath(
        nx0: Float,
        ny0: Float,
        nx1: Float,
        ny1: Float,
        outPath: Path
    ): Path {
        val p00 = project(nx0, ny0)
        val p10 = project(nx1, ny0)
        val p11 = project(nx1, ny1)
        val p01 = project(nx0, ny1)
        outPath.reset()
        outPath.moveTo(p00.x, p00.y)
        outPath.lineTo(p10.x, p10.y)
        outPath.lineTo(p11.x, p11.y)
        outPath.lineTo(p01.x, p01.y)
        outPath.close()
        return outPath
    }
}

/**
 * Draws either a crisp 2D framed board base or an extruded 3D tabletop slab with
 * ambient shadow, front bevel thickness, and recessed top frame.
 */
fun DrawScope.drawBoardBaseFrame(
    proj: BoardProjection,
    palette: BoardPalette,
    reusablePath: Path
) {
    if (!proj.is3d) {
        val w = size.minDimension
        val pad = w * proj.padRatio2d
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(palette.frameInner, palette.frameOuter),
                start = Offset.Zero,
                end = Offset(w, w)
            ),
            topLeft = Offset((size.width - w) * 0.5f, (size.height - w) * 0.5f),
            size = Size(w, w),
            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f)
        )
        drawRoundRect(
            color = palette.frameInner,
            topLeft = Offset((size.width - w) * 0.5f + pad * 0.42f, (size.height - w) * 0.5f + pad * 0.42f),
            size = Size(w - pad * 0.84f, w - pad * 0.84f),
            cornerRadius = CornerRadius(w * 0.028f, w * 0.028f)
        )
        return
    }

    // 3D mode: compute outer frame corners in normalized space slightly outside [0, 1]
    val marginX = 0.048f
    val marginTop = 0.045f
    val marginBottom = 0.042f

    val tl = proj.project(-marginX, -marginTop)
    val tr = proj.project(1f + marginX, -marginTop)
    val br = proj.project(1f + marginX, 1f + marginBottom)
    val bl = proj.project(-marginX, 1f + marginBottom)
    val thick = proj.slabThickness3d

    // 1. Soft grounded tabletop drop shadow beneath slab
    reusablePath.reset()
    reusablePath.moveTo(bl.x - 6f, bl.y + thick * 0.92f)
    reusablePath.lineTo(br.x + 6f, br.y + thick * 0.92f)
    reusablePath.lineTo(br.x + 12f, br.y + thick * 1.45f)
    reusablePath.lineTo(bl.x - 12f, bl.y + thick * 1.45f)
    reusablePath.close()
    drawPath(
        path = reusablePath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent),
            startY = bl.y + thick * 0.85f,
            endY = bl.y + thick * 1.48f
        )
    )

    // 2. Extruded front vertical thickness face (gives immediate tangible 3D depth)
    reusablePath.reset()
    reusablePath.moveTo(bl.x, bl.y)
    reusablePath.lineTo(br.x, br.y)
    reusablePath.lineTo(br.x - 4f, br.y + thick)
    reusablePath.lineTo(bl.x + 4f, bl.y + thick)
    reusablePath.close()
    drawPath(
        path = reusablePath,
        brush = Brush.verticalGradient(
            colors = listOf(palette.boardSlabFront, palette.boardSlabEdge),
            startY = bl.y,
            endY = bl.y + thick
        )
    )

    // Subtle specular bevel along front top lip
    drawLine(
        color = Color.White.copy(alpha = 0.22f),
        start = bl,
        end = br,
        strokeWidth = 2f
    )

    // 3. Outer slanted frame top deck
    reusablePath.reset()
    reusablePath.moveTo(tl.x, tl.y)
    reusablePath.lineTo(tr.x, tr.y)
    reusablePath.lineTo(br.x, br.y)
    reusablePath.lineTo(bl.x, bl.y)
    reusablePath.close()
    drawPath(
        path = reusablePath,
        brush = Brush.verticalGradient(
            colors = listOf(palette.frameInner, palette.frameOuter),
            startY = tl.y,
            endY = bl.y
        )
    )
    drawPath(
        path = reusablePath,
        color = palette.boardSlabEdge.copy(alpha = 0.65f),
        style = Stroke(width = 1.6f)
    )

    // 4. Inner recessed trim directly around the playing grid
    proj.fillQuadPath(-0.012f, -0.012f, 1.012f, 1.012f, reusablePath)
    drawPath(path = reusablePath, color = palette.grooveBg)
}

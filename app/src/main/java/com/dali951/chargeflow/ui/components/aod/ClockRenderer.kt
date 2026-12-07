package com.dali951.chargeflow.ui.components.aod

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dali951.chargeflow.data.prefs.ClockStyle
import com.dali951.chargeflow.ui.theme.ClockFonts
import com.dali951.chargeflow.ui.theme.OutfitFamily

/**
 * Renders all 12 unlocked AOD Clock styles using bundled offline OFL fonts
 * plus a crisp custom 5x7 LED dot-matrix Canvas renderer for DOT_MATRIX_BOLD.
 * Always receives Western 0-9 formatted time strings (Locale.US).
 */
@Composable
fun AodClockText(
    timeText: String,
    style: ClockStyle,
    color: Color = Color.White,
    scale: Float = 1f,
    isThumbnail: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (style == ClockStyle.OFF) {
        if (isThumbnail) {
            Column(
                modifier = modifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(Icons.Rounded.TimerOff, null, tint = color, modifier = Modifier.size(18.dp))
                Text("Off", color = color, fontFamily = OutfitFamily, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }

    if (style == ClockStyle.DOT_MATRIX_BOLD) {
        val h = (if (isThumbnail) 20.dp else 56.dp) * scale
        DotMatrixClockCanvas(
            text = timeText,
            color = color,
            height = h,
            modifier = modifier,
        )
        return
    }

    val baseSize: TextUnit = if (isThumbnail) {
        when (style) {
            ClockStyle.HEAVY_SLAB -> 22.sp
            ClockStyle.INLINE_LINES -> 22.sp
            ClockStyle.STENCIL_SERIF -> 22.sp
            ClockStyle.TECH_WIDE -> 17.sp
            ClockStyle.PIXEL_LIGHT -> 27.sp
            ClockStyle.SERIF_SLAB_MONO -> 18.sp
            ClockStyle.CONDENSED_BOLD -> 22.sp
            ClockStyle.CHUNK_ROUNDED -> 20.sp
            else -> 21.sp
        }
    } else {
        when (style) {
            ClockStyle.HEAVY_SLAB -> (76f * scale).sp
            ClockStyle.INLINE_LINES -> (70f * scale).sp
            ClockStyle.STENCIL_SERIF -> (72f * scale).sp
            ClockStyle.TECH_WIDE -> (56f * scale).sp
            ClockStyle.PIXEL_LIGHT -> (88f * scale).sp
            ClockStyle.SERIF_SLAB_MONO -> (56f * scale).sp
            ClockStyle.CONDENSED_BOLD -> (78f * scale).sp
            ClockStyle.CHUNK_ROUNDED -> (68f * scale).sp
            ClockStyle.ROUNDED_CLEAN -> (68f * scale).sp
            ClockStyle.MODERN_SANS -> (70f * scale).sp
            else -> (68f * scale).sp
        }
    }

    val textStyle = when (style) {
        ClockStyle.MODERN_SANS -> TextStyle(fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = baseSize, letterSpacing = (-1).sp)
        ClockStyle.HEAVY_SLAB -> TextStyle(fontFamily = ClockFonts.slab, fontWeight = FontWeight.Normal, fontSize = baseSize, letterSpacing = 0.sp)
        ClockStyle.INLINE_LINES -> TextStyle(fontFamily = ClockFonts.inline, fontWeight = FontWeight.Normal, fontSize = baseSize, letterSpacing = 1.sp)
        ClockStyle.STENCIL_SERIF -> TextStyle(fontFamily = ClockFonts.stencil, fontWeight = FontWeight.Normal, fontSize = baseSize)
        ClockStyle.TECH_WIDE -> TextStyle(fontFamily = ClockFonts.tech, fontWeight = FontWeight.Medium, fontSize = baseSize, letterSpacing = 1.sp)
        ClockStyle.PIXEL_LIGHT -> TextStyle(fontFamily = ClockFonts.pixel, fontWeight = FontWeight.Normal, fontSize = baseSize, letterSpacing = 1.sp)
        ClockStyle.ROUNDED_CLEAN -> TextStyle(fontFamily = ClockFonts.rounded, fontWeight = FontWeight.SemiBold, fontSize = baseSize)
        ClockStyle.CONDENSED_BOLD -> TextStyle(fontFamily = ClockFonts.condensed, fontWeight = FontWeight.Bold, fontSize = baseSize, letterSpacing = 1.sp)
        ClockStyle.SERIF_SLAB_MONO -> TextStyle(fontFamily = ClockFonts.serifMono, fontWeight = FontWeight.Normal, fontSize = baseSize, letterSpacing = (-1).sp)
        ClockStyle.CHUNK_ROUNDED -> TextStyle(fontFamily = ClockFonts.chunk, fontWeight = FontWeight.Bold, fontSize = baseSize, letterSpacing = 0.5.sp)
        else -> TextStyle(fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = baseSize)
    }

    Text(
        text = timeText,
        style = textStyle.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

@Composable
private fun DotMatrixClockCanvas(
    text: String,
    color: Color,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val clean = text.filter { it in '0'..'9' || it == ':' }
    val cols = clean.sumOf { (if (it == ':') 2 else 5) + 1 } - 1
    val safeCols = cols.coerceAtLeast(1)
    val width = height * (safeCols.toFloat() / 7f)

    Canvas(modifier = modifier.width(width).height(height)) {
        val cell = size.height / 7f
        val r = cell * 0.37f
        var cursorCol = 0
        for (ch in clean) {
            val glyph = GLYPHS_5X7[ch] ?: continue
            val gCols = glyph[0].length
            for (row in glyph.indices) {
                val line = glyph[row]
                for (c in 0 until gCols) {
                    if (line[c] == '#') {
                        drawCircle(
                            color = color,
                            radius = r,
                            center = Offset((cursorCol + c + 0.5f) * cell, (row + 0.5f) * cell),
                        )
                    }
                }
            }
            cursorCol += gCols + 1
        }
    }
}

private val GLYPHS_5X7: Map<Char, List<String>> = mapOf(
    '0' to listOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
    '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to listOf(".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####"),
    '3' to listOf("#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."),
    '4' to listOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to listOf(".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."),
    '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".###."),
    ':' to listOf("..", "##", "##", "..", "##", "##", ".."),
)

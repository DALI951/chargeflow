package com.dali951.chargeflow.ui.components.aod

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.dali951.chargeflow.data.prefs.SpeedometerColor

object SpeedometerPalette {

    fun primaryColor(
        choice: SpeedometerColor,
        brightness: Float,
        progress: Float,
    ): Color {
        val b = brightness.coerceIn(0.2f, 1.0f)
        val base = if (choice.isGradient) {
            batteryLevelColor(progress)
        } else {
            Color(choice.argb)
        }
        return scaleBrightness(base, b)
    }

    fun brush(
        choice: SpeedometerColor,
        brightness: Float,
        center: Offset,
    ): Brush {
        val b = brightness.coerceIn(0.2f, 1.0f)
        return if (choice.isGradient) {
            Brush.sweepGradient(
                colors = listOf(
                    scaleBrightness(Color(0xFF76FF03), b),
                    scaleBrightness(Color(0xFF1DE9B6), b),
                    scaleBrightness(Color(0xFFFFC400), b),
                    scaleBrightness(Color(0xFFFF6D00), b),
                    scaleBrightness(Color(0xFFF50057), b),
                    scaleBrightness(Color(0xFF76FF03), b),
                ),
                center = center,
            )
        } else {
            val c = scaleBrightness(Color(choice.argb), b)
            Brush.linearGradient(listOf(c, c))
        }
    }

    fun linearBrush(choice: SpeedometerColor, brightness: Float): Brush {
        val b = brightness.coerceIn(0.2f, 1.0f)
        return if (choice.isGradient) {
            Brush.horizontalGradient(
                listOf(
                    scaleBrightness(Color(0xFFF50057), b),
                    scaleBrightness(Color(0xFFFFC400), b),
                    scaleBrightness(Color(0xFF76FF03), b),
                ),
            )
        } else {
            val c = scaleBrightness(Color(choice.argb), b)
            Brush.horizontalGradient(listOf(c, c))
        }
    }

    fun trackColor(accent: Color, alpha: Float = 0.22f): Color =
        Color(0xFF3A3A3A).copy(alpha = (alpha * 1.4f).coerceIn(0.15f, 0.45f))

    fun swatchBrush(choice: SpeedometerColor): Brush =
        if (choice.isGradient) {
            Brush.linearGradient(
                listOf(Color(0xFF2979FF), Color(0xFF76FF03), Color(0xFFFFC400), Color(0xFFFF5722)),
            )
        } else {
            val c = Color(choice.argb)
            Brush.linearGradient(listOf(c, c))
        }

    private fun batteryLevelColor(progress: Float): Color {
        val p = progress.coerceIn(0f, 1f)
        return when {
            p < 0.25f -> lerpColor(Color(0xFFF50057), Color(0xFFFF6D00), p / 0.25f)
            p < 0.55f -> lerpColor(Color(0xFFFF6D00), Color(0xFFFFC400), (p - 0.25f) / 0.30f)
            else -> lerpColor(Color(0xFFFFC400), Color(0xFF76FF03), (p - 0.55f) / 0.45f)
        }
    }

    private fun lerpColor(a: Color, b: Color, t: Float): Color {
        val k = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * k,
            green = a.green + (b.green - a.green) * k,
            blue = a.blue + (b.blue - a.blue) * k,
            alpha = 1f,
        )
    }

    private fun scaleBrightness(c: Color, brightness: Float): Color =
        Color(
            red = (c.red * brightness).coerceIn(0f, 1f),
            green = (c.green * brightness).coerceIn(0f, 1f),
            blue = (c.blue * brightness).coerceIn(0f, 1f),
            alpha = c.alpha,
        )
}

package com.otherwurld.g9.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Ink {
    val page = Color(0xFF0B0D10)
    val panel = Color(0xFF14181D)
    val raised = Color(0xFF1E242B)
    val line = Color(0xFF2C343D)
    val text = Color(0xFFE9EDF1)
    val soft = Color(0xFFA3AEBA)
    val faint = Color(0xFF76828F)
    /** The one accent: whatever is selected or pressed. */
    val hot = Color(0xFFFF8A4C)
    val onHot = Color(0xFF1E0D03)
}

val LocalFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

object Type {
    val title = TextStyle(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, color = Ink.text)
    val head = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Ink.text)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, color = Ink.soft)
    val label = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = Ink.text)
    val cap = TextStyle(fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink.text)
}

/** The controller's hue scale is 0-255; brightness is lifted so dim lights still read on screen. */
fun lightColor(c: com.otherwurld.g9.protocol.Hsb): Color =
    Color.hsv(c.h * 360f / 256f, c.s / 100f, (0.35f + 0.65f * c.b / 100f).coerceIn(0f, 1f))

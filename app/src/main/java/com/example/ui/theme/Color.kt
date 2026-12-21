package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Obsidian & Gold Terminal Palette matching the Rajon RS circular emblem
val ObsidianBg = Color(0xFF080A0E)
val SurfaceCard = Color(0xFF0F131A)
val SurfaceElevated = Color(0xFF161C26)
val SurfaceActive = Color(0xFF1E2634)
val BorderHairline = Color(0xFF232C3C)
val BorderSubtle = Color(0xFF1A212E)

val GoldPrimary = Color(0xFFF0B90B)
val GoldDark = Color(0xFFB58900)
val GoldContainer = Color(0xFF292108)

val TextPrimary = Color(0xFFECF1F8)
val TextSecondary = Color(0xFF8F9DB2)
val TextMuted = Color(0xFF5A667A)

// Trading semantic colors
val LongBase = Color(0xFF00C853)
val LongLight = Color(0xFFB9F6CA)
val LongMid = Color(0xFF22C55E)
val LongDeep = Color(0xFF065F26)
val LongNeon = Color(0xFF00E676)

val ShortBase = Color(0xFFEF4444)
val ShortLight = Color(0xFFFFCDD2)
val ShortMid = Color(0xFFEF4444)
val ShortDeep = Color(0xFF8E0D18)
val ShortNeon = Color(0xFFFF1744)

val WarnAmber = Color(0xFFF59E0B)
val WarnAmberBg = Color(0xFF2B1F09)
val InfoCyan = Color(0xFF38BDF8)

/**
 * Exact confidence opacity stops:
 *   50% -> 0.08 (very light)
 *   60% -> 0.15
 *   70% -> 0.25
 *   80% -> 0.35
 *   90-100% -> 0.50 (deep)
 */
fun confidenceOpacity(strength: Int): Float {
    val s = strength.coerceIn(0, 100)
    return when {
        s < 50 -> 0.0f
        s < 60 -> lerpFloat(0.08f, 0.15f, (s - 50) / 10f)
        s < 70 -> lerpFloat(0.15f, 0.25f, (s - 60) / 10f)
        s < 80 -> lerpFloat(0.25f, 0.35f, (s - 70) / 10f)
        s < 90 -> lerpFloat(0.35f, 0.50f, (s - 80) / 10f)
        else -> 0.50f
    }
}

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

/**
 * Vertical gradient stops (TOP = deep, BOTTOM = light):
 *   50%  -> very light (top 0.14, bottom 0.04)
 *   80%  -> medium deep (top 0.50, bottom 0.18)
 *   100% -> fully deep (top 0.88, bottom 0.38)
 */
private fun gradientTopAlpha(strength: Int): Float {
    val s = strength.coerceIn(0, 100)
    return when {
        s < 50 -> 0f
        s < 80 -> lerpFloat(0.14f, 0.50f, (s - 50) / 30f)
        else -> lerpFloat(0.50f, 0.88f, (s - 80) / 20f)
    }
}

private fun gradientBottomAlpha(strength: Int): Float {
    val s = strength.coerceIn(0, 100)
    return when {
        s < 50 -> 0f
        s < 80 -> lerpFloat(0.04f, 0.18f, (s - 50) / 30f)
        else -> lerpFloat(0.18f, 0.38f, (s - 80) / 20f)
    }
}

/**
 * Vertical gradient brush (bottom light -> top deep) shared by row background, left bar, and badge.
 */
fun longVerticalGradient(strength: Int): Brush {
    val t = ((strength.coerceIn(0, 100) - 50) / 50f).coerceIn(0f, 1f)
    val top = lerp(LongBase, LongDeep, t * 0.55f).copy(alpha = gradientTopAlpha(strength))
    val bottom = LongBase.copy(alpha = gradientBottomAlpha(strength))
    return Brush.verticalGradient(colors = listOf(top, bottom))
}

fun shortVerticalGradient(strength: Int): Brush {
    val t = ((strength.coerceIn(0, 100) - 50) / 50f).coerceIn(0f, 1f)
    val top = lerp(ShortBase, ShortDeep, t * 0.55f).copy(alpha = gradientTopAlpha(strength))
    val bottom = ShortBase.copy(alpha = gradientBottomAlpha(strength))
    return Brush.verticalGradient(colors = listOf(top, bottom))
}

/**
 * Solid fallback tints kept for compatibility.
 */
fun longRowBg(strength: Int): Color = LongBase.copy(alpha = confidenceOpacity(strength))

fun shortRowBg(strength: Int): Color = ShortBase.copy(alpha = confidenceOpacity(strength))

fun longLeftBarColor(strength: Int): Color = LongBase.copy(alpha = gradientTopAlpha(strength))

fun shortLeftBarColor(strength: Int): Color = ShortBase.copy(alpha = gradientTopAlpha(strength))

fun longStrengthBg(strength: Int): Color = LongBase.copy(alpha = confidenceOpacity(strength))

fun longStrengthAccent(strength: Int): Color =
    if (strength >= 80) Color.White else LongLight

fun longStrengthBorder(strength: Int): Color =
    LongBase.copy(alpha = (gradientTopAlpha(strength) + 0.18f).coerceIn(0.25f, 0.95f))

fun shortStrengthBg(strength: Int): Color = ShortBase.copy(alpha = confidenceOpacity(strength))

fun shortStrengthAccent(strength: Int): Color =
    if (strength >= 80) Color.White else ShortLight

fun shortStrengthBorder(strength: Int): Color =
    ShortBase.copy(alpha = (gradientTopAlpha(strength) + 0.18f).coerceIn(0.25f, 0.95f))

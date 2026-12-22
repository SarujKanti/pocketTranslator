package com.skd.dictionary.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.skd.dictionary.R

/** The app's own letters (Inter), as on the older screens. */
val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_600, FontWeight.Bold),
)

/** Bright game colours that stay the same by day and by night, so dark words on them always show. */
object Play {
    val Ink = Color(0xFF1A2433)
    val Learn = Color(0xFF006194)
    val StarOn = Color(0xFFFFA000)
    val StarOff = Color(0xFF9AA5B4)
    /** Each tile: its edge colour and its face colour. */
    val Tiles = listOf(
        Color(0xFFF2B630) to Color(0xFFFFF3C4),
        Color(0xFF3DBE84) to Color(0xFFD9F7E8),
        Color(0xFFF06A9B) to Color(0xFFFFE0EC),
        Color(0xFF4E9BEA) to Color(0xFFDDEEFF),
    )
}

/**
 * The Wordbloom look for Compose screens. The colours come from the app's colour resources, so
 * they follow day and night (values-night) like the rest of the app.
 */
@Composable
fun WordbloomTheme(content: @Composable () -> Unit) {
    val primary = colorResource(R.color.primary)
    val surface = colorResource(R.color.surface)
    val text = colorResource(R.color.text_primary)
    val secondary = colorResource(R.color.text_secondary)
    val border = colorResource(R.color.card_border)
    val container = colorResource(R.color.primary_container)
    val page = colorResource(R.color.bg_page)
    val danger = colorResource(R.color.danger)
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = primary, onPrimary = Color.White, primaryContainer = container,
        surface = surface, onSurface = text, onSurfaceVariant = secondary,
        background = page, onBackground = text, outline = border, error = danger,
    ) else lightColorScheme(
        primary = primary, onPrimary = Color.White, primaryContainer = container,
        surface = surface, onSurface = text, onSurfaceVariant = secondary,
        background = page, onBackground = text, outline = border, error = danger,
    )
    val base = MaterialTheme.typography
    MaterialTheme(
        colorScheme = colors,
        typography = base.copy(
            titleLarge = base.titleLarge.copy(fontFamily = Inter),
            titleMedium = base.titleMedium.copy(fontFamily = Inter),
            bodyLarge = base.bodyLarge.copy(fontFamily = Inter),
            bodyMedium = base.bodyMedium.copy(fontFamily = Inter),
            labelLarge = base.labelLarge.copy(fontFamily = Inter),
        ),
        content = content,
    )
}

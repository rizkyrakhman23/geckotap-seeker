package com.geckotap_seeker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val GeckoTapDarkScheme = darkColorScheme(
    primary = SolanaEmerald,
    secondary = SolanaPurple,
    tertiary = CoinGeckoLime,
    background = Obsidian,
    surface = GlassCard,
    surfaceVariant = ObsidianSurface,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onPrimary = Obsidian,
    onSecondary = TextPrimary,
    error = Crimson,
)

/**
 * GeckoTap theme: always the Obsidian dark scheme. Dynamic colour is
 * intentionally off — the brand palette must stay identical on every
 * phone, from an Infinix Hot 11 to a Seeker.
 */
@Composable
fun GeckotapSeekerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GeckoTapDarkScheme,
        typography = Typography,
        content = content,
    )
}

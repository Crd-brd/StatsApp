package com.example.clashapp

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// ---------------------------------------------------------------- classic per-tab palettes

// Player tab: navy + gold
val PlayerScheme = darkColorScheme(
    primary = Color(0xFFFFC107),
    onPrimary = Color(0xFF1A1200),
    background = Color(0xFF0D1B2A),
    surface = Color(0xFF1B263B),
    onBackground = Color.White,
    onSurface = Color.White,
    secondaryContainer = Color(0xFF3A3410),
    onSecondaryContainer = Color(0xFFFFC107),
    error = Color(0xFFFF6B6B)
)
val PlayerHero = listOf(Color(0xFF1E40AF), Color(0xFF0D1B2A))

// Clan tab: deep purple + mint
val ClanScheme = darkColorScheme(
    primary = Color(0xFFC084FC),
    onPrimary = Color(0xFF1A0F2E),
    secondary = Color(0xFF34D399),
    background = Color(0xFF1A0F2E),
    surface = Color(0xFF2A1B45),
    onBackground = Color.White,
    onSurface = Color.White,
    secondaryContainer = Color(0xFF3B2763),
    onSecondaryContainer = Color(0xFFC084FC),
    error = Color(0xFFFF6B6B)
)
val ClanHero = listOf(Color(0xFF6D28D9), Color(0xFF1A0F2E))

// Settings tab: slate + teal
val SettingsScheme = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF94A3B8),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    onBackground = Color.White,
    onSurface = Color.White,
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFF2DD4BF),
    error = Color(0xFFFF6B6B)
)

// Brand colors (logo / splash)
val Cardboard = Color(0xFFC99A5B)
val CardboardDark = Color(0xFF5A3716)
val CardboardTape = Color(0xFFE8D3A8)
val SplashBg = Color(0xFF17110C)

// ---------------------------------------------------------------- selectable themes

/** Colors that are not part of a Material ColorScheme. */
class Extras(
    val hero: List<Color>,      // gradient behind the search bar
    val card: List<Color>,      // gradient of the player profile card
    val onCard: Color           // text/icon color on that card
)

val LocalExtras = compositionLocalOf {
    Extras(PlayerHero, listOf(Color(0xFF1E40AF), Color(0xFF1B263B)), Color.White)
}

class ThemeDef(
    val name: String,
    val isLight: Boolean,
    val preview: Color,
    val scheme: (Int) -> ColorScheme,     // tab index -> colors
    val extras: (Int) -> Extras
)

private fun darkTheme(name: String, bg: Long, surface: Long, primary: Long, secondary: Long): ThemeDef {
    val b = Color(bg)
    val s = Color(surface)
    val p = Color(primary)
    val scheme = darkColorScheme(
        primary = p,
        onPrimary = Color(0xFF0B0B0B),
        secondary = Color(secondary),
        background = b,
        surface = s,
        onBackground = Color.White,
        onSurface = Color.White,
        secondaryContainer = lerp(s, p, 0.28f),
        onSecondaryContainer = p,
        error = Color(0xFFFF6B6B)
    )
    val ex = Extras(
        hero = listOf(lerp(b, p, 0.30f), b),
        card = listOf(lerp(s, p, 0.55f), s),
        onCard = Color.White
    )
    return ThemeDef(name, false, p, { scheme }, { ex })
}

private fun lightTheme(): ThemeDef {
    val p = Color(0xFF1D4ED8)
    val scheme = lightColorScheme(
        primary = p,
        onPrimary = Color.White,
        secondary = Color(0xFF0F766E),
        background = Color(0xFFF4F6FB),
        surface = Color.White,
        onBackground = Color(0xFF111827),
        onSurface = Color(0xFF111827),
        secondaryContainer = Color(0xFFDBE7FF),
        onSecondaryContainer = p,
        error = Color(0xFFD32F2F)
    )
    val ex = Extras(
        hero = listOf(Color(0xFFD9E4FF), Color(0xFFF4F6FB)),
        card = listOf(Color(0xFF1D4ED8), Color(0xFF3B82F6)),
        onCard = Color.White
    )
    return ThemeDef("Light", true, p, { scheme }, { ex })
}

private fun classicTheme(): ThemeDef = ThemeDef(
    name = "Classic",
    isLight = false,
    preview = Color(0xFFFFC107),
    scheme = { tab ->
        when (tab) {
            0 -> PlayerScheme
            1 -> ClanScheme
            else -> SettingsScheme
        }
    },
    extras = { tab ->
        when (tab) {
            0 -> Extras(PlayerHero, listOf(Color(0xFF1E40AF), PlayerScheme.surface), Color.White)
            1 -> Extras(ClanHero, listOf(Color(0xFF6D28D9), ClanScheme.surface), Color.White)
            else -> Extras(
                listOf(SettingsScheme.surface, SettingsScheme.background),
                listOf(SettingsScheme.surface, SettingsScheme.background),
                Color.White
            )
        }
    }
)

val AppThemes: List<ThemeDef> = listOf(
    classicTheme(),                                                   // 0 (default: a color set per tab)
    lightTheme(),                                                     // 1 white mode
    darkTheme("Midnight", 0xFF000000, 0xFF111318, 0xFF7AA2FF, 0xFF9AA4B2),
    darkTheme("Ocean", 0xFF04141F, 0xFF0A2A3C, 0xFF38BDF8, 0xFF2DD4BF),
    darkTheme("Forest", 0xFF08170F, 0xFF10281B, 0xFF4ADE80, 0xFFA3E635),
    darkTheme("Sunset", 0xFF1A0F12, 0xFF2A1A1F, 0xFFFB923C, 0xFFF472B6),
    darkTheme("Berry", 0xFF160C1C, 0xFF261634, 0xFFF472B6, 0xFFC084FC),
    darkTheme("Cardboard", 0xFF17110C, 0xFF261C14, 0xFFC99A5B, 0xFFE8D3A8)
)

fun themeById(id: Int): ThemeDef = AppThemes.getOrElse(id) { AppThemes[0] }

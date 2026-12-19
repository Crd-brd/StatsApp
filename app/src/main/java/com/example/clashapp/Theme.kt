package com.example.clashapp

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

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

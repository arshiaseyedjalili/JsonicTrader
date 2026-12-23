package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// JSONIC TRADER // NOTHING OS POINT-AND-LINE 5-TONE COLOR SYSTEM
// Strictly limited to: Base Dark, Pure White, Silver-Grey, Green, Red
// ============================================================================

// 1. Base Dark
val NothingBlack = Color(0xFF000000)
val NothingCharcoal = Color(0xFF0D0D0D)
val NothingSurface = Color(0xFF141414)
val NothingElevated = Color(0xFF1B1B1B)

// 2. Pure White
val NothingWhite = Color(0xFFFFFFFF)

// 3. Silver-Grey
val NothingSilver = Color(0xFFCCCCCC)
val NothingGrey = Color(0xFF888888)
val NothingMuted = Color(0xFF5A5A5A)
val NothingBorder = Color(0xFF2B2B2B)
val NothingBorderBright = Color(0xFF454545)

// 4. Green Tones (Longs, Active Nodes, Bullish Indicators, Biometric, Buy Dots)
val NothingGreen = Color(0xFF00FF66)
val NothingGreenBright = Color(0xFF2EE575)
val NothingGreenMid = Color(0xFF10B981)
val NothingGreenDeep = Color(0xFF0E4424)

// 5. Red Tones (Shorts, SL/INV, Alerts, Sell Dots, BINANCE LIVE Badge)
val NothingRed = Color(0xFFFF2A2A)
val NothingRedMid = Color(0xFFE53E3E)
val NothingRedDark = Color(0xFFC81E1E)
val NothingRedDeep = Color(0xFF5A1414)

// Semantic Aliases (zero off-palette colors)
val VoidCanvas = NothingBlack
val SurfaceBase = NothingCharcoal
val SurfaceElevated = NothingSurface
val PixelBorder = NothingBorder
val PixelBorderBright = NothingBorderBright

val AccentCyan = NothingWhite
val SignalBull = NothingGreen
val SignalBear = NothingRed
val PowerPurple = NothingSilver
val GradeGold = NothingSilver
val HardCrimson = NothingRedDark

val TextPrimary = NothingWhite
val TextSecondary = NothingSilver
val TextMuted = NothingGrey

val CandleBullFill = NothingGreen
val CandleBearFill = NothingRed
val CandleBullBorder = NothingGreenBright
val CandleBearBorder = NothingRedMid
val PowerBullBox = Color(0x1800FF66)
val PowerBearBox = Color(0x18FF2A2A)
val PrzBandFillTop = Color(0x18FFFFFF)
val PrzBandFillBot = Color(0x1000FF66)

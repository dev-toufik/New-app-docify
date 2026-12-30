package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// --- Docify Professional Material 3 Color System ---

// Light Mode
val CanvasLight = Color(0xFFF8FAFC)          // Background
val SurfaceWhite = Color(0xFFFFFFFF)         // Surface
val SurfaceMutedLight = Color(0xFFF1F5F9)    // Subtle tonal container
val SurfaceSubtleLight = Color(0xFFF8FAFC)
val InkPrimary = Color(0xFF0F172A)           // Main Text
val NavyDeep = Color(0xFF1E293B)             // Deep slate accent
val SlateSecondary = Color(0xFF64748B)       // Secondary Text
val BorderLight = Color(0xFFE2E8F0)          // Border
val BorderSubtleLight = Color(0xFFE2E8F0)

// Primary Brand Blue (Light Mode)
val DocifyBlue = Color(0xFF2563EB)
val DocifyBlueDark = Color(0xFF1D4ED8)
val DocifyBlueSoft = Color(0xFFEFF6FF)
val OnDocifyBlueSoft = Color(0xFF1E40AF)

// Semantic Status
val SuccessGreen = Color(0xFF16A34A)
val SuccessGreenSoft = Color(0xFFDCFCE7)
val OnSuccessGreenSoft = Color(0xFF14532D)
val WarningAmber = Color(0xFFD97706)
val WarningAmberSoft = Color(0xFFFEF3C7)
val DangerCrimson = Color(0xFFDC2626)
val DangerCrimsonSoft = Color(0xFFFEE2E2)
val OnDangerCrimsonSoft = Color(0xFF7F1D1D)

// Dark Mode
val CanvasDark = Color(0xFF0F172A)           // Background
val SurfaceDark = Color(0xFF1E293B)          // Surface
val SurfaceVariantDark = Color(0xFF1E293B)
val SurfaceHighDark = Color(0xFF283548)
val InkDark = Color(0xFFF8FAFC)              // Main Text
val SlateDark = Color(0xFFCBD5E1)            // Secondary Text
val BorderDark = Color(0xFF334155)           // Border

val DocifyBlueLight = Color(0xFF60A5FA)      // Primary (Dark Mode icons/links/accents)
val BlueContainerDark = Color(0xFF1E3A5F)
val OnBlueContainerDark = Color(0xFFDBEAFE)
val SuccessGreenDark = Color(0xFF4ADE80)
val DangerRedDark = Color(0xFFF87171)

// Solid CTA Button Colors (crisp white text with >= 5.1:1 contrast in both Light & Dark Mode)
val BrandButtonStart = Color(0xFF2563EB)
val BrandButtonMid = Color(0xFF2563EB)
val BrandButtonEnd = Color(0xFF1D4ED8)
val DestructiveButtonEnd = Color(0xFFB91C1C)

// Camera / Crop / Enhance Studio Canvas (neutral slate — no teal/neon tint)
val StudioVoid = Color(0xFF0F172A)
val StudioScrim = Color(0x990F172A)
val StudioGlass = Color(0xD91E293B)
val StudioBorder = Color(0x33FFFFFF)
val ScannerAccentLight = Color(0xFF60A5FA)

// Compatibility aliases kept so remaining references stay cleanly mapped to professional blue/slate
val DocifyTeal = DocifyBlue
val DocifyTealDark = DocifyBlueDark
val DocifyTealSoft = DocifyBlueSoft
val OnDocifyTealSoft = OnDocifyBlueSoft
val DocifyTealLight = DocifyBlueLight
val TealContainerDark = BlueContainerDark
val OnTealContainerDark = OnBlueContainerDark
val AccentEmerald = SuccessGreen
val AccentEmeraldSoft = SuccessGreenSoft
val OnAccentEmeraldSoft = OnSuccessGreenSoft
val AccentEmeraldLight = SuccessGreenDark
val EmeraldContainerDark = Color(0xFF14532D)
val OnEmeraldContainerDark = Color(0xFFDCFCE7)
val TrustTeal = DocifyBlue
val TrustTealSoft = DocifyBlueSoft
val OnTrustTealSoft = OnDocifyBlueSoft
val ScannerVermilionLight = ScannerAccentLight
val LaserCyan = DocifyBlue

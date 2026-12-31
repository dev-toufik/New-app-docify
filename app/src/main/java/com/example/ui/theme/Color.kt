package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// --- Docify Modern White & Mint-Green Scanner Color System ---

// Light Mode (clean crisp white cards, soft mint-tinted neutral canvas, fresh emerald-mint accent)
val CanvasLight = Color(0xFFF4F8F6)          // Soft mint-neutral background
val SurfaceWhite = Color(0xFFFFFFFF)         // Crisp white cards & surfaces
val SurfaceMutedLight = Color(0xFFEAF2EE)    // Subtle container tint
val SurfaceSubtleLight = Color(0xFFF4F8F6)
val InkPrimary = Color(0xFF13221D)           // Deep charcoal-forest primary text
val NavyDeep = Color(0xFF4F6B61)             // Secondary accent slate-green
val SlateSecondary = Color(0xFF5A7068)       // Secondary readable text
val BorderLight = Color(0xFFDDE7E2)          // Crisp subtle divider/border
val BorderSubtleLight = Color(0xFFE5EEE9)

// Primary Mint-Emerald (Light Mode)
val DocifyBlue = Color(0xFF009E73)           // Signature mint-emerald primary
val DocifyBlueDark = Color(0xFF007B59)       // Deep emerald hover/pressed
val DocifyBlueSoft = Color(0xFFE2F5EE)       // Soft mint container tint
val OnDocifyBlueSoft = Color(0xFF004F39)     // High-contrast text on mint container

// Semantic Status (Light Mode)
val SuccessGreen = Color(0xFF059669)
val SuccessGreenSoft = Color(0xFFE3F6EF)
val OnSuccessGreenSoft = Color(0xFF065F46)
val WarningAmber = Color(0xFFB46B24)
val WarningAmberSoft = Color(0xFFFAF0E4)
val DangerCrimson = Color(0xFFC44747)
val DangerCrimsonSoft = Color(0xFFF9EAEA)
val OnDangerCrimsonSoft = Color(0xFF7D2A2A)

// Dark Mode (deep obsidian-forest canvas with luminous mint accents)
val CanvasDark = Color(0xFF0D1513)           // Deep calm dark background
val SurfaceDark = Color(0xFF15201D)          // Elevated card surface
val SurfaceVariantDark = Color(0xFF1E2D29)   // Secondary surface
val SurfaceHighDark = Color(0xFF1E2D29)
val InkDark = Color(0xFFECF5F1)              // Crisp readable off-white text
val SlateDark = Color(0xFFA7BDB4)            // Secondary text
val BorderDark = Color(0xFF283A34)           // Subtle dark border

val DocifyBlueLight = Color(0xFF34D399)      // Luminous mint accent (Dark Mode)
val BlueContainerDark = Color(0xFF133A2E)    // Deep emerald container
val OnBlueContainerDark = Color(0xFFD1FAE5)  // Bright mint-white on container
val SuccessGreenDark = Color(0xFF6EE7B7)
val DangerRedDark = Color(0xFFE58B8B)

// Primary CTA Button Colors (crisp mint-emerald gradient with white text)
val BrandButtonStart = Color(0xFF00A878)
val BrandButtonMid = Color(0xFF009E73)
val BrandButtonEnd = Color(0xFF007B59)
val DestructiveButtonEnd = Color(0xFFA93939)

// Camera / Crop / Enhance Studio Canvas (neutral dark obsidian)
val StudioVoid = Color(0xFF0D1513)
val StudioScrim = Color(0x990D1513)
val StudioGlass = Color(0xD915201D)
val StudioBorder = Color(0x33FFFFFF)
val ScannerAccentLight = Color(0xFF34D399)

// Compatibility aliases mapped cleanly to mint-green scanner palette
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
val EmeraldContainerDark = Color(0xFF133A2E)
val OnEmeraldContainerDark = Color(0xFFD1FAE5)
val TrustTeal = DocifyBlue
val TrustTealSoft = DocifyBlueSoft
val OnTrustTealSoft = OnDocifyBlueSoft
val ScannerVermilionLight = ScannerAccentLight
val LaserCyan = DocifyBlue

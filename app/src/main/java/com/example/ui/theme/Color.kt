package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// --- Docify Premium Slate & Emerald Color System ---

// Light Mode (clean crisp white cards, cool slate canvas, high-contrast emerald accent)
val CanvasLight = Color(0xFFF5F7FA)          // Main light background
val SurfaceWhite = Color(0xFFFFFFFF)         // Crisp white cards & surfaces
val SurfaceMutedLight = Color(0xFFEDF2F7)    // Elevated/muted container tint
val SurfaceSubtleLight = Color(0xFFF5F7FA)
val InkPrimary = Color(0xFF17212B)           // Primary readable text
val NavyDeep = Color(0xFF475569)             // Deep slate accent
val SlateSecondary = Color(0xFF64748B)       // Secondary readable text
val BorderLight = Color(0xFFE2E8F0)          // Crisp divider/border
val BorderSubtleLight = Color(0xFFE2E8F0)

// Primary Emerald (Light Mode)
val DocifyBlue = Color(0xFF009B70)           // Signature emerald accent
val DocifyBlueDark = Color(0xFF007D59)       // Deep emerald hover/pressed
val DocifyBlueSoft = Color(0xFFDFF5EC)       // Soft emerald container tint
val OnDocifyBlueSoft = Color(0xFF004D37)     // High-contrast text on emerald container

// Semantic Status (Light Mode)
val SuccessGreen = Color(0xFF008F67)
val SuccessGreenSoft = Color(0xFFE2F6EF)
val OnSuccessGreenSoft = Color(0xFF064E3B)
val WarningAmber = Color(0xFFB45309)
val WarningAmberSoft = Color(0xFFFEF3C7)
val DangerCrimson = Color(0xFFC83A3A)
val DangerCrimsonSoft = Color(0xFFFDECEC)
val OnDangerCrimsonSoft = Color(0xFF7F1D1D)

// Dark Mode (high-contrast slate canvas, distinct cards, luminous emerald accent)
val CanvasDark = Color(0xFF101820)           // Main dark background
val SurfaceDark = Color(0xFF1B2930)          // Card background
val SurfaceVariantDark = Color(0xFF24343D)   // Elevated surfaces
val SurfaceHighDark = Color(0xFF24343D)
val InkDark = Color(0xFFF1F5F9)              // Main readable text
val SlateDark = Color(0xFFAAB7C2)            // Secondary readable text
val BorderDark = Color(0xFF344650)           // Crisp borders and dividers

val DocifyBlueLight = Color(0xFF00C78A)      // Primary emerald accent (Dark Mode)
val OnPrimaryDark = Color(0xFF0A1A14)        // High-contrast dark text on #00C78A (8.4:1)
val BlueContainerDark = Color(0xFF103D31)    // Selected emerald container (Dark Mode)
val OnBlueContainerDark = Color(0xFF8EF5CF)  // High-contrast mint text on container
val SuccessGreenDark = Color(0xFF34D399)
val DangerRedDark = Color(0xFFF87171)

// Primary CTA Button Colors (accessible emerald fill in Light Mode with white text)
val BrandButtonStart = Color(0xFF009B70)
val BrandButtonMid = Color(0xFF008560)
val BrandButtonEnd = Color(0xFF007252)
val DestructiveButtonEnd = Color(0xFFA93939)

// Camera / Crop / Enhance Studio Canvas (aligned to dark slate palette)
val StudioVoid = Color(0xFF101820)
val StudioScrim = Color(0x99101820)
val StudioGlass = Color(0xE61B2930)
val StudioBorder = Color(0xFF344650)
val ScannerAccentLight = Color(0xFF00C78A)

// Compatibility aliases mapped cleanly to emerald scanner palette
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
val EmeraldContainerDark = Color(0xFF133D32)
val OnEmeraldContainerDark = Color(0xFFA7F3D0)
val TrustTeal = DocifyBlue
val TrustTealSoft = DocifyBlueSoft
val OnTrustTealSoft = OnDocifyBlueSoft
val ScannerVermilionLight = ScannerAccentLight
val LaserCyan = DocifyBlue

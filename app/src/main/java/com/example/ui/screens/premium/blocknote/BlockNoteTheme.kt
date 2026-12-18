package com.example.ui.screens.premium.blocknote

import androidx.compose.ui.graphics.Color

object BlockNoteTheme {
    val PrimaryBlue = Color(0xFF0284C7)
    val DeepBlue = Color(0xFF2563EB)
    val IndigoAccent = Color(0xFF6366F1)
    val PurpleAccent = Color(0xFF7C3AED)
    val AmberAccent = Color(0xFFF59E0B)
    val EmeraldAccent = Color(0xFF10B981)
    val RoseAccent = Color(0xFFEF4444)

    val NoteColors = listOf(
        0xFF0284C7, // LinkUp Ocean Blue
        0xFF2563EB, // Electric Blue
        0xFF6366F1, // Indigo
        0xFF7C3AED, // Purple
        0xFF0D9488, // Teal
        0xFF10B981, // Emerald
        0xFFF59E0B, // Amber
        0xFFEF4444, // Rose
        0xFF475569  // Slate
    )

    val TextColorPalette = listOf(
        0L,         // Default Theme Text
        0xFF0F172A, // Ink Charcoal
        0xFF1D4ED8, // Royal Blue
        0xFF047857, // Forest Emerald
        0xFFB45309, // Warm Amber
        0xFFDC2626, // Crimson
        0xFF7C3AED, // Violet
        0xFF0E7490  // Cyan Deep
    )

    val HighlightPalette = listOf(
        0L,         // None
        0x66FDE047, // Sunny Yellow
        0x6686EFAC, // Mint Green
        0x6693C5FD, // Sky Blue
        0x66F9A8D4, // Rose Pink
        0x66C4B5FD  // Soft Lavender
    )

    val PaperBgPalette = listOf(
        0L,         // Style Default
        0xFFFFFFFF, // Pure White
        0xFFFFFBEB, // Warm Cream
        0xFFECFDF5, // Soft Mint
        0xFFEFF6FF, // Sky Blue
        0xFFF5F3FF, // Lavender Mist
        0xFFFFF1F2, // Rose Blush
        0xFF0E1D33, // Midnight Navy
        0xFF1E293B  // Graphite Slate
    )
}

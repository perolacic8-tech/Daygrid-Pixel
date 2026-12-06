package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Curated Pixel Material You fallback palette: Botanical Sage & Slate Indigo
val TealPrimaryLight = Color(0xFF1C4E4F)
val OnTealPrimaryLight = Color(0xFFFFFFFF)
val TealContainerLight = Color(0xFFC8E9E4)
val OnTealContainerLight = Color(0xFF042021)

val SageSecondaryLight = Color(0xFF4A6361)
val OnSageSecondaryLight = Color(0xFFFFFFFF)
val SageContainerLight = Color(0xFFCCE8E4)
val OnSageContainerLight = Color(0xFF06201E)

val AmberTertiaryLight = Color(0xFF8B501E)
val OnAmberTertiaryLight = Color(0xFFFFFFFF)
val AmberContainerLight = Color(0xFFFFDCC3)
val OnAmberTertiaryContainerLight = Color(0xFF301400)

val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

val BackgroundLight = Color(0xFFF6F5F0)
val OnBackgroundLight = Color(0xFF191C1B)
val SurfaceLight = Color(0xFFF6F5F0)
val OnSurfaceLight = Color(0xFF191C1B)
val SurfaceVariantLight = Color(0xFFDFE4E0)
val OnSurfaceVariantLight = Color(0xFF414946)
val OutlineLight = Color(0xFF717976)
val OutlineVariantLight = Color(0xFFC1C8C4)
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF0EFE9)
val SurfaceContainerLight = Color(0xFFEAE9E2)
val SurfaceContainerHighLight = Color(0xFFE4E3DC)
val SurfaceContainerHighestLight = Color(0xFFDEDDD6)

// Dark palette — deep charcoal-slate with luminous sage/mint & warm amber accents
val TealPrimaryDark = Color(0xFF9AD3CC)
val OnTealPrimaryDark = Color(0xFF003736)
val TealContainerDark = Color(0xFF0F4F4D)
val OnTealContainerDark = Color(0xFFB6EFE7)

val SageSecondaryDark = Color(0xFFB1CCC8)
val OnSageSecondaryDark = Color(0xFF1C3533)
val SageContainerDark = Color(0xFF334B49)
val OnSageContainerDark = Color(0xFFCCE8E4)

val AmberTertiaryDark = Color(0xFFFFB77E)
val OnAmberTertiaryDark = Color(0xFF4E2600)
val AmberContainerDark = Color(0xFF6E3907)
val OnAmberTertiaryContainerDark = Color(0xFFFFDCC3)

val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

val BackgroundDark = Color(0xFF111413)
val OnBackgroundDark = Color(0xFFE1E3E0)
val SurfaceDark = Color(0xFF111413)
val OnSurfaceDark = Color(0xFFE1E3E0)
val SurfaceVariantDark = Color(0xFF404946)
val OnSurfaceVariantDark = Color(0xFFC0C8C5)
val OutlineDark = Color(0xFF8A938F)
val OutlineVariantDark = Color(0xFF404946)
val SurfaceContainerLowestDark = Color(0xFF0C0F0E)
val SurfaceContainerLowDark = Color(0xFF191C1B)
val SurfaceContainerDark = Color(0xFF1D2120)
val SurfaceContainerHighDark = Color(0xFF272B2A)
val SurfaceContainerHighestDark = Color(0xFF323635)

// Subject semantic color accents (8 harmonious Material You tones)
data class SubjectPalette(
    val accent: Color,
    val containerLight: Color,
    val onContainerLight: Color,
    val containerDark: Color,
    val onContainerDark: Color,
)

val SubjectPalettes = listOf(
    SubjectPalette(Color(0xFF1C6B6A), Color(0xFFCDECE9), Color(0xFF072B2B), Color(0xFF154241), Color(0xFFB9EBE6)),
    SubjectPalette(Color(0xFF3F5FA8), Color(0xFFD8E2FF), Color(0xFF0D2150), Color(0xFF21376A), Color(0xFFC9DAFF)),
    SubjectPalette(Color(0xFFC06A2B), Color(0xFFFFDFC8), Color(0xFF3B1A00), Color(0xFF5D310D), Color(0xFFFFD3B4)),
    SubjectPalette(Color(0xFF5E7E3C), Color(0xFFDCECC6), Color(0xFF182A07), Color(0xFF30441B), Color(0xFFCDE5AE)),
    SubjectPalette(Color(0xFF8D4E7A), Color(0xFFFAD8EE), Color(0xFF38112D), Color(0xFF542847), Color(0xFFF5CBE6)),
    SubjectPalette(Color(0xFF476C8A), Color(0xFFD1E5F6), Color(0xFF0B2538), Color(0xFF223C50), Color(0xFFC0DDF5)),
    SubjectPalette(Color(0xFFB24A4A), Color(0xFFFFDAD8), Color(0xFF3E0B0D), Color(0xFF5C2122), Color(0xFFFFCACA)),
    SubjectPalette(Color(0xFF6B5BA6), Color(0xFFE6DEFF), Color(0xFF21134C), Color(0xFF3A2F63), Color(0xFFDCD2FF)),
)

fun subjectPaletteFor(index: Int): SubjectPalette {
    val safe = ((index % SubjectPalettes.size) + SubjectPalettes.size) % SubjectPalettes.size
    return SubjectPalettes[safe]
}

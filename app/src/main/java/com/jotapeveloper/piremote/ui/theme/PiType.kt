package com.jotapeveloper.piremote.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R

// Same files the bridge serves to the web (OFL, see assets/licenses).
// Variable fonts: one file, the weight is a variation axis.

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, vararg weights: Int) = FontFamily(
    weights.map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
)

val JakartaFamily = variable(R.font.jakarta_variable, 300, 400, 500, 600, 700)
val InterFamily = variable(R.font.inter_variable, 300, 400, 500, 600, 700)
val SourceSerifFamily = variable(R.font.source_serif_variable, 300, 400, 500, 600, 700)

/** Data only: paths, commands, readouts, numbers. Never prose. */
val PlexMonoFamily = FontFamily(
    Font(R.font.plex_mono_regular, FontWeight.Normal),
    Font(R.font.plex_mono_medium, FontWeight.Medium),
    Font(R.font.plex_mono_semibold, FontWeight.SemiBold),
)

/** Reading font picked in Appearance (web: `pi.font`). */
enum class ReadingFont(val family: FontFamily) {
    JAKARTA(JakartaFamily),
    INTER(InterFamily),
    SOURCE_SERIF(SourceSerifFamily),
    PLEX_MONO(PlexMonoFamily),
    SYSTEM(FontFamily.Default),
}

/** Monospace data style with tabular digits, so numbers don't dance. */
val MonoData = TextStyle(fontFamily = PlexMonoFamily, fontFeatureSettings = "tnum")

fun piTypography(font: FontFamily = JakartaFamily): Typography {
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = font)
    return Typography(
        displayLarge = base.displayLarge.f(), displayMedium = base.displayMedium.f(),
        displaySmall = base.displaySmall.f(),
        headlineLarge = base.headlineLarge.f(), headlineMedium = base.headlineMedium.f(),
        headlineSmall = base.headlineSmall.f(),
        titleLarge = base.titleLarge.f().copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.f().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.f(),
        // chat prose: 14 sp, line height 1.5 (web v0.122.2)
        bodyLarge = base.bodyLarge.f().copy(fontSize = 14.sp, lineHeight = 21.sp),
        bodyMedium = base.bodyMedium.f().copy(fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = base.bodySmall.f(),
        labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(),
        labelSmall = base.labelSmall.f(),
    )
}

val PiTypography = piTypography()

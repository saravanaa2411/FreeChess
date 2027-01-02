package io.github.saravanaa2411.kuttyknight.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * The rounded open-license font of Kids mode: Nunito (SIL OFL 1.1).
 *
 * One variable font file holds every weight. Android 8 and newer use the chosen weight;
 * older phones draw the normal weight and let the system add bold. Nunito has no Tamil
 * letters, so the phone's system font draws Tamil text through the normal font fallback.
 */
val NunitoFontFamily: FontFamily = FontFamily(
    Font(
        R.font.nunito,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        R.font.nunito,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.nunito,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        R.font.nunito,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

/** The text styles of a theme style. Kids uses Nunito; Adult uses the plain system font. */
fun appTypography(style: ThemeStyle): Typography {
    if (style != ThemeStyle.KIDS) return Typography()
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.withFont(NunitoFontFamily),
        displayMedium = base.displayMedium.withFont(NunitoFontFamily),
        displaySmall = base.displaySmall.withFont(NunitoFontFamily),
        headlineLarge = base.headlineLarge.withFont(NunitoFontFamily),
        headlineMedium = base.headlineMedium.withFont(NunitoFontFamily),
        headlineSmall = base.headlineSmall.withFont(NunitoFontFamily),
        titleLarge = base.titleLarge.withFont(NunitoFontFamily),
        titleMedium = base.titleMedium.withFont(NunitoFontFamily),
        titleSmall = base.titleSmall.withFont(NunitoFontFamily),
        bodyLarge = base.bodyLarge.withFont(NunitoFontFamily),
        bodyMedium = base.bodyMedium.withFont(NunitoFontFamily),
        bodySmall = base.bodySmall.withFont(NunitoFontFamily),
        labelLarge = base.labelLarge.withFont(NunitoFontFamily),
        labelMedium = base.labelMedium.withFont(NunitoFontFamily),
        labelSmall = base.labelSmall.withFont(NunitoFontFamily),
    )
}

private fun TextStyle.withFont(family: FontFamily): TextStyle = copy(fontFamily = family)

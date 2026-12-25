package fr.saime.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import fr.saime.app.R

/** Nunito est embarquée en un seul fichier à graisse variable (licence : `res/raw/nunito_ofl.txt`). */
@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: FontWeight) = Font(
    resId = R.font.nunito,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Nunito = FontFamily(
    nunito(FontWeight.Medium),
    nunito(FontWeight.Bold),
    nunito(FontWeight.ExtraBold),
    nunito(FontWeight.Black),
)

private fun style(weight: FontWeight, size: TextUnit, lineHeight: TextUnit) = TextStyle(
    fontFamily = Nunito,
    fontWeight = weight,
    fontSize = size,
    lineHeight = lineHeight,
)

internal val SaimeTypography = Typography(
    displayLarge = style(FontWeight.Black, 56.sp, 64.sp),
    displayMedium = style(FontWeight.Black, 44.sp, 52.sp),
    displaySmall = style(FontWeight.Black, 36.sp, 44.sp),
    headlineLarge = style(FontWeight.ExtraBold, 32.sp, 40.sp),
    headlineMedium = style(FontWeight.ExtraBold, 28.sp, 36.sp),
    headlineSmall = style(FontWeight.ExtraBold, 24.sp, 32.sp),
    titleLarge = style(FontWeight.ExtraBold, 22.sp, 28.sp),
    titleMedium = style(FontWeight.ExtraBold, 18.sp, 24.sp),
    titleSmall = style(FontWeight.Bold, 16.sp, 22.sp),
    bodyLarge = style(FontWeight.Medium, 17.sp, 24.sp),
    bodyMedium = style(FontWeight.Medium, 15.sp, 22.sp),
    bodySmall = style(FontWeight.Medium, 13.sp, 18.sp),
    labelLarge = style(FontWeight.ExtraBold, 16.sp, 20.sp),
    labelMedium = style(FontWeight.Bold, 14.sp, 18.sp),
    labelSmall = style(FontWeight.Bold, 12.sp, 16.sp),
)

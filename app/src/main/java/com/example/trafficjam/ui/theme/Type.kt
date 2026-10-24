package com.example.trafficjam.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.trafficjam.R

// Overpass and Overpass Mono are variable fonts (SIL Open Font License, see docs/licenses).
@OptIn(ExperimentalTextApi::class)
private fun variableFont(resource: Int, weight: FontWeight) = Font(
    resId = resource,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

val Overpass = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { variableFont(R.font.overpass, it) }
)

/** For numbers such as distances and scores. */
val OverpassMono = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
        .map { variableFont(R.font.overpass_mono, it) }
)

private val Base = Typography()

private fun TextStyle.overpass(weight: FontWeight? = null) =
    copy(fontFamily = Overpass, fontWeight = weight ?: fontWeight)

val Typography = Typography(
    displayLarge = Base.displayLarge.overpass(FontWeight.Bold),
    displayMedium = Base.displayMedium.overpass(FontWeight.Bold),
    displaySmall = Base.displaySmall.overpass(FontWeight.Bold),
    headlineLarge = Base.headlineLarge.overpass(FontWeight.ExtraBold),
    headlineMedium = Base.headlineMedium.overpass(FontWeight.ExtraBold),
    headlineSmall = Base.headlineSmall.overpass(FontWeight.Bold),
    titleLarge = Base.titleLarge.overpass(FontWeight.Bold),
    titleMedium = Base.titleMedium.overpass(FontWeight.Bold),
    titleSmall = Base.titleSmall.overpass(FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.overpass(),
    bodyMedium = Base.bodyMedium.overpass(),
    bodySmall = Base.bodySmall.overpass(),
    labelLarge = Base.labelLarge.overpass(FontWeight.SemiBold),
    labelMedium = Base.labelMedium.overpass(FontWeight.SemiBold),
    labelSmall = Base.labelSmall.overpass(FontWeight.SemiBold).copy(letterSpacing = 0.3.sp)
)

package com.experimentoslcs.wikilocal.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.experimentoslcs.wikilocal.R

private const val ARREDONDADA = 100f
private const val RETA = 0f

/** O Android não ajusta sozinho o desenho da letra ao tamanho do texto, então cada estilo tem a própria família. */
@OptIn(ExperimentalTextApi::class)
private fun TextStyle.comGoogleSans(redondeza: Float): TextStyle {
    val pesos = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
    return copy(
        fontFamily = FontFamily(
            listOf(FontStyle.Normal, FontStyle.Italic).flatMap { postura ->
                pesos.map { peso ->
                    Font(
                        R.font.google_sans_flex, peso, postura,
                        variationSettings = FontVariation.Settings(
                            FontVariation.weight(peso.weight),
                            FontVariation.opticalSizing(fontSize),
                            FontVariation.slant(if (postura == FontStyle.Italic) -10f else 0f),
                            FontVariation.Setting("ROND", redondeza),
                        ),
                    )
                }
            },
        ),
    )
}

/** Google Sans Flex em todo o app: arredondada em títulos e botões, reta no texto corrido. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val TipografiaWikiLocal = Typography(fontFamily = FontFamily.Default).run { // sem a família, o Material dá aos estilos Emphasized o peso dos comuns
    fun TextStyle.titulo() = comGoogleSans(ARREDONDADA)
    fun TextStyle.texto() = comGoogleSans(RETA)
    copy(
        displayLarge = displayLarge.titulo(), displayMedium = displayMedium.titulo(), displaySmall = displaySmall.titulo(),
        headlineLarge = headlineLarge.titulo(), headlineMedium = headlineMedium.titulo(), headlineSmall = headlineSmall.titulo(),
        titleLarge = titleLarge.titulo(), titleMedium = titleMedium.titulo(), titleSmall = titleSmall.titulo(),
        bodyLarge = bodyLarge.texto(), bodyMedium = bodyMedium.texto(), bodySmall = bodySmall.texto(),
        labelLarge = labelLarge.titulo(), labelMedium = labelMedium.titulo(), labelSmall = labelSmall.titulo(),
        displayLargeEmphasized = displayLargeEmphasized.titulo(), displayMediumEmphasized = displayMediumEmphasized.titulo(), displaySmallEmphasized = displaySmallEmphasized.titulo(),
        headlineLargeEmphasized = headlineLargeEmphasized.titulo(), headlineMediumEmphasized = headlineMediumEmphasized.titulo(), headlineSmallEmphasized = headlineSmallEmphasized.titulo(),
        titleLargeEmphasized = titleLargeEmphasized.titulo(), titleMediumEmphasized = titleMediumEmphasized.titulo(), titleSmallEmphasized = titleSmallEmphasized.titulo(),
        bodyLargeEmphasized = bodyLargeEmphasized.texto(), bodyMediumEmphasized = bodyMediumEmphasized.texto(), bodySmallEmphasized = bodySmallEmphasized.texto(),
        labelLargeEmphasized = labelLargeEmphasized.titulo(), labelMediumEmphasized = labelMediumEmphasized.titulo(), labelSmallEmphasized = labelSmallEmphasized.titulo(),
    )
}

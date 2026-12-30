package com.experimentoslcs.wikilocal.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.Destaque
import com.experimentoslcs.wikilocal.Tema

/** Tema e cor escolhidos em Ajustes, Google Sans Flex e movimento expressivo do Material 3. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TemaWikiLocal(conteudo: @Composable () -> Unit) {
    val tema = Aparencia.tema
    val destaque = Aparencia.destaque
    MaterialExpressiveTheme(
        colorScheme = emTransicao(remember(tema, destaque) { cores(tema, destaque) }),
        typography = TipografiaWikiLocal,
        motionScheme = MotionScheme.expressive(),
        content = conteudo,
    )
}

/** As cores passam das antigas para as novas em um quarto de segundo, a partir do que estiver na tela, para nunca piscar. */
@Composable
internal fun emTransicao(novas: ColorScheme): ColorScheme {
    var agora by remember { mutableStateOf(novas) }
    LaunchedEffect(novas) {
        val antes = agora
        if (antes !== novas) animate(0f, 1f, animationSpec = tween(250)) { parte, _ -> agora = if (parte >= 1f) novas else antes.ate(novas, parte) }
    }
    return agora
}

private fun ColorScheme.ate(para: ColorScheme, parte: Float): ColorScheme {
    fun m(a: Color, b: Color) = lerp(a, b, parte)
    return para.copy(
        primary = m(primary, para.primary), onPrimary = m(onPrimary, para.onPrimary), primaryContainer = m(primaryContainer, para.primaryContainer),
        onPrimaryContainer = m(onPrimaryContainer, para.onPrimaryContainer), inversePrimary = m(inversePrimary, para.inversePrimary), secondary = m(secondary, para.secondary),
        onSecondary = m(onSecondary, para.onSecondary), secondaryContainer = m(secondaryContainer, para.secondaryContainer), onSecondaryContainer = m(onSecondaryContainer, para.onSecondaryContainer),
        tertiary = m(tertiary, para.tertiary), onTertiary = m(onTertiary, para.onTertiary), tertiaryContainer = m(tertiaryContainer, para.tertiaryContainer),
        onTertiaryContainer = m(onTertiaryContainer, para.onTertiaryContainer), background = m(background, para.background), onBackground = m(onBackground, para.onBackground),
        surface = m(surface, para.surface), onSurface = m(onSurface, para.onSurface), surfaceVariant = m(surfaceVariant, para.surfaceVariant),
        onSurfaceVariant = m(onSurfaceVariant, para.onSurfaceVariant), surfaceTint = m(surfaceTint, para.surfaceTint), inverseSurface = m(inverseSurface, para.inverseSurface),
        inverseOnSurface = m(inverseOnSurface, para.inverseOnSurface), error = m(error, para.error), onError = m(onError, para.onError),
        errorContainer = m(errorContainer, para.errorContainer), onErrorContainer = m(onErrorContainer, para.onErrorContainer), outline = m(outline, para.outline),
        outlineVariant = m(outlineVariant, para.outlineVariant), surfaceBright = m(surfaceBright, para.surfaceBright), surfaceDim = m(surfaceDim, para.surfaceDim),
        surfaceContainer = m(surfaceContainer, para.surfaceContainer), surfaceContainerHigh = m(surfaceContainerHigh, para.surfaceContainerHigh), surfaceContainerHighest = m(surfaceContainerHighest, para.surfaceContainerHighest),
        surfaceContainerLow = m(surfaceContainerLow, para.surfaceContainerLow), surfaceContainerLowest = m(surfaceContainerLowest, para.surfaceContainerLowest),
    )
}

/** No escuro, o fundo é sempre cinza neutro, ou preto no AMOLED. */
internal fun cores(tema: Tema, destaque: Destaque): ColorScheme =
    if (tema == Tema.CLARO) claras(destaque) else escuras(destaque).comFundoNeutro(amoled = tema == Tema.AMOLED)

/** Tons de uma cor, como no Material 3: 0 é preto e 100 é branco. */
private class Tons(private val matiz: Float, private val croma: Float) {
    operator fun get(tom: Int) = Color(ColorUtils.M3HCTToColor(matiz, croma, tom.toFloat()))
}

private class Paleta(destaque: Destaque) {
    private val hct = FloatArray(3).also { ColorUtils.colorToM3HCT(destaque.argb, it) }

    /** O destaque entra exato nos botões e marcas; os outros papéis saem dos tons dele. */
    val exata = Color(destaque.argb)
    val sobreExata = letraSobre(destaque)
    val primaria = Tons(hct[0], hct[1])
    val secundaria = Tons(hct[0], 16f)
    val terciaria = Tons((hct[0] + 60f) % 360f, 24f)
    val neutra = Tons(hct[0], 4f)
    val neutraVariante = Tons(hct[0], 8f)
}

private fun claras(destaque: Destaque): ColorScheme = Paleta(destaque).run {
    lightColorScheme(
        primary = exata, onPrimary = sobreExata, primaryContainer = primaria[90], onPrimaryContainer = primaria[10], inversePrimary = primaria[80],
        secondary = secundaria[40], onSecondary = secundaria[100], secondaryContainer = secundaria[90], onSecondaryContainer = secundaria[10],
        tertiary = terciaria[40], onTertiary = terciaria[100], tertiaryContainer = terciaria[90], onTertiaryContainer = terciaria[10],
        background = neutra[98], onBackground = neutra[10], surface = neutra[98], onSurface = neutra[10], surfaceTint = exata,
        surfaceVariant = neutraVariante[90], onSurfaceVariant = neutraVariante[30], outline = neutraVariante[50], outlineVariant = neutraVariante[80],
        inverseSurface = neutra[20], inverseOnSurface = neutra[95], surfaceBright = neutra[98], surfaceDim = neutra[87],
        surfaceContainerLowest = neutra[100], surfaceContainerLow = neutra[96], surfaceContainer = neutra[94],
        surfaceContainerHigh = neutra[92], surfaceContainerHighest = neutra[90],
    )
}

private fun escuras(destaque: Destaque): ColorScheme = Paleta(destaque).run {
    darkColorScheme(
        primary = exata, onPrimary = sobreExata, primaryContainer = primaria[30], onPrimaryContainer = primaria[90], inversePrimary = primaria[40],
        secondary = secundaria[80], onSecondary = secundaria[20], secondaryContainer = secundaria[30], onSecondaryContainer = secundaria[90],
        tertiary = terciaria[80], onTertiary = terciaria[20], tertiaryContainer = terciaria[30], onTertiaryContainer = terciaria[90],
    )
}

private fun ColorScheme.comFundoNeutro(amoled: Boolean): ColorScheme {
    val cinzas = Tons(0f, 0f)
    // No AMOLED, o fundo é preto puro, e o que fica sobre ele só clareia o bastante para se distinguir.
    fun fundo(noEscuro: Int, noAmoled: Int) = cinzas[if (amoled) noAmoled else noEscuro]
    return copy(
        background = fundo(6, 0), surface = fundo(6, 0), surfaceDim = fundo(6, 0), surfaceBright = fundo(24, 20),
        surfaceContainerLowest = fundo(4, 0), surfaceContainerLow = fundo(10, 5), surfaceContainer = fundo(12, 6),
        surfaceContainerHigh = fundo(17, 11), surfaceContainerHighest = fundo(22, 17), surfaceVariant = fundo(30, 25),
        surfaceTint = cinzas[80], onBackground = cinzas[90], onSurface = cinzas[90], onSurfaceVariant = cinzas[80],
        outline = cinzas[60], outlineVariant = cinzas[30], inverseSurface = cinzas[90], inverseOnSurface = cinzas[20],
    )
}

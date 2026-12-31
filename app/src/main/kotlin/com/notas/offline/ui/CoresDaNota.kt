package com.notas.offline.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.notas.offline.Aparencia
import com.notas.offline.CorDaNota
import com.notas.offline.Tema
import com.notas.offline.Tom
import com.notas.offline.editorreader.LocalNaFrente
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

// As cores de uma nota com cor própria. A conta é a do conceito aprovado em 26/12/2026.

private val prontos = ConcurrentHashMap<CorDaNota, ColorScheme>()

/**
 * Todos os papéis do Material com a cor da nota: `background` e `surface` são o fundo da tela, e `surfaceContainer`, o cartão
 * e as barras. O que fica sobre o fundo usa `onBackground`; sobre o cartão, `onSurface`. No Claro os dois são diferentes.
 */
internal val CorDaNota.esquema: ColorScheme get() = prontos.getOrPut(this) { montar(this) }

/** O conteúdo com as cores de [esquema], sem mudar letras, formas nem movimento. */
@Composable
internal fun ComCores(esquema: ColorScheme, conteudo: @Composable () -> Unit) = MaterialTheme(colorScheme = esquema, content = conteudo)

/**
 * As cores do que se abre de dentro da nota, por decisão de projeto em 26/12/2026. Nos painéis a letra fica direto no fundo, e no
 * Claro ela é feita para o cartão, que nas cores da outra versão tem o tom deste fundo.
 */
internal val CorDaNota.esquemaDosPaineis: ColorScheme get() = if (tema != Tema.CLARO) esquema else dosPaineis.getOrPut(this) {
    copy(invertida = !invertida).esquema.run {
        val cartao = lerp(surfaceContainer, surfaceContainerHigh, .5f)
        copy(background = surfaceContainer, onBackground = onSurface, surface = surfaceContainer, surfaceContainerLow = cartao, surfaceContainer = cartao)
    }
}

private val dosPaineis = ConcurrentHashMap<CorDaNota, ColorScheme>()

/** Uma tela aberta de dentro de uma nota, nas cores dela. Sem cor própria, fica como está. */
@Composable
internal fun ComPaineisDaNota(cor: CorDaNota?, conteudo: @Composable () -> Unit) {
    FundoSobAsBarras(cor)
    ComCores(emTransicao(cor?.esquemaDosPaineis ?: MaterialTheme.colorScheme), conteudo)
}

/** Os ícones das barras do sistema ficam claros ou escuros conforme o fundo da nota, ou conforme o tema do app se ela não tiver cor. */
@Composable
internal fun FundoSobAsBarras(cor: CorDaNota?) {
    val fundo = cor?.esquema?.background?.takeIf { LocalNaFrente.current }
    DisposableEffect(fundo) {
        if (fundo != null) Aparencia.fundoDaNota = fundo
        // Outra tela pode já ter posto o dela.
        onDispose { if (fundo != null && Aparencia.fundoDaNota == fundo) Aparencia.fundoDaNota = null }
    }
}

private fun montar(cor: CorDaNota): ColorScheme {
    val tom = cor.tom
    val h = tom.matiz
    val vermelho = tom == Tom.VERMELHO // tons escolhidos à mão
    if (cor.tema != Tema.CLARO) {
        val amoled = cor.tema == Tema.AMOLED
        val l = tom.claridadeNoEscuro
        val c = tom.cromaNoEscuro
        val forte = if (vermelho) Color(0xFF77172E) else oklch(l, c, h)
        val fraco = if (amoled) Color.Black else if (vermelho) Color(0xFF300F18) else oklch(.215, .045, h)
        val letra = if (vermelho) Color(0xFFFFECEE) else oklch(.96, .018, h)
        return TonsDaNota(
            escuro = true,
            fundo = if (cor.invertida) forte else fraco, cartao = if (cor.invertida) fraco else forte,
            sobreFundo = letra, sobreCartao = letra,
            realce = if (cor.invertida) oklch(if (amoled) .29 else .34, .06, h) else oklch(l + .09, c * .85, h),
            // Na normal, mais escura que o cartão e que a janela, para a letra clara continuar fácil de ler.
            caixa = if (cor.invertida) oklch(l + .08, c * .85, h) else oklch(l - .09, c * .8, h),
            escolhido = if (cor.invertida) oklch(l + .1, c * .85, h) else oklch(l + .11, c * .85, h),
            botao = if (vermelho) Color(0xFFFFB2BE) else oklch(.86, .09, h), sobreBotao = if (vermelho) Color(0xFF4A0A1A) else oklch(.27, .07, h),
            contorno = oklch(.7, .08, h), marca = oklch(.85, .1, h - 35),
        ).esquema()
    }
    val l = tom.claridade
    val c = tom.croma
    val forte = if (vermelho) Color(0xFFC92A3A) else oklch(l, c, h)
    val fraco = if (vermelho) Color(0xFFFFE6E3) else oklch(.94, .035, h)
    val escura = if (vermelho) Color(0xFF410005) else oklch(.25, .08, h)
    // Laranja, Amarelo e Lima são claros demais para letra branca.
    val pedeBranco = contraste(Color.White, forte) >= 4.5
    val sobreForte = if (pedeBranco) Color.White else escura
    return if (cor.invertida) TonsDaNota(
        escuro = false, fundo = forte, cartao = fraco, sobreFundo = sobreForte, sobreCartao = escura,
        realce = oklch(.875, .065, h), caixa = oklch(.81, .08, h), escolhido = oklch(.83, .08, h),
        botao = forte, sobreBotao = sobreForte, contorno = oklch(.45, .17, h), marca = oklch(.45, .13, h - 35),
    ).esquema() else TonsDaNota(
        escuro = pedeBranco, fundo = fraco, cartao = forte, sobreFundo = escura, sobreCartao = sobreForte,
        realce = oklch(if (pedeBranco) l - .08 else l - .07, c, h), caixa = if (pedeBranco) oklch(l - .15, c, h) else oklch(l + .07, c * .8, h),
        escolhido = if (pedeBranco) oklch(l - .14, c, h) else oklch(l + .06, c * .7, h),
        botao = if (pedeBranco) oklch(.92, .045, h) else escura, sobreBotao = if (pedeBranco) escura else fraco,
        contorno = if (pedeBranco) oklch(.85, .08, h) else escura, marca = if (pedeBranco) oklch(.92, .06, h - 35) else oklch(.35, .12, h - 35),
    ).esquema()
}

/** [escuro] diz se a letra sobre o cartão é clara. */
private class TonsDaNota(
    val escuro: Boolean, val fundo: Color, val cartao: Color, val sobreFundo: Color, val sobreCartao: Color,
    val realce: Color, val caixa: Color, val escolhido: Color, val botao: Color, val sobreBotao: Color, val contorno: Color, val marca: Color,
) {
    /** Aproxima a cor da letra do cartão só até dar para ler. */
    private fun legivel(cor: Color) = (0..20).map { lerp(cor, sobreCartao, it / 20f) }
        .firstOrNull { contraste(it, cartao) >= 4.5 && contraste(it, realce) >= 4.5 && contraste(it, caixa) >= 4.5 && (sobreFundo != sobreCartao || contraste(it, fundo) >= 4.5) } ?: sobreCartao

    fun esquema(): ColorScheme {
        val base = if (escuro) darkColorScheme() else lightColorScheme()
        val suave = legivel(lerp(sobreCartao, cartao, .2f))
        return base.copy(
            primary = botao, onPrimary = sobreBotao, primaryContainer = realce, onPrimaryContainer = sobreCartao, inversePrimary = botao,
            secondary = suave, onSecondary = cartao, secondaryContainer = escolhido, onSecondaryContainer = sobreCartao,
            tertiary = legivel(marca), onTertiary = cartao, tertiaryContainer = realce, onTertiaryContainer = sobreCartao,
            background = fundo, onBackground = sobreFundo, surface = fundo, onSurface = sobreCartao, surfaceTint = botao,
            surfaceVariant = realce, onSurfaceVariant = suave, outline = contorno, outlineVariant = lerp(cartao, sobreCartao, .42f),
            surfaceBright = realce, surfaceDim = caixa, surfaceContainerLowest = cartao, surfaceContainerLow = cartao, surfaceContainer = cartao,
            surfaceContainerHigh = realce, surfaceContainerHighest = realce, error = legivel(base.error),
        )
    }
}

private fun contraste(a: Color, b: Color) = ColorUtils.calculateContrast(a.toArgb(), b.toArgb())

/** A cor mais viva deste matiz e desta claridade que a tela mostra, até [croma]. */
private fun oklch(claridade: Double, croma: Double, matiz: Double): Color {
    val rad = matiz * PI / 180
    fun linear(c: Double): List<Double> {
        val a = c * cos(rad)
        val b = c * sin(rad)
        val l = (claridade + .3963377774 * a + .2158037573 * b).pow(3)
        val m = (claridade - .1055613458 * a - .0638541728 * b).pow(3)
        val s = (claridade - .0894841775 * a - 1.291485548 * b).pow(3)
        return listOf(
            4.0767416621 * l - 3.3077115913 * m + .2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s,
            -.0041960863 * l - .7034186147 * m + 1.707614701 * s,
        )
    }
    var c = croma
    while (c > 0 && linear(c).any { it < -.0005 || it > 1.0005 }) c -= .002
    val (r, g, b) = linear(c.coerceAtLeast(0.0)).map {
        val x = it.coerceIn(0.0, 1.0)
        (if (x <= .0031308) 12.92 * x else 1.055 * x.pow(1 / 2.4) - .055).toFloat()
    }
    // Arredonda como o resto do app, que compara cores de 8 bits.
    return Color(Color(r, g, b).toArgb())
}

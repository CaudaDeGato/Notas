package com.experimentoslcs.wikilocal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.Ajustes
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.NomeDoApp
import com.experimentoslcs.wikilocal.R
import com.experimentoslcs.wikilocal.editorreader.mola
import com.experimentoslcs.wikilocal.editorreader.molaFirme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// A abertura do app: o ícone se desenha ao lado de "Carregando", que dá lugar ao nome da aba. Ideia de 26/12/2026.

/** Uma leitura mais curta do que isto, ao voltar para o app, não troca o título. */
private const val ESPERA_AO_VOLTAR = 600L

/** Uma volta do desenho. */
private const val DURACAO_DO_DESENHO = 900

@Stable
class Abertura internal constructor(jaAbriu: Boolean) {
    /** O título é "Carregando", ou está virando o nome da aba. */
    var ativa by mutableStateOf(!jaAbriu)
        internal set
    internal val desenho = Animatable(0f)
    /** A palavra que rola para cima, com o nome da aba atrás. */
    internal val troca = Animatable(0f)
    /** O ícone que sai pela esquerda, com o nome da aba no lugar dele. */
    internal val saida = Animatable(0f)
}

/** Ao abrir o app, sempre um desenho inteiro. Depois disso, só quando a leitura demora. */
@Composable
fun rememberAbertura(lendo: Boolean): Abertura {
    var jaAbriu by rememberSaveable { mutableStateOf(false) }
    val agora by rememberUpdatedState(lendo)
    val abertura = remember { Abertura(jaAbriu) }
    LaunchedEffect(abertura) {
        while (true) {
            if (jaAbriu) {
                snapshotFlow { agora }.first { it }
                if (withTimeoutOrNull(ESPERA_AO_VOLTAR) { snapshotFlow { agora }.first { !it } } != null) continue
            }
            abertura.run {
                troca.snapTo(0f)
                saida.snapTo(0f)
                desenho.snapTo(0f)
                ativa = true
                while (true) {
                    desenho.animateTo(1f, tween(DURACAO_DO_DESENHO, easing = LinearEasing))
                    if (!agora) break
                    delay(200)
                    if (!agora) break
                    desenho.animateTo(0f, tween(250))
                }
                val subindo = launch { troca.animateTo(1f, molaFirme()) }
                delay(220)
                saida.animateTo(1f, mola())
                subindo.join()
                ativa = false
            }
            jaAbriu = true
        }
    }
    return abertura
}

/** O lugar do título durante a abertura. Tem a altura de uma linha, como o título, e não empurra a lista. */
@Composable
fun TituloAbrindo(abertura: Abertura, nome: @Composable () -> Unit) {
    val lado = with(LocalDensity.current) { LocalTextStyle.current.fontSize.toDp() * 1.15f }
    Layout(modifier = Modifier.clearAndSetSemantics { contentDescription = "Lendo os arquivos" }, content = {
        IconeSeDesenhando({ abertura.desenho.value }, Modifier.size(lado))
        Box(Modifier.clipToBounds()) {
            Text("Carregando", Modifier.graphicsLayer { translationY = -size.height * abertura.troca.value; alpha = 1 - abertura.troca.value.coerceIn(0f, 1f) }, maxLines = 1, overflow = TextOverflow.Clip)
            Box(Modifier.graphicsLayer { translationY = size.height * (1 - abertura.troca.value); alpha = abertura.troca.value.coerceIn(0f, 1f) }) { nome() }
        }
    }) { (icone, texto), limites ->
        val desenho = icone.measure(limites.copy(minWidth = 0, minHeight = 0))
        val palavras = texto.measure(limites.copy(minWidth = 0, minHeight = 0))
        val altura = maxOf(palavras.height, desenho.height)
        layout(limites.maxWidth, altura) {
            val parte = abertura.saida.value
            // Até passar da margem da barra e sumir da tela.
            desenho.place((-parte * (desenho.width + 24.dp.toPx())).roundToInt(), (altura - desenho.height) / 2)
            palavras.place(((desenho.width + 12.dp.toPx()) * (1 - parte)).roundToInt(), (altura - palavras.height) / 2)
        }
    }
}

/** O ícone do app na cor de destaque: primeiro o contorno, depois as linhas, e por fim ele se enche. Uma foto surge por dentro do contorno. */
@Composable
private fun IconeSeDesenhando(parte: () -> Float, modifier: Modifier) {
    val destaque = Color(Aparencia.destaque.argb)
    val foto = Ajustes.nomeDoApp == NomeDoApp.ANOTADO_AMORE
    Box(modifier.clip(MaterialTheme.shapes.medium).background(destaque)) {
        Canvas(Modifier.fillMaxSize()) { desenharMarca(parte(), destaque, comLinhas = !foto) }
        if (foto) Image(
            painterResource(R.drawable.icone_anotado_amore), null,
            Modifier.fillMaxSize().graphicsLayer { alpha = trecho(parte(), 0.45f, 1f); scaleX = 1.5f; scaleY = 1.5f }, contentScale = ContentScale.Crop,
        )
    }
}

private fun trecho(parte: Float, de: Float, ate: Float) = ((parte - de) / (ate - de)).coerceIn(0f, 1f)

/** O desenho de ic_marca. Do ícone de 108 partes, só as 72 do meio aparecem. */
private fun DrawScope.desenharMarca(parte: Float, fundo: Color, comLinhas: Boolean) {
    val um = size.width / 72
    val cartao = RoundRect(Rect(14 * um, 16 * um, 58 * um, 56 * um), CornerRadius(6 * um))
    val contorno = Path().apply { addRoundRect(cartao) }
    val cheio = if (comLinhas) trecho(parte, 0.8f, 1f) else 0f
    if (cheio > 0f) drawPath(contorno, Color.White, alpha = cheio)
    val regua = PathMeasure().apply { setPath(contorno, true) }
    val visto = Path().also { regua.getSegment(0f, regua.length * trecho(parte, 0f, 0.45f), it) }
    if (parte > 0f) drawPath(visto, Color.White, style = Stroke(4 * um, cap = StrokeCap.Round))
    if (!comLinhas) return
    val cor = androidx.compose.ui.graphics.lerp(Color.White, fundo, cheio)
    listOf(28 to 28, 37 to 20, 46 to 12).forEachIndexed { i, (y, largura) ->
        val feito = trecho(parte, 0.45f + i * 0.12f, 0.57f + i * 0.12f)
        if (feito > 0f) drawLine(cor, Offset(22 * um, y * um), Offset((22 + largura * feito) * um, y * um), 4 * um)
    }
}

package com.experimentoslcs.wikilocal.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.experimentoslcs.wikilocal.Ajustes
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.NomeDoApp
import com.experimentoslcs.wikilocal.R
import com.experimentoslcs.wikilocal.editorreader.EscolhaEmLinhas
import com.experimentoslcs.wikilocal.editorreader.Separador
import com.experimentoslcs.wikilocal.editorreader.mola
import com.experimentoslcs.wikilocal.editorreader.molaFirme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val NORMAIS = NomeDoApp.entries.take(8).chunked(2)
private val ESTRANHOS = listOf(listOf(NomeDoApp.ACERVY, NomeDoApp.ANOTEI_E_ESQUECI), listOf(NomeDoApp.WIKIPOBRE), listOf(NomeDoApp.ANOTADO_AMORE))

/** O nome do app na tela inicial, só entre os prontos. A troca acontece quando o app sai da tela: veja IconeDoApp. */
@Composable
fun CartaoDoNome() = Cartao {
    val contexto = LocalContext.current
    val atual = Ajustes.nomeDoApp
    val escolher = { novo: NomeDoApp -> Ajustes.mudarNome(contexto, novo) }
    fun opcoes(linhas: List<List<NomeDoApp>>) = linhas.map { linha -> linha.map { it to it.nome } }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Crossfade(atual == NomeDoApp.ANOTADO_AMORE, animationSpec = molaFirme(), label = "ícone do app") { IconeAtual(foto = it) }
        Column {
            Text(atual.nome, style = MaterialTheme.typography.titleMedium)
            Texto("Assim aparece na tela inicial")
        }
    }
    EscolhaEmLinhas(opcoes(NORMAIS), atual, Modifier.padding(top = 8.dp), escolher)
    Separador(Modifier.padding(vertical = 8.dp))
    EscolhaEmLinhas(opcoes(ESTRANHOS), atual, aoEscolher = escolher)
}

@Composable
private fun IconeAtual(foto: Boolean) = Box(Modifier.size(52.dp).clip(MaterialTheme.shapes.large).background(Color(Aparencia.destaque.argb))) {
    // O desenho de um ícone adaptável tem 108 partes, e só as 72 do meio aparecem.
    val miolo = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
    if (foto) Image(painterResource(R.drawable.icone_anotado_amore), null, miolo, contentScale = ContentScale.Crop)
    else Icon(painterResource(R.drawable.ic_marca), null, miolo, tint = Color.White)
}

private const val PROPORCAO = 216f / 200
private val ACIMA_DO_GIF = 12.dp

/**
 * O GIF de "Anotado amore", logo abaixo do cartão dos nomes. Quando o nome é escolhido, ele se abre e a [lista] sobe junto, o
 * bastante para ele aparecer inteiro. [chave] é a dele na lista.
 */
@Composable
fun GifDoNome(lista: LazyListState, chave: Any) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val inteiro = maxWidth / PROPORCAO + ACIMA_DO_GIF
    val emPixels = with(LocalDensity.current) { inteiro.toPx() }
    val escolhido = Ajustes.nomeDoApp == NomeDoApp.ANOTADO_AMORE
    val parte = remember { Animatable(if (escolhido) 1f else 0f) }
    LaunchedEffect(escolhido) {
        if (parte.targetValue == (if (escolhido) 1f else 0f)) return@LaunchedEffect
        if (!escolhido) {
            parte.animateTo(0f, molaFirme())
            return@LaunchedEffect
        }
        val visto = lista.layoutInfo
        val lugar = visto.visibleItemsInfo.firstOrNull { it.key == chave }?.offset ?: 0
        // Em uma tela baixa demais, vale mais ver o começo dele do que o fim.
        val falta = (lugar + emPixels - (visto.viewportEndOffset - visto.afterContentPadding)).coerceIn(0f, lugar.coerceAtLeast(0).toFloat())
        var feito = 0f
        parte.animateTo(1f, mola()) { feito += lista.dispatchRawDelta(falta * value - feito) }
    }
    if (escolhido || parte.value > 0f) Box(Modifier.fillMaxWidth().height(inteiro * parte.value.coerceAtLeast(0f)).clipToBounds()) {
        Gif(Modifier.padding(top = ACIMA_DO_GIF).requiredHeight(inteiro - ACIMA_DO_GIF).fillMaxWidth().graphicsLayer { alpha = parte.value.coerceIn(0f, 1f) }.clip(MaterialTheme.shapes.extraLarge))
    }
}

@Composable
private fun Gif(modifier: Modifier) {
    val recursos = LocalResources.current
    val desenho by produceState<Drawable?>(null) {
        value = withContext(Dispatchers.IO) { ImageDecoder.decodeDrawable(ImageDecoder.createSource(recursos, R.raw.anotado_amore)) }
    }
    AndroidView(
        { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, modifier.semantics { contentDescription = "Anotado amore" },
        onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop() },
    ) { vista ->
        if (vista.drawable !== desenho) {
            vista.setImageDrawable(desenho)
            (desenho as? AnimatedImageDrawable)?.start()
        }
    }
}

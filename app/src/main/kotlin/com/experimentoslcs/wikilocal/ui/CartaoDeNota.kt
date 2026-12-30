package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.Origem
import com.experimentoslcs.wikilocal.editorreader.fotoDaOrigem
import com.experimentoslcs.wikilocal.editorreader.molaFirme
import com.experimentoslcs.wikilocal.editorreader.origem
import com.experimentoslcs.wikilocal.editorreader.rememberOrigem
import com.experimentoslcs.wikilocal.editorreader.tituloDaOrigem
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.CorDaNota
import com.experimentoslcs.wikilocal.EstadoWiki
import com.experimentoslcs.wikilocal.Miniaturas
import com.experimentoslcs.wikilocal.R
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.Separador
import com.experimentoslcs.wikilocal.editorreader.destaqueEmTexto
import com.experimentoslcs.wikilocal.indexgraph.Achado
import com.experimentoslcs.wikilocal.indexgraph.ComecoDaNota
import com.experimentoslcs.wikilocal.indexgraph.Documento
import com.experimentoslcs.wikilocal.indexgraph.Modelos
import com.experimentoslcs.wikilocal.indexgraph.TipoDeArquivo

private val ALTURA_DA_CAPA = 104.dp
private val ALTURA_DO_TEXTO = 105.dp

/** Contorno, na cor forte, do cartão de uma nota com a cor invertida. */
internal val CONTORNO_DA_INVERTIDA = 3.dp

/**
 * Uma nota em Cartões ([mesmaAltura]) ou no Mural. A foto, o vídeo ou a primeira página do PDF vira a capa; sem eles, o
 * cartão mostra o começo do texto. Em uma busca, mostra o trecho achado.
 */
@Composable
fun CartaoDeNota(achado: Achado, mesmaAltura: Boolean, estado: EstadoWiki, modelo: WikiViewModel, detalhe: String, modifier: Modifier = Modifier) =
    ComCorDaNota(achado.documento, estado) { propria -> Cartao(achado, propria, mesmaAltura, estado, modelo, detalhe, modifier) }

/** A cor própria da nota, se tiver. A marcada fica nas cores do app, como todas as outras marcadas. */
@Composable
internal fun ComCorDaNota(documento: Documento, estado: EstadoWiki, conteudo: @Composable (CorDaNota?) -> Unit) {
    val propria = documento.id?.let { estado.cores[it.texto] }?.takeIf { documento.caminho !in estado.selecao }
    ComCores(propria?.esquema ?: MaterialTheme.colorScheme) { conteudo(propria) }
}

@Composable
private fun Cartao(achado: Achado, propria: CorDaNota?, mesmaAltura: Boolean, estado: EstadoWiki, modelo: WikiViewModel, detalhe: String, modifier: Modifier) {
    val documento = achado.documento
    val vibrar = LocalHapticFeedback.current
    val cores = MaterialTheme.colorScheme
    val marcar = { modelo.marcar(documento.caminho) }
    val marcada = documento.caminho in estado.selecao
    val fixada = documento.id?.texto in estado.fixadas
    val contorno = propria?.pedeBorda(Aparencia.tema) == true
    val achouTrecho = achado.trecho.isNotEmpty()
    // Com altura fixa, a capa não deixaria lugar para o trecho achado.
    val capa = documento.arquivos.firstOrNull(Miniaturas::existePara)?.takeIf { !mesmaAltura || !achouTrecho }
    // O texto cresce com o tamanho de letra do aparelho, e a capa não.
    val altura = ALTURA_DA_CAPA + ALTURA_DO_TEXTO * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val origem = rememberOrigem(documento.nota?.texto)
    val forma = MaterialTheme.shapes.largeIncreased
    val cor by animateColorAsState(when { marcada -> cores.secondaryContainer; propria != null -> cores.surfaceContainer; else -> cores.surfaceContainerHigh }, molaFirme(), label = "cor do cartão")
    val corDaLetra by animateColorAsState(if (marcada) cores.onSecondaryContainer else cores.onSurface, molaFirme(), label = "cor da letra")
    Surface(
        modifier.fillMaxWidth().then(if (mesmaAltura) Modifier.height(altura) else Modifier).origem(origem, forma, cor),
        shape = forma, color = cor, contentColor = corDaLetra,
        border = if (contorno) BorderStroke(CONTORNO_DA_INVERTIDA, cores.background) else null,
    ) {
        Box(Modifier.semantics { selected = marcada }.combinedClickable(
            onLongClickLabel = "Selecionar",
            onLongClick = { vibrar.performHapticFeedback(HapticFeedbackType.LongPress); marcar() },
            onClick = { if (estado.selecao.isEmpty()) { origem?.tocar(); modelo.abrir(documento) } else marcar() },
        )) {
            Column {
                if (capa != null) Capa(documento, capa, mesmaAltura, modelo, origem)
                Column(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp).padding(if (contorno) 2.dp else 0.dp).then(if (mesmaAltura) Modifier.weight(1f) else Modifier),
                    Arrangement.spacedBy(4.dp),
                ) {
                    Row {
                        Text(documento.titulo, Modifier.weight(1f).tituloDaOrigem(origem, MaterialTheme.typography.titleMedium), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (fixada && capa == null) Icon(painterResource(R.drawable.ic_push_pin), "Fixada", Modifier.padding(start = 8.dp).size(20.dp), cores.destaqueEmTexto)
                    }
                    val texto = when {
                        achouTrecho -> destacar(achado)
                        capa != null -> null
                        else -> remember(documento) { AnnotatedString(ComecoDaNota.ler(documento.titulo, documento.texto.ifBlank { documento.textoExtraido })) }
                    }
                    if (!texto.isNullOrEmpty()) Separador(Modifier.padding(vertical = 4.dp))
                    if (achouTrecho) OndeAchou(achado)
                    Box(if (mesmaAltura) Modifier.weight(1f) else Modifier) {
                        if (!texto.isNullOrEmpty()) Text(
                            texto, style = MaterialTheme.typography.bodyMedium, color = cores.onSurfaceVariant,
                            maxLines = if (mesmaAltura) 5 else 8, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val garantia = if (documento.tipo == Modelos.MANUAL.tipo) avisoDeGarantia(documento.campos["garantia_ate"])?.takeIf { it.second }?.first else null
                    if (garantia != null || detalhe.isNotEmpty()) Separador(Modifier.padding(vertical = 4.dp))
                    // Com altura fixa só cabe uma linha, e o aviso importa mais.
                    if (garantia != null) Text(garantia, style = MaterialTheme.typography.bodySmall, color = cores.error, maxLines = if (mesmaAltura) 1 else 3, overflow = TextOverflow.Ellipsis)
                    if (garantia == null || !mesmaAltura) {
                        Text(detalhe, style = MaterialTheme.typography.bodySmall, color = cores.onSurfaceVariant, maxLines = if (mesmaAltura) 1 else 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (fixada && capa != null) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).background(if (propria != null) cores.surfaceContainer else cores.surfaceContainerHigh, CircleShape), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_push_pin), "Fixada", Modifier.size(20.dp), cores.destaqueEmTexto)
            }
        }
    }
}

@Composable
private fun Capa(documento: Documento, nome: String, mesmaAltura: Boolean, modelo: WikiViewModel, origem: Origem?) {
    val caminho = if (documento.temPasta) documento.caminho / nome else documento.caminho
    val imagem by produceState(modelo.miniaturaPronta(caminho, documento.modificadoEmMs, capa = true), caminho, documento.modificadoEmMs) { value = modelo.miniatura(caminho, documento.modificadoEmMs, capa = true) }
    // As medidas guardadas com a foto evitam que o Mural mude de lugar quando a imagem chega.
    val medidas = documento.anexos.firstOrNull { it.arquivo == nome }?.medidas ?: imagem?.let { it.width to it.height }
    val proporcao = medidas?.let { (l, a) -> l.toFloat() / a.coerceAtLeast(1) } ?: 1.25f
    Box(
        Modifier.fillMaxWidth().then(if (mesmaAltura) Modifier.height(ALTURA_DA_CAPA) else Modifier.aspectRatio(proporcao.coerceIn(0.8f, 2f)))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest).fotoDaOrigem(origem, nome, imagem, RectangleShape, emCima = true),
    ) {
        // De um documento, o começo da página diz mais que o meio.
        val alinhamento = if (TipoDeArquivo.de(nome) == TipoDeArquivo.PDF) Alignment.TopCenter else Alignment.Center
        val surgiu by surgimento(imagem)
        imagem?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = surgiu }, alinhamento, ContentScale.Crop) }
    }
}

/** De 0 a 1 quando a imagem chega depois da tela; 1 desde o começo quando ela já estava na memória. */
@Composable
fun surgimento(imagem: ImageBitmap?): State<Float> {
    val parte = remember { Animatable(if (imagem == null) 0f else 1f) }
    LaunchedEffect(imagem != null) { if (imagem != null) parte.animateTo(1f, molaFirme()) }
    return parte.asState()
}

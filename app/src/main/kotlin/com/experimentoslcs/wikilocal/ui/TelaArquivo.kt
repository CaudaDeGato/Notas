package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.LocalVoo
import com.experimentoslcs.wikilocal.editorreader.Origem
import com.experimentoslcs.wikilocal.editorreader.cantosNo
import com.experimentoslcs.wikilocal.editorreader.desenharCortada
import com.experimentoslcs.wikilocal.editorreader.fotoDaOrigem
import com.experimentoslcs.wikilocal.editorreader.fundoDoVoo
import com.experimentoslcs.wikilocal.editorreader.molaFirme
import com.experimentoslcs.wikilocal.editorreader.origemDeFoto
import androidx.compose.animation.core.animate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.Job
import com.experimentoslcs.wikilocal.editorreader.BarraDoAlto
import com.experimentoslcs.wikilocal.editorreader.Carregando
import com.experimentoslcs.wikilocal.editorreader.semBordas
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.experimentoslcs.wikilocal.editorreader.BotaoIcone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.experimentoslcs.wikilocal.ArquivoAberto
import com.experimentoslcs.wikilocal.Miniaturas
import com.experimentoslcs.wikilocal.R
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.indexgraph.ConteudoDeTexto
import com.experimentoslcs.wikilocal.indexgraph.TipoDeArquivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Chave da foto que se expande até a tela cheia. */
fun chaveDoArquivo(caminho: CaminhoWiki): Any = "arquivo ${caminho.texto}"

@Composable
fun TelaArquivo(aberto: ArquivoAberto, modelo: WikiViewModel) {
    when (aberto.tipo) {
        TipoDeArquivo.IMAGEM -> MolduraDoArquivo(aberto, modelo) { VerImagem(aberto.caminho, modelo) }
        TipoDeArquivo.VIDEO, TipoDeArquivo.AUDIO -> Tocador(aberto, modelo)
        TipoDeArquivo.PDF -> TelaPdf(aberto, modelo)
        TipoDeArquivo.TABELA, TipoDeArquivo.TEXTO -> MolduraDoArquivo(aberto, modelo) { VerTexto(aberto, modelo) }
        TipoDeArquivo.OUTRO -> MolduraDoArquivo(aberto, modelo) { Aviso("O app não mostra este tipo de arquivo. Use o botão no alto para abrir com outro app.") }
    }
}

/** Barra comum a todos os arquivos, sempre com o botão de abrir com outro app. */
@Composable
fun MolduraDoArquivo(
    aberto: ArquivoAberto, modelo: WikiViewModel, legenda: String? = null, acoes: @Composable () -> Unit = {}, conteudo: @Composable () -> Unit,
) = Surface(
    Modifier.fillMaxSize().fundoDoVoo(MaterialTheme.colorScheme.surface), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    Column(Modifier.semBordas()) {
        BarraDoAlto(aberto.caminho.nome, "Voltar", modelo::fecharArquivo, legenda) {
            acoes()
            BotaoIcone({ escopo.launch { abrirFora(contexto, modelo, aberto.caminho) } }) {
                Icon(painterResource(R.drawable.ic_abrir_fora), "Abrir com outro app")
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { conteudo() }
    }
}

@Composable
fun Aviso(texto: String) = Box(Modifier.padding(24.dp)) { Texto(texto) }

/** Mostra a lista de aplicativos, em vez de ir direto ao padrão, para dar para escolher sempre. */
suspend fun abrirFora(contexto: Context, modelo: WikiViewModel, caminho: CaminhoWiki) {
    val endereco = modelo.enderecoDe(caminho) ?: return modelo.avisar("Arquivo não encontrado: ${caminho.nome}")
    val tipo = MimeTypeMap.getSingleton().getMimeTypeFromExtension(caminho.extensao)
        ?: if (TipoDeArquivo.de(caminho.nome).temTexto) "text/plain" else "*/*"
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(endereco, tipo).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        contexto.startActivity(Intent.createChooser(intent, caminho.nome))
    } catch (_: ActivityNotFoundException) {
        modelo.avisar("Nenhum aplicativo instalado abre ${caminho.nome}.")
    }
}

/** Com [origem], a foto acompanha o cartão até a nota. Com [propria], ela é que se expande até a tela cheia. Não ocupa espaço quando o arquivo não tem imagem para mostrar. */
@Composable
fun Miniatura(caminho: CaminhoWiki, versao: Long, modelo: WikiViewModel, modifier: Modifier = Modifier, origem: Origem? = null, propria: Origem? = null) {
    if (!Miniaturas.existePara(caminho.nome)) return
    val imagem by produceState(modelo.miniaturaPronta(caminho, versao), caminho, versao) { value = modelo.miniatura(caminho, versao) }
    val surgiu by surgimento(imagem)
    val forma = MaterialTheme.shapes.medium
    Box(
        modifier.size(56.dp).fotoDaOrigem(origem, caminho.nome, imagem, forma, emCima = false).origemDeFoto(propria, imagem, forma)
            .clip(forma).background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        imagem?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = surgiu }, contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun VerImagem(caminho: CaminhoWiki, modelo: WikiViewModel) {
    val lida by produceState<Result<Drawable?>?>(null, caminho) { value = Result.success(modelo.desenhoDe(caminho)) }
    val voo = LocalVoo.current
    // A foto de onde a tela saiu aparece enquanto a inteira é lida.
    val provisoria = remember { voo?.origem?.imagem }
    if (lida == null && provisoria == null) return Carregando()
    val desenho = lida?.getOrNull()
    if (lida != null && desenho == null) return Aviso("Não foi possível mostrar esta imagem. Ela pode estar danificada ou usar um formato que o aparelho não lê.")
    val aqui = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val escopo = rememberCoroutineScope()
    var aproximacao by remember { mutableStateOf<Job?>(null) }
    var escala by remember { mutableFloatStateOf(1f) }
    var desvio by remember { mutableStateOf(Offset.Zero) }
    /** Mantém o ponto tocado no lugar e não deixa a imagem sair da tela. */
    fun mudar(area: IntSize, ponto: Offset, fator: Float, arrasto: Offset) {
        val nova = (escala * fator).coerceIn(1f, 12f)
        val doCentro = ponto - Offset(area.width / 2f, area.height / 2f)
        val livre = doCentro - (doCentro - desvio) * (nova / escala) + arrasto
        val limite = Offset(area.width * (nova - 1) / 2, area.height * (nova - 1) / 2)
        desvio = Offset(livre.x.coerceIn(-limite.x, limite.x), livre.y.coerceIn(-limite.y, limite.y))
        escala = nova
    }
    Box(
        Modifier.fillMaxSize().onPlaced { aqui[0] = it }
            .drawWithContent {
                val origem = voo?.origem
                val imagem = provisoria ?: origem?.imagem
                fun inteira(foto: ImageBitmap): Rect {
                    val cabe = minOf(size.width / foto.width, size.height / foto.height) * escala
                    return Rect(center + desvio - Offset(foto.width * cabe / 2, foto.height * cabe / 2), Size(foto.width * cabe, foto.height * cabe))
                }
                val de = aqui[0]?.let { origem?.retanguloEm(it) }
                when {
                    origem != null && de != null && imagem != null ->
                        desenharCortada(imagem, lerp(de, inteira(imagem), voo.parte), origem.cantosNo(this).map { (it * (1 - voo.parte)).coerceAtLeast(0f) })
                    desenho == null && imagem != null -> desenharCortada(imagem, inteira(imagem), List(4) { 0f })
                    else -> drawContent()
                }
            }
            .clipToBounds()
            .pointerInput(desenho) {
                detectTransformGestures { ponto, arrasto, zoom, _ ->
                    aproximacao?.cancel()
                    mudar(size, ponto, zoom, arrasto)
                }
            }
            .pointerInput(desenho) {
                detectTapGestures(onDoubleTap = { ponto ->
                    aproximacao?.cancel()
                    aproximacao = escopo.launch {
                        animate(escala, if (escala > 1.1f) 1f else 3f, animationSpec = molaFirme(0.001f)) { valor, _ -> mudar(size, ponto, valor / escala, Offset.Zero) }
                    }
                })
            }
            .semantics { contentDescription = "Imagem ${caminho.nome}" },
    ) {
        if (desenho != null) AndroidView(
            { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            Modifier.fillMaxSize().graphicsLayer { scaleX = escala; scaleY = escala; translationX = desvio.x; translationY = desvio.y },
            onRelease = { (it.drawable as? Animatable)?.stop() },
        ) {
            if (it.drawable !== desenho) {
                it.setImageDrawable(desenho)
                (desenho as? Animatable)?.start()
            }
        }
    }
}

private class Preparado(val linhas: List<String>, val tabela: List<List<String>>?, val cortado: Boolean)

@Composable
private fun VerTexto(aberto: ArquivoAberto, modelo: WikiViewModel) {
    val lido by produceState<Result<Preparado?>?>(null, aberto) {
        val texto = modelo.textoDe(aberto.caminho)
        value = Result.success(texto?.let {
            withContext(Dispatchers.Default) {
                if (aberto.tipo == TipoDeArquivo.TABELA) Preparado(emptyList(), ConteudoDeTexto.lerTabela(it.texto), it.cortado)
                else {
                    val conteudo = if (aberto.caminho.extensao == "json") ConteudoDeTexto.formatarJson(it.texto) else it.texto
                    // Uma linha gigante travaria a tela; em pedaços, só o que aparece é medido.
                    Preparado(conteudo.lines().flatMap { linha -> if (linha.length > 2000) linha.chunked(2000) else listOf(linha) }, null, it.cortado)
                }
            }
        })
    }
    val pronto = (lido ?: return Carregando()).getOrNull() ?: return Aviso("Não foi possível ler este arquivo.")
    Column {
        if (pronto.cortado) Text("O arquivo é grande. Aqui aparece só o começo dele.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
        when {
            pronto.tabela == null -> SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                    itemsIndexed(pronto.linhas) { _, linha -> Text(linha, Modifier.fillMaxWidth(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            pronto.tabela.isEmpty() -> Aviso("Esta tabela está vazia.")
            else -> Tabela(pronto.tabela)
        }
    }
}

@Composable
private fun Tabela(linhas: List<List<String>>) {
    val larguras = remember(linhas) {
        val amostra = linhas.take(200)
        List(amostra.maxOf { it.size }) { c -> (amostra.maxOf { it.getOrNull(c)?.length ?: 0 } * 9 + 24).coerceIn(64, 260).dp }
    }
    SelectionContainer {
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            val largura = larguras.fold(0.dp) { soma, l -> soma + l }
            LazyColumn(Modifier.width(largura)) {
                stickyHeader { Linha(linhas.first(), larguras, cabecalho = true) }
                itemsIndexed(linhas.drop(1)) { _, linha -> Linha(linha, larguras, cabecalho = false) }
            }
        }
    }
}

@Composable
private fun Linha(celulas: List<String>, larguras: List<Dp>, cabecalho: Boolean) =
    Column(if (cabecalho) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier) {
        Row {
            larguras.forEachIndexed { c, largura ->
                Text(
                    celulas.getOrElse(c) { "" }, Modifier.width(largura).padding(horizontal = 12.dp, vertical = 10.dp),
                    fontWeight = if (cabecalho) FontWeight.Bold else null, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        HorizontalDivider()
    }

package com.notas.offline.editorreader

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notas.offline.indexgraph.BotaoDaNota
import com.notas.offline.indexgraph.CartaoQueFecha
import com.notas.offline.indexgraph.CorEscrita
import com.notas.offline.indexgraph.LeitorLinks
import com.notas.offline.indexgraph.LinkInterno
import com.notas.offline.indexgraph.NomeArquivo
import com.notas.offline.indexgraph.QuebraDeCartao
import com.notas.offline.indexgraph.Tempos
import kotlinx.coroutines.launch
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.footnotes.FootnoteDefinition
import org.commonmark.ext.footnotes.FootnoteReference
import org.commonmark.ext.footnotes.FootnotesExtension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.CustomBlock
import org.commonmark.node.Document
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.LinkReferenceDefinition
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser
import org.commonmark.node.Image as Imagem
import org.commonmark.node.Text as TextoNo

/** O que a leitura precisa do restante do app. */
class AcoesLeitura(
    val existe: (LinkInterno) -> Boolean,
    val abrirLink: (LinkInterno) -> Unit,
    /** Linha da tarefa no corpo da nota; nulo quando a nota não pode ser alterada daqui. */
    val alternarTarefa: ((Int) -> Unit)?,
    /** Caminho relativo à nota. Endereços da internet nunca são pedidos. */
    val imagem: suspend (String) -> ImageBitmap?,
    /** Link ou imagem da pasta da nota, ou um tempo marcado por [Tempos]. */
    val abrirArquivo: (String) -> Unit = {},
    /** A mesma [imagem], se já estiver na memória, para aparecer sem espera. */
    val imagemPronta: (String) -> ImageBitmap? = { null },
    /** Copia o código de uma cor; nulo onde tocar no chip não faz nada. */
    val copiarCor: ((String) -> Unit)? = null,
    /** Chaves de [Origem] da nota de um link e do arquivo de um endereço, para a tela sair de quem foi tocado. */
    val origemDoLink: (LinkInterno) -> Any? = { null },
    val origemDoArquivo: (String) -> Any? = { null },
    /** Segunda linha do cartão de um link: o que é o destino. */
    val detalheDoLink: (LinkInterno) -> String? = { null },
    /** Linha da marca de [CartaoQueFecha]; nulo quando a nota não pode ser alterada daqui, e o cartão muda só na tela. */
    val alternarCartao: ((Int) -> Unit)? = null,
    /** Copia o texto de um botão da nota; nulo onde tocar nele não faz nada. */
    val copiar: ((String) -> Unit)? = null,
)

/** Título de uma nota aberta para leitura. */
data class TituloLido(val nivel: Int, val titulo: String, val bloco: Int)

/** Pedido para rolar a leitura. Cada toque cria um novo, então repetir a mesma seção funciona. */
class Salto(val bloco: Int)

/** Os títulos que a leitura mostra, em ordem. [nomeDaNota] é o mesmo passado para [Leitura]. */
fun sumario(corpo: String, nomeDaNota: String? = null): List<TituloLido> = DocumentoMarkdown.ler(corpo, nomeDaNota).let { d ->
    d.blocos.mapIndexedNotNull { i, no -> (no as? Heading)?.let { TituloLido(it.level, textoPuro(it, d.links).trim(), i) } }.filter { it.titulo.isNotEmpty() }
}

/** Os blocos de [inicio] até antes de [fim]. [quebra] é a linha do `&nc;` que o começa, ou -1. [linha] é a da marca que deixa o cartão fechar, ou nula se não houver. */
internal class CartaoLido(val inicio: Int, val fim: Int, val linha: Int?, val fechado: Boolean, val quebra: Int)

/** Documento já interpretado. Links internos viram marcadores, para o Markdown não mexer no conteúdo deles. */
class DocumentoMarkdown private constructor(internal val blocos: List<Node>, internal val links: List<LinkInterno>, internal val cartoes: List<CartaoLido>, /** Linhas do título de fora, no começo do texto. */ internal val linhasDoNome: Int) {
    /** Índices dos blocos que começam outro cartão. */
    internal val quebras: Set<Int> = cartoes.drop(1).map { it.inicio }.toSet()

    internal fun cartaoDe(bloco: Int) = cartoes.first { bloco < it.fim }

    internal fun indiceDaSecao(slug: String) =
        blocos.indexOfFirst { it is Heading && NomeArquivo.slug(textoPuro(it, links)) == slug }

    companion object {
        internal const val ABRE = '\uE000'
        internal const val FECHA = '\uE001'

        /** Um comentário de HTML termina o parágrafo ou a lista em que estiver, sem precisar de linhas vazias em volta. */
        internal const val QUEBRA = "<!--\uE002-->"

        /** Em volta do número da linha de um botão. */
        private const val ABRE_BOTAO = "<!--\uE003"
        private const val FECHA_BOTAO = "-->"

        private val parser: Parser = Parser.builder()
            .extensions(listOf(
                TablesExtension.create(), StrikethroughExtension.create(), TaskListItemsExtension.create(),
                AutolinkExtension.create(), FootnotesExtension.create(),
            ))
            .includeSourceSpans(IncludeSourceSpans.BLOCKS)
            .build()

        /** Um título `#` no começo do texto, igual a [nomeDaNota], fica de fora: a tela já mostra o nome da nota. */
        fun ler(corpo: String, nomeDaNota: String? = null): DocumentoMarkdown {
            val links = LeitorLinks.encontrar(corpo)
            val marcado = StringBuilder(corpo)
            links.indices.reversed().forEach { marcado.replace(links[it].posicao.first, links[it].posicao.last + 1, "$ABRE$it$FECHA") }
            val botoes = BotaoDaNota.encontrar(corpo)
            val linhas = marcado.toString().split('\n').mapIndexed { i, linha -> if (i in botoes) linha.takeWhile { it == ' ' } + "$ABRE_BOTAO$i$FECHA_BOTAO" else linha }
            val documento = parser.parse(CartaoQueFecha.tirar(QuebraDeCartao.trocar(linhas.joinToString("\n"), QUEBRA)))
            if (botoes.isNotEmpty()) juntarBotoes(documento, botoes)
            val nome = (documento.firstChild as? Heading)?.takeIf { nomeDaNota != null && repeteONome(it, nomeDaNota) }
            val linhasDoNome = nome?.sourceSpans?.last()?.let { it.lineIndex + 1 } ?: 0
            nome?.unlink()
            val blocos = mutableListOf<Node>()
            // Onde começa cada cartão: o bloco e a linha do texto.
            val comecos = mutableListOf(0 to -1)
            documento.filhos().filter { it !is LinkReferenceDefinition }.forEach { no ->
                if (ehQuebra(no)) comecos += blocos.size to no.sourceSpans.first().lineIndex else blocos += no
            }
            val marcas = CartaoQueFecha.encontrar(corpo)
            val cartoes = (comecos + (blocos.size to Int.MAX_VALUE)).zipWithNext { (bloco, linha), (blocoSeguinte, linhaSeguinte) ->
                val marca = marcas.firstOrNull { it.first in linha until linhaSeguinte }
                CartaoLido(bloco, blocoSeguinte, marca?.first, marca?.second == true, linha)
            }
            // No começo, no fim ou repetida, a marca deixaria um cartão vazio.
            return DocumentoMarkdown(blocos, links, cartoes.filter { it.fim > it.inicio }, linhasDoNome)
        }

        /** Botões em linhas seguidas viram um bloco só. */
        private fun juntarBotoes(pai: Node, botoes: Map<Int, BotaoDaNota>) {
            var grupo: GrupoDeBotoes? = null
            var ultima = -1
            pai.filhos().forEach { no ->
                val linha = (no as? HtmlBlock)?.literal?.trim()?.takeIf { it.startsWith(ABRE_BOTAO) }?.removePrefix(ABRE_BOTAO)?.removeSuffix(FECHA_BOTAO)?.toIntOrNull()
                val botao = botoes[linha]
                if (linha == null || botao == null) return@forEach juntarBotoes(no, botoes)
                val junto = grupo?.takeIf { linha == ultima + 1 } ?: GrupoDeBotoes().also { it.sourceSpans = no.sourceSpans; no.insertBefore(it) }
                junto.botoes += botao
                no.unlink()
                grupo = junto
                ultima = linha
            }
        }

        /** Só com texto simples: um link ou uma imagem no título não pode sumir da leitura. */
        private fun repeteONome(no: Heading, nome: String): Boolean {
            val partes = no.filhos()
            if (no.level != 1 || partes.any { it !is TextoNo || ABRE in it.literal }) return false
            return textoPuro(no, emptyList()).trim().equals(nome.trim(), ignoreCase = true)
        }
    }
}

/** Botões que ficam lado a lado e passam para a linha de baixo quando não cabem. */
internal class GrupoDeBotoes : CustomBlock() { val botoes = mutableListOf<BotaoDaNota>() }

/** O lugar da leitura, para ela continuar dele em outra versão da mesma nota, como o modo cozinha. Conta a partir do texto. */
class PosicaoDaLeitura { internal var bloco = -1; internal var desvio = 0 }

internal class Contexto(val links: List<LinkInterno>, val acoes: AcoesLeitura)
/** Mostrar com tachado o texto das caixas marcadas. Só muda a leitura; o arquivo fica como está. */
val LocalRiscarMarcados = staticCompositionLocalOf { false }

/** O texto é de um item marcado que deve aparecer riscado. */
private val LocalRiscado = compositionLocalOf { false }

internal val LocalContexto = compositionLocalOf<Contexto> { error("Sem leitura") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Leitura(
    corpo: String, acoes: AcoesLeitura, modifier: Modifier = Modifier, secao: String? = null,
    /** O [rodape] fica fora do cartão, na largura dele. */
    topo: (@Composable () -> Unit)? = null, rodape: (@Composable () -> Unit)? = null, saltar: Salto? = null,
    /** Depois de ir a um título: verdadeiro se a leitura ficou no alto. A rolagem feita pelo app não passa pela barra do alto. */
    aoSaltar: (noAlto: Boolean) -> Unit = {},
    nomeDaNota: String? = null,
    margem: Dp = MARGEM_DO_CARTAO,
    /** Espaço livre depois do cartão, para o fim da nota não ficar atrás das barras do sistema. */
    folga: Dp = 32.dp,
    posicao: PosicaoDaLeitura? = null,
) {
    val documento = remember(corpo, nomeDaNota) { DocumentoMarkdown.ler(corpo, nomeDaNota) }
    val antes = if (topo == null) 0 else 1
    val lista = rememberLazyListState(if (posicao == null || posicao.bloco < 0) 0 else posicao.bloco + antes, posicao?.desvio ?: 0)
    if (posicao != null) LaunchedEffect(lista, antes) {
        snapshotFlow { lista.firstVisibleItemIndex - antes to lista.firstVisibleItemScrollOffset }
            .collect { (bloco, desvio) -> posicao.bloco = bloco; posicao.desvio = desvio }
    }
    // Ao retomar uma leitura, o pedido antigo de ir a uma seção já foi atendido.
    val jaAtendido = remember { saltar }
    val retomada = remember { posicao != null && posicao.bloco >= 0 }
    fun antesDe(bloco: Int) = if (bloco in documento.quebras) ANTES_DA_QUEBRA else if (bloco == 0) 0.dp else ENTRE_BLOCOS
    val abertos = remember { CartoesNaTela() }
    // O alto do bloco, ou do cartão que começa nele, fica no alto da leitura, sem a ponta do anterior.
    val densidade = LocalDensity.current
    suspend fun irPara(bloco: Int, rolar: suspend (item: Int, desvio: Int) -> Unit) {
        abertos.mostrar(documento.cartaoDe(bloco)) { rolar(bloco + antes, with(densidade) { antesDe(bloco).roundToPx() }) }
        aoSaltar(!lista.canScrollBackward)
    }
    LaunchedEffect(secao) {
        if (retomada) return@LaunchedEffect
        val indice = secao?.let(documento::indiceDaSecao) ?: -1
        if (indice >= 0) irPara(indice, lista::scrollToItem)
    }
    LaunchedEffect(saltar) {
        if (saltar != null && saltar !== jaAtendido && saltar.bloco in documento.blocos.indices) irPara(saltar.bloco, lista::animateScrollToItem)
    }
    val fora = if (rodape == null) Int.MAX_VALUE else documento.blocos.size + antes
    val inicios = remember(documento, antes) { listOf(0) + documento.quebras.sorted().map { it + antes } }
    val bordas = remember { BordasDaSelecao() }
    // A alça fica abaixo da linha que ela marca, e o dedo não passa do fim da tela.
    with(densidade) { bordas.emCima = 24.dp.toPx(); bordas.embaixo = (folga + 40.dp).toPx() }
    CompositionLocalProvider(LocalContexto provides Contexto(documento.links, acoes), LocalBringIntoViewSpec provides bordas) {
        SelectionContainer(modifier.esperarODedoAndar(bordas)) {
            LazyColumn(
                Modifier.padding(horizontal = margem).cartoes(lista, inicios, fora),
                state = lista,
                contentPadding = PaddingValues(start = RECUO_DO_CARTAO, end = RECUO_DO_CARTAO, top = RECUO_DO_CARTAO, bottom = RECUO_DO_CARTAO + folga),
            ) {
                // O espaço entre os blocos é de cada um, para sumir com o que se recolhe.
                topo?.let {
                    item {
                        val primeiro = documento.cartoes.firstOrNull()
                        Recolhe(primeiro == null || !abertos.fechado(primeiro), abertos.semMovimento) {
                            Box(Modifier.padding(bottom = if (primeiro == null) 0.dp else ENTRE_BLOCOS).widthIn(max = 720.dp)) { it() }
                        }
                    }
                }
                itemsIndexed(documento.blocos) { i, bloco ->
                    Box(Modifier.widthIn(max = 720.dp)) { BlocoNoCartao(i, bloco, documento, abertos, Modifier.padding(top = antesDe(i)), comTopo = topo != null) }
                }
                rodape?.let {
                    // Com nome, ele continua o mesmo quando a nota ganha um bloco: o que estava aberto nele não se fecha.
                    item(key = "rodape") {
                        Box(Modifier.larguraDoCartao().padding(top = if (fora == 0) 0.dp else ENTRE_BLOCOS + ANTES_DO_RODAPE).widthIn(max = 720.dp + RECUO_DO_CARTAO * 2)) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { it() }
                        }
                    }
                }
            }
        }
    }
}

/** Distância entre o cartão da nota e a borda da tela, na leitura e na edição. */
val MARGEM_DO_CARTAO = 8.dp
internal val RECUO_DO_CARTAO = 16.dp

private val ENTRE_BLOCOS = 12.dp
internal val ENTRE_CARTOES = 8.dp

/** O recuo do fim de um cartão, a distância até o seguinte e o recuo do começo dele. */
private val ANTES_DA_QUEBRA = RECUO_DO_CARTAO * 2 + ENTRE_CARTOES
private val ANTES_DO_RODAPE = 16.dp

/** Ignora o recuo que o texto tem dentro do cartão. */
private fun Modifier.larguraDoCartao() = layout { medida, limites ->
    val recuo = RECUO_DO_CARTAO.roundToPx()
    val largura = limites.maxWidth + 2 * recuo
    val pronto = medida.measure(limites.copy(minWidth = largura, maxWidth = largura))
    layout(limites.maxWidth, pronto.height) { pronto.place(-recuo, 0) }
}

/**
 * Desenha os cartões atrás da lista. Cada um vai de um dos [inicios] até o item antes do seguinte, e o que vem a partir de
 * [fora] não tem cartão. O alto do cartão que está sendo lido fica parado, com o texto rolando por dentro; o fim acompanha o
 * último item dele e, enquanto não aparece, o cartão segue até a borda de baixo, sem cantos.
 */
@Composable
private fun Modifier.cartoes(lista: LazyListState, inicios: List<Int>, fora: Int): Modifier {
    val cor = MaterialTheme.colorScheme.surfaceContainer
    val fundo = MaterialTheme.colorScheme.background
    val canto = MaterialTheme.shapes.extraLarge
    val caminho = remember { Path() }
    val recorte = remember { Path() }
    val doVoo = remember { Path() }
    val voo = LocalVoo.current
    val camada = rememberGraphicsLayer()
    val aqui = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { aqui[0] = it }.drawWithContent {
        val visto = lista.layoutInfo
        val itens = visto.visibleItemsInfo
        if (itens.isEmpty()) return@drawWithContent
        val raio = canto.topStart.toPx(size, this)
        val recuo = RECUO_DO_CARTAO.toPx()
        fun yDe(i: Int) = itens[i].offset + visto.beforeContentPadding.toFloat()
        // Onde acaba o cartão de antes de um item que está fora dele.
        fun fimAntesDe(i: Int) = yDe(i) + recuo
        val cartoes = mutableListOf<Rect>()
        fun cartao(alto: Float?, fim: Float) {
            if (fim <= 0) return
            // Ao sair por cima, o cartão encolhe até sobrarem só os cantos e então sobe inteiro.
            val parado = minOf(0f, fim - 2 * raio)
            cartoes += Rect(0f, if (alto == null) parado else maxOf(alto, parado), size.width, fim)
        }
        var alto: Float? = null
        var aberto = false
        itens.forEachIndexed { i, item ->
            val comeca = item.index in inicios || item.index == fora
            if (comeca && item.index > 0) cartao(alto, fimAntesDe(i))
            if (comeca) alto = if (item.index == 0) yDe(i) - recuo else fimAntesDe(i) + ENTRE_CARTOES.toPx()
            aberto = item.index < fora
        }
        val ultimo = itens.last()
        if (aberto) {
            val acabou = ultimo.index + 1 == minOf(fora, visto.totalItemsCount) || ultimo.index + 1 in inicios
            cartao(alto, if (acabou) yDe(itens.lastIndex) + ultimo.size + recuo else size.height + raio)
        }
        caminho.rewind()
        cartoes.forEach { caminho.addRoundRect(RoundRect(it, CornerRadius(raio))) }
        recorte.rewind()
        recorte.addPath(caminho)
        itens.indexOfFirst { it.index == fora }.takeIf { it >= 0 }?.let { recorte.addRect(Rect(0f, maxOf(0f, yDe(it)), size.width, size.height)) }
        fun desenhar(d: DrawScope) = d.clipRect(0f, 0f, size.width, size.height) {
            drawPath(caminho, cor)
            clipPath(recorte) { this@drawWithContent.drawContent() }
        }
        val unico = cartoes.singleOrNull()?.takeIf { ultimo.index < fora }
        val voou = if (unico != null) cartaoEmVoo(voo, aqui[0], unico, raio, cor, doVoo, camada) { this@drawWithContent.drawContent() }
        // Com mais de um cartão, ou com algo fora dele, o da lista se abre até o fundo da nota, e os cartões surgem dentro.
        else cartaoEmVoo(voo, aqui[0], Rect(0f, 0f, size.width, size.height + raio), raio, fundo, doVoo, camada) { desenhar(this) }
        if (!voou) desenhar(this)
    }
}

/** Para uma nota que não é mostrada por [Leitura]: o cartão da lista se abre até o fundo dela, como em uma nota de vários cartões. */
@Composable
fun Modifier.saiDoCartaoDaLista(): Modifier {
    val fundo = MaterialTheme.colorScheme.background
    val canto = MaterialTheme.shapes.extraLarge
    val voo = LocalVoo.current
    val caminho = remember { Path() }
    val camada = rememberGraphicsLayer()
    val aqui = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { aqui[0] = it }.drawWithContent {
        val raio = canto.topStart.toPx(size, this)
        if (!cartaoEmVoo(voo, aqui[0], Rect(0f, 0f, size.width, size.height + raio), raio, fundo, caminho, camada) { this@drawWithContent.drawContent() }) drawContent()
    }
}

/** O mesmo resultado de [Leitura], sem rolagem própria, para mostrar trechos curtos dentro de outra lista. */
@Composable
internal fun TrechoLido(corpo: String, acoes: AcoesLeitura) {
    val documento = remember(corpo) { DocumentoMarkdown.ler(corpo) }
    CompositionLocalProvider(LocalContexto provides Contexto(documento.links, acoes)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val abertos = remember { CartoesNaTela() }
            if (documento.cartoes.none { it.linha != null } && documento.quebras.isEmpty()) documento.blocos.forEach { Bloco(it) }
            else documento.cartoes.forEach { cartao ->
                Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Column(Modifier.padding(16.dp)) {
                        for (i in cartao.inicio until cartao.fim) BlocoNoCartao(i, documento.blocos[i], documento, abertos, Modifier.padding(top = if (i == cartao.inicio) 0.dp else 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Blocos(pai: Node, espaco: Int = 8) = Column(verticalArrangement = Arrangement.spacedBy(espaco.dp)) {
    pai.filhos().filter { it !is TaskListItemMarker }.forEach { Bloco(it) }
}

@Composable
internal fun letraDe(no: Node): TextStyle {
    val t = MaterialTheme.typography
    return when ((no as? Heading)?.level) {
        null -> return t.bodyLarge
        1 -> t.headlineLargeEmphasized
        2 -> t.headlineSmallEmphasized
        3 -> t.titleLargeEmphasized
        4 -> t.titleMediumEmphasized
        else -> t.titleSmallEmphasized
    }.copy(fontWeight = FontWeight.Bold)
}

/** [aoMedir] recebe o tamanho do texto de um parágrafo. */
@Composable
internal fun Bloco(no: Node, aoMedir: (TextLayoutResult) -> Unit = {}) {
    val t = MaterialTheme.typography
    when (no) {
        is Heading -> Inline(no, letraDe(no), Modifier.padding(top = if (no.previous.let { it == null || ehQuebra(it) }) 0.dp else 8.dp))
        is Paragraph -> linkSozinho(no, LocalContexto.current.links)?.let { CartaoDeLink(it) } ?: run {
            Inline(no, letraDe(no), aoMedir = aoMedir)
            imagens(no).forEach { ImagemDaNota(it) }
        }
        is BulletList, is OrderedList -> ListaDeItens(no)
        is BlockQuote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.tertiary))
            Spacer(Modifier.width(16.dp))
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) { Blocos(no) }
        }
        is FencedCodeBlock -> Codigo(no.literal.trimEnd('\n'), no.info?.substringBefore(' ').orEmpty())
        is IndentedCodeBlock -> Codigo(no.literal.trimEnd('\n'), "")
        is GrupoDeBotoes -> Botoes(no)
        is HtmlBlock -> Codigo(no.literal.trimEnd('\n'), "html")
        is ThematicBreak -> HorizontalDivider(Modifier.padding(vertical = 8.dp))
        is TableBlock -> TabelaLida(no)
        is FootnoteDefinition -> Row {
            Text("${no.label}.  ", style = t.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            Blocos(no)
        }
        else -> Unit
    }
}

internal fun ehQuebra(no: Node) = no is HtmlBlock && no.literal.trim() == DocumentoMarkdown.QUEBRA

/** O link interno que ocupa um parágrafo inteiro, fora de listas e citações. */
internal fun linkSozinho(no: Paragraph, links: List<LinkInterno>): LinkInterno? {
    val texto = (no.firstChild as? TextoNo)?.takeIf { it.next == null && no.parent is Document }?.literal ?: return null
    return MARCADOR.matchEntire(texto.trim())?.let { links.getOrNull(it.groupValues[1].toInt()) }
}

@Composable
private fun CartaoDeLink(link: LinkInterno) {
    val acoes = LocalContexto.current.acoes
    val existe = acoes.existe(link)
    val origem = rememberOrigem(if (existe) acoes.origemDoLink(link) else null)
    val forma = MaterialTheme.shapes.large
    val cor = if (existe) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
    Card(
        { origem?.tocar(); acoes.abrirLink(link) }, Modifier.fillMaxWidth().origem(origem, forma, cor), shape = forma, colors = CardDefaults.cardColors(cor),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            val letra = MaterialTheme.typography.titleMedium
            Text(if (existe) link.rotulo else "⚠ ${link.rotulo}", Modifier.tituloDaOrigem(origem, letra), style = letra)
            val detalhe = if (existe) acoes.detalheDoLink(link) else "Link quebrado. Toque para consertar."
            if (detalhe != null) {
                Separador(Modifier.padding(vertical = 8.dp))
                Text(detalhe, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Botoes(grupo: GrupoDeBotoes) = DisableSelection {
    val acoes = LocalContexto.current.acoes
    val internet = LocalUriHandler.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        grupo.botoes.forEach { botao ->
            val link = botao.link
            val quebrado = link != null && !acoes.existe(link)
            val cores = MaterialTheme.colorScheme
            BotaoTonal(
                {
                    when (botao.tipo) {
                        BotaoDaNota.Tipo.COPIAR -> acoes.copiar?.invoke(botao.conteudo)
                        // Sem um aplicativo que abra o endereço, nada acontece, como nos links do texto.
                        BotaoDaNota.Tipo.LINK -> try { internet.openUri(botao.endereco) } catch (_: IllegalArgumentException) { }
                        BotaoDaNota.Tipo.NOTA -> link?.let(acoes.abrirLink)
                    }
                },
                cores = if (quebrado) ButtonDefaults.filledTonalButtonColors(cores.errorContainer, cores.onErrorContainer) else ButtonDefaults.filledTonalButtonColors(),
            ) {
                val (icone, acao) = when (botao.tipo) {
                    BotaoDaNota.Tipo.COPIAR -> R.drawable.ed_content_copy to "Copiar"
                    BotaoDaNota.Tipo.LINK -> R.drawable.ed_link to "Abrir na internet"
                    BotaoDaNota.Tipo.NOTA -> R.drawable.ed_description to "Abrir a nota"
                }
                Icon(painterResource(icone), acao, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(if (quebrado) "⚠ ${botao.rotulo}" else botao.rotulo, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ListaDeItens(lista: Node) {
    val alternar = LocalContexto.current.acoes.alternarTarefa
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lista.filhos().filterIsInstance<ListItem>().forEachIndexed { i, item ->
            val tarefa = item.firstChild as? TaskListItemMarker
            Row {
                if (tarefa != null) {
                    val linha = item.sourceSpans.firstOrNull()?.lineIndex
                    val rotulo = item.filhos().firstOrNull { it is Paragraph }?.let { textoPuro(it, LocalContexto.current.links) }.orEmpty()
                    Checkbox(
                        checked = tarefa.isChecked,
                        onCheckedChange = if (alternar != null && linha != null) { _ -> alternar(linha) } else null,
                        modifier = Modifier.size(32.dp).semantics { contentDescription = rotulo },
                    )
                    Spacer(Modifier.width(8.dp))
                } else {
                    val marca = if (lista is OrderedList) "${(lista.markerStartNumber ?: 1) + i}." else "•"
                    Text(marca, Modifier.widthIn(min = 24.dp).padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
                }
                Box(Modifier.padding(top = if (tarefa != null) 4.dp else 0.dp)) {
                    // Cada subitem segue a própria caixa, e não a do item em que está.
                    CompositionLocalProvider(LocalRiscado provides (tarefa?.isChecked == true && LocalRiscarMarcados.current)) { Blocos(item, espaco = 6) }
                }
            }
        }
    }
}

@Composable
private fun Codigo(texto: String, linguagem: String) {
    val area = LocalClipboard.current
    val escopo = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(linguagem, Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.labelMedium)
            BotaoIcone({ escopo.launch { area.setClipEntry(android.content.ClipData.newPlainText("código", texto).toClipEntry()) } }) {
                Icon(painterResource(R.drawable.ed_content_copy), "Copiar código", Modifier.size(18.dp))
            }
        }
        Text(
            texto,
            Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, softWrap = false,
        )
    }
}

@Composable
private fun TabelaLida(tabela: TableBlock) {
    val linhas = tabela.filhos().flatMap { it.filhos() }.filterIsInstance<TableRow>()
    val colunas = linhas.maxOf { it.filhos().size }
    val cor = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.horizontalScroll(rememberScrollState())) {
        Layout(
            modifier = Modifier.clip(MaterialTheme.shapes.medium).border(1.dp, cor, MaterialTheme.shapes.medium),
            content = {
                linhas.forEach { linha ->
                    val cabecalho = linha.parent is TableHead
                    val celulas = linha.filhos().filterIsInstance<TableCell>()
                    repeat(colunas) { c ->
                        val celula = celulas.getOrNull(c)
                        val fundo = if (cabecalho) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
                        Box(Modifier.background(fundo).border(0.5.dp, cor).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            val base = MaterialTheme.typography.bodyMedium
                            if (celula != null) Inline(celula, base.copy(
                                fontWeight = if (cabecalho) FontWeight.Bold else base.fontWeight,
                                textAlign = when (celula.alignment) {
                                    TableCell.Alignment.CENTER -> TextAlign.Center
                                    TableCell.Alignment.RIGHT -> TextAlign.End
                                    else -> TextAlign.Start
                                },
                            ), Modifier.fillMaxWidth())
                        }
                    }
                }
            },
        ) { medidas, _ ->
            val maximo = 240.dp.roundToPx()
            val minimo = 56.dp.roundToPx()
            val larguras = List(colunas) { c ->
                linhas.indices.maxOf { l -> medidas[l * colunas + c].maxIntrinsicWidth(Constraints.Infinity) }.coerceIn(minimo, maximo)
            }
            val alturas = linhas.indices.map { l -> (0 until colunas).maxOf { c -> medidas[l * colunas + c].minIntrinsicHeight(larguras[c]) } }
            val postas = medidas.mapIndexed { i, m -> m.measure(Constraints.fixed(larguras[i % colunas], alturas[i / colunas])) }
            layout(larguras.sum(), alturas.sum()) {
                var y = 0
                alturas.forEachIndexed { l, altura ->
                    var x = 0
                    larguras.forEachIndexed { c, largura -> postas[l * colunas + c].place(x, y); x += largura }
                    y += altura
                }
            }
        }
    }
}

@Composable
private fun ImagemDaNota(no: Imagem) {
    val destino = no.destination
    val descricao = textoPuro(no, emptyList())
    val acoes = LocalContexto.current.acoes
    val carregar = acoes.imagem
    val local = !destino.contains("://")
    val nome = remember(destino) { android.net.Uri.decode(destino.substringBefore('#')).substringAfterLast('/') }
    val voo = LocalVoo.current
    // Enquanto a foto não é lida, serve a que veio do cartão.
    val provisoria = remember(destino) { if (local) acoes.imagemPronta(destino) ?: voo?.imagemDe(nome) else null }
    val imagem by produceState(provisoria?.let { Result.success<ImageBitmap?>(it) }, destino) {
        if (local) (acoes.imagemPronta(destino) ?: carregar(destino))?.let { value = Result.success(it) }
        if (value == null) value = Result.success(null)
    }
    val origem = rememberOrigem(if (local) acoes.origemDoArquivo(destino) else null)
    val surgiu = remember(destino) { Animatable(if (provisoria == null) 0f else 1f) }
    LaunchedEffect(imagem != null) { if (imagem != null) surgiu.animateTo(1f, molaFirme()) }
    // Guarda um espaço enquanto carrega, para o texto pular menos quando a imagem chega.
    val pronta = imagem ?: return Spacer(Modifier.height(200.dp))
    val bitmap = pronta.getOrNull()
    if (bitmap != null) {
        // O limite de altura evita que uma foto em pé tome a tela inteira; tocar nela mostra o resto.
        val forma = MaterialTheme.shapes.large
        Image(
            bitmap, descricao,
            Modifier.heightIn(max = 480.dp).aspectRatio(bitmap.width.toFloat() / bitmap.height).fotoDaNota(nome, bitmap).origemDeFoto(origem, bitmap, forma)
                .graphicsLayer { alpha = surgiu.value }.clip(forma)
                .clickable(onClickLabel = "Ver em tela cheia") { origem?.tocar(); acoes.abrirArquivo(destino) },
            contentScale = ContentScale.Fit,
        )
    } else {
        val aviso = if (local) "Imagem não encontrada: $destino" else "Imagem da internet: $destino"
        Text(aviso, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Inline(no: Node, estilo: TextStyle, modifier: Modifier = Modifier, linhas: Int = Int.MAX_VALUE, aoMedir: (TextLayoutResult) -> Unit = {}) {
    val contexto = LocalContexto.current
    val cores = MaterialTheme.colorScheme
    val riscado = LocalRiscado.current
    val texto = remember(no, contexto, cores, riscado) {
        buildAnnotatedString {
            inline(no, contexto, EstilosInline(
                link = SpanStyle(
                    color = cores.destaqueEmTexto,
                    textDecoration = if (riscado) TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough)) else TextDecoration.Underline,
                ),
                interno = SpanStyle(color = cores.destaqueEmTexto, fontWeight = FontWeight.SemiBold),
                quebrado = SpanStyle(color = cores.error, fontWeight = FontWeight.SemiBold),
                codigo = SpanStyle(fontFamily = FontFamily.Monospace, background = cores.surfaceContainerHighest),
                nota = SpanStyle(color = cores.tertiary, baselineShift = BaselineShift.Superscript, fontSize = 12.sp),
            ))
        }
    }
    if (texto.isNotEmpty()) Text(texto, modifier, style = if (riscado) estilo.copy(textDecoration = TextDecoration.LineThrough) else estilo, inlineContent = chipsDeCor(texto, estilo), maxLines = linhas, overflow = TextOverflow.Ellipsis, onTextLayout = aoMedir)
}

private const val COR = "cor "

/** O desenho de cada cor escrita em [texto]. Um chip nunca é partido em duas linhas, e copiar o texto leva o código. */
@Composable
private fun chipsDeCor(texto: AnnotatedString, estilo: TextStyle): Map<String, InlineTextContent> {
    val codigos = remember(texto) { CorEscrita.encontrar(texto.text).map { it.value }.toSet() }
    if (codigos.isEmpty()) return emptyMap()
    val regua = rememberTextMeasurer()
    val letra = estilo.copy(fontSize = estilo.fontSize * 0.9f, fontWeight = FontWeight.SemiBold, lineHeight = TextUnit.Unspecified, textAlign = TextAlign.Start)
    val densidade = LocalDensity.current
    val letraEmDp = with(densidade) { estilo.fontSize.toDp() }
    val copiar = LocalContexto.current.acoes.copiarCor
    return codigos.associate { codigo ->
        val largura = with(densidade) { (regua.measure(codigo, letra, maxLines = 1).size.width.toDp() + 1.dp + letraEmDp * 2.05f).toSp() }
        COR + codigo to InlineTextContent(Placeholder(largura, estilo.fontSize * 1.4f, PlaceholderVerticalAlign.TextCenter)) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = letraEmDp * 0.1f).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(if (copiar == null) Modifier else Modifier.clickable(onClickLabel = "Copiar", role = Role.Button) { copiar(codigo) }.semantics { contentDescription = "Cor $codigo" })
                    .padding(start = letraEmDp * 0.2f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // O contorno separa do fundo uma cor igual a ele.
                Box(Modifier.size(letraEmDp).clip(CircleShape).background(Color(CorEscrita.argb(codigo))).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape))
                Text(codigo, Modifier.padding(start = letraEmDp * 0.3f).clearAndSetSemantics {}, style = letra, maxLines = 1, softWrap = false)
            }
        }
    }
}

private class EstilosInline(
    val link: SpanStyle, val interno: SpanStyle, val quebrado: SpanStyle, val codigo: SpanStyle, val nota: SpanStyle,
)

/** Dentro de um link, uma cor continua texto: o chip esconderia que dá para tocar. */
private fun AnnotatedString.Builder.inline(pai: Node, contexto: Contexto, estilos: EstilosInline, noLink: Boolean = false) {
    pai.filhos().forEach { no ->
        when (no) {
            is TextoNo -> comLinksInternos(no.literal, contexto, estilos, noLink)
            is SoftLineBreak, is HardLineBreak -> append('\n')
            is Code -> withStyle(estilos.codigo) { append(restaurar(no.literal, contexto.links)) }
            is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(no, contexto, estilos, noLink) }
            is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(no, contexto, estilos, noLink) }
            is Strikethrough -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { inline(no, contexto, estilos, noLink) }
            is Link -> {
                val destino = no.destination
                val estilo = TextLinkStyles(estilos.link)
                val externo = Regex("[A-Za-z][A-Za-z0-9+.-]*:.*").matches(destino) && !destino.startsWith(Tempos.ESQUEMA)
                withLink(
                    if (externo) LinkAnnotation.Url(destino, estilo)
                    else LinkAnnotation.Clickable("arquivo", estilo) { contexto.acoes.abrirArquivo(destino) },
                ) { inline(no, contexto, estilos, noLink = true) }
            }
            is FootnoteReference -> withStyle(estilos.nota) { append(no.label) }
            is HtmlInline -> if (no.literal.matches(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE))) append('\n') else append(no.literal)
            is Imagem -> Unit // aparece logo abaixo do parágrafo
            else -> inline(no, contexto, estilos, noLink)
        }
    }
}

private val MARCADOR = Regex("${DocumentoMarkdown.ABRE}(\\d+)${DocumentoMarkdown.FECHA}")

private fun AnnotatedString.Builder.comLinksInternos(texto: String, contexto: Contexto, estilos: EstilosInline, noLink: Boolean) {
    fun comum(trecho: String) = if (noLink) append(trecho) else comCores(trecho)
    var inicio = 0
    MARCADOR.findAll(texto).forEach { m ->
        comum(texto.substring(inicio, m.range.first))
        inicio = m.range.last + 1
        val link = contexto.links.getOrNull(m.groupValues[1].toInt()) ?: return@forEach
        val existe = contexto.acoes.existe(link)
        withLink(LinkAnnotation.Clickable("interno", TextLinkStyles(if (existe) estilos.interno else estilos.quebrado)) {
            contexto.acoes.abrirLink(link)
        }) { append(if (existe) link.rotulo else "⚠ ${link.rotulo}") }
    }
    comum(texto.substring(inicio))
}

private fun AnnotatedString.Builder.comCores(texto: String) {
    var inicio = 0
    CorEscrita.encontrar(texto).forEach { m ->
        append(texto.substring(inicio, m.range.first))
        appendInlineContent(COR + m.value, m.value)
        inicio = m.range.last + 1
    }
    append(texto.substring(inicio))
}

internal fun restaurar(texto: String, links: List<LinkInterno>) =
    MARCADOR.replace(texto) { links.getOrNull(it.groupValues[1].toInt())?.paraTexto().orEmpty() }

/** O texto com o nome de cada link interno no lugar do marcador. */
internal fun rotulos(texto: String, links: List<LinkInterno>) = MARCADOR.replace(texto) { links.getOrNull(it.groupValues[1].toInt())?.rotulo.orEmpty() }

internal fun textoPuro(no: Node, links: List<LinkInterno>): String = no.filhos().joinToString("") {
    when (it) {
        is TextoNo -> rotulos(it.literal, links)
        is Code -> it.literal
        is SoftLineBreak, is HardLineBreak -> " "
        else -> textoPuro(it, links)
    }
}

internal fun imagens(no: Node): List<Imagem> = no.filhos().flatMap { if (it is Imagem) listOf(it) else imagens(it) }

internal fun Node.filhos(): List<Node> = generateSequence(firstChild) { it.next }.toList()

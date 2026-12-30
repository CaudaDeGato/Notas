package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.experimentoslcs.wikilocal.indexgraph.LinkInterno
import kotlin.math.roundToInt
import org.commonmark.ext.footnotes.FootnoteReference
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.ThematicBreak
import org.commonmark.node.Image as Imagem
import org.commonmark.node.Text as TextoNo

// O cartão que fecha até o título ou a primeira linha, e o resumo de um cartão em poucas linhas.

/** O que está aberto ou fechado só na tela, sem mudar o texto: depois de ir a um título, ou em uma nota que não pode ser gravada. */
@Stable
internal class CartoesNaTela {
    private val mudados = mutableStateMapOf<Int, Boolean>()

    /** Ao ir a um título, o cartão dele já aparece inteiro: a rolagem precisa saber a altura. */
    var semMovimento by mutableStateOf(false)
        private set

    fun fechado(cartao: CartaoLido) = cartao.linha != null && (mudados[cartao.inicio] ?: cartao.fechado)

    /** A marca no texto só muda quando não diz o que a pessoa acabou de escolher. */
    fun alternar(cartao: CartaoLido, gravar: ((Int) -> Unit)?) {
        val novo = !fechado(cartao)
        mudados.remove(cartao.inicio)
        if (novo == cartao.fechado) return
        if (gravar != null) gravar(cartao.linha!!) else mudados[cartao.inicio] = novo
    }

    suspend fun mostrar(cartao: CartaoLido, rolar: suspend () -> Unit) {
        if (!fechado(cartao)) return rolar()
        semMovimento = true
        try {
            mudados[cartao.inicio] = false
            repeat(2) { withFrameNanos { } }
            rolar()
        } finally {
            semMovimento = false
        }
    }
}

@Composable
internal fun Recolhe(aberto: Boolean, semMovimento: Boolean, conteudo: @Composable () -> Unit) = AnimatedVisibility(
    aberto, enter = if (semMovimento) EnterTransition.None else expandVertically(molaFirme()) + fadeIn(molaFirme()),
    exit = shrinkVertically(molaFirme()) + fadeOut(molaFirme()),
) { conteudo() }

/** Um bloco com o que o cartão dele pede: a seta no primeiro, e os outros se recolhendo. */
@Composable
internal fun BlocoNoCartao(i: Int, no: Node, documento: DocumentoMarkdown, abertos: CartoesNaTela, modifier: Modifier, comTopo: Boolean = false) {
    val cartao = documento.cartaoDe(i)
    // Um título sozinho não tem o que fechar.
    val fecha = cartao.linha != null && (cartao.fim - cartao.inicio > 1 || no !is Heading || comTopo && i == 0)
    when {
        !fecha -> EmColuna(modifier) { Bloco(no) }
        i > cartao.inicio -> Recolhe(!abertos.fechado(cartao), abertos.semMovimento) { EmColuna(modifier) { Bloco(no) } }
        else -> {
            val gravar = LocalContexto.current.acoes.alternarCartao
            ComSeta(no, documento.links, abertos.fechado(cartao), sozinho = cartao.fim - cartao.inicio == 1 && !(comTopo && i == 0), modifier) { abertos.alternar(cartao, gravar) }
        }
    }
}

/** Uma foto no meio de um parágrafo aparece abaixo dele. */
@Composable
private fun EmColuna(modifier: Modifier, conteudo: @Composable () -> Unit) = Column(modifier, Arrangement.spacedBy(8.dp)) { conteudo() }

private val LUGAR_DA_SETA = 36.dp

/** Do meio da seta até o fim do texto do cartão. */
private val MEIO_DA_SETA = 14.dp

@Composable
private fun ComSeta(no: Node, links: List<LinkInterno>, fechado: Boolean, sozinho: Boolean, modifier: Modifier, alternar: () -> Unit) {
    val ehTexto = no is Heading || no is Paragraph && linkSozinho(no, links) == null && textoVisto(no, links).isNotBlank()
    // Um parágrafo sozinho só tem o que fechar se passar de uma linha, e isso depende da largura da tela.
    val depende = sozinho && ehTexto && imagens(no).isEmpty()
    var passa by remember(depende) { mutableStateOf(!depende) }
    // Foto, tabela, código e cartão de link usam a largura toda, abaixo da seta.
    val naLinha = fechado || ehTexto || no is BulletList || no is OrderedList || no is BlockQuote
    val letra = if (ehTexto) letraDe(no) else MaterialTheme.typography.bodyLarge
    val giro by animateFloatAsState(if (fechado) 90f else 0f, molaFirme(), label = "seta do cartão")
    val nome = remember(no) { resumir(listOf(no), links).firstOrNull()?.texto.orEmpty().take(60) }
    Layout(modifier = modifier, content = {
        Column(Modifier.animateContentSize(molaFirme()), Arrangement.spacedBy(8.dp)) {
            when {
                !fechado -> Bloco(no) { if (depende) passa = it.lineCount > 1 }
                // Um título aparece inteiro; um texto comum, só a primeira linha.
                ehTexto -> Inline(no, letra, linhas = if (no is Heading) Int.MAX_VALUE else 1) { if (depende) passa = it.hasVisualOverflow || it.lineCount > 1 }
                else -> Resumo(resumir(listOf(no), links), 1)
            }
        }
        Box {
            if (passa) BotaoIcone(alternar) {
                Icon(painterResource(R.drawable.ed_keyboard_arrow_down), if (fechado) "Abrir o cartão $nome" else "Fechar o cartão $nome", Modifier.graphicsLayer { rotationZ = giro })
            }
        }
    }) { (texto, seta), limites ->
        val primeira = if (!fechado && no.firstChild?.firstChild is TaskListItemMarker) 32.dp.roundToPx() else letra.lineHeight.toPx().roundToInt()
        val desce = if (naLinha) 0 else primeira + 8.dp.roundToPx()
        val pronto = texto.measure(limites.copy(minWidth = 0, minHeight = 0).offset(horizontal = if (naLinha) -LUGAR_DA_SETA.roundToPx() else 0))
        val botao = seta.measure(Constraints())
        layout(limites.maxWidth, desce + pronto.height) {
            pronto.place(0, desce)
            // A área de toque passa do texto, por dentro do recuo do cartão.
            botao.place(limites.maxWidth - MEIO_DA_SETA.roundToPx() - botao.width / 2, (primeira - botao.height) / 2)
        }
    }
}

/** [marcada] só tem valor em uma tarefa. */
internal class LinhaDoResumo(val texto: String, val marcada: Boolean? = null)

/** O texto dos blocos em linhas, sem formatação. */
internal fun resumir(blocos: List<Node>, links: List<LinkInterno>): List<LinhaDoResumo> = blocos.flatMap { no ->
    fun simples(texto: String) = texto.lines().filter { it.isNotBlank() }.map { LinhaDoResumo(it.trim()) }
    when (no) {
        is Paragraph -> linkSozinho(no, links)?.let { listOf(LinhaDoResumo(it.rotulo)) }
            ?: simples(textoVisto(no, links)).ifEmpty { imagens(no).map { foto -> LinhaDoResumo(listOf("Foto", textoPuro(foto, links)).filter { it.isNotBlank() }.joinToString(": ")) } }
        is Heading -> simples(textoVisto(no, links))
        is BulletList, is OrderedList -> no.filhos().filterIsInstance<ListItem>().flatMapIndexed { i, item ->
            val tarefa = item.firstChild as? TaskListItemMarker
            val marca = if (tarefa != null) "" else if (no is OrderedList) "${(no.markerStartNumber ?: 1) + i}. " else "• "
            val dentro = resumir(item.filhos().filter { it !is TaskListItemMarker }, links)
            listOf(LinhaDoResumo(marca + dentro.firstOrNull()?.texto.orEmpty(), tarefa?.isChecked)) + dentro.drop(1)
        }
        is FencedCodeBlock -> simples(restaurar(no.literal, links))
        is IndentedCodeBlock -> simples(restaurar(no.literal, links))
        is GrupoDeBotoes -> no.botoes.map { LinhaDoResumo(it.rotulo) }
        is HtmlBlock -> simples(no.literal)
        is TableBlock -> no.filhos().flatMap { it.filhos() }.filterIsInstance<TableRow>()
            .map { linha -> LinhaDoResumo(linha.filhos().filterIsInstance<TableCell>().joinToString("  ") { textoVisto(it, links).replace('\n', ' ') }) }
        is ThematicBreak -> emptyList()
        else -> resumir(no.filhos(), links)
    }
}

/** Como [textoPuro], mas com as quebras de linha e sem a descrição das fotos, que a leitura mostra à parte. */
private fun textoVisto(no: Node, links: List<LinkInterno>): String = no.filhos().joinToString("") {
    when (it) {
        is TextoNo -> rotulos(it.literal, links)
        is Code -> restaurar(it.literal, links)
        is SoftLineBreak, is HardLineBreak -> "\n"
        is HtmlInline -> if (it.literal.startsWith("<br", ignoreCase = true)) "\n" else it.literal
        is Imagem, is FootnoteReference -> ""
        else -> textoVisto(it, links)
    }
}

private const val CAIXA = "caixa"
private const val CAIXA_MARCADA = "caixa marcada"

@Composable
internal fun Resumo(linhas: List<LinhaDoResumo>, maximo: Int, modifier: Modifier = Modifier, letra: TextStyle = MaterialTheme.typography.bodyLarge) {
    val riscar = LocalRiscarMarcados.current
    val texto = remember(linhas, maximo, riscar) {
        buildAnnotatedString {
            // Uma linha a mais que o necessário, para as reticências dizerem que há mais.
            linhas.take(maximo + 1).forEachIndexed { i, linha ->
                if (i > 0) append('\n')
                linha.marcada?.let { appendInlineContent(if (it) CAIXA_MARCADA else CAIXA, if (it) "☑" else "☐"); append("  ") }
                if (riscar && linha.marcada == true) withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(linha.texto) } else append(linha.texto)
            }
        }
    }
    val lugar = Placeholder(18.sp, 18.sp, PlaceholderVerticalAlign.TextCenter)
    Text(
        texto, modifier, style = letra, maxLines = maximo, overflow = TextOverflow.Ellipsis,
        inlineContent = mapOf(CAIXA to InlineTextContent(lugar) { Caixinha(false) }, CAIXA_MARCADA to InlineTextContent(lugar) { Caixinha(true) }),
    )
}

@Composable
private fun Caixinha(marcada: Boolean) {
    val cor = LocalContentColor.current
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            // O traço padrão dos ícones, no tamanho destes.
            val traco = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val borda = size.width * 0.12f
            drawRoundRect(cor, Offset(borda, borda), Size(size.width - 2 * borda, size.height - 2 * borda), CornerRadius(2.dp.toPx()), traco)
            if (marcada) drawPath(Path().apply {
                moveTo(size.width * 0.3f, size.height * 0.52f)
                lineTo(size.width * 0.44f, size.height * 0.66f)
                lineTo(size.width * 0.72f, size.height * 0.36f)
            }, cor, style = traco)
        }
    }
}

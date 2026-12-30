package com.experimentoslcs.wikilocal.editorreader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.ReplacementSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.experimentoslcs.wikilocal.indexgraph.CorEscrita
import com.experimentoslcs.wikilocal.indexgraph.LinkInterno
import org.commonmark.ext.footnotes.FootnoteDefinition
import org.commonmark.ext.footnotes.FootnoteReference
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.ThematicBreak
import java.io.OutputStream
import kotlin.math.min
import org.commonmark.node.Image as Imagem
import org.commonmark.node.Text as TextoNo

/** Onde as páginas são desenhadas. Só há uma aberta por vez, em pontos (1/72 de polegada). */
interface Folhas : AutoCloseable {
    fun abrir(numero: Int, largura: Int, altura: Int): Canvas
    fun fechar()
    fun gravar(saida: OutputStream)
}

class FolhasDePdf : Folhas {
    private val pdf = PdfDocument()
    private var pagina: PdfDocument.Page? = null

    override fun abrir(numero: Int, largura: Int, altura: Int): Canvas =
        pdf.startPage(PdfDocument.PageInfo.Builder(largura, altura, numero).create()).also { pagina = it }.canvas

    override fun fechar() {
        pagina?.let(pdf::finishPage)
        pagina = null
    }

    override fun gravar(saida: OutputStream) = pdf.writeTo(saida)

    override fun close() {
        fechar() // o Android recusa fechar o documento com uma página aberta
        pdf.close()
    }
}

/**
 * Desenha uma nota em páginas A4, em preto no branco; só as amostras de cor são coloridas. Bloqueante.
 * [resumo] são linhas curtas logo abaixo do título; [imagem] recebe o endereço como está na nota.
 */
class NotaEmPdf(private val folhas: Folhas, private val imagem: (String) -> Bitmap?) {
    private var pagina: Canvas? = null
    private var numero = 0
    private var y = 0f
    private var links: List<LinkInterno> = emptyList()
    /** Posição das barras das citações em volta do que está sendo desenhado. */
    private var barras: List<Float> = emptyList()

    fun escrever(titulo: String, resumo: List<String>, corpo: String, saida: OutputStream) {
        folhas.use {
            val documento = DocumentoMarkdown.ler(corpo)
            links = documento.links
            paragrafo(titulo, 24f, MARGEM, negrito = true, depois = 6f)
            if (resumo.isNotEmpty()) paragrafo(resumo.joinToString("\n"), 10f, MARGEM, cor = CINZA, depois = 14f)
            documento.blocos.forEachIndexed { i, bloco ->
                // O título repetido no começo do texto sairia duas vezes.
                if (i > 0 || bloco !is Heading || textoPuro(bloco, links).trim() != titulo.trim()) bloco(bloco, MARGEM)
            }
            fecharPagina()
            folhas.gravar(saida)
        }
    }

    // --- Blocos ---

    private fun bloco(no: Node, x: Float) {
        when (no) {
            is Heading -> {
                val tamanho = when (no.level) { 1 -> 20f; 2 -> 17f; 3 -> 14.5f; else -> 12.5f }
                y += 6f
                garantir(tamanho * 1.4f + 36f) // o título não fica sozinho no pé da página
                paragrafo(inline(no), tamanho, x, negrito = true, depois = 6f)
            }
            is Paragraph -> {
                paragrafo(inline(no), CORPO, x)
                imagens(no).forEach { figura(it, x) }
            }
            is BulletList, is OrderedList -> lista(no, x)
            is BlockQuote -> {
                val antes = barras
                barras = antes + (x + 2f)
                no.filhos().forEach { bloco(it, x + 14f) }
                barras = antes
            }
            is FencedCodeBlock -> codigo(no.literal, x)
            is IndentedCodeBlock -> codigo(no.literal, x)
            is GrupoDeBotoes -> paragrafo(no.botoes.joinToString("\n") { it.porExtenso() }, CORPO, x)
            is HtmlBlock -> codigo(no.literal, x)
            is ThematicBreak -> {
                garantir(20f)
                tela().drawLine(x, y + 6f, LARGURA - MARGEM, y + 6f, traco)
                y += 16f
            }
            is TableBlock -> tabela(no, x)
            is FootnoteDefinition -> comMarca(x, 20f, { base -> tela().drawText("${no.label}.", x, base, tinta(9f, CINZA)) }) {
                no.filhos().forEach { bloco(it, x + 20f) }
            }
            else -> Unit
        }
    }

    private fun lista(no: Node, x: Float) = no.filhos().filterIsInstance<ListItem>().forEachIndexed { i, item ->
        val tarefa = item.firstChild as? TaskListItemMarker
        val numerada = (no as? OrderedList)?.let { "${(it.markerStartNumber ?: 1) + i}." }
        val recuo = if (numerada != null) maxOf(20f, tinta(CORPO).measureText(numerada) + 6f) else 18f
        comMarca(x, recuo, { base ->
            if (tarefa != null) caixa(x, base, tarefa.isChecked) else tela().drawText(numerada ?: "•", x, base, tinta(CORPO))
        }) { item.filhos().filter { it !is TaskListItemMarker }.forEach { bloco(it, x + recuo) } }
    }

    /** Desenha a marca na altura da primeira linha e, em seguida, o conteúdo ao lado dela. */
    private fun comMarca(x: Float, recuo: Float, marca: (Float) -> Unit, conteudo: () -> Unit) {
        val linha = layout("x", CORPO, LARGURA - MARGEM - x - recuo)
        garantir(linha.height.toFloat())
        marca(y + linha.getLineBaseline(0))
        val antes = y
        val pagina = numero
        conteudo()
        if (numero == pagina && y < antes + linha.height) y = antes + linha.height + ESPACO // item vazio
    }

    private fun caixa(x: Float, base: Float, feita: Boolean) {
        val lado = 9f
        tela().drawRect(x, base - lado, x + lado, base, Paint(traco).apply { color = Color.BLACK; strokeWidth = 1f })
        if (feita) tela().drawLines(
            floatArrayOf(x + 2f, base - 4.5f, x + 4f, base - 2f, x + 4f, base - 2f, x + 7.5f, base - 7f),
            Paint(traco).apply { color = Color.BLACK; strokeWidth = 1.4f },
        )
    }

    private fun codigo(literal: String, x: Float) {
        val texto = SpannableStringBuilder(restaurar(literal.trimEnd('\n'), links))
        texto.setSpan(TypefaceSpan("monospace"), 0, texto.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        paragrafo(texto, 9.5f, x + 8f, fundo = true, largura = LARGURA - MARGEM - x - 16f)
    }

    private fun figura(no: Imagem, x: Float) {
        val foto = if ("://" in no.destination) null else imagem(no.destination)
        if (foto == null) return paragrafo("[Imagem: ${textoPuro(no, links).ifEmpty { no.destination }}]", 10f, x, cor = CINZA)
        // Um ponto por pixel, no máximo: ampliar uma imagem pequena só a deixaria borrada.
        val escala = minOf((LARGURA - MARGEM - x) / foto.width, (ALTURA - 2 * MARGEM) * 0.6f / foto.height, 1f)
        val (largura, altura) = foto.width * escala to foto.height * escala
        garantir(altura)
        tela().drawBitmap(foto, null, RectF(x, y, x + largura, y + altura), Paint(Paint.FILTER_BITMAP_FLAG))
        desenharBarras(y, y + altura)
        y += altura + ESPACO
    }

    private fun tabela(no: TableBlock, x: Float) {
        val linhas = no.filhos().flatMap { it.filhos() }.filterIsInstance<TableRow>()
        val colunas = linhas.maxOf { it.filhos().size }
        val disponivel = LARGURA - MARGEM - x
        val textos = linhas.map { l -> l.filhos().filterIsInstance<TableCell>().map { inline(it) to it } }
        fun desejada(c: Int) = textos.maxOf { l -> l.getOrNull(c)?.first?.let { Layout.getDesiredWidth(it, tinta(TABELA, negrito = true)) } ?: 0f } + 2 * FOLGA + 1f
        val pedidas = List(colunas) { desejada(it).coerceIn(28f, disponivel) }
        val larguras = if (pedidas.sum() <= disponivel) pedidas else {
            // Quem cabe em uma parte igual fica como está; as outras dividem o que sobra.
            val parte = disponivel / colunas
            val sobra = disponivel - pedidas.filter { it <= parte }.sum()
            val largas = pedidas.filter { it > parte }.sum()
            pedidas.map { if (it <= parte) it else sobra * it / largas }
        }
        textos.forEachIndexed { i, celulas ->
            val cabecalho = linhas[i].parent is TableHead
            val prontas = celulas.mapIndexed { c, (texto, celula) ->
                layout(texto, TABELA, larguras[c] - 2 * FOLGA, negrito = cabecalho, alinhamento = when (celula.alignment) {
                    TableCell.Alignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                    TableCell.Alignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                })
            }
            val altura = (prontas.maxOfOrNull { it.height } ?: 0) + 2 * FOLGA
            if (altura > ALTURA - 2 * MARGEM) {
                // Uma linha maior que a página não caberia em lugar nenhum: vira texto corrido.
                celulas.forEach { paragrafo(it.first, TABELA, x, negrito = cabecalho) }
                return@forEachIndexed
            }
            garantir(altura)
            var esquerda = x
            larguras.forEachIndexed { c, largura ->
                val quadro = RectF(esquerda, y, esquerda + largura, y + altura)
                if (cabecalho) tela().drawRect(quadro, fundoCinza)
                tela().drawRect(quadro, traco)
                prontas.getOrNull(c)?.let { desenhar(it, esquerda + FOLGA, y + FOLGA) }
                esquerda += largura
            }
            desenharBarras(y, y + altura)
            y += altura
        }
        y += ESPACO
    }

    // --- Texto ---

    private fun paragrafo(
        texto: CharSequence, tamanho: Float, x: Float, negrito: Boolean = false, cor: Int = Color.BLACK, depois: Float = ESPACO,
        fundo: Boolean = false, largura: Float = LARGURA - MARGEM - x,
    ) {
        if (texto.isBlank()) return
        val pronto = layout(texto, tamanho, largura, negrito, cor)
        var linha = 0
        while (linha < pronto.lineCount) {
            val topo = pronto.getLineTop(linha)
            garantir((pronto.getLineBottom(linha) - topo).toFloat())
            // Tantas linhas quantas couberem nesta página.
            var fim = linha
            while (fim + 1 < pronto.lineCount && y + pronto.getLineBottom(fim + 1) - topo <= ALTURA - MARGEM) fim++
            val altura = (pronto.getLineBottom(fim) - topo).toFloat()
            if (fundo) tela().drawRect(x - 8f, y - 3f, x + largura + 8f, y + altura + 3f, fundoCinza)
            tela().save()
            tela().clipRect(x - 2f, y, LARGURA, y + altura)
            desenhar(pronto, x, y - topo)
            tela().restore()
            desenharBarras(y, y + altura)
            y += altura
            linha = fim + 1
        }
        y += depois
    }

    private fun desenhar(layout: StaticLayout, x: Float, y: Float) = tela().run {
        save()
        translate(x, y)
        layout.draw(this)
        restore()
    }

    private fun desenharBarras(de: Float, ate: Float) = barras.forEach { tela().drawLine(it, de, it, ate + 2f, Paint(traco).apply { strokeWidth = 2f }) }

    private fun layout(
        texto: CharSequence, tamanho: Float, largura: Float, negrito: Boolean = false, cor: Int = Color.BLACK,
        alinhamento: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout = StaticLayout.Builder.obtain(texto, 0, texto.length, tinta(tamanho, cor, negrito), largura.toInt().coerceAtLeast(12))
        .setAlignment(alinhamento).setLineSpacing(0f, 1.2f).setIncludePad(false).build()

    private fun tinta(tamanho: Float, cor: Int = Color.BLACK, negrito: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = tamanho
        color = cor
        typeface = if (negrito) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun inline(pai: Node): SpannableStringBuilder = SpannableStringBuilder().also { inline(pai, it) }

    private fun inline(pai: Node, saida: SpannableStringBuilder, noLink: Boolean = false) {
        fun com(vararg estilos: Any, acao: () -> Unit) {
            val inicio = saida.length
            acao()
            estilos.forEach { saida.setSpan(it, inicio, saida.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
        pai.filhos().forEach { no ->
            when (no) {
                // Um link para outra nota não leva a lugar nenhum fora do app: fica só o nome.
                is TextoNo -> if (noLink) saida.append(rotulos(no.literal, links)) else comCores(no.literal, saida)
                is SoftLineBreak, is HardLineBreak -> saida.append('\n')
                is Code -> com(TypefaceSpan("monospace")) { saida.append(restaurar(no.literal, links)) }
                is Emphasis -> com(StyleSpan(Typeface.ITALIC)) { inline(no, saida, noLink) }
                is StrongEmphasis -> com(StyleSpan(Typeface.BOLD)) { inline(no, saida, noLink) }
                is Strikethrough -> com(StrikethroughSpan()) { inline(no, saida, noLink) }
                is Link -> {
                    val inicio = saida.length
                    val daInternet = no.destination.startsWith("http://") || no.destination.startsWith("https://")
                    if (daInternet) com(UnderlineSpan()) { inline(no, saida, noLink = true) } else inline(no, saida, noLink = true)
                    if (daInternet && saida.substring(inicio).trim() != no.destination) saida.append(" (${no.destination})")
                }
                is FootnoteReference -> com(SuperscriptSpan(), RelativeSizeSpan(0.7f)) { saida.append(no.label) }
                is HtmlInline -> saida.append(if (no.literal.matches(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE))) "\n" else no.literal)
                is Imagem -> Unit // vem logo abaixo do parágrafo
                else -> inline(no, saida, noLink)
            }
        }
    }

    /** Põe a amostra antes do código de cada cor. O nome de um link interno não conta. */
    private fun comCores(literal: String, saida: SpannableStringBuilder) {
        var inicio = 0
        CorEscrita.encontrar(literal).forEach { m ->
            saida.append(rotulos(literal.substring(inicio, m.range.first), links))
            saida.append("\uFFFC", Amostra(CorEscrita.argb(m.value)), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append(m.value)
            inicio = m.range.last + 1
        }
        saida.append(rotulos(literal.substring(inicio), links))
    }

    private class Amostra(private val cor: Int) : ReplacementSpan() {
        override fun getSize(tinta: Paint, texto: CharSequence?, inicio: Int, fim: Int, medidas: Paint.FontMetricsInt?): Int {
            if (medidas != null) tinta.getFontMetricsInt(medidas)
            return (tinta.textSize * 1.1f).toInt()
        }

        override fun draw(tela: Canvas, texto: CharSequence?, inicio: Int, fim: Int, x: Float, topo: Int, base: Int, pe: Int, tinta: Paint) {
            val raio = tinta.textSize * 0.4f
            tela.drawCircle(x + raio, base - raio * 0.9f, raio, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cor })
            tela.drawCircle(x + raio, base - raio * 0.9f, raio, traco)
        }
    }

    // --- Páginas ---

    private fun tela(): Canvas = pagina ?: novaPagina()

    private fun novaPagina(): Canvas {
        fecharPagina()
        numero++
        y = MARGEM
        return folhas.abrir(numero, LARGURA.toInt(), ALTURA.toInt()).also { pagina = it }
    }

    private fun fecharPagina() {
        val atual = pagina ?: return
        atual.drawText("$numero", LARGURA / 2, ALTURA - 24f, tinta(9f, CINZA).apply { textAlign = Paint.Align.CENTER })
        folhas.fechar()
        pagina = null
    }

    /** Passa para a página seguinte se faltar espaço. */
    private fun garantir(altura: Float) {
        if (pagina == null || y + min(altura, ALTURA - 2 * MARGEM) > ALTURA - MARGEM) novaPagina()
    }

    private companion object {
        const val LARGURA = 595f
        const val ALTURA = 842f
        const val MARGEM = 48f
        const val CORPO = 11.5f
        const val TABELA = 10f
        const val ESPACO = 8f
        const val FOLGA = 5f
        const val CINZA = 0xFF666666.toInt()
        val traco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFAAAAAA.toInt(); strokeWidth = 0.7f }
        val fundoCinza = Paint().apply { style = Paint.Style.FILL; color = 0xFFF0F0F0.toInt() }
    }
}

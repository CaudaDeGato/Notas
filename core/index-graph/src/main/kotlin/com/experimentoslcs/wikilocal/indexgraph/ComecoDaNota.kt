package com.experimentoslcs.wikilocal.indexgraph

import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import org.commonmark.parser.Parser

/** As primeiras linhas de uma nota sem as marcas do Markdown, para os cartões das listas. */
object ComecoDaNota {
    private val markdown = Parser.builder().build()
    private val CAIXA = Regex("(?m)^\\[[ xX]](?: |$)")
    private val LINHA_DA_TABELA = Regex("(?m)^\\s*\\|?\\s*:?-+:?\\s*(?:\\|\\s*:?-+:?\\s*)*\\|?\\s*(?:\\n|$)")
    private val BARRAS = Regex("(?m)^\\||\\|$")
    private const val LIDO = 3_000
    private const val LIMITE = 400

    /** O título `#` do começo, quando repete o nome da nota, fica de fora. */
    fun ler(titulo: String, corpo: String): String = BotaoDaNota.protegendo(corpo.take(LIDO), BotaoDaNota::rotulo) { comeco(titulo, it) }.take(LIMITE).trim()

    private fun comeco(titulo: String, corpo: String): String {
        val trecho = StringBuilder(QuebraDeCartao.tirar(corpo))
        LeitorLinks.encontrar(trecho.toString()).asReversed().forEach { trecho.replace(it.posicao.first, it.posicao.last + 1, it.rotulo) }
        val documento = markdown.parse(trecho.toString())
        (documento.firstChild as? Heading)?.takeIf { it.level == 1 && texto(it).trim().equals(titulo.trim(), ignoreCase = true) }?.unlink()
        return blocos(documento).flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    private fun blocos(no: Node): List<String> = no.filhos().flatMap { filho ->
        when (filho) {
            is Paragraph -> listOf(semTabela(texto(filho)).replace(CAIXA, "").replace("~~", ""))
            is Heading -> listOf(texto(filho))
            is FencedCodeBlock -> listOf(filho.literal)
            is IndentedCodeBlock -> listOf(filho.literal)
            else -> blocos(filho)
        }
    }

    private fun semTabela(texto: String) = if (!LINHA_DA_TABELA.containsMatchIn(texto) || '|' !in texto) texto
    else texto.replace(LINHA_DA_TABELA, "").replace(BARRAS, "").replace(Regex(" *\\| *"), "  ")

    private fun texto(no: Node): String = no.filhos().joinToString("") {
        when (it) {
            is Text -> it.literal
            is Code -> it.literal
            is SoftLineBreak, is HardLineBreak -> "\n"
            is Image -> ""
            else -> texto(it)
        }
    }

    private fun Node.filhos(): List<Node> = generateSequence(firstChild) { it.next }.toList()
}

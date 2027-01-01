package com.notas.offline.indexgraph

import org.commonmark.node.Text
import org.commonmark.parser.Parser

/** Nota em texto simples, para mandar por mensagem. Em uma receita, junta também os campos que ficam fora do texto. */
object NotaEmTexto {
    private val IMAGEM = Regex("!\\[[^\\]]*]\\((?:<[^>]*>|[^)]*)\\)")
    private val LINK = Regex("\\[([^\\]]+)]\\((?:<([^>]*)>|([^)\\s]*))[^)]*\\)")
    private val TITULO = Regex("(?m)^ {0,3}#{1,6}\\s+(.+?)\\s*#*\\s*$")
    private val TAREFA = Regex("(?m)^(\\s*)[-*+] \\[([ xX])] ")
    private val ITEM = Regex("(?m)^(\\s*)[-*+] ")
    private val VAZIO = Regex("\\s*(?:[-*+](?: \\[[ xX]])?|\\d+[.)])\\s*")
    private val LINHA_DA_TABELA = Regex("(?m)^\\s*\\|?\\s*:?-{3,}:?\\s*(?:\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*(?:\n|$)")
    private val NEGRITO = Regex("\\*\\*([^*\\n]+)\\*\\*")

    /** Uma barra invertida some e deixa o sinal seguinte como está, mesmo que ele seja o `&` de um código. */
    private val SIMBOLO_OU_ESCAPE = Regex("\\\\[!-/:-@\\[-`{-~]|&(?:#\\d{1,7}|#[xX][0-9a-fA-F]{1,6}|[A-Za-z][A-Za-z0-9]{1,31});")
    private val DEFINICAO = Regex(" {0,3}\\[(?!\\^)([^\\[\\]]+)]:\\s*(<[^<>]*>|[^\\s<]\\S*)(?:\\s+(?:\"[^\"]*\"|'[^']*'|\\([^()]*\\)))?\\s*")
    private val POR_NOME = Regex("(?<!!)\\[([^\\[\\]]+)](?:\\[([^\\[\\]]*)])?(?!\\()")
    private val markdown = Parser.builder().build()

    /** [corpo] já vem com as quantidades recalculadas para [porcoes]. */
    fun montar(titulo: String, corpo: String, campos: Map<String, String>, tags: List<String>, porcoes: Int?): String {
        val resumo = listOfNotNull(
            porcoes?.let { "Rende $it ${if (it == 1) "porção" else "porções"}" },
            campos["tempo_minutos"]?.toIntOrNull()?.takeIf { it > 0 }?.let { "Tempo: ${duracao(it)}" },
        ).joinToString("\n")
        val limpo = BotaoDaNota.protegendo(corpo.replace("\r\n", "\n"), BotaoDaNota::porExtenso) { limpar(QuebraDeCartao.tirar(it)) }.lines().dropWhile { it.isBlank() || it.trim('*', ' ').equals(titulo.trim(), ignoreCase = true) }.joinToString("\n")
            .trimStart(' ', '\n').trimEnd() // o recuo feito com &emsp; fica
        return listOf(
            "*${titulo.trim()}*", resumo, limpo,
            campos["origem_url"]?.takeIf { it.isNotBlank() }?.let { "Origem: $it" }.orEmpty(),
            tags.joinToString(" ") { "#$it" },
        ).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    /** Tira itens em branco e as seções do modelo que ninguém preencheu. */
    private fun semVazios(corpo: String): String {
        val linhas = corpo.lines().filterNot { VAZIO.matches(it) }
        fun nivel(linha: String) = if (TITULO.matches(linha)) linha.trim().takeWhile { it == '#' }.length else null
        return linhas.filterIndexed { i, linha ->
            val este = nivel(linha) ?: return@filterIndexed true
            val seguinte = linhas.drop(i + 1).firstOrNull { it.isNotBlank() } ?: return@filterIndexed false
            nivel(seguinte)?.let { it > este } ?: true
        }.joinToString("\n")
    }

    /** Separa as linhas `[nome]: endereço`, que a leitura não mostra e que também servem de comentário. */
    private fun separarDefinicoes(corpo: String): Pair<String, Map<String, String>> {
        val enderecos = mutableMapOf<String, String>()
        var podeDefinir = true // no meio de um parágrafo, a linha é texto comum
        val resto = LeitorLinks.linhas(corpo).filterNot { (linha, emCodigo) ->
            val achada = if (podeDefinir && !emCodigo) DEFINICAO.matchEntire(linha) else null
            if (achada != null) enderecos.putIfAbsent(chave(achada.groupValues[1]), achada.groupValues[2].removeSurrounding("<", ">"))
            podeDefinir = achada != null || emCodigo || linha.isBlank() || TITULO.matches(linha)
            achada != null
        }
        return resto.joinToString("\n") { it.first } to enderecos
    }

    private fun chave(nome: String) = nome.trim().lowercase().replace(Regex("\\s+"), " ")

    /** Troca `&nbsp;`, `&frac12;` e os outros códigos pelo símbolo e tira a barra invertida de sinais como `\*`, menos dentro de código. */
    private fun comSimbolos(texto: String) = LeitorLinks.linhas(texto).joinToString("\n") { (linha, emCodigo) ->
        val codigo = if (emCodigo) listOf(linha.indices) else LeitorLinks.trechosDeCodigo(linha)
        SIMBOLO_OU_ESCAPE.replace(linha) { m ->
            if (codigo.any { m.range.first in it }) m.value
            else if (m.value[0] == '\\') m.value.drop(1)
            else (markdown.parse(m.value).firstChild?.firstChild as? Text)?.literal ?: m.value
        }
    }

    // Um link para um arquivo das notas não serve para quem recebe.
    private fun comEndereco(texto: String, destino: String) = if (Regex("https?://.+").matches(destino)) "$texto ($destino)" else texto

    /** `*negrito*` com um asterisco só é o que os aplicativos de mensagem entendem. */
    private fun limpar(corpo: String): String {
        val (semDefinicoes, enderecos) = separarDefinicoes(corpo)
        val visivel = semVazios(semDefinicoes)
        val semLinks = StringBuilder(visivel)
        LeitorLinks.encontrar(visivel).asReversed().forEach { semLinks.replace(it.posicao.first, it.posicao.last + 1, it.rotulo) }
        return semLinks.toString().replace(IMAGEM, "").replace(LINHA_DA_TABELA, "")
            .replace(POR_NOME) { m -> enderecos[chave(m.groupValues[2].ifBlank { m.groupValues[1] })]?.let { comEndereco(m.groupValues[1], it) } ?: m.value }
            .replace(LINK) { m -> comEndereco(m.groupValues[1], m.groupValues[2] + m.groupValues[3]) }
            .replace(NEGRITO, "*$1*")
            .replace(TITULO) { "*${it.groupValues[1].trim('*')}*" }
            .replace(TAREFA) { "${it.groupValues[1]}${if (it.groupValues[2] == " ") "☐" else "☑"} " }.replace(ITEM, "$1• ")
            .replace(Regex("\n{3,}"), "\n\n").let(::comSimbolos)
    }

    private fun duracao(minutos: Int) = when {
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0 -> "${minutos / 60} h"
        else -> "${minutos / 60} h ${minutos % 60} min"
    }
}

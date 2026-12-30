package com.experimentoslcs.wikilocal.editorreader

import com.experimentoslcs.wikilocal.indexgraph.BotaoDaNota
import com.experimentoslcs.wikilocal.indexgraph.CartaoQueFecha
import com.experimentoslcs.wikilocal.indexgraph.QuebraDeCartao

enum class Estilo { TITULO, NEGRITO, ITALICO, TACHADO, CODIGO, MARCA, LINK, LINK_INTERNO, CITACAO, ESPACO }

data class Trecho(val inicio: Int, val fim: Int, val estilo: Estilo, val nivel: Int = 0)

/** Colore o Markdown enquanto se escreve. É aproximado de propósito: precisa ser rápido a cada tecla. */
object Realce {
    private val TITULO = Regex("^ {0,3}(#{1,6})\\s.*")
    private val MARCADOR = Regex("^\\s*(?:>\\s?)*(?:(?:[-*+]|\\d{1,9}[.)])\\s(?:\\[[ xX]]\\s)?)?")
    private val DIVISORIA = Regex("^ {0,3}(?:-{3,}|\\*{3,}|_{3,})\\s*$")
    private val INTERNO = Regex("\\[\\[[^\\[\\]\\r\\n]+]]")
    private val LINK = Regex("!?\\[[^\\]\\n]*]\\([^)\\n]*\\)|https?://[^\\s)>]+|\\[\\^[^\\]\\s]+]")
    private val CODIGO = Regex("(`+)(?!`).+?(?<!`)\\1(?!`)")
    /** Espaços escritos por extenso, que na leitura não aparecem. */
    private val ESPACO = Regex("&(?:nbsp|ensp|emsp);")
    private val NEGRITO = Regex("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1")
    private val ITALICO = Regex("(?<![*\\w])\\*(?![*\\s])[^*\\n]+?(?<![*\\s])\\*(?!\\*)|(?<![_\\w])_(?![_\\s])[^_\\n]+?(?<![_\\s])_(?![_\\w])")
    private val TACHADO = Regex("~~(?=\\S)(.+?)(?<=\\S)~~")

    fun trechos(texto: String): List<Trecho> {
        val saida = mutableListOf<Trecho>()
        var cerca: String? = null
        var inicio = 0
        while (inicio <= texto.length) {
            val fim = texto.indexOf('\n', inicio).let { if (it < 0) texto.length else it }
            val linha = texto.substring(inicio, fim)
            val limpa = linha.trimStart()
            val aberta = cerca
            if (aberta != null || limpa.startsWith("```") || limpa.startsWith("~~~")) {
                saida += Trecho(inicio, fim, Estilo.CODIGO)
                if (aberta == null) cerca = limpa.take(3) else if (limpa.startsWith(aberta)) cerca = null
            } else if (linha.isNotBlank()) {
                linha(linha, inicio, saida)
            }
            inicio = fim + 1
        }
        return saida.filter { it.fim > it.inicio }
    }

    private fun linha(linha: String, base: Int, saida: MutableList<Trecho>) {
        fun por(r: IntRange, estilo: Estilo, nivel: Int = 0) { saida += Trecho(base + r.first, base + r.last + 1, estilo, nivel) }
        if (DIVISORIA.matches(linha)) return por(linha.indices, Estilo.MARCA)
        if (QuebraDeCartao.ehMarca(linha) || CartaoQueFecha.ehMarca(linha)) return por(linha.indexOf('&')..linha.indexOf(';'), Estilo.ESPACO)
        BotaoDaNota.ler(linha)?.let { botao ->
            val marca = linha.indexOf('&')..linha.indexOf(';')
            por(marca, Estilo.ESPACO)
            val inicio = linha.indexOf(botao.conteudo, marca.last + 1)
            if (botao.tipo != BotaoDaNota.Tipo.COPIAR) por(inicio until inicio + botao.conteudo.length, if (botao.tipo == BotaoDaNota.Tipo.LINK) Estilo.LINK else Estilo.LINK_INTERNO)
            return
        }
        TITULO.find(linha)?.let {
            por(linha.indices, Estilo.TITULO, it.groupValues[1].length)
            por(it.groups[1]!!.range, Estilo.MARCA)
        }
        MARCADOR.find(linha)?.takeIf { it.value.isNotBlank() }?.let {
            if (linha.trimStart().startsWith('>')) por(linha.indices, Estilo.CITACAO)
            por(it.range, Estilo.MARCA)
        }
        val ocupados = mutableListOf<IntRange>()
        fun livre(r: IntRange) = ocupados.none { r.first <= it.last && it.first <= r.last }
        fun ocupar(regex: Regex, estilo: Estilo) = regex.findAll(linha).filter { livre(it.range) }.toList().forEach {
            por(it.range, estilo)
            ocupados += it.range
        }
        ocupar(CODIGO, Estilo.CODIGO)
        ocupar(INTERNO, Estilo.LINK_INTERNO)
        ocupar(LINK, Estilo.LINK)
        ocupar(ESPACO, Estilo.ESPACO)
        fun enfase(regex: Regex, estilo: Estilo, marca: Int) = regex.findAll(linha).forEach { m ->
            // Links e código podem ficar dentro da ênfase, mas a marca não pode estar dentro deles.
            val abre = m.range.first until m.range.first + marca
            val fecha = m.range.last - marca + 1..m.range.last
            if (livre(abre) && livre(fecha)) {
                por(m.range, estilo)
                por(abre, Estilo.MARCA)
                por(fecha, Estilo.MARCA)
            }
        }
        enfase(NEGRITO, Estilo.NEGRITO, 2)
        enfase(ITALICO, Estilo.ITALICO, 1)
        enfase(TACHADO, Estilo.TACHADO, 2)
    }
}

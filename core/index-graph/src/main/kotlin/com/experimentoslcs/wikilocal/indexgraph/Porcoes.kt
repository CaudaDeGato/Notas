package com.experimentoslcs.wikilocal.indexgraph

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Recalcula as quantidades dos ingredientes só para mostrar. O número de linhas não muda. */
object Porcoes {
    private val FRACOES = mapOf('¼' to 0.25, '½' to 0.5, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '⅛' to 0.125)
    internal const val NUMERO = "(?:\\d+\\s+\\d+/\\d+|\\d+/\\d+|\\d+\\s?[¼½¾⅓⅔⅛]|[¼½¾⅓⅔⅛]|\\d{1,3}(?:\\.\\d{3})+(?!\\d)|\\d+(?:[.,]\\d+)?)"
    private val QUANTIDADE = Regex("^(\\s*(?:[-*+]|\\d+[.)])\\s+(?:\\[[ xX]]\\s+)?(?:\\*\\*)?)($NUMERO)(?:(\\s*(?:-|–|a|ou)\\s*)($NUMERO))?(?![\\d/])")
    private val TITULO = Regex("^(#{1,6})\\s+(.*)$")

    fun escalar(corpo: String, fator: Double): String {
        if (fator == 1.0) return corpo
        return percorrer(corpo).joinToString("\n") { (linha, ehIngrediente) ->
            if (!ehIngrediente) linha else QUANTIDADE.replace(linha) { m ->
                val (inicio, de, meio, ate) = m.destructured
                inicio + mudar(de, fator) + if (ate.isEmpty()) "" else meio + mudar(ate, fator)
            }
        }
    }

    /** Cada linha do corpo, com verdadeiro nas que estão sob o título "Ingredientes". */
    internal fun percorrer(corpo: String): List<Pair<String, Boolean>> {
        var nivel = 0 // do título "Ingredientes" em que estamos; 0 é fora
        return corpo.split('\n').map { linha ->
            val titulo = TITULO.find(linha)
            if (titulo != null) {
                val n = titulo.groupValues[1].length
                if (nivel == 0 || n <= nivel) nivel = if (NomeArquivo.slug(titulo.groupValues[2]).startsWith("ingredientes")) n else 0
            }
            linha to (nivel != 0 && titulo == null)
        }
    }

    private fun mudar(texto: String, fator: Double) = escrever(valor(texto) * fator)

    internal fun valor(texto: String): Double {
        texto.lastOrNull()?.let(FRACOES::get)?.let { return it + (texto.dropLast(1).trim().toDoubleOrNull() ?: 0.0) }
        if ('/' in texto) {
            val partes = texto.split(Regex("\\s+"))
            val (cima, baixo) = partes.last().split('/').map { it.toDouble() }
            return (if (partes.size > 1) partes[0].toDouble() else 0.0) + if (baixo == 0.0) 0.0 else cima / baixo
        }
        if (Regex("\\d{1,3}(?:\\.\\d{3})+").matches(texto)) return texto.replace(".", "").toDouble()
        return texto.replace(',', '.').toDouble()
    }

    internal fun escrever(valor: Double): String {
        val inteiro = valor.toInt()
        if (valor >= 20 || abs(valor - valor.roundToInt()) < 0.02 && valor >= 1) return valor.roundToInt().toString()
        FRACOES.entries.firstOrNull { abs(valor - inteiro - it.value) < 0.02 }?.let { return (if (inteiro > 0) "$inteiro" else "") + it.key }
        return String.format(Locale.ROOT, "%.2f", valor).trimEnd('0').trimEnd('.').replace('.', ',')
    }
}

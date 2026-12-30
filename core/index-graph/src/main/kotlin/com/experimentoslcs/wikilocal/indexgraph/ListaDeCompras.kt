package com.experimentoslcs.wikilocal.indexgraph

/** Junta os ingredientes de várias receitas em um checklist. */
object ListaDeCompras {
    private val ITEM = Regex("^\\s*(?:[-*+]|\\d+[.)])\\s+(?:\\[[ xX]]\\s+)?(.*\\S)\\s*$")
    private val QUANTIDADE = Regex("^(${Porcoes.NUMERO})(?!\\s*(?:-|–|a|ou)\\s*\\d)(?![\\d/])(\\s*)(\\D.*)$")

    private class Linha(var total: Double?, var espaco: String, var nome: String, var maior: Double)

    /**
     * Soma o que tem a mesma medida e o mesmo nome (`200 g de farinha` com `100 g de farinha`). O resto fica em linhas
     * separadas: converter xícara em grama seria adivinhar. Vazio se nenhum corpo tiver ingredientes em lista.
     */
    fun juntar(corpos: List<String>): List<String> {
        val linhas = LinkedHashMap<String, Linha>()
        corpos.flatMap(::ingredientes).forEach { texto ->
            val m = QUANTIDADE.matchEntire(texto)
            if (m == null) {
                linhas.getOrPut("texto|" + chave(texto)) { Linha(null, "", texto, 0.0) }
                return@forEach
            }
            val quanto = Porcoes.valor(m.groupValues[1])
            val nome = m.groupValues[3]
            val linha = linhas.getOrPut("soma|" + chave(nome)) { Linha(0.0, m.groupValues[2], nome, 0.0) }
            linha.total = linha.total!! + quanto
            // "3 ovos" escreve melhor o total do que "1 ovo".
            if (quanto > linha.maior) { linha.maior = quanto; linha.nome = nome; linha.espaco = m.groupValues[2] }
        }
        return linhas.values.map { l -> l.total?.let { Porcoes.escrever(it) + l.espaco + l.nome } ?: l.nome }
    }

    private fun ingredientes(corpo: String): List<String> = Porcoes.percorrer(corpo.replace("\r\n", "\n"))
        .filter { it.second }.mapNotNull { (linha, _) -> ITEM.matchEntire(linha)?.groupValues?.get(1)?.replace("**", "")?.trim() }
        .filter { it.isNotEmpty() && it !in setOf("[ ]", "[x]", "[X]") }

    /** Ignora acento, maiúscula e plural simples. */
    private fun chave(nome: String) = dobrar(nome).split(Regex("[\\s,.;]+")).filter { it.isNotEmpty() }
        .joinToString(" ") { if (it.length > 2) it.removeSuffix("s") else it }
}

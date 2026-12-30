package com.experimentoslcs.wikilocal.syncreconcile

/** Trecho da comparação entre dois textos. Em um trecho igual, [a] e [b] são a mesma lista. */
data class Bloco(val iguais: Boolean, val a: List<String>, val b: List<String>)

object Comparacao {
    /** Acima disso, a comparação linha a linha pesaria na memória; o miolo vira um único bloco diferente. */
    private const val LIMITE = 4_000_000L

    fun blocos(textoA: String, textoB: String): List<Bloco> {
        val a = textoA.lines()
        val b = textoB.lines()
        val inicio = a.zip(b).takeWhile { (x, y) -> x == y }.size
        val fim = a.drop(inicio).asReversed().zip(b.drop(inicio).asReversed()).takeWhile { (x, y) -> x == y }.size
        val meioA = a.subList(inicio, a.size - fim)
        val meioB = b.subList(inicio, b.size - fim)
        return buildList {
            if (inicio > 0) add(igual(a.take(inicio)))
            addAll(meio(meioA, meioB))
            if (fim > 0) add(igual(a.takeLast(fim)))
        }
    }

    /** Partes iguais uma vez só; onde divergem, o trecho de A seguido do de B. */
    fun mesclar(textoA: String, textoB: String): String =
        blocos(textoA, textoB).flatMap { if (it.iguais) it.a else it.a + it.b }.joinToString("\n")

    private fun igual(linhas: List<String>) = Bloco(true, linhas, linhas)

    private fun meio(a: List<String>, b: List<String>): List<Bloco> {
        if (a.isEmpty() && b.isEmpty()) return emptyList()
        if (a.isEmpty() || b.isEmpty() || a.size.toLong() * b.size > LIMITE) return listOf(Bloco(false, a, b))

        // Maior subsequência comum, de trás para frente.
        val comum = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            comum[i][j] = if (a[i] == b[j]) comum[i + 1][j + 1] + 1 else maxOf(comum[i + 1][j], comum[i][j + 1])
        }
        val saida = mutableListOf<Bloco>()
        val soA = mutableListOf<String>()
        val soB = mutableListOf<String>()
        val iguais = mutableListOf<String>()
        fun fecharDiferente() {
            if (soA.isNotEmpty() || soB.isNotEmpty()) saida += Bloco(false, soA.toList(), soB.toList())
            soA.clear(); soB.clear()
        }
        fun fecharIgual() {
            if (iguais.isNotEmpty()) saida += igual(iguais.toList())
            iguais.clear()
        }
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) when {
            i < a.size && j < b.size && a[i] == b[j] -> { fecharDiferente(); iguais += a[i]; i++; j++ }
            j == b.size || (i < a.size && comum[i + 1][j] >= comum[i][j + 1]) -> { fecharIgual(); soA += a[i++] }
            else -> { fecharIgual(); soB += b[j++] }
        }
        fecharDiferente()
        fecharIgual()
        return saida
    }
}

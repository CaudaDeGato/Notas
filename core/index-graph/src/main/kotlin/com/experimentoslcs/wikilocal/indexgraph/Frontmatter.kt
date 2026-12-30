package com.experimentoslcs.wikilocal.indexgraph

/**
 * Cabeçalho `---` de uma nota. Lê o subconjunto de YAML usado pela wiki: `chave: valor`,
 * `chave: [a, b]` e listas com `- item`. Linhas fora disso são ignoradas na leitura e preservadas na escrita.
 */
class Frontmatter private constructor(
    private val linhas: List<String>,
    val corpo: String,
    private val quebra: String,
    private val inicio: String,
) {
    val valores: Map<String, List<String>> = buildMap {
        var chaveAtual: String? = null
        for (linha in linhas) {
            val item = ITEM.matchEntire(linha)
            if (item != null && chaveAtual != null) {
                put(chaveAtual, get(chaveAtual).orEmpty() + escalar(item.groupValues[1]))
                continue
            }
            val par = PAR.matchEntire(linha)
            chaveAtual = par?.groupValues?.get(1)
            val valor = par?.groupValues?.get(2)?.trim() ?: continue
            put(chaveAtual!!, when {
                valor.isEmpty() -> emptyList()
                valor.startsWith("[") && valor.endsWith("]") ->
                    ENTRE_VIRGULAS.findAll(valor.substring(1, valor.length - 1))
                        .map { escalar(it.value) }.filter { it.isNotEmpty() }.toList()
                else -> listOf(escalar(valor))
            })
        }
    }

    fun texto(chave: String): String? = valores[chave]?.singleOrNull()?.takeIf { it.isNotEmpty() }
    fun lista(chave: String): List<String> = valores[chave].orEmpty()

    /** Define um valor simples mantendo o restante do cabeçalho e o corpo como estavam. */
    fun com(chave: String, valor: String): Frontmatter = trocar(chave, "$chave: ${citar(valor)}")

    fun comLista(chave: String, valores: List<String>): Frontmatter =
        trocar(chave, valores.joinToString(", ", "$chave: [", "]") { if (',' in it || ']' in it) "\"" + it.replace("\"", "\\\"") + "\"" else citar(it) })

    fun sem(chave: String): Frontmatter = trocar(chave, null)

    private fun trocar(chave: String, nova: String?): Frontmatter {
        require(CHAVE.matches(chave)) { "Chave inválida: $chave" }
        val posicao = linhas.indexOfFirst { PAR.matchEntire(it)?.groupValues?.get(1) == chave }
        if (posicao < 0) return Frontmatter(linhas + listOfNotNull(nova), corpo, quebra, inicio)
        val fim = (posicao + 1 until linhas.size).firstOrNull { !ITEM.matches(linhas[it]) } ?: linhas.size
        return Frontmatter(linhas.take(posicao) + listOfNotNull(nova) + linhas.drop(fim), corpo, quebra, inicio)
    }

    fun comCorpo(novo: String) = Frontmatter(linhas, novo, quebra, inicio)

    override fun toString(): String =
        if (linhas.isEmpty()) inicio + corpo
        else inicio + (listOf("---") + linhas + "---").joinToString(quebra) + quebra + corpo

    companion object {
        private val CHAVE = Regex("[A-Za-z_][\\w-]*")
        private val PAR = Regex("([A-Za-z_][\\w-]*):(?:\\s+(.*)|\\s*)")
        private val ITEM = Regex("\\s*-\\s+(.*)")
        private val ENTRE_VIRGULAS = Regex("\\s*(?:\"(?:[^\"\\\\]|\\\\.)*\"|'(?:[^']|'')*'|[^,]+)")

        fun chaveValida(chave: String) = CHAVE.matches(chave)

        fun ler(texto: String): Frontmatter {
            val inicio = if (texto.startsWith('\uFEFF')) "\uFEFF" else ""
            val limpo = texto.substring(inicio.length)
            val quebra = if ("\r\n" in limpo) "\r\n" else "\n"
            val semCabecalho = Frontmatter(emptyList(), limpo, quebra, inicio)
            val fimPrimeira = limpo.indexOf('\n')
            if (fimPrimeira < 0 || limpo.substring(0, fimPrimeira).trimEnd() != "---") return semCabecalho

            val linhas = mutableListOf<String>()
            var posicao = fimPrimeira + 1
            while (posicao < limpo.length) {
                val fim = limpo.indexOf('\n', posicao).let { if (it < 0) limpo.length else it }
                val linha = limpo.substring(posicao, fim).removeSuffix("\r")
                posicao = minOf(fim + 1, limpo.length)
                if (linha.trimEnd() == "---") return Frontmatter(linhas, limpo.substring(posicao), quebra, inicio)
                linhas += linha
            }
            return semCabecalho // sem fechamento: era só uma linha horizontal
        }

        private fun escalar(bruto: String): String {
            val v = bruto.trim()
            return when {
                v.length >= 2 && v.first() == '"' && v.last() == '"' ->
                    v.substring(1, v.length - 1).replace(Regex("\\\\(.)")) { it.groupValues[1] }
                v.length >= 2 && v.first() == '\'' && v.last() == '\'' -> v.substring(1, v.length - 1).replace("''", "'")
                else -> v.replace(Regex("\\s+#.*$"), "")
            }
        }

        private fun citar(valor: String): String {
            val linha = valor.replace(Regex("[\\r\\n]+"), " ")
            return if (Regex("[\\p{L}\\p{N}_][\\p{L}\\p{N}_ .+:/-]*").matches(linha) && ": " !in linha && linha == linha.trim() && !linha.endsWith(':')) linha
            else "\"" + linha.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        }
    }
}

package com.experimentoslcs.wikilocal.backup

/** `manifesto.sha256` (seção 3.3), no formato que `sha256sum -c` lê no PC. */
object Manifesto {
    const val NOME = "manifesto.sha256"
    private val LINHA = Regex("(\\\\?)([0-9a-fA-F]{64}) [ *](.+)")

    fun escrever(hashes: Map<String, String>): String = buildString {
        hashes.forEach { (caminho, hash) ->
            // O sha256sum marca com `\` no início as linhas em que precisou escapar o nome.
            val escapado = caminho.replace("\\", "\\\\").replace("\n", "\\n")
            if (escapado != caminho) append('\\')
            append(hash).append("  ").append(escapado).append('\n')
        }
    }

    /** Linhas ilegíveis são ignoradas; os arquivos delas aparecem como fora do manifesto. */
    fun ler(texto: String): Map<String, String> = texto.lineSequence().mapNotNull { linha ->
        val (escape, hash, nome) = (LINHA.matchEntire(linha.trimEnd('\r')) ?: return@mapNotNull null).destructured
        val caminho = if (escape.isEmpty()) nome else nome.replace(Regex("\\\\(.)")) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }
        caminho.removePrefix("./") to hash.lowercase()
    }.toMap()
}

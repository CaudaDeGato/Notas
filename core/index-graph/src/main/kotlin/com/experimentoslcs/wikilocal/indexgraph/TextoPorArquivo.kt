package com.experimentoslcs.wikilocal.indexgraph

/** Formato de `derivados/ocr.txt`: um bloco `=== arquivo ===` por original e, nos PDFs, `[página N]` por página. */
object TextoPorArquivo {
    val BLOCO = Regex("=== (.+) ===")
    private val PAGINA = Regex("(?m)^\\[página (\\d+)]$")

    fun separar(texto: String): Map<String, String> {
        val blocos = LinkedHashMap<String, StringBuilder>()
        var atual: StringBuilder? = null
        texto.lineSequence().forEach { linha ->
            val inicio = BLOCO.matchEntire(linha.trimEnd('\r'))
            if (inicio != null) atual = blocos.getOrPut(inicio.groupValues[1], ::StringBuilder) else atual?.appendLine(linha)
        }
        return blocos.mapValues { it.value.toString().trim() }
    }

    /** Páginas do PDF [arquivo], ou nulo se o texto dele ainda não foi extraído. */
    fun paginas(texto: String, arquivo: String): Int? =
        separar(texto)[arquivo]?.let { PAGINA.findAll(it).lastOrNull() }?.groupValues?.get(1)?.toIntOrNull()
}

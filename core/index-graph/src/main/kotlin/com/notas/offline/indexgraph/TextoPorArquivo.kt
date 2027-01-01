package com.notas.offline.indexgraph

/** Formato de `derivados/ocr.txt`: um bloco `=== arquivo ===` por original e, nos PDFs, `[página N]` por página. */
object TextoPorArquivo {
    val BLOCO = Regex("=== (.+) ===")
    /** O que o leitor escreve quando não acha nada no arquivo. */
    const val SEM_TEXTO = "(nenhum texto encontrado)"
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

    /**
     * Põe o [texto] extraído no fim do [corpo] da nota, em um parágrafo só dele. Ele foi lido de uma foto e não foi escrito em
     * Markdown: os sinais que mudariam a leitura, ou sumiriam dela, ganham uma barra invertida. Listas continuam listas.
     */
    fun porNaNota(corpo: String, texto: String): String {
        val limpo = texto.trim().lines().joinToString("\n") { paraMarkdown(it.trim()) }
        return if (corpo.isBlank()) "$limpo\n" else QuebraDeCartao.fecharCodigo(corpo.trimEnd()) + "\n\n$limpo\n"
    }

    private fun paraMarkdown(linha: String): String {
        if (PAGINA.matches(linha)) return linha
        val solto = linha.replace(SINAIS, "\\\\$0")
        return if (COMECO.containsMatchIn(solto)) "\\$solto" else solto
    }

    /** Sinais que valem em qualquer lugar da linha. O `&` só conta nas marcas do app e nos códigos de HTML. */
    private val SINAIS = Regex("[\\\\*`~<\\[]|(?<![\\p{L}\\p{N}])_|_(?![\\p{L}\\p{N}])|&(?=#?\\w+;)")

    /** O que faria da linha um título, uma citação, uma linha horizontal ou uma tabela. */
    private val COMECO = Regex("^(?:#{1,6}(?:\\s|$)|>|=+$|-[-\\s]*$|\\||:?-+:?\\s*\\|)")
}

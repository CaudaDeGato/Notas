package com.experimentoslcs.wikilocal.arquivos

/** Pastas e nomes fixos da raiz da wiki (seção 2.1 da especificação). */
object EstruturaWiki {
    val CAIXA_DE_ENTRADA = CaminhoWiki.de("caixa-de-entrada")
    val ITENS = CaminhoWiki.de("itens")
    val NOTAS = CaminhoWiki.de("notas")
    val LIXEIRA = CaminhoWiki.de("lixeira")
    val SISTEMA = CaminhoWiki.de("_sistema")
    val LOGS = SISTEMA / "logs"
    val TEMPLATES = SISTEMA / "templates"

    /** Cache descartável da reconciliação. */
    val INDICE = SISTEMA / "indice.json"

    /** Buscas que o usuário guardou. */
    val BUSCAS = SISTEMA / "buscas.json"

    /** IDs das notas fixadas no topo da Wiki. */
    val FIXADAS = SISTEMA / "fixadas.json"

    /** Cor própria de cada nota, por ID. */
    val CORES = SISTEMA / "cores.json"

    /** As últimas versões de cada nota, em uma pasta por ID. */
    val VERSOES = SISTEMA / "versoes"

    /** O que sobrou das pastas que voltaram a ser notas soltas. */
    val MIGRACAO = SISTEMA / "migracao"

    const val NOTA = "nota.md"
    const val META = "meta.json"
    const val DERIVADOS = "derivados"
    const val TEXTO_EXTRAIDO = "ocr.txt"

    /** Cria só o que falta; nunca altera o que já está na pasta escolhida. */
    fun garantir(ops: OperacoesArquivo) {
        listOf(CAIXA_DE_ENTRADA, ITENS, NOTAS, LIXEIRA, LOGS, TEMPLATES).forEach(ops::criarPasta)
    }
}

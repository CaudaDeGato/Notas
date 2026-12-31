package com.notas.offline.arquivos

import java.io.IOException

/** Pastas e nomes fixos da raiz das notas (seção 2.1 da especificação). */
object Estrutura {
    val CAIXA_DE_ENTRADA = Caminho.de("caixa-de-entrada")
    val ITENS = Caminho.de("itens")
    val NOTAS = Caminho.de("notas")
    val LIXEIRA = Caminho.de("lixeira")
    val SISTEMA = Caminho.de("_sistema")
    val LOGS = SISTEMA / "logs"
    val TEMPLATES = SISTEMA / "templates"

    /** Cache descartável da reconciliação. */
    val INDICE = SISTEMA / "indice.json"

    /** Buscas que o usuário guardou. */
    val BUSCAS = SISTEMA / "buscas.json"

    /** IDs das notas fixadas no topo das listas. */
    val FIXADAS = SISTEMA / "fixadas.json"

    /** Cor própria de cada nota, por ID. */
    val CORES = SISTEMA / "cores.json"

    /** As últimas versões de cada nota, em uma pasta por ID. */
    val VERSOES = SISTEMA / "versoes"

    /** O que sobrou das pastas que voltaram a ser notas soltas. */
    val MIGRACAO = SISTEMA / "migracao"

    /** Vazio. Diz ao Android para não mostrar na galeria as fotos e os vídeos desta pasta nem das de dentro dela. */
    val FORA_DA_GALERIA = Caminho.de(".nomedia")

    const val NOTA = "nota.md"
    const val META = "meta.json"
    const val DERIVADOS = "derivados"
    const val TEXTO_EXTRAIDO = "ocr.txt"

    /** Cria só o que falta; nunca altera o que já está na pasta escolhida. */
    fun garantir(ops: OperacoesArquivo) {
        listOf(CAIXA_DE_ENTRADA, ITENS, NOTAS, LIXEIRA, LOGS, TEMPLATES).forEach(ops::criarPasta)
        try {
            if (ops.info(FORA_DA_GALERIA) == null) ops.criar(FORA_DA_GALERIA) {}
        } catch (_: IOException) {
            // Um armazenamento que recusa esse nome não pode impedir o uso das notas.
        }
    }
}

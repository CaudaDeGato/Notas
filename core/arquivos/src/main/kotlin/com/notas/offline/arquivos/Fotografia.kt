package com.notas.offline.arquivos

/**
 * A pasta das notas vista uma vez: cada pasta é listada no máximo uma vez, por mais que se pergunte por ela. Serve para uma
 * leitura completa, com ninguém gravando ao mesmo tempo, e é jogada fora depois. `_sistema/` nunca fica guardado.
 *
 * [antesDeLer] é chamado antes de cada leitura fora de `_sistema/`, e pode lançar uma exceção para interromper tudo. Assim a
 * interrupção nunca cai no meio do registro dos logs e do índice.
 */
class Fotografia(private val ops: OperacoesArquivo, private val antesDeLer: () -> Unit = {}) : OperacoesArquivo by ops {
    private val pastas = HashMap<Caminho, Map<Caminho, EntradaArquivo>>()

    override fun listar(pasta: Caminho): List<EntradaArquivo> =
        if (doSistema(pasta)) ops.listar(pasta) else conteudo(pasta).values.toList()

    override fun info(caminho: Caminho): EntradaArquivo? =
        if (caminho.ehRaiz || doSistema(caminho)) ops.info(caminho) else conteudo(caminho.pai)[caminho]

    override fun abrirLeitura(caminho: Caminho) = ops.abrirLeitura(caminho.also { if (!doSistema(it)) antesDeLer() })

    override fun criar(caminho: Caminho, escrever: (java.io.OutputStream) -> Unit) = mudando { ops.criar(caminho, escrever) }
    override fun criarPasta(caminho: Caminho) = mudando { ops.criarPasta(caminho) }
    override fun renomear(caminho: Caminho, novoNome: String) = mudando { ops.renomear(caminho, novoNome) }
    override fun mover(caminho: Caminho, novaPasta: Caminho) = mudando { ops.mover(caminho, novaPasta) }
    override fun excluirArquivo(caminho: Caminho) = mudando { ops.excluirArquivo(caminho) }

    /** Para quando algo foi gravado por outro caminho. */
    fun esquecer() = pastas.clear()

    private fun conteudo(pasta: Caminho): Map<Caminho, EntradaArquivo> = pastas[pasta] ?: run {
        antesDeLer()
        ops.listar(pasta).associateBy { it.caminho }.also { pastas[pasta] = it }
    }

    private inline fun mudando(acao: () -> Unit) = try { acao() } finally { esquecer() }

    private fun doSistema(caminho: Caminho) = !caminho.ehRaiz && caminho.partes.first() == Estrutura.SISTEMA.nome
}

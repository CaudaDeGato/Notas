package com.experimentoslcs.wikilocal.arquivos

import java.io.IOException
import java.io.OutputStream
import java.security.DigestOutputStream

/** O que precisa ser verdade no disco para a gravação poder acontecer. */
sealed interface Precondicao {
    /** O arquivo ainda não pode existir. */
    data object NaoExiste : Precondicao

    /** O arquivo precisa estar igual a quando foi lido; protege edições feitas fora do app. */
    data class SemMudancaDesde(val sha256: String) : Precondicao
}

class MudouForaDoApp(val caminho: CaminhoWiki) :
    IOException("O arquivo mudou fora do app desde a leitura: $caminho")

class GravacaoNaoConfere(caminho: CaminhoWiki) :
    IOException("O conteúdo relido do disco não confere com o que foi gravado: $caminho")

enum class ResultadoRecuperacao {
    /** Não havia gravação interrompida. */
    NADA_A_FAZER,

    /** A gravação foi interrompida antes de trocar o arquivo; o original continua valendo. */
    MANTEVE_ORIGINAL,

    /** O conteúdo novo já estava conferido; a troca foi concluída. */
    CONCLUIU_TROCA,

    /** O original havia saído do lugar e voltou. */
    RESTAUROU_ORIGINAL,

    /** Não dá para decidir sem risco de perda. Nada foi apagado. */
    REQUER_ATENCAO,
}

/**
 * Substituição segura de arquivos.
 *
 * O SAF não oferece "renomear por cima": ao colidir, o provedor cria `nota (1).md`. Por isso a troca é
 * feita em passos, e qualquer interrupção deixa um estado que [recuperar] sabe resolver:
 *
 * 1. grava `X.wiki-novo.tmp`, relê e confere o SHA-256;
 * 2. renomeia `X` para `X.wiki-antigo.tmp`;
 * 3. renomeia `X.wiki-novo.tmp` para `X`;
 * 4. exclui `X.wiki-antigo.tmp`.
 */
class EscritaAtomica(private val ops: OperacoesArquivo) {

    /** Grava e devolve o SHA-256 do novo conteúdo. */
    @Synchronized
    fun gravar(
        caminho: CaminhoWiki, precondicao: Precondicao,
        /** Conferência extra do arquivo pronto, ainda com nome temporário. Lançar uma exceção cancela a gravação. */
        validar: (CaminhoWiki) -> Unit = {},
        escrever: (OutputStream) -> Unit,
    ): String {
        require(!caminho.ehRaiz && !ehTemporario(caminho.nome)) { "Destino inválido: $caminho" }
        if (recuperar(caminho) == ResultadoRecuperacao.REQUER_ATENCAO) {
            throw IOException("Há uma gravação anterior interrompida que precisa de atenção: $caminho")
        }
        conferir(caminho, precondicao)
        ops.criarPasta(caminho.pai)

        val novo = caminho.irmao(caminho.nome + SUFIXO_NOVO)
        val antigo = caminho.irmao(caminho.nome + SUFIXO_ANTIGO)
        val resumo = novoSha256()
        val esperado: String
        try {
            ops.criar(novo) { saida ->
                val medida = DigestOutputStream(saida, resumo)
                escrever(medida)
                medida.flush()
            }
            esperado = resumo.emHex()
            if (ops.sha256(novo) != esperado) throw GravacaoNaoConfere(caminho)
            validar(novo)
            // A escrita pode ter demorado: confere de novo logo antes da troca.
            conferir(caminho, precondicao)
        } catch (erro: Exception) {
            tentar(erro) { if (ops.info(novo) != null) ops.excluirArquivo(novo) }
            throw erro
        }

        val substitui = ops.info(caminho) != null
        if (substitui) ops.renomear(caminho, antigo.nome)
        try {
            ops.renomear(novo, caminho.nome)
        } catch (erro: Exception) {
            if (substitui) tentar(erro) { ops.renomear(antigo, caminho.nome) }
            throw erro
        }
        // O conteúdo novo já está no lugar. Se a limpeza falhar, a próxima recuperação a refaz.
        if (substitui) runCatching { ops.excluirArquivo(antigo) }
        return esperado
    }

    fun gravarTexto(caminho: CaminhoWiki, texto: String, precondicao: Precondicao): String =
        gravar(caminho, precondicao) { it.write(texto.toByteArray(Charsets.UTF_8)) }

    /** Resolve uma gravação interrompida de [caminho], se houver. */
    @Synchronized
    fun recuperar(caminho: CaminhoWiki): ResultadoRecuperacao {
        val novo = caminho.irmao(caminho.nome + SUFIXO_NOVO)
        val antigo = caminho.irmao(caminho.nome + SUFIXO_ANTIGO)
        val temNovo = ops.info(novo) != null
        val temAntigo = ops.info(antigo) != null
        if (!temNovo && !temAntigo) return ResultadoRecuperacao.NADA_A_FAZER
        val temDestino = ops.info(caminho) != null

        return when {
            // Parou no passo 1: o novo pode estar pela metade.
            temDestino && temNovo && !temAntigo -> {
                ops.excluirArquivo(novo)
                ResultadoRecuperacao.MANTEVE_ORIGINAL
            }
            // Parou entre os passos 2 e 3: o novo já tinha sido conferido.
            !temDestino && temNovo && temAntigo -> {
                ops.renomear(novo, caminho.nome)
                ops.excluirArquivo(antigo)
                ResultadoRecuperacao.CONCLUIU_TROCA
            }
            // Parou entre os passos 3 e 4.
            temDestino && !temNovo && temAntigo -> {
                ops.excluirArquivo(antigo)
                ResultadoRecuperacao.CONCLUIU_TROCA
            }
            !temDestino && !temNovo && temAntigo -> {
                ops.renomear(antigo, caminho.nome)
                ResultadoRecuperacao.RESTAUROU_ORIGINAL
            }
            // Arquivo novo que pode estar incompleto, ou alguém recriou o destino por fora.
            else -> ResultadoRecuperacao.REQUER_ATENCAO
        }
    }

    /** Recupera tudo o que ficou pendente em uma pasta (sem descer nas subpastas). */
    fun recuperarPasta(pasta: CaminhoWiki): Map<CaminhoWiki, ResultadoRecuperacao> =
        ops.listar(pasta)
            .filter { !it.ehPasta && ehTemporario(it.caminho.nome) }
            .map { it.caminho.irmao(nomeOriginal(it.caminho.nome)) }
            .distinct()
            .associateWith(::recuperar)

    private fun conferir(caminho: CaminhoWiki, precondicao: Precondicao) {
        val existe = ops.info(caminho) != null
        when (precondicao) {
            Precondicao.NaoExiste -> if (existe) throw ArquivoJaExiste(caminho)
            is Precondicao.SemMudancaDesde ->
                if (!existe || ops.sha256(caminho) != precondicao.sha256) throw MudouForaDoApp(caminho)
        }
    }

    private inline fun tentar(principal: Exception, acao: () -> Unit) {
        try {
            acao()
        } catch (secundario: Exception) {
            principal.addSuppressed(secundario)
        }
    }

    companion object {
        const val SUFIXO_NOVO = ".wiki-novo.tmp"
        const val SUFIXO_ANTIGO = ".wiki-antigo.tmp"

        /** Só reconhece os temporários do app; um `.tmp` do usuário é um arquivo comum. */
        fun ehTemporario(nome: String): Boolean = nome.endsWith(SUFIXO_NOVO) || nome.endsWith(SUFIXO_ANTIGO)

        private fun nomeOriginal(nome: String) = nome.removeSuffix(SUFIXO_NOVO).removeSuffix(SUFIXO_ANTIGO)
    }
}

package com.experimentoslcs.wikilocal

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.lerTexto
import com.experimentoslcs.wikilocal.editorreader.Detalhes
import com.experimentoslcs.wikilocal.indexgraph.Frontmatter
import com.experimentoslcs.wikilocal.indexgraph.IdEstavel
import com.experimentoslcs.wikilocal.indexgraph.campos
import java.time.Clock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/** Como a nota era antes de ser salva em [quando]. */
data class Versao(val caminho: CaminhoWiki, val quando: LocalDateTime, val titulo: String, val corpo: String, val detalhes: Detalhes)

/**
 * As últimas versões de cada nota, em `_sistema/versoes/<id>/`. Cada uma é um Markdown comum, legível sem o app.
 * A pasta leva o ID, então as versões acompanham a nota quando ela muda de nome ou de lugar.
 */
class Versoes(private val ops: OperacoesArquivo, private val escrita: EscritaAtomica, private val relogio: Clock = Clock.systemDefaultZone()) {
    /** Da mais nova para a mais antiga. */
    fun listar(id: IdEstavel): List<Versao> = arquivos(id).map { (caminho, quando) ->
        val lido = Frontmatter.ler(ops.lerTexto(caminho))
        Versao(caminho, quando, lido.texto("titulo").orEmpty(), lido.corpo, Detalhes(lido.texto("tipo"), lido.campos(), lido.lista("tags")))
    }

    /** Guarda o que a nota era e exclui o que passar de [MAXIMO]. */
    fun guardar(id: IdEstavel, titulo: String, corpo: String, detalhes: Detalhes) {
        var conteudo = Frontmatter.ler("").com("titulo", titulo)
        detalhes.tipo?.let { conteudo = conteudo.com("tipo", it) }
        if (detalhes.tags.isNotEmpty()) conteudo = conteudo.comLista("tags", detalhes.tags)
        detalhes.campos.filter { cabe(it.key, it.value) }.forEach { (chave, valor) -> conteudo = conteudo.com(chave, valor) }
        val texto = conteudo.comCorpo(corpo).toString()

        val pasta = EstruturaWiki.VERSOES / id.texto
        ops.criarPasta(pasta)
        escrita.recuperarPasta(pasta)
        if (arquivos(id).firstOrNull()?.let { ops.lerTexto(it.first) } == texto) return
        val agora = LocalDateTime.now(relogio).truncatedTo(ChronoUnit.MILLIS)
        val livre = generateSequence(agora) { it.plus(1, ChronoUnit.MILLIS) }.map { pasta / "${NOME.format(it)}.md" }.first { ops.info(it) == null }
        escrita.gravarTexto(livre, texto, Precondicao.NaoExiste)
        arquivos(id).drop(MAXIMO).forEach { ops.excluirArquivo(it.first) }
    }

    fun excluir(versao: Versao) = ops.excluirArquivo(versao.caminho)

    /** Só o que tem nome de versão: um arquivo posto na pasta por outra pessoa nunca é excluído. */
    private fun arquivos(id: IdEstavel): List<Pair<CaminhoWiki, LocalDateTime>> = ops.listar(EstruturaWiki.VERSOES / id.texto).mapNotNull {
        if (it.ehPasta || it.caminho.extensao != "md") return@mapNotNull null
        try { it.caminho to LocalDateTime.parse(it.caminho.nome.removeSuffix(".md"), NOME) } catch (_: DateTimeParseException) { null }
    }.sortedByDescending { it.second }

    companion object {
        const val MAXIMO = 5
        private val NOME = DateTimeFormatter.ofPattern("uuuu-MM-dd--HH-mm-ss-SSS")

        /** Falso para um campo do `meta.json` que o cabeçalho de uma nota não consegue guardar igual. */
        fun cabe(chave: String, valor: String): Boolean = try {
            Frontmatter.ler(Frontmatter.ler("").com(chave, valor).toString()).campos() == mapOf(chave to valor)
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}

package com.experimentoslcs.wikilocal.captureocr

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.lerBytes
import com.experimentoslcs.wikilocal.arquivos.lerTexto
import com.experimentoslcs.wikilocal.arquivos.sha256
import com.experimentoslcs.wikilocal.indexgraph.Frontmatter
import com.experimentoslcs.wikilocal.indexgraph.LeitorDaWiki
import com.experimentoslcs.wikilocal.indexgraph.LeituraMeta
import com.experimentoslcs.wikilocal.indexgraph.MetaJson
import com.experimentoslcs.wikilocal.indexgraph.Montagem
import com.experimentoslcs.wikilocal.indexgraph.paraNotaSolta
import java.io.IOException

/**
 * Até a versão 0.10.1, "Mover para itens" dava uma pasta até a uma nota só de texto, e não havia volta. Aqui essas pastas
 * voltam a ser notas soltas em `notas/`. A pasta vai inteira para `_sistema/migracao/`, e só a nota sai de lá: uma
 * interrupção em qualquer ponto é retomada na chamada seguinte.
 */
class ItensSemArquivos(private val ops: OperacoesArquivo, private val escrita: EscritaAtomica) {

    /** Devolve se terminou. O documento de [emUso] espera uma próxima vez. */
    fun corrigir(emUso: Set<CaminhoWiki> = emptySet()): Boolean {
        var terminou = true
        fun tentar(acao: () -> Unit) = try { acao() } catch (_: IOException) { terminou = false }

        ops.listar(EstruturaWiki.MIGRACAO).filter { it.ehPasta }.forEach { tentar { soltar(it.caminho) } }
        val pastas = ops.listar(EstruturaWiki.ITENS).filter { it.ehPasta }.map { it.caminho }.filter(::soTemTexto)
        if (pastas.isEmpty()) return terminou
        // Duas versões do mesmo documento são resolvidas pela pessoa, em Pendências.
        val repetidos = LeitorDaWiki(ops).ler().documentos.groupBy { it.id }.filterValues { it.size > 1 }.values.flatten().map { it.caminho }.toSet()
        pastas.filter { it !in repetidos }.forEach { pasta ->
            if (emUso.any { it.dentroDe(pasta) }) terminou = false
            else tentar {
                if (textoSolto(pasta) != null) {
                    ops.criarPasta(EstruturaWiki.MIGRACAO)
                    soltar(ops.moverComNomeLivre(pasta, EstruturaWiki.MIGRACAO))
                }
            }
        }
        return terminou
    }

    private fun soTemTexto(pasta: CaminhoWiki): Boolean = ops.listar(pasta).let { conteudo ->
        conteudo.none { it.ehPasta } && conteudo.map { it.caminho.nome }.toSet() == setOf(EstruturaWiki.NOTA, EstruturaWiki.META)
    }

    /** Leva a nota de uma pasta já em `_sistema/migracao/` para `notas/`. Ficam lá o `meta.json` e uma cópia do texto de antes. */
    private fun soltar(pasta: CaminhoWiki) {
        val copia = pasta / COPIA
        // Uma cópia pela metade não tem nada que não esteja na nota; a recuperação comum esperaria por alguém.
        val incompleta = pasta / (COPIA + EscritaAtomica.SUFIXO_NOVO)
        if (ops.info(incompleta) != null && ops.info(copia) == null) ops.excluirArquivo(incompleta)
        escrita.recuperarPasta(pasta)
        val nota = pasta / EstruturaWiki.NOTA
        if (ops.info(nota) != null) {
            val bytes = ops.lerBytes(nota)
            // Se a cópia já é diferente, o cabeçalho foi completado antes da interrupção.
            if (ops.info(copia) == null || ops.lerBytes(copia).contentEquals(bytes)) {
                val novo = (textoSolto(pasta) ?: throw IOException("Não foi possível ler: $pasta")).toByteArray(Charsets.UTF_8)
                if (ops.info(copia) == null) escrita.gravar(copia, Precondicao.NaoExiste) { it.write(bytes) }
                // Sem o que mudar, o arquivo fica como está e mantém a data.
                if (!novo.contentEquals(bytes)) escrita.gravar(nota, Precondicao.SemMudancaDesde(bytes.sha256())) { it.write(novo) }
            }
            if ("${pasta.nome}.md" != nota.nome) ops.renomear(nota, "${pasta.nome}.md")
        }
        ops.listar(pasta).firstOrNull { !it.ehPasta && it.caminho.extensao == "md" }?.let { ops.moverComNomeLivre(it.caminho, EstruturaWiki.NOTAS) }
    }

    /** O arquivo da nota sem depender da pasta, ou nulo se alguma coisa se perderia. */
    private fun textoSolto(pasta: CaminhoWiki): String? {
        val nota = pasta / EstruturaWiki.NOTA
        val arquivoMeta = pasta / EstruturaWiki.META
        val bytes = ops.lerBytes(nota)
        val texto = bytes.toString(Charsets.UTF_8)
        if (!texto.toByteArray(Charsets.UTF_8).contentEquals(bytes)) return null
        val meta = (MetaJson.ler(ops.lerTexto(arquivoMeta)) as? LeituraMeta.Valida)?.takeIf { it.avisos.isEmpty() }?.meta ?: return null
        val notaMaisNova = (ops.info(nota)?.modificadoEmMs ?: 0) > (ops.info(arquivoMeta)?.modificadoEmMs ?: 0)
        val lida = Frontmatter.ler(texto)
        val cabecalho = meta.paraNotaSolta(lida, notaMaisNova) ?: return null
        // Os endereços relativos foram escritos para uma pasta de `itens/`.
        val origem = EstruturaWiki.ITENS / pasta.nome
        if (Montagem.citados(cabecalho.corpo, origem).any { it.dentroDe(origem) }) return null
        val corpo = Montagem.mudarDePasta(lida.corpo, origem, EstruturaWiki.NOTAS)
        // Remontar o arquivo pode trocar as quebras de linha do cabeçalho; sem mudança, vale o texto lido.
        return if (cabecalho === lida && corpo == lida.corpo) texto else cabecalho.comCorpo(corpo).toString()
    }

    private fun CaminhoWiki.dentroDe(pasta: CaminhoWiki) = texto.startsWith(pasta.texto + "/")

    private companion object {
        const val COPIA = "nota.antes.txt"
    }
}

/** Move para [destino] sem substituir nada: se o nome já existir lá, ganha um número. */
internal fun OperacoesArquivo.moverComNomeLivre(origem: CaminhoWiki, destino: CaminhoWiki): CaminhoWiki {
    val ehPasta = info(origem)?.ehPasta ?: throw IOException("Não encontrado: $origem")
    val base = if (ehPasta) origem.nome else origem.nome.substringBeforeLast('.')
    val extensao = origem.nome.removePrefix(base)
    val nome = generateSequence(1) { it + 1 }.map { if (it == 1) origem.nome else "$base--$it$extensao" }
        // O nome precisa estar livre nos dois lados, porque a troca de nome acontece antes de mover.
        .first { info(destino / it) == null && (it == origem.nome || info(origem.irmao(it)) == null) }
    if (nome != origem.nome) renomear(origem, nome)
    mover(origem.irmao(nome), destino)
    return destino / nome
}

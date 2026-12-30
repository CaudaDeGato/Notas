package com.experimentoslcs.wikilocal.captureocr

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.lerTexto
import com.experimentoslcs.wikilocal.arquivos.sha256
import com.experimentoslcs.wikilocal.indexgraph.TextoPorArquivo

/**
 * `derivados/ocr.txt`: um bloco `=== arquivo ===` por original. A fila de OCR não é guardada em lugar nenhum:
 * o que falta fazer é a diferença entre os originais da pasta e os blocos deste arquivo.
 */
class TextoExtraido(private val ops: OperacoesArquivo, private val escrita: EscritaAtomica) {
    fun ler(pasta: CaminhoWiki): Map<String, String> {
        val caminho = caminhoEm(pasta)
        return if (ops.info(caminho) == null) emptyMap() else TextoPorArquivo.separar(ops.lerTexto(caminho))
    }

    fun faltam(pasta: CaminhoWiki, originais: List<String>): List<String> {
        val candidatos = originais.filter { Itens.ehImagem(it) || Itens.ehPdf(it) }
        if (candidatos.isEmpty()) return emptyList()
        val feitos = ler(pasta).keys
        return candidatos.filter { it !in feitos }
    }

    fun acrescentar(pasta: CaminhoWiki, original: String, texto: String) {
        val caminho = caminhoEm(pasta)
        val atual = if (ops.info(caminho) == null) null else ops.lerTexto(caminho)
        // Uma linha do texto extraído não pode parecer o início de outro bloco.
        val limpo = texto.trim().lineSequence().joinToString("\n") { if (TextoPorArquivo.BLOCO.matches(it)) " $it" else it }.ifEmpty { SEM_TEXTO }
        val novo = (atual?.trimEnd()?.plus("\n\n") ?: "") + "=== $original ===\n$limpo\n"
        val condicao = atual?.let { Precondicao.SemMudancaDesde(it.toByteArray(Charsets.UTF_8).sha256()) } ?: Precondicao.NaoExiste
        escrita.gravarTexto(caminho, novo, condicao)
    }

    private fun caminhoEm(pasta: CaminhoWiki) = pasta / EstruturaWiki.DERIVADOS / EstruturaWiki.TEXTO_EXTRAIDO

    companion object {
        const val SEM_TEXTO = "(nenhum texto encontrado)"
    }
}

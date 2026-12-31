package com.notas.offline.captureocr

import com.notas.offline.arquivos.CaminhoWiki
import com.notas.offline.arquivos.EscritaAtomica
import com.notas.offline.arquivos.EstruturaWiki
import com.notas.offline.arquivos.OperacoesArquivo
import com.notas.offline.arquivos.Precondicao
import com.notas.offline.arquivos.lerTexto
import com.notas.offline.arquivos.sha256
import com.notas.offline.indexgraph.TextoPorArquivo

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

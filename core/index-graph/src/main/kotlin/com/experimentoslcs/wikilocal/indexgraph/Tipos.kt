package com.experimentoslcs.wikilocal.indexgraph

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Como o app mostra um arquivo. [OUTRO] só abre em outro aplicativo. */
enum class TipoDeArquivo {
    IMAGEM, VIDEO, AUDIO, PDF, TABELA, TEXTO, OUTRO;

    /** O conteúdo pode ser lido como texto e entra na busca. */
    val temTexto: Boolean get() = this == TABELA || this == TEXTO

    companion object {
        private val POR_EXTENSAO: Map<String, TipoDeArquivo> = buildMap {
            fun por(tipo: TipoDeArquivo, extensoes: String) = extensoes.split(' ').forEach { put(it, tipo) }
            por(IMAGEM, "jpg jpeg png webp gif bmp heic heif avif")
            por(VIDEO, "mp4 m4v mov webm mkv 3gp avi")
            por(AUDIO, "mp3 m4a aac ogg oga opus wav flac amr")
            por(PDF, "pdf")
            por(TABELA, "csv tsv")
            por(TEXTO, "md markdown txt json jsonl xml svg yaml yml toml ini cfg conf properties log srt vtt html htm css js mjs jsx ts tsx kt kts java py rb php go rs c h cpp hpp cs swift dart lua r sql sh bash bat ps1 gradle tex diff patch")
        }

        fun de(nome: String): TipoDeArquivo = POR_EXTENSAO[nome.substringAfterLast('.', "").lowercase()] ?: OUTRO
    }
}

object ConteudoDeTexto {
    /** Do conteúdo de cada arquivo, só o começo entra na busca, para o índice caber na memória. */
    const val LIMITE_NA_BUSCA = 256 * 1024

    /** UTF-8 ou UTF-16; o que não for vira Windows-1252, que é como o Excel em português salva CSV. */
    fun decodificar(bytes: ByteArray): String {
        fun comeca(vararg marca: Int) = bytes.size >= marca.size && marca.indices.all { bytes[it] == marca[it].toByte() }
        if (comeca(0xFF, 0xFE)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (comeca(0xFE, 0xFF)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        val inicio = if (comeca(0xEF, 0xBB, 0xBF)) 3 else 0
        val saida = CharBuffer.allocate(bytes.size)
        // Sem avisar o fim da entrada, uma letra cortada pelo limite de leitura não conta como erro.
        val leitura = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, inicio, bytes.size - inicio), saida, false)
        return if (leitura.isError) String(bytes, Charset.forName("windows-1252")) else saida.flip().toString()
    }

    /** JSON de uma linha só fica ilegível na tela; indentado, dá para ler. Outros textos voltam como vieram. */
    fun formatarJson(texto: String): String {
        if (texto.lineSequence().none { it.length > 300 }) return texto
        return try {
            BONITO.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(texto))
        } catch (_: SerializationException) {
            texto
        }
    }

    /** Linhas de um CSV. O separador é o que mais aparece na primeira linha, fora das aspas. */
    fun lerTabela(texto: String): List<List<String>> {
        val separador = separadorDe(texto)
        val linhas = mutableListOf<List<String>>()
        var linha = mutableListOf<String>()
        val celula = StringBuilder()
        var entreAspas = false
        fun fecharCelula() { linha += celula.toString(); celula.clear() }
        fun fecharLinha() {
            fecharCelula()
            if (linha.size > 1 || linha[0].isNotBlank()) linhas += linha
            linha = mutableListOf()
        }
        var i = 0
        while (i < texto.length) {
            val c = texto[i]
            when {
                entreAspas && c == '"' && texto.getOrNull(i + 1) == '"' -> { celula.append('"'); i++ }
                entreAspas && c == '"' -> entreAspas = false
                entreAspas -> celula.append(c)
                c == '"' && celula.isEmpty() -> entreAspas = true
                c == separador -> fecharCelula()
                c == '\n' -> fecharLinha()
                c == '\r' -> if (texto.getOrNull(i + 1) != '\n') fecharLinha()
                else -> celula.append(c)
            }
            i++
        }
        if (celula.isNotEmpty() || linha.isNotEmpty()) fecharLinha()
        return linhas
    }

    private fun separadorDe(texto: String): Char {
        val vezes = intArrayOf(0, 0, 0)
        var entreAspas = false
        for (c in texto) {
            if (c == '"') entreAspas = !entreAspas
            else if (!entreAspas && c == '\n' && vezes.any { it > 0 }) break
            else if (!entreAspas) SEPARADORES.indexOf(c).let { if (it >= 0) vezes[it]++ }
        }
        return SEPARADORES[vezes.indices.maxBy { vezes[it] }]
    }

    private const val SEPARADORES = ",;\t"
    private val BONITO = Json { prettyPrint = true }
}

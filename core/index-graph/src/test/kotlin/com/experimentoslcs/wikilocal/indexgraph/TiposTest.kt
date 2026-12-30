package com.experimentoslcs.wikilocal.indexgraph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TiposTest {
    @Test fun `tipo vem da extensao`() {
        assertEquals(TipoDeArquivo.IMAGEM, TipoDeArquivo.de("Foto.HEIC"))
        assertEquals(TipoDeArquivo.AUDIO, TipoDeArquivo.de("a.b.flac"))
        assertEquals(TipoDeArquivo.TABELA, TipoDeArquivo.de("gastos.csv"))
        assertEquals(TipoDeArquivo.OUTRO, TipoDeArquivo.de("sem extensao"))
        assertEquals(TipoDeArquivo.OUTRO, TipoDeArquivo.de("pdf"))
    }

    @Test fun `tabela com aspas, quebra na celula e separador do excel`() {
        assertEquals(
            listOf(listOf("Item", "Preço"), listOf("Pão; francês", "1,50"), listOf("diz \"oi\"\nduas linhas", ""), listOf("fim", "2")),
            ConteudoDeTexto.lerTabela("Item;Preço\r\n\"Pão; francês\";1,50\r\n\"diz \"\"oi\"\"\nduas linhas\";\r\n\r\nfim;2"),
        )
        assertEquals(listOf(listOf("a", "b;c"), listOf("1", "2")), ConteudoDeTexto.lerTabela("a,b;c\n1,2\n"))
        assertEquals(listOf(listOf("a", "b")), ConteudoDeTexto.lerTabela("a\tb"))
        assertEquals(emptyList(), ConteudoDeTexto.lerTabela(""))
    }

    @Test fun `acentos em utf-8, excel e arquivo cortado no meio da letra`() {
        val utf = "maçã".toByteArray()
        assertEquals("maçã", ConteudoDeTexto.decodificar(utf))
        assertEquals("maç", ConteudoDeTexto.decodificar(utf.copyOf(utf.size - 1)))
        assertEquals("maçã", ConteudoDeTexto.decodificar("maçã".toByteArray(charset("windows-1252"))))
        assertEquals("maçã", ConteudoDeTexto.decodificar(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + utf))
        assertEquals("ab", ConteudoDeTexto.decodificar(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "ab".toByteArray(Charsets.UTF_16LE)))
    }

    @Test fun `json de uma linha e indentado, o resto nao muda`() {
        val json = "{\"a\":[" + (1..200).joinToString(",") + "]}"
        assertTrue(ConteudoDeTexto.formatarJson(json).lines().size > 200)
        assertEquals("{\"a\":1}", ConteudoDeTexto.formatarJson("{\"a\":1}"))
        val quebrado = json.dropLast(1)
        assertEquals(quebrado, ConteudoDeTexto.formatarJson(quebrado))
    }
}

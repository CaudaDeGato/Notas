package com.notas.offline.arquivos

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FotografiaTest {
    @TempDir lateinit var raiz: File

    @Test fun `lista cada pasta uma vez, menos a do sistema`() {
        File(raiz, "itens/bolo").mkdirs()
        File(raiz, "_sistema").mkdirs()
        File(raiz, "itens/bolo/nota.md").writeText("oi")
        val disco = ArquivosEmDisco(raiz)
        val listadas = mutableListOf<String>()
        var parar = false
        val foto = Fotografia(object : OperacoesArquivo by disco {
            override fun listar(pasta: Caminho) = disco.listar(pasta).also { listadas += pasta.texto }
        }) { if (parar) throw IllegalStateException("parou") }

        val nota = Estrutura.ITENS / "bolo" / "nota.md"
        assertEquals(2L, foto.info(nota)?.tamanho)
        assertEquals(listOf(nota), foto.listar(nota.pai).map { it.caminho })
        assertNull(foto.info(nota.irmao("outra.md")))
        assertEquals(listOf("itens/bolo"), listadas)

        foto.criar(nota.irmao("outra.md")) { it.write(1) }
        assertNotNull(foto.info(nota.irmao("outra.md")))

        parar = true
        foto.listar(nota.pai)
        foto.listar(Estrutura.SISTEMA)
        foto.listar(Estrutura.SISTEMA)
        assertEquals(listOf("itens/bolo", "itens/bolo", "_sistema", "_sistema"), listadas)
        assertFailsWith<IllegalStateException> { foto.listar(Estrutura.ITENS) }
        assertFailsWith<IllegalStateException> { foto.abrirLeitura(nota) }
    }
}

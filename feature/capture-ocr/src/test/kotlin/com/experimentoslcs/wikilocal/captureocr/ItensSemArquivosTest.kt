package com.experimentoslcs.wikilocal.captureocr

import com.experimentoslcs.wikilocal.arquivos.ArquivosEmDisco
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.indexgraph.LeitorDaWiki
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.OutputStream

class ItensSemArquivosTest {
    @get:Rule val tmp = TemporaryFolder()
    private val raiz get() = tmp.root
    private val disco by lazy { ArquivosEmDisco(raiz) }
    private fun corretor(ops: OperacoesArquivo = disco) = ItensSemArquivos(ops, EscritaAtomica(ops))

    @Before fun preparar() = EstruturaWiki.garantir(disco)

    private fun item(nome: String, nota: String, meta: String) = File(raiz, "itens/$nome").apply { mkdirs() }.also {
        File(it, "nota.md").writeText(nota)
        File(it, "meta.json").writeText(meta)
    }
    private fun ler(caminho: String) = File(raiz, caminho).readText()
    private fun documentos() = LeitorDaWiki(disco).ler().also { assertEquals(emptyList<Any>(), it.problemas) }.documentos

    private fun itemEditado() = item(
        "bolo", "---\ncor: azul\n---\n![x](../../notas/bolo.jpg) e [y](../forno/nota.md)",
        """{"id":"itm_bolo1","titulo":"Bolo: o \"melhor\"","tipo":"receita","criado_em":"2026-01-02T10:00:00-03:00","tags":["doce","de festa"],"campos":{"porcoes":4,"cor":"verde"},"privado":true}""",
    ).also {
        File(it, "nota.md").setLastModified(1_000_000)
        File(it, "meta.json").setLastModified(2_000_000)
    }

    private fun conferirEditado() {
        val doc = documentos().single()
        assertEquals("notas/bolo.md", doc.caminho.texto)
        assertEquals(listOf("itm_bolo1", "Bolo: o \"melhor\"", "receita"), listOf(doc.id!!.texto, doc.titulo, doc.tipo))
        assertEquals(listOf("doce", "de festa"), doc.tags)
        assertEquals(mapOf("porcoes" to "4", "cor" to "verde"), doc.campos)
        assertEquals("![x](bolo.jpg) e [y](../itens/forno/nota.md)", doc.texto)
        assertTrue("privado: true" in ler("notas/bolo.md") && "criado_em: 2026-01-02T10:00-03:00" in ler("notas/bolo.md"))
        assertEquals(setOf("meta.json", "nota.antes.txt"), File(raiz, "_sistema/migracao/bolo").list()!!.toSet())
        assertTrue(ler("_sistema/migracao/bolo/nota.antes.txt").startsWith("---\ncor: azul"))
        assertEquals(0, File(raiz, "itens").list()!!.size)
    }

    @Test fun `o que so existe no meta json vai para o cabecalho`() {
        itemEditado()
        assertTrue(corretor().corrigir())
        conferirEditado()
        assertTrue(corretor().corrigir())
        conferirEditado()
    }

    @Test fun `nota completa nao e regravada nem substitui outra com o mesmo nome`() {
        val texto = "---\nid: itm_ideia1\ntags: [x]\n---\n# Ideia\ncorpo\r\n"
        File(item("ideia", texto, """{"id":"itm_ideia1","titulo":"Ideia","tags":["x"],"criado_em":"2026-01-02T10:00:00-03:00","campos":{}}"""), "nota.md").setLastModified(1_000_000)
        File(raiz, "notas/ideia.md").writeText("outra")
        assertTrue(corretor().corrigir())
        assertEquals("outra", ler("notas/ideia.md"))
        assertEquals(texto, ler("notas/ideia--2.md"))
        assertEquals(1_000_000, File(raiz, "notas/ideia--2.md").lastModified())
    }

    @Test fun `pasta com arquivos, dados que nao cabem ou duas versoes nao e tocada`() {
        val simples = """{"id":"itm_%s","titulo":"T"}"""
        File(item("com-foto", "a", simples.format("item1")), "foto.jpg").writeText("x")
        File(item("com-derivados", "a", simples.format("item2")), "derivados").mkdir()
        item("anexo-sumiu", "a", """{"id":"itm_item3","titulo":"T","anexos":[{"id":"att_sumiu1","arquivo":"a.pdf"}]}""")
        item("danificado", "a", "{")
        item("chave-nova", "a", """{"id":"itm_item4","titulo":"T","avaliacao":5}""")
        item("cita-vizinho", "![a](sumiu.jpg)", simples.format("item5"))
        item("dupla", "a", simples.format("item6"))
        item("dupla (1)", "b", simples.format("item6"))
        val antes = raiz.walk().filter { it.isFile }.associate { it.path to it.readText() }
        assertTrue(corretor().corrigir())
        assertEquals(antes, raiz.walk().filter { it.isFile }.associate { it.path to it.readText() })
    }

    @Test fun `nota em uso espera a proxima vez`() {
        itemEditado()
        assertFalse(corretor().corrigir(setOf(CaminhoWiki.de("itens/bolo/nota.md"))))
        assertTrue(File(raiz, "itens/bolo/nota.md").exists())
        assertTrue(corretor().corrigir())
        conferirEditado()
    }

    @Test fun `interrupcao em qualquer passo e retomada sem perder nem duplicar`() {
        var passo = 0
        while (true) {
            raiz.listFiles()!!.forEach { it.deleteRecursively() }
            preparar()
            itemEditado()
            val queda = Queda(disco, passo++)
            val terminou = corretor(queda).corrigir()
            if (!queda.caiu) break
            assertFalse("passo $passo", terminou)
            assertTrue("passo $passo", corretor().corrigir())
            conferirEditado()
        }
        assertTrue("passos: $passo", passo > 8)
    }

    /** Falha na mudança de número [em] e em todas as seguintes, como se o app tivesse sido encerrado. */
    private class Queda(private val disco: OperacoesArquivo, private val em: Int) : OperacoesArquivo by disco {
        private var feitas = 0
        val caiu get() = feitas > em
        private fun <T> mudar(acao: () -> T): T = if (feitas++ >= em) throw IOException("queda") else acao()
        override fun criar(caminho: CaminhoWiki, escrever: (OutputStream) -> Unit) = mudar { disco.criar(caminho, escrever) }
        override fun criarPasta(caminho: CaminhoWiki) = mudar { disco.criarPasta(caminho) }
        override fun renomear(caminho: CaminhoWiki, novoNome: String) = mudar { disco.renomear(caminho, novoNome) }
        override fun mover(caminho: CaminhoWiki, novaPasta: CaminhoWiki) = mudar { disco.mover(caminho, novaPasta) }
        override fun excluirArquivo(caminho: CaminhoWiki) = mudar { disco.excluirArquivo(caminho) }
    }
}

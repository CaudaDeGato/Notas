package com.experimentoslcs.wikilocal.captureocr

import com.experimentoslcs.wikilocal.arquivos.ArquivosEmDisco
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.indexgraph.Area
import com.experimentoslcs.wikilocal.indexgraph.LeitorDaWiki
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ItensTest {
    @get:Rule val tmp = TemporaryFolder()
    private val raiz get() = tmp.root
    private val ops by lazy { ArquivosEmDisco(raiz) }
    private val escrita by lazy { EscritaAtomica(ops) }
    private val itens by lazy { Itens(ops, escrita, Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.UTC)) }
    private fun foto(nome: String = "foto.jpg", vararg bytes: Byte = byteArrayOf(1, 2, 3)) = Entrada(nome) { bytes.inputStream() }
    private fun catalogo() = LeitorDaWiki(ops).ler()

    @Before fun preparar() = EstruturaWiki.garantir(ops)

    @Test fun `captura com foto cria pasta, original intacto e identidade`() {
        val nota = itens.criarComAnexos("Etiqueta da geladeira", "ver modelo", mapOf("origem_url" to "https://exemplo.com"), listOf(foto(), foto(bytes = byteArrayOf(9))))
        assertEquals("caixa-de-entrada/etiqueta-da-geladeira--2026-12-23/nota.md", nota.texto)
        val doc = catalogo().also { assertEquals(emptyList<Any>(), it.problemas) }.documentos.single()
        assertEquals("Etiqueta da geladeira", doc.titulo)
        assertEquals("https://exemplo.com", doc.campos["origem_url"])
        assertEquals(listOf("foto.jpg", "foto--2.jpg"), doc.anexos.map { it.arquivo })
        assertArrayEquals(byteArrayOf(1, 2, 3), File(raiz, nota.pai.texto + "/foto.jpg").readBytes())
        assertEquals("ver modelo\n\n![foto](foto.jpg)\n\n![foto--2](foto--2.jpg)\n", File(raiz, nota.texto).readText())
    }

    @Test fun `anexar a uma nota solta mantem id, texto e campos`() {
        File(raiz, "notas/bolo.md").writeText("---\nid: itm_bolo\ntitulo: Bolo\ntipo: receita\nporcoes: 4\ntags: [doce]\n---\ncorpo")
        val (nota, nomes) = itens.anexar(CaminhoWiki.de("notas/bolo.md"), listOf(foto("Minha foto.jpg")))
        assertEquals("itens/bolo/nota.md", nota.texto)
        assertEquals(listOf("Minha foto.jpg"), nomes)
        assertFalse(File(raiz, "notas/bolo.md").exists())
        val doc = catalogo().documentos.single()
        assertEquals(listOf("itm_bolo", "receita", "4", "doce"), listOf(doc.id!!.texto, doc.tipo, doc.campos["porcoes"], doc.tags.single()))
        assertTrue(File(raiz, nota.texto).readText().endsWith("corpo"))
        itens.anexar(nota, listOf(foto("nota.md")))
        assertEquals(listOf("Minha foto.jpg", "original-nota.md"), catalogo().documentos.single().anexos.map { it.arquivo })
    }

    @Test fun `triagem e lixeira nao sobrescrevem nem perdem o id`() {
        val primeira = itens.criarNota("Nota", "um")
        File(raiz, "notas/${primeira.nome}").writeText("já existe")
        val doc = catalogo().documentos.first { it.area == Area.CAIXA_DE_ENTRADA }
        val movida = itens.tirarDaEntrada(doc)
        assertEquals("notas/nota--2026-12-23--2.md", movida.texto)
        val emNotas = catalogo().documentos.first { it.id == doc.id }
        val item = itens.anexar(emNotas.nota!!, listOf(foto())).first
        assertEquals(doc.id, catalogo().documentos.first { it.nota == item }.id)
        assertEquals("lixeira/nota--2026-12-23--2", itens.paraLixeira(item.pai).texto)
        assertTrue(File(raiz, "lixeira/nota--2026-12-23--2/nota.md").readText().endsWith("um"))
        assertEquals("já existe", File(raiz, "notas/nota--2026-12-23.md").readText())
    }

    @Test fun `restaurar devolve cada coisa ao seu lugar, sem sobrescrever`() {
        val item = itens.criarComAnexos("Foto", "", emptyMap(), listOf(foto()))
        itens.paraLixeira(item.pai)
        File(raiz, "lixeira/bolo.md").writeText("# Bolo velho")
        File(raiz, "notas/bolo.md").writeText("# Bolo novo")
        File(raiz, "lixeira/solta.jpg").writeBytes(byteArrayOf(7))
        val destinos = LeitorDaWiki(ops).lerLixeira().associate { it.titulo to itens.restaurar(it).texto }
        assertEquals(mapOf("Foto" to "itens/foto--2026-12-23", "Bolo velho" to "notas/bolo--2.md", "Solta" to "caixa-de-entrada/solta.jpg"), destinos)
        assertEquals("# Bolo novo", File(raiz, "notas/bolo.md").readText())
    }

    @Test fun `marcar acrescenta a tag onde elas moram`() {
        File(raiz, "notas/a.md").writeText("---\nid: itm_aaaa\ntags: [um]\ncor: azul\n---\ncorpo")
        itens.criarComAnexos("Foto", "texto", emptyMap(), listOf(foto()))
        catalogo().documentos.forEach { itens.marcar(it, listOf("um", "dois")) }
        assertEquals("---\nid: itm_aaaa\ntags: [um, dois]\ncor: azul\n---\ncorpo", File(raiz, "notas/a.md").readText())
        val doc = catalogo().also { assertEquals(emptyList<Any>(), it.problemas) }.documentos.first { it.temPasta }
        assertEquals(listOf("um", "dois"), doc.tags)
        assertEquals(1, doc.anexos.size)
    }

    @Test fun `trocar e tirar tags sem mexer no resto`() {
        File(raiz, "notas/a.md").writeText("---\ntags: [um, dois, tres]\ncor: azul\n---\ncorpo")
        itens.criarComAnexos("Foto", "texto", emptyMap(), listOf(foto()))
        catalogo().documentos.forEach { itens.marcar(it, listOf("um")) }
        catalogo().documentos.forEach { itens.trocarTags(it, listOf("um", "tres"), "dois") }
        assertEquals("---\ntags: [dois]\ncor: azul\n---\ncorpo", File(raiz, "notas/a.md").readText())
        assertEquals(listOf(listOf("dois"), listOf("dois")), catalogo().documentos.map { it.tags })
        catalogo().documentos.forEach { itens.trocarTags(it, listOf("dois"), null) }
        assertEquals(listOf(emptyList<String>(), emptyList()), catalogo().documentos.map { it.tags })
    }

    @Test fun `arquivo solto vira item`() {
        File(raiz, "caixa-de-entrada/Nota fiscal (1).pdf").writeBytes(byteArrayOf(5))
        val nota = itens.adotar(CaminhoWiki.de("caixa-de-entrada/Nota fiscal (1).pdf"), "Nota fiscal")
        assertEquals("[Nota fiscal (1).pdf](<Nota fiscal (1).pdf>)\n", File(raiz, nota.texto).readText())
        assertEquals(listOf("Nota fiscal (1).pdf"), itens.anexosDe(nota.pai).map { it.caminho.nome })
    }

    @Test fun `ocr guarda um bloco por original e sabe o que falta`() {
        val pasta = CaminhoWiki.de("itens/x")
        ops.criarPasta(pasta)
        val texto = TextoExtraido(ops, escrita)
        val originais = listOf("a.jpg", "b.pdf", "c.mp4")
        assertEquals(listOf("a.jpg", "b.pdf"), texto.faltam(pasta, originais))
        texto.acrescentar(pasta, "a.jpg", "linha\n=== b.pdf ===\nfim")
        assertEquals(listOf("b.pdf"), texto.faltam(pasta, originais))
        texto.acrescentar(pasta, "b.pdf", " ")
        assertEquals(mapOf("a.jpg" to "linha\n === b.pdf ===\nfim", "b.pdf" to TextoExtraido.SEM_TEXTO), texto.ler(pasta))
    }

    @Test fun `nomes recebidos ficam validos no armazenamento`() {
        assertEquals("a-b.jpg", Itens.nomeSeguro("a:b.jpg"))
        assertEquals("arquivo", Itens.nomeSeguro(""))
        assertEquals("arquivo.jpg", Itens.nomeSeguro("../ .jpg").let { if (it == "jpg") "arquivo.jpg" else it })
        assertEquals("original-meta.json", Itens.nomeSeguro("meta.json"))
        assertTrue(Itens.nomeSeguro("x".repeat(300) + ".pdf").let { it.length < 100 && it.endsWith(".pdf") })
    }
}

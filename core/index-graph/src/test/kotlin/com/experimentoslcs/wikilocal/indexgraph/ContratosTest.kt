package com.experimentoslcs.wikilocal.indexgraph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.time.LocalDate

class ContratosTest {
    private val exemplo = """
        {
          "id": "itm_01j8x9k2m4n6p8q0r2s4t6v8w0",
          "tipo": "manual",
          "titulo": "Geladeira Brastemp Frost Free",
          "ultimo_nome_conhecido": "geladeira-brastemp--2026-03-10",
          "criado_em": "2026-03-10T14:20:00-03:00",
          "atualizado_em": "2026-12-20T09:00:00-03:00",
          "tags": ["cozinha", "garantia"],
          "privado": false,
          "campos": { "marca": "Brastemp", "garantia_ate": "2027-03-10", "porcoes": 4 },
          "do_futuro": { "x": [1, null] }
        }
    """.trimIndent()

    @Test fun `meta da especificacao vai e volta sem perder nada`() {
        val lida = assertIs<LeituraMeta.Valida>(MetaJson.ler(exemplo))
        assertEquals(emptyList(), lida.avisos)
        assertEquals("Brastemp", lida.meta.campo("marca"))
        assertEquals("4", lida.meta.campo("porcoes"))
        val json = kotlinx.serialization.json.Json
        assertEquals(json.parseToJsonElement(exemplo), json.parseToJsonElement(MetaJson.escrever(lida.meta)))
    }

    @Test fun `meta com problema nao derruba o app`() {
        assertIs<LeituraMeta.Invalida>(MetaJson.ler("{ \"id\": "))
        assertIs<LeituraMeta.Invalida>(MetaJson.ler("[]"))
        assertIs<LeituraMeta.Invalida>(MetaJson.ler("""{"titulo":"sem id"}"""))
        val lida = assertIs<LeituraMeta.Valida>(
            MetaJson.ler("""{"id":"itm_abcd","criado_em":"ontem","tags":"x","privado":"talvez","anexos":[{"id":"att_abcd"}]}"""),
        )
        assertEquals(3, lida.avisos.size)
        assertTrue("\"privado\": \"talvez\"" in MetaJson.escrever(lida.meta), "o app não usa privado, mas não pode mexer nele")
        assertTrue("privado" !in MetaJson.escrever(MetaItem(lida.meta.id, "Novo")))
    }

    @Test fun `links da especificacao`() {
        val texto = """
            [[itm_01j8x9k2m4n6p8q0r2s4t6v8w0|Manual Geladeira Brastemp#pag=14]]
            [[itm_01j8x9k2m4n6p8q0r2s4t6v8w0|Manual Geladeira Brastemp#sec=codigos-de-erro]]
            [[att_01j8x9k2m4n6p8q0r2s4t6v8w1|Video troca filtro#t=01m25s]]
        """.trimIndent()
        val links = LeitorLinks.encontrar(texto)
        assertEquals(listOf(Recorte.Pagina(14), Recorte.Secao("codigos-de-erro"), Recorte.Tempo(85)), links.map { it.recorte })
        assertEquals("Manual Geladeira Brastemp", links[0].rotulo)
        assertEquals(texto.lines(), links.map { it.paraTexto() })
        links.forEach { assertEquals(it.paraTexto(), texto.substring(it.posicao)) }
    }

    @Test fun `links fora do comum`() {
        fun um(texto: String) = LeitorLinks.encontrar(texto).single()
        assertEquals("Casa #2", um("[[itm_abcd|Casa #2]]").rotulo)
        assertEquals(Recorte.Ilegivel("pag=dez"), um("[[itm_abcd|x#pag=dez]]").recorte)
        assertEquals(Recorte.Ilegivel("t="), um("[[itm_abcd|x#t=]]").recorte)
        assertEquals(Recorte.Tempo(3723), um("[[att_abcd|x#t=1h02m03s]]").recorte)
        assertEquals(Recorte.Pagina(3), um("[[itm_abcd#pag=3]]").recorte)
        assertNull(um("[[Bolo de fubá]]").id)
    }

    @Test fun `links em codigo sao ignorados`() {
        val texto = "`[[itm_aaaa|a]]` e [[itm_bbbb|b]]\r\n```\n[[itm_cccc|c]]\n```\n[[itm_dddd|d]]"
        val links = LeitorLinks.encontrar(texto)
        assertEquals(listOf("itm_bbbb", "itm_dddd"), links.map { it.id?.texto })
        assertEquals("[[itm_dddd|d]]", texto.substring(links[1].posicao))
    }

    @Test fun `nomes com delimitador duplo`() {
        val nome = NomeArquivo.ler("geladeira-brastemp--2026-03-10")
        assertEquals("geladeira-brastemp", nome.base)
        assertEquals(LocalDate.of(2026, 3, 10), nome.data)
        assertNull(NomeArquivo.ler("x--2026-13-40").data)
        assertEquals("pao-de-queijo-da-vo--2026-12-20", NomeArquivo.novo("Pão de queijo da vó!", LocalDate.of(2026, 12, 20)).toString())
        assertEquals("sem-titulo--2026-12-20", NomeArquivo.novo("🍞", LocalDate.of(2026, 12, 20)).toString())
    }

    @Test fun `ids novos sao validos, unicos e ordenaveis`() {
        val a = IdEstavel.novoItem(1_000)
        val b = IdEstavel.novoItem(2_000_000)
        assertEquals(30, a.texto.length)
        assertEquals(a, IdEstavel.lerOuNulo(a.texto))
        assertTrue(a.texto < b.texto)
        assertNotEquals(IdEstavel.novoItem(1), IdEstavel.novoItem(1))
        assertNull(IdEstavel.lerOuNulo("itm_../x"))
    }

    @Test fun `frontmatter le e altera so o necessario`() {
        val texto = "---\ntitulo: \"Bolo: fubá\"\ntags: [doce, \"com, vírgula\"]\n# comentário\nlista:\n  - um\n  - dois\n---\n\n# Bolo\n"
        val lido = Frontmatter.ler(texto)
        assertEquals("Bolo: fubá", lido.texto("titulo"))
        assertEquals(listOf("doce", "com, vírgula"), lido.lista("tags"))
        assertEquals(listOf("um", "dois"), lido.lista("lista"))
        assertEquals(texto, lido.toString())
        val alterado = lido.com("lista", "a: b").com("id", "itm_abcd")
        assertEquals("a: b", Frontmatter.ler(alterado.toString()).texto("lista"))
        assertTrue("# comentário" in alterado.toString())
        assertEquals(lido.corpo, alterado.corpo)
    }

    @Test fun `texto sem frontmatter fica intacto`() {
        listOf("", "oi", "---\nsem fim", "\uFEFF# título\r\nx").forEach { assertEquals(it, Frontmatter.ler(it).toString()) }
        assertEquals("---\nid: itm_abcd\n---\noi", Frontmatter.ler("oi").com("id", "itm_abcd").toString())
    }
}

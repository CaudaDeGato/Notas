package com.experimentoslcs.wikilocal.syncreconcile

import com.experimentoslcs.wikilocal.arquivos.ArquivosEmDisco
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.MudouForaDoApp
import com.experimentoslcs.wikilocal.indexgraph.LeitorDaWiki
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReconciliadorTest {
    @TempDir lateinit var raiz: File
    private val ops by lazy { ArquivosEmDisco(raiz) }
    private val motor by lazy {
        Reconciliador(ops, EscritaAtomica(ops), Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.ofHours(-3)))
    }

    private fun arquivo(caminho: String) = File(raiz, caminho)
    private fun por(caminho: String, texto: String) = arquivo(caminho).run { parentFile.mkdirs(); writeText(texto) }
    private fun varrer() = motor.varrer(LeitorDaWiki(ops).ler())
    private fun mover(de: String, para: String) =
        assertTrue(arquivo(para).run { parentFile.mkdirs(); arquivo(de).renameTo(this) })
    private fun log() = arquivo("_sistema/logs/reconciliacao--2026-12-23.jsonl").readLines()
    private fun naLixeira() = arquivo("lixeira").walk().filter { it.isFile }.map { it.readText() }.toSet()

    /** Conteúdo de tudo o que é do usuário, para conferir que nada se perdeu. */
    private fun conteudos() = raiz.walk().filter { it.isFile && "_sistema" !in it.path }.map { it.readText() }.toSet()

    @BeforeTest fun preparar() {
        EstruturaWiki.garantir(ops)
        por("itens/geladeira--2026-03-10/meta.json", """{"id":"itm_gela","titulo":"Geladeira","ultimo_nome_conhecido":"geladeira--2026-03-10","privado":"?","x":1}""")
        por("itens/geladeira--2026-03-10/nota.md", "# Geladeira\n")
        por("itens/geladeira--2026-03-10/manual.pdf", "pdf")
        por("notas/bolo.md", "---\nid: itm_bolo\n---\n# Bolo\novos\n")
    }

    @Test fun `wiki em ordem nao gera pendencias nem escritas`() {
        assertEquals(Pendencias(), varrer())
        val antes = raiz.walk().filter { it.isFile }.associate { it.path to it.lastModified() }
        assertEquals(Pendencias(), varrer())
        assertEquals(antes, raiz.walk().filter { it.isFile }.associate { it.path to it.lastModified() })
    }

    @Test fun `camada 1 item renomeado por fora atualiza so o nome conhecido`() {
        varrer()
        mover("itens/geladeira--2026-03-10", "itens/geladeira-nova")
        assertEquals(Pendencias(), varrer())
        val meta = arquivo("itens/geladeira-nova/meta.json").readText()
        assertTrue("\"ultimo_nome_conhecido\": \"geladeira-nova\"" in meta, meta)
        assertTrue("\"privado\": \"?\"" in meta && "\"x\": 1" in meta, meta)
    }

    @Test fun `camada 2 reconhece pelo conteudo quem perdeu o meta`() {
        varrer()
        mover("itens/geladeira--2026-03-10", "itens/outro-nome")
        arquivo("itens/outro-nome/meta.json").delete()
        val sugestao = assertIs<Sugestao.Religar>(varrer().sugestoes.single())
        assertEquals("itm_gela" to true, sugestao.id.texto to sugestao.porConteudo)
        // Continua sugerindo até alguém decidir.
        assertEquals(listOf<Sugestao>(sugestao), varrer().sugestoes)
        motor.aceitar(sugestao)
        assertEquals(Pendencias(), varrer())
        assertTrue("itm_gela" in arquivo("itens/outro-nome/meta.json").readText())
    }

    @Test fun `camada 3 reconhece pelo nome e respeita o ignorar`() {
        varrer()
        arquivo("notas/bolo.md").delete()
        por("caixa-de-entrada/bolo--versao-nova.md", "outro texto")
        por("caixa-de-entrada/geladeira--etiqueta.jpg", "foto")
        por("caixa-de-entrada/geladeira--2020-01-01.jpg", "de outra data")
        val sugestoes = varrer().sugestoes
        assertEquals(2, sugestoes.size)
        val religar = sugestoes.filterIsInstance<Sugestao.Religar>().single()
        assertEquals("itm_bolo" to false, religar.id.texto to religar.porConteudo)
        val anexar = sugestoes.filterIsInstance<Sugestao.Anexar>().single()
        motor.aceitar(anexar)
        assertEquals("foto", arquivo("itens/geladeira--2026-03-10/geladeira--etiqueta.jpg").readText())
        motor.ignorar(religar)
        assertEquals(Pendencias(), varrer())
    }

    @Test fun `nota copiada com o mesmo id vira conflito e manter A arquiva B`() {
        varrer()
        por("notas/bolo (1).md", "---\nid: itm_bolo\n---\n# Bolo\nleite\n")
        val conflito = varrer().conflitos.single()
        assertEquals(TipoConflito.TEXTO_DIVERGENTE, conflito.tipo)
        assertEquals("notas/bolo.md", conflito.a.texto)
        varrer() // não registra a mesma pendência duas vezes
        assertEquals(1, log().size)

        val antes = conteudos()
        motor.resolver(motor.comparar(conflito), Decisao.MANTER_A)
        assertEquals(Pendencias(), varrer())
        assertEquals(antes, conteudos())
        assertTrue("\"resolvido\"" in log().last() && "\"manter_a\"" in log().last())
    }

    @Test fun `quem ja ocupava o lugar continua sendo o A`() {
        varrer()
        por("notas/b.md", "---\nid: itm_bolo\n---\n# Bolo\nnome mais curto\n")
        assertEquals("notas/bolo.md", varrer().conflitos.single().a.texto)
    }

    @Test fun `separar da um id novo para a copia`() {
        varrer()
        arquivo("itens/geladeira--2026-03-10").copyRecursively(arquivo("itens/geladeira-da-praia"))
        val conflito = varrer().conflitos.single()
        assertEquals(TipoConflito.ID_DUPLICADO, conflito.tipo)
        motor.resolver(motor.comparar(conflito), Decisao.SEPARAR)
        assertEquals(Pendencias(), varrer())
        assertTrue("itm_gela" in arquivo("itens/geladeira--2026-03-10/meta.json").readText())
        assertTrue("itm_gela" !in arquivo("itens/geladeira-da-praia/meta.json").readText())
    }

    @Test fun `copia de nota no item pode ser escolhida ou mesclada sem perder nada`() {
        for (decisao in listOf(Decisao.MANTER_B, Decisao.MESCLAR)) {
            val item = "itens/geladeira--2026-03-10"
            arquivo("lixeira").deleteRecursively()
            por("$item/nota.md", "# Geladeira\nfiltro A\nfim")
            por("$item/nota (1).md", "# Geladeira\nfiltro B\nfim")
            val conflito = varrer().conflitos.single()
            assertTrue(conflito.bloqueia(conflito.documento))
            motor.resolver(motor.comparar(conflito), decisao)
            val esperado = if (decisao == Decisao.MESCLAR) "# Geladeira\nfiltro A\nfiltro B\nfim" else "# Geladeira\nfiltro B\nfim"
            assertEquals(esperado, arquivo("$item/nota.md").readText())
            assertEquals(setOf("# Geladeira\nfiltro A\nfim", "# Geladeira\nfiltro B\nfim"), naLixeira())
            assertEquals(Pendencias(), varrer())
        }
    }

    @Test fun `midia divergente troca a oficial e guarda a outra`() {
        por("itens/geladeira--2026-03-10/manual (1).pdf", "pdf novo")
        por("itens/geladeira--2026-03-10/nota - Copia.md", "# Geladeira\n") // idêntica: não é conflito
        val conflito = varrer().conflitos.single()
        assertEquals(TipoConflito.MIDIA_DIVERGENTE, conflito.tipo)
        motor.resolver(motor.comparar(conflito), Decisao.MANTER_B)
        assertEquals("pdf novo", arquivo("itens/geladeira--2026-03-10/manual.pdf").readText())
        assertEquals(setOf("pdf"), naLixeira())
        assertEquals(Pendencias(), varrer())
    }

    @Test fun `nao decide sobre versao que mudou depois de aberta`() {
        por("notas/bolo (1).md", "---\nid: itm_bolo\n---\nx")
        val comparado = motor.comparar(varrer().conflitos.single())
        arquivo("notas/bolo (1).md").appendText("mais")
        assertFailsWith<MudouForaDoApp> { motor.resolver(comparado, Decisao.MANTER_A) }
        assertTrue(naLixeira().isEmpty())
    }

    @Test fun `indice corrompido e refeito`() {
        varrer()
        listOf("{", "[]", "{\"versao\":1}", "{\"versao\":1,\"arquivos\":[]}").forEach {
            arquivo("_sistema/indice.json").writeText(it)
            assertEquals(Pendencias(), varrer())
            assertTrue("itm_gela" in arquivo("_sistema/indice.json").readText())
        }
    }

    @Test fun `mesclagem compara por blocos`() {
        val blocos = Comparacao.blocos("a\nb\nc\nd", "a\nx\nc\ny\nd")
        assertEquals(listOf(true, false, true, false, true), blocos.map { it.iguais })
        assertEquals("a\nb\nx\nc\ny\nd", Comparacao.mesclar("a\nb\nc\nd", "a\nx\nc\ny\nd"))
        assertEquals("a", Comparacao.mesclar("a", "a"))
        assertEquals(blocos.flatMap { it.b }, "a\nx\nc\ny\nd".lines())
    }
}

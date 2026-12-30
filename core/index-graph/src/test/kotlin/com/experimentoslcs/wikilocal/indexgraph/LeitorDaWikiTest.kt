package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.ArquivosEmDisco
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class LeitorDaWikiTest {
    @TempDir lateinit var raiz: File
    private fun por(caminho: String, texto: String) = File(raiz, caminho).run { parentFile.mkdirs(); writeText(texto) }
    private fun ler() = LeitorDaWiki(ArquivosEmDisco(raiz)).ler()

    @Test fun `monta o catalogo e o diagnostico a partir dos arquivos`() {
        por("itens/geladeira--2026-03-10/meta.json", """{"id":"itm_gela","titulo":"Geladeira","tipo":"manual","anexos":[{"id":"att_video","arquivo":"v.mp4"}]}""")
        por("itens/geladeira--2026-03-10/nota.md", "# Geladeira\n## Códigos de erro\n")
        por("itens/sem-meta/foto.jpg", "x")
        por("notas/casa/compras.md", "---\nid: itm_comp\n---\n# Compras\n[[itm_gela|G#sec=codigos-de-erro]] [[itm_gela|G#sec=sumiu]] [[att_video|V#t=5s]] [[itm_nada|N]]")
        por("caixa-de-entrada/captura-rapida--2026-12-20.md", "leite")
        por("caixa-de-entrada/x.md.wiki-novo.tmp", "lixo")
        por("lixeira/velho.md", "fora")

        val catalogo = ler()
        assertEquals(setOf("Captura rapida", "Geladeira", "Sem meta", "Compras"), catalogo.documentos.map { it.titulo }.toSet())
        assertEquals("Geladeira", catalogo.abrir(IdEstavel.lerOuNulo("att_video")!!)?.titulo)
        assertEquals(
            setOf("Pasta sem meta.json", "Seção não encontrada em \"G\": sumiu", "Link quebrado: N"),
            catalogo.problemas.map { it.descricao }.toSet(),
        )
    }

    @Test fun `pasta vazia nao e erro`() = assertEquals(Catalogo(emptyList(), emptyList()), ler())
}

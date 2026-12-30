package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MontagemTest {
    private fun c(texto: String) = CaminhoWiki.de(texto)

    @Test fun `secoes ignoram codigo e terminam no titulo do mesmo nivel`() {
        val corpo = "a\n# Um\nx\n## Dois\ny\n```\n# nao\n```\n# Três #\nz"
        assertEquals(listOf(SecaoDaNota(1, "Um", 1, 8), SecaoDaNota(2, "Dois", 3, 8), SecaoDaNota(1, "Três", 8, 10)), Montagem.secoes(corpo))
    }

    @Test fun `enderecos relativos acompanham a nota`() {
        val corpo = "![f](foto.jpg) [p](<um dois.pdf>#pag=2) [s](https://a.com/x) `[c](foto.jpg)` [t](../outra.md#sec=x) [e](um%20dois.pdf)"
        assertEquals(
            "![f](nova.jpg) [p](<../../itens/a/um dois.pdf>#pag=2) [s](https://a.com/x) `[c](foto.jpg)` [t](../../itens/outra.md#sec=x) [e](<../../itens/a/um dois.pdf>)",
            Montagem.mudarDePasta(corpo, c("itens/a"), c("caixa-de-entrada/b"), mapOf(c("itens/a/foto.jpg") to "nova.jpg")),
        )
        assertEquals(setOf(c("itens/a/foto.jpg"), c("itens/a/um dois.pdf"), c("itens/outra.md")), Montagem.citados(corpo, c("itens/a")))
    }

    @Test fun `juntar evita nomes repetidos`() {
        val junta = Montagem.juntar("# Bolo\n## Ingredientes\n- ovo[^1]\n\n[^1]: caipira\n", listOf(
            Montagem.Parte("Bolo", listOf("Porções: 4"), "# Bolo\n\n# Ingredientes\n- leite[^1]\n# Calda\n## Ponto\nfio\n\n[^1]: integral"),
            Montagem.Parte("Vazia", emptyList(), ""),
        ))
        assertEquals("""
            # Bolo
            ## Ingredientes
            - ovo[^1]

            [^1]: caipira

            ## Bolo (2)

            - Porções: 4

            ### Ingredientes
            - leite[^1-2]
            ### Calda
            #### Ponto
            fio

            [^1-2]: integral

            ## Vazia
        """.trimIndent() + "\n", junta.corpo)
        assertEquals(listOf("bolo-2", "bolo-2", "calda", "ponto", "vazia"), listOf(junta.secao(0, null), junta.secao(0, "ingredientes"), junta.secao(0, "calda"), junta.secao(0, "ponto"), junta.secao(1, "x")))
        assertTrue(listOf("bolo-2", "calda", "ponto", "vazia").all { it in secoes(junta.corpo) })
    }

    @Test fun `separar leva a secao e as notas de rodape`() {
        val corpo = "antes\n\n## Limpeza\npano[^1]\n\n### Filtro\nágua\n\n## Uso\nligar[^1]\n\n[^1]: seco"
        val s = Montagem.separar(corpo, Montagem.secoes(corpo).first())
        assertEquals("pano[^1]\n\n## Filtro\nágua\n\n[^1]: seco\n", s.nova)
        assertEquals("antes\n\nLINK\n\n## Uso\nligar[^1]\n\n[^1]: seco\n", s.restoCom("LINK"))
        assertEquals(setOf("filtro"), s.levadas)
    }
}

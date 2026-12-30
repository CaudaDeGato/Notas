package com.experimentoslcs.wikilocal.indexgraph

import kotlin.test.Test
import kotlin.test.assertEquals

class ComecoDaNotaTest {
    @Test fun `tira as marcas e o titulo repetido`() {
        val corpo = """
            # Bolo de fubá

            ![foto](bolo.jpg)

            Da **vó**, ver [[itm_leite1|Leite caseiro]] e [site](https://exemplo.com).
            ## Ingredientes
            - [ ] 2 ovos
            - [x] leite
            1. ~~assar~~

            | Item | Preço |
            |---|--:|
            | leite | 5,00 |
            <!-- comentário -->
        """.trimIndent()
        assertEquals(
            "Da vó, ver Leite caseiro e site.\nIngredientes\n2 ovos\nleite\nassar\nItem  Preço\nleite  5,00",
            ComecoDaNota.ler("Bolo de Fubá", corpo),
        )
        assertEquals("Outro\ntexto", ComecoDaNota.ler("Bolo", "# Outro\ntexto"))
        assertEquals("", ComecoDaNota.ler("Bolo", "# Bolo\n"))
    }

    @Test fun `uma nota enorme so mostra o comeco`() = assertEquals(400, ComecoDaNota.ler("x", "palavra".repeat(5_000)).length)
}

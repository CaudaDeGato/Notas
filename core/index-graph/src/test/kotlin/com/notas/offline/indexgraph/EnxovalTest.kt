package com.notas.offline.indexgraph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnxovalTest {
    private val corpo = """
        ## Cozinha
        &fca;
        - [x] Geladeira · Essencial · R$ 2.800,00
        - [ ] Copos · Normal · 12 × R$ 8,00
          Vidro, 300 ml
        - [ ] Panos · Opcional · 6 un.
        - [ ] Fogão · Essencial · R$ 1.200,50

        &nc;

        ## Quarto
        - [ ] Cama
    """.trimIndent() + "\n"

    @Test fun `modelo vem so com os comodos, um por cartao`() {
        val lido = Enxoval.ler(Modelos.ENXOVAL.corpo)
        assertEquals(listOf("Cozinha", "Sala", "Quarto", "Banheiro", "Lavanderia", "Escritório"), lido.comodos.map { it.nome })
        assertTrue(lido.itens.isEmpty() && !lido.temOutroTexto && lido.comodos.none { it.fechado })
        assertTrue(Modelos.ENXOVAL.corpo.startsWith("## Cozinha\n&fca;\n\n&nc;\n\n## Sala\n&fca;\n\n&nc;"))
    }

    @Test fun `le itens, soma e ordena`() {
        val lido = Enxoval.ler(corpo)
        val (cozinha, quarto) = lido.comodos
        assertEquals(listOf("Fogão", "Copos", "Panos", "Geladeira"), cozinha.itens.emOrdem().map { it.nome })
        assertEquals(ItemDoEnxoval("Copos", "Vidro, 300 ml", 12, 800, Nivel.NORMAL, false, 3, 5), cozinha.itens[1])
        assertEquals(6 to null, cozinha.itens[2].let { it.quantidade to it.preco })
        assertEquals(Soma(falta = 129_650, gasto = 280_000), cozinha.itens.somar())
        assertEquals("Cama" to Nivel.NORMAL, quarto.itens.single().let { it.nome to it.nivel })
        assertFalse(lido.temOutroTexto)
        assertTrue(Enxoval.ler("$corpo\nLembrar da voltagem").temOutroTexto)
    }

    @Test fun `cada mudanca mexe so no que e dela`() {
        fun l() = Enxoval.ler(corpo)
        val cozinha = l().comodos[0]
        val copos = cozinha.itens[1]
        assertEquals(corpo.replace("- [ ] Copos", "- [x] Copos"), l().marcar(copos))
        assertEquals(corpo.replace("- [x] Gel", "- [ ] Gel"), l().marcar(cozinha.itens[0]))
        assertEquals(corpo.replace("&fca;", "&fcf;"), l().alternar(cozinha))
        assertEquals(corpo.replace("## Quarto", "## Quarto\n&fcf;"), l().alternar(l().comodos[1]))
        assertEquals(corpo.replace("- [ ] Copos · Normal · 12 × R$ 8,00\n  Vidro, 300 ml\n", ""), l().semItem(copos))
        assertEquals(corpo.replace("12 × R$ 8,00\n  Vidro, 300 ml", "R$ 9,90"), l().trocarItem(copos, copos.copy(quantidade = 1, preco = 990, descricao = " ")))
        assertEquals(corpo.replace("## Quarto", "## Suíte"), l().renomear(l().comodos[1], " Suíte "))
        // Entra depois do último item e antes da quebra, e abre o cômodo.
        val fechado = Enxoval.ler(l().alternar(cozinha))
        assertEquals(
            corpo.replace("1.200,50\n", "1.200,50\n- [ ] Mesa · Importante · 2 un.\n  de pinho\n"),
            fechado.comItem(fechado.comodos[0], ItemDoEnxoval("Mesa", "de\npinho", 2, null, Nivel.IMPORTANTE)),
        )
        val semQuarto = l().semComodo(l().comodos[1])
        assertEquals(listOf("Cozinha"), Enxoval.ler(semQuarto).comodos.map { it.nome })
        val comSala = Enxoval.comComodo(semQuarto, "Sala")
        assertEquals(1, Regex("&nc;").findAll(comSala).count())
        assertEquals("## Sala\n&fca;\n", Enxoval.comComodo("", "Sala"))
    }

    @Test fun `descricao de varias linhas so muda se for editada, e nome com ponto volta igual`() {
        val lido = Enxoval.ler("## Sala\n- [ ] Sofá · Normal\n  um\n  dois")
        val sofa = lido.itens.single()
        assertEquals("um dois", sofa.descricao)
        assertEquals("## Sala\n- [ ] Sofá · Importante\n  um\n  dois", lido.trocarItem(sofa, sofa.copy(nivel = Nivel.IMPORTANTE)))
        val nome = "Rack · Normal · 2 un."
        val rack = Enxoval.ler(Enxoval.ler("## Sala").let { it.comItem(it.comodos[0], ItemDoEnxoval(nome, preco = 5)) }).itens.single()
        assertEquals(nome to 5L, rack.nome to rack.preco)
    }

    @Test fun `precos`() {
        assertEquals(
            listOf(120_000L, 120_050L, 850L, 850L, 800L, 120_000L, 800L), listOf("1.200", "1.200,50", "8,5", "8.50", "8,", "1200", " R$ 8 ").map(Enxoval::lerPreco),
        )
        for (errado in listOf("", "1,2,3", "1.20.0", "abc", "1234567890")) assertNull(Enxoval.lerPreco(errado), errado)
        assertEquals(listOf("R$ 0", "R$ 5.976", "R$ 1.234.567,05", "R$ 8,00"), listOf(Enxoval.emReais(0), Enxoval.emReais(597_600), Enxoval.emReais(123_456_705), Enxoval.emReais(800, true)))
    }

    @Test fun `compartilhar nao leva comodos vazios nem marcas`() {
        val texto = NotaEmTexto.montar("Enxoval", Enxoval.comComodo(corpo, "Sala"), emptyMap(), emptyList(), null)
        assertTrue("☑ Geladeira · Essencial · R$ 2.800,00" in texto && "Vidro, 300 ml" in texto, texto)
        assertFalse("Sala" in texto || "&" in texto, texto)
    }
}

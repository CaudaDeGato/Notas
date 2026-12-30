package com.experimentoslcs.wikilocal.indexgraph

import kotlin.test.Test
import kotlin.test.assertEquals

class TemposETagsTest {
    private fun tempos(texto: String) = Regex("\\[([^\\]]*)]\\(temporizador:(\\d+)\\)").findAll(Tempos.marcar(texto)).map { it.groupValues[1] to it.groupValues[2].toInt() }.toList()

    @Test fun `acha as duracoes de uma receita`() {
        mapOf(
            "asse por 30 minutos" to ("30 minutos" to 1800), "40min." to ("40min" to 2400), "deixe 1h30 no forno" to ("1h30" to 5400),
            "por 1 h 20 min" to ("1 h 20 min" to 4800), "1 hora e meia" to ("1 hora e meia" to 5400), "2 horas e 15 minutos" to ("2 horas e 15 minutos" to 8100),
            "meia hora" to ("meia hora" to 1800), "uma hora" to ("uma hora" to 3600), "de 10 a 15 minutos" to ("10 a 15 minutos" to 600),
            "20-25 min" to ("20-25 min" to 1200), "45 segundos" to ("45 segundos" to 45), "1,5 hora" to ("1,5 hora" to 5400),
        ).forEach { (texto, esperado) -> assertEquals(listOf(esperado), tempos(texto), texto) }
        assertEquals(listOf("1 hora" to 3600), tempos("espere 1 hora e 2 ovos"))
        assertEquals(listOf("5 min" to 300, "10 min" to 600), tempos("5 min de um lado e 10 min do outro"))
    }

    @Test fun `nao mexe no que nao e duracao`() {
        listOf(
            "200 g de farinha", "às 14h", "3 minutas", "`30 min`", "[30 min](x.md)", "[[itm_a|30 min]]", "https://a.com/30 min".replace(" ", "%20"),
            "```\n30 min\n```", "30 horas",
        ).forEach { assertEquals(it, Tempos.marcar(it)) }
    }

    @Test fun `escreve a duracao`() {
        assertEquals(listOf("30 min", "1 h 20 min", "45 s"), listOf(1800, 4800, 45).map(Tempos::porExtenso))
    }

    @Test fun `busca por tag com espaco`() {
        assertEquals(Consulta.Condicao.Tag("festa junina"), Consulta.ler("tag:\"Festa junina\"").partes.single().condicao)
        assertEquals(Consulta.Condicao.Tag("doce"), Consulta.ler("tag:#doce").partes.single().condicao)
    }

    @Test fun `tags parecidas`() {
        val tags = listOf(TagUsada("Café", 1), TagUsada("cafes", 3), TagUsada("chá", 2), TagUsada("fim-de-semana", 1), TagUsada("fim de semana", 1), TagUsada("gás", 1), TagUsada("ga", 1))
        assertEquals(listOf(listOf("cafes", "Café"), listOf("fim-de-semana", "fim de semana")), Tags.parecidas(tags).map { g -> g.map { it.nome } })
    }
}

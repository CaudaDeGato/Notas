package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.indexgraph.BotaoDaNota.Tipo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BotaoDaNotaTest {
    @Test fun `le a marca, o conteudo e o nome`() {
        assertEquals(BotaoDaNota(Tipo.COPIAR, "casa2026", "Senha do Wi-Fi"), BotaoDaNota.ler("&bcopiar; casa2026 | Senha do Wi-Fi"))
        assertEquals(BotaoDaNota(Tipo.COPIAR, "casa2026"), BotaoDaNota.ler("  &bcopiar;casa2026 \r"))
        // Uma barra colada no texto, como em uma senha, não separa o nome; só a última separa.
        assertEquals(BotaoDaNota(Tipo.COPIAR, "a|b"), BotaoDaNota.ler("&bcopiar; a|b"))
        assertEquals(BotaoDaNota(Tipo.COPIAR, "a | b", "c"), BotaoDaNota.ler("&bcopiar; a | b | c"))
        assertEquals(BotaoDaNota(Tipo.COPIAR, "a | b"), BotaoDaNota.ler("&bcopiar; a | b |"))
        assertEquals(listOf("https://exemplo.com:8080/a", "exemplo.com:8080/a"), BotaoDaNota.ler("&blink; exemplo.com:8080/a")!!.let { listOf(it.endereco, it.rotulo) })
        assertEquals("tel:123", BotaoDaNota.ler("&blink; tel:123")!!.endereco)
        val nota = BotaoDaNota.ler("&bnota; [[itm_bolo1|Bolo#sec=preparo]] | Receita")!!
        assertEquals(listOf("itm_bolo1", "Receita"), listOf(nota.link!!.id.toString(), nota.rotulo))
        assertEquals("Bolo", BotaoDaNota.ler("&bnota; [[itm_bolo1|Bolo]]")!!.rotulo)
        listOf("&bcopiar;", "&bcopiar; | nome", "x &bcopiar; a", "    &bcopiar; a", "&blink; dois nomes", "&bnota; Bolo", "&bnota; [[a|b]] c", "&boutro; a").forEach { assertNull(BotaoDaNota.ler(it), it) }
        assertEquals(setOf(0, 4), BotaoDaNota.encontrar("&bcopiar; a\n```\n&bcopiar; b\n```\n&bcopiar; c").keys)
    }

    @Test fun `o que se escreve volta igual`() {
        for (b in listOf(BotaoDaNota(Tipo.COPIAR, "a | b"), BotaoDaNota(Tipo.COPIAR, "a | b", "c"), BotaoDaNota(Tipo.COPIAR, "a"), BotaoDaNota(Tipo.LINK, "x.com", "Site"), BotaoDaNota(Tipo.NOTA, "[[itm_a1|A]]", "Nota")))
            assertEquals(b, BotaoDaNota.ler(b.paraTexto()))
        assertEquals("&bcopiar; a | b/c", BotaoDaNota(Tipo.COPIAR, "a", " b|c ").paraTexto())
    }

    @Test fun `fora da leitura sai o texto, sem mexer no que o botao guarda`() {
        val corpo = "Casa\n&bcopiar; a**b**c_5 min_ | Senha\n&bcopiar; x_y_\n\n&blink; exemplo.com | Site\n&bnota; [[itm_a1|Bolo]]"
        assertEquals("*Chá*\n\nCasa\nSenha: a**b**c_5 min_\nx_y_\n\nSite: https://exemplo.com\nBolo", NotaEmTexto.montar("Chá", corpo, emptyMap(), emptyList(), null))
        assertEquals("Casa\nSenha\nx_y_\nSite\nBolo", ComecoDaNota.ler("Chá", corpo))
        assertEquals(corpo, Tempos.marcar(corpo))
        val nota = Documento(Area.NOTAS, CaminhoWiki.de("notas/a.md"), CaminhoWiki.de("notas/a.md"), null, "Chá", null, emptyList(), 0, emptyList(), emptySet(), texto = "&bcopiar; casa2026 | Senha")
        assertEquals("Senha: casa2026", Buscador(Catalogo(listOf(nota), emptyList())).buscar(Consulta.ler("casa2026")).single().trecho)
    }
}

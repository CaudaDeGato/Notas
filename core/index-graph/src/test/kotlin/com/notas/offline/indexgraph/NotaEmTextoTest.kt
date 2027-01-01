package com.notas.offline.indexgraph

import com.notas.offline.arquivos.Caminho
import kotlin.test.Test
import kotlin.test.assertEquals

class NotaEmTextoTest {
    @Test fun `junta a nota e os campos em um texto so`() {
        val corpo = """
            # Bolo de fubá
            ![foto](bolo.jpg)

            ## Ingredientes
            - [ ] 2 **ovos**
            - [x] leite, ver [[itm_leite1|Leite caseiro]]

            ## Preparo
            1. Asse. Dica em [site](https://exemplo.com/x) e [manual](forno.pdf)
            2. 

            ## Substituições

            ## Observações de bancada
            - [ ] 
        """.trimIndent()
        assertEquals(
            """
            *Bolo de fubá*

            Rende 8 porções
            Tempo: 1 h 15 min

            *Ingredientes*
            ☐ 2 *ovos*
            ☑ leite, ver Leite caseiro

            *Preparo*
            1. Asse. Dica em site (https://exemplo.com/x) e manual

            Origem: https://exemplo.com/bolo

            #doce #festa
            """.trimIndent(),
            NotaEmTexto.montar("Bolo de fubá", corpo, mapOf("tempo_minutos" to "75", "porcoes" to "4", "origem_url" to "https://exemplo.com/bolo"), listOf("doce", "festa"), 8),
        )
        assertEquals("*Bolo*\n\nFarinha", NotaEmTexto.montar("Bolo", "# bolo\n\nFarinha", emptyMap(), emptyList(), null))
        assertEquals("*Chá*\n\nágua", NotaEmTexto.montar("Chá", "água", emptyMap(), emptyList(), null))
    }

    @Test fun `a marca de novo cartao some, menos em codigo`() {
        val corpo = "a\n&nc;\nb\n\n  &nc; \n\nc `&nc;` &nc; d\n\n```\n&nc;\n```"
        assertEquals("*Chá*\n\na\n\nb\n\nc `&nc;` &nc; d\n\n```\n&nc;\n```", NotaEmTexto.montar("Chá", corpo, emptyMap(), emptyList(), null))
        assertEquals("a\nb\nc &nc; &nc; d\n&nc;", ComecoDaNota.ler("Chá", corpo))
        assertEquals(corpo.lines().size, QuebraDeCartao.trocar(corpo, "x").lines().size)
        val nota = Documento(Area.NOTAS, Caminho.de("notas/a.md"), Caminho.de("notas/a.md"), null, "Chá", null, emptyList(), 0, emptyList(), emptySet(), texto = "Dia 1\n\n&nc;\n\nDia 2")
        assertEquals("Dia 1    Dia 2", Buscador(Catalogo(listOf(nota), emptyList())).buscar(Consulta.ler("dia")).single().trecho)
    }

    @Test fun `as marcas de fechar cartao tambem somem`() {
        val corpo = "a\n&fca;\n\n&nc;\n\nb\n\n&fcf;\n\nc &fca; d\n\n```\n&fcf;\n```"
        assertEquals("*Chá*\n\na\n\nb\n\nc &fca; d\n\n```\n&fcf;\n```", NotaEmTexto.montar("Chá", corpo, emptyMap(), emptyList(), null))
        assertEquals("a\nb\nc &fca; d\n&fcf;", ComecoDaNota.ler("Chá", corpo))
    }

    @Test fun `codigos viram simbolos e comentarios somem`() {
        fun texto(corpo: String) = NotaEmTexto.montar("Chá", corpo, emptyMap(), emptyList(), null).removePrefix("*Chá*\n\n")
        assertEquals("\u2003Era ½ xícara, 25 m², H₂O & sal", texto("&emsp;Era &frac12; xícara, 25 m&sup2;, H&#8322;O &amp; sal"))
        assertEquals("a\n\n\u00A0\n\nb", texto("a\n\n&nbsp;\n\nb"))
        assertEquals("`&nbsp;` e &naoexiste;\n```\n&deg;\n[//]: # (x)\n```", texto("`&nbsp;` e &naoexiste;\n```\n&deg;\n[//]: # (x)\n```"))
        assertEquals("a\n\nb", texto("a\n\n[//]: # (conferir depois)\n\nb"))
        // Sem a linha vazia antes, a leitura também mostra.
        assertEquals("a\n[//]: # (x)", texto("a\n[//]: # (x)"))
        assertEquals("O bolo (https://exemplo.com) e site (https://exemplo.com), [x] e [^1]", texto("O [bolo][Site] e [site], [x] e [^1]\n\n[site]: https://exemplo.com \"Dica\""))
    }

    @Test fun `a barra invertida some ao compartilhar, menos em codigo`() {
        assertEquals("*T*\n\n127 V* &nc; # 3 C:\\x `a\\*b`", NotaEmTexto.montar("T", "127 V\\* \\&nc; \\# 3 C:\\\\x `a\\*b`", emptyMap(), emptyList(), null))
    }

    @Test fun `texto extraido entra no fim da nota`() {
        fun por(corpo: String, texto: String) = TextoPorArquivo.porNaNota(corpo, texto)
        assertEquals("a\nb\n", por(" \n", "a\n  b "))
        assertEquals("Oi.\n\na\n", por("Oi.\n\n\n", "a"))
        assertEquals("```\nx\n```\n\na\n", por("```\nx", "a"))
        assertEquals("[página 1]\n- ovo\n2. leite, 50 % & sal, joao_silva\n", por("", "[página 1]\n- ovo\n2. leite, 50 % & sal, joao_silva"))
    }
}

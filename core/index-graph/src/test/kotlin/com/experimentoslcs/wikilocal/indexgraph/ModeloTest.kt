package com.experimentoslcs.wikilocal.indexgraph

import kotlin.test.Test
import kotlin.test.assertEquals

class ModeloTest {
    @Test fun `porcoes mudam so os ingredientes`() {
        val corpo = """
            2 colheres fora
            ## Ingredientes
            - [ ] 1 1/2 xícara de leite
            - [x] 200 g de farinha
            - ½ colher de sal
            - 1,5 kg de carne
            - 1.500 ml de água
            - 2 a 3 ovos
            - sal a gosto
            ### Cobertura
            - 1 lata
            ## Modo de preparo
            1. 2 minutos
        """.trimIndent()
        assertEquals("""
            2 colheres fora
            ## Ingredientes
            - [ ] 3 xícara de leite
            - [x] 400 g de farinha
            - 1 colher de sal
            - 3 kg de carne
            - 3000 ml de água
            - 4 a 6 ovos
            - sal a gosto
            ### Cobertura
            - 2 lata
            ## Modo de preparo
            1. 2 minutos
        """.trimIndent(), Porcoes.escalar(corpo, 2.0))
        assertEquals("## Ingredientes\n- ¾ xícara\n- 0,4 kg\n- ⅓ lata", Porcoes.escalar("## Ingredientes\n- 1 1/2 xícara\n- 0,8 kg\n- 2/3 lata", 0.5))
    }

    @Test fun `lista de compras soma o que tem a mesma medida`() {
        val bolo = "## Ingredientes\n- [x] 3 ovos\n- [ ] 200 g de farinha\n- [ ] ½ xícara de óleo\n- sal a gosto\n- [ ] \n### Cobertura\n- 1 lata de leite\n## Modo de preparo\n- 9 minutos"
        val torta = "## Ingredientes\n- 1 ovo\n- **100 g** de Farinha\n- 1 xícara de farinha\n- 2 a 3 maçãs\n- Sal a gosto\n- 1 xícara de oleo\n- 1.500 ml de água"
        assertEquals(
            listOf("4 ovos", "300 g de farinha", "1½ xícara de oleo", "sal a gosto", "1 lata de leite", "1 xícara de farinha", "2 a 3 maçãs", "1500 ml de água"),
            ListaDeCompras.juntar(listOf(bolo, torta)),
        )
        assertEquals(emptyList(), ListaDeCompras.juntar(listOf("texto\n- 2 ovos")))
    }

    @Test fun `completar acrescenta so o que falta`() {
        assertEquals(Modelos.RECEITA.corpo, Modelos.completar(" \n", Modelos.RECEITA))
        val corpo = "intro\n\n## Ingredientes\n- ovo"
        val novo = Modelos.completar(corpo, Modelos.RECEITA)
        assertEquals(corpo, novo.take(corpo.length))
        assertEquals(1, Regex("## Ingredientes").findAll(novo).count())
        assertEquals(setOf("ingredientes", "modo-de-preparo", "substituicoes", "observacoes-de-bancada"), secoes(novo).toSet())
        assertEquals(novo, Modelos.completar(novo, Modelos.RECEITA))
        assertEquals("$corpo\n\n&nc;\n\n## Modo de preparo\n1. \n\n&nc;\n\n## Substituições\n\n&nc;\n\n## Observações de bancada\n", novo)
        // Só o começo falta: ele não ganha marca antes, e a do meio não se repete.
        assertEquals(
            "## Modo de preparo\n1. assar\n\n&nc;\n\n## Ingredientes\n- [ ] \n\n&nc;\n\n## Substituições\n\n&nc;\n\n## Observações de bancada\n",
            Modelos.completar("## Modo de preparo\n1. assar\n\n&nc;", Modelos.RECEITA),
        )
    }

    @Test fun `modelo proprio vai e volta`() {
        val meu = Modelo(null, "Viagem: roteiro", "## Dia 1\n")
        assertEquals(meu, Modelos.ler("x.md", Modelos.escrever(meu)))
    }

    @Test fun `cabecalho troca listas e remove chaves`() {
        val nota = Frontmatter.ler("---\nid: itm_a\ntags:\n  - um\n  - dois\nporcoes: 4\n---\nx")
        assertEquals("---\nid: itm_a\ntags: [três, \"a, b\"]\n---\nx", nota.comLista("tags", listOf("três", "a, b")).sem("porcoes").toString())
        assertEquals(mapOf("porcoes" to "4"), nota.campos())
        assertEquals(listOf("três", "a, b"), nota.comLista("tags", listOf("três", "a, b")).lista("tags"))
    }
}

class CabecalhoEMetaTest {
    private val meta = (MetaJson.ler("""{"id":"itm_abcd","titulo":"A","tipo":"manual","tags":["x"],"campos":{"marca":"M","peso":2}}""") as LeituraMeta.Valida).meta

    @Test fun `vale o arquivo mexido por ultimo e a divergencia aparece`() {
        val nota = Frontmatter.ler("---\nid: itm_abcd\ntitulo: B\ntipo: manual\nmarca: N\n---\ntexto")
        val (novo, divergencias) = meta.comCabecalho(nota, notaMaisNova = true)
        assertEquals(listOf("B", "N", "2"), listOf(novo.titulo, novo.campo("marca"), novo.campo("peso")))
        assertEquals(setOf("titulo", "marca"), divergencias.toSet())
        assertEquals("A", meta.comCabecalho(nota, notaMaisNova = false).first.titulo)
        assertEquals(meta to emptyList(), meta.comCabecalho(Frontmatter.ler("sem cabeçalho"), true))
    }
}

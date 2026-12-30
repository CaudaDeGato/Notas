package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuscaEGrafoTest {
    private fun doc(caminho: String, titulo: String, texto: String = "", ocr: String = "", tipo: String? = null, tags: List<String> = emptyList(),
        arquivos: List<String> = emptyList(), campos: Map<String, String> = emptyMap(), area: Area = Area.NOTAS) = Documento(
        area, CaminhoWiki.de(caminho), CaminhoWiki.de(caminho), IdEstavel.lerOuNulo("itm_" + caminho.filter { it in 'a'..'z' }.padEnd(4, 'x')), titulo, tipo, tags, 0,
        LeitorLinks.encontrar(texto), secoes(texto), emptyList(), campos, texto, ocr, arquivos,
    )
    private val bolo = doc("bolo", "Bolo de Fubá", "Misture o açúcar. Ver [[itm_cafe|Café]]", tipo = "receita", tags = listOf("Doce"))
    private val cafe = doc("cafe", "Café", "sem links aqui, só água https://www.exemplo.com/x")
    private val geladeira = doc("geladeira", "Geladeira", "texto", "Modelo BRM44HK de aço", "manual", arquivos = listOf("etiqueta.jpg", "a.MP4"),
        campos = mapOf("garantia_ate" to "2027-03-10"), area = Area.ITENS)
    private val roto = doc("roto", "Roto", "[[itm_nada|Sumido]] e [[itm_bolo|Bolo]]")
    private val catalogo = Catalogo(listOf(bolo, cafe, geladeira, roto), emptyList())
    private fun buscar(texto: String) = Buscador(catalogo, setOf(cafe.caminho)).buscar(Consulta.ler(texto), listOf(doc("lixo", "Lixo", area = Area.LIXEIRA)))
    private fun nomes(texto: String) = buscar(texto).map { it.documento.titulo }.toSet()

    @Test fun `filtros e negacao`() {
        assertEquals(setOf("Bolo de Fubá"), nomes("tipo:receita"))
        assertEquals(setOf("Bolo de Fubá"), nomes("tag:doce"))
        assertEquals(setOf("Bolo de Fubá"), nomes("#doce fuba"))
        assertEquals(setOf("Geladeira"), nomes("pasta:itens"))
        assertEquals(setOf("Geladeira"), nomes("garantia<2027-04-01"))
        assertEquals(emptySet(), nomes("garantia>2027-04-01"))
        assertEquals(setOf("Geladeira"), nomes("com-video"))
        assertEquals(setOf("Geladeira"), nomes("órfão"))
        assertEquals(setOf("Café"), nomes("beco"))
        assertEquals(setOf("Café"), nomes("conflito:sim"))
        assertEquals(setOf("Roto"), nomes("link-quebrado"))
        assertEquals(setOf("Café", "Geladeira", "Roto"), nomes("-tipo:receita"))
        assertEquals(setOf("Lixo"), nomes("pasta:lixeira"))
        assertEquals(4, buscar("").size)
        assertEquals(emptySet(), nomes("pasta:nada"))
    }

    @Test fun `codigo de cor`() {
        fun cores(t: String) = CorEscrita.encontrar(t).map { it.value }.toList()
        assertEquals(listOf("#2D9E44", "#fff", "#1b1b1f"), cores("Parede #2D9E44, rodapé (#fff) e #1b1b1f."))
        assertEquals(emptyList(), cores("pedido #123, #12345, #1234567, a#ffffff, #fffé, x.com/#abc, #abc-def e #casa"))
        assertEquals(0xFFFFAA00.toInt(), CorEscrita.argb("#fa0"))
        assertEquals(0xFF2D9E44.toInt(), CorEscrita.argb("#2D9E44"))
    }

    @Test fun `cor em outros formatos`() {
        fun cores(t: String) = CorEscrita.encontrar(t).map { it.value }.toList()
        assertEquals(
            listOf("rgb(45, 158, 68)", "#FFF", "HSL(132, 56%, 40%)", "cmyk(72%, 0%, 57%, 38%)"),
            cores("Parede rgb(45, 158, 68), teto #FFF, porta HSL(132, 56%, 40%) e impressão cmyk(72%, 0%, 57%, 38%)."),
        )
        // Fora do limite, com número a menos, sem parênteses ou dentro de outra palavra, continua texto.
        assertEquals(emptyList(), cores("rgb(300, 0, 0), rgb(1, 2), 45, 158, 68, rgb 45 158 68, xrgb(1, 2, 3), hsl(10, 200%, 5%), lab(oratório), cmyk(1, 2, 3) e rgb()"))
        // Os mesmos valores que os navegadores mostram.
        fun confere(esperado: Long, codigo: String) = listOf(24, 16, 8, 0).forEach { b ->
            val diferenca = (CorEscrita.argb(codigo) ushr b and 0xFF) - (esperado.toInt() ushr b and 0xFF)
            assertTrue(diferenca in -1..1, "$codigo: ${CorEscrita.argb(codigo).toUInt().toString(16)}")
        }
        confere(0xFF2D9E44, "rgb(45, 158, 68)")
        confere(0xFF2D9E44, "rgb(45 158 68)")
        confere(0x802D9E44, "rgba(45, 158, 68, 0.5)")
        confere(0x802D9E44, "rgb(45 158 68 / 50%)")
        confere(0xFF2D9F44, "hsl(132, 56%, 40%)")
        confere(0xFF0000FF, "hsl(-120deg, 100%, 50%)")
        confere(0xFF2D9E44, "hsv(132, 71.5%, 62%)")
        confere(0xFF00FF00, "hwb(120, 0%, 0%)")
        confere(0xFF808080, "hwb(120, 50%, 50%)")
        confere(0xFF2C9E44, "cmyk(72%, 0%, 57%, 38%)")
        confere(0xFFFF0000, "lab(54.29% 80.80 69.89)")
        confere(0xFFFF0000, "lch(54.29% 106.84 40.85)")
        confere(0xFFFF0000, "oklab(0.62796 0.22486 0.12585)")
        confere(0xFFFF0000, "oklch(0.62796 0.25768 29.234)")
        assertEquals(listOf("hexadecimal", "RGB", "HSL", "CMYK", "OKLCH"), listOf("#FFF", "rgba(1,2,3,1)", "hsl(1,2%,3%)", "cmyk(0,0,0,0)", "oklch(0.5 0.1 20)").map(CorEscrita::tipo))
    }

    @Test fun `cor na busca procura no texto, menos quando e uma tag`() {
        val sala = doc("sala", "Sala", "Parede em #2D9E44 e porta em #FAB")
        val evento = doc("evento", "Evento", "nada", tags = listOf("fab"))
        fun nomes(texto: String, vararg docs: Documento) = Buscador(Catalogo(docs.toList(), emptyList())).buscar(Consulta.ler(texto)).map { it.documento.titulo }
        assertEquals(listOf("Sala"), nomes("#2d9e44", sala, evento))
        assertEquals(listOf("Evento"), nomes("-#2d9e44", sala, evento))
        assertEquals(listOf("Evento"), nomes("#fab", sala, evento))
        assertEquals(listOf("Sala"), nomes("#fab", sala))
        assertEquals(emptyList(), nomes("tag:fab", sala))
    }

    @Test fun `texto ignora acento e diz de onde veio`() {
        val achado = buscar("acucar").single()
        assertEquals(Origem.NOTA, achado.origem)
        assertEquals("açúcar", achado.trecho.substring(achado.destaque))
        assertEquals(Origem.EXTRAIDO, buscar("brm44").single().origem)
        assertEquals(emptySet(), nomes("nota:brm44"))
        assertEquals(setOf("Geladeira"), nomes("ocr:\"modelo brm\""))
        assertEquals(Origem.TITULO, buscar("café").first().origem)
        assertEquals(setOf("Bolo de Fubá"), nomes("\"misture o"))
    }

    @Test fun `conteudo de tabela e codigo entra na busca com origem propria`() {
        val gastos = doc("gastos", "Gastos", "ver tabela").copy(arquivos = listOf("mes.csv"), textoDosArquivos = "Item;Valor\nParafusadeira;200")
        val buscador = Buscador(Catalogo(listOf(gastos), emptyList()))
        assertEquals(Origem.CONTEUDO, buscador.buscar(Consulta.ler("parafusadeira")).single().origem)
        assertEquals(1, buscador.buscar(Consulta.ler("arquivo:parafusadeira")).size)
        assertEquals(0, buscador.buscar(Consulta.ler("ocr:parafusadeira")).size)
    }

    @Test fun `trecho longo fica em volta do termo`() {
        val longo = doc("longo", "Longo", "palavra ".repeat(50) + "agulha" + " resto".repeat(50))
        val achado = Buscador(Catalogo(listOf(longo), emptyList())).buscar(Consulta.ler("agulha")).single()
        assertEquals("agulha", achado.trecho.substring(achado.destaque))
        assertTrue(achado.trecho.length < 160 && achado.trecho.startsWith("…") && achado.trecho.endsWith("…"))
    }

    @Test fun `grafo liga documentos e links quebrados`() {
        val simples = Grafo.de(catalogo)
        assertEquals(4, simples.nos.size)
        assertEquals(2, simples.arestas.size)
        val tudo = Grafo.de(catalogo, comQuebrados = true)
        assertEquals(setOf("Sumido"), tudo.nos.filter { it.quebrado }.map { it.titulo }.toSet())
        assertEquals(3, tudo.arestas.size)
        assertEquals(setOf(cafe.caminho, bolo.caminho), Grafo.vizinhos(catalogo, cafe.caminho, 1))
        assertEquals(setOf(cafe.caminho, bolo.caminho, roto.caminho), Grafo.vizinhos(catalogo, cafe.caminho, 2))
        val pos = Disposicao.calcular(simples)
        assertContentEquals(pos, Disposicao.calcular(simples))
        fun distancia(a: Int, b: Int) = hypot(pos[2 * a] - pos[2 * b], pos[2 * a + 1] - pos[2 * b + 1])
        assertTrue((0..3).all { a -> (0..3).all { b -> a == b || distancia(a, b) > 0.3f } })
        assertTrue(distancia(0, 1) < distancia(1, 2))
    }

    @Test fun `arquivos e texto extraido entram no mapa quando pedidos`() {
        val item = doc("itens/forno", "Forno", ocr = "=== guia.pdf ===\n[página 1]\num\n\n[página 2]\ndois", arquivos = listOf("guia.pdf", "video.mp4"), area = Area.ITENS)
            .copy(nota = CaminhoWiki.de("itens/forno/nota.md"))
        val catalogo = Catalogo(listOf(item, cafe), emptyList())
        assertEquals(2, Grafo.de(catalogo).nos.size)
        val grafo = Grafo.de(catalogo, comArquivos = true)
        assertEquals(setOf("Forno", "Café", "guia.pdf", "video.mp4", "Texto extraído"), grafo.nos.map { it.titulo }.toSet())
        assertEquals(3, grafo.arestas.size)
        assertEquals(2, TextoPorArquivo.paginas(item.textoExtraido, "guia.pdf"))
        assertEquals(null, TextoPorArquivo.paginas(item.textoExtraido, "video.mp4"))
    }

    @Test fun `mapa grande termina rapido`() {
        val nos = List(1500) { No("$it", "$it") }
        val inicio = System.nanoTime()
        val pos = Disposicao.calcular(Grafo(nos, (1 until 1500).map { it / 3 to it }))
        assertTrue(pos.all { it.isFinite() })
        assertTrue((System.nanoTime() - inicio) / 1e9 < 5)
    }
}

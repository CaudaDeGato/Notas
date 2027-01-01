package com.notas.offline.editorreader

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.notas.offline.indexgraph.BotaoDaNota
import com.notas.offline.indexgraph.TextoPorArquivo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorTest {
    @Test fun `editor criado em outra thread pode ser lido por quem ja estava lendo`() {
        val antes = androidx.compose.runtime.snapshots.Snapshot.takeSnapshot()
        val direto = EstadoEditor("a")
        val seguro = EstadoEditor.novo("b", "t")
        try {
            org.junit.Assert.assertThrows(IllegalStateException::class.java) { antes.enter { direto.texto } }
            assertEquals("b" to "t", antes.enter { seguro.texto to seguro.titulo })
        } finally {
            antes.dispose()
        }
    }

    @Test fun `link em cartao fica sozinho no paragrafo e so ele vira cartao`() {
        val e = Comandos.linkEmCartao(Edicao("antes depois", 6, 6), "[[itm_bolo|Bolo]]")
        assertEquals("antes \n\n[[itm_bolo|Bolo]]\n\n\ndepois", e.texto)
        fun sozinho(texto: String) = DocumentoMarkdown.ler(texto).let { d ->
            d.blocos.filterIsInstance<org.commonmark.node.Paragraph>().mapNotNull { linkSozinho(it, d.links)?.rotulo }
        }
        assertEquals(listOf("Bolo"), sozinho("a\n\n[[itm_bolo|Bolo]]\n\nb"))
        assertEquals(emptyList<String>(), sozinho("ver [[itm_bolo|Bolo]]\n\n[[itm_bolo|Bolo]] [[itm_pao1|Pão]]"))
    }

    /** `|` é o cursor; `<` e `>` marcam a seleção. */
    private fun e(t: String): Edicao {
        val limpo = t.replace(Regex("[‹›¦]"), "")
        val cursor = t.indexOf('¦')
        return if (cursor >= 0) Edicao(limpo, cursor) else Edicao(limpo, t.indexOf('‹'), t.indexOf('›') - 1)
    }

    private fun Edicao.mostrar() =
        if (inicio == fim) texto.replaceRange(inicio, inicio, "¦")
        else texto.replaceRange(fim, fim, "›").replaceRange(inicio, inicio, "‹")

    private fun ida(de: String, para: String, comando: (Edicao) -> Edicao) = assertEquals(para, comando(e(de)).mostrar())

    @Test fun `enfase liga e desliga`() {
        val negrito = { x: Edicao -> Comandos.envolver(x, "**") }
        val italico = { x: Edicao -> Comandos.envolver(x, "*") }
        ida("um ‹dois› três", "um **‹dois›** três", negrito)
        ida("um **‹dois›** três", "um ‹dois› três", negrito)
        ida("um ‹**dois**› três", "um ‹dois› três", negrito)
        ida("um ‹dois ›três", "um **‹dois›** três", negrito)
        ida("pal¦avra", "**pal¦avra**", negrito)
        ida("**pal¦avra**", "pal¦avra", negrito)
        ida("a ¦", "a **¦**", negrito)
        ida("a **¦**", "a ¦", negrito)
        ida("**‹dois›**", "***‹dois›***", italico)
        ida("***‹dois›***", "**‹dois›**", italico)
        ida("***‹dois›***", "*‹dois›*", negrito)
    }

    @Test fun `titulos e listas`() {
        ida("Ol¦á", "## Ol¦á") { Comandos.titulo(it, 2) }
        ida("## Ol¦á", "# Ol¦á") { Comandos.titulo(it, 1) }
        ida("# Ol¦á", "Ol¦á") { Comandos.titulo(it, 1) }
        ida("‹a\n\nb›", "‹1. a\n\n2. b›") { Comandos.lista(it, Lista.NUMERADA) }
        ida("‹- a\n- b›", "‹- [ ] a\n- [ ] b›") { Comandos.lista(it, Lista.TAREFAS) }
        ida("‹- [ ] a\n- [x] b›", "‹a\nb›") { Comandos.lista(it, Lista.TAREFAS) }
        ida("¦", "- ¦") { Comandos.lista(it, Lista.MARCADORES) }
        ida("a¦", "> a¦") { Comandos.lista(it, Lista.CITACAO) }
        ida("> a¦", "a¦") { Comandos.lista(it, Lista.CITACAO) }
    }

    @Test fun `enter continua ou encerra a lista`() {
        fun enter(de: String, para: String?) = assertEquals(para, Comandos.aoQuebrarLinha(e(de))?.mostrar())
        enter("- a\n¦", "- a\n- ¦")
        enter("- [x] a\n¦", "- [x] a\n- [ ] ¦")
        enter("9. a\n¦\n10. b", "9. a\n10. ¦\n11. b")
        enter("1. a\n¦b\n2. c", "1. a\n2. ¦b\n3. c")
        enter("- a\n- \n¦", "- a\n¦")
        enter("> a\n¦", "> a\n> ¦")
        enter("texto\n¦", null)
        enter("```\n- a\n¦", null)
        enter("\n¦", null)
    }

    @Test fun `recuo e mover linha renumeram`() {
        ida("1. a\n2. b¦\n3. c", "1. a\n    1. b¦\n2. c", Comandos::avancar)
        ida("1. a\n    1. b¦\n2. c", "1. a\n2. b¦\n3. c", Comandos::recuar)
        ida("1. a\n2. b¦", "1. b¦\n2. a") { Comandos.moverLinhas(it, -1) }
        ida("a¦\nb", "b\na¦") { Comandos.moverLinhas(it, 1) }
        ida("a¦", "a¦") { Comandos.moverLinhas(it, 1) }
        ida("‹a\nb›\nc", "c\n‹a\nb›") { Comandos.moverLinhas(it, 1) }
    }

    @Test fun `blocos ficam separados do texto`() {
        ida("oi¦", "oi\n\n```\n¦\n```\n", Comandos::blocoDeCodigo)
        ida("‹a ``` b›", "````\na ``` b¦\n````\n", Comandos::blocoDeCodigo)
        ida("a¦b", "a\n\n---\n¦\nb", Comandos::linhaHorizontal)
        ida("‹x›", "[x](<http://a.b/c d>)¦") { Comandos.linkExterno(it, it.selecionado, "http://a.b/c d") }
        ida("ver¦ isso\n", "ver[^1] isso\n\n[^1]: ¦", Comandos::notaDeRodape)
    }

    @Test fun `tabelas`() {
        val nova = Comandos.novaTabela(Edicao("", 0), 1, 2)
        assertEquals("| ‹Coluna 1› | Coluna 2 |\n| -------- | -------- |\n|          |          |\n", nova.mostrar())
        ida("|a|b|\n|-|-:|\n|c¦|d|", "| a   | b   |\n| --- | --: |\n| c   | d   |\n| ¦    |     |", Comandos::linhaNaTabela)
        ida("|a|b|\n|-|-:|\n|c¦|d|", "| a   |     | b   |\n| --- | --- | --: |\n| c   | ¦    | d   |", Comandos::colunaNaTabela)
        ida("|a|b|\n|-|-:|\n|c¦|d|", "| b   |\n| --: |\n| ‹d›   |", Comandos::excluirColunaDaTabela)
        ida("|a|b|\n|-|-:|\n|c¦|d|", "| ‹a›   | b   |\n| --- | --: |", Comandos::excluirLinhaDaTabela)
        ida("|a¦|\n|-|", "| ‹a›   |\n| :-- |", Comandos::alinharColuna)
        ida("sem | tabela¦", "sem | tabela¦", Comandos::linhaNaTabela)
    }

    @Test fun `barra de um link nao separa celulas`() {
        ida("|a|b|\n|-|-|\n|[[itm_bolo|Bolo]]|d¦|", "| a                 | b   |\n| ----------------- | --- |\n| [[itm_bolo|Bolo]] | d   |\n| ¦                  |     |", Comandos::linhaNaTabela)
        ida("|a|b|\n|-|-|\n|[[itm_bolo|Bo¦lo]]|1 \\| 2|", "| b      |\n| ------ |\n| ‹1 \\| 2› |", Comandos::excluirColunaDaTabela)
        ida("[[itm_bolo|Bolo]]\n---¦", "[[itm_bolo|Bolo]]\n---¦", Comandos::linhaNaTabela)
    }

    @Test fun `linha em branco fica entre paragrafos ou dentro da celula`() {
        ida("a¦b", "a\n\n&nbsp;\n\n¦b", Comandos::linhaEmBranco)
        ida("a¦\n\nb", "a\n\n&nbsp;\n\n¦b", Comandos::linhaEmBranco)
        ida("a\n¦\nb", "a\n\n&nbsp;\n\n¦b", Comandos::linhaEmBranco)
        ida("¦", "&nbsp;\n\n¦", Comandos::linhaEmBranco)
        ida("a\n\n¦b", "a\n\n&nbsp;\n\n¦b", Comandos::linhaEmBranco)
        ida("|a|\n|-|\n|b¦ c|", "|a|\n|-|\n|b<br>¦ c|", Comandos::linhaEmBranco)
        ida("|a|\n|-|\n|b|¦", "|a|\n|-|\n|b<br>¦|", Comandos::linhaEmBranco)
        ida("|a|\n|-|\n¦|b|", "|a|\n|-|\n|<br>¦b|", Comandos::linhaEmBranco)
        ida("|a|\n|-¦|\n|b|", "|a|\n|-¦|\n|b|", Comandos::linhaEmBranco)
    }

    @Test fun `recuo na primeira linha de cada paragrafo`() {
        ida("Era¦ uma", "&emsp;Era¦ uma", Comandos::recuoNaPrimeiraLinha)
        ida("&emsp;Era¦ uma", "Era¦ uma", Comandos::recuoNaPrimeiraLinha)
        ida("‹a\nb\n\nc›", "‹&emsp;a\nb\n\n&emsp;c›", Comandos::recuoNaPrimeiraLinha)
        ida("‹&emsp;a\nb\n\n&emsp;c›", "‹a\nb\n\nc›", Comandos::recuoNaPrimeiraLinha)
        ida("> a¦", "> &emsp;a¦", Comandos::recuoNaPrimeiraLinha)
    }

    @Test fun `comentario some da leitura e volta`() {
        ida("a¦", "a\n\n[//]: # (¦)\n", Comandos::comentario)
        ida("a ‹ver depois› b", "a \n\n[//]: # (ver depois)¦\n\n b", Comandos::comentario)
        ida("‹x (y) \"z\"›", "[//]: # \"x (y) ”z”\"¦\n", Comandos::comentario)
        ida("a\n\n[//]: # (ver¦ depois)", "a\n\nver¦ depois", Comandos::comentario)
        listOf("ver", "x (y)", "x (y) \"z\"", "it's (a) \\", "um\ndois (2)", "[[itm_bolo|Bolo]]").forEach { t ->
            val oculto = Comandos.comentario(Edicao("antes\n\n$t", 7, 7 + t.length)).texto
            assertEquals(oculto, 1, DocumentoMarkdown.ler(oculto).blocos.size)
        }
    }

    @Test fun `email, telefone e mapa`() {
        assertEquals("mailto:nome@exemplo.com", Comandos.enderecoDeEmail(" nome@exemplo.com "))
        assertEquals("tel:+5511900000000", Comandos.enderecoDeTelefone("+55 (11) 90000-0000"))
        assertEquals("geo:0,0?q=Rua+S%C3%A3o+Jos%C3%A9%2C+10+%28fundos%29", Comandos.enderecoNoMapa("Rua São José, 10 (fundos)"))
    }

    @Test fun `legenda fica abaixo da foto`() {
        ida("![a](f.jpg)¦", "![a](f.jpg)\n\n*‹Legenda›*\n", Comandos::legenda)
        ida("![a](<f (1).jpg>)\n\n¦\n\nb", "![a](<f (1).jpg>)\n\n*‹Legenda›*\n\n\n\nb", Comandos::legenda)
        ida("![a](f.jpg)\n‹O bolo\nde domingo›", "![a](f.jpg)\n\n*O bolo de domingo*¦\n", Comandos::legenda)
        ida("texto¦", "texto\n\n*‹Legenda›*\n", Comandos::legenda)
        ida("¦", "*‹Legenda›*\n", Comandos::legenda)
    }

    @Test fun `duplicar e excluir linha`() {
        ida("1. a¦\n2. b", "1. a\n2. a¦\n3. b", Comandos::duplicarLinhas)
        ida("‹a\nb›\nc", "a\nb\n‹a\nb›\nc", Comandos::duplicarLinhas)
        ida("a\nb¦\nc", "a\n¦c", Comandos::excluirLinhas)
        ida("a\nb¦", "a¦", Comandos::excluirLinhas)
        ida("a¦", "¦", Comandos::excluirLinhas)
        ida("¦", "¦", Comandos::excluirLinhas)
        ida("1. a¦\n2. b\n3. c", "¦1. b\n2. c", Comandos::excluirLinhas)
        ida("1. a\n2. b¦\n3. c", "1. a\n¦2. c", Comandos::excluirLinhas)
        ida("‹a\nb›\nc", "¦c", Comandos::excluirLinhas)
    }

    @Test fun `limpar formatacao`() {
        ida("## **a** _b¦_ ~~c~~ `d`", "a b¦ c d", Comandos::limparFormatacao)
        ida("***muito¦***", "muito¦", Comandos::limparFormatacao)
        ida("**a** ‹**b**› **c**", "**a** ‹b› **c**", Comandos::limparFormatacao)
        ida("um **‹dois›** três", "um ‹dois› três", Comandos::limparFormatacao)
        ida("# Um ‹*dois*›", "# Um ‹dois›", Comandos::limparFormatacao)
        ida("‹> **a**\n- *b*›", "‹a\n- b›", Comandos::limparFormatacao)
        ida("- **[[itm_a_b|c_d_e]]** ¦e 2 * 3", "- [[itm_a_b|c_d_e]] ¦e 2 * 3", Comandos::limparFormatacao)
        ida("```\n**a¦** `b`\n```", "```\n**a¦** `b`\n```", Comandos::limparFormatacao)
        ida("simples¦", "simples¦", Comandos::limparFormatacao)
    }

    @Test fun `busca na colinha ignora acentos e junta palavras`() {
        fun achados(t: String) = procurarNaColinha(t).flatMap { g -> g.exemplos.map { it.nome } }
        assertEquals(COLINHA.sumOf { it.exemplos.size }, achados(" ").size)
        assertEquals(listOf("Linha em branco extra"), achados("nbsp"))
        assertEquals(listOf("Subtarefas"), achados("LISTAS remedios"))
        assertEquals(emptyList<String>(), achados("xyzw"))
    }

    @Test fun `tarefa e marcada pela linha`() {
        assertEquals("a\n  - [x] b", Comandos.alternarTarefa("a\n  - [ ] b", 1))
        assertEquals("1. [ ] b", Comandos.alternarTarefa("1. [X] b", 0))
        assertNull(Comandos.alternarTarefa("a", 0))
        assertNull(Comandos.alternarTarefa("a", 5))
    }

    @Test fun `historico agrupa por palavra e desfaz comandos`() {
        val editor = EstadoEditor("")
        "oi eu".forEach { c -> editor.texto.plus(c).let { editor.aoDigitar(TextFieldValue(it, TextRange(it.length))) } }
        editor.selecionar(0, 2)
        editor.aplicar { Comandos.envolver(it, "**") }
        assertEquals("**oi** eu", editor.texto)
        editor.desfazer(); assertEquals("oi eu", editor.texto)
        editor.desfazer(); assertEquals("oi ", editor.texto)
        editor.desfazer(); assertEquals("", editor.texto)
        assertEquals(false, editor.podeDesfazer)
        repeat(3) { editor.refazer() }
        assertEquals("**oi** eu", editor.texto)
        editor.selecionar(editor.texto.length)
        editor.aplicar { Comandos.inserir(it, "!") }
        assertEquals(false, editor.podeRefazer)
    }

    @Test fun `enter no teclado passa pela continuacao de lista`() {
        val editor = EstadoEditor("- a")
        editor.aoDigitar(TextFieldValue("- a\n", TextRange(4)))
        assertEquals("- a\n- ", editor.texto)
        assertEquals(TextRange(6), editor.valor.selection)
        editor.desfazer()
        assertEquals("- a", editor.texto)
    }

    @Test fun `texto extraido de uma foto se le como estava nela`() {
        val linhas = listOf(
            "# 3 portas", "127 V* 60 Hz*", "---", "TOTAL", "===", "- - -", "> 5 kg", "&nc;", "&fcf;", "&bcopiar; x", "[[itm_a1|Bolo]]", "[^1] e [a](b)", "[a]: b",
            "```", "~~~", "a ~~b~~ `c`", "C:\\*.txt", "<b>x</b> <!-- y", "__init__ _a_", "&amp; &#35;", "| a | b |", "--- | ---", "|---|---|", "    recuo", "####### x",
        )
        fun conferir(texto: List<String>) {
            val d = DocumentoMarkdown.ler(TextoPorArquivo.porNaNota("Antes.", texto.joinToString("\n")))
            assertEquals(listOf("Antes.", texto.joinToString(" ") { it.trim() }), d.blocos.map { textoPuro(it, d.links) })
            assertEquals(emptySet<Int>(), d.quebras)
        }
        conferir(linhas)
        linhas.forEach { conferir(listOf(it)); conferir(listOf("a", it, "b")) }
    }

    @Test fun `novo cartao quebra a leitura, sem mudar as linhas das tarefas`() {
        ida("a¦b", "a\n\n&nc;\n\n¦b", Comandos::novoCartao)
        ida("|a|\n|-|\n|b¦|\n\nc", "|a|\n|-|\n|b|\n\n&nc;\n\n¦c", Comandos::novoCartao)
        fun partes(texto: String) = DocumentoMarkdown.ler(texto, "Nota").let { d -> d.blocos.map { textoPuro(it, d.links) } to d.quebras }
        assertEquals(listOf("a", "b", "c") to setOf(1, 2), partes("a\n\n&nc;\n\nb\n&nc;\nc"))
        // No começo, no fim ou repetida, não deixa cartão vazio.
        assertEquals(listOf("a", "b") to setOf(1), partes("# Nota\n&nc;\na\n\n&nc;\n\n&nc;\nb\n\n&nc;"))
        assertEquals(listOf("a &nc; b") to emptySet<Int>(), partes("a &nc; b"))
        assertEquals(emptySet<Int>(), partes("```\n&nc;\n```\n\n    &nc;").second)
        // Termina a lista em que estiver, e a tarefa seguinte continua apontando para a linha dela.
        val d = DocumentoMarkdown.ler("- [ ] x\n&nc;\n- [ ] [[itm_a1|y]]")
        assertEquals(2 to setOf(1), d.blocos.size to d.quebras)
        assertEquals(2, d.blocos[1].firstChild.sourceSpans.first().lineIndex)
        assertEquals(listOf(Estilo.ESPACO to "&nc;"), Realce.trechos("  &nc;\nx &nc;").map { it.estilo to "  &nc;\nx &nc;".substring(it.inicio, it.fim) })
        assertEquals(listOf("Novo cartão", "Cartão que abre e fecha"), procurarNaColinha("&nc;").flatMap { g -> g.exemplos.map { it.nome } })
    }

    @Test fun `botoes em linhas seguidas viram um bloco so`() {
        fun partes(texto: String) = DocumentoMarkdown.ler(texto).let { d -> d.blocos.map { b -> (b as? GrupoDeBotoes)?.botoes?.map { it.rotulo } ?: textoPuro(b, d.links) } }
        assertEquals(listOf("a", listOf("x", "N"), listOf("Bolo"), "b"), partes("a\n&bcopiar; x\n&blink; y.com | N\n\n&bnota; [[itm_a1|Bolo]]\nb"))
        assertEquals(listOf("a &bcopiar; x"), partes("a &bcopiar; x"))
        assertEquals(listOf("&bcopiar;"), partes("&bcopiar;"))
        // Dentro de um item de lista, e sem mudar a linha da tarefa seguinte.
        val d = DocumentoMarkdown.ler("- [ ] x\n  &bcopiar; y\n- [ ] [[itm_a1|z]]")
        assertEquals(1, d.blocos.size)
        assertEquals(1, d.blocos[0].firstChild.filhos().filterIsInstance<GrupoDeBotoes>().size)
        assertEquals(2, d.blocos[0].lastChild.sourceSpans.first().lineIndex)
        assertEquals(listOf("N"), resumir(DocumentoMarkdown.ler("&bcopiar; x | N").blocos, emptyList()).map { it.texto })
        fun r(t: String) = Realce.trechos(t).map { it.estilo to t.substring(it.inicio, it.fim) }
        assertEquals(listOf(Estilo.ESPACO to "&bcopiar;"), r("&bcopiar; **x** | N"))
        assertEquals(listOf(Estilo.ESPACO to "&bnota;", Estilo.LINK_INTERNO to "[[itm_a1|z]]"), r("&bnota; [[itm_a1|z]] | N"))
        assertEquals(listOf("Botão de copiar", "Botões lado a lado"), procurarNaColinha("&bcopiar;").flatMap { g -> g.exemplos.map { it.nome } })
    }

    @Test fun `por um botao na nota`() {
        val x = BotaoDaNota(BotaoDaNota.Tipo.COPIAR, "x")
        ida("¦", "&bcopiar; x\n¦") { Comandos.botao(it, x) }
        // O segundo fica ao lado do primeiro.
        ida("&bcopiar; y\n¦", "&bcopiar; y\n&bcopiar; x\n¦") { Comandos.botao(it, x) }
        ida("&bcopiar; ¦y", "&bcopiar; y\n&bcopiar; x\n¦") { Comandos.botao(it, x) }
        ida("a¦b\nc", "ab\n\n&bcopiar; x\n¦\nc") { Comandos.botao(it, x) }
        ida("a\n¦\nc", "a\n\n&bcopiar; x\n¦\nc") { Comandos.botao(it, x) }
        ida("|a|\n|-|\n|b¦|", "|a|\n|-|\n|b|\n\n&bcopiar; x\n¦") { Comandos.botao(it, x) }
        ida("a\n\n‹x›", "a\n\n&bcopiar; x\n¦") { Comandos.botao(it, x) }
        ida("senha ‹x›", "senha x\n\n&bcopiar; x\n¦") { Comandos.botao(it, x) }
    }

    @Test fun `marca de fechar vale para o cartao inteiro`() {
        fun cartoes(texto: String) = DocumentoMarkdown.ler(texto, "Nota").cartoes.map { it.linha to it.fechado }
        assertEquals(listOf(null to false), cartoes("a\n\nb"))
        assertEquals(listOf(1 to false, 7 to true, null to false), cartoes("a\n&fca;\n\n&nc;\n\nb\n\n&fcf;\n&nc;\nc"))
        // A primeira marca vale; dentro de código não é marca.
        assertEquals(listOf(4 to true), cartoes("```\n&fca;\n```\n\n&fcf;\n&fca;\na"))
        assertEquals(listOf(2 to true), cartoes("# Nota\n\n&fcf;\n\na"))
        assertEquals(listOf("a", "b"), DocumentoMarkdown.ler("a\n&fca;\nb").let { d -> d.blocos.map { textoPuro(it, d.links) } })
        assertEquals("a\n&fcf;\n```\n&fca;\n```", Comandos.alternarCartao("a\n&fca;\n```\n&fca;\n```", 1))
        assertEquals("  &fca; ", Comandos.alternarCartao("  &fcf; ", 0))
        assertEquals(null, Comandos.alternarCartao("a", 0))
        assertEquals(null, Comandos.alternarCartao("a", 5))
        assertEquals(listOf(Estilo.ESPACO to "&fcf;"), Realce.trechos("&fcf;\nx &fca;").map { it.estilo to "&fcf;\nx &fca;".substring(it.inicio, it.fim) })
        assertEquals(listOf("Cartão que abre e fecha"), procurarNaColinha("&fcf;").flatMap { g -> g.exemplos.map { it.nome } })
    }

    @Test fun `botao de fechar poe a marca uma vez por cartao`() {
        // No fim do parágrafo do cursor.
        ida("a¦b\nc\n\nd", "ab\nc\n\n&fca;\n\n¦d", Comandos::cartaoQueFecha)
        ida("## T¦", "## T\n\n&fca;\n\n¦", Comandos::cartaoQueFecha)
        // Já tem: mostra onde está.
        ida("a¦\n\n&fcf;", "a\n\n‹&fcf;›", Comandos::cartaoQueFecha)
        ida("&fca;\na\n\n&nc;\n\nb¦", "&fca;\na\n\n&nc;\n\nb\n\n&fca;\n\n¦", Comandos::cartaoQueFecha)
    }

    @Test fun `ordem dos cartoes`() {
        fun montar(texto: String, vararg ordem: Int) = OrdemDosCartoes(texto, "Nota").montar(ordem.toList())
        val texto = "# Nota\n\nIntro\n\n&nc;\n\n## A\n&fcf;\n\ntexto\n&nc;\n## B\n"
        assertEquals(texto, montar(texto, 0, 1, 2))
        assertEquals("# Nota\n\n## B\n\n&nc;\n\nIntro\n&nc;\n## A\n&fcf;\n\ntexto\n", montar(texto, 2, 0, 1))
        // Marca repetida vai junto do cartão de antes; no começo, fica.
        assertEquals("&nc;\nb\n&nc;\na\n&nc;", montar("&nc;\na\n&nc;\n&nc;\nb", 1, 0))
        // Código sem fim não pode engolir os outros cartões.
        assertEquals("```\nx\n```\n&nc;\na", montar("a\n&nc;\n```\nx", 1, 0))
        assertEquals(false, OrdemDosCartoes("a\n\n&nc;", null).vale)
        assertEquals(false, OrdemDosCartoes("", null).vale)
        val vistos = OrdemDosCartoes("## A\n- [x] um\n- dois\n\n&nc;\n\n**x**\ny\n\n&nc;\n\n![f](a.png)", null).vistos
        assertEquals(listOf("A", null, null), vistos.map { it.titulo })
        assertEquals(listOf(listOf("um" to true, "• dois" to null), listOf("x" to null, "y" to null), listOf("Foto: f" to null)), vistos.map { v -> v.linhas.map { it.texto to it.marcada } })
    }

    @Test fun `realce e busca`() {
        fun r(t: String) = Realce.trechos(t).filter { it.estilo != Estilo.MARCA }.map { it.estilo to t.substring(it.inicio, it.fim) }
        assertEquals(listOf(Estilo.NEGRITO to "**b**", Estilo.ITALICO to "*i*", Estilo.TACHADO to "~~t~~"), r("**b** *i* ~~t~~"))
        assertEquals(listOf(Estilo.CODIGO to "`**x**`", Estilo.LINK_INTERNO to "[[itm_a_b|c_d_e]]"), r("`**x**` [[itm_a_b|c_d_e]]"))
        assertEquals(listOf(Estilo.CODIGO to "```", Estilo.CODIGO to "# x", Estilo.CODIGO to "```", Estilo.TITULO to "# y"), r("```\n# x\n```\n# y"))
        assertEquals(emptyList<Any>(), r("2 * 3 * 4 e snake_case_nome"))
        assertEquals(listOf(Estilo.ESPACO to "&nbsp;", Estilo.CODIGO to "`&nbsp;`"), r("&nbsp;\n`&nbsp;` &amp;"))
        assertEquals("b-b", substituirTudo(Edicao("A-a", 0), "a", "b").texto)
        assertEquals("aaaa", substituirTudo(Edicao("aa", 0), "a", "aa").texto)
    }

    @Test fun `so esconde o titulo que repete o nome da nota`() {
        fun titulos(corpo: String) = sumario(corpo, "Bolo de fubá").map { it.titulo to it.bloco }
        assertEquals(listOf("Preparo" to 1), titulos("\n# Bolo de Fubá \ntexto\n## Preparo"))
        assertEquals(listOf("Bolo" to 0), titulos("# Bolo\ntexto"))
        assertEquals(listOf("Bolo de fubá" to 0), titulos("## Bolo de fubá"))
        assertEquals(listOf("Bolo de fubá" to 1), titulos("antes\n# Bolo de fubá"))
        // Um link no título continua à vista.
        assertEquals(listOf("Bolo de fubá" to 0), titulos("# [[itm_a1|Bolo de fubá]]"))
    }
}

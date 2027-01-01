package com.notas.offline

import com.notas.offline.ui.TemaNotas
import com.notas.offline.ui.ComCores
import com.notas.offline.editorreader.Escolha
import com.notas.offline.editorreader.CampoDeTexto
import com.notas.offline.editorreader.BotaoTexto
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.doubleClick
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performScrollToNode
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.notas.offline.arquivos.ArquivoJaExiste
import com.notas.offline.arquivos.Caminho
import com.notas.offline.captureocr.Entrada
import com.notas.offline.captureocr.Reconhecedor
import com.notas.offline.editorreader.ItemDeMenu
import com.notas.offline.editorreader.Menu
import com.notas.offline.editorreader.caixaDeTexto
import com.notas.offline.editorreader.cursorSobre
import com.notas.offline.editorreader.destaqueEmTexto
import com.notas.offline.ui.cores
import com.notas.offline.ui.esquema
import com.notas.offline.ui.esquemaDosPaineis
import com.notas.offline.indexgraph.LeitorLinks
import com.notas.offline.saf.ArquivosSaf
import com.notas.offline.saf.Pasta
import com.notas.offline.saf.PastasEscolhidas
import com.notas.offline.saf.RecusaPasta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class AppTest {
    @get:Rule val tmp = TemporaryFolder()
    @get:Rule val tela = createEmptyComposeRule()
    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private val pastaDasNotas get() = File(tmp.root, "Notas")

    private fun arvore(pasta: String): Uri = DocumentsContract.buildTreeDocumentUri(AUTORIDADE, "primary:$pasta")

    private fun novaNota(modelo: String = "Nova nota") {
        tocar("Adicionar")
        esperar("Digitalizar documento")
        tela.onNodeWithText(modelo).performClick()
        esperar("Título")
    }

    @Before fun preparar() {
        Disco.criarReconhecedor = { Reconhecedor { arquivo -> "texto lido de ${arquivo.name}" } }
        Disco.capaDoPdf = { _, _ -> null }
        Disco.criarFolhas = { FolhasEmImagem() }
        // O FileProvider guarda as pastas do primeiro teste, e cada teste tem as suas.
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        pastaDasNotas.mkdir()
        ProvedorFalso.raiz = tmp.root
        ProvedorFalso.aoListar = {}
        Robolectric.buildContentProvider(ProvedorFalso::class.java).create(ProviderInfo().apply {
            authority = AUTORIDADE
            exported = true
            grantUriPermissions = true
            readPermission = Manifest.permission.MANAGE_DOCUMENTS
            writePermission = Manifest.permission.MANAGE_DOCUMENTS
        })
    }

    /** O app abre na Entrada; quase todos os testes usam a lista completa. */
    private fun abrirApp(nasNotas: Boolean = true): ActivityScenario<PrincipalActivity> = ActivityScenario.launch(PrincipalActivity::class.java).onActivity {
        modelo(it).escolherPasta(Pasta.NOTAS, arvore("Notas"))
    }.also { cenario ->
        if (nasNotas) {
            esperar("Entrada")
            aba("Notas")
            cenario.onActivity { modelo(it).chip = "" }
        }
    }

    private fun modelo(atividade: PrincipalActivity) = ViewModelProvider(atividade)[NotasViewModel::class.java]
    private fun campo(i: Int) = tela.onAllNodes(hasSetTextAction())[i]
    /** Um filtro pode ter o mesmo nome de uma aba. */
    private fun naBarra(nome: String) = hasText(nome) and isSelectable() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun aba(nome: String) = tela.onNode(naBarra(nome)).performClick()
    /** Espera a tela chegar: no Mural, o texto da nota já aparece no cartão, antes de ela abrir. */
    private fun tocar(descricao: String) {
        tela.waitUntil(10_000) { tela.onAllNodes(hasContentDescription(descricao)).fetchSemanticsNodes().isNotEmpty() }
        tela.onNodeWithContentDescription(descricao).performClick()
    }

    /** O campo do texto só chega depois da animação, e um texto longo é medido antes em outra thread. */
    private fun esperarEdicao() {
        tela.waitUntil(10_000) { tela.onAllNodes(hasSetTextAction() and androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().isNotEmpty() }
        tela.waitForIdle()
    }

    /** O que a pessoa escreveu no título não pode sumir quando o Android encerra o app no meio da edição. */
    @Test fun `titulo novo sobrevive ao rascunho recuperado`() {
        for (comTexto in listOf(false, true)) {
            File(pastaDasNotas, "notas").mkdirs()
            val arquivo = File(pastaDasNotas, "notas/horta.md").apply { writeText("---\nid: itm_horta1\ntitulo: Horta\n---\nPlantar em março") }
            abrirApp().use {
                esperar("Horta")
                tela.onNodeWithText("Horta").performClick()
                tocar("Editar")
                esperar("Salvar")
                campo(0).performTextReplacement("Horta nova")
                if (comTexto) campo(1).performTextReplacement("Plantar em abril")
                tela.waitForIdle()
            }
            tela.waitUntil(10_000) { File(contexto.filesDir, "rascunho.json").exists() }
            ActivityScenario.launch(PrincipalActivity::class.java).use {
                esperar("Salvar")
                tela.onNodeWithText("Salvar").performClick()
                esperarNoArquivo("notas/horta.md", "titulo: Horta nova")
                assertTrue(arquivo.readText().endsWith(if (comTexto) "Plantar em abril" else "Plantar em março"))
                tela.waitUntil(10_000) { !File(contexto.filesDir, "rascunho.json").exists() }
            }
        }
    }

    @Test fun `titulo ao abrir o que foi compartilhado, fixar na entrada e menu da lixeira`() {
        fun nota(caminho: String, id: String, titulo: String, minuto: Int) = File(pastaDasNotas, caminho).apply {
            parentFile!!.mkdirs()
            writeText("---\nid: $id\ntitulo: $titulo\n---\nTexto de $titulo")
            setLastModified(1_700_000_000_000 + minuto * 60_000)
        }
        nota("caixa-de-entrada/pao--2026-12-31.md", "itm_pao1", "Pão caseiro", 1)
        nota("caixa-de-entrada/cola.md", "itm_cola1", "Cola branca", 5)
        nota("lixeira/velha.md", "itm_velha1", "Conta antiga", 2)
        abrirApp(nasNotas = false).use { cenario ->
            fun titulos() = mutableListOf<String>().also { lista -> cenario.onActivity { a -> modelo(a).estado.value.entrada.mapTo(lista) { it.titulo } } }.toList()
            esperar("Cola branca")
            assertEquals(listOf("Cola branca", "Pão caseiro"), titulos())
            cenario.onActivity { modelo(it).abrirCaminho("caixa-de-entrada/pao--2026-12-31.md") }
            tocar("Mais opções")
            cenario.onActivity { assertEquals("Pão caseiro", modelo(it).estado.value.aberta!!.titulo) }
            tela.onNodeWithText("Ver ligações").assertExists()
            tela.onNodeWithText("Fixar no topo").performClick()
            tela.waitUntil(10_000) { titulos() == listOf("Pão caseiro", "Cola branca") }
            cenario.onActivity { modelo(it).fechar(); modelo(it).abrirLixeira() }
            esperar("Conta antiga")
            tela.onNodeWithText("Ver").performClick()
            tocar("Mais opções")
            esperar("Compartilhar como texto")
            tela.onNodeWithText("Ver ligações").assertDoesNotExist()
        }
    }

    @Test fun `toda pasta escolhida fica fora da galeria`() {
        File(tmp.root, "Outra").mkdir()
        abrirApp(nasNotas = false).use { cenario ->
            tela.waitUntil(10_000) { File(pastaDasNotas, ".nomedia").isFile }
            cenario.onActivity { modelo(it).escolherPasta(Pasta.NOTAS, arvore("Outra")) }
            tela.waitUntil(10_000) { File(tmp.root, "Outra/.nomedia").isFile }
            assertEquals(0L, File(tmp.root, "Outra/.nomedia").length())
        }
    }

    @Test fun `avisos dizem de quantas notas falam`() {
        File(pastaDasNotas, "caixa-de-entrada").mkdirs()
        for (i in 1..3) File(pastaDasNotas, "caixa-de-entrada/n$i.md").writeText("---\nid: itm_n$i\ntitulo: Nota $i\n---\ntexto")
        abrirApp(nasNotas = false).use { cenario ->
            esperar("Nota 1")
            fun aviso(esperado: String, acao: (com.notas.offline.NotasViewModel) -> Unit) {
                cenario.onActivity { acao(modelo(it)) }
                var visto: String? = null
                tela.waitUntil(10_000) { cenario.onActivity { visto = modelo(it).estado.value.mensagem }; visto == esperado }
            }
            fun marcar(m: com.notas.offline.NotasViewModel, n: Int) = m.estado.value.entrada.take(n).forEach { m.marcar(it.caminho) }
            aviso("3 notas receberam #casa.") { marcar(it, 3); it.marcarSelecao(listOf("casa")) }
            tela.waitUntil(10_000) { (1..3).all { "casa" in File(pastaDasNotas, "caixa-de-entrada/n$it.md").readText() } }
            aviso("1 nota foi para a lixeira.") { marcar(it, 1); it.selecaoParaLixeira() }
            tela.waitUntil(10_000) { var n = 0; cenario.onActivity { n = modelo(it).estado.value.entrada.size }; n == 2 }
            aviso("2 notas saíram da caixa de entrada.") { marcar(it, 2); it.tirarSelecaoDaEntrada() }
        }
    }

    @Test fun `criar, reler, editar e proteger de edicao externa`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/compras.md").writeText("""
            # Compras
            Texto com **negrito**, *itálico*, ~~tachado~~, `código` e [site](https://exemplo.com).
            - [ ] leite
            - [x] ovos
                1. caipira
            > Uma citação

            | Item | Preço |
            |---|--:|
            | leite | 5,00 |
            | **ovos** | 12,00 |

            ```kotlin
            val x = 1
            ```
            Ver [[itm_nada|Receita *sumida*]][^1]

            [^1]: nota de rodapé
        """.trimIndent())
        abrirApp().use {
            esperar("Compras")
            foto("1-inicio")
            assertTrue(File(pastaDasNotas, "_sistema/templates").isDirectory)

            novaNota()
            campo(0).performTextInput("Pão de queijo")
            campo(1).performTextInput("## Preparo")
            campo(1).performTextInput("\n- misturar")
            campo(1).performTextInput("\n")
            campo(1).performTextInput("assar 30 min\n")
            tocar("Negrito")
            campo(1).performTextInput("quente")
            // O link com [[ dá um ID à nota de destino, que ainda não tinha.
            campo(1).performTextInput(" [")
            campo(1).performTextInput("[")
            esperar("Ligar a outra nota")
            tela.onNode(hasText("notas/compras.md", substring = true)).performClick()
            esperar("Nota inteira")
            tela.onNodeWithText("Nota inteira").performClick()
            esperar("|Compras]]")
            foto("2-editor")
            tocar("Prévia")
            foto("3-previa")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            val arquivo = File(pastaDasNotas, "caixa-de-entrada").listFiles()!!.single()
            assertTrue(arquivo.name, arquivo.name.matches(Regex("pao-de-queijo--\\d{4}-\\d{2}-\\d{2}\\.md")))
            val id = Regex("id: (itm_\\w{26})").find(File(pastaDasNotas, "notas/compras.md").readText())!!.groupValues[1]
            val texto = arquivo.readText()
            assertTrue(texto, texto.matches(Regex("(?s)---\nid: itm_\\w{26}\ntitulo: Pão de queijo\n---\n## Preparo\n- misturar\n- assar 30 min\n.*")))
            assertTrue(texto, "[[$id|Compras]]" in texto)

            tocar("Editar")
            arquivo.appendText("\neditado no PC")
            campo(1).performTextReplacement("minha edição")
            tela.onNodeWithText("Salvar").performClick()
            esperar("mudou fora do app")
            assertTrue(arquivo.readText().endsWith("editado no PC"))
            tela.onNodeWithText("Salvar como nova").performClick()
            esperar("Editar", descricao = true)
            assertEquals(2, arquivo.parentFile!!.list()!!.size)
            assertTrue(arquivo.readText().endsWith("editado no PC"))

            tocar("Voltar")
            // O título também está na nota que se fecha; "Compras" só existe na lista.
            esperar("Compras")
            esperar("Pão de queijo (minha versão)")
            tela.onNodeWithText("Compras").performClick()
            esperar("Uma citação")
            foto("4-leitura")
            tocar("leite")
            // Durante a troca atômica o arquivo fica sem o nome final por um instante.
            tela.waitUntil(10_000) { runCatching { "- [x] leite" in File(pastaDasNotas, "notas/compras.md").readText() }.getOrDefault(false) }
        }
    }

    @Test @Config(qualifiers = "w411dp-h15900dp-xhdpi")
    fun `colinha mostra todos os exemplos`() {
        abrirApp().use {
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            tocar("Colinha de Markdown")
            esperar("Negrito e itálico")
            esperar("Do caderno da família.")
            esperar("Botões lado a lado")
            fun nadaFalta() = tela.onAllNodes(hasText("não encontrada", substring = true)).fetchSemanticsNodes().let { assertEquals(0, it.size) }
            nadaFalta()
            foto("7-colinha")
            tela.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollToNode(hasText("Foto com legenda"))
            esperar("Descrição da foto")
            esperar("Cartão que abre e fecha")
            // Os últimos já não cabem na maior tela que o teste consegue montar.
            tela.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollToNode(hasText("Título com iguais", substring = true))
            nadaFalta()
            tocar("Fechar")
            esperar("Escreva em Markdown")
        }
    }

    @Test fun `colinha fecha o teclado e tem busca`() {
        abrirApp().use {
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            campo(1).performTextInput("Antes\n\n&nbsp;\n\nDepois")
            tela.onNode(isFocused()).assertExists()
            foto("39-espaco-no-editor")
            tocar("Colinha de Markdown")
            esperar("Buscar na colinha")
            tela.waitForIdle()
            tela.onAllNodes(isFocused() and hasSetTextAction()).fetchSemanticsNodes().let { assertEquals(0, it.size) }
            foto("40-colinha")
            tela.onNode(hasSetTextAction() and hasText("Buscar na colinha")).performTextInput("temporizador cozinha")
            esperar("Asse por 30 minutos")
            tela.onNodeWithText("Negrito").assertDoesNotExist()
            foto("41-colinha-busca")
            tocar("Limpar")
            esperar("Negrito")
            tocar("Fechar")
            esperar("Antes")
            tela.waitForIdle()
            campo(1).assert(isFocused())
        }
    }

    private fun notaLonga() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/viagem.md").writeText(
            "---\nid: itm_viagem\ntitulo: $TITULO_LONGO\ntags: [viagem, família, minas]\n---\nQuatro dias entre Ouro Preto e Tiradentes.\n\n" +
                (1..6).joinToString("\n\n") { "${"#".repeat(it)} Nível $it\n" + "Sexta em Ouro Preto, com almoço no centro. ".repeat(8) } + "\n\nFim do texto",
        )
        File(pastaDasNotas, "notas/planos.md").writeText("---\nid: itm_planos\ntitulo: Planos\n---\nVer [[itm_viagem|Viagem]]")
    }

    @Test fun `titulo inteiro no alto, uma linha ao rolar, e tags no fim`() {
        notaLonga()
        abrirApp().use {
            esperar("Planos")
            tela.onNodeWithText(TITULO_LONGO).performClick()
            esperar("Editar", descricao = true)
            esperar("Quatro dias")
            tela.waitForIdle()
            fun altura() = tela.onNodeWithText(TITULO_LONGO).fetchSemanticsNode().size.height
            val inteiro = altura()
            foto("42-titulo-inteiro")
            tela.onNodeWithText("#viagem").assertDoesNotExist()
            val lista = tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            repeat(6) { lista.performTouchInput { swipeUp() }; tela.waitForIdle() }
            assertTrue("$inteiro ${altura()}", altura() * 2 < inteiro)
            val y = { texto: String -> tela.onNodeWithText(texto).fetchSemanticsNode().boundsInRoot.top }
            assertTrue(y("Fim do texto") < y("#viagem") && y("#viagem") < y("Referenciado em"))
            foto("43-tags-no-fim")
            repeat(8) { lista.performTouchInput { swipeDown() }; tela.waitForIdle() }
            assertEquals(inteiro, altura())
            // Ir a uma seção pelo sumário também encolhe a barra.
            tocar("Sumário")
            tela.onAllNodesWithText("Nível 4").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            tela.waitUntil(10_000) { altura() * 2 < inteiro }
            foto("44-secao")
        }
    }

    @Test @Config(qualifiers = "+night") fun `titulo curto no escuro`() {
        notaLonga()
        abrirApp().use {
            esperar("Planos")
            tela.onNodeWithText("Planos").performClick()
            esperar("Editar", descricao = true)
            foto("45-titulo-curto-escuro")
        }
    }

    @Test fun `titulo da edicao fica fora do cartao, como na leitura`() {
        notaLonga()
        abrirApp().use {
            esperar("Planos")
            tela.onNodeWithText("Planos").performClick()
            esperar("Editar", descricao = true)
            tela.waitForIdle()
            val lido = tela.onNodeWithText("Planos").fetchSemanticsNode().boundsInRoot
            foto("70-leitura")
            tocar("Editar")
            esperar("Salvar")
            tela.waitForIdle()
            campo(0).fetchSemanticsNode().boundsInRoot.let { assertEquals(lido.topLeft to lido.height, it.topLeft to it.height) }
            tela.onNodeWithContentDescription("Modo foco").assertDoesNotExist()
            foto("71-edicao")
            campo(0).performTextReplacement("Planos de julho")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            esperarNoArquivo("notas/planos.md", "titulo: Planos de julho")
        }
    }

    @Test fun `na edicao o titulo vai para a barra ao rolar e volta`() {
        notaLonga()
        abrirApp().use {
            esperar("Planos")
            tela.onNodeWithText(TITULO_LONGO).performClick()
            esperar("Editar", descricao = true)
            esperar("Quatro dias")
            tocar("Editar")
            esperar("Salvar")
            // A edição de uma nota longa abre no fim do texto, onde está o cursor.
            tela.waitForIdle()
            assertEquals(1, tela.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
            tela.onNodeWithText(TITULO_LONGO).assertIsDisplayed()
            foto("72-edicao-rolada")
            // Devagar, porque dois toques seguidos no mesmo lugar são o gesto de selecionar.
            repeat(12) { tela.onRoot().performTouchInput { swipe(Offset(right - 30f, centerY - 200), Offset(right - 30f, centerY + 500), 600) }; tela.waitForIdle() }
            campo(0).assert(hasText(TITULO_LONGO)).assertIsDisplayed()
            foto("73-edicao-no-alto")
            tocar("Buscar na nota")
            esperar("Substituir por")
            foto("79-buscando")
            tocar("Fechar busca")
            tocar("Prévia")
            tela.waitForIdle()
            foto("80-previa")
        }
    }

    @Test fun `nota muito longa entra na edicao pelo fim, e o campo so chega depois da troca`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/longa.md").writeText(
            "---\ntitulo: Longa\n---\nComeço da nota.\n\n" + (1..150).joinToString("\n\n&nc;\n\n") { "## Parte $it\n\n" + "Uma frase **comum** da parte $it. ".repeat(6) } + "\n\nÚltima linha.",
        )
        abrirApp().use {
            tocarNoTexto("Longa")
            esperar("Editar", descricao = true)
            tela.waitForIdle()
            tela.mainClock.autoAdvance = false
            tocar("Editar")
            repeat(10) { i ->
                tela.mainClock.advanceTimeByFrame()
                assertEquals("quadro $i", 0, tela.onAllNodes(hasSetTextAction() and hasText("Última linha", substring = true)).fetchSemanticsNodes().size)
            }
            foto("204-entrando")
            tela.mainClock.autoAdvance = true
            esperarEdicao()
            tela.onAllNodes(hasSetTextAction()).assertCountEquals(1)
            foto("205-na-edicao")
        }
    }

    @Test fun `segurar um botao mostra o nome e nao aciona`() {
        abrirApp().use {
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            campo(1).performTextInput("palavra")
            tela.mainClock.autoAdvance = false
            val botao = tela.onNodeWithContentDescription("Negrito")
            botao.performTouchInput { down(center) }
            tela.mainClock.advanceTimeBy(800)
            tela.onNodeWithText("Negrito").assertDoesNotExist()
            tela.mainClock.advanceTimeBy(500)
            tela.onNodeWithText("Negrito").assertExists()
            fotoDeCima("82-nome-do-botao")
            botao.performTouchInput { up() }
            tela.mainClock.autoAdvance = true
            tela.waitForIdle()
            tela.onNodeWithText("palavra").assertExists()
        }
    }

    @Test fun `botoes novos da barra`() {
        abrirApp().use {
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            campo(1).performTextInput("25 m")
            tela.onNodeWithContentDescription("Símbolos").performScrollTo().performClick()
            esperar("ao quadrado", descricao = true)
            fotoDeCima("81-simbolos")
            tocar("ao quadrado")
            esperar("25 m²")
            foto("74-barra")
            tela.onNodeWithContentDescription("Duplicar linha").performScrollTo().performClick()
            esperar("25 m²\n25 m²")
            tela.onNodeWithContentDescription("Excluir linha").performScrollTo().performClick()
            tela.onNodeWithContentDescription("Linha em branco").performScrollTo().performClick()
            esperar("25 m²\n\n&nbsp;\n\n")
            foto("75-barra-meio")
            tela.onNodeWithContentDescription("E-mail, telefone e mapa").performScrollTo().performClick()
            esperar("Telefone")
        }
    }

    private fun notaComCores() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/reforma.md").writeText(
            "---\nid: itm_reforma\ntitulo: Reforma da sala\ntags: [casa]\n---\nA parede principal fica em #2D9E44 e as outras em #F4F1EA, para a sala parecer maior.\n\n" +
                "# Principal: #1A73E9\n- Porta: **#DC3546**\n- Rodapé: #FFF\n- Pedido #123 e `#FFF` e [#D63384](https://exemplo.com)\n\n| Nome | Código |\n|---|---|\n| Turquesa | #00887A |\n| Preto | #000000 |",
        )
    }

    @Test fun `cor vira chip na leitura`() {
        notaComCores()
        abrirApp().use {
            esperar("Reforma da sala")
            tela.onNodeWithText("Reforma da sala").performClick()
            esperar("A parede principal")
            foto("76-cores")
            val pixels = tela.onRoot().captureToImage().asAndroidBitmap()
            fun tem(cor: Int) = (0 until pixels.height).any { y -> (0 until pixels.width).any { x -> pixels.getPixel(x, y) == cor } }
            listOf(0xFF2D9E44, 0xFFF4F1EA, 0xFF1A73E9, 0xFFDC3546, 0xFF00887A, 0xFF000000).forEach { assertTrue(it.toString(16), tem(it.toInt())) }
            assertTrue(!tem(0xFFD63384.toInt()))
            // O código continua no texto, para copiar e para o leitor de tela.
            tela.onNodeWithText("A parede principal fica em #2D9E44 e as outras", substring = true).assertExists()
            tocar("Editar")
            esperar("fica em #2D9E44 e as outras")
        }
    }

    @Test fun `tocar no chip copia o codigo como esta escrito`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/cores.md").writeText("---\nid: itm_cores\ntitulo: Cores\n---\nPorta #2D9E44\n\nTeto rgb(26, 115, 233)\n\nPiso hsl(17, 87%, 52%) e cmyk(0%, 76%, 68%, 14%)")
        abrirApp().use {
            esperar("Cores")
            tela.onNodeWithText("Cores").performClick()
            esperar("Porta")
            foto("90-chips")
            val area = contexto.getSystemService(android.content.ClipboardManager::class.java)
            for ((codigo, aviso) in listOf("#2D9E44" to "Código hexadecimal copiado.", "rgb(26, 115, 233)" to "Código RGB copiado.", "hsl(17, 87%, 52%)" to "Código HSL copiado.", "cmyk(0%, 76%, 68%, 14%)" to "Código CMYK copiado.")) {
                tocar("Cor $codigo")
                assertEquals(codigo, area.primaryClip!!.getItemAt(0).text.toString())
                it.onActivity { a -> assertEquals(aviso, modelo(a).estado.value.mensagem) }
            }
            foto("91-codigo-copiado")
        }
    }

    @Test fun `botoes da nota copiam, abrem site e abrem outra nota`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/bolo.md").writeText("---\nid: itm_bolo1\ntitulo: Bolo de fubá\n---\nMisture tudo.")
        File(pastaDasNotas, "notas/casa.md").writeText(
            "---\nid: itm_casa1\ntitulo: Casa\n---\n## Visitas\n&bcopiar; casa2026 | Senha do Wi-Fi\n&bcopiar; 1234 | Portão\n\n&blink; exemplo.com | Abrir o site\n\n" +
                "Para o lanche:\n&bnota; [[itm_bolo1|Bolo de fubá]] | Ver a receita\n\n&bnota; [[itm_sumiu|Sumiu]]\n\n&bcopiar;",
        )
        abrirApp().use {
            esperar("Casa")
            tela.onNodeWithText("Casa").performClick()
            esperar("Para o lanche:")
            esperar("Editar", descricao = true)
            foto("130-botoes")
            fun lugar(nome: String) = tela.onNodeWithText(nome).fetchSemanticsNode().positionInRoot
            assertEquals(lugar("Senha do Wi-Fi").y, lugar("Portão").y)
            assertTrue(lugar("Abrir o site").y > lugar("Portão").y)
            tela.onNodeWithText("⚠ Sumiu").assertExists()
            tela.onNodeWithText("Senha do Wi-Fi").performClick()
            assertEquals("casa2026", contexto.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
            it.onActivity { a -> assertEquals("Texto copiado.", modelo(a).estado.value.mensagem) }
            tela.onNodeWithText("Abrir o site").performClick()
            it.onActivity { a -> assertEquals("https://exemplo.com", org.robolectric.Shadows.shadowOf(a).nextStartedActivity.dataString) }
            tela.onNodeWithText("Ver a receita").performClick()
            esperar("Misture tudo.")
        }
    }

    /** Para o relógio, faz a [acao] e fotografa alguns instantes do movimento. */
    private fun filmar(nome: String, quadros: Int = 5, passo: Long = 64, acao: () -> Unit) {
        tela.waitForIdle()
        tela.mainClock.autoAdvance = false
        acao()
        repeat(quadros) { i ->
            tela.mainClock.advanceTimeBy(passo)
            val destino = File("build/telas/$nome-$i.png").apply { parentFile!!.mkdirs() }
            destino.outputStream().use { tela.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        tela.mainClock.autoAdvance = true
        tela.waitForIdle()
    }

    private fun notasComFoto() {
        val item = File(pastaDasNotas, "itens/bolo--2026-12-01").apply { mkdirs() }
        File(item, "nota.md").writeText("![bolo](bolo.png)\n\nBolo de domingo, com cobertura.\n\n- [ ] assar\n- [ ] cobrir")
        File(item, "meta.json").writeText("""{"esquema":1,"id":"itm_bolo1","titulo":"Bolo de cenoura","anexos":[{"id":"att_bolo1","arquivo":"bolo.png","largura":400,"altura":300}]}""")
        imagem(File(item, "bolo.png"), 400, 300, 0xFFEF6C1A.toInt())
        File(pastaDasNotas, "notas").mkdir()
        repeat(14) { File(pastaDasNotas, "notas/n$it.md").writeText("---\ntitulo: Nota ${'a' + it}\n---\nTexto curto da nota ${'a' + it}.") }
        // A lista abre pelas mais recentes. Com a data fixa, a ordem não depende de quão rápido os arquivos foram gravados.
        val agora = System.currentTimeMillis()
        File(item, "nota.md").setLastModified(agora)
        repeat(14) { File(pastaDasNotas, "notas/n$it.md").setLastModified(agora - 60_000L * (it + 1)) }
    }

    @Test fun `cartao se expande ate a nota e volta, e a lista fica onde estava`() {
        notasComFoto()
        abrirApp().use { cenario ->
            esperar("Bolo de cenoura")
            cenario.onActivity { modelo(it).ordenarPor(Ordem.NOME); modelo(it).verNotasComo(Visualizacao.CARTOES) }
            tela.waitForIdle()
            fun abrirNota(titulo: String, texto: String, nome: String) {
                tela.onNodeWithText(titulo).assertIsDisplayed()
                val nota = { var n: NotaAberta? = null; cenario.onActivity { n = modelo(it).estado.value.aberta }; n }
                filmar("$nome-abre") {
                    tela.onNodeWithText(titulo).performClick()
                    val limite = System.currentTimeMillis() + 10_000
                    while (nota() == null && System.currentTimeMillis() < limite) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
                }
                esperar(texto)
                tela.onNodeWithText("Buscar nas notas").assertDoesNotExist()
                filmar("$nome-fecha") { tocar("Voltar") }
                tela.onNodeWithText(titulo).assertIsDisplayed()
                tela.onNodeWithContentDescription("Editar").assertDoesNotExist()
            }
            abrirNota("Bolo de cenoura", "Bolo de domingo", "92-cartao")
            cenario.onActivity { modelo(it).verNotasComo(Visualizacao.LISTA) }
            tela.waitForIdle()
            abrirNota("Bolo de cenoura", "Bolo de domingo", "93-lista")
            val lista = tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            // Do meio, porque a parte de baixo da lista fica atrás da barra das abas.
            repeat(3) { lista.performTouchInput { swipeUp(startY = centerY) }; tela.waitForIdle() }
            foto("94-rolada")
            val antes = tela.onNodeWithText("Nota n").fetchSemanticsNode().positionInRoot
            abrirNota("Nota n", "Texto curto da nota n", "94-rolada")
            assertEquals(antes, tela.onNodeWithText("Nota n").fetchSemanticsNode().positionInRoot)
        }
    }

    @Test fun `gesto de voltar segue o dedo, pode ser desfeito e fecha`() {
        notasComFoto()
        abrirApp().use { cenario ->
            esperar("Nota a")
            tela.onNodeWithText("Nota a").performClick()
            esperar("Editar", descricao = true)
            fun evento(parte: Float) = androidx.activity.BackEventCompat(10f, 900f, parte, androidx.activity.BackEventCompat.EDGE_LEFT)
            fun comecar() {
                cenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackStarted(evento(0f)) }
                tela.waitForIdle()
                cenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackProgressed(evento(0.8f)) }
                tela.waitForIdle()
                // A lista já aparece embaixo, e a nota ainda está na frente.
                tela.onNodeWithText("Buscar nas notas").assertExists()
                tela.onNodeWithContentDescription("Editar").assertExists()
            }
            comecar()
            foto("95-gesto-no-meio")
            cenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
            tela.waitForIdle()
            tela.onNodeWithText("Buscar nas notas").assertDoesNotExist()
            comecar()
            cenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            tela.waitForIdle()
            tela.onNodeWithText("Buscar nas notas").assertExists()
            tela.onNodeWithContentDescription("Editar").assertDoesNotExist()
            // Um painel da nota fecha antes da nota.
            tela.onNodeWithText("Nota a").performClick()
            esperar("Editar", descricao = true)
            tocar("Mais opções")
            tela.onNodeWithText("Ver ligações").performClick()
            esperar("Até 2 passos")
            cenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            tela.waitForIdle()
            tela.onNodeWithText("Até 2 passos").assertDoesNotExist()
            tela.onNodeWithContentDescription("Editar").assertExists()
            // Editando, o voltar só sai da edição.
            tocar("Editar")
            esperar("Salvar")
            cenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            esperar("Editar", descricao = true)
        }
    }

    @Test fun `foto da nota se expande ate a tela cheia`() {
        notasComFoto()
        abrirApp().use {
            esperar("Bolo de cenoura")
            tela.onNodeWithText("Bolo de cenoura").performClick()
            esperar("bolo", descricao = true)
            filmar("96-foto-abre", 4) { tocar("bolo") }
            esperar("Imagem bolo.png", descricao = true)
            tela.onNodeWithContentDescription("Imagem bolo.png").performTouchInput { doubleClick() }
            foto("97-foto-perto")
            filmar("97-foto-fecha", 4) { tocar("Voltar") }
            esperar("Bolo de domingo")
        }
    }

    @Test fun `trocas dentro da tela, quadro a quadro`() {
        notasComFoto()
        abrirApp().use {
            esperar("Nota a")
            filmar("98-aba", 4, 48) { aba("Ajustes") }
            aba("Notas")
            esperar("Nota a")
            filmar("98-selecao", 4, 48) { tela.onNodeWithText("Nota a").performTouchInput { longClick() } }
            esperar("1 marcada")
            tela.onNodeWithText("Nota b").performClick()
            esperar("2 marcadas")
            tocar("Cancelar a seleção")
            esperar("Pendências")
            tela.onNodeWithText("Nota a").performClick()
            esperar("Editar", descricao = true)
            filmar("98-editar", 4, 48) { tocar("Editar") }
            esperar("Salvar")
            filmar("98-colinha", 4, 48) { tocar("Colinha de Markdown") }
            tocar("Fechar")
        }
    }

    @Test fun `marca aparece no toque e volta se a gravacao falhar`() {
        notasComFoto()
        val arquivo = File(pastaDasNotas, "itens/bolo--2026-12-01/nota.md")
        abrirApp().use { cenario ->
            esperar("Bolo de cenoura")
            tela.onNodeWithText("Bolo de cenoura").performClick()
            esperar("assar", descricao = true)
            fun corpo(): String { var c = ""; cenario.onActivity { c = modelo(it).estado.value.aberta!!.corpo }; return c }
            cenario.onActivity {
                modelo(it).alternarTarefa(4)
                modelo(it).alternarTarefa(5)
                assertTrue("- [x] assar\n- [x] cobrir" in modelo(it).estado.value.aberta!!.corpo)
            }
            esperarNoArquivo("itens/bolo--2026-12-01/nota.md", "- [x] assar\n- [x] cobrir")
            tela.waitForIdle()
            arquivo.appendText("\neditado no PC")
            tocar("assar")
            esperar("mudou fora do app")
            assertTrue(corpo(), "- [x] assar\n- [x] cobrir" in corpo())
            assertTrue(arquivo.readText().endsWith("- [x] assar\n- [x] cobrir\neditado no PC"))
        }
    }

    @Test @Config(qualifiers = "+night") fun `cores no escuro`() {
        notaComCores()
        abrirApp().use {
            esperar("Reforma da sala")
            tela.onNodeWithText("Reforma da sala").performClick()
            esperar("A parede principal")
            foto("77-cores-escuro")
            tocar("Editar")
            esperar("Salvar")
            foto("78-edicao-escuro")
        }
    }

    private fun imagem(arquivo: File, largura: Int, altura: Int, cor: Int) = arquivo.outputStream().use {
        Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).apply { eraseColor(cor) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }

    @Test fun `titulo repetido some na leitura e continua no arquivo`() {
        File(pastaDasNotas, "notas").mkdir()
        val texto = "# Medidas da sala\n\nParede da janela: 3,40 m\n\n- [ ] medir a porta\n\n## Sofá\nAté 2,10 m\n\n## Tomada\n32 cm"
        File(pastaDasNotas, "notas/sala.md").writeText(texto)
        abrirApp().use {
            esperar("Medidas da sala")
            tela.onNodeWithText("Medidas da sala").performClick()
            esperar("Parede da janela")
            tela.waitForIdle()
            assertEquals(1, tela.onAllNodes(hasText("Medidas da sala")).fetchSemanticsNodes().size)
            foto("60-nota-curta")
            // O cartão acaba com a nota: o ponto logo abaixo do texto é dele, e o fim da tela é do fundo.
            val pixels = tela.onRoot().captureToImage().asAndroidBitmap()
            val claras = cores(Tema.CLARO, Destaque.AZUL)
            val fim = tela.onNodeWithText("32 cm").fetchSemanticsNode().boundsInRoot
            assertEquals(claras.surfaceContainer.toArgb(), pixels.getPixel(pixels.width / 2, fim.bottom.toInt() + 8))
            assertEquals(claras.surface.toArgb(), pixels.getPixel(pixels.width / 2, fim.bottom.toInt() + 80))
            assertEquals(claras.surface.toArgb(), pixels.getPixel(4, fim.bottom.toInt()))
            tocar("Sumário")
            esperar("Tomada")
            assertEquals(1, tela.onAllNodes(hasText("Medidas da sala")).fetchSemanticsNodes().size)
            tocar("Fechar")
            // A linha da tarefa não muda por causa do título escondido.
            tocar("medir a porta")
            esperarNoArquivo("notas/sala.md", "- [x] medir a porta")
            assertTrue(File(pastaDasNotas, "notas/sala.md").readText().contains("# Medidas da sala\n"))
            tocar("Editar")
            esperar("# Medidas da sala")
            tela.waitForIdle()
            foto("61-edicao")
            tocar("Buscar na nota")
            tela.waitForIdle()
            foto("62-edicao-buscando")
        }
    }

    @Test fun `visualizacoes, uma escolha por aba`() {
        fun nota(caminho: String, texto: String) = File(pastaDasNotas, caminho).apply { parentFile!!.mkdirs(); writeText(texto) }
        fun comFoto(pasta: String, id: String, titulo: String, largura: Int, altura: Int, cor: Int) {
            nota("$pasta/nota.md", "---\nid: $id\n---\nTexto da nota com foto")
            nota("$pasta/meta.json", """{"id":"$id","titulo":"$titulo","tipo":"receita"}""")
            imagem(File(pastaDasNotas, "$pasta/foto.png"), largura, altura, cor)
        }
        comFoto("itens/bolo", "itm_bolo1", "Bolo de cenoura", 400, 300, 0xFFC8A078.toInt())
        comFoto("itens/pao", "itm_pao1", "Pão de queijo", 300, 400, 0xFFE0A840.toInt())
        nota("notas/viagem.md", "---\nid: itm_viagem1\ntags: [viagem]\n---\n# Roteiro da viagem\nDia 1: chegada às 14h, deixar as malas e **caminhar** no centro.\nDia 2: mercado cedo, museu à tarde e jantar perto da praia.")
        nota("notas/sala.md", "# Medidas da sala\n- [ ] Sofá")
        nota("notas/tv.md", "---\ntitulo: Televisão\ntipo: manual\ngarantia_ate: 2020-01-10\n---\nControle na gaveta")
        // Entre as primeiras, para estar na parte da grade que a tela mostra.
        File(pastaDasNotas, "notas/tv.md").setLastModified(System.currentTimeMillis() + 60_000)
        nota("_sistema/fixadas.json", """["itm_bolo1","itm_viagem1"]""")
        nota("caixa-de-entrada/ideia.md", "# Ideia\nTrês prateleiras")
        nota("caixa-de-entrada/fone.md", "# Telefone\nAtende aos sábados")
        fun lugar(titulo: String) = tela.onNodeWithText(titulo).fetchSemanticsNode().positionInRoot
        abrirApp().use { cenario ->
            esperar("Roteiro da viagem")
            tocar("Mudar a visualização")
            esperar("Mural")
            foto("63-menu")
            tela.onNodeWithText("Cartões").performClick()
            esperar("Dia 1")
            tela.onNodeWithText("Dia 1: chegada às 14h, deixar as malas e caminhar no centro.", substring = true).assertExists()
            tela.waitForIdle()
            Thread.sleep(500)
            tela.waitForIdle()
            foto("64-cartoes")
            assertTrue(lugar("Bolo de cenoura").x != lugar("Roteiro da viagem").x)
            tela.onNodeWithText("Garantia vencida", substring = true).assertExists()

            // Marcar e buscar funcionam como na lista.
            tela.onNodeWithText("Roteiro da viagem").performTouchInput { longClick() }
            esperar("1 marcada")
            foto("65-cartoes-marcada")
            tela.onNodeWithText("Roteiro da viagem").performClick()
            cenario.onActivity { modelo(it).busca = "museu" }
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Bolo de cenoura")).fetchSemanticsNodes().isEmpty() }
            tela.onNodeWithText("museu à tarde", substring = true).assertExists()
            foto("66-cartoes-busca")
            cenario.onActivity { modelo(it).busca = "" }
            esperar("Bolo de cenoura")

            tocar("Mudar a visualização")
            tela.onNodeWithText("Lista").performClick()
            tela.waitForIdle()
            assertEquals(lugar("Bolo de cenoura").x, lugar("Roteiro da viagem").x)
            // A outra aba continua em mural, como todas começam.
            aba("Entrada")
            esperar("Telefone")
            foto("67-mural")
            assertTrue(lugar("Ideia").x != lugar("Telefone").x)
            tela.onNodeWithText("Atende aos sábados").assertExists()
            cenario.onActivity { assertEquals(Visualizacao.MURAL to Visualizacao.LISTA, modelo(it).run { visualDaEntrada to visualDasNotas }) }
            aba("Ajustes")
            tela.onNodeWithContentDescription("Mudar a visualização").assertDoesNotExist()
        }
        val guardadas = contexto.getSharedPreferences("lista", Context.MODE_PRIVATE)
        assertEquals("LISTA", guardadas.getString("visual_wiki", null))
        assertNull(guardadas.getString("visual_entrada", null))
    }

    private fun lendo(cenario: ActivityScenario<PrincipalActivity>, sim: Boolean) {
        cenario.onActivity { a ->
            @Suppress("UNCHECKED_CAST")
            val estado = NotasViewModel::class.java.getDeclaredField("_estado").apply { isAccessible = true }.get(modelo(a)) as kotlinx.coroutines.flow.MutableStateFlow<EstadoNotas>
            estado.value = estado.value.copy(lendo = sim)
        }
    }

    private fun abertura(nome: String) {
        File(pastaDasNotas, "notas").mkdir()
        repeat(20) { File(pastaDasNotas, "notas/n$it.md").writeText("# Nota $it") }
        abrirApp().use { cenario ->
            esperar("Buscar nas notas")
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            tela.waitUntil(10_000) { tela.onAllNodes(hasContentDescription("Lendo os arquivos")).fetchSemanticsNodes().isEmpty() }
            fun topoDaLista() = tela.onNodeWithText("Buscar nas notas").fetchSemanticsNode().positionInRoot.y
            fun carregando() = tela.onAllNodes(hasContentDescription("Lendo os arquivos")).fetchSemanticsNodes().isNotEmpty()
            val antes = topoDaLista()
            tela.mainClock.autoAdvance = false // o desenho recomeça enquanto a leitura durar
            // Ao voltar para o app, uma leitura curta não troca o título.
            lendo(cenario, true)
            tela.mainClock.advanceTimeBy(300)
            assertTrue(!carregando())
            lendo(cenario, false)
            tela.mainClock.advanceTimeBy(1_000)
            assertTrue(!carregando())
            lendo(cenario, true)
            tela.mainClock.advanceTimeBy(1_000)
            assertTrue(carregando())
            repeat(5) { foto("$nome-$it"); tela.mainClock.advanceTimeBy(160) }
            assertEquals(antes, topoDaLista())
            tela.mainClock.advanceTimeBy(3_000)
            assertTrue(carregando())
            lendo(cenario, false)
            repeat(200) { if (carregando()) { if (it % 10 == 0) foto("$nome-fim-${it / 10}"); tela.mainClock.advanceTimeBy(16) } }
            assertTrue(!carregando())
            assertEquals(antes, topoDaLista())
            foto("$nome-pronto")
            tela.mainClock.autoAdvance = true
        }
    }

    @Test fun `icone se desenha na abertura e nao empurra a lista`() = abertura("68-abertura")

    @Test fun `na abertura do Anotado amore surge a foto`() {
        Ajustes.mudarNome(contexto, NomeDoApp.ANOTADO_AMORE)
        try { abertura("69-abertura-amore") } finally { Ajustes.mudarNome(contexto, NomeDoApp.NOTAS) }
    }

    /** O dedo que arrasta para o lado também sobe um pouco. Devolve o que [medir] viu a cada passo. */
    private fun arrastarTorto(onde: androidx.compose.ui.test.SemanticsNodeInteraction, inicio: Offset, medir: () -> Float): List<Float> {
        // O nó pode sair da tela ao rolar, então o gesto é da tela inteira.
        val alto = onde.fetchSemanticsNode().positionInRoot + inicio
        tela.onRoot().performTouchInput { down(alto) }
        val vistos = (0 until 12).map {
            tela.onRoot().performTouchInput { moveBy(Offset(-24f, if (it % 3 == 0) 6f else -9f)) }
            tela.waitForIdle()
            medir()
        }
        tela.onRoot().performTouchInput { up() }
        tela.waitForIdle()
        return vistos + medir()
    }

    @Test fun `rolar a barra de botoes nao mexe na nota`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/planos.md").writeText("---\nid: itm_planos\ntitulo: $TITULO_LONGO\n---\nQuatro dias\n\n```\n${"uma linha de código bem comprida ".repeat(5)}\n```")
        abrirApp().use {
            esperar(TITULO_LONGO)
            tela.onNodeWithText(TITULO_LONGO).performClick()
            esperar("Editar", descricao = true)
            tela.waitForIdle()
            // Na leitura, o mesmo com um bloco de código.
            val cartao = { tela.onNodeWithText("Quatro dias").fetchSemanticsNode().boundsInRoot.top }
            cartao().let { antes ->
                val alturas = arrastarTorto(tela.onNodeWithText("uma linha de código", substring = true), Offset(300f, 10f)) { cartao() }
                assertEquals(listOf(antes), alturas.distinct())
            }
            tocar("Editar")
            esperar("Salvar")
            tela.waitForIdle()
            fun alto() = campo(1).fetchSemanticsNode().boundsInRoot.top
            val antes = alto()
            val alturas = arrastarTorto(tela.onNodeWithContentDescription("Negrito"), Offset(20f, 40f)) { alto() }
            assertEquals(listOf(antes), alturas.distinct())
            // Rolar a nota ainda recolhe o título.
            campo(1).performTouchInput { swipe(Offset(right - 30f, 400f), Offset(right - 30f, 100f)) }
            tela.waitForIdle()
            assertTrue("$antes ${tela.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().last().boundsInRoot.top}", tela.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().last().boundsInRoot.top < antes)
        }
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    private fun notaEnorme() {
        // Falta aqui o serviço do Android que sugere o que selecionar.
        androidx.compose.foundation.ComposeFoundationFlags.isSmartSelectionEnabled = false
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/enorme.md").writeText("---\nid: itm_enorme\ntitulo: Enorme\n---\n" + (1..150).joinToString("\n\n") { "Parágrafo $it com algumas palavras inventadas para ocupar mais de uma linha na tela." })
    }

    @Test @Config(shadows = [LupaFalsa::class]) fun `na edicao a tela acompanha a selecao`() {
        notaEnorme()
        abrirApp().use { cenario ->
            esperar("Enorme")
            tocarNoTexto("Enorme")
            esperar("Editar", descricao = true)
            tocar("Editar")
            esperar("Salvar")
            esperarEdicao()
            // A edição abre no fim, com o título recolhido: o único campo é o do texto.
            fun editor() = lateinitEditor(cenario)
            tela.runOnIdle { editor().selecionar(0) }
            tela.waitForIdle()
            // Do alto da nota, onde o cursor passou a estar.
            fun rolado(): Float = tela.onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes().mapNotNull { n ->
                val eixo = androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
                if (eixo in n.config) n.config[eixo].value() else null
            }.max()
            assertEquals(0f, rolado())
            campo(0).performTouchInput { down(Offset(200f, 100f)) }
            tela.mainClock.advanceTimeBy(700)
            var ultimo = 0f
            campo(0).performTouchInput { moveTo(Offset(200f, height / 2f)) }
            tela.mainClock.advanceTimeBy(100)
            assertEquals(0f, rolado())
            repeat(40) {
                campo(0).performTouchInput { moveTo(Offset(200f + it % 2, height - 20f)) }
                tela.mainClock.advanceTimeBy(48)
            }
            ultimo = rolado()
            val fim = tela.runOnIdle { editor().valor.selection }
            println("rolado $ultimo seleção $fim")
            assertTrue("$ultimo $fim", ultimo > 500f && fim.length > 1500)
            foto("200-selecao-na-edicao")
            campo(0).performTouchInput { up() }
            tela.waitForIdle()
        }
    }

    /** Arrasta uma alça da seleção até a borda, passa dela e continua lá, com o dedo quase parado, como em cima de uma barra. */
    private fun alcaAlemDaBorda(leitura: Boolean, paraCima: Boolean) {
        notaEnorme()
        abrirApp().use { cenario ->
            esperar("Enorme")
            tocarNoTexto("Enorme")
            esperar("Editar", descricao = true)
            if (!leitura) {
                tocar("Editar")
                esperar("Salvar")
                esperarEdicao()
                val editor = lateinitEditor(cenario)
                tela.runOnIdle { editor.selecionar(if (paraCima) editor.texto.length / 2 else 0) }
            }
            tela.waitForIdle()
            val area = if (leitura) tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction()) else tela.onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().size - 1] }
            val caixa = area.fetchSemanticsNode().boundsInRoot
            /** Quanto falta para o fim do gesto: a ponta da seleção na edição, o último parágrafo à vista na leitura. */
            fun onde(): Int = if (!leitura) lateinitEditor(cenario).valor.selection.run { if (paraCima) -min else max }
                else tela.onAllNodes(hasText("Parágrafo", substring = true)).fetchSemanticsNodes().maxOf { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text.split(" ")[1].toInt() }

            val palavra = Offset(200f, caixa.center.y + 48f)
            val raiz = tela.onAllNodes(androidx.compose.ui.test.isRoot())[0]
            raiz.performTouchInput { down(palavra) }
            tela.mainClock.advanceTimeBy(700)
            raiz.performTouchInput { up() }
            tela.waitForIdle()
            // Cada alça fica em uma janela própria, que anda com ela. O dedo é o da tela.
            val alcas = tela.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("alça") { n -> n.config.any { it.key.name == "SelectionHandleInfo" } })
            val nome = if (paraCima) "SelectionStart" else "SelectionEnd"
            fun alca() = alcas[alcas.fetchSemanticsNodes().indexOfFirst { n -> n.config.any { nome in it.value.toString() } }]
            alca().performTouchInput { down(center) }
            var y = palavra.y
            fun andar(ate: Float, passos: Int) {
                val passo = (ate - y) / passos
                repeat(passos) { i ->
                    y += passo
                    val canto = alca().fetchSemanticsNode().layoutInfo.coordinates.localToScreen(Offset.Zero)
                    alca().performTouchInput { moveTo(Offset(palavra.x + i % 2, y) - canto) }
                    tela.mainClock.advanceTimeBy(32)
                }
            }
            val alem = if (paraCima) caixa.top - 70f else if (leitura) caixa.bottom - 2f else caixa.bottom + 60f
            andar(alem, 14)
            val chegou = onde()
            andar(alem + 1f, 30)
            val depois = onde()
            andar(alem, 30)
            val fim = onde()
            assertTrue("$chegou $depois $fim", depois > chegou && fim > depois)
            alca().performTouchInput { up() }
            tela.waitForIdle()
            // Sem o dedo, a tela só termina de chegar onde ele estava.
            assertTrue("$fim ${onde()}", kotlin.math.abs(onde() - fim) < if (leitura) 3 else 200)
        }
    }

    @Test @Config(shadows = [LupaFalsa::class]) fun `na edicao a alca passa da barra de baixo e a tela continua rolando`() = alcaAlemDaBorda(leitura = false, paraCima = false)
    @Test @Config(shadows = [LupaFalsa::class]) fun `na edicao a alca passa da barra do alto e a tela continua rolando`() = alcaAlemDaBorda(leitura = false, paraCima = true)
    @Test @Config(shadows = [LupaFalsa::class]) fun `na leitura a alca chega ao fim da tela e ela continua rolando`() = alcaAlemDaBorda(leitura = true, paraCima = false)

    private fun lateinitEditor(cenario: ActivityScenario<PrincipalActivity>): com.notas.offline.editorreader.EstadoEditor {
        lateinit var e: com.notas.offline.editorreader.EstadoEditor
        cenario.onActivity { e = modelo(it).estado.value.aberta!!.editor!! }
        return e
    }

    @Test @Config(shadows = [LupaFalsa::class]) fun `na leitura a tela acompanha a selecao`() {
        notaEnorme()
        abrirApp().use {
            esperar("Enorme")
            tocarNoTexto("Enorme")
            esperar("Editar", descricao = true)
            tela.waitForIdle()
            val lista = tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            fun aVista(n: Int) = tela.onAllNodes(hasText("Parágrafo $n com", substring = true)).fetchSemanticsNodes().isNotEmpty()
            lista.performTouchInput { down(Offset(200f, 100f)) }
            tela.mainClock.advanceTimeBy(700)
            repeat(60) {
                lista.performTouchInput { moveTo(Offset(200f + it % 2, height - 30f - it % 3)) }
                tela.mainClock.advanceTimeBy(48)
            }
            foto("201-selecao-na-leitura")
            assertTrue(!aVista(1) || aVista(20))
            lista.performTouchInput { up() }
            tela.waitForIdle()
        }
    }

    @Test fun `o vao entre os icones e igual`() {
        notaLonga()
        fun vaos(alvos: List<String>): List<Int> {
            val pixels = tela.onRoot().captureToImage().asAndroidBitmap()
            val lugares = alvos.map { tela.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
            val faixas = lugares.map { l ->
                val fundo = pixels.getPixel(l.left.toInt() + 1, l.center.y.toInt())
                val colunas = (l.left.toInt()..l.right.toInt()).filter { x -> (l.center.y.toInt() - 24..l.center.y.toInt() + 24).any { y ->
                    val p = pixels.getPixel(x, y)
                    kotlin.math.abs((p and 0xFF) - (fundo and 0xFF)) > 90
                } }
                colunas.first() to colunas.last()
            }
            return faixas.zipWithNext { a, b -> b.first - a.second - 1 }
        }
        abrirApp().use {
            esperar("Planos")
            tela.onNodeWithText(TITULO_LONGO).performClick()
            esperar("Editar", descricao = true)
            esperar("Quatro dias")
            tela.waitForIdle()
            foto("202-barra-leitura")
            val leitura = vaos(listOf("Sumário", "Cor da nota", "Editar", "Mais opções"))
            tocar("Editar")
            esperar("Salvar")
            tela.waitForIdle()
            foto("203-barra-edicao")
            val edicao = vaos(listOf("Buscar na nota", "Cor da nota", "Colinha de Markdown", "Prévia"))
            val barra = vaos(listOf("Anexar foto ou arquivo", "Detalhes"))
            println("vãos $leitura $edicao $barra")
            assertTrue("$leitura $edicao $barra", (leitura + edicao + barra).all { it in 45..51 })
        }
    }

    @Test fun `itens marcados aparecem riscados so com o ajuste`() {
        File(pastaDasNotas, "notas").mkdir()
        val arquivo = File(pastaDasNotas, "notas/mala.md").apply { writeText("---\nid: itm_mala\ntitulo: Mala\n---\n- [x] Documentos e [site](https://exemplo.com)\n  - [ ] Passaporte\n  - Cópias\n- [ ] Roupas\n- [x] Remédios\n") }
        fun riscado(texto: String): Boolean {
            val medidas = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            tela.onNodeWithText(texto, substring = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(medidas)
            return medidas.single().layoutInput.style.textDecoration == androidx.compose.ui.text.style.TextDecoration.LineThrough
        }
        abrirApp().use {
            aba("Ajustes")
            val lista = tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            esperar("Cor de destaque")
            lista.performScrollToNode(hasText("Riscar itens marcados"))
            foto("204-ajuste-riscar")
            aba("Notas")
            tocarNoTexto("Mala")
            esperar("Passaporte")
            assertTrue(!riscado("Documentos"))
            it.onActivity { Ajustes.mudarRiscar(contexto, true) }
            try {
                tela.waitForIdle()
                assertEquals(listOf(true, false, false, false, true), listOf("Documentos", "Passaporte", "Cópias", "Roupas", "Remédios").map(::riscado))
                foto("205-riscados")
                assertTrue("~~" !in arquivo.readText())
            } finally { it.onActivity { Ajustes.mudarRiscar(contexto, false) } }
        }
    }

    @Test fun `conflito bloqueia a nota, pode ser adiado e resolvido`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/bolo.md").writeText("---\nid: itm_bolo\n---\n# Bolo\n3 ovos\nassar")
        File(pastaDasNotas, "notas/bolo (1).md").writeText("---\nid: itm_bolo\n---\n# Bolo\n4 ovos\nassar")
        abrirApp().use {
            esperar("Bolo")
            tela.onAllNodes(hasText("Bolo"))[0].performClick()
            esperar("Qual versão vale?")
            foto("5-conflito")
            tela.onNodeWithText("Deixar para depois").performClick()
            esperar("Notas")
            aba("Pendências")
            esperar("Duas versões")
            foto("6-pendencias")
            tela.onNodeWithText("Resolver").performClick()
            esperar("Juntar as duas")
            tela.onNodeWithText("Juntar as duas").performClick()
            esperar("Nenhum problema")
            assertEquals("---\nid: itm_bolo\n---\n# Bolo\n3 ovos\n4 ovos\nassar", File(pastaDasNotas, "notas/bolo.md").readText())
            assertEquals(2, File(pastaDasNotas, "lixeira").walk().count { it.isFile })
        }
    }

    @Test fun `rascunho sobrevive ao app ser encerrado`() {
        abrirApp().use {
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            campo(1).performTextInput("não me perca")
            tela.waitForIdle()
        }
        tela.waitUntil(10_000) { File(contexto.filesDir, "rascunho.json").exists() }
        ActivityScenario.launch(PrincipalActivity::class.java).use { cenario ->
            esperar("não me perca")
            tocar("Voltar")
            tela.onNodeWithText("Descartar").performClick()
            esperar("Notas")
            tela.waitUntil(10_000) { !File(contexto.filesDir, "rascunho.json").exists() }
        }
    }

    @Test fun `rascunho desfeito nao volta, e modelo intacto avisa`() {
        File(pastaDasNotas, "notas").mkdirs()
        File(pastaDasNotas, "notas/horta.md").writeText("---\nid: itm_horta1\ntitulo: Horta\n---\nPlantar em março")
        val rascunho = File(contexto.filesDir, "rascunho.json")
        abrirApp().use { cenario ->
            esperar("Horta")
            tela.onNodeWithText("Horta").performClick()
            tocar("Editar")
            esperar("Salvar")
            campo(1).performTextReplacement("Plantar em abril")
            cenario.onActivity { modelo(it).guardarRascunho() }
            tela.waitUntil(10_000) { rascunho.exists() }
            campo(1).performTextReplacement("Plantar em março")
            cenario.onActivity { modelo(it).guardarRascunho() }
            tela.waitUntil(10_000) { !rascunho.exists() }
            tocar("Voltar")
            tocar("Voltar")
            novaNota("Receita")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Você não escreveu nada")
            assertTrue(File(pastaDasNotas, "caixa-de-entrada").list().orEmpty().isEmpty())
        }
    }

    @Test fun `links e fotos respondem na previa e na versao antiga`() {
        File(pastaDasNotas, "notas").mkdirs()
        File(pastaDasNotas, "notas/x.png").outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(-0x10000) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(pastaDasNotas, "notas/horta.md").writeText("---\nid: itm_horta1\ntitulo: Horta\n---\n[[itm_vaso1|O vaso]]\n\n[[itm_nada1|Sumiu]]\n\n![foto](x.png)\n\num")
        File(pastaDasNotas, "notas/vaso.md").writeText("---\nid: itm_vaso1\ntitulo: Vaso de barro\n---\nredondo")
        abrirApp().use { cenario ->
            esperar("Horta")
            tela.onNodeWithText("Horta").performClick()
            tocar("Editar")
            esperar("Salvar")
            campo(1).performTextReplacement("[[itm_vaso1|O vaso]]\n\n[[itm_nada1|Sumiu]]\n\n![foto](x.png)\n\ndois")
            tocar("Prévia")
            esperar("O vaso")
            tela.onNodeWithText("O vaso").performClick()
            esperar("salve a nota antes")
            tocar("foto")
            esperar("Imagem x.png", descricao = true)
            tocar("Voltar")
            // A edição continua como estava, com o que foi escrito.
            esperar("Salvar")
            cenario.onActivity { assertTrue(modelo(it).estado.value.aberta!!.editor!!.texto.endsWith("dois")) }
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/versoes/itm_horta1").list().orEmpty().size == 1 }
            cenario.onActivity { modelo(it).abrirVersoes() }
            esperar("O app guarda como")
            tela.onNodeWithText("Ver").performClick()
            esperar("Como era")
            tocar("foto")
            esperar("Imagem x.png", descricao = true)
            tocar("Voltar")
            esperar("Como era")
            tela.onNodeWithText("⚠ Sumiu").performClick()
            esperar("não existe mais")
            tela.onNodeWithText("O vaso").performClick()
            esperar("redondo")
            cenario.onActivity { assertNull(modelo(it).estado.value.versoes) }
        }
    }

    @Test fun `gerenciar modelos`() {
        File(pastaDasNotas, "_sistema/templates").mkdirs()
        val viagem = File(pastaDasNotas, "_sistema/templates/viagem.md").apply { writeText("---\nnome: Viagem\n---\n## Mala\n") }
        File(pastaDasNotas, "_sistema/templates/reuniao.md").writeText("---\nnome: Reunião\n---\n## Pauta\n")
        abrirApp().use { cenario ->
            cenario.onActivity { modelo(it).abrirModelos() }
            esperar("Viagem")
            foto("170-modelos")
            tela.onNodeWithText("Viagem").performClick()
            esperar("Nome do modelo")
            foto("171-modelo")
            campo(0).performTextReplacement("Viagem curta")
            tela.onNodeWithText("Renomear").performClick()
            esperarNoArquivo("_sistema/templates/viagem.md", "nome: Viagem curta")
            assertTrue(viagem.readText().endsWith("---\n## Mala\n"))
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Viagem curta")).fetchSemanticsNodes().isNotEmpty() }
            tela.onNodeWithText("Reunião").performClick()
            esperar("Nome do modelo")
            tela.onNodeWithText("Excluir").performClick()
            tela.onNodeWithText("Excluir de vez").performClick()
            tela.waitUntil(10_000) { !File(pastaDasNotas, "_sistema/templates/reuniao.md").exists() }
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Reunião")).fetchSemanticsNodes().isEmpty() }
            tocar("Fechar")
            tocar("Adicionar")
            esperar("Viagem curta")
            foto("172-adicionar")
        }
    }

    @Test @Config(qualifiers = "+night") fun `enxoval do comeco ao fim`() {
        abrirApp().use { cenario ->
            tocar("Adicionar")
            esperar("Enxoval")
            tela.onNodeWithText("Enxoval").performClick()
            esperar("Cômodo")
            esperar("Lavanderia")
            foto("210-enxoval-vazio")
            val arquivo = "caixa-de-entrada/" + File(pastaDasNotas, "caixa-de-entrada").list()!!.single()
            fun item(comodo: String, nome: String, preco: String, nivel: String, descricao: String = "", mais: Int = 0) {
                tocar("Adicionar item em $comodo")
                esperar("Novo item")
                campo(0).performTextInput(nome)
                if (descricao.isNotEmpty()) campo(1).performTextInput(descricao)
                repeat(mais) { tela.onNodeWithContentDescription("Mais um").performClick() }
                campo(3).performTextInput(preco)
                tela.onAllNodesWithText(nivel).let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
                if (mais > 0) foto("211-novo-item")
                tela.onNodeWithText("Adicionar").performClick()
                esperarNoArquivo(arquivo, nome)
                tela.waitUntil(10_000) { tela.onAllNodesWithText("Novo item").fetchSemanticsNodes().isEmpty() }
            }
            item("Cozinha", "Copos", "8", "Normal", "Vidro, 300 ml", mais = 11)
            item("Cozinha", "Geladeira", "2.800", "Essencial")
            item("Cozinha", "Fogão", "1200,50", "Essencial")
            item("Sala", "Sofá", "", "Importante")
            esperarNoArquivo(arquivo, "- [ ] Copos · Normal · 12 × R$ 8,00\n  Vidro, 300 ml\n- [ ] Geladeira · Essencial · R$ 2.800,00\n- [ ] Fogão · Essencial · R$ 1.200,50\n")
            // Dois toques seguidos entram os dois.
            tocar("Geladeira, comprado")
            tocar("Copos, comprado")
            esperarNoArquivo(arquivo, "- [x] Copos")
            esperarNoArquivo(arquivo, "- [x] Geladeira")
            tocar("Copos, comprado")
            esperarNoArquivo(arquivo, "- [ ] Copos")
            tela.onNodeWithText("Copos").performClick()
            esperar("Preço unitário: R$ 8,00")
            foto("212-enxoval")
            tela.onNodeWithText("Comprados").performClick()
            tela.onNodeWithText("Fogão").assertDoesNotExist()
            tela.onNodeWithText("Geladeira").assertExists()
            foto("213-comprados")
            tela.onNodeWithText("Todos").performClick()

            tela.onNodeWithText("Editar item").performClick()
            esperar("Salvar")
            foto("214-editar-item")
            tela.onNodeWithText("Excluir").performClick()
            esperar("Desfazer")
            tela.onNodeWithText("Copos").assertDoesNotExist()
            tela.onNodeWithText("Desfazer").performClick()
            esperar("Copos")
            esperarNoArquivo(arquivo, "  Vidro, 300 ml")

            tocar("Recolher Cozinha")
            esperarNoArquivo(arquivo, "## Cozinha\n&fcf;")
            tocar("Abrir Cozinha")
            esperarNoArquivo(arquivo, "## Cozinha\n&fca;")
            tela.onNodeWithText("Cômodo").performClick()
            esperar("Novo cômodo")
            campo(0).performTextInput("Varanda")
            tela.onNodeWithText("Adicionar").performClick()
            esperarNoArquivo(arquivo, "&nc;\n\n## Varanda\n&fca;\n")

            // Uma mudança de fora não é perdida, e a tela passa a mostrá-la.
            File(pastaDasNotas, arquivo).run { writeText(readText().replace("Fogão", "Cooktop")) }
            tocar("Fogão, comprado")
            esperar("Cooktop")
            assertTrue("- [ ] Cooktop" in File(pastaDasNotas, arquivo).readText())

            tocar("Mais opções")
            esperar("Editar título e texto")
            fotoDeCima("215-menu")
            tela.onNodeWithText("Editar título e texto").performClick()
            esperar("Salvar")
            esperarEdicao()
            // O texto longo abre no fim, com o título recolhido: o único campo é o do texto.
            campo(0).performTextReplacement("Medir a porta antes\n\n## Sala\n- [ ] Sofá novo\n- [x] Tapete · Opcional · R$ 90,00\n")
            tela.onNodeWithText("Salvar").performClick()
            esperarNoArquivo(arquivo, "Medir a porta antes")
            esperar("mais texto, que não aparece aqui")
            esperar("Cômodo")
            cenario.onActivity { m -> modelo(m).run { mudarCor(estado.value.catalogo.documentos.single(), CorDaNota(com.notas.offline.Tom.entries.first(), com.notas.offline.Tema.CLARO, false)) } }
            foto("216-com-cor")
            tocar("Voltar")
            esperar("Medir a porta antes")
            foto("217-na-lista")
        }
    }

    @Test fun `filtro se soma a busca, e a lixeira avisa o que ja esta nela`() {
        File(pastaDasNotas, "lixeira").mkdirs()
        File(pastaDasNotas, "notas").mkdirs()
        File(pastaDasNotas, "lixeira/velha.md").writeText("---\nid: itm_velha1\ntitulo: Conta antiga\n---\nluz")
        File(pastaDasNotas, "notas/forno.md").writeText("---\nid: itm_forno1\ntitulo: Forno\ntipo: manual\ntags: [cozinha]\ngarantia_ate: 2020-01-10\n---\nluz do forno")
        abrirApp().use { cenario ->
            esperar("Forno")
            cenario.onActivity { modelo(it).verNotasComo(com.notas.offline.Visualizacao.LISTA); modelo(it).busca = "luz" }
            esperar("Garantia vencida")
            fun altura(texto: String) = tela.onNode(hasText(texto, substring = true) and !hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
            assertTrue(altura("Garantia vencida") < altura("#cozinha"))
            foto("173-busca-com-filtro")
            tocar("Filtros de busca")
            esperar("tipo:receita")
            tela.onNodeWithText("tipo:receita").performClick()
            cenario.onActivity { assertEquals("luz tipo:receita", modelo(it).busca); modelo(it).busca = "pasta:lixeira" }
            esperar("Conta antiga")
            cenario.onActivity { modelo(it).marcar(Caminho.de("lixeira/velha.md")); modelo(it).selecaoParaLixeira() }
            esperar("Esta nota já está na lixeira.")
            foto("174-aviso")
        }
    }

    @Test fun `receita com porcoes, cozinha, triagem e lixeira`() {
        abrirApp().use {
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            tocar("Adicionar")
            esperar("Digitalizar documento")
            foto("8-adicionar")
            tela.onNodeWithText("Colar imagem copiada").assertIsDisplayed()
            tela.onNodeWithText("Receita").performClick()
            esperar("Ingredientes")
            campo(0).performTextInput("Bolo de fubá")
            campo(1).performTextInput("2 ovos")
            tocar("Detalhes")
            esperar("Tags, separadas")
            tela.onNode(hasSetTextAction() and hasText("Porções")).performTextInput("4")
            tela.onNode(hasSetTextAction() and hasText("Tags", substring = true)).performTextInput("doce, festa")
            foto("9-detalhes")
            tocar("Pronto")
            tela.onNodeWithText("Salvar").performClick()
            esperar("4 porções")
            val texto = File(pastaDasNotas, "caixa-de-entrada").listFiles()!!.single().readText()
            assertTrue(texto, texto.matches(Regex("(?s)---\nid: itm_\\w{26}\ntitulo: Bolo de fubá\ntipo: receita\ntags: \\[doce, festa]\nporcoes: 4\n---\n## Ingredientes\n- \\[ ] 2 ovos\n.*")))

            tocar("Mais porções")
            tocar("Mais porções")
            esperar("3 ovos")
            foto("10-receita")
            tocar("Mais opções")
            esperar("Compartilhar como texto")
            tela.onNodeWithText("Compartilhar como texto").performClick()
            tela.waitForIdle()
            val envio = org.robolectric.Shadows.shadowOf(contexto as android.app.Application).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
            val receita = envio.getStringExtra(Intent.EXTRA_TEXT)!!
            assertTrue(receita, "*Bolo de fubá*\n\nRende 6 porções" in receita && "☐ 3 ovos" in receita)
            tocar("Modo cozinha")
            esperar("Sair da cozinha")
            foto("11-cozinha")
            tocar("3 ovos")
            tela.waitUntil(10_000) { runCatching { File(pastaDasNotas, "caixa-de-entrada").listFiles()!!.any { it.extension == "md" && "- [x] 2 ovos" in it.readText() } }.getOrDefault(false) }
            tela.onNodeWithText("Sair da cozinha").performClick()

            tocar("Mais opções")
            tela.onNodeWithText("Tirar da caixa de entrada").performClick()
            // Sem arquivos, a nota não ganha pasta.
            tela.waitUntil(10_000) { File(pastaDasNotas, "notas").listFiles()!!.singleOrNull()?.extension == "md" }
            assertEquals(0, File(pastaDasNotas, "itens").list()!!.size)
            esperar("saiu da caixa de entrada")
            tocar("Editar")
            campo(0).performTextReplacement("Bolo de milho")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Mais opções", descricao = true)
            val nota = File(pastaDasNotas, "notas").listFiles()!!.single()
            assertTrue(nota.readText(), "titulo: Bolo de milho\n" in nota.readText() && "porcoes: 4\n" in nota.readText())

            tocar("Mais opções")
            tela.onNodeWithText("Enviar para a lixeira").performClick()
            esperar("Nenhuma nota tem link")
            tela.onNodeWithText("Enviar para a lixeira").performClick()
            esperar("Notas")
            assertTrue(File(pastaDasNotas, "lixeira/${nota.name}").exists())
        }
    }

    @Test fun `foto entra na nota em edicao e tem o texto extraido`() {
        val png = File(tmp.root, "etiqueta.png")
        png.outputStream().use { Bitmap.createBitmap(60, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        abrirApp().use { cenario ->
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            campo(0).performTextInput("Geladeira")
            campo(1).performTextInput("etiqueta:")
            cenario.onActivity { modelo(it).receber("ignorado", listOf(Entrada("etiqueta.png", png::inputStream))) }
            esperar("![etiqueta](etiqueta.png)")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Ver o texto extraído")
            esperar("etiqueta", descricao = true) // a imagem empurra o resto da tela ao carregar
            tela.onNodeWithText("Ver o texto extraído").performClick()
            esperar("texto lido de etiqueta.png")
            foto("12-anexo")
            val pasta = File(pastaDasNotas, "caixa-de-entrada").listFiles()!!.single()
            assertTrue(File(pasta, "etiqueta.png").readBytes().contentEquals(png.readBytes()))
            assertEquals("=== etiqueta.png ===\ntexto lido de etiqueta.png\n", File(pasta, "derivados/ocr.txt").readText())
            assertTrue("etiqueta:\n\n![etiqueta](etiqueta.png)" in File(pasta, "nota.md").readText())

            val antes = File(pasta, "nota.md").readText()
            tela.onNodeWithText("Copiar texto").performClick()
            esperar("Texto copiado.")
            assertEquals("texto lido de etiqueta.png", contexto.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
            assertEquals(antes, File(pasta, "nota.md").readText())
            tela.onNodeWithText("Pôr na nota").performClick()
            esperar("Texto posto no fim da nota.")
            assertEquals(antes.trimEnd() + "\n\ntexto lido de etiqueta.png\n", File(pasta, "nota.md").readText())
            tela.waitForIdle()
            foto("12-texto-na-nota")
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("texto lido de etiqueta.png")).fetchSemanticsNodes().size == 2 } // na nota e no anexo
            tocarNoTexto("Desfazer")
            tela.waitUntil(10_000) { File(pasta, "nota.md").readText() == antes }
        }
    }

    @Test fun `compartilhar salva na caixa de entrada e abre a nota`() {
        PastasEscolhidas(contexto).escolher(Pasta.NOTAS, arvore("Notas"))
        // Fora da pasta das notas, mas com o prefixo que o provedor falso aceita como parte da árvore.
        File(tmp.root, "Notas de fora").mkdir()
        File(tmp.root, "Notas de fora/recibo.pdf").writeText("pdf")
        val texto = Intent(contexto, CompartilharActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Pão caseiro").putExtra(Intent.EXTRA_TEXT, "Veja https://www.exemplo.com/pao.")
        ActivityScenario.launch<CompartilharActivity>(texto).use {
            esperar("Guardar em Notas")
            foto("13-compartilhar")
            tela.onNodeWithText("Salvar").performClick()
            tela.waitUntil(10_000) { File(pastaDasNotas, "caixa-de-entrada").listFiles().orEmpty().any { it.extension == "md" } }
        }
        val nota = File(pastaDasNotas, "caixa-de-entrada").listFiles()!!.single().readText()
        assertTrue(nota, "titulo: Pão caseiro\norigem_url: https://www.exemplo.com/pao\norigem_dominio: exemplo.com\ncapturado_em: ${java.time.LocalDate.now()}\n---\nVeja https" in nota)

        val arquivo = Intent(contexto, CompartilharActivity::class.java).setAction(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, DocumentsContract.buildDocumentUriUsingTree(arvore("Notas"), "primary:Notas de fora/recibo.pdf"))
        ActivityScenario.launch<CompartilharActivity>(arquivo).use {
            esperar("1 arquivo")
            esperar("recibo")
            tela.waitForIdle() // a folha ainda está subindo
            tela.onNodeWithText("Salvar e abrir").performClick()
            tela.waitUntil(10_000) { pastaDasNotas.walk().any { it.name == "meta.json" } }
        }
        val pdf = pastaDasNotas.walk().single { it.extension == "pdf" }
        assertEquals("pdf", pdf.readText())
        abrirApp().use { cenario ->
            cenario.onActivity { modelo(it).abrirCaminho("caixa-de-entrada/${pdf.parentFile!!.name}/nota.md") }
            esperar("Ver o texto extraído")
        }
    }

    @Test fun `busca, ligacoes e conserto de link`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/pao.md").writeText("---\nid: itm_pao1\ntipo: receita\ntags: [massa]\n---\n# Pão de queijo\nLeva polvilho azedo. Forno em [[itm_forno|Manual do forno]]")
        File(pastaDasNotas, "notas/forno.md").writeText("---\nid: itm_forno\ntipo: manual\n---\n# Manual do forno\nTemperatura máxima 250")
        File(pastaDasNotas, "notas/festa.md").writeText("# Festa\nServir [[itm_pao1|Pão]] e [[itm_sumiu|Bolo antigo]]")
        File(pastaDasNotas, "notas/solta.md").writeText("# Ideia solta\nnada")
        abrirApp().use {
            esperar("Ideia solta")
            campo(0).performTextInput("polvilho")
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Ideia solta")).fetchSemanticsNodes().isEmpty() }
            esperar("Leva polvilho")
            foto("14-busca")
            tocar("Guardar esta busca")
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/buscas.json").let { it.exists() && it.readText() == "[\"polvilho\"]\n" } }
            tocar("Limpar busca")
            tela.onNodeWithText("Manuais").performScrollTo().performClick()
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Festa")).fetchSemanticsNodes().isEmpty() }
            tela.onNodeWithText("Manual do forno").assertExists()
            tela.onNodeWithText("Tudo").performScrollTo().performClick()

            esperar("Festa")
            tela.onNodeWithText("Festa").performClick()
            esperar("Servir")
            it.onActivity { a -> modelo(a).abrirLink(LeitorLinks.encontrar("[[itm_sumiu|Bolo antigo]]").single()) }
            esperar("não existe mais")
            tela.onNode(hasSetTextAction()).performTextReplacement("ideia")
            esperar("Ideia solta")
            foto("16-link-quebrado")
            tela.onNodeWithText("Ideia solta").performClick()
            tela.waitUntil(10_000) { runCatching { "|Bolo antigo]]" in File(pastaDasNotas, "notas/festa.md").readText() && "itm_sumiu" !in File(pastaDasNotas, "notas/festa.md").readText() }.getOrDefault(false) }
            tocar("Mais opções")
            tela.onNodeWithText("Ver ligações").performClick()
            esperar("Mapa com 3 notas e 2 ligações", descricao = true)
            foto("17-ligacoes")
        }
    }

    @Test fun `imagem colada pelo teclado entra na nota`() {
        val png = File(tmp.root, "Notas de fora/colada.png").apply { parentFile!!.mkdir() }
        png.outputStream().use { Bitmap.createBitmap(60, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val endereco = DocumentsContract.buildDocumentUriUsingTree(arvore("Notas"), "primary:Notas de fora/colada.png")
        abrirApp().use { cenario ->
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            novaNota()
            campo(1).performTextInput("antes")
            tela.waitForIdle()
            cenario.onActivity { atividade ->
                fun todas(v: android.view.View): List<android.view.View> =
                    listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { todas(g.getChildAt(it)) } }.orEmpty())
                val info = android.view.inputmethod.EditorInfo()
                val conexao = todas(atividade.window.decorView).firstNotNullOf { it.onCreateInputConnection(info) }
                assertEquals(listOf("image/*"), info.contentMimeTypes!!.toList())
                val imagem = android.view.inputmethod.InputContentInfo(endereco, android.content.ClipDescription("colada", arrayOf("image/png")))
                assertTrue(conexao.commitContent(imagem, 0, null))
            }
            esperar("antes\n\n![imagem--")
            tela.onNodeWithText("Salvar").performClick()
            esperar("60 × 30 pixels")
            assertTrue(pastaDasNotas.walk().any { it.name.startsWith("imagem--") && it.readBytes().contentEquals(png.readBytes()) })
        }
    }

    @Test fun `cartao de link e lixeira`() {
        val item = File(pastaDasNotas, "itens/forno--2026-12-01").apply { mkdirs() }
        File(item, "nota.md").writeText("# Forno")
        File(item, "meta.json").writeText("""{"esquema":1,"id":"itm_forno1","titulo":"Forno","tipo":"manual","campos":{"garantia_ate":"2020-01-01"},"anexos":[{"id":"att_guia1","arquivo":"guia.pdf"}]}""")
        File(item, "guia.pdf").writeText("pdf")
        File(item, "derivados").mkdir()
        File(item, "derivados/ocr.txt").writeText("=== guia.pdf ===\n[página 1]\num\n\n[página 2]\ndois\n")
        File(pastaDasNotas, "lixeira").mkdir()
        File(pastaDasNotas, "lixeira/bolo.md").writeText("---\nid: itm_bolo1\n---\n# Bolo antigo\nfarinha")
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/festa.md").writeText("# Festa\nServir cedo\n\n[[att_guia1|Guia#pag=9]]\n\n[[itm_bolo1|Bolo antigo]]")
        abrirApp().use { cenario ->
            esperar("Garantia vencida em")
            aba("Pendências")
            esperar("Página 9 não existe em")
            aba("Notas")
            tela.onNodeWithText("Festa").performClick()
            esperar("Página 9")
            foto("28-cartoes")
            tela.onNodeWithText("⚠ Bolo antigo").performClick()
            esperar("Ela está na lixeira")
            foto("29-localizar")
            tela.onNodeWithText("Trazer de volta").performClick()
            tela.waitUntil(10_000) { File(pastaDasNotas, "notas/bolo.md").exists() }
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("⚠ Bolo antigo")).fetchSemanticsNodes().isEmpty() }
            cenario.onActivity { modelo(it).editar() }
            esperar("[[att_guia1|Guia#pag=9]]")
            tela.onNodeWithContentDescription("Ligar a outra nota").performScrollTo()
            tela.waitForIdle()
            tocar("Ligar a outra nota")
            esperar("Em cartão")
            tela.onNodeWithText("Em cartão").performClick()
            tela.onNode(hasText("itens/forno--2026-12-01")).performClick()
            esperar("Nota inteira")
            tela.onNodeWithText("Nota inteira").performClick()
            esperar("\n\n[[itm_forno1|Forno]]\n\n")
        }
    }

    /** O Android avisa que o app voltou antes de entregar a foto escolhida. */
    @Test fun `foto escolhida passa na frente da leitura da pasta`() {
        for (i in 1..30) File(pastaDasNotas, "itens/n$i").apply { mkdirs() }.let { pasta ->
            File(pasta, "nota.md").writeText("Texto $i")
            File(pasta, "meta.json").writeText("""{"id":"itm_n$i","titulo":"Nota $i","ultimo_nome_conhecido":"n$i","criado_em":"2026-12-30T10:00:00-03:00","atualizado_em":"2026-12-30T10:00:00-03:00"}""")
        }
        val png = File(tmp.root, "x.png").also { imagem(it, 400, 300, 0xFFC8A078.toInt()) }
        abrirApp(nasNotas = false).use { cenario ->
            fun estado(): EstadoNotas { var e: EstadoNotas? = null; cenario.onActivity { e = modelo(it).estado.value }; return e!! }
            tela.waitUntil(20_000) { estado().run { !lendo && extraindo == 0 && catalogo.documentos.size == 30 } }
            val lidas = java.util.concurrent.CopyOnWriteArrayList<String>()
            // A fila do texto das fotos também passa pelas pastas, depois da leitura.
            ProvedorFalso.aoListar = { lidas += it }
            do { val havia = lidas.size; Thread.sleep(1_000); estado() } while (lidas.size != havia)
            lidas.clear()
            val comecou = java.util.concurrent.CountDownLatch(1)
            val podeSeguir = java.util.concurrent.CountDownLatch(1)
            ProvedorFalso.aoListar = { pasta ->
                lidas += pasta
                // A leitura para aqui até a foto ser entregue.
                if (pasta.endsWith("itens/n1")) { comecou.countDown(); podeSeguir.await(10, java.util.concurrent.TimeUnit.SECONDS) }
            }
            cenario.onActivity { modelo(it).atualizar() }
            assertTrue(comecou.await(10, java.util.concurrent.TimeUnit.SECONDS))
            var antes = -1
            cenario.onActivity { modelo(it).receber("Foto nova", listOf(Entrada("nova.png") { antes = lidas.count { p -> "itens/n" in p }; png.inputStream() })) }
            podeSeguir.countDown()
            tela.waitUntil(20_000) { estado().aberta?.editor != null }
            assertEquals(1, antes)
            // A leitura interrompida recomeça e termina, com a nota nova e cada pasta listada uma vez.
            lidas.clear()
            cenario.onActivity { modelo(it).atualizar() }
            tela.waitUntil(20_000) { estado().run { !lendo && extraindo == 0 && catalogo.documentos.size == 31 } }
            val item = estado().aberta!!.anexos.single()
            assertEquals(400 to 300, item.medidas)
            ProvedorFalso.aoListar = {}
        }
    }

    @Test fun `foto trocada por fora aparece nova na nota`() {
        val foto = File(pastaDasNotas, "itens/bolo/foto.png").apply { parentFile!!.mkdirs() }
        File(pastaDasNotas, "itens/bolo/nota.md").writeText("![f](foto.png)")
        File(pastaDasNotas, "itens/bolo/meta.json").writeText("""{"id":"itm_bolo1","titulo":"Bolo","ultimo_nome_conhecido":"bolo","criado_em":"2026-12-30T10:00:00-03:00","atualizado_em":"2026-12-30T10:00:00-03:00"}""")
        // Grande o bastante para ir ao cache do app.
        fun gravar(semente: Int, data: Long) {
            val sorte = java.util.Random(semente.toLong())
            val b = android.graphics.Bitmap.createBitmap(IntArray(700 * 700) { sorte.nextInt() or 0xFF000000.toInt() }, 700, 700, android.graphics.Bitmap.Config.ARGB_8888)
            b.setHasAlpha(false)
            foto.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            foto.setLastModified(data)
        }
        gravar(1, 1_700_000_000_000)
        abrirApp(nasNotas = false).use { cenario ->
            lateinit var m: NotasViewModel
            cenario.onActivity { m = modelo(it) }
            /** Passar pela atividade faz andar o que espera na thread principal. */
            fun ate(condicao: () -> Boolean) = tela.waitUntil(20_000) { var sim = false; cenario.onActivity { sim = condicao() }; sim }
            fun pronto() = ate { m.estado.value.run { !lendo && extraindo == 0 && catalogo.documentos.isNotEmpty() } }
            pronto()
            cenario.onActivity { m.abrir(m.estado.value.catalogo.documentos.single()) }
            ate { m.estado.value.aberta != null && m.imagemPronta("foto.png") != null }
            val primeira = m.imagemPronta("foto.png")
            val guardadas = File(contexto.cacheDir, "fotos-da-nota")
            ate { guardadas.listFiles().orEmpty().any { !it.name.startsWith("parcial") } }
            // Uma releitura sem mudança mantém a foto na memória.
            cenario.onActivity { m.atualizar() }
            pronto()
            tela.waitForIdle()
            assertTrue(primeira === m.imagemPronta("foto.png"))
            gravar(2, 1_700_000_100_000)
            cenario.onActivity { m.atualizar() }
            ate { m.imagemPronta("foto.png") !== primeira }
            pronto()
            val nova = kotlinx.coroutines.runBlocking { m.imagem("foto.png") }!!
            assertEquals(java.util.Random(2).nextInt() or 0xFF000000.toInt(), nova.asAndroidBitmap().getPixel(0, 0))
        }
    }

    @Test fun `midia e arquivo tem seletores separados`() {
        val app = org.robolectric.Shadows.shadowOf(contexto as android.app.Application)
        val png = File(tmp.root, "1000012345.png").also { imagem(it, 400, 300, 0xFFC8A078.toInt()) }
        abrirApp(nasNotas = false).use { cenario ->
            fun pedido(opcao: String): org.robolectric.shadows.ShadowActivity.IntentForResult {
                tocar("Adicionar")
                esperar(opcao)
                fotoDeCima("220-adicionar")
                tela.onNodeWithText(opcao, substring = true).performScrollTo().performClick()
                tela.waitUntil(10_000) { app.peekNextStartedActivityForResult() != null }
                return app.nextStartedActivityForResult
            }
            val arquivo = pedido("Escolher arquivo")
            assertEquals(Intent.ACTION_OPEN_DOCUMENT to "*/*", arquivo.intent.action to arquivo.intent.type)
            cenario.onActivity { org.robolectric.Shadows.shadowOf(it).receiveResult(arquivo.intent, android.app.Activity.RESULT_CANCELED, null) }
            val midia = pedido("Escolher mídia")
            val tipos = midia.intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList() ?: listOf(midia.intent.type)
            assertTrue("$midia", midia.intent.action == android.provider.MediaStore.ACTION_PICK_IMAGES || tipos == listOf("image/*", "video/*"))
            val escolhida = DocumentsContract.buildDocumentUri(AUTORIDADE, "primary:${png.name}")
            cenario.onActivity { org.robolectric.Shadows.shadowOf(it).receiveResult(midia.intent, android.app.Activity.RESULT_OK, Intent().setData(escolhida)) }
            var titulo: String? = null
            tela.waitUntil(20_000) { cenario.onActivity { titulo = modelo(it).estado.value.aberta?.titulo }; titulo != null }
            assertTrue(titulo, titulo!!.startsWith("Imagem de "))
            assertTrue(pastaDasNotas.walk().any { it.name == png.name && it.readBytes().contentEquals(png.readBytes()) })
        }
    }

    @Test fun `varias fotos seguidas viram uma captura`() {
        val app = org.robolectric.Shadows.shadowOf(contexto as android.app.Application)
        abrirApp().use { cenario ->
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/indice.json").exists() }
            tocar("Adicionar")
            esperar("Tirar várias fotos")
            tela.onNodeWithText("Tirar várias fotos", substring = true).performClick()
            fun responder(conteudo: String?) {
                tela.waitUntil(10_000) { app.peekNextStartedActivityForResult() != null }
                val pedido = app.nextStartedActivityForResult
                // O app de câmera grava no endereço que recebeu.
                val destino = pedido.intent.getParcelableExtra(android.provider.MediaStore.EXTRA_OUTPUT, Uri::class.java)!!
                if (conteudo != null) contexto.cacheDir.resolve("fotos/${destino.lastPathSegment!!.substringAfterLast('/')}").writeText(conteudo)
                Thread.sleep(1_100) // o nome da foto muda a cada segundo
                cenario.onActivity { a ->
                    org.robolectric.Shadows.shadowOf(a).receiveResult(pedido.intent, if (conteudo == null) android.app.Activity.RESULT_CANCELED else android.app.Activity.RESULT_OK, null)
                }
            }
            responder("a")
            responder("b")
            responder(null)
            tela.waitUntil(10_000) { pastaDasNotas.walk().count { it.extension == "jpg" } == 2 }
        }
    }

    @Test fun `menu maior que a tela rola ate o fim`() {
        var escolhido = 0
        abrirApp().use { cenario ->
            cenario.onActivity { atividade ->
                atividade.setContent { Menu(true, {}) { listOf((10..50).map { n -> ItemDeMenu("opção $n") { escolhido = n } }) } }
            }
            esperar("opção 10")
            foto("44-menu-longo")
            tela.onNodeWithText("opção 50").performScrollTo().performClick()
            tela.runOnIdle { assertEquals(50, escolhido) }
        }
    }

    @Test fun `itens so com texto voltam a ser notas em silencio e a tela nao fala em itens`() {
        fun pasta(caminho: String, id: String, titulo: String, extra: String = "") = File(pastaDasNotas, caminho).apply { mkdirs() }.also {
            File(it, "nota.md").writeText("---\nid: $id\n---\n# $titulo\ntexto")
            File(it, "meta.json").writeText("""{"id":"$id","titulo":"$titulo"$extra}""")
        }
        val presa = pasta("itens/presa", "itm_presa1", "Presa")
        File(presa, "nota.md").setLastModified(1_700_000_000_000)
        val foto = ""","tipo":"manual","campos":{"marca":"Bosch"},"anexos":[{"id":"att_guia1","arquivo":"guia.pdf"}]""".removePrefix("\"")
        File(pasta("itens/forno", "itm_forno1", "Forno", foto), "guia.pdf").writeText("pdf")
        File(pasta("caixa-de-entrada/serra", "itm_serra1", "Serra", foto.replace("att_guia1", "att_guia2")), "guia.pdf").writeText("pdf")
        abrirApp().use { cenario ->
            esperar("Presa")
            assertEquals("---\nid: itm_presa1\n---\n# Presa\ntexto", File(pastaDasNotas, "notas/presa.md").readText())
            assertEquals(1_700_000_000_000, File(pastaDasNotas, "notas/presa.md").lastModified())
            assertEquals(listOf("forno"), File(pastaDasNotas, "itens").list()!!.toList())
            cenario.onActivity { assertEquals(null, modelo(it).estado.value.mensagem) }
            tela.onNodeWithText("Manual  1 arquivo").assertExists()
            tela.onNodeWithText("Caixa de entrada  Manual  1 arquivo").assertExists()
            assertEquals(0, tela.onAllNodes(hasText("Item", substring = true)).fetchSemanticsNodes().size)
            foto("49-tudo-nota")

            tela.onNodeWithText("Serra").performClick()
            esperar("Editar", descricao = true)
            // Em uma nota com arquivos, o título mora no meta.json.
            tocar("Editar")
            campo(0).performTextReplacement("Serra circular")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Mais opções", descricao = true)
            assertTrue("\"titulo\": \"Serra circular\"" in File(pastaDasNotas, "caixa-de-entrada/serra/meta.json").readText())
            tocar("Mais opções")
            foto("50-menu-da-nota")
            tela.onNodeWithText("Tirar da caixa de entrada").performClick()
            // O aviso some sozinho, e em uma máquina lenta pode sumir antes de ser visto. O lugar novo da nota fica.
            tela.waitUntil(10_000) { var onde = ""; cenario.onActivity { onde = modelo(it).estado.value.aberta?.caminho?.texto.orEmpty() }; onde.startsWith("itens/serra") }
            assertTrue(File(pastaDasNotas, "itens/serra/guia.pdf").exists())
            tocar("Mais opções")
            tela.onNodeWithText("Tirar da caixa de entrada").assertDoesNotExist()
        }
    }

    @Test fun `entrada mostra so a caixa de entrada e organiza sem depender da busca`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/velha.md").writeText("# Já organizada")
        File(pastaDasNotas, "caixa-de-entrada").mkdir()
        listOf("Antiga", "Média", "Recente").forEachIndexed { i, titulo ->
            File(pastaDasNotas, "caixa-de-entrada/n$i.md").apply { writeText("# $titulo"); setLastModified(1_700_000_000_000 + i * 60_000) }
        }
        fun altura(titulo: String) = tela.onNodeWithText(titulo).fetchSemanticsNode().positionInRoot.y
        abrirApp(nasNotas = false).use { cenario ->
            esperar("Recente")
            esperar("Caixa de entrada") // o nome da aba, que chega com o fim da abertura
            tela.onNodeWithText("3").assertExists()
            tela.onNodeWithText("Já organizada").assertDoesNotExist()
            cenario.onActivity { modelo(it).verEntradaComo(Visualizacao.LISTA) }
            tela.waitUntil(10_000) { altura("Recente") < altura("Média") && altura("Média") < altura("Antiga") }
            foto("46-entrada")

            // Uma busca deixada na aba Notas não pode mudar o que se marca aqui.
            cenario.onActivity { modelo(it).busca = "organizada" }
            aba("Notas")
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Recente")).fetchSemanticsNodes().isEmpty() }
            tela.onNodeWithText("Já organizada").assertExists()
            foto("47-notas")
            aba("Entrada")
            esperar("Recente")
            tela.onNodeWithText("Recente").performTouchInput { longClick() }
            esperar("1 marcada")
            tocar("Mais opções")
            tela.onNodeWithText("Marcar tudo o que aparece").performClick()
            esperar("3 marcadas")
            tela.onNodeWithText("Antiga").performClick()
            esperar("2 marcadas")
            tocar("Mais opções")
            tela.onNodeWithText("Tirar da caixa de entrada").performClick()
            tela.waitUntil(10_000) { File(pastaDasNotas, "caixa-de-entrada").list()!!.toList() == listOf("n0.md") && File(pastaDasNotas, "notas").list()!!.size == 3 }
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Recente")).fetchSemanticsNodes().isEmpty() }
            tela.onNodeWithText("Antiga").performTouchInput { longClick() }
            tocar("Enviar para a lixeira")
            tela.onNodeWithText("Enviar para a lixeira").performClick()
            esperar("Nada para organizar")
            foto("48-entrada-vazia")
        }
    }

    @Test fun `ordenar, fixar, organizar varias e fazer lista de compras`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/a.md").writeText("---\ntipo: receita\n---\n# Água de coco\n## Ingredientes\n- 1 coco")
        File(pastaDasNotas, "notas/b.md").writeText("---\ntipo: receita\n---\n# Bolo\n## Ingredientes\n- 2 cocos\n- sal")
        File(pastaDasNotas, "notas/z.md").writeText("# Zebra\nnada")
        listOf("a", "b", "z").forEachIndexed { i, n -> File(pastaDasNotas, "notas/$n.md").setLastModified(1_700_000_000_000 + i * 60_000) }
        fun altura(titulo: String) = tela.onNodeWithText(titulo).fetchSemanticsNode().positionInRoot.y
        abrirApp().use { cenario ->
            esperar("Zebra")
            cenario.onActivity { modelo(it).verNotasComo(Visualizacao.LISTA) }
            tela.waitUntil(10_000) { altura("Zebra") < altura("Água de coco") }
            tocar("Ordem da lista")
            esperar("Nome, de A a Z")
            foto("31-ordem")
            tela.onNodeWithText("Nome, de A a Z").performClick()
            tela.waitUntil(10_000) { altura("Água de coco") < altura("Bolo") && altura("Bolo") < altura("Zebra") }

            tela.onNodeWithText("Zebra").performClick()
            esperar("nada")
            tocar("Mais opções")
            foto("43-menu-da-nota")
            tela.onNodeWithText("Fixar no topo").performClick()
            tela.waitUntil(10_000) { File(pastaDasNotas, "_sistema/fixadas.json").exists() }
            tocar("Voltar")
            esperar("Fixada", descricao = true)
            tela.waitUntil(10_000) { altura("Zebra") < altura("Água de coco") }

            tela.onNodeWithText("Água de coco").performTouchInput { longClick() }
            esperar("1 marcada")
            tela.onNodeWithText("Bolo").performClick()
            esperar("2 marcadas")
            foto("32-selecao")
            tocar("Pôr uma tag")
            esperar("Tags, separadas")
            tela.onNode(hasSetTextAction() and hasText("Tags", substring = true)).performTextInput("doce")
            tela.onNodeWithText("Pôr nas marcadas").performClick()
            tela.waitUntil(10_000) { listOf("a", "b").all { runCatching { "tags: [doce]" in File(pastaDasNotas, "notas/$it.md").readText() }.getOrDefault(false) } }
            esperar("#doce")

            cenario.onActivity { a -> listOf("a", "b").forEach { modelo(a).marcar(Caminho.de("notas/$it.md")) } }
            esperar("2 marcadas")
            tocar("Mais opções")
            tela.onNodeWithText("Fazer lista de compras").performClick()
            esperar("- [ ] 3 cocos\n- [ ] sal\n\n## Receitas\n- [[itm_")
            foto("33-compras")
            tocar("Voltar")
            tela.onNodeWithText("Descartar").performClick()

            esperar("Zebra")
            cenario.onActivity { modelo(it).marcar(Caminho.de("notas/z.md")) }
            esperar("1 marcada")
            tocar("Enviar para a lixeira")
            esperar("não são excluídos")
            tela.onNodeWithText("Enviar para a lixeira").performClick()
            tela.waitUntil(10_000) { File(pastaDasNotas, "lixeira/z.md").exists() }
            cenario.onActivity { modelo(it).abrirLixeira() }
            esperar("lixeira/z.md")
            foto("34-lixeira")
            tela.onNodeWithText("Restaurar").performClick()
            esperar("A lixeira está vazia")
            assertTrue(File(pastaDasNotas, "notas/z.md").exists())
        }
    }

    @Test fun `versoes anteriores, pdf e temporizador`() {
        File(pastaDasNotas, "notas").mkdir()
        val arquivo = File(pastaDasNotas, "notas/sopa.md")
        arquivo.writeText("---\ntipo: receita\ntitulo: Sopa\n---\ntexto zero\n\nFerva por 30 minutos.\n\n| a | b |\n|---|---|\n| **1** | 2 |\n\n- [x] feito\n\n> citação\n\n![foto](x.png)")
        File(pastaDasNotas, "notas/x.png").outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(-0x10000) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        fun versoes() = File(pastaDasNotas, "_sistema/versoes").walk().filter { it.extension == "md" }.sortedBy { it.name }.toList()
        abrirApp().use { cenario ->
            esperar("Sopa")
            tela.onNodeWithText("Sopa").performClick()
            esperar("texto zero")
            val sombra = org.robolectric.Shadows.shadowOf(contexto as android.app.Application)

            tocar("Modo cozinha")
            esperar("Toque em um tempo")
            foto("35-temporizador")
            val trecho = tela.onNode(hasText("Ferva por", substring = true))
            val links = trecho.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single()
            val link = links.getLinkAnnotations(0, links.length).single()
            assertEquals("30 minutos", links.substring(link.start, link.end))
            tela.runOnUiThread { (link.item as androidx.compose.ui.text.LinkAnnotation.Clickable).let { it.linkInteractionListener!!.onClick(it) } }
            val pedido = sombra.nextStartedActivity
            assertEquals("android.intent.action.SET_TIMER", pedido.action)
            assertEquals(1800, pedido.getIntExtra("android.intent.extra.alarm.LENGTH", 0))
            esperar("30 min enviado")
            tela.onNodeWithText("Sair da cozinha").performClick()

            tocar("Mais opções")
            tela.onNodeWithText("Compartilhar como PDF").performClick()
            val pdf = File(contexto.cacheDir, "compartilhar/sopa.pdf")
            var envio: Intent? = null
            tela.waitUntil(20_000) { sombra.nextStartedActivity?.let { envio = it }; envio != null }
            assertEquals("application/pdf", envio!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!.type)
            assertEquals("1", pdf.readText())

            for (i in 1..6) {
                tocar("Editar")
                esperar("Salvar")
                campo(1).performTextReplacement("texto $i\nlinha")
                tela.onNodeWithText("Salvar").performClick()
                esperar("Editar", descricao = true)
                tela.waitUntil(10_000) { versoes().size == minOf(i, 5) && (if (i == 1) "texto zero" else "texto ${i - 1}") in versoes().last().readText() }
            }
            // O texto original já saiu: só as 5 últimas ficam.
            assertEquals((1..5).map { "texto $it" }, versoes().map { v -> v.readLines().first { it.startsWith("texto") } })
            tocar("Mais opções")
            tela.onNodeWithText("Versões anteriores").performClick()
            esperar("O app guarda como")
            foto("36-versoes")
            tela.onAllNodes(hasText("Ver"))[0].performClick()
            esperar("texto 5")
            tela.onNodeWithText("O que mudou").performClick()
            esperar("texto 6")
            foto("37-versao")
            tela.onNodeWithText("Voltar a esta versão").performClick()
            esperar("Editar", descricao = true)
            esperar("texto 5")
            tela.waitUntil(10_000) { "texto 6" in versoes().last().readText() }
            assertTrue("tipo: receita" in arquivo.readText() && "texto 5\nlinha" in arquivo.readText())

            tocar("Mais opções")
            tela.onNodeWithText("Versões anteriores").performClick()
            esperar("O app guarda como")
            tela.onAllNodes(hasText("Excluir"))[0].performClick()
            esperar("não tem como voltar")
            tela.onNodeWithText("Excluir de vez").performClick()
            tela.waitUntil(10_000) { versoes().size == 4 && "texto 6" !in versoes().last().readText() }
        }
    }

    @Test fun `pdf de uma nota longa`() {
        val corpo = """
            # Manual
            Texto com **negrito**, *itálico*, ~~tachado~~, `código`, [site](https://exemplo.com), https://exemplo.com e [[itm_a|outra nota]][^1].
            Parede em #2D9E44 e rodapé em #FFF.

            ## Passos
            1. Primeiro passo, com um texto comprido o bastante para passar para a linha de baixo e mostrar que o recuo da lista continua certo.
               - dentro
                 - mais dentro
            2. Segundo
            - [ ] a fazer
            - [x] feito

            > Uma citação
            > > dentro de outra

            | Item | Preço | Observação |
            |:--|--:|:-:|
            | leite | 5,00 | uma observação bem comprida, que precisa quebrar em mais de uma linha dentro da célula da tabela |
            | **ovos** | 12,00 | x |

            ```kotlin
            val x = 1
            ```
            ![foto](a.png)
            ![some](b.png)

            ---
            [^1]: nota de rodapé
        """.trimIndent() + "\n\n" + (1..60).joinToString("\n\n") { "Parágrafo $it. " + "Texto para encher a página. ".repeat(it % 7 + 1) }
        val folhas = FolhasEmImagem("pdf")
        val foto = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(-0xff7f01) }
        com.notas.offline.editorreader.NotaEmPdf(folhas) { if (it == "a.png") foto else null }
            .escrever("Manual", listOf("Marca: Brastemp", "#casa"), corpo, java.io.ByteArrayOutputStream())
        assertTrue("${folhas.paginas}", folhas.paginas >= 4)
        folhas.imagens[0].let { p -> assertTrue((0 until p.height).any { y -> (0 until p.width).any { x -> p.getPixel(x, y) == 0xFF2D9E44.toInt() } }) }
        // Nada pode ser desenhado na margem de baixo, a não ser o número da página.
        folhas.imagens.forEach { pagina -> (800 * 2 until 805 * 2).forEach { y -> (0 until pagina.width).forEach { x -> assertEquals(-1, pagina.getPixel(x, y)) } } }
    }

    @Test fun `sumario, separar e juntar`() {
        File(pastaDasNotas, "itens/geladeira").mkdirs()
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "itens/geladeira/meta.json").writeText("""{"id":"itm_gela","titulo":"Geladeira","tags":["casa"],"campos":{"marca":"Brastemp"},"tipo":"manual","anexos":[{"id":"att_foto","arquivo":"foto.png"},{"id":"att_pdf","arquivo":"manual.pdf"}]}""")
        File(pastaDasNotas, "itens/geladeira/nota.md").writeText("Texto\n\n## Limpeza\n![foto](foto.png)\n\n### Porta\npano\n\n## Uso\n" + "linha\n\n".repeat(60) + "## Fim\nacabou")
        File(pastaDasNotas, "itens/geladeira/foto.png").writeBytes(byteArrayOf(1))
        File(pastaDasNotas, "itens/geladeira/manual.pdf").writeBytes(byteArrayOf(2))
        File(pastaDasNotas, "notas/casa.md").writeText("---\nid: itm_casa\n---\n# Casa\n[[itm_gela|limpar#sec=limpeza]] [[itm_gela|porta#sec=porta]] [[itm_gela|uso#sec=uso]] [[itm_gela|p2#pag=2]] [[att_foto|a foto]]")
        File(pastaDasNotas, "notas/cozinha.md").writeText("---\nid: itm_cozi\ntags: [reforma]\n---\n# Cozinha\nazulejo")
        File(pastaDasNotas, "_sistema").mkdir()
        File(pastaDasNotas, "_sistema/cores.json").writeText("""["itm_gela azul claro"]""")
        fun ler(caminho: String) = runCatching { File(pastaDasNotas, caminho).readText() }.getOrDefault("")
        abrirApp().use { cenario ->
            esperar("Geladeira")
            tela.onNodeWithText("Geladeira").performClick()
            esperar("Limpeza")
            tocar("Sumário")
            esperar("Porta")
            foto("40-sumario")
            tela.onNode(hasText("Fim") and androidx.compose.ui.test.hasClickAction()).performClick()
            esperar("acabou")

            tocar("Mais opções")
            tela.onNodeWithText("Separar uma seção").performClick()
            esperar("Escolha a seção")
            foto("41-separar")
            tela.onNode(hasText("Limpeza") and androidx.compose.ui.test.hasClickAction()).performClick()
            esperar("Separei")
            val nova = File(pastaDasNotas, "caixa-de-entrada").listFiles()!!.single { it.isDirectory }
            assertTrue(File(nova, "foto.png").exists())
            assertEquals("![foto](foto.png)\n\n## Porta\npano\n", com.notas.offline.indexgraph.Frontmatter.ler(File(nova, "nota.md").readText()).corpo)
            val id = Regex("\"id\": \"(itm_\\w+)\"").find(File(nova, "meta.json").readText())!!.groupValues[1]
            // A nota nova sai com a cor da original.
            assertTrue("$id azul claro" in ler("_sistema/cores.json"))
            assertTrue(ler("itens/geladeira/nota.md").startsWith("Texto\n\n[[$id|Limpeza]]\n\n## Uso"))
            tela.waitUntil(10_000) { "[[$id|limpar]] [[$id|porta#sec=porta]] [[itm_gela|uso#sec=uso]]" in ler("notas/casa.md") }
            assertTrue(File(pastaDasNotas, "_sistema/versoes/itm_gela").listFiles()!!.single().readText().contains("## Limpeza"))
            tocar("Voltar")

            esperar("Cozinha")
            cenario.onActivity { a -> listOf("notas/cozinha.md", "itens/geladeira").forEach { modelo(a).marcar(Caminho.de(it)) } }
            esperar("2 marcadas")
            tocar("Mais opções")
            tela.onNodeWithText("Juntar em uma nota só").performClick()
            esperar("Qual nota fica?")
            tela.onAllNodes(hasText("Cozinha") and isSelectable())[1].performClick()
            foto("42-juntar")
            tela.onNodeWithText("Juntar").performClick()
            // Ir para a lixeira é o último passo. O aviso na tela some sozinho e pode passar entre duas olhadas do teste.
            tela.waitUntil(10_000) { File(pastaDasNotas, "lixeira/geladeira/nota.md").exists() && !File(pastaDasNotas, "itens/geladeira").exists() }
            val junta = ler("itens/cozinha/nota.md")
            assertTrue(junta, "azulejo\n\n## Geladeira\n\n- Marca: Brastemp\n\nTexto\n\n[[$id|Limpeza]]\n\n### Uso" in junta)
            val meta = ler("itens/cozinha/meta.json")
            assertTrue(meta, "\"reforma\"" in meta && "\"casa\"" in meta && "itm_cozi" in meta)
            fun anexo(nome: String) = Regex("\"id\": \"(att_\\w+)\",\\s*\"arquivo\": \"$nome\"").find(meta)!!.groupValues[1]
            val casa = ler("notas/casa.md")
            assertTrue(casa, "[[itm_cozi|uso#sec=uso]] [[${anexo("manual.pdf")}|p2#pag=2]] [[${anexo("foto.png")}|a foto]]" in casa)
            // Depois de tudo, nenhum link ficou quebrado.
            assertEquals(emptyList<Any>(), com.notas.offline.indexgraph.LeitorDasNotas(ArquivosSaf(contexto.contentResolver, arvore("Notas"))).ler().problemas)
        }
    }

    @Test fun `gerenciar tags`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/a.md").writeText("---\ntags: [Doce, festa]\n---\n# Alfa")
        File(pastaDasNotas, "notas/b.md").writeText("---\ntags: [doces]\n---\n# Beta")
        abrirApp().use { cenario ->
            esperar("Alfa")
            cenario.onActivity { modelo(it).abrirTags() }
            esperar("Parecem a mesma")
            foto("38-tags")
            tela.onNodeWithText("Usar só #doces").performClick()
            esperar("Depois de juntar")
            tela.onNodeWithText("Juntar").performClick()
            esperarNoArquivo("notas/a.md", "tags: [doces, festa]")
            esperar("2 notas")
            tela.onNodeWithText("#festa").performClick()
            esperar("Nome da tag")
            foto("39-tag")
            campo(0).performTextReplacement("festa junina")
            tela.onNodeWithText("Renomear").performClick()
            esperarNoArquivo("notas/a.md", "tags: [doces, festa junina]")
            // O texto exato: o aviso "com #festa junina" pode aparecer antes de a lista ser refeita.
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("#festa junina")).fetchSemanticsNodes().isNotEmpty() }
            tela.onNodeWithText("#festa junina").performClick()
            esperar("Ver 1 nota")
            tela.onNodeWithText("Ver 1 nota").performClick()
            esperar("Notas")
            esperar("Alfa")
            tela.waitUntil(10_000) { tela.onAllNodes(hasText("Beta")).fetchSemanticsNodes().isEmpty() }
        }
    }

    @Test fun `atalhos do icone respeitam o que esta sendo escrito`() {
        PastasEscolhidas(contexto).escolher(Pasta.NOTAS, arvore("Notas"))
        fun atalho(nome: String) = Intent(contexto, PrincipalActivity::class.java).putExtra(PrincipalActivity.ATALHO, nome)
        ActivityScenario.launch<PrincipalActivity>(atalho("busca")).use {
            esperar("Notas")
            tela.waitUntil(10_000) { tela.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
        ActivityScenario.launch<PrincipalActivity>(atalho("nota")).use {
            esperar("Título")
            campo(1).performTextInput("não me perca")
            tela.waitForIdle()
        }
        tela.waitUntil(10_000) { File(contexto.filesDir, "rascunho.json").exists() }
        ActivityScenario.launch<PrincipalActivity>(atalho("nota")).use {
            esperar("não me perca")
            esperar("antes de usar o atalho")
        }
        // O pacote é escrito por extenso no XML: se não for o do app, o atalho não abre nada, ou abre outro app.
        val android = "http://schemas.android.com/apk/res/android"
        val destinos = contexto.resources.getXml(R.xml.atalhos).let { xml ->
            buildList {
                while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) if (xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && xml.name == "intent") {
                    add(xml.getAttributeValue(android, "targetPackage") to xml.getAttributeValue(android, "targetClass"))
                }
            }
        }
        assertEquals(List(3) { contexto.packageName to PrincipalActivity::class.java.name }, destinos)
    }

    @Test fun `backup alterado aparece nas pendencias e no registro`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/a.md").writeText("# Nota A")
        val backups = File(tmp.root, "Backups").apply { mkdir() }
        java.util.zip.ZipOutputStream(File(backups, "notas-backup--2026-12-01.zip").outputStream()).use { zip ->
            mapOf("notas/a.md" to "mudou", "manifesto.sha256" to "${"0".repeat(64)}  notas/a.md\n").forEach { (nome, texto) ->
                zip.putNextEntry(java.util.zip.ZipEntry(nome)); zip.write(texto.toByteArray()); zip.closeEntry()
            }
        }
        abrirApp().use { cenario ->
            esperar("Nota A")
            cenario.onActivity { modelo(it).escolherPasta(Pasta.BACKUPS, arvore("Backups")) }
            tela.waitForIdle()
            cenario.onActivity { modelo(it).conferirBackup(com.notas.offline.backup.ArquivoDeBackup(Caminho.de("notas-backup--2026-12-01.zip"), java.time.LocalDate.now(), 1)) }
            esperar("Este backup tem arquivos alterados")
            tela.onNodeWithText("Cancelar").performClick()
            aba("Pendências")
            esperar("Não conferem: notas/a.md")
            esperar("1 nota sem ligações")
            foto("30-pendencias")
            val registro = File(pastaDasNotas, "_sistema/logs").listFiles()!!.single().readText()
            assertTrue(registro, "\"tipo_conflito\":\"manifesto\"" in registro && "\"estado\":\"pendente\"" in registro)
            tela.onNodeWithText("Tirar da lista").performClick()
            tela.waitUntil(10_000) { runCatching { "dispensado" in File(pastaDasNotas, "_sistema/logs").listFiles()!!.first { it.extension == "jsonl" }.readText() }.getOrDefault(false) }
        }
    }

    @Test fun `backup, restauracao e lembrete`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/a.md").writeText("# Nota A\noriginal")
        val backups = File(tmp.root, "Backups").apply { mkdir() }
        abrirApp().use { cenario ->
            esperar("Nota A")
            cenario.onActivity { modelo(it).escolherPasta(Pasta.BACKUPS, arvore("Backups")) }
            aba("Ajustes")
            tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToNode(hasText("Nenhum backup ainda", substring = true))
            // O cartão começa atrás da barra das abas.
            tela.onRoot().performTouchInput { swipeUp(startY = centerY, endY = top) }
            tela.onNodeWithText("Fazer backup agora").performClick()
            esperar("Conferir e restaurar")
            foto("18-backup")
            assertTrue(backups.list()!!.single().matches(Regex("notas-backup--\\d{4}-\\d{2}-\\d{2}\\.zip")))
            File(pastaDasNotas, "notas/a.md").writeText("# Nota A\nestraguei")
            // O aviso de backup pronto cobre o fim da lista até ela ser rolada.
            tela.onRoot().performTouchInput { swipeUp(startY = centerY, endY = top) }
            tela.waitForIdle()
            tela.onNodeWithText("Conferir e restaurar").performClick()
            esperar("Tudo confere")
            tela.onNodeWithText("Restaurar").performClick()
            esperar("1 trocados")
            assertEquals("# Nota A\noriginal", File(pastaDasNotas, "notas/a.md").readText())
            assertTrue(File(pastaDasNotas, "lixeira").walk().any { it.isFile && it.readText().endsWith("estraguei") })
        }
        val lembrete = Lembrete(contexto)
        val hoje = java.time.LocalDate.now()
        assertTrue(!lembrete.deveAvisar(null))
        lembrete.ligar(true)
        assertTrue(lembrete.deveAvisar(null) && lembrete.deveAvisar(hoje.minusDays(7)) && !lembrete.deveAvisar(hoje.minusDays(6)))
        // A tarefa perdida em uma atualização volta quando o app abre; desligado, nada volta.
        val agenda = contexto.getSystemService(android.app.job.JobScheduler::class.java)
        agenda.cancelAll()
        lembrete.manter()
        assertEquals(TarefaDoLembrete::class.java.name, agenda.allPendingJobs.single().service.className)
        lembrete.ligar(false)
        lembrete.manter()
        assertTrue(agenda.allPendingJobs.isEmpty())
        lembrete.ligar(true)
        lembrete.adiar(1)
        assertTrue(!lembrete.deveAvisar(null) && lembrete.deveAvisar(null, hoje.plusDays(1)))
        org.robolectric.Shadows.shadowOf(contexto as android.app.Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        lembrete.avisar(hoje.minusDays(8))
        val aviso = contexto.getSystemService(android.app.NotificationManager::class.java).activeNotifications.single().notification
        assertEquals(listOf("Fazer backup agora", "Adiar", "Dispensar"), aviso.actions.map { it.title.toString() })
    }

    @Test fun `tema e cor de destaque`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/a.md").writeText("# Nota A\nVeja [[itm_x|outra nota]]")
        abrirApp().use { cenario ->
            esperar("Nota A")
            aba("Ajustes")
            esperar("Cor de destaque")
            for (tema in listOf("Claro", "Escuro", "AMOLED")) {
                tela.onNodeWithText(tema).performClick()
                tela.waitForIdle()
                cenario.onActivity {
                    val barras = androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView)
                    assertEquals(tema, tema == "Claro", barras.isAppearanceLightStatusBars)
                    // Sem isto, o Android recria a tela a cada troca, e ela pisca.
                    val info = it.packageManager.getActivityInfo(it.componentName, 0)
                    assertTrue(info.configChanges and android.content.pm.ActivityInfo.CONFIG_UI_MODE != 0)
                }
                for (cor in listOf("Azul", "Amarelo", "Violeta")) {
                    tocar(cor)
                    foto("50-$tema-$cor")
                }
            }
            assertEquals(Tema.AMOLED to Destaque.VIOLETA, Aparencia.tema to Aparencia.destaque)
            cenario.recreate()
            assertEquals(Tema.AMOLED to Destaque.VIOLETA, Aparencia.tema to Aparencia.destaque)
            esperar("Cor de destaque")
            // O canto da tela é o fundo do app.
            assertEquals(0xFF000000.toInt(), tela.onRoot().captureToImage().asAndroidBitmap().getPixel(4, 300))
            aba("Notas")
            foto("51-lista-amoled")
        }
    }

    @Test fun `fundo escuro nunca tem cor, e o destaque e exato e legivel`() {
        for (destaque in Destaque.entries) for (tema in Tema.entries) cores(tema, destaque).run {
            if (tema != Tema.CLARO) listOf(
                background, surface, surfaceDim, surfaceBright, surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
                surfaceContainerHigh, surfaceContainerHighest, surfaceVariant, surfaceTint,
            ).forEach { assertTrue("$destaque $it", it.red == it.green && it.green == it.blue) }
            if (tema == Tema.AMOLED) assertEquals(Color.Black, background)
            assertEquals(destaque.argb, primary.toArgb())
            fun contraste(a: Color, b: Color) = ColorUtils.calculateContrast(a.toArgb(), b.toArgb())
            assertTrue("$destaque", contraste(onPrimary, primary) >= 4.4)
            assertTrue("$destaque", contraste(destaqueEmTexto, surfaceContainerHigh) >= 4.45)
        }
    }

    @Test fun `cor da nota sempre da para ler, e a linha guardada volta igual`() {
        fun contraste(a: Color, b: Color) = ColorUtils.calculateContrast(a.toArgb(), b.toArgb())
        for (tom in Tom.entries) for (tema in Tema.entries) for (invertida in listOf(false, true)) {
            val cor = CorDaNota(tom, tema, invertida)
            cor.esquema.run {
                mapOf(
                    "título" to (onBackground to background), "texto" to (onSurface to surfaceContainer), "texto suave" to (onSurfaceVariant to surfaceContainer),
                    "texto em destaque" to (onSurface to surfaceContainerHigh), "suave em destaque" to (onSurfaceVariant to surfaceContainerHigh),
                    "link" to (destaqueEmTexto to surfaceContainer), "link em destaque" to (destaqueEmTexto to surfaceContainerHigh),
                    "botão" to (onPrimary to primary), "marca" to (tertiary to surfaceContainer), "erro" to (error to surfaceContainer),
                    "escolhido" to (onSecondaryContainer to secondaryContainer),
                ).forEach { (nome, par) -> assertTrue("$cor $nome ${contraste(par.first, par.second)}", contraste(par.first, par.second) >= 4.45) }
                if (tema == Tema.AMOLED) assertEquals(Color.Black, if (invertida) surfaceContainer else background)
            }
            assertEquals(mapOf("itm_x" to cor), CorDaNota.ler(listOf("itm_y roxo claro", cor.escrita("itm_x"), "itm_z")))
        }
        // Os tons escolhidos à mão.
        CorDaNota(Tom.VERMELHO, Tema.ESCURO).esquema.run { assertEquals(Color(0xFF300F18) to Color(0xFF77172E), background to surfaceContainer) }
        CorDaNota(Tom.AZUL, Tema.CLARO, true).esquema.run { assertEquals(Color(0xFF156CDD), background) }
    }

    /** Nada do que se abre de dentro de uma nota pode sumir no fundo, em nenhuma cor, nem nas cores do app. */
    @Test fun `caixas, opcoes e listas aparecem em todas as cores`() {
        fun contraste(a: Color, b: Color) = ColorUtils.calculateContrast(a.toArgb(), b.toArgb())
        fun distancia(a: Color, b: Color): Float {
            val espaco = androidx.compose.ui.graphics.colorspace.ColorSpaces.Oklab
            val x = a.convert(espaco)
            val y = b.convert(espaco)
            return kotlin.math.sqrt((x.red - y.red).let { it * it } + (x.green - y.green).let { it * it } + (x.blue - y.blue).let { it * it })
        }
        val daNota = Tom.entries.flatMap { tom -> Tema.entries.flatMap { tema -> listOf(false, true).map { CorDaNota(tom, tema, it) } } }
        val esquemas = daNota.map { it.toString() to it.esquemaDosPaineis } + Tema.entries.flatMap { t -> Destaque.entries.map { "app $t $it" to cores(t, it) } }
        assertEquals(90, esquemas.size)
        esquemas.forEach { (nome, esquema) ->
            esquema.run {
                mapOf(
                    "caixa na janela" to (caixaDeTexto to surfaceContainerHigh), "caixa na folha" to (caixaDeTexto to surfaceContainerLow),
                    "caixa no cartão" to (caixaDeTexto to surfaceContainer), "caixa na tela" to (caixaDeTexto to surface),
                    "lista na tela" to (surfaceContainerHigh to surface), "lista na folha" to (surfaceContainerHigh to surfaceContainerLow),
                    "opção na tela" to (surfaceContainer to surface), "escolhida na janela" to (primary to surfaceContainerHigh),
                    "escolhida na tela" to (primary to surface), "marcado no menu" to (secondaryContainer to surfaceContainerLow),
                    "marcado na tela" to (secondaryContainer to surface), "cursor" to (cursorSobre(caixaDeTexto) to caixaDeTexto),
                ).forEach { (parte, par) -> distancia(par.first, par.second).let { assertTrue("$nome $parte $it", it >= .03f) } }
                val fundos = mapOf("janela" to surfaceContainerHigh, "menu" to surfaceContainerLow, "tela" to surface, "cartão" to surfaceContainer)
                (fundos + ("caixa" to caixaDeTexto)).forEach { (lugar, fundo) ->
                    mapOf("texto" to onSurface, "texto suave" to onSurfaceVariant).forEach { (letra, cor) -> contraste(cor, fundo).let { assertTrue("$nome $letra em $lugar $it", it >= 4.45) } }
                }
                fundos.forEach { (lugar, fundo) -> contraste(destaqueEmTexto, fundo).let { assertTrue("$nome botão em $lugar $it", it >= 4.45) } }
                assertTrue("$nome escolhida", contraste(onPrimary, primary) >= 4.4)
                assertTrue("$nome marcado", contraste(onSecondaryContainer, secondaryContainer) >= 4.45)
            }
        }
    }

    /** As peças de uma janela do editor em todas as cores, para olhar. Uma caixa de texto em janela de verdade não estabiliza no teste. */
    @Test @Config(qualifiers = "w1500dp-h2300dp-mdpi") fun `janelas em todas as cores, em uma imagem`() {
        ActivityScenario.launch(PrincipalActivity::class.java).use { cenario ->
            cenario.onActivity { atividade ->
                atividade.setContent {
                    TemaNotas {
                        Column {
                            Tom.entries.forEach { tom ->
                                Row {
                                    Tema.entries.forEach { tema ->
                                        listOf(false, true).forEach { invertida ->
                                            ComCores(CorDaNota(tom, tema, invertida).esquemaDosPaineis) {
                                                Surface(Modifier.weight(1f).padding(4.dp), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerHigh) {
                                                    Column(Modifier.padding(10.dp), Arrangement.spacedBy(6.dp)) {
                                                        Text("${tom.nome} ${tema.nome}${if (invertida) " inv." else ""}")
                                                        Escolha(listOf(1 to "Copiar", 2 to "Link", 3 to "Nota"), 1, preencher = true, naJanela = true) {}
                                                        CampoDeTexto("", {}, "Texto para copiar", Modifier.fillMaxWidth())
                                                        BotaoTexto({}) { Text("Cancelar") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            tela.onNodeWithText("Rosa AMOLED inv.").assertExists()
            foto("190-janelas-em-todas-as-cores")
        }
    }

    @Test fun `escolher a cor da nota`() {
        File(pastaDasNotas, "notas").mkdir()
        val arquivo = File(pastaDasNotas, "notas/sala.md")
        arquivo.writeText("# Reforma da sala\nPintar a parede principal em #F4F1EA e trocar o [rodapé](https://exemplo.com).\n\n## Materiais\n- Tinta **branca**, duas latas\n- [ ] Rolo\n\n> Medir antes\n\n`fita` e [[itm_outra1|Outra nota]]\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n## Prazo\nSexta")
        File(pastaDasNotas, "notas/outra.md").writeText("---\nid: itm_outra1\n---\n# Outra nota\nTexto")
        val cores = File(pastaDasNotas, "_sistema/cores.json")
        fun pixel() = tela.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().getPixel(4, 900)
        abrirApp().use { cenario ->
            fun barrasClaras(): Boolean {
                var claras = false
                cenario.onActivity { claras = androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars }
                return claras
            }
            tocarNoTexto("Reforma da sala")
            esperar("Editar", descricao = true)
            tocar("Cor da nota")
            esperar("Sem cor")
            // Todas as cores aparecem sem rolar.
            for (tema in Tema.entries) for (tom in Tom.entries) tela.onNodeWithContentDescription("${tom.nome}, ${tema.nome}").assertIsDisplayed()
            fotoDeCima("110-seletor")
            // Dois toques seguidos em uma nota que ainda não tinha ID.
            tocar("Azul, Claro")
            tocar("Vermelho, Escuro")
            esperarNoArquivo("_sistema/cores.json", "vermelho escuro")
            tela.waitUntil(10_000) { pixel() == 0xFF300F18.toInt() }
            assertEquals(1, Regex("itm_").findAll(cores.readText()).count())
            val id = Regex("itm_\\w+").find(cores.readText())!!.value
            assertTrue(id in arquivo.readText())
            assertEquals(false, barrasClaras())
            fotoDeCima("111-seletor-vermelho")
            val antes = arquivo.readText()
            tocarNoTexto("Invertida")
            esperarNoArquivo("_sistema/cores.json", "$id vermelho escuro invertida")
            tela.waitUntil(10_000) { pixel() == 0xFF77172E.toInt() }
            tocarNoTexto("Normal")
            tela.waitUntil(10_000) { pixel() == 0xFF300F18.toInt() }
            fecharFolha()
            foto("112-nota-vermelha")
            tocar("Editar")
            esperar("Salvar")
            tela.waitForIdle()
            foto("113-edicao-vermelha")
            tocar("Prévia")
            esperar("Voltar ao texto", descricao = true)
            foto("114-previa-vermelha")
            tocar("Voltar")
            esperar("Editar", descricao = true)
            // A cor não mexe no texto, e a edição de antes dela não vira conflito.
            assertEquals(antes, arquivo.readText())
            for ((i, qual) in listOf(CorDaNota(Tom.AZUL, Tema.CLARO), CorDaNota(Tom.AZUL, Tema.CLARO, true), CorDaNota(Tom.AMARELO, Tema.CLARO), CorDaNota(Tom.VERDE, Tema.AMOLED, true)).withIndex()) {
                cenario.onActivity { a -> modelo(a).run { mudarCor(estado.value.catalogo.documentos.first { it.id?.texto == id }, qual) } }
                esperarNoArquivo("_sistema/cores.json", qual.escrita(id))
                tela.waitUntil(10_000) { pixel() == qual.esquema.background.toArgb() }
                assertEquals(qual == CorDaNota(Tom.AZUL, Tema.CLARO) || qual.tom == Tom.AMARELO, barrasClaras())
                foto("115-nota-$i")
            }
            tocar("Mais opções")
            esperar("Ver ligações")
            fotoDeCima("116-menu")
            tocarNoTexto("Ver ligações")
            tela.waitForIdle()
            assertEquals(false, barrasClaras())
            foto("117-ligacoes")
            tocar("Fechar")
            tela.waitForIdle()
            tocar("Sumário")
            esperar("Fechar", descricao = true)
            tela.waitForIdle()
            assertEquals(false, barrasClaras())
            tocar("Fechar")
            tela.waitForIdle()
            tocar("Cor da nota")
            tocarNoTexto("Sem cor")
            tela.waitUntil(10_000) { cores.readText().trim() == "[]" }
            assertEquals(cores(Tema.CLARO, Aparencia.destaque).background.toArgb(), pixel())
            assertEquals(true, barrasClaras())
        }
    }

    @Test fun `cores e separadores nas listas`() {
        fun nota(caminho: String, id: String, texto: String, quando: Int, extra: String = "") = File(pastaDasNotas, caminho).apply { parentFile!!.mkdirs() }.run {
            writeText("---\nid: $id\n$extra---\n$texto")
            setLastModified(1_790_000_000_000 - quando * 1000L)
        }
        nota("itens/bolo/nota.md", "itm_bolo1", "Receita", 1)
        File(pastaDasNotas, "itens/bolo/meta.json").writeText("""{"id":"itm_bolo1","titulo":"Bolo de cenoura","tags":["receita","doce"]}""")
        imagem(File(pastaDasNotas, "itens/bolo/foto.png"), 400, 300, 0xFFC8A078.toInt())
        nota("notas/viagem.md", "itm_viagem1", "# Roteiro da viagem\nDia 1: chegada às 14h, deixar as malas e caminhar no centro.\nDia 2: mercado cedo e museu à tarde.", 2, "tags: [viagem]\n")
        nota("notas/sala.md", "itm_sala1", "# Medidas da sala\nParede da janela: 3,40 m. Sofá até 2,10 m.", 3, "tags: [casa, reforma]\n")
        nota("notas/ideia.md", "itm_ideia1", "# Ideia\nTrês prateleiras", 4, "tags: [casa]\n")
        nota("notas/fone.md", "itm_fone1", "# Telefone\nAtende aos sábados", 5, "tags: [contatos]\n")
        nota("notas/tv.md", "itm_tele1", "# Televisão\nControle na gaveta da sala", 6, "tags: [manual]\n")
        File(pastaDasNotas, "_sistema").mkdirs()
        File(pastaDasNotas, "_sistema/fixadas.json").writeText("""["itm_bolo1","itm_viagem1"]""")
        File(pastaDasNotas, "_sistema/cores.json").writeText("""["itm_bolo1 laranja claro","itm_viagem1 azul claro invertida","itm_sala1 vermelho escuro","itm_ideia1 amarelo claro","itm_tele1 verde amoled invertida"]""")
        abrirApp().use { cenario ->
            esperar("Medidas da sala")
            fun parada() { tela.waitForIdle(); Thread.sleep(400); tela.waitForIdle() }
            parada()
            foto("120-lista-com-cores")
            fun temCor(cor: Long) = tela.onRoot().captureToImage().asAndroidBitmap().let { b -> (0 until b.height step 8).any { y -> (0 until b.width step 8).any { x ->
                // O toque deixa um véu fraco sobre o cartão.
                val p = b.getPixel(x, y)
                listOf(16, 8, 0).all { kotlin.math.abs((p shr it and 255) - (cor.toInt() shr it and 255)) <= 12 }
            } } }
            assertTrue(temCor(0xFF77172E))
            for (visual in listOf(Visualizacao.CARTOES, Visualizacao.MURAL)) {
                cenario.onActivity { modelo(it).verNotasComo(visual) }
                parada()
                tela.waitUntil(10_000) { temCor(0xFF77172E) }
                foto("121-$visual-com-cores")
            }
            // A marcada fica como qualquer outra marcada, e a cor volta depois.
            tela.onNodeWithText("Medidas da sala").performTouchInput { longClick() }
            esperar("1 marcada")
            parada()
            foto("122-marcada-com-cores")
            assertTrue(!temCor(0xFF77172E))
            tela.onNodeWithText("Medidas da sala").performClick()
            parada()
            tela.waitUntil(10_000) { temCor(0xFF77172E) }
            foto("122-desmarcada")
            cenario.onActivity { Aparencia.mudarTema(contexto, Tema.ESCURO); modelo(it).busca = "sala" }
            parada()
            foto("123-busca-no-escuro")
            cenario.onActivity { modelo(it).verNotasComo(Visualizacao.LISTA) }
            parada()
            foto("124-lista-busca-no-escuro")
        }
    }

    @Test fun `icone do app na cor de destaque`() {
        fun icones() = contexto.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(contexto.packageName), 0).map { it.activityInfo }
        fun corDoIcone(info: android.content.pm.ActivityInfo): Int {
            val desenho = info.loadIcon(contexto.packageManager) as android.graphics.drawable.AdaptiveIconDrawable
            return Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).also { desenho.background.run { setBounds(0, 0, 10, 10); draw(android.graphics.Canvas(it)) } }.getPixel(5, 5)
        }
        val vistos = Bitmap.createBitmap(2000, 200, Bitmap.Config.ARGB_8888)
        // Este nome não muda, para o ícone não sair do lugar ao atualizar.
        assertEquals(listOf("com.notas.offline.MainActivity"), icones().map { it.name })
        abrirApp().use { cenario ->
            for (destaque in Destaque.entries.reversed()) {
                cenario.onActivity { Aparencia.mudarDestaque(it, destaque) }
                val antes = icones().map { it.name }
                // Indo para a câmera, nada muda.
                cenario.onActivity { it.startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)) }
                cenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                assertEquals(antes, icones().map { it.name })
                cenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                cenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                val unico = icones().single()
                assertEquals(destaque.argb, corDoIcone(unico))
                unico.loadIcon(contexto.packageManager).run { setBounds(destaque.ordinal * 200, 0, destaque.ordinal * 200 + 200, 200); draw(android.graphics.Canvas(vistos)) }
                assertEquals("com.notas.offline.PrincipalActivity", unico.targetActivity)
                cenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            }
        }
        File("build/telas/125-icones.png").apply { parentFile!!.mkdirs() }.outputStream().use { vistos.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `nome do app na tela inicial`() {
        val pacotes = contexto.packageManager
        fun ligado() = pacotes.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(contexto.packageName), 0).single().activityInfo
        // Toda combinação de cor e nome existe no manifesto, com o nome certo.
        for (nome in NomeDoApp.entries) for (destaque in Destaque.entries) {
            val info = pacotes.getActivityInfo(IconeDoApp.componente(contexto, destaque, nome), PackageManager.MATCH_DISABLED_COMPONENTS)
            assertEquals(nome.nome, info.loadLabel(pacotes).toString())
        }
        assertEquals("Notas", ligado().loadLabel(pacotes).toString())
        abrirApp().use { cenario ->
            fun sair() { cenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); cenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED) }
            cenario.onActivity { Aparencia.mudarDestaque(it, Destaque.VERDE); Ajustes.mudarNome(it, NomeDoApp.WIKIPOBRE) }
            sair()
            assertEquals("com.notas.offline.IconeVerdeWikipobre", ligado().name)
            cenario.onActivity { Ajustes.mudarNome(it, NomeDoApp.ANOTADO_AMORE) }
            sair()
            // A foto fica, mesmo com outra cor.
            cenario.onActivity { Aparencia.mudarDestaque(it, Destaque.ROSA) }
            sair()
            assertEquals("com.notas.offline.IconeAnotadoAmore", ligado().name)
            val icone = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
            ligado().loadIcon(pacotes).run { setBounds(0, 0, 216, 216); draw(android.graphics.Canvas(icone)) }
            File("build/telas/130-icone-amore.png").apply { parentFile!!.mkdirs() }.outputStream().use { icone.compress(Bitmap.CompressFormat.PNG, 100, it) }
            cenario.onActivity { Ajustes.mudarNome(it, NomeDoApp.NOTAS); Aparencia.mudarDestaque(it, Destaque.AZUL) }
            sair()
            assertEquals("com.notas.offline.MainActivity", ligado().name)
        }
    }

    @Test @Config(qualifiers = "+night") fun `ajustes de nome, abertura e sumario`() {
        notaLonga()
        abrirApp().use { cenario ->
            esperar("Planos")
            aba("Ajustes")
            esperar("Cor de destaque")
            val lista = tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            repeat(2) { lista.performTouchInput { swipeUp(startY = centerY, endY = centerY - 300) }; tela.waitForIdle() }
            foto("131-nome")
            filmar("132-amore", quadros = 8) { tela.onNodeWithText("Anotado amore").performClick() }
            tela.waitForIdle()
            foto("133-amore")
            val gif = tela.onNode(hasContentDescription("Anotado amore")).fetchSemanticsNode()
            val barra = tela.onNode(hasText("Ajustes") and isSelectable()).fetchSemanticsNode().boundsInRoot
            assertTrue("${gif.boundsInRoot} $barra", gif.boundsInRoot.height == gif.size.height.toFloat() && gif.boundsInRoot.bottom < barra.top)
            assertEquals(NomeDoApp.ANOTADO_AMORE, Ajustes.nomeDoApp)
            lista.performScrollToNode(hasText("Anota Aí"))
            tela.onNodeWithText("Anota Aí").performClick()
            tela.waitForIdle()
            tela.onNode(hasContentDescription("Anotado amore")).assertDoesNotExist()
            lista.performScrollToNode(hasText("Sumário no menu"))
            tela.onNodeWithText("Sumário no menu").performClick()
            lista.performScrollToNode(hasText("Abrir o app em"))
            // O botão da Abertura, e não a aba nem o nome do app, que também são "Notas".
            val altura = tela.onNodeWithText("Abrir o app em").fetchSemanticsNode().positionInRoot.y
            tela.onAllNodes(hasText("Notas") and androidx.compose.ui.test.hasClickAction()).let { nos ->
                nos[nos.fetchSemanticsNodes().withIndex().filter { it.value.positionInRoot.y > altura }.minBy { it.value.positionInRoot.y }.index].performClick()
            }
            tela.waitForIdle()
            foto("134-abertura-e-nota")
            assertEquals(true to true, Ajustes.abrirNasNotas to Ajustes.sumarioNoMenu)
            aba("Entrada")
            aba("Notas")
            tocarNoTexto(TITULO_LONGO)
            esperar("Editar", descricao = true)
            tela.onNodeWithContentDescription("Sumário").assertDoesNotExist()
            tocar("Mais opções")
            tocarNoTexto("Sumário")
            esperar("Nível 4")
        }
        ActivityScenario.launch(PrincipalActivity::class.java).use {
            esperar("Buscar nas notas")
            tela.onNode(naBarra("Notas")).assertIsSelected()
        }
    }

    @Test @Config(qualifiers = "+night") fun `nota em varios cartoes, com tags, arquivos e referencias fora`() {
        val pasta = File(pastaDasNotas, "itens/viagem").apply { mkdirs() }
        File(pasta, "nota.md").writeText("## Antes de sair\n- [ ] Fechar o gás\n- [ ] Levar o carregador\n\n&nc;\n\n## Dia 1\nChegada às 14h, deixar as malas e caminhar no centro.\n&nc;\n## Dia 2\nMercado cedo e museu à tarde.")
        File(pasta, "meta.json").writeText("""{"esquema":1,"id":"itm_viagem1","titulo":"Viagem","tags":["viagem","minas"],"anexos":[{"id":"att_foto1","arquivo":"foto.png","largura":400,"altura":300}]}""")
        imagem(File(pasta, "foto.png"), 400, 300, 0xFFC8A078.toInt())
        File(pastaDasNotas, "notas").mkdir()
        listOf("Orçamento da casa", "Lista de compras", "Pintura do quarto").forEachIndexed { i, t -> File(pastaDasNotas, "notas/r$i.md").writeText("---\nid: itm_ref$i\ntitulo: $t\n---\nVer [[itm_viagem1|Viagem]]") }
        File(pastaDasNotas, "notas/longa.md").writeText("---\nid: itm_longa1\ntitulo: Longa\ntags: [fim]\n---\n" + (1..5).joinToString("\n\n&nc;\n\n") { "## Parte $it\n" + "Sexta em Ouro Preto, com almoço no centro. ".repeat(12) })
        abrirApp().use { cenario ->
            esperar("Viagem")
            fun abrirFilmando(nome: String, titulo: String) = filmar(nome, quadros = 7) {
                tela.onNodeWithText(titulo).performClick()
                val limite = System.currentTimeMillis() + 10_000
                fun aberta(): Boolean { var sim = false; cenario.onActivity { sim = modelo(it).estado.value.aberta != null }; return sim }
                while (!aberta() && System.currentTimeMillis() < limite) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
            }
            abrirFilmando("140-cartoes-abre", "Viagem")
            esperar("Dia 2")
            foto("141-cartoes")
            tela.onNodeWithText("Tags").assertDoesNotExist()
            val y = { texto: String -> tela.onNodeWithText(texto).fetchSemanticsNode().positionInRoot.y }
            assertTrue(y("Dia 2") < y("#viagem") && y("#viagem") < y("Arquivos") && y("Arquivos") < y("Referenciado em"))
            tocar("Levar o carregador")
            esperarNoArquivo("itens/viagem/nota.md", "- [x] Levar o carregador")
            cenario.onActivity { a -> modelo(a).run { mudarCor(estado.value.catalogo.documentos.first { it.id?.texto == "itm_viagem1" }, CorDaNota(Tom.VERMELHO, Tema.ESCURO)) } }
            esperarNoArquivo("_sistema/cores.json", "vermelho escuro")
            Thread.sleep(500)
            foto("142-cartoes-com-cor")
            tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToNode(hasText("Pintura do quarto"))
            foto("143-referencias")
            tela.onNodeWithText("Pintura do quarto").performClick()
            esperar("Ver ")
            tela.waitForIdle()
            tocar("Voltar")
            tela.waitForIdle()
            tocarNoTexto("Viagem")
            esperar("Editar", descricao = true)
            esperar("Dia 2")
            tocar("Editar")
            esperar("Salvar")
            foto("144-edicao")
            tocar("Prévia")
            esperar("Voltar ao texto", descricao = true)
            foto("145-previa")
            tocar("Voltar")
            esperar("Editar", descricao = true)
            tocar("Voltar")
            tocarNoTexto("Longa")
            esperar("Parte 1")
            val leitura = tela.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            repeat(4) { i -> foto("146-longa-$i"); leitura.performTouchInput { swipeUp(startY = centerY + 200, endY = centerY - 170) } }
            tocar("Sumário")
            tela.onAllNodesWithText("Parte 3").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            tela.waitForIdle()
            foto("147-parte-3")
        }
    }

    /** Um ponto da borda da tela, onde só há o fundo. */
    private fun fundoDaTela() = tela.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().getPixel(4, 900)

    @Test fun `entrada se filtra por tipo, e a selecao segue o filtro`() {
        File(pastaDasNotas, "caixa-de-entrada").mkdir()
        fun nota(nome: String, titulo: String, tipo: String?) =
            File(pastaDasNotas, "caixa-de-entrada/$nome.md").writeText("---\nid: itm_$nome\n${tipo?.let { "tipo: $it\n" }.orEmpty()}---\n# $titulo\nTexto")
        nota("ideia", "Ideia solta", null)
        nota("viagem", "Roteiro", "viagem") // de um modelo da pessoa
        nota("bolo", "Bolo de fubá", "receita")
        nota("casa", "Casa nova", "enxoval")
        val todas = setOf("Ideia solta", "Roteiro", "Bolo de fubá", "Casa nova")
        fun filtro(nome: String) = tela.onNode(hasText(nome) and isSelectable() and !naBarra(nome))
        fun mostra(vararg titulos: String) = tela.waitUntil(10_000) {
            todas.filter { tela.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty() }.toSet() == titulos.toSet()
        }
        abrirApp(nasNotas = false).use { cenario ->
            mostra(*todas.toTypedArray())
            filtro("Tudo").assertIsSelected()
            foto("220-entrada-tudo")
            filtro("Notas").performClick()
            mostra("Ideia solta", "Roteiro")
            cenario.onActivity { modelo(it).marcarTudo() }
            filtro("Receitas").performScrollTo().performClick()
            mostra("Bolo de fubá")
            cenario.onActivity { assertEquals(emptySet<Any>(), modelo(it).estado.value.selecao) }
            foto("221-entrada-receitas")
            filtro("Manuais").performScrollTo().performClick()
            esperar("Nenhum manual na caixa de entrada.")
            filtro("Enxoval").performScrollTo().performClick()
            mostra("Casa nova")
            aba("Notas")
            esperar("Fora da caixa de entrada")
            aba("Entrada")
            mostra("Casa nova")
            filtro("Tudo").performScrollTo().performClick()
            mostra(*todas.toTypedArray())
        }
    }

    @Test fun `aba Notas leva o nome do app e comeca fora da entrada`() {
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "caixa-de-entrada").mkdir()
        File(pastaDasNotas, "notas/sala.md").writeText("# Reforma da sala\nTinta")
        File(pastaDasNotas, "caixa-de-entrada/ideia.md").writeText("# Ideia solta\nTinta azul")
        abrirApp(nasNotas = false).use { cenario ->
            esperar("Ideia solta")
            aba("Notas")
            esperar("Reforma da sala")
            tela.onNode(hasText("Fora da caixa de entrada")).assertIsSelected()
            tela.onNodeWithText("Ideia solta").assertDoesNotExist()
            foto("150-notas")
            campo(0).performTextInput("tinta")
            esperar("Reforma da sala")
            tela.waitForIdle()
            tela.onNodeWithText("Ideia solta").assertDoesNotExist()
            campo(0).performTextReplacement("azul")
            esperar("Toque em Tudo")
            tela.onNodeWithText("Tudo").performClick()
            esperar("Ideia solta")
            // Uma pasta escrita na busca vale mais do que o filtro com que a aba começa.
            tela.onNodeWithText("Fora da caixa de entrada").performClick()
            campo(0).performTextReplacement("pasta:caixa-de-entrada")
            esperar("Ideia solta")
            for (nome in NomeDoApp.entries) {
                cenario.onActivity { Ajustes.mudarNome(it, nome) }
                tela.waitForIdle()
                assertTrue(nome.nome, tela.onAllNodes(hasText(nome.nome)).fetchSemanticsNodes().isNotEmpty())
                tela.onNode(naBarra("Notas")).assertIsSelected()
                if (nome == NomeDoApp.WIKIPOBRE) foto("151-nome-comprido")
            }
        }
    }

    private fun notaColorida(cor: String) {
        val pasta = File(pastaDasNotas, "itens/viagem").apply { mkdirs() }
        File(pasta, "nota.md").writeText("Quatro dias entre Ouro Preto e Tiradentes.\n\n## Antes de sair\n- [ ] Fechar o gás\n\n&nc;\n\n## Dia 1\nVer [[itm_nada1|hotel]] e [[itm_planos1|planos]].\n\n[gastos](gastos.csv)")
        File(pasta, "gastos.csv").writeText("Item;Preço\nHotel;200,00")
        File(pasta, "meta.json").writeText("""{"esquema":1,"id":"itm_viagem1","titulo":"Viagem","anexos":[{"id":"att_gastos1","arquivo":"gastos.csv"}]}""")
        File(pastaDasNotas, "notas").mkdir()
        File(pastaDasNotas, "notas/planos.md").writeText("---\nid: itm_planos1\ntitulo: Planos\n---\nVer [[itm_viagem1|Viagem]]")
        File(pastaDasNotas, "_sistema").mkdir()
        File(pastaDasNotas, "_sistema/cores.json").writeText("""["itm_viagem1 $cor"]""")
    }

    private fun telasDaNota(cor: CorDaNota, prefixo: String) {
        notaColorida(cor.escrita("x").removePrefix("x "))
        val fundo = cor.esquema.background.toArgb()
        abrirApp().use { cenario ->
            tocarNoTexto("Viagem")
            esperar("Editar", descricao = true)
            tela.waitForIdle()
            fun conferir(nome: String) {
                tela.waitForIdle()
                foto("$prefixo-$nome")
                assertEquals(nome, fundo, fundoDaTela())
            }
            fun noMenu(item: String) { tocar("Mais opções"); tocarNoTexto(item) }
            tocar("Mais opções")
            esperar("Separar uma seção")
            fotoDeCima("$prefixo-menu")
            tocarNoTexto("Ver ligações")
            conferir("ligacoes"); tocar("Fechar"); tela.waitForIdle()
            noMenu("Separar uma seção"); conferir("separar"); tocar("Cancelar"); tela.waitForIdle()
            tocar("Sumário"); conferir("sumario"); tocar("Fechar"); tela.waitForIdle()
            noMenu("Enviar para a lixeira"); esperar("Enviar para a lixeira?"); fotoDeCima("$prefixo-lixeira"); tocarNoTexto("Cancelar")
            noMenu("Organizar cartões"); esperar("Arraste pela alça"); tela.waitForIdle(); fotoDeCima("$prefixo-organizar"); fecharFolha()
            cenario.onActivity { modelo(it).abrirLink(LeitorLinks.encontrar("[[itm_nada1|hotel]]").single()) }
            esperar("Link quebrado"); conferir("link-quebrado"); tocar("Deixar assim"); tela.waitForIdle()
            cenario.onActivity { modelo(it).abrirRelativo("gastos.csv") }
            esperar("200,00"); conferir("arquivo"); tocar("Voltar"); tela.waitForIdle()
            tocar("Editar")
            esperar("Salvar")
            campo(1).performTextReplacement("Dia 1 e só")
            tocar("Colinha de Markdown"); esperar("Buscar na colinha"); conferir("colinha"); tocar("Fechar"); tela.waitForIdle()
            tocar("Voltar"); esperar("Descartar mudanças?"); fotoDeCima("$prefixo-descartar"); tocarNoTexto("Continuar editando")
            tocar("Cor da nota"); esperar("Sem cor"); fotoDeCima("$prefixo-seletor"); fecharFolha()
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            noMenu("Versões anteriores"); esperar("O app guarda como"); esperar("Ver"); conferir("versoes")
            tela.onNodeWithText("Ver").performClick(); esperar("O que mudou"); conferir("uma-versao")
            tela.onNodeWithText("O que mudou").performClick(); conferir("comparar")
        }
    }

    @Test fun `tudo que se abre da nota tem a cor dela, no claro`() = telasDaNota(CorDaNota(Tom.AZUL, Tema.CLARO), "160")
    @Test fun `tudo que se abre da nota tem a cor dela, no claro invertido`() = telasDaNota(CorDaNota(Tom.VERDE, Tema.CLARO, true), "161")
    @Test @Config(qualifiers = "+night") fun `tudo que se abre da nota tem a cor dela, no escuro`() = telasDaNota(CorDaNota(Tom.VERMELHO, Tema.ESCURO), "162")

    @Test fun `cor na edicao nao perde o texto, nem sem ID nem em nota nova`() {
        File(pastaDasNotas, "notas").mkdir()
        val arquivo = File(pastaDasNotas, "notas/sala.md").apply { writeText("# Reforma da sala\nPintar") }
        val azul = CorDaNota(Tom.AZUL, Tema.ESCURO).esquema.background.toArgb()
        val verde = CorDaNota(Tom.VERDE, Tema.ESCURO).esquema.background.toArgb()
        abrirApp().use { cenario ->
            tocarNoTexto("Reforma da sala")
            esperar("Editar", descricao = true)
            tocar("Editar")
            esperar("Salvar")
            campo(1).performTextReplacement("Pintar de novo")
            tela.waitForIdle()
            foto("170-edicao-com-paleta")
            tocar("Cor da nota")
            esperar("Sem cor")
            tocar("Azul, Escuro")
            esperarNoArquivo("_sistema/cores.json", "azul escuro")
            fecharFolha()
            tela.waitUntil(10_000) { fundoDaTela() == azul }
            foto("171-edicao-azul")
            assertTrue("id: itm_" in arquivo.readText() && "de novo" !in arquivo.readText())
            campo(1).assert(hasText("Pintar de novo"))
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            esperarNoArquivo("notas/sala.md", "Pintar de novo")
            assertEquals(1, Regex("(?m)^id: ").findAll(arquivo.readText()).count())
            tocar("Voltar")
            esperar("Buscar nas notas")
            novaNota()
            campo(1).performTextInput("Nota nova e verde")
            tela.waitForIdle()
            tocar("Cor da nota")
            esperar("Sem cor")
            tocar("Verde, Escuro")
            fecharFolha()
            tela.waitUntil(10_000) { fundoDaTela() == verde }
            // O Android pode encerrar o app antes de a nota ser salva.
            cenario.onActivity { modelo(it).guardarRascunho() }
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            esperarNoArquivo("_sistema/cores.json", "verde escuro")
            tela.waitUntil(10_000) { fundoDaTela() == verde }
        }
    }

    @Test @Config(qualifiers = "+night") fun `organizar cartoes, concluir e desfazer`() {
        File(pastaDasNotas, "notas").mkdir()
        val arquivo = File(pastaDasNotas, "notas/viagem.md")
        val texto = "---\nid: itm_viagem1\n---\n# Viagem\n\nCinco dias entre Ouro Preto e Tiradentes, indo de carro e parando no caminho para almoçar em cidades pequenas.\n\n&nc;\n\n## Antes de sair\n- [ ] Fechar o gás\n- [x] Levar o carregador\n\n&nc;\n\n## Dia 1\nChegada às 14h.\n\n&nc;\n\n## Dia 2\nMercado cedo.\n"
        arquivo.writeText(texto)
        File(pastaDasNotas, "notas/simples.md").writeText("# Simples\nSem cartões")
        File(pastaDasNotas, "_sistema").mkdir()
        File(pastaDasNotas, "_sistema/cores.json").writeText("""["itm_viagem1 vermelho escuro"]""")
        abrirApp().use {
            tocarNoTexto("Simples")
            esperar("Editar", descricao = true)
            tocar("Mais opções")
            esperar("Ver ligações")
            tela.onNodeWithText("Organizar cartões").assertDoesNotExist()
            tocarNoTexto("Fixar no topo")
            tocar("Voltar")
            tocarNoTexto("Viagem")
            esperar("Editar", descricao = true)
            fun abrir() { tocar("Mais opções"); tocarNoTexto("Organizar cartões"); esperar("Arraste pela alça"); tela.waitForIdle() }
            abrir()
            fotoDeCima("180-organizar")
            val alca = tela.onNodeWithContentDescription("Arrastar Dia 2", useUnmergedTree = true)
            // O último vai para o primeiro lugar, devagar como um dedo.
            alca.performTouchInput { down(center) }
            repeat(30) { alca.performTouchInput { moveBy(Offset(0f, -40f)) }; if (it == 12) fotoDeCima("181-arrastando") }
            alca.performTouchInput { up() }
            tela.waitForIdle()
            fotoDeCima("182-solto")
            val y = { nome: String -> tela.onNodeWithContentDescription("Arrastar $nome").fetchSemanticsNode().positionInRoot.y }
            assertTrue(y("Dia 2") < y("Antes de sair") && y("Antes de sair") < y("Dia 1"))
            // Sem Concluir, nada muda.
            fecharFolha()
            assertEquals(texto, arquivo.readText())
            abrir()
            tela.onNodeWithContentDescription("Arrastar Dia 2", useUnmergedTree = true).performTouchInput { down(center); repeat(30) { moveBy(Offset(0f, -40f)) }; up() }
            tela.waitForIdle()
            assertTrue(y("Antes de sair") < y("Dia 1"))
            tocarNoTexto("Concluir")
            esperar("Cartões em nova ordem.")
            val novo = arquivo.readText()
            assertTrue(novo, novo.indexOf("Dia 2") < novo.indexOf("Dia 1") && novo.indexOf("# Viagem") < novo.indexOf("Dia 2"))
            tela.waitForIdle()
            foto("183-desfazer")
            tocarNoTexto("Desfazer")
            tela.waitUntil(10_000) { runCatching { arquivo.readText() == texto }.getOrDefault(false) }
        }
    }

    @Test @Config(qualifiers = "+night") fun `fechar cartoes muda a marca no texto`() {
        File(pastaDasNotas, "notas").mkdir()
        val arquivo = File(pastaDasNotas, "notas/viagem.md")
        val meio = "Caminhar no centro e jantar perto da praça. ".repeat(6)
        arquivo.writeText("---\nid: itm_viagem1\n---\n# Viagem\n\nCinco dias entre Ouro Preto e Tiradentes, indo de carro e parando no caminho.\n&fca;\n\n&nc;\n\n## Dia 1\n&fcf;\n\nChegada às 14h.\n\n### Jantar\n$meio\n\n&nc;\n\n## Dia 2\nMercado cedo.\n\n- [ ] Pagar\n\n&fca;\n\n&nc;\n\n## Um título comprido o bastante para precisar de duas ou três linhas na tela do celular\n&fca;\n\nCorpo do comprido\n\n&nc;\n\n## Só o título\n&fca;\n\n&nc;\n\nCurta\n&fcf;\n\n&nc;\n\n## Fim\nSem seta\n")
        File(pastaDasNotas, "_sistema").mkdir()
        File(pastaDasNotas, "_sistema/cores.json").writeText("""["itm_viagem1 azul escuro"]""")
        abrirApp().use { cenario ->
            tocarNoTexto("Viagem")
            esperar("Editar", descricao = true)
            esperar("Dia 2")
            tela.waitForIdle()
            foto("190-cartoes-com-seta")
            tela.onNodeWithText("Chegada às 14h.").assertDoesNotExist()
            tela.onNodeWithText("&fc", substring = true).assertDoesNotExist()
            for (nome in listOf("Só o título", "Fim", "Curta")) {
                tela.onNodeWithContentDescription("Fechar o cartão $nome").assertDoesNotExist()
                tela.onNodeWithContentDescription("Abrir o cartão $nome").assertDoesNotExist()
            }
            filmar("191-abrindo") { tocar("Abrir o cartão Dia 1") }
            esperar("Chegada às 14h.")
            esperarNoArquivo("notas/viagem.md", "## Dia 1\n&fca;")
            foto("192-aberto")
            tocar("Fechar o cartão Dia 1")
            esperarNoArquivo("notas/viagem.md", "## Dia 1\n&fcf;")
            tela.waitForIdle()
            tocar("Fechar o cartão Dia 2")
            tela.waitUntil(10_000) { runCatching { "Pagar\n\n&fcf;" in arquivo.readText() }.getOrDefault(false) }
            tela.onNodeWithContentDescription("Fechar o cartão Cinco dias", substring = true).performClick()
            esperarNoArquivo("notas/viagem.md", "caminho.\n&fcf;")
            tela.waitForIdle()
            tela.onNodeWithContentDescription("Fechar o cartão Um título comprido", substring = true).performClick()
            esperarNoArquivo("notas/viagem.md", "celular\n&fcf;")
            tela.waitForIdle()
            foto("193-fechados")
            // Fechado, o título continua inteiro.
            val medidas = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            tela.onNodeWithText("Um título comprido", substring = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(medidas)
            assertTrue(medidas.single().run { lineCount > 1 && !hasVisualOverflow })
            tela.onNodeWithText("Corpo do comprido").assertDoesNotExist()
            // O sumário abre o cartão só na tela.
            val antes = arquivo.readText()
            tocar("Sumário")
            tela.onAllNodesWithText("Jantar").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            esperar("Caminhar no centro")
            tela.waitForIdle()
            foto("194-pelo-sumario")
            assertEquals(antes, arquivo.readText())
            tocar("Fechar o cartão Dia 1")
            tela.waitForIdle()
            tela.onNodeWithText("Caminhar no centro", substring = true).assertDoesNotExist()
            assertEquals(antes, arquivo.readText())
            // Na edição a marca aparece, e a prévia mexe no texto do editor.
            tocar("Editar")
            esperar("&fcf;")
            foto("195-edicao")
            tocar("Prévia")
            esperar("Voltar ao texto", descricao = true)
            tela.waitForIdle()
            tocar("Abrir o cartão Dia 1")
            esperar("Chegada às 14h.")
            foto("196-previa")
            tela.onNodeWithText("Salvar").performClick()
            esperar("Editar", descricao = true)
            esperarNoArquivo("notas/viagem.md", "## Dia 1\n&fca;")
            // Se o arquivo mudou por fora, o cartão volta a como estava.
            arquivo.appendText("\nescrito no PC")
            tocar("Fechar o cartão Dia 1")
            esperar("mudou fora do app")
            esperar("Fechar o cartão Dia 1", descricao = true)
            assertTrue("## Dia 1\n&fca;" in arquivo.readText())
        }
    }

    @Test fun `borda da invertida so onde o cartao se confunde com o fundo`() {
        for (app in Tema.entries) for (nota in Tema.entries) {
            assertEquals((app == Tema.CLARO) == (nota == Tema.CLARO), CorDaNota(Tom.AZUL, nota, invertida = true).pedeBorda(app))
            assertEquals(false, CorDaNota(Tom.AZUL, nota).pedeBorda(app))
        }
    }

    @Test @Config(qualifiers = "+night") fun `sem escolha, comeca no modo do aparelho e fica nele`() {
        // Uma escolha da 0.13.0 que não existe mais conta como nenhuma.
        val guardadas = contexto.getSharedPreferences("aparencia", Context.MODE_PRIVATE)
        guardadas.edit().putString("tema", "SISTEMA").commit()
        Aparencia.carregar(contexto)
        assertEquals(Tema.ESCURO to Destaque.AZUL, Aparencia.tema to Aparencia.destaque)
        assertEquals("ESCURO", guardadas.getString("tema", null))
    }

    @Test fun `saf nao deixa copias numeradas e percebe pasta renomeada por fora`() {
        val ops = ArquivosSaf(contexto.contentResolver, arvore("Notas"))
        val nota = Caminho.de("itens/a/nota.md")
        ops.criarPasta(nota.pai)
        ops.criar(nota) { it.write(1) }
        ops.criar(nota.irmao("b.md")) { it.write(2) }
        assertThrows(ArquivoJaExiste::class.java) { ops.criar(nota) { } }
        assertThrows(ArquivoJaExiste::class.java) { ops.renomear(nota, "b.md") }
        assertEquals(setOf("nota.md", "b.md"), File(pastaDasNotas, "itens/a").list()!!.toSet())

        File(pastaDasNotas, "itens/a").renameTo(File(pastaDasNotas, "itens/c"))
        assertNull(ops.info(nota))
        assertEquals(1L, ops.info(Caminho.de("itens/c/nota.md"))!!.tamanho)
    }

    @Test fun `backups nao podem ficar dentro da pasta das notas`() {
        val pastas = PastasEscolhidas(contexto)
        assertNull(pastas.escolher(Pasta.NOTAS, arvore("Notas")))
        assertEquals(RecusaPasta.UMA_DENTRO_DA_OUTRA, pastas.escolher(Pasta.BACKUPS, arvore("Notas/backups")))
        assertNull(pastas.escolher(Pasta.BACKUPS, arvore("Notas backups")))
    }

    /** JPEG deitado de 40x20 com a marca EXIF "girar 90 graus", como o de uma foto tirada em pé. */
    private fun fotoGirada(): ByteArray {
        val jpeg = java.io.ByteArrayOutputStream().also {
            Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        val tiff = byteArrayOf(0x4D, 0x4D, 0, 0x2A, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0)
        val exif = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        return jpeg.copyOf(2) + byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, (exif.size + 2).toByte()) + exif + jpeg.copyOfRange(2, jpeg.size)
    }

    @Test fun `foto em pe nao aparece deitada`() {
        val bitmap = LeitorDeImagem.bitmap(fotoGirada(), 2048)
        assertEquals(20 to 40, bitmap.width to bitmap.height)
    }

    @Test fun `arquivos abrem dentro do app e podem ir para outro`() {
        val item = File(pastaDasNotas, "itens/compras--2026-12-01").apply { mkdirs() }
        File(item, "nota.md").writeText("# Compras\n![recibo](recibo.jpg)\n\n[gastos](gastos.csv)")
        File(item, "meta.json").writeText("""{"esquema":1,"id":"itm_compras1","titulo":"Compras","anexos":[{"id":"att_gastos1","arquivo":"gastos.csv"}]}""")
        File(item, "recibo.jpg").writeBytes(fotoGirada())
        File(item, "gastos.csv").writeBytes("Item;Preço\nParafusadeira;200,00".toByteArray(charset("windows-1252")))
        File(item, "dados.json").writeText("{\"marca\": \"Bosch\"}")
        File(item, "modelo.stl").writeText("solid")
        abrirApp().use { cenario ->
            esperar("Compras")
            campo(0).performTextInput("parafusadeira")
            esperar("Dentro de um arquivo")
            foto("20-busca-em-arquivo")
            tela.onNodeWithText("Compras").performClick()
            esperar("recibo", descricao = true)
            foto("21-anexos")
            tocar("recibo")
            esperar("Imagem recibo.jpg", descricao = true)
            foto("22-imagem")
            tocar("Abrir com outro app")
            tela.waitUntil(10_000) { org.robolectric.Shadows.shadowOf(contexto as android.app.Application).peekNextStartedActivity() != null }
            val escolha = org.robolectric.Shadows.shadowOf(contexto as android.app.Application).nextStartedActivity
            assertEquals(Intent.ACTION_CHOOSER, escolha.action)
            assertEquals("image/jpeg", escolha.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!.type)
            tocar("Voltar")
            esperar("recibo", descricao = true)
            repeat(2) { tela.onRoot().performTouchInput { swipeUp() }; tela.waitForIdle() }
            esperar("Abrir modelo.stl com outro app", descricao = true)
            foto("26-lista-de-arquivos")

            cenario.onActivity { modelo(it).abrirRelativo("gastos.csv") }
            esperar("Preço")
            tela.onNodeWithText("200,00").assertExists()
            foto("23-tabela")
            tocar("Voltar")
            cenario.onActivity { modelo(it).abrirRelativo("dados.json") }
            esperar("\"Bosch\"")
            foto("24-json")
            tocar("Voltar")
            cenario.onActivity { modelo(it).abrirLink(LeitorLinks.encontrar("[[att_gastos1|gastos]]").single()) }
            esperar("Parafusadeira")
        }
    }

    @Test fun `video e pdf abrem a tela com o botao de outro app`() {
        val item = File(pastaDasNotas, "itens/filtro--2026-12-01").apply { mkdirs() }
        File(item, "nota.md").writeText("# Filtro\ntexto")
        File(item, "meta.json").writeText("""{"esquema":1,"id":"itm_filtro1","titulo":"Filtro","anexos":[{"id":"att_video1","arquivo":"troca.mp4"}]}""")
        File(item, "troca.mp4").writeText("nao e video")
        abrirApp().use { cenario ->
            esperar("Filtro")
            cenario.onActivity { modelo(it).abrirLink(LeitorLinks.encontrar("[[att_video1|troca#t=01m25s]]").single()) }
            esperar("O link começa em 1:25")
            tela.onNodeWithContentDescription("Copiar link deste momento").assertExists()
            tela.onNodeWithContentDescription("Abrir com outro app").assertExists()
            foto("25-video")
            // Os leitores usam telas antigas do Android, que dependem do tema: aqui só importa não falharem ao montar.
            cenario.onActivity { atividade ->
                androidx.pdf.view.PdfView(atividade)
                androidx.media3.ui.PlayerView(atividade).showController()
            }
        }
    }

    private fun tocarNoTexto(texto: String) {
        esperar(texto)
        tela.onNodeWithText(texto).performClick()
    }

    /** Toca fora do painel de baixo. */
    private fun fecharFolha() {
        tela.onNodeWithContentDescription("Close sheet").performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, 40f)) }
        tela.waitForIdle()
    }

    private fun esperar(texto: String, descricao: Boolean = false) = try {
        tela.waitUntil(10_000) {
            tela.onAllNodes(if (descricao) hasContentDescription(texto) else hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    } catch (erro: ComposeTimeoutException) {
        runCatching { foto("falha") }
        throw AssertionError("Não apareceu: $texto (veja build/telas/falha.png). Arquivos: " + pastaDasNotas.walk().filter { it.isFile }.joinToString { it.relativeTo(pastaDasNotas).path }, erro)
    }

    /** Durante a troca atômica o arquivo some por um instante. */
    private fun esperarNoArquivo(caminho: String, texto: String) =
        tela.waitUntil(10_000) { runCatching { texto in File(pastaDasNotas, caminho).readText() }.getOrDefault(false) }

    /** Só o menu ou o balão aberto, que fica em uma janela própria. */
    private fun fotoDeCima(nome: String) {
        val no = tela.onAllNodes(isRoot()).fetchSemanticsNodes().last()
        val janela = (no.root as androidx.compose.ui.platform.ViewRootForTest).view
        val imagem = Bitmap.createBitmap(janela.width, janela.height, Bitmap.Config.ARGB_8888)
        tela.runOnUiThread { janela.draw(android.graphics.Canvas(imagem)) }
        File("build/telas/$nome.png").apply { parentFile!!.mkdirs() }.outputStream().use { imagem.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun foto(nome: String) {
        tela.waitForIdle()
        val destino = File("build/telas/$nome.png").apply { parentFile!!.mkdirs() }
        destino.outputStream().use { tela.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object { const val TITULO_LONGO = "Roteiro da viagem em família para Ouro Preto e Tiradentes em julho"; const val AUTORIDADE = "com.android.externalstorage.documents" }
}

/** Desenha as páginas em imagens, em `build/telas/` quando há um nome. */
private class FolhasEmImagem(private val nome: String? = null) : com.notas.offline.editorreader.Folhas {
    val imagens = mutableListOf<Bitmap>()
    val paginas get() = imagens.size
    override fun abrir(numero: Int, largura: Int, altura: Int) = Bitmap.createBitmap(largura * 2, altura * 2, Bitmap.Config.ARGB_8888)
        .also { it.eraseColor(-1); imagens += it }.let { android.graphics.Canvas(it).apply { scale(2f, 2f) } }
    override fun fechar() = Unit
    override fun gravar(saida: java.io.OutputStream) {
        saida.write("$paginas".toByteArray())
        if (nome != null) imagens.forEachIndexed { i, imagem ->
            File("build/telas/$nome-${i + 1}.png").apply { parentFile!!.mkdirs() }.outputStream().use { imagem.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    override fun close() = Unit
}

/** A lupa da seleção não funciona no Robolectric, que derruba o teste ao fechá-la. */
@org.robolectric.annotation.Implements(android.widget.Magnifier::class)
class LupaFalsa {
    @org.robolectric.annotation.Implementation fun show(x: Float, y: Float) = Unit
    @org.robolectric.annotation.Implementation fun show(x: Float, y: Float, xDaLupa: Float, yDaLupa: Float) = Unit
    @org.robolectric.annotation.Implementation fun update() = Unit
    @org.robolectric.annotation.Implementation fun dismiss() = Unit
}

package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.molaFirme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.experimentoslcs.wikilocal.editorreader.CampoDeProcura
import com.experimentoslcs.wikilocal.editorreader.Carregando
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.experimentoslcs.wikilocal.editorreader.Botao
import androidx.compose.material3.Icon
import com.experimentoslcs.wikilocal.editorreader.BotaoIcone
import com.experimentoslcs.wikilocal.editorreader.BotaoAlternar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.Highlight
import androidx.pdf.PdfDocument
import androidx.pdf.PdfPasswordException
import androidx.pdf.PdfPoint
import androidx.pdf.PdfRect
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.compose.PdfViewer
import androidx.pdf.compose.PdfViewerState
import androidx.pdf.compose.rememberPdfViewerState
import com.experimentoslcs.wikilocal.ArquivoAberto
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.R as REditor
import com.experimentoslcs.wikilocal.indexgraph.Recorte
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private sealed interface EstadoDoPdf {
    data object Abrindo : EstadoDoPdf
    class Pronto(val documento: PdfDocument) : EstadoDoPdf
    class PedeSenha(val errou: Boolean) : EstadoDoPdf
    /** A biblioteca ainda é beta: se ela falhar, o leitor simples do Android mostra as páginas. */
    data object SemBiblioteca : EstadoDoPdf
}

private suspend fun carregar(carregador: SandboxedPdfLoader, uri: Uri, senha: String?): EstadoDoPdf = try {
    withTimeoutOrNull(20_000) { carregador.openDocument(uri, senha) }?.let(EstadoDoPdf::Pronto) ?: EstadoDoPdf.SemBiblioteca
} catch (_: PdfPasswordException) {
    EstadoDoPdf.PedeSenha(senha != null)
} catch (erro: CancellationException) {
    throw erro
} catch (_: Exception) {
    EstadoDoPdf.SemBiblioteca
}

@Composable
fun TelaPdf(aberto: ArquivoAberto, modelo: WikiViewModel) {
    val contexto = LocalContext.current
    val carregador = remember { SandboxedPdfLoader(contexto.applicationContext, Dispatchers.IO) }
    // Só na memória da tela: a senha não é guardada.
    var senha by remember { mutableStateOf<String?>(null) }
    val estado by produceState<EstadoDoPdf>(EstadoDoPdf.Abrindo, aberto.caminho, senha) {
        value = EstadoDoPdf.Abrindo
        val uri = modelo.enderecoDe(aberto.caminho)
        val lido = if (uri == null) EstadoDoPdf.SemBiblioteca else carregar(carregador, uri, senha)
        value = lido
        awaitDispose { (lido as? EstadoDoPdf.Pronto)?.let { modelo.depois { it.documento.close() } } }
    }
    val paginaPedida = (aberto.recorte as? Recorte.Pagina)?.numero ?: 1
    when (val atual = estado) {
        EstadoDoPdf.Abrindo -> MolduraDoArquivo(aberto, modelo) { Carregando() }
        is EstadoDoPdf.PedeSenha -> MolduraDoArquivo(aberto, modelo) { PedidoDeSenha(atual.errou) { senha = it } }
        EstadoDoPdf.SemBiblioteca -> PdfSimples(aberto, paginaPedida, modelo)
        is EstadoDoPdf.Pronto -> PdfCompleto(aberto, atual.documento, paginaPedida, modelo)
    }
}

@Composable
private fun PedidoDeSenha(errou: Boolean, aoEnviar: (String) -> Unit) = Column(Modifier.padding(24.dp)) {
    var digitada by remember { mutableStateOf("") }
    Text("Este PDF tem senha", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        digitada, { digitada = it }, Modifier.fillMaxWidth().padding(vertical = 12.dp), singleLine = true, isError = errou,
        label = { Text("Senha") }, supportingText = if (errou) { { Text("A senha não confere.") } } else null,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { if (digitada.isNotEmpty()) aoEnviar(digitada) },
    )
    Botao({ aoEnviar(digitada) }, enabled = digitada.isNotEmpty()) { Text("Abrir") }
}

@OptIn(ExperimentalPdfApi::class)
@Composable
private fun PdfCompleto(aberto: ArquivoAberto, documento: PdfDocument, paginaPedida: Int, modelo: WikiViewModel) {
    val visor = rememberPdfViewerState()
    val total = documento.pageCount
    var carregou by remember { mutableStateOf(false) }
    var buscando by rememberSaveable { mutableStateOf(false) }
    var jaFoi by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(carregou) {
        if (!carregou || jaFoi) return@LaunchedEffect
        jaFoi = true
        // Se a página do link não existir mais, abre o arquivo desde o começo e avisa (seção 3.2).
        if (paginaPedida in 2..total) visor.scrollToPage(paginaPedida - 1)
        else if (paginaPedida > total) modelo.avisar("Este PDF tem $total páginas; a página $paginaPedida do link não existe.")
    }
    val atual = (visor.firstVisiblePage + 1).coerceIn(1, total.coerceAtLeast(1))
    MolduraDoArquivo(
        aberto, modelo, "Página $atual de $total",
        acoes = {
            BotaoAlternar(buscando, { buscando = it }) { Icon(painterResource(REditor.drawable.ed_search), "Buscar no PDF") }
            BotaoIcone({ modelo.copiarLink(aberto.caminho, Recorte.Pagina(atual)) }) { Icon(painterResource(REditor.drawable.ed_link), "Copiar link da página") }
        },
    ) {
        Column {
            AnimatedVisibility(buscando, enter = expandVertically(molaFirme()) + fadeIn(molaFirme()), exit = shrinkVertically(molaFirme()) + fadeOut(molaFirme())) {
                BuscaNoPdf(documento, visor)
            }
            Box(Modifier.weight(1f)) { PdfViewer(documento, visor, Modifier.fillMaxSize(), onFirstContentLoad = { carregou = true }) }
        }
    }
}

@OptIn(ExperimentalPdfApi::class)
@Composable
private fun BuscaNoPdf(documento: PdfDocument, visor: PdfViewerState) {
    var termo by rememberSaveable { mutableStateOf("") }
    var escolhido by remember { mutableIntStateOf(0) }
    val foco = remember { FocusRequester() }
    val teclado = LocalFocusManager.current
    // Nulo enquanto procura.
    val achados by produceState<List<List<PdfRect>>?>(emptyList(), termo) {
        value = null
        escolhido = 0
        delay(300)
        value = if (termo.isBlank()) emptyList() else try {
            val paginas = documento.searchDocument(termo.trim(), 0 until documento.pageCount)
            (0 until paginas.size()).flatMap { i ->
                paginas.valueAt(i).map { achado -> achado.bounds.map { PdfRect(paginas.keyAt(i), it) } }.filter { it.isNotEmpty() }
            }
        } catch (erro: CancellationException) {
            throw erro
        } catch (_: Exception) {
            emptyList()
        }
    }
    LaunchedEffect(Unit) { foco.requestFocus() }
    LaunchedEffect(achados, escolhido) {
        val lista = achados ?: return@LaunchedEffect
        visor.setHighlights(lista.flatMapIndexed { i, partes -> partes.map { Highlight(it, if (i == escolhido) COR_ATUAL else COR_ACHADO) } })
        lista.getOrNull(escolhido)?.first()?.let { visor.scrollToPosition(PdfPoint(it.pageNum, (it.left + it.right) / 2, (it.top + it.bottom) / 2)) }
    }
    DisposableEffect(visor) { onDispose { visor.setHighlights(emptyList()) } }
    val quantos = achados?.size ?: 0
    fun andar(passo: Int) { if (quantos > 0) escolhido = (escolhido + passo).mod(quantos) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CampoDeProcura(
            termo, { termo = it }, "Buscar no PDF", Modifier.weight(1f).focusRequester(foco), acoes = KeyboardActions { teclado.clearFocus() },
            fim = { if (termo.isNotBlank() && achados != null) Text(if (quantos == 0) "nada" else "${escolhido + 1} de $quantos", Modifier.padding(end = 16.dp), style = MaterialTheme.typography.labelMedium) },
        )
        BotaoIcone({ andar(-1) }, enabled = quantos > 0) { Icon(painterResource(REditor.drawable.ed_keyboard_arrow_up), "Achado anterior") }
        BotaoIcone({ andar(1) }, enabled = quantos > 0) { Icon(painterResource(REditor.drawable.ed_keyboard_arrow_down), "Próximo achado") }
    }
}

private const val COR_ACHADO = 0x66FFEB3B
private const val COR_ATUAL = 0x99FF9800.toInt()

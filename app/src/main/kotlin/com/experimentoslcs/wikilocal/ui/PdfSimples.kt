package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.Carregando
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import com.experimentoslcs.wikilocal.editorreader.BotaoIcone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.ArquivoAberto
import com.experimentoslcs.wikilocal.editorreader.R as REditor
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.indexgraph.Recorte
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** O `PdfRenderer` só aceita uma página aberta por vez, então todo acesso passa pela trava. */
private class Paginas(descritor: ParcelFileDescriptor) {
    private val trava = Mutex()
    private var pdf: PdfRenderer? = PdfRenderer(descritor)
    val total = pdf!!.pageCount

    suspend fun proporcao(i: Int): Float = comPagina(i) { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 0.7f

    suspend fun desenhar(i: Int, largura: Int): ImageBitmap? = comPagina(i) { pagina ->
        val altura = (largura.toLong() * pagina.height / pagina.width.coerceAtLeast(1)).toInt().coerceIn(1, 6000)
        Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.WHITE)
            pagina.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }.asImageBitmap()
    }

    private suspend fun <T> comPagina(i: Int, acao: (PdfRenderer.Page) -> T): T? = withContext(Dispatchers.IO) {
        trava.withLock { pdf?.openPage(i)?.use(acao) }
    }

    suspend fun fechar() = trava.withLock {
        pdf?.close()
        pdf = null
    }
}

/** Só mostra as páginas, com o leitor do próprio Android. */
@Composable
fun PdfSimples(aberto: ArquivoAberto, paginaPedida: Int, modelo: WikiViewModel) {
    var falhou by remember(aberto) { mutableStateOf(false) }
    val paginas by produceState<Paginas?>(null, aberto) {
        val lidas = withContext(Dispatchers.IO) {
            try { modelo.descritorDe(aberto.caminho)?.let(::Paginas) } catch (_: java.io.IOException) { null } catch (_: SecurityException) { null }
        }
        falhou = lidas == null
        value = lidas
        awaitDispose { lidas?.let { modelo.depois { it.fechar() } } }
    }
    val lista = rememberLazyListState()
    LaunchedEffect(paginas) {
        val total = paginas?.total ?: return@LaunchedEffect
        if (paginaPedida in 1..total) lista.scrollToItem(paginaPedida - 1)
        else modelo.avisar("Este PDF tem $total páginas; a página $paginaPedida do link não existe.")
    }
    val atual by remember { derivedStateOf { lista.firstVisibleItemIndex + 1 } }
    var ampliado by rememberSaveable { mutableStateOf(false) }
    MolduraDoArquivo(
        aberto, modelo, paginas?.let { "Página $atual de ${it.total}" },
        acoes = {
            BotaoIcone({ modelo.copiarLink(aberto.caminho, Recorte.Pagina(atual)) }, enabled = paginas != null) {
                Icon(painterResource(REditor.drawable.ed_link), "Copiar link da página")
            }
        },
    ) {
        if (falhou) return@MolduraDoArquivo Aviso("Não foi possível mostrar este PDF aqui. Ele pode estar danificado. Use o botão no alto para abrir com outro app.")
        val p = paginas ?: return@MolduraDoArquivo Carregando()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val largura = if (ampliado) maxWidth * 2.2f else maxWidth
            Box(Modifier.horizontalScroll(rememberScrollState(), enabled = ampliado)) {
                LazyColumn(
                    Modifier.width(largura).pointerInput(Unit) { detectTapGestures(onDoubleTap = { ampliado = !ampliado }) },
                    lista, PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items((0 until p.total).toList(), key = { it }) { i -> PaginaDesenhada(p, i, with(LocalDensity.current) { largura.roundToPx() }) }
                }
            }
        }
    }
}

@Composable
private fun PaginaDesenhada(paginas: Paginas, indice: Int, largura: Int) {
    val proporcao by produceState(0.7f, indice) { value = paginas.proporcao(indice) }
    val imagem by produceState<ImageBitmap?>(null, indice, largura) { value = paginas.desenhar(indice, largura.coerceAtMost(3000)) }
    Box(Modifier.fillMaxWidth().aspectRatio(proporcao)) {
        imagem?.let { Image(it, "Página ${indice + 1}", Modifier.fillMaxSize()) }
    }
}

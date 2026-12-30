package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.experimentoslcs.wikilocal.indexgraph.QuebraDeCartao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.commonmark.node.Heading

/**
 * Os cartões da nota, para mudar a ordem deles no texto. O nome da nota escrito no começo fica no lugar, e o espaço em volta
 * de cada `&nc;` também. Uma marca que não começa cartão nenhum vai junto do cartão de antes dela.
 */
class OrdemDosCartoes(corpo: String, nomeDaNota: String?) {
    private val linhas = corpo.split('\n')
    private val documento = DocumentoMarkdown.ler(corpo, nomeDaNota)
    private val trechos: List<IntRange> = documento.cartoes.mapIndexed { i, cartao ->
        maxOf(cartao.quebra + 1, documento.linhasDoNome) until (documento.cartoes.getOrNull(i + 1)?.quebra ?: linhas.size)
    }

    val quantos get() = trechos.size

    /** Com um cartão só não há o que organizar. */
    val vale get() = quantos > 1

    internal val vistos: List<CartaoResumido> by lazy {
        documento.cartoes.map { cartao ->
            val blocos = documento.blocos.subList(cartao.inicio, cartao.fim)
            val titulo = (blocos.first() as? Heading)?.let { textoPuro(it, documento.links).trim() }?.ifEmpty { null }
            CartaoResumido(titulo, resumir(if (titulo == null) blocos else blocos.drop(1), documento.links))
        }
    }

    /** O texto da nota com o cartão `ordem[i]` no lugar de número `i`. */
    fun montar(ordem: List<Int>): String {
        val novas = linhas.take(trechos.first().first).toMutableList()
        trechos.forEachIndexed { lugar, trecho ->
            val daqui = linhas.slice(trecho)
            if (lugar > 0) novas += linhas[trecho.first - 1]
            novas += daqui.takeWhile { it.isBlank() }
            val texto = linhas.slice(trechos[ordem[lugar]]).dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.joinToString("\n")
            novas += if (lugar < trechos.lastIndex) QuebraDeCartao.fecharCodigo(texto) else texto
            novas += daqui.takeLastWhile { it.isBlank() }
        }
        return novas.joinToString("\n")
    }
}

internal class CartaoResumido(val titulo: String?, val linhas: List<LinhaDoResumo>)

/**
 * Painel "Organizar cartões". Só "Concluir" chama [concluir], com o texto na ordem nova. Os cartões têm as cores de [daNota],
 * e o painel, as do tema em volta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolhaDosCartoes(cartoes: OrdemDosCartoes, daNota: ColorScheme, fechar: () -> Unit, concluir: (String) -> Unit) {
    val folha = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val escopo = rememberCoroutineScope()
    var guardada by rememberSaveable(cartoes) { mutableStateOf(ArrayList((0 until cartoes.quantos).toList())) }
    val lista = rememberLazyListState()
    val arrasto = remember(cartoes) { Arrasto(lista, { guardada }) { guardada = ArrayList(it) } }
    ModalBottomSheet(fechar, sheetState = folha, containerColor = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.fillMaxHeight()) {
            Row(Modifier.padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Organizar cartões", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmallEmphasized)
                Botao({
                    val texto = cartoes.montar(guardada)
                    escopo.launch { folha.hide() }.invokeOnCompletion { fechar(); concluir(texto) }
                }) { Text("Concluir") }
            }
            Text("Arraste pela alça para mudar a ordem", Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium)
            RolarNasBordas(arrasto)
            LazyColumn(
                Modifier.weight(1f).padding(top = 8.dp), lista, contentPadding = PaddingValues(start = MARGEM_DO_CARTAO, end = MARGEM_DO_CARTAO, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(ENTRE_CARTOES),
            ) {
                items(guardada, key = { it }) { cartao -> Movel(cartao, cartoes.vistos[cartao], arrasto, daNota) }
            }
        }
    }
}

/** O cartão que o dedo leva. As posições são as de dentro da lista. */
@Stable
private class Arrasto(val lista: LazyListState, private val ordem: () -> List<Int>, private val mudar: (List<Int>) -> Unit) {
    var levado: Int? by mutableStateOf(null)
        private set
    var solto by mutableStateOf(false)
        private set
    private var topo by mutableFloatStateOf(0f)
    private var volta: Job? = null

    private fun lugarDe(cartao: Int) = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == cartao }

    /** Quanto o cartão está longe do lugar que a lista dá a ele. */
    fun desvioDe(cartao: Int): Float = if (cartao != levado) 0f else lugarDe(cartao)?.let { topo - it.offset } ?: 0f

    fun pegar(cartao: Int) {
        val lugar = lugarDe(cartao) ?: return
        val jaVinha = levado == cartao
        volta?.cancel()
        if (!jaVinha) topo = lugar.offset.toFloat()
        levado = cartao
        solto = false
    }

    fun levar(quanto: Float) {
        if (levado == null || solto) return
        topo += quanto
        trocar()
    }

    /** Troca com o vizinho quando a borda do cartão passa do meio dele. */
    fun trocar() {
        val cartao = levado ?: return
        if (solto) return
        val vistos = lista.layoutInfo.visibleItemsInfo
        val agora = ordem()
        // A lista ainda não se arrumou depois da última troca.
        if (vistos.any { agora.getOrNull(it.index) != it.key }) return
        val aqui = lugarDe(cartao) ?: return
        val destino = vistos.firstOrNull { it.index == aqui.index + 1 && topo + aqui.size > it.offset + it.size / 2f }
            ?: vistos.firstOrNull { it.index == aqui.index - 1 && topo < it.offset + it.size / 2f } ?: return
        mover(cartao, destino.index)
    }

    fun mover(cartao: Int, para: Int) {
        // A lista não pode seguir o cartão que estava no alto dela.
        lista.requestScrollToItem(lista.firstVisibleItemIndex, lista.firstVisibleItemScrollOffset)
        mudar(ordem().toMutableList().apply { remove(cartao); add(para, cartao) })
    }

    fun posicaoDe(cartao: Int) = ordem().indexOf(cartao)
    val ultima get() = ordem().lastIndex

    fun soltar(escopo: CoroutineScope) {
        val cartao = levado ?: return
        solto = true
        volta = escopo.launch {
            // Espera a lista acabar de se arrumar, para ir ao lugar certo.
            withFrameNanos { }
            lugarDe(cartao)?.let { lugar -> animate(topo, lugar.offset.toFloat(), animationSpec = molaFirme()) { valor, _ -> topo = valor } }
            levado = null
            solto = false
        }
    }

    /** Pixels por quadro para rolar a lista, com o cartão perto do alto ou do fim dela. */
    fun rolagem(borda: Float, maximo: Float): Float {
        val cartao = levado ?: return 0f
        if (solto) return 0f
        val aqui = lugarDe(cartao) ?: return 0f
        val info = lista.layoutInfo
        val sobe = info.viewportStartOffset + borda - topo
        val desce = topo + aqui.size - (info.viewportEndOffset - borda)
        return when {
            sobe > 0 && lista.canScrollBackward -> -maximo * (sobe / borda).coerceAtMost(1f)
            desce > 0 && lista.canScrollForward -> maximo * (desce / borda).coerceAtMost(1f)
            else -> 0f
        }
    }
}

@Composable
private fun RolarNasBordas(arrasto: Arrasto) {
    val (borda, maximo) = with(LocalDensity.current) { 32.dp.toPx() to 10.dp.toPx() }
    LaunchedEffect(arrasto) {
        launch { snapshotFlow { arrasto.lista.layoutInfo }.collect { arrasto.trocar() } }
        snapshotFlow { arrasto.rolagem(borda, maximo) != 0f }.collectLatest { rolando ->
            while (rolando) {
                withFrameNanos { }
                arrasto.lista.scrollBy(arrasto.rolagem(borda, maximo))
            }
        }
    }
}

@Composable
private fun LazyItemScope.Movel(cartao: Int, resumo: CartaoResumido, arrasto: Arrasto, daNota: ColorScheme) {
    val levado = arrasto.levado == cartao
    val erguido by animateFloatAsState(if (levado && !arrasto.solto) 1f else 0f, molaFirme(), label = "cartão erguido")
    val forma = MaterialTheme.shapes.extraLarge
    val lugar = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
    val escopo = rememberCoroutineScope()
    val nome = resumo.titulo ?: resumo.linhas.firstOrNull()?.texto.orEmpty().take(60)
    val posicao = arrasto.posicaoDe(cartao)
    Box(
        (if (levado) Modifier.zIndex(1f) else Modifier.animateItem()).fillMaxWidth().drawBehind {
            // O lugar em que o cartão vai cair.
            if (levado) drawRoundRect(lugar, cornerRadius = CornerRadius(forma.topStart.toPx(size, this)), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
        },
    ) {
        MaterialTheme(colorScheme = daNota) {
            val cores = MaterialTheme.colorScheme
            Surface(
                Modifier.fillMaxWidth().graphicsLayer {
                    translationY = arrasto.desvioDe(cartao)
                    scaleX = 1 + 0.015f * erguido
                    scaleY = scaleX
                    shadowElevation = 8.dp.toPx() * erguido
                    shape = forma
                    clip = true
                }.semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        if (posicao > 0) CustomAccessibilityAction("Mover para cima") { arrasto.mover(cartao, posicao - 1); true } else null,
                        if (posicao < arrasto.ultima) CustomAccessibilityAction("Mover para baixo") { arrasto.mover(cartao, posicao + 1); true } else null,
                    )
                },
                forma, lerp(cores.surfaceContainer, cores.surfaceContainerHighest, erguido), cores.onSurface,
            ) {
                Row(Modifier.padding(start = RECUO_DO_CARTAO, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 16.dp), Arrangement.spacedBy(4.dp)) {
                        resumo.titulo?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Bold) }
                        if (resumo.linhas.isNotEmpty()) Resumo(resumo.linhas, 2)
                    }
                    Box(
                        Modifier.size(48.dp).pointerInput(arrasto, cartao) {
                            detectDragGestures({ arrasto.pegar(cartao) }, { arrasto.soltar(escopo) }, { arrasto.soltar(escopo) }) { mudanca, quanto ->
                                mudanca.consume()
                                arrasto.levar(quanto.y)
                            }
                        },
                        Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ed_alca), "Arrastar $nome") }
                }
            }
        }
    }
}

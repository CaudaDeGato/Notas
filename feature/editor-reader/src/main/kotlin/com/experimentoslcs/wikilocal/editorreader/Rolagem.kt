package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

// A rolagem que acompanha a seleção, que o Compose não resolve sozinho.

/** Perto da borda, a ponta da seleção puxa o texto. */
private val PERTO_DA_BORDA = 32.dp

/** Quanto rolar para a faixa [alto]..[baixo] do texto ficar dentro do que se vê, com [folga] até a borda. */
internal fun faltaRolar(alto: Float, baixo: Float, rolado: Float, altura: Float, folgaEmCima: Float, folgaEmbaixo: Float): Float = when {
    altura <= 0f -> 0f
    baixo > rolado + altura - folgaEmbaixo && alto > rolado + folgaEmCima -> minOf(baixo - (rolado + altura - folgaEmbaixo), alto - (rolado + folgaEmCima))
    alto < rolado + folgaEmCima && baixo < rolado + altura - folgaEmbaixo -> maxOf(alto - (rolado + folgaEmCima), baixo - (rolado + altura - folgaEmbaixo))
    else -> 0f
}

/** A ponta que se moveu entre duas seleções do mesmo texto, ou nulo se não há o que acompanhar. */
internal fun pontaMovida(antes: TextRange, agora: TextRange, tamanho: Int): Int? = when {
    antes == agora || agora.min == 0 && agora.max == tamanho && agora.max > 0 && !agora.collapsed && antes.start != agora.start && antes.end != agora.end -> null // selecionar tudo
    antes.end == agora.end -> agora.start
    else -> agora.end
}

/**
 * A ponta da seleção que o dedo levou para fora do que se vê, por exemplo para cima de uma barra. O Compose some com a alça que
 * sai da área do texto, e o gesto acaba com ela. Por isso a seleção para na última linha à vista, e [SeguirSelecao] rola até [querida].
 */
internal class PontaDaSelecao(private val rolagem: ScrollState, private val recuo: Float, private val medido: () -> TextLayoutResult?) {
    /** Onde o dedo está no texto, se for fora do que se vê. */
    var querida: Int? = null
        private set
    var abaixo = false
        private set
    private var inicio = false

    /** O que mostrar no lugar de [novo]. */
    fun segurar(antes: TextFieldValue, novo: TextFieldValue): TextFieldValue {
        querida = null
        val a = antes.selection
        val n = novo.selection
        if (novo.text != antes.text || a.collapsed || n.collapsed || (a.start == n.start) == (a.end == n.end)) return novo
        inicio = a.start != n.start
        val ponta = if (inicio) n.start else n.end
        val linha = linha(ponta) ?: return novo
        abaixo = linha.endInclusive > rolagem.value + rolagem.viewportSize
        if (!abaixo && linha.start >= rolagem.value) return novo
        querida = ponta
        return mostrar(novo) ?: novo.also { querida = null }
    }

    /** A seleção até onde o texto já rolou. */
    fun mostrar(valor: TextFieldValue): TextFieldValue? {
        val alvo = querida ?: return null
        val texto = medido() ?: return null
        val alto = rolagem.value - recuo
        val baixo = alto + rolagem.viewportSize
        val aVista = if (abaixo) {
            var l = texto.getLineForVerticalPosition(baixo)
            while (l > 0 && texto.getLineBottom(l) > baixo) l--
            minOf(alvo, texto.getLineEnd(l, visibleEnd = true))
        } else {
            var l = texto.getLineForVerticalPosition(alto)
            while (l < texto.lineCount - 1 && texto.getLineTop(l) < alto) l++
            maxOf(alvo, texto.getLineStart(l))
        }
        val parada = if (inicio) valor.selection.end else valor.selection.start
        // Nunca passa para o outro lado da ponta que ficou parada.
        if (aVista == parada || (aVista < parada) != (alvo < parada)) return null
        return valor.copy(selection = if (inicio) TextRange(aVista, parada) else TextRange(parada, aVista))
    }

    /** O dedo já está à vista, ou não há mais o que rolar. */
    fun chegou(valor: TextFieldValue): TextFieldValue? {
        val alvo = querida ?: return null
        querida = null
        return valor.copy(selection = if (inicio) TextRange(alvo, valor.selection.end) else TextRange(valor.selection.start, alvo))
    }

    fun esquecer() { querida = null }

    private fun linha(ponta: Int): ClosedFloatingPointRange<Float>? =
        medido()?.let { it.getCursorRect(ponta.coerceIn(0, it.layoutInput.text.length)) }?.let { it.top + recuo..it.bottom + recuo }
}

/**
 * Rola o texto do editor com a seleção: ao arrastar uma ponta até perto da borda, ao ir de um achado a outro e quando o
 * teclado sobe por cima do cursor. [medido] é o texto como está na tela, que começa a [recuo] do alto do que rola.
 */
@Composable
internal fun SeguirSelecao(estado: EstadoEditor, rolagem: ScrollState, recuo: Float, arrastada: PontaDaSelecao, medido: () -> TextLayoutResult?) {
    val densidade = LocalDensity.current
    LaunchedEffect(estado, rolagem, recuo, densidade, arrastada) {
        val borda = with(densidade) { PERTO_DA_BORDA.toPx() }
        val maxima = with(densidade) { 1200.dp.toPx() }
        class Alvo(val ponta: Int, val emCima: Float, val embaixo: Float)
        var alvo: Alvo? = null
        val pedidos = Channel<Unit>(Channel.CONFLATED)

        fun falta(ponta: Int, emCima: Float, embaixo: Float): Float {
            val texto = medido() ?: return 0f
            val linha = texto.getCursorRect(ponta.coerceIn(0, texto.layoutInput.text.length))
            // Na primeira linha, o alto do cartão também aparece.
            val alto = if (linha.top <= 0f) 0f else linha.top + recuo
            return faltaRolar(alto, linha.bottom + recuo, rolagem.value.toFloat(), rolagem.viewportSize.toFloat(), emCima, embaixo)
        }

        coroutineScope {
            launch {
                var antes = estado.valor
                snapshotFlow { estado.valor }.collect { agora ->
                    val velho = antes
                    antes = agora
                    // Quem escreve é acompanhado pelo próprio campo.
                    if (agora.text != velho.text) { alvo = null; arrastada.esquecer(); return@collect }
                    arrastada.querida?.let {
                        alvo = Alvo(it, if (arrastada.abaixo) 0f else borda, if (arrastada.abaixo) borda else 0f)
                        pedidos.trySend(Unit)
                        return@collect
                    }
                    val ponta = pontaMovida(velho.selection, agora.selection, agora.text.length) ?: return@collect
                    val arrastando = !velho.selection.collapsed && (velho.selection.start == agora.selection.start) != (velho.selection.end == agora.selection.end)
                    val desceu = ponta > (if (velho.selection.end == agora.selection.end) velho.selection.start else velho.selection.end)
                    alvo = Alvo(ponta, if (arrastando && !desceu) borda else 0f, if (arrastando && desceu) borda else 0f)
                    pedidos.trySend(Unit)
                }
            }
            launch {
                // O teclado sobe aos poucos. O cursor que estava à vista continua nela.
                var antes = rolagem.viewportSize
                snapshotFlow { rolagem.viewportSize }.collect { altura ->
                    val velha = antes
                    antes = altura
                    if (altura !in 1 until velha) return@collect
                    val ponta = estado.valor.selection.end
                    val texto = medido() ?: return@collect
                    val linha = texto.getCursorRect(ponta.coerceIn(0, texto.layoutInput.text.length))
                    val estavaAVista = linha.bottom + recuo > rolagem.value && linha.top + recuo < rolagem.value + velha
                    if (estavaAVista) rolagem.dispatchRawDelta(falta(ponta, 0f, 0f))
                }
            }
            for (pedido in pedidos) {
                try {
                    rolagem.scroll(MutatePriority.Default) {
                        var ultimo = withFrameNanos { it }
                        while (true) {
                            val a = alvo ?: break
                            val falta = falta(a.ponta, a.emCima, a.embaixo)
                            if (abs(falta) < 1f) break
                            val agora = withFrameNanos { it }
                            val segundos = ((agora - ultimo) / 1e9f).coerceAtMost(0.05f)
                            ultimo = agora
                            // Arrastando, quanto mais perto da borda mais depressa; um pulo da busca chega logo.
                            val arrastando = a.emCima + a.embaixo > 0f
                            val passo = if (arrastando) (falta * 8 * segundos).coerceIn(-maxima * segundos, maxima * segundos) else falta * minOf(1f, 14 * segundos)
                            val inteiro = if (abs(passo) < 1f) (if (falta > 0) 1f else -1f) else passo
                            if (scrollBy(inteiro) == 0f) break
                            arrastada.mostrar(estado.valor)?.let(estado::mostrarSelecao)
                        }
                    }
                    arrastada.chegou(estado.valor)?.let(estado::mostrarSelecao)
                } catch (_: CancellationException) {
                    // A pessoa rolou com o dedo, e vale o que ela fez.
                    ensureActive()
                    arrastada.esquecer()
                }
                alvo = null
            }
        }
    }
}

/**
 * Na leitura, o Compose já rola a lista quando a seleção sai dela. Mas ela vai até a borda da tela, de onde o dedo não passa:
 * aqui a rolagem começa um pouco antes, a [emCima] e [embaixo] das bordas.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class BordasDaSelecao(var emCima: Float = 0f, var embaixo: Float = 0f) : BringIntoViewSpec {
    /** Falso do toque até o dedo andar: segurar uma palavra perto da borda não pode tirar o texto do lugar. */
    var ligadas = true

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (!ligadas || containerSize <= emCima + embaixo) super.calculateScrollDistance(offset, size, containerSize)
        else super.calculateScrollDistance(offset - emCima, size, containerSize - emCima - embaixo)
}

/** Só observa o dedo; não consome nada. */
internal fun Modifier.esperarODedoAndar(bordas: BordasDaSelecao) = pointerInput(bordas) {
    val andar = 24.dp.toPx()
    awaitEachGesture {
        val inicio = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        bordas.ligadas = false
        try {
            while (true) {
                val dedo = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == inicio.id } ?: break
                if (abs(dedo.position.y - inicio.position.y) > andar) bordas.ligadas = true
                if (!dedo.pressed) break
            }
        } finally {
            bordas.ligadas = true
        }
    }
}

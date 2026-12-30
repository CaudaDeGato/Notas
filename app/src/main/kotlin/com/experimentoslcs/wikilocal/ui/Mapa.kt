package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.Separador
import com.experimentoslcs.wikilocal.editorreader.mola
import com.experimentoslcs.wikilocal.editorreader.molaFirme
import com.experimentoslcs.wikilocal.editorreader.origem
import com.experimentoslcs.wikilocal.editorreader.rememberOrigem
import com.experimentoslcs.wikilocal.editorreader.tituloDaOrigem
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.lerp
import com.experimentoslcs.wikilocal.editorreader.BarraDoAlto
import com.experimentoslcs.wikilocal.editorreader.semBordas
import com.experimentoslcs.wikilocal.editorreader.Carregando
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.experimentoslcs.wikilocal.editorreader.Botao
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.EstadoWiki
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.editorreader.Escolha
import com.experimentoslcs.wikilocal.editorreader.Filtro
import com.experimentoslcs.wikilocal.indexgraph.Disposicao
import com.experimentoslcs.wikilocal.indexgraph.Documento
import com.experimentoslcs.wikilocal.indexgraph.Grafo
import com.experimentoslcs.wikilocal.indexgraph.Ligacoes
import com.experimentoslcs.wikilocal.indexgraph.Modelos
import com.experimentoslcs.wikilocal.indexgraph.No
import com.experimentoslcs.wikilocal.indexgraph.TipoDeArquivo
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private class Desenho(val grafo: Grafo, val posicoes: FloatArray, val graus: IntArray)

/** Vizinhança de uma nota, a 1 ou 2 ligações de distância. */
@Composable
fun MapaLocal(centro: String, estado: EstadoWiki, abrir: (Documento) -> Unit, abrirArquivo: (CaminhoWiki) -> Unit, fechar: () -> Unit) {
    var graus by rememberSaveable { mutableStateOf(1) }
    var arquivos by rememberSaveable { mutableStateOf(true) }
    val grafo = remember(estado.catalogo, centro, graus, arquivos) {
        val perto = Grafo.vizinhos(estado.catalogo, CaminhoWiki.de(centro), graus)
        Grafo.de(estado.catalogo, comQuebrados = true, comArquivos = arquivos) { it.caminho in perto }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.semBordas()) {
            BarraDoAlto("Ligações", "Fechar", fechar)
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Escolha(listOf(1 to "Diretas", 2 to "Até 2 passos"), graus) { graus = it }
                Filtro("Arquivos", arquivos) { arquivos = !arquivos }
            }
            Mapa(grafo, estado, Ligacoes(estado.catalogo), centro, abrir, abrirArquivo, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun Mapa(
    grafo: Grafo, estado: EstadoWiki, ligacoes: Ligacoes, centro: String, abrir: (Documento) -> Unit,
    abrirArquivo: (CaminhoWiki) -> Unit, modifier: Modifier,
) {
    val desenho by produceState<Desenho?>(null, grafo) {
        value = withContext(Dispatchers.Default) {
            val graus = IntArray(grafo.nos.size)
            grafo.arestas.forEach { (a, b) -> graus[a]++; graus[b]++ }
            Desenho(grafo, Disposicao.calcular(grafo) { isActive }, graus)
        }
    }
    var escolhido by remember(grafo) { mutableStateOf<No?>(null) }
    // Aproximação e deslocamento sobre o enquadramento que mostra o mapa inteiro.
    var zoom by remember(grafo) { mutableFloatStateOf(1f) }
    var desvio by remember(grafo) { mutableStateOf(Offset.Zero) }
    // As notas saem do centro até o lugar delas.
    val abertura = remember(grafo) { Animatable(0f) }
    LaunchedEffect(desenho) { if (desenho?.grafo === grafo) abertura.animateTo(1f, spring(0.75f, 180f)) }
    val cores = MaterialTheme.colorScheme
    val medidor = rememberTextMeasurer(cacheSize = 256)
    val letra = MaterialTheme.typography.labelMedium.copy(color = cores.onSurface)
    val emConflito = remember(estado.pendencias) { estado.pendencias.conflitos.flatMap { listOf(it.documento, it.b) }.toSet() }

    Box(modifier.clipToBounds()) {
        val atual = desenho
        when {
            grafo.nos.isEmpty() -> Box(Modifier.padding(24.dp)) { Texto("Nada para mostrar com estes filtros.") }
            atual == null || atual.grafo !== grafo -> Carregando("Desenhando o mapa")
            else -> Canvas(
                Modifier.fillMaxSize()
                    .semantics {
                        contentDescription = "Mapa com ${grafo.nos.size} notas e ${grafo.arestas.size} ligações"
                        // O desenho não tem elementos próprios para o leitor de tela; as notas viram ações.
                        customActions = grafo.nos.mapNotNull { no -> no.documento?.let { d -> CustomAccessibilityAction(d.titulo) { abrir(d); true } } }.take(50)
                    }
                    .pointerInput(atual) {
                        detectTransformGestures { ponto, arrasto, aproximacao, _ ->
                            val novo = (zoom * aproximacao).coerceIn(0.5f, 12f)
                            val meio = Offset(size.width / 2f, size.height / 2f)
                            // O ponto entre os dedos fica parado enquanto o mapa cresce.
                            desvio = (desvio - (ponto - meio)) * (novo / zoom) + (ponto - meio) + arrasto
                            zoom = novo
                        }
                    }
                    .pointerInput(atual) {
                        detectTapGestures { toque ->
                            val vista = Vista(atual, Size(size.width.toFloat(), size.height.toFloat()), zoom, desvio, 40.dp.toPx())
                            val perto = grafo.nos.indices.minBy { (vista.ponto(it) - toque).getDistanceSquared() }
                            escolhido = grafo.nos[perto].takeIf { (vista.ponto(perto) - toque).getDistance() < 32.dp.toPx() }
                        }
                    },
            ) {
                val meio = grafo.nos.indexOfFirst { it.chave == centro }
                val vista = Vista(atual, size, zoom, desvio, 40.dp.toPx(), meio, abertura.value)
                val visivel = abertura.value.coerceIn(0f, 1f)
                grafo.arestas.forEach { (a, b) ->
                    val destaque = escolhido != null && (grafo.nos[a] == escolhido || grafo.nos[b] == escolhido)
                    drawLine(if (destaque) cores.primary else cores.outlineVariant, vista.ponto(a), vista.ponto(b), (if (destaque) 2.dp else 1.dp).toPx(), alpha = visivel)
                }
                grafo.nos.forEachIndexed { i, no ->
                    val p = vista.ponto(i)
                    val raio = (5 + 2 * sqrt(atual.graus[i].toFloat())).coerceAtMost(16f).dp.toPx()
                    val doc = no.documento
                    val cor = when {
                        no.quebrado -> Color.Transparent
                        doc?.caminho in emConflito -> cores.error
                        no.arquivo != null -> cores.outlineVariant
                        doc?.tipo == Modelos.RECEITA.tipo -> cores.tertiary
                        doc?.tipo == Modelos.MANUAL.tipo -> cores.secondary
                        else -> cores.primary
                    }
                    drawCircle(cor, raio, p)
                    val contorno = when {
                        no.quebrado || doc != null && ligacoes.temQuebrado(doc) -> cores.error
                        no == escolhido || no.chave == centro -> cores.onSurface
                        doc != null && ligacoes.ehIlha(doc) -> cores.outline
                        else -> null
                    }
                    if (contorno != null) drawCircle(contorno, raio + 3.dp.toPx(), p, style = Stroke(2.dp.toPx()))
                }
                rotulos(atual, vista, medidor, letra, escolhido, 110.dp.toPx(), visivel)
            }
        }
        val ultimo = remember(grafo) { arrayOfNulls<No>(1) }
        escolhido?.let { ultimo[0] = it }
        AnimatedVisibility(
            escolhido != null, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(mola()) { it } + fadeIn(molaFirme()), exit = slideOutVertically(molaFirme()) { it } + fadeOut(molaFirme()),
        ) {
            val no = ultimo[0] ?: return@AnimatedVisibility
            val origem = rememberOrigem(no.documento?.nota?.texto)
            val forma = MaterialTheme.shapes.extraLarge
            Card(
                Modifier.padding(16.dp).fillMaxWidth().origem(origem, forma, MaterialTheme.colorScheme.surfaceContainerHigh), shape = forma,
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(no.titulo, Modifier.tituloDaOrigem(origem, MaterialTheme.typography.titleMedium), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Separador(Modifier.padding(vertical = 8.dp))
                        Texto(no.documento?.let(::resumo) ?: when {
                            no.arquivo != null -> "Arquivo em ${no.arquivo?.pai}"
                            else -> "Link quebrado: o destino não existe mais"
                        })
                    }
                    no.documento?.let { doc -> Botao({ origem?.tocar(); abrir(doc) }) { Text("Abrir") } }
                    no.arquivo?.takeIf { TipoDeArquivo.de(it.nome) != TipoDeArquivo.OUTRO }?.let { Botao({ abrirArquivo(it) }) { Text("Abrir") } }
                }
            }
        }
    }
}

/** Converte as posições do cálculo em pontos da tela. */
private class Vista(
    private val desenho: Desenho, tela: Size, zoom: Float, private val desvio: Offset, borda: Float,
    /** Nota de onde as outras saem, e quanto do caminho elas já fizeram. */
    private val saida: Int = -1, private val abertura: Float = 1f,
) {
    private val p = desenho.posicoes
    private val meio = Offset(tela.width / 2, tela.height / 2)
    private val centro: Offset
    private val escala: Float

    init {
        val xs = p.indices.filter { it % 2 == 0 }.map { p[it] }
        val ys = p.indices.filter { it % 2 == 1 }.map { p[it] }
        centro = Offset((xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2)
        val cabe = minOf((tela.width - 2 * borda) / (xs.max() - xs.min()).coerceAtLeast(1f), (tela.height - 2 * borda) / (ys.max() - ys.min()).coerceAtLeast(1f))
        // Com poucas notas, preencher a tela deixaria tudo longe demais.
        escala = cabe.coerceIn(1f, 4 * borda) * zoom
    }

    private fun parado(i: Int) = meio + desvio + (Offset(p[2 * i], p[2 * i + 1]) - centro) * escala

    fun ponto(i: Int): Offset {
        if (abertura == 1f) return parado(i)
        return lerp(if (saida < 0) meio + desvio else parado(saida), parado(i), abertura)
    }
}

/** Escreve os nomes que couberem sem se sobrepor, começando pelas notas com mais ligações. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.rotulos(
    desenho: Desenho, vista: Vista, medidor: TextMeasurer, letra: TextStyle, escolhido: No?, largura: Float, visivel: Float,
) {
    val ocupados = mutableListOf<androidx.compose.ui.geometry.Rect>()
    desenho.grafo.nos.indices.sortedByDescending { if (desenho.grafo.nos[it] == escolhido) Int.MAX_VALUE else desenho.graus[it] }.forEach { i ->
        if (ocupados.size >= 60) return
        val p = vista.ponto(i)
        if (p.x < 0 || p.y < 0 || p.x > size.width || p.y > size.height) return@forEach
        val texto = medidor.measure(desenho.grafo.nos[i].titulo, letra, TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = largura.toInt()))
        val canto = Offset(p.x - texto.size.width / 2f, p.y + 18.dp.toPx())
        val area = androidx.compose.ui.geometry.Rect(canto, Size(texto.size.width.toFloat(), texto.size.height.toFloat()))
        if (ocupados.none { it.overlaps(area) }) {
            ocupados += area
            drawText(texto, topLeft = canto, alpha = visivel)
        }
    }
}

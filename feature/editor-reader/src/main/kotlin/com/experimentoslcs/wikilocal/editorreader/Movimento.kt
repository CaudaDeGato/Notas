package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// O movimento do app inteiro: telas que abrem por cima, o cartão que vira a nota e o gesto de voltar.

/** A mola do conceito aprovado em 26/12/2026: passa um pouco do ponto e para em menos de meio segundo. */
fun <T> mola(limiar: T? = null): SpringSpec<T> = spring(0.8f, 380f, limiar)

/** A mesma velocidade, sem passar do ponto. Para transparência, cor e o que encosta na borda da tela. */
fun <T> molaFirme(limiar: T? = null): SpringSpec<T> = spring(1f, 500f, limiar)

/** Quanto da saída o dedo percorre no gesto de voltar. O resto acontece ao soltar. */
private const val ALCANCE_DO_GESTO = 0.3f

/** De 0 a 1, enquanto [parte] vai de [de] a [ate]. */
private fun trecho(parte: Float, de: Float, ate: Float) = ((parte - de) / (ate - de)).coerceIn(0f, 1f)

// --- De onde uma tela sai ---

/** Um cartão ou uma foto que, ao ser tocado, se expande até virar a tela aberta. */
@Stable
class Origem internal constructor(internal val chave: Any, internal val marca: String, internal val camada: GraphicsLayer, internal val dona: Voo?, private val origens: Origens) {
    internal var lugar: LayoutCoordinates? = null
    internal var titulo: LayoutCoordinates? = null
    internal var letra = TextUnit.Unspecified
    internal var forma: Shape = RectangleShape
    internal var cor = Color.Transparent
    internal var foto: LayoutCoordinates? = null
    internal var formaDaFoto: Shape = RectangleShape
    internal var nomeDaFoto: String? = null
    var imagem: ImageBitmap? = null
        internal set
    /** Com a foto em cima, o título passaria por ela no caminho. */
    internal var fotoEmCima = false
    private var ultimoLugar: Rect? = null

    /** O original some enquanto está sendo desenhado na tela que abre ou fecha. */
    internal var voando by mutableStateOf(false)

    internal val presa get() = lugar?.isAttached == true
    internal val aVista get() = presa && lugar!!.boundsInWindow().run { width > 0 && height > 0 }

    fun tocar() {
        origens.ultima = this
        origens.marcas[chave] = marca
    }

    /** Se o cartão deixou de existir no meio do caminho, vale o último lugar dele. */
    fun retanguloEm(aqui: LayoutCoordinates): Rect? {
        if (presa && aqui.isAttached) ultimoLugar = aqui.localBoundingBoxOf(lugar!!, clipBounds = false)
        return ultimoLugar
    }

    internal fun cantos(d: DrawScope) = cantosDe(forma, ultimoLugar?.size ?: Size.Zero, d)

    internal fun soltar() {
        voando = false
        if (!camada.isReleased) camada.alpha = 1f
    }
}

internal class Origens {
    val todas = mutableListOf<Origem>()
    var ultima: Origem? = null

    fun tocada(chave: Any?): Origem? = ultima?.takeIf { it.chave == chave && it.presa }.also { ultima = null }

    /** A última tocada de cada chave: a mesma foto pode estar no texto e na lista de arquivos. */
    val marcas = mutableMapOf<Any, String>()

    /** Nunca uma que esteja dentro da própria tela que sai. */
    fun achar(chave: Any?, saindo: Voo): Origem? =
        todas.filter { it.chave == chave && it.dona !== saindo && it.aVista }.let { l -> l.firstOrNull { it.marca == marcas[chave] } ?: l.lastOrNull() }
}

private val LocalOrigens = staticCompositionLocalOf<Origens?> { null }

/** [chave] é a mesma de [Tela.origem], e [marca] separa duas com a mesma chave na mesma tela. Nulo onde não há de onde nem para onde ir. */
@Composable
fun rememberOrigem(chave: Any?, marca: String = ""): Origem? {
    val origens = LocalOrigens.current
    if (origens == null || chave == null) return null
    val camada = rememberGraphicsLayer()
    val dona = LocalVoo.current
    val origem = remember(chave, marca, origens, dona, camada) { Origem(chave, marca, camada, dona, origens) }
    DisposableEffect(origem) {
        origens.todas += origem
        onDispose { origens.todas -= origem }
    }
    return origem
}

/** Marca o cartão inteiro. O desenho dele fica guardado para acompanhar a expansão. */
fun Modifier.origem(origem: Origem?, forma: Shape, cor: Color): Modifier {
    if (origem == null) return this
    origem.forma = forma
    origem.cor = cor
    return onPlaced { origem.lugar = it }.drawWithContent {
        origem.camada.record { this@drawWithContent.drawContent() }
        if (!origem.voando) drawLayer(origem.camada)
    }
}

fun Modifier.tituloDaOrigem(origem: Origem?, letra: TextStyle): Modifier {
    if (origem == null) return this
    origem.letra = letra.fontSize
    return onPlaced { origem.titulo = it }
}

/** A foto do cartão, que vai até o lugar dela no texto da nota. */
fun Modifier.fotoDaOrigem(origem: Origem?, nome: String, imagem: ImageBitmap?, forma: Shape, emCima: Boolean): Modifier {
    if (origem == null) return this
    origem.nomeDaFoto = nome
    origem.imagem = imagem
    origem.formaDaFoto = forma
    origem.fotoEmCima = emCima
    return onPlaced { origem.foto = it }
}

/** Uma foto que se abre em tela cheia. */
fun Modifier.origemDeFoto(origem: Origem?, imagem: ImageBitmap?, forma: Shape): Modifier {
    if (origem == null) return this
    origem.imagem = imagem
    return origem(origem, forma, Color.Transparent)
}

// --- A tela que abre e fecha ---

/** Abertura e fechamento de uma tela. [parte] vai de 0, fechada, a 1, aberta, e a mola passa um pouco dos dois. */
@Stable
class Voo internal constructor(pronta: Boolean, origem: Origem? = null) {
    internal val presenca = Animatable(if (pronta) 1f else 0f, 0.0005f)

    /** Aberta por inteiro e parada: o que está embaixo não precisa existir. */
    internal var assentada by mutableStateOf(pronta)

    /** De onde a tela sai ou para onde volta. Nulo com a tela parada, e também quando ela só desliza. */
    var origem: Origem? by mutableStateOf(origem)
        private set

    val parte: Float get() = presenca.value

    internal class FotoDaNota(val lugar: LayoutCoordinates, val imagem: ImageBitmap)
    internal val fotos = mutableMapOf<String, FotoDaNota>()

    init { origem?.voando = true }

    internal suspend fun entrar() {
        assentada = false
        presenca.animateTo(1f, mola(0.0005f))
        pousar()
        assentada = true
    }

    /** O que está embaixo volta a existir e, só depois de medido, dá para saber onde está o cartão. */
    internal suspend fun soltar(achar: () -> Origem?) {
        if (!assentada) return
        assentada = false
        repeat(2) { withFrameNanos { } }
        origem = achar()?.also { it.voando = true }
    }

    internal suspend fun sair() { presenca.animateTo(0f, mola(0.0005f)) }

    internal fun pousar() {
        origem?.soltar()
        origem = null
    }

    internal fun imagemDe(nome: String): ImageBitmap? = Snapshot.withoutReadObservation { origem?.takeIf { it.nomeDaFoto == nome }?.imagem }
}

val LocalVoo = compositionLocalOf<Voo?> { null }

/** Falso para o que está saindo ou embaixo de outra tela: não responde ao voltar. */
val LocalNaFrente = compositionLocalOf { true }

/** Quanto a tela de baixo está coberta por um cartão que se expande. */
val LocalCobertura = staticCompositionLocalOf<() -> Float> { { 0f } }

/** Voltar que não fecha a tela, como sair da seleção. O que fecha é da [Pilha] ou da [Camada], que seguem o dedo. */
@Composable
fun Voltar(ativo: Boolean = true, aoVoltar: () -> Unit) = BackHandler(ativo && LocalNaFrente.current, aoVoltar)

@Composable
private fun GestoDeVoltar(voo: Voo, ativo: Boolean, achar: () -> Origem?, saindo: () -> Boolean, fechar: () -> Unit) {
    val escopo = rememberCoroutineScope()
    PredictiveBackHandler(ativo) { gesto ->
        try {
            gesto.collect {
                voo.soltar(achar)
                voo.presenca.snapTo(1f - ALCANCE_DO_GESTO * it.progress)
            }
            fechar()
            // Se algo impediu de fechar, a tela não pode ficar pela metade.
            escopo.launch {
                repeat(3) { withFrameNanos { } }
                if (!saindo() && !voo.assentada) voo.entrar()
            }
        } catch (erro: CancellationException) {
            escopo.launch { voo.entrar() }
            throw erro
        }
    }
}

/** Sem cartão de origem, a tela desliza da direita e escurece um pouco o que cobre. */
@Composable
private fun Moldura(voo: Voo, conteudo: @Composable () -> Unit) = Box(
    Modifier.fillMaxSize().drawBehind { if (voo.origem == null && !voo.assentada) drawRect(Color.Black, alpha = 0.32f * voo.parte.coerceIn(0f, 1f)) },
) {
    Box(Modifier.fillMaxSize().graphicsLayer {
        if (voo.origem == null && !voo.assentada) {
            translationX = size.width * (1 - voo.parte).coerceIn(0f, 1f)
            shape = CANTO_DA_TELA
            clip = true
        }
    }) { conteudo() }
}

private val CANTO_DA_TELA = RoundedCornerShape(28.dp)

/**
 * Uma tela que pode ficar por cima de outras. [nivel] maior fica mais na frente. [origem] é a chave do cartão que se expande
 * até ela; [fechar] é o que o voltar faz.
 */
class Tela(val chave: String, val nivel: Int, val fechar: () -> Unit, val origem: Any? = null, val conteudo: @Composable () -> Unit)

/** [tela] guarda a última versão, e é ela que aparece enquanto a tela sai. */
private class Plano(var tela: Tela, val voo: Voo) {
    var saindo by mutableStateOf(false)
}

/**
 * Mostra [fundo] e, por cima, cada uma das [telas]. Quando uma entra na lista, abre; quando sai, fecha pelo mesmo caminho. Só
 * existe na composição o que está à vista, e a rolagem do que ficou embaixo é guardada.
 */
@Composable
fun Pilha(telas: List<Tela>, fundo: @Composable () -> Unit) {
    val guardadas = rememberSaveableStateHolder()
    val origens = remember { Origens() }
    val planos = remember { mutableStateListOf<Plano>().apply { telas.forEach { add(Plano(it, Voo(pronta = true))) } } }

    planos.forEach { plano ->
        val atual = telas.firstOrNull { it.chave == plano.tela.chave }
        if (atual != null) plano.tela = atual
        plano.saindo = atual == null
    }
    telas.filter { t -> planos.none { it.tela.chave == t.chave } }.forEach { t ->
        planos.add(planos.indexOfLast { it.tela.nivel <= t.nivel } + 1, Plano(t, Voo(pronta = false, origens.tocada(t.origem))))
    }

    val cobertura = remember { { planos.maxOfOrNull { if (it.voo.origem == null) 0f else it.voo.parte } ?: 0f } }
    CompositionLocalProvider(LocalOrigens provides origens) {
        Box(Modifier.fillMaxSize()) {
            val base = planos.indexOfLast { it.voo.assentada }
            if (base < 0) guardadas.SaveableStateProvider("fundo") {
                CompositionLocalProvider(LocalNaFrente provides planos.all { it.saindo }, LocalCobertura provides cobertura) { fundo() }
            }
            planos.toList().forEachIndexed { i, plano ->
                val tela = plano.tela
                val voo = plano.voo
                key(tela.chave) {
                    val acima = planos.drop(i + 1)
                    val coberta = acima.any { !it.saindo }
                    val saiJunto = !coberta && acima.isNotEmpty()
                    val achar = { origens.achar(plano.tela.origem, voo) }
                    LaunchedEffect(plano.saindo, coberta, saiJunto) {
                        if (!plano.saindo) {
                            if (!voo.assentada) voo.entrar()
                            return@LaunchedEffect
                        }
                        when {
                            // Fica parada até a que entra por cima cobrir tudo.
                            coberta -> snapshotFlow { planos.dropWhile { it !== plano }.drop(1).any { !it.saindo && it.voo.assentada } }.first { it }
                            saiJunto -> Unit
                            else -> {
                                voo.soltar(achar)
                                voo.sair()
                            }
                        }
                        voo.pousar()
                        planos.remove(plano)
                        guardadas.removeState(tela.chave)
                    }
                    val naFrente = !plano.saindo && !coberta
                    GestoDeVoltar(voo, naFrente, achar, { plano.saindo }, tela.fechar)
                    if (i >= base) Moldura(voo) {
                        guardadas.SaveableStateProvider(tela.chave) {
                            CompositionLocalProvider(LocalVoo provides voo, LocalNaFrente provides naFrente) { tela.conteudo() }
                        }
                    }
                }
            }
        }
    }
}

/** Um painel que desliza por cima da tela em que está. Aberto enquanto [valor] não é nulo. */
@Composable
fun <T : Any> Camada(valor: T?, fechar: () -> Unit, conteudo: @Composable (T) -> Unit) {
    val voo = remember { Voo(pronta = valor != null) }
    // O último conteúdo é o que aparece enquanto o painel sai.
    val guardado = remember { arrayOfNulls<Any>(1) }
    var existe by remember { mutableStateOf(valor != null) }
    if (valor != null) {
        val atual: @Composable () -> Unit = { conteudo(valor) }
        guardado[0] = atual
    }
    LaunchedEffect(valor != null) {
        if (valor != null) {
            existe = true
            if (!voo.assentada) voo.entrar()
        } else if (existe) {
            voo.soltar { null }
            voo.sair()
            existe = false
        }
    }
    if (valor == null && !existe) return
    val naFrente = valor != null && LocalNaFrente.current
    val aberto by rememberUpdatedState(valor != null)
    GestoDeVoltar(voo, naFrente, { null }, { !aberto }, fechar)
    @Suppress("UNCHECKED_CAST")
    Moldura(voo) { CompositionLocalProvider(LocalVoo provides null, LocalNaFrente provides naFrente) { (guardado[0] as @Composable () -> Unit)() } }
}

@Composable
fun Camada(aberta: Boolean, fechar: () -> Unit, conteudo: @Composable () -> Unit) = Camada(Unit.takeIf { aberta }, fechar) { conteudo() }

// --- O que se move dentro da tela que abre a partir de um cartão ---

/** O fundo da tela aparece aos poucos sobre a lista. */
@Composable
fun Modifier.fundoDoVoo(cor: Color): Modifier {
    val voo = LocalVoo.current
    return drawBehind { drawRect(cor, alpha = if (voo?.origem == null) 1f else trecho(voo.parte, 0f, 0.6f)) }
}

/** O que não estava no cartão surge no fim do caminho. */
@Composable
fun Modifier.surgeNoVoo(): Modifier {
    val voo = LocalVoo.current ?: return this
    return graphicsLayer { if (voo.origem != null) alpha = trecho(voo.parte, 0.45f, 1f) }
}

/** O título sai do lugar e do tamanho que tinha no cartão. */
@Composable
fun Modifier.tituloEmVoo(letra: TextStyle): Modifier {
    val voo = LocalVoo.current ?: return this
    val camada = rememberGraphicsLayer()
    val aqui = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { aqui[0] = it }.drawWithContent {
        val origem = voo.origem ?: return@drawWithContent drawContent()
        val parte = voo.parte
        val local = aqui[0]
        val titulo = origem.titulo?.takeIf { it.isAttached && local?.isAttached == true && !origem.fotoEmCima && origem.letra.isSp }
        camada.record { this@drawWithContent.drawContent() }
        camada.alpha = if (titulo == null) trecho(parte, 0.45f, 1f) else trecho(parte, 0f, 0.5f)
        if (titulo == null) return@drawWithContent drawLayer(camada)
        val de = local!!.localPositionOf(titulo, Offset.Zero)
        val escala = lerp(origem.letra.value / letra.fontSize.value, 1f, parte)
        withTransform({
            translate(de.x * (1 - parte), de.y * (1 - parte))
            scale(escala, escala, Offset.Zero)
        }) { drawLayer(camada) }
    }
}

/** Guarda onde está a foto [nome] da nota e a esconde enquanto quem a desenha é o cartão que se expande. */
@Composable
internal fun Modifier.fotoDaNota(nome: String, imagem: ImageBitmap): Modifier {
    val voo = LocalVoo.current ?: return this
    val aqui = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced {
        aqui[0] = it
        val antes = voo.fotos[nome]
        if (antes == null || antes.lugar === it || !antes.lugar.isAttached) voo.fotos[nome] = Voo.FotoDaNota(it, imagem)
    }.drawWithContent {
        // A foto lida inteira toma o lugar da miniatura.
        voo.fotos[nome]?.takeIf { it.lugar === aqui[0] && it.imagem !== imagem }?.let { voo.fotos[nome] = Voo.FotoDaNota(it.lugar, imagem) }
        val outra = voo.origem?.let { it.nomeDaFoto != nome || it.foto?.isAttached != true || voo.fotos[nome]?.lugar !== aqui[0] } ?: true
        if (outra) drawContent()
    }
}

/**
 * Desenha o cartão da nota no meio do caminho entre o cartão da lista e [alvo], com o que o cartão mostrava sumindo e
 * [conteudo] surgindo. Falso quando a tela está parada ou só desliza.
 */
internal fun DrawScope.cartaoEmVoo(
    voo: Voo?, aqui: LayoutCoordinates?, alvo: Rect, raio: Float, cor: Color, caminho: Path, camada: GraphicsLayer, conteudo: DrawScope.() -> Unit,
): Boolean {
    val origem = voo?.origem ?: return false
    val de = aqui?.let(origem::retanguloEm) ?: return false
    val parte = voo.parte
    val agora = lerp(de, alvo, parte)
    val cantos = origem.cantos(this).map { lerp(it, raio, parte).coerceAtLeast(0f) }
    caminho.rewind()
    caminho.addRoundRect(arredondado(agora, cantos))
    drawPath(caminho, androidx.compose.ui.graphics.lerp(origem.cor, cor, parte.coerceIn(0f, 1f)))
    clipPath(caminho) {
        val some = 1 - trecho(parte, 0f, 0.4f)
        if (some > 0f && !origem.camada.isReleased) {
            origem.camada.alpha = some
            withTransform({ translate(agora.left, agora.top) }) { drawLayer(origem.camada) }
        }
        camada.record { conteudo() }
        camada.alpha = trecho(parte, 0.25f, 0.9f)
        withTransform({ translate(agora.left - alvo.left, agora.top - alvo.top) }) { drawLayer(camada) }
        val foto = origem.nomeDaFoto?.let(voo.fotos::get)?.takeIf { it.lugar.isAttached }
        val fotoDaLista = origem.foto?.takeIf { it.isAttached }
        if (foto != null && fotoDaLista != null) {
            val daLista = aqui.localBoundingBoxOf(fotoDaLista, clipBounds = false)
            val daNota = aqui.localBoundingBoxOf(foto.lugar, clipBounds = false)
            val raioFinal = 16.dp.toPx()
            desenharCortada(foto.imagem, lerp(daLista, daNota, parte), cantosDe(origem.formaDaFoto, daLista.size, this).map { lerp(it, raioFinal, parte).coerceAtLeast(0f) })
        }
    }
    return true
}

/** Preenche [lugar] com a imagem, cortando o que sobra, como `ContentScale.Crop`. */
fun DrawScope.desenharCortada(imagem: ImageBitmap, lugar: Rect, cantos: List<Float>) {
    if (lugar.width <= 0 || lugar.height <= 0) return
    val escala = maxOf(lugar.width / imagem.width, lugar.height / imagem.height)
    clipPath(Path().apply { addRoundRect(arredondado(lugar, cantos)) }) {
        withTransform({
            translate(lugar.center.x - imagem.width * escala / 2, lugar.center.y - imagem.height * escala / 2)
            scale(escala, escala, Offset.Zero)
        }) { drawImage(imagem) }
    }
}

/** Os raios dos cantos, a partir do alto à esquerda e no sentido do relógio. */
private fun cantosDe(forma: Shape, tamanho: Size, d: DrawScope): List<Float> = when (val contorno = forma.createOutline(tamanho, d.layoutDirection, d)) {
    is Outline.Rounded -> contorno.roundRect.run { listOf(topLeftCornerRadius.x, topRightCornerRadius.x, bottomRightCornerRadius.x, bottomLeftCornerRadius.x) }
    else -> List(4) { 0f }
}

fun Origem.cantosNo(d: DrawScope): List<Float> = cantos(d)

private fun arredondado(lugar: Rect, cantos: List<Float>) =
    RoundRect(lugar, CornerRadius(cantos[0]), CornerRadius(cantos[1]), CornerRadius(cantos[2]), CornerRadius(cantos[3]))

// --- Peças pequenas ---

/** O texto novo surge por cima do antigo, que só some depois: assim o cartão, igual nos dois, não escurece no meio. */
fun <S> AnimatedContentTransitionScope<S>.trocaDeTexto(): ContentTransform =
    fadeIn(tween(180)) togetherWith fadeOut(tween(140, delayMillis = 140)) using SizeTransform(clip = false) { _, _ -> snap() }

/** Um texto com um número que rola para cima ao aumentar e para baixo ao diminuir. Para a leitura de tela, é um texto só. */
@Composable
fun NumeroQueRola(numero: Int, modifier: Modifier = Modifier, depois: String = "", style: TextStyle = LocalTextStyle.current) = Row(
    modifier.clearAndSetSemantics { text = AnnotatedString("$numero$depois") },
) {
    AnimatedContent(numero, transitionSpec = {
        val sentido = if (targetState > initialState) 1 else -1
        (slideInVertically(mola()) { it * sentido } + fadeIn(molaFirme())) togetherWith
            (slideOutVertically(mola()) { -it * sentido } + fadeOut(molaFirme())) using SizeTransform(clip = true) { _, _ -> molaFirme() }
    }, label = "número") { Text("$it", style = style, maxLines = 1) }
    if (depois.isNotEmpty()) Text(depois, style = style, maxLines = 1)
}

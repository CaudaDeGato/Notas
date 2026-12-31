package com.notas.offline.editorreader

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.scrollableArea
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.itemsIndexed
import android.view.inputmethod.InputContentInfo
import androidx.annotation.DrawableRes
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notas.offline.indexgraph.BotaoDaNota
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Uma nota que pode ser ligado pelo editor. */
data class DestinoDeLink(val chave: String, val titulo: String, val detalhe: String, val secoes: List<String>)

/** [botao] é o nome escolhido para o botão, ou vazio; nulo quando o pedido é de um link comum. */
private data class PedidoDeLink(val destino: DestinoDeLink, val secao: String?, val emCartao: Boolean, val botao: String? = null)

internal enum class Janela { LINK, INTERNO, TABELA, SUMARIO, DETALHES, EMAIL, TELEFONE, MAPA, BOTAO, NOTA_DO_BOTAO }

private enum class Contato(val nome: String, val campo: String, val janela: Janela, val teclado: KeyboardType, val montar: (String) -> String) {
    EMAIL("E-mail", "Endereço de e-mail", Janela.EMAIL, KeyboardType.Email, Comandos::enderecoDeEmail),
    TELEFONE("Telefone", "Número", Janela.TELEFONE, KeyboardType.Phone, Comandos::enderecoDeTelefone),
    MAPA("Mapa", "Lugar ou endereço", Janela.MAPA, KeyboardType.Text, Comandos::enderecoNoMapa);

    /** O texto selecionado já é o endereço, e não o nome do link? */
    fun combina(texto: String) = when (this) {
        EMAIL -> '@' in texto
        TELEFONE -> texto.any { it.isDigit() } && texto.none { it.isLetter() }
        MAPA -> true
    }
}

/** Os painéis e janelas que a barra de formatação abre. */
@Stable
class JanelasDoEditor internal constructor(aberta: Janela?) {
    internal var aberta by mutableStateOf(aberta)
    internal fun fechar() { aberta = null }

    /** Um painel de tela inteira está na frente da nota. */
    val cobrindo: Boolean get() = aberta == Janela.INTERNO || aberta == Janela.NOTA_DO_BOTAO || aberta == Janela.SUMARIO || aberta == Janela.DETALHES
}

/** Uma por edição: [editor] nulo é a leitura. */
@Composable
fun rememberJanelasDoEditor(editor: EstadoEditor?): JanelasDoEditor =
    rememberSaveable(editor == null, saver = Saver({ it.aberta?.name.orEmpty() }, { nome -> JanelasDoEditor(Janela.entries.firstOrNull { it.name == nome }) })) { JanelasDoEditor(null) }

/** Editor Markdown, sem a barra do alto. Os painéis ficam em [PaineisDoEditor], para cobrirem também a barra. */
@Composable
fun EditorMarkdown(
    estado: EstadoEditor,
    acoes: AcoesLeitura,
    janelas: JanelasDoEditor,
    aoSalvar: () -> Unit,
    habilitado: Boolean,
    mostrarPrevia: Boolean,
    buscando: Boolean,
    aoFecharBusca: () -> Unit,
    /** Falso enquanto a colinha está na frente. */
    comFoco: Boolean,
    modifier: Modifier = Modifier,
    /** Falso enquanto a tela ainda troca da leitura para a edição. */
    chegou: Boolean = true,
    /** O texto aparece, já rolado até o cursor ou não. */
    aoAbrir: (rolado: Boolean) -> Unit = {},
    /** Abre a escolha de foto ou arquivo para guardar junto da nota. */
    aoAnexar: () -> Unit = {},
    /** Imagem colada pelo teclado. */
    aoReceberImagem: (InputContentInfo) -> Unit = {},
) = BoxWithConstraints(modifier) {
    val largo = maxWidth >= 840.dp
    val noAlto by animateDpAsState(if (buscando) MARGEM_DO_CARTAO else 0.dp, molaFirme(), label = "espaço da busca")
    val campo: @Composable (Modifier, Boolean) -> Unit = { m, parado ->
        Campo(
            estado, chegou && parado, aoAbrir, habilitado, aoSalvar, comFoco && janelas.aberta == null && habilitado, aoReceberImagem,
            m.padding(start = MARGEM_DO_CARTAO, end = MARGEM_DO_CARTAO, top = noAlto, bottom = MARGEM_DO_CARTAO),
        ) { janelas.aberta = it }
    }
    val previa: @Composable (Modifier) -> Unit = { m -> Leitura(estado.texto, acoes, m.fillMaxHeight().padding(top = noAlto)) }
    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(buscando, enter = expandVertically(molaFirme()) + fadeIn(molaFirme()), exit = shrinkVertically(molaFirme()) + fadeOut(molaFirme())) {
            BarraDeBusca(estado, aoFecharBusca)
        }
        if (largo) Row(Modifier.weight(1f)) {
            campo(Modifier.weight(1f), true)
            if (mostrarPrevia) previa(Modifier.weight(1f))
        } else AnimatedContent(mostrarPrevia, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { trocaDeTexto() }, label = "prévia") { mostrar ->
            if (mostrar) previa(Modifier.fillMaxWidth()) else campo(Modifier.fillMaxWidth(), transition.currentState == EnterExitState.Visible)
        }
        AnimatedVisibility(largo || !mostrarPrevia, enter = expandVertically(molaFirme()) + fadeIn(molaFirme()), exit = shrinkVertically(molaFirme()) + fadeOut(molaFirme())) {
            BarraDeFormatacao(estado, chegou, habilitado, aoAnexar) { janelas.aberta = it }
        }
    }
}

/**
 * Tudo o que o editor abre por cima da nota. [montarLink] devolve o texto `[[id|título]]` do destino escolhido, ou nulo se
 * não for possível ligar a ele.
 */
@Composable
fun PaineisDoEditor(
    estado: EstadoEditor, janelas: JanelasDoEditor, destinos: () -> List<DestinoDeLink>, montarLink: suspend (DestinoDeLink, secao: String?) -> String?,
    mostrarColinha: Boolean, aoFecharColinha: () -> Unit,
) {
    var pedido by remember { mutableStateOf<PedidoDeLink?>(null) }
    var nomeDoBotao by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(pedido) {
        val (destino, secao, emCartao, botao) = pedido ?: return@LaunchedEffect
        montarLink(destino, secao)?.let { texto ->
            if (botao != null) estado.aplicar { Comandos.botao(it, BotaoDaNota(BotaoDaNota.Tipo.NOTA, texto, botao)) }
            else estado.aplicar { e ->
                // Se a janela foi aberta digitando `[[`, o link substitui esses colchetes.
                val abriu = e.inicio == e.fim && e.texto.startsWith("[[", e.inicio - 2)
                val lugar = if (abriu) e.copy(inicio = e.inicio - 2) else e
                if (emCartao) Comandos.linkEmCartao(lugar, texto) else Comandos.inserir(lugar, texto)
            }
        }
        pedido = null
    }
    val fechar = janelas::fechar
    Camada(janelas.aberta == Janela.INTERNO, fechar) { PainelLinkInterno(destinos(), fechar) { pedido = it; fechar() } }
    Camada(janelas.aberta == Janela.NOTA_DO_BOTAO, fechar) { PainelLinkInterno(destinos(), fechar, paraBotao = true) { pedido = it.copy(emCartao = false, botao = nomeDoBotao); fechar() } }
    Camada(janelas.aberta == Janela.SUMARIO, fechar) { PainelSumario(estado, fechar) }
    Camada(janelas.aberta == Janela.DETALHES, fechar) { PainelDetalhes(estado, fechar) }
    Camada(mostrarColinha, aoFecharColinha) { PainelColinha(aoFecharColinha) }
    when (val janela = janelas.aberta) {
        Janela.LINK -> JanelaLink(estado, fechar)
        Janela.TABELA -> JanelaTabela(estado, fechar)
        Janela.BOTAO -> JanelaBotao(estado, fechar) { nome -> nomeDoBotao = nome; janelas.aberta = Janela.NOTA_DO_BOTAO }
        else -> Contato.entries.firstOrNull { it.janela == janela }?.let { JanelaContato(it, estado, fechar) }
    }
}

private const val DICA = "Escreva em Markdown. Digite [[ para ligar a outra nota."

/** Letras que bastam para encher a tela. Acima disso, vale medir o texto antes, fora da thread da tela. */
private const val TEXTO_LONGO = 4_000

/** O fim do texto que enche a tela, a partir do começo de uma linha. */
internal fun fimDoTexto(texto: String): String = texto.substring(texto.lastIndexOf('\n', (texto.length - TEXTO_LONGO).coerceAtLeast(0)) + 1)

/**
 * Montar o campo e chamar o teclado no meio da animação de entrada a faria travar, e a barra de baixo pularia com o teclado.
 * Até a tela parar ([chegou]), aparece no lugar dele só a parte do texto em que a edição abre, que é o fim quando o cursor está lá.
 * [aoAbrir] diz se o texto já abre rolado.
 */
@Composable
private fun Campo(
    estado: EstadoEditor, chegou: Boolean, aoAbrir: (Boolean) -> Unit, habilitado: Boolean, aoSalvar: () -> Unit,
    comFoco: Boolean, aoReceberImagem: (InputContentInfo) -> Unit, modifier: Modifier, abrir: (Janela) -> Unit,
) {
    val cores = MaterialTheme.colorScheme
    val letraDeTitulo = MaterialTheme.typography.headlineSmallEmphasized.fontFamily
    val realce = remember(cores, letraDeTitulo) { RealceVisual(cores, letraDeTitulo) }
    val letra = MaterialTheme.typography.bodyLarge.copy(color = cores.onSurface)
    val noFim = remember { estado.valor.selection.end == estado.texto.length }
    var medidoAntes by remember { mutableStateOf(chegou || estado.texto.length < TEXTO_LONGO) }
    var pronto by remember { mutableStateOf(chegou) }
    val fontes = LocalFontFamilyResolver.current
    val densidade = LocalDensity.current
    val sentido = LocalLayoutDirection.current
    LaunchedEffect(Unit) {
        if (medidoAntes) return@LaunchedEffect
        val texto = estado.valor.annotatedString
        // As palavras medidas aqui ficam guardadas pelo Android, e a medida de verdade sai mais depressa.
        withContext(Dispatchers.Default) { TextMeasurer(fontes, densidade, sentido, cacheSize = 0).measure(realce.filter(texto).text, letra) }
        medidoAntes = true
    }
    LaunchedEffect(chegou, medidoAntes) { if (chegou && medidoAntes) pronto = true }
    val foco = remember { FocusRequester() }
    // Ao fechar um painel, a escrita continua de onde parou.
    LaunchedEffect(comFoco, pronto) {
        if (!comFoco || !pronto) return@LaunchedEffect
        // O teclado só começa a subir depois do quadro que mede o texto.
        repeat(2) { withFrameNanos { } }
        foco.requestFocus()
    }
    // Com o cursor no fim, já abre lá. O valor é ajustado ao tamanho do texto quando ele é medido.
    val rolagem = rememberScrollState(if (noFim) Int.MAX_VALUE else 0)
    val medido = remember { arrayOfNulls<TextLayoutResult>(1) }
    val recuo = with(LocalDensity.current) { RECUO_DO_CARTAO.toPx() }
    val arrastada = remember(rolagem, recuo) { PontaDaSelecao(rolagem, recuo) { medido[0] } }
    SeguirSelecao(estado, rolagem, recuo, arrastada) { medido[0] }
    Box(
        modifier.fillMaxHeight().clip(MaterialTheme.shapes.extraLarge).background(cores.surfaceContainer)
            // O gesto é daqui, para segurar e arrastar continuar selecionando em vez de rolar.
            .semantics { verticalScrollAxisRange = ScrollAxisRange({ rolagem.value.toFloat() }, { rolagem.maxValue.toFloat() }) }
            .scrollableArea(rolagem, Orientation.Vertical, enabled = true),
    ) {
        if (!pronto) {
            val parte = remember(realce) { realce.pintar(estado.texto.let { if (noFim) fimDoTexto(it) else it.take(TEXTO_LONGO) }) }
            Box(
                Modifier.fillMaxSize().clearAndSetSemantics {}.layout { medida, limites ->
                    val pronta = medida.measure(limites.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                    val sobra = (pronta.height - limites.maxHeight).coerceAtLeast(0)
                    layout(limites.maxWidth, limites.maxHeight) {
                        aoAbrir(noFim && sobra > 0)
                        pronta.place(0, if (noFim) -sobra else 0)
                    }
                }.padding(RECUO_DO_CARTAO).padding(bottom = 48.dp),
            ) { ComDica(estado.texto.isEmpty(), DICA) { Text(parte, style = letra) } }
        } else ComImagensDoTeclado(aoReceberImagem) { BasicTextField(
            value = estado.valor,
            onValueChange = { novo ->
                val antes = estado.texto
                estado.aoDigitar(arrastada.segurar(estado.valor, novo))
                val cursor = estado.valor.selection.start
                if (estado.texto.length - antes.length in 1..2 && estado.texto.startsWith("[[", cursor - 2)) {
                    abrir(Janela.INTERNO)
                }
            },
            modifier = Modifier.fillMaxSize().focusRequester(foco)
                .onPreviewKeyEvent { atalho(it, estado, aoSalvar, abrir) },
            enabled = habilitado,
            textStyle = letra,
            cursorBrush = SolidColor(cores.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            visualTransformation = realce,
            onTextLayout = { medido[0] = it },
            // O campo fica parado e o texto rola dentro dele: ao arrastar a seleção até a borda, ela segue com o texto que chega.
            decorationBox = { campo ->
                Box(Modifier.fillMaxSize().verticalScroll(rolagem, enabled = false).padding(RECUO_DO_CARTAO).padding(bottom = 48.dp)) {
                    ComDica(estado.texto.isEmpty(), DICA, campo = campo)
                }
            },
        ) }
    }
}

/** O título em edição, igual ao da leitura. */
@Composable
fun CampoDoTitulo(estado: EstadoEditor, habilitado: Boolean, aoEscrever: () -> Unit) {
    val letra = letraDoTitulo()
    BasicTextField(
        value = estado.titulo,
        onValueChange = { estado.titulo = it.replace('\n', ' '); aoEscrever() },
        modifier = Modifier.fillMaxWidth(),
        enabled = habilitado,
        textStyle = letra.copy(color = MaterialTheme.colorScheme.onBackground),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.cursorNoFundo),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        // Mais clara que a dica do texto: em letra grande e negrito, ela pareceria um título já escrito.
        decorationBox = { campo -> ComDica(estado.titulo.isEmpty(), "Título", letra, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f), campo) },
    )
}

@Composable
private fun ComDica(
    vazio: Boolean, dica: String, letra: TextStyle = MaterialTheme.typography.bodyLarge, cor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    campo: @Composable () -> Unit,
) = Box {
    if (vazio) Text(dica, style = letra, color = cor)
    campo()
}

private fun atalho(
    evento: androidx.compose.ui.input.key.KeyEvent, estado: EstadoEditor, aoSalvar: () -> Unit, abrir: (Janela) -> Unit,
): Boolean {
    if (evento.type != KeyEventType.KeyDown) return false
    if (evento.key == Key.Tab) {
        estado.aplicar(if (evento.isShiftPressed) Comandos::recuar else Comandos::avancar)
        return true
    }
    if (!evento.isCtrlPressed) return false
    when (evento.key) {
        Key.B -> estado.aplicar { Comandos.envolver(it, "**") }
        Key.I -> estado.aplicar { Comandos.envolver(it, "*") }
        Key.E -> estado.aplicar { Comandos.envolver(it, "`") }
        Key.K -> abrir(if (evento.isShiftPressed) Janela.INTERNO else Janela.LINK)
        Key.Z -> if (evento.isShiftPressed) estado.refazer() else estado.desfazer()
        Key.Y -> estado.refazer()
        Key.S -> aoSalvar()
        else -> return false
    }
    return true
}

private class RealceVisual(private val cores: ColorScheme, private val letraDeTitulo: FontFamily?) : VisualTransformation {
    /** O último texto pintado: mover o cursor não muda as cores. */
    @Volatile private var ultimo: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val pintado = ultimo?.takeIf { it.text == text.text } ?: pintar(text.text).also { ultimo = it }
        return TransformedText(pintado, OffsetMapping.Identity)
    }

    fun pintar(texto: String): AnnotatedString {
        val pintado = AnnotatedString.Builder(texto)
        Realce.trechos(texto).forEach { pintado.addStyle(estilo(it), it.inicio, it.fim) }
        return pintado.toAnnotatedString()
    }

    private fun estilo(t: Trecho) = when (t.estilo) {
        Estilo.TITULO -> SpanStyle(fontFamily = letraDeTitulo, fontWeight = FontWeight.Bold, fontSize = listOf(26, 23, 20, 18, 17, 16)[t.nivel - 1].sp)
        Estilo.NEGRITO -> SpanStyle(fontWeight = FontWeight.Bold)
        Estilo.ITALICO -> SpanStyle(fontStyle = FontStyle.Italic)
        Estilo.TACHADO -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        Estilo.CODIGO -> SpanStyle(fontFamily = FontFamily.Monospace, background = cores.surfaceContainerHigh)
        Estilo.MARCA -> SpanStyle(color = cores.tertiary)
        Estilo.LINK -> SpanStyle(color = cores.destaqueEmTexto, textDecoration = TextDecoration.Underline)
        Estilo.LINK_INTERNO -> SpanStyle(color = cores.destaqueEmTexto, fontWeight = FontWeight.SemiBold)
        Estilo.CITACAO -> SpanStyle(color = cores.onSurfaceVariant)
        Estilo.ESPACO -> SpanStyle(color = cores.onTertiaryContainer, background = cores.tertiaryContainer)
    }
}

/** Segurar o botão por um segundo mostra o nome dele, sem acionar a função. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComNome(nome: String, botao: @Composable () -> Unit) {
    val original = LocalViewConfiguration.current
    val comEspera = remember(original) {
        object : ViewConfiguration by original { override val longPressTimeoutMillis get() = 1_000L }
    }
    CompositionLocalProvider(LocalViewConfiguration provides comEspera) {
        TooltipBox(
            TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            { PlainTooltip { Text(nome) } }, rememberTooltipState(), content = botao,
        )
    }
}

/** Grupos de botões que ficam fora da tela quando a barra aparece. */
private const val PARTES_DA_BARRA = 7

@Composable
private fun BarraDeFormatacao(estado: EstadoEditor, chegou: Boolean, habilitado: Boolean, aoAnexar: () -> Unit, abrir: (Janela) -> Unit) {
    var titulos by remember { mutableStateOf(false) }
    var tabela by remember { mutableStateOf(false) }
    var contato by remember { mutableStateOf(false) }
    var simbolos by remember { mutableStateOf(false) }
    val acao = { comando: (Edicao) -> Edicao -> { estado.aplicar(comando) } }
    // Na entrada, só os botões que cabem na tela; os outros vêm depois da animação, uma parte por quadro.
    var partes by remember { mutableIntStateOf(if (chegou) PARTES_DA_BARRA else 0) }
    LaunchedEffect(chegou) { if (chegou) while (partes < PARTES_DA_BARRA) { withFrameNanos { }; partes++ } }

    @Composable
    fun Botao(@DrawableRes icone: Int, nome: String, ativo: Boolean = true, aoTocar: () -> Unit) =
        ComNome(nome) { BotaoDeBarra(icone, nome, enabled = habilitado && ativo, aoTocar = aoTocar) }

    CartaoDeBotoes(Modifier.padding(start = MARGEM_DO_CARTAO, end = MARGEM_DO_CARTAO, bottom = MARGEM_DO_CARTAO)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Botao(R.drawable.ed_attach_file, "Anexar foto ou arquivo", aoTocar = aoAnexar)
            Botao(R.drawable.ed_tune, "Detalhes") { abrir(Janela.DETALHES) }
            Botao(R.drawable.ed_undo, "Desfazer", estado.podeDesfazer, estado::desfazer)
            Botao(R.drawable.ed_redo, "Refazer", estado.podeRefazer, estado::refazer)
            Box {
                Botao(R.drawable.ed_title, "Título") { titulos = true }
                Menu(titulos, { titulos = false }) {
                    listOf((1..6).map { n -> ItemDeMenu("Título $n") { estado.aplicar { Comandos.titulo(it, n) } } })
                }
            }
            Botao(R.drawable.ed_format_bold, "Negrito", aoTocar = acao { Comandos.envolver(it, "**") })
            Botao(R.drawable.ed_format_italic, "Itálico", aoTocar = acao { Comandos.envolver(it, "*") })
            Botao(R.drawable.ed_strikethrough_s, "Tachado", aoTocar = acao { Comandos.envolver(it, "~~") })
            Botao(R.drawable.ed_format_clear, "Limpar formatação", aoTocar = acao(Comandos::limparFormatacao))
            Botao(R.drawable.ed_format_list_bulleted, "Lista", aoTocar = acao { Comandos.lista(it, Lista.MARCADORES) })
            if (partes > 0) {
                Botao(R.drawable.ed_format_list_numbered, "Lista numerada", aoTocar = acao { Comandos.lista(it, Lista.NUMERADA) })
                Botao(R.drawable.ed_checklist, "Checklist", aoTocar = acao { Comandos.lista(it, Lista.TAREFAS) })
                Botao(R.drawable.ed_keyboard_return, "Linha em branco", aoTocar = acao(Comandos::linhaEmBranco))
                Botao(R.drawable.ed_novo_cartao, "Novo cartão", aoTocar = acao(Comandos::novoCartao))
            }
            if (partes > 1) {
                Botao(R.drawable.ed_fechar_cartao, "Cartão que fecha", aoTocar = acao(Comandos::cartaoQueFecha))
                Botao(R.drawable.ed_data_array, "Ligar a outra nota") { abrir(Janela.INTERNO) }
                Botao(R.drawable.ed_link, "Link da internet") { abrir(Janela.LINK) }
                Botao(R.drawable.ed_ads_click, "Botão") { abrir(Janela.BOTAO) }
            }
            if (partes > 2) {
                Box {
                    Botao(R.drawable.ed_contact_mail, "E-mail, telefone e mapa") { contato = true }
                    Menu(contato, { contato = false }) { listOf(Contato.entries.map { c -> ItemDeMenu(c.nome) { abrir(c.janela) } }) }
                }
                Botao(R.drawable.ed_format_indent_increase, "Aumentar recuo", aoTocar = acao(Comandos::avancar))
                Botao(R.drawable.ed_format_indent_decrease, "Diminuir recuo", aoTocar = acao(Comandos::recuar))
                Botao(R.drawable.ed_format_textdirection_l_to_r, "Recuo na primeira linha", aoTocar = acao(Comandos::recuoNaPrimeiraLinha))
            }
            if (partes > 3) {
                Botao(R.drawable.ed_arrow_upward, "Mover linha para cima", aoTocar = acao { Comandos.moverLinhas(it, -1) })
                Botao(R.drawable.ed_arrow_downward, "Mover linha para baixo", aoTocar = acao { Comandos.moverLinhas(it, 1) })
                Botao(R.drawable.ed_control_point_duplicate, "Duplicar linha", aoTocar = acao(Comandos::duplicarLinhas))
                Botao(R.drawable.ed_playlist_remove, "Excluir linha", aoTocar = acao(Comandos::excluirLinhas))
            }
            if (partes > 4) {
                Botao(R.drawable.ed_format_quote, "Citação", aoTocar = acao { Comandos.lista(it, Lista.CITACAO) })
                Botao(R.drawable.ed_code, "Código na linha", aoTocar = acao { Comandos.envolver(it, "`") })
                Botao(R.drawable.ed_data_object, "Bloco de código", aoTocar = acao(Comandos::blocoDeCodigo))
                Box {
                    Botao(R.drawable.ed_table, "Tabela") {
                        val s = estado.valor.selection
                        if (Comandos.emTabela(Edicao(estado.texto, s.min, s.max))) tabela = true else abrir(Janela.TABELA)
                    }
                    Menu(tabela, { tabela = false }) {
                        fun item(nome: String, comando: (Edicao) -> Edicao) = ItemDeMenu(nome) { estado.aplicar(comando) }
                        listOf(
                            listOf(
                                item("Adicionar linha abaixo", Comandos::linhaNaTabela),
                                item("Adicionar coluna à direita", Comandos::colunaNaTabela),
                                item("Mudar alinhamento da coluna", Comandos::alinharColuna),
                            ),
                            listOf(item("Excluir linha", Comandos::excluirLinhaDaTabela), item("Excluir coluna", Comandos::excluirColunaDaTabela)),
                        )
                    }
                }
            }
            if (partes > 5) {
                Botao(R.drawable.ed_horizontal_rule, "Linha horizontal", aoTocar = acao(Comandos::linhaHorizontal))
                Box {
                    Botao(R.drawable.ed_emoji_symbols, "Símbolos") { simbolos = true }
                    MenuDeSimbolos(simbolos, { simbolos = false }) { simbolo -> estado.aplicar { Comandos.inserir(it, simbolo) } }
                }
                Botao(R.drawable.ed_subtitles, "Legenda de foto", aoTocar = acao(Comandos::legenda))
                Botao(R.drawable.ed_comment, "Comentário oculto", aoTocar = acao(Comandos::comentario))
            }
            if (partes > 6) {
                Botao(R.drawable.ed_superscript, "Nota de rodapé", aoTocar = acao(Comandos::notaDeRodape))
                Botao(R.drawable.ed_calendar_today, "Data de hoje", aoTocar = acao { Comandos.inserir(it, LocalDate.now().porExtenso()) })
                Botao(R.drawable.ed_toc, "Sumário") { abrir(Janela.SUMARIO) }
            }
        }
    }
}

@Composable
private fun BarraDeBusca(estado: EstadoEditor, fechar: () -> Unit) {
    var termo by rememberSaveable { mutableStateOf("") }
    var troca by rememberSaveable { mutableStateOf("") }
    val achados = remember(estado.texto, termo) { ocorrencias(estado.texto, termo) }
    val selecao = estado.valor.selection
    val atual = achados.indexOfFirst { it.first == selecao.min && it.last + 1 == selecao.max }
    fun ir(passo: Int) {
        if (achados.isEmpty()) return
        val i = if (atual >= 0) (atual + passo).mod(achados.size)
        else achados.indexOfFirst { it.first >= selecao.min }.let { if (it < 0) 0 else it }
        estado.selecionar(achados[i].first, achados[i].last + 1)
    }
    Surface(Modifier.padding(horizontal = MARGEM_DO_CARTAO), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CampoDeProcura(termo, { termo = it }, "Buscar na nota", Modifier.weight(1f),
                    fim = { if (termo.isNotEmpty()) Text(if (atual >= 0) "${atual + 1} de ${achados.size}" else "${achados.size}", Modifier.padding(end = 16.dp)) })
                BotaoDeBarra(R.drawable.ed_keyboard_arrow_up, "Anterior") { ir(-1) }
                BotaoDeBarra(R.drawable.ed_keyboard_arrow_down, "Próximo") { ir(1) }
                BotaoDeBarra(R.drawable.ed_close, "Fechar busca", aoTocar = fechar)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CampoDeProcura(troca, { troca = it }, "Substituir por", Modifier.weight(1f), icone = R.drawable.ed_edit)
                BotaoTexto({ if (atual >= 0) estado.aplicar { Comandos.inserir(it, troca) } else ir(1) }, enabled = achados.isNotEmpty()) { Text("Trocar") }
                BotaoTexto({ estado.aplicar { substituirTudo(it, termo, troca) } }, enabled = achados.isNotEmpty()) { Text("Todos") }
            }
        }
    }
}

@Composable
private fun JanelaLink(estado: EstadoEditor, fechar: () -> Unit) {
    val s = estado.valor.selection
    val selecionado = estado.texto.substring(s.min, s.max)
    val ehEndereco = selecionado.startsWith("http")
    var rotulo by rememberSaveable { mutableStateOf(if (ehEndereco) "" else selecionado) }
    var endereco by rememberSaveable { mutableStateOf(if (ehEndereco) selecionado else "") }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Link da internet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoDeTexto(rotulo, { rotulo = it }, "Texto", Modifier.fillMaxWidth())
                CampoDeTexto(endereco, { endereco = it.trim() }, "Endereço", Modifier.fillMaxWidth(), opcoes = KeyboardOptions(keyboardType = KeyboardType.Uri))
            }
        },
        confirmButton = {
            BotaoTexto({
                estado.aplicar { Comandos.linkExterno(it, rotulo, BotaoDaNota.completarEndereco(endereco)) }
                fechar()
            }, enabled = endereco.isNotBlank()) { Text("Inserir") }
        },
        dismissButton = { BotaoTexto(fechar) { Text("Cancelar") } },
    )
}

/** Um botão para copiar, para abrir um endereço ou para abrir outra nota. [escolherNota] recebe o nome e mostra a lista de notas. */
@Composable
private fun JanelaBotao(estado: EstadoEditor, fechar: () -> Unit, escolherNota: (nome: String) -> Unit) {
    val s = estado.valor.selection
    val selecionado = estado.texto.substring(s.min, s.max).trim().takeIf { '\n' !in it }.orEmpty()
    val ehEndereco = Regex("https?://\\S+").matches(selecionado)
    var tipo by rememberSaveable { mutableStateOf(if (ehEndereco) BotaoDaNota.Tipo.LINK else BotaoDaNota.Tipo.COPIAR) }
    var texto by rememberSaveable { mutableStateOf(if (ehEndereco) "" else selecionado) }
    var endereco by rememberSaveable { mutableStateOf(if (ehEndereco) selecionado else "") }
    var nome by rememberSaveable { mutableStateOf("") }
    val conteudo = (if (tipo == BotaoDaNota.Tipo.LINK) endereco else texto).trim()
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Botão") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Escolha(listOf(BotaoDaNota.Tipo.COPIAR to "Copiar", BotaoDaNota.Tipo.LINK to "Link", BotaoDaNota.Tipo.NOTA to "Nota"), tipo, preencher = true, naJanela = true) { tipo = it }
                when (tipo) {
                    BotaoDaNota.Tipo.COPIAR -> CampoDeTexto(texto, { texto = it }, "Texto para copiar", Modifier.fillMaxWidth())
                    BotaoDaNota.Tipo.LINK -> CampoDeTexto(endereco, { endereco = it.trim() }, "Endereço na internet", Modifier.fillMaxWidth(), opcoes = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    BotaoDaNota.Tipo.NOTA -> Unit
                }
                CampoDeTexto(nome, { nome = it }, "Nome do botão (opcional)", Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (tipo == BotaoDaNota.Tipo.NOTA) BotaoTexto({ escolherNota(nome) }) { Text("Escolher a nota") }
            else {
                val botao = BotaoDaNota(tipo, conteudo, nome)
                BotaoTexto({ estado.aplicar { Comandos.botao(it, botao) }; fechar() }, enabled = BotaoDaNota.ler(botao.paraTexto()) != null) { Text("Inserir") }
            }
        },
        dismissButton = { BotaoTexto(fechar) { Text("Cancelar") } },
    )
}

@Composable
private fun JanelaContato(contato: Contato, estado: EstadoEditor, fechar: () -> Unit) {
    val s = estado.valor.selection
    val selecionado = estado.texto.substring(s.min, s.max).trim()
    val ehEndereco = contato.combina(selecionado)
    var rotulo by rememberSaveable { mutableStateOf(if (ehEndereco) "" else selecionado) }
    var valor by rememberSaveable { mutableStateOf(if (ehEndereco) selecionado else "") }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text(contato.nome) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoDeTexto(valor, { valor = it }, contato.campo, Modifier.fillMaxWidth(), opcoes = KeyboardOptions(keyboardType = contato.teclado))
                CampoDeTexto(rotulo, { rotulo = it }, "Texto do link (opcional)", Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            BotaoTexto({
                estado.aplicar { Comandos.linkExterno(it, rotulo.ifBlank { valor.trim() }, contato.montar(valor)) }
                fechar()
            }, enabled = valor.isNotBlank()) { Text("Inserir") }
        },
        dismissButton = { BotaoTexto(fechar) { Text("Cancelar") } },
    )
}

@Composable
private fun PainelLinkInterno(destinos: List<DestinoDeLink>, fechar: () -> Unit, paraBotao: Boolean = false, escolher: (PedidoDeLink) -> Unit) {
    var filtro by rememberSaveable { mutableStateOf("") }
    var destino by remember { mutableStateOf<DestinoDeLink?>(null) }
    var emCartao by rememberSaveable { mutableStateOf(false) }
    val escolhido = destino
    PainelComLista(escolhido?.titulo ?: if (paraBotao) "Nota do botão" else "Ligar a outra nota", "Cancelar", fechar) {
        if (!paraBotao) Escolha(listOf(false to "No texto", true to "Em cartão"), emCartao) { emCartao = it }
        if (escolhido == null) {
            val foco = remember { FocusRequester() }
            LaunchedEffect(Unit) { foco.requestFocus() }
            CampoDeProcura(filtro, { filtro = it }, "Buscar título", Modifier.padding(vertical = 8.dp).focusRequester(foco))
            val achados = remember(destinos, filtro) { destinos.filter { it.titulo.contains(filtro.trim(), ignoreCase = true) } }
            if (achados.isEmpty()) Text("Nenhuma nota encontrada.", Modifier.padding(top = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                itemsIndexed(achados, key = { _, d -> d.chave }) { i, d ->
                    ItemDeLista({ if (d.secoes.isEmpty()) escolher(PedidoDeLink(d, null, emCartao)) else destino = d }, i, achados.size, detalhe = { Text(d.detalhe) }) { Text(d.titulo) }
                }
            }
        } else LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
            val total = escolhido.secoes.size + 1
            item { ItemDeLista({ escolher(PedidoDeLink(escolhido, null, emCartao)) }, 0, total) { Text("Nota inteira") } }
            itemsIndexed(escolhido.secoes) { i, secao ->
                ItemDeLista({ escolher(PedidoDeLink(escolhido, secao, emCartao)) }, i + 1, total) { Text("Seção: ${secao.replace('-', ' ')}") }
            }
        }
    }
}

@Composable
private fun JanelaTabela(estado: EstadoEditor, fechar: () -> Unit) {
    var linhas by rememberSaveable { mutableStateOf(3) }
    var colunas by rememberSaveable { mutableStateOf(2) }
    @Composable
    fun Contador(nome: String, valor: Int, limite: Int, mudar: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
        Text(nome, Modifier.weight(1f))
        BotaoIconeTonal({ mudar(valor - 1) }, enabled = valor > 1) { Icon(painterResource(R.drawable.ed_remove), "Menos ${nome.lowercase()}") }
        Text("$valor", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
        BotaoIconeTonal({ mudar(valor + 1) }, enabled = valor < limite) { Icon(painterResource(R.drawable.ed_add), "Mais ${nome.lowercase()}") }
    }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Nova tabela") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Contador("Linhas", linhas, 30) { linhas = it }
                Contador("Colunas", colunas, 10) { colunas = it }
            }
        },
        confirmButton = { BotaoTexto({ estado.aplicar { Comandos.novaTabela(it, linhas, colunas) }; fechar() }) { Text("Inserir") } },
        dismissButton = { BotaoTexto(fechar) { Text("Cancelar") } },
    )
}

@Composable
private fun PainelSumario(estado: EstadoEditor, fechar: () -> Unit) {
    val titulos = remember(estado.texto) { Realce.trechos(estado.texto).filter { it.estilo == Estilo.TITULO } }
    val palavras = remember(estado.texto) { Regex("[\\p{L}\\p{N}]+").findAll(estado.texto).count() }
    PainelComLista("Sumário", "Fechar", fechar) {
        Text("$palavras palavras, ${estado.texto.length} caracteres", style = MaterialTheme.typography.bodyMedium)
        if (titulos.isEmpty()) Text("Esta nota ainda não tem títulos.", Modifier.padding(top = 16.dp))
        LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
            itemsIndexed(titulos) { i, t ->
                ItemDeLista({ estado.selecionar(t.fim); fechar() }, i, titulos.size, Modifier.padding(start = ((t.nivel - 1) * 12).dp)) {
                    Text(estado.texto.substring(t.inicio, t.fim).trim().trimStart('#').trim())
                }
            }
        }
    }
}

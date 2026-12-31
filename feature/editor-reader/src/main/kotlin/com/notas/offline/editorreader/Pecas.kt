package com.notas.offline.editorreader

import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.offset
import androidx.annotation.DrawableRes
import android.graphics.Canvas
import android.graphics.Bitmap
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Peças do Material 3 Expressive usadas no app inteiro. Os botões mudam de forma ao toque, o que o Material só faz
// quando recebe `shapes`; use estes no lugar dos originais.

@Composable
fun Botao(aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable RowScope.() -> Unit) =
    Button(aoTocar, ButtonDefaults.shapes(), modifier, enabled, content = conteudo)

@Composable
fun BotaoTonal(
    aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, cores: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    conteudo: @Composable RowScope.() -> Unit,
) = FilledTonalButton(aoTocar, ButtonDefaults.shapes(), modifier, enabled, colors = cores, content = conteudo)

@Composable
fun BotaoContorno(aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable RowScope.() -> Unit) =
    OutlinedButton(aoTocar, ButtonDefaults.shapes(), modifier, enabled, content = conteudo)

@Composable
fun BotaoTexto(aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable RowScope.() -> Unit) =
    TextButton(
        aoTocar, ButtonDefaults.shapes(), modifier, enabled, content = conteudo,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.destaqueEmTexto),
    )

@Composable
fun BotaoIcone(aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable () -> Unit) =
    IconButton(aoTocar, IconButtonDefaults.shapes(), modifier, enabled, content = conteudo)

@Composable
fun BotaoIconeTonal(aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable () -> Unit) =
    FilledTonalIconButton(aoTocar, IconButtonDefaults.shapes(), modifier, enabled, content = conteudo)

/** Ligado, ganha um fundo. O ícone continua na cor do título, como todos os outros. */
@Composable
fun BotaoAlternar(ligado: Boolean, mudar: (Boolean) -> Unit, modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    val cor = LocalContentColor.current
    IconToggleButton(
        ligado, mudar, IconButtonDefaults.toggleableShapes(), modifier,
        colors = IconButtonDefaults.iconToggleButtonColors(contentColor = cor, checkedContainerColor = cor.copy(alpha = 0.12f), checkedContentColor = cor), content = conteudo,
    )
}

/** O que se vê entre um ícone e o seguinte em uma barra, seja qual for a largura do desenho deles. */
val VAO_ENTRE_ICONES = 24.dp

/** Um ícone em uma barra. Ocupa a largura do desenho mais o vão, então ícones estreitos e largos ficam à mesma distância. */
@Composable
fun BotaoDeBarra(@DrawableRes icone: Int, nome: String, modifier: Modifier = Modifier, enabled: Boolean = true, aoTocar: () -> Unit) =
    LugarNaBarra(icone, nome) { lugar, desenho -> BotaoIcone(aoTocar, modifier.then(lugar), enabled, desenho) }

/** O mesmo que [BotaoDeBarra], para o que liga e desliga. */
@Composable
fun AlternarDeBarra(@DrawableRes icone: Int, nome: String, ligado: Boolean, modifier: Modifier = Modifier, mudar: (Boolean) -> Unit) =
    LugarNaBarra(icone, nome) { lugar, desenho -> BotaoAlternar(ligado, mudar, modifier.then(lugar), desenho) }

private val TAMANHO_DO_ICONE = 24.dp

@Composable
private fun LugarNaBarra(@DrawableRes icone: Int, nome: String, botao: @Composable (Modifier, @Composable () -> Unit) -> Unit) {
    val contexto = LocalContext.current
    val desenho = remember(icone, contexto) { larguraDoDesenho(contexto, icone) }
    val largura = TAMANHO_DO_ICONE * (desenho.endInclusive - desenho.start) + VAO_ENTRE_ICONES
    // O Material reservaria 48 dp para cada um. O toque continua com essa altura, e nas pontas da barra vai além da largura.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Box(Modifier.size(largura, 48.dp), Alignment.Center) {
            botao(Modifier.size(largura, 40.dp)) {
                Icon(painterResource(icone), nome, Modifier.requiredSize(TAMANHO_DO_ICONE).offset(x = TAMANHO_DO_ICONE * (0.5f - (desenho.start + desenho.endInclusive) / 2)))
            }
        }
    }
}

private val larguras = mutableMapOf<Int, ClosedFloatingPointRange<Float>>()

/** De onde até onde vai o desenho de um ícone, de 0 a 1. Medido nele mesmo, para valer também para os ícones que ainda vierem. */
internal fun larguraDoDesenho(contexto: Context, @DrawableRes icone: Int): ClosedFloatingPointRange<Float> = larguras.getOrPut(icone) {
    val lado = 72
    val mapa = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    contexto.getDrawable(icone)?.run { setBounds(0, 0, lado, lado); draw(Canvas(mapa)) }
    val pontos = IntArray(lado * lado).also { mapa.getPixels(it, 0, lado, 0, 0, lado, lado) }
    mapa.recycle()
    val colunas = (0 until lado).filter { x -> (0 until lado).any { y -> pontos[y * lado + x] ushr 24 > 100 } }
    if (colunas.isEmpty()) 0f..1f else colunas.first() / lado.toFloat()..(colunas.last() + 1) / lado.toFloat()
}

/** Campo de texto do Material 3 Expressive: cheio, de pontas redondas e sem linha embaixo. */
@Composable
fun CampoDeTexto(
    texto: String, mudar: (String) -> Unit, rotulo: String, modifier: Modifier = Modifier, enabled: Boolean = true, erro: Boolean = false,
    apoio: (@Composable () -> Unit)? = null, transformar: VisualTransformation = VisualTransformation.None,
    opcoes: KeyboardOptions = KeyboardOptions.Default, acoes: KeyboardActions = KeyboardActions.Default,
) = TextField(
    texto, mudar, modifier, enabled, singleLine = true, isError = erro, label = { Text(rotulo) }, supportingText = apoio,
    visualTransformation = transformar, keyboardOptions = opcoes, keyboardActions = acoes, shape = CircleShape,
    // Uma cor só dela, para aparecer também dentro de um cartão ou de uma janela.
    colors = MaterialTheme.colorScheme.caixaDeTexto.let { fundo ->
        TextFieldDefaults.tonalColors().copy(
            focusedContainerColor = fundo, unfocusedContainerColor = fundo, disabledContainerColor = fundo.copy(alpha = 0.38f), errorContainerColor = fundo,
            cursorColor = MaterialTheme.colorScheme.cursorSobre(fundo), focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    },
)

/** Espaço entre os itens de uma lista. */
val ESPACO_DA_LISTA = ListItemDefaults.SegmentedGap

@Composable
fun coresDaLista(): ListItemColors = MaterialTheme.colorScheme.run {
    // O ícone tem a cor do nome do item, e não a do detalhe.
    ListItemDefaults.segmentedColors(containerColor = surfaceContainerHigh, leadingContentColor = onSurface)
}

/** Um item de uma lista em segmentos: o primeiro e o último têm os cantos de fora mais redondos. */
@Composable
fun ItemDeLista(
    aoTocar: () -> Unit, indice: Int, total: Int, modifier: Modifier = Modifier, enabled: Boolean = true,
    detalhe: (@Composable () -> Unit)? = null, inicio: (@Composable () -> Unit)? = null, fim: (@Composable () -> Unit)? = null,
    conteudo: @Composable () -> Unit,
) = SegmentedListItem(
    aoTocar, ListItemDefaults.segmentedShapes(indice, total), modifier.fillMaxWidth(), enabled,
    leadingContent = inicio, trailingContent = fim, supportingContent = detalhe, colors = coresDaLista(), content = conteudo,
)

/** Espera curta. Para o que pode demorar, use a barra ondulada. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Carregando(descricao: String = "Carregando") = Box(Modifier.fillMaxSize(), Alignment.Center) {
    LoadingIndicator(Modifier.semantics { contentDescription = descricao })
}

/** Campo de busca do Material 3: cheio, redondo e sem contorno. */
@Composable
fun CampoDeProcura(
    texto: String, mudar: (String) -> Unit, dica: String, modifier: Modifier = Modifier,
    opcoes: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), acoes: KeyboardActions = KeyboardActions.Default,
    fim: (@Composable () -> Unit)? = null, icone: Int = R.drawable.ed_search,
) = TextField(
    texto, mudar, modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
    placeholder = { Text(dica, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = { Icon(painterResource(icone), null) }, trailingIcon = fim,
    keyboardOptions = opcoes, keyboardActions = acoes,
    colors = MaterialTheme.colorScheme.caixaDeTexto.let { fundo ->
        TextFieldDefaults.colors(
            focusedContainerColor = fundo, unfocusedContainerColor = fundo,
            cursorColor = MaterialTheme.colorScheme.cursorSobre(fundo),
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedLeadingIconColor = MaterialTheme.colorScheme.onSurface, unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurface,
            focusedTrailingIconColor = MaterialTheme.colorScheme.onSurface, unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurface,
        )
    },
)

/** Barra do alto das telas internas. [sair] é o que o leitor de tela diz no botão de voltar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarraDoAlto(
    titulo: String, sair: String, voltar: () -> Unit, legenda: String? = null,
    acoes: @Composable RowScope.() -> Unit = {},
) = Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
    CartaoDeBotoes(Modifier.padding(MARGEM_DO_CARTAO).surgeNoVoo(), ALTURA_DA_BARRA) {
        BotaoIcone(voltar) { Icon(painterResource(R.drawable.ed_arrow_back), sair) }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (legenda != null) Text(legenda, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        acoes()
    }
}

/** Botões de decisão no pé de uma tela, em um cartão como o da barra do alto. */
@Composable
fun PeDeBotoes(conteudo: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth().padding(MARGEM_DO_CARTAO), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) { conteudo() }
    }

/**
 * Barra da nota: um cartão com os botões e, abaixo dele, fora do cartão, o título inteiro. Com a rolagem `exitUntilCollapsed`,
 * o título de baixo encolhe ao rolar e aparece dentro do cartão, em uma linha só. [tituloInteiro] desenha o de baixo, que na
 * edição é um campo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarraEmCartao(
    titulo: String, sair: String, voltar: () -> Unit, rolagem: TopAppBarScrollBehavior,
    acoes: @Composable RowScope.() -> Unit, tituloInteiro: @Composable () -> Unit,
) {
    val estado = rolagem.state
    val recolhido by remember(estado) { derivedStateOf { estado.collapsedFraction > 0.5f } }
    val voo = LocalVoo.current
    // Na frente do cartão da nota, porque o título passa por ele quando a nota sai de um cartão da lista.
    Column(Modifier.zIndex(if (voo?.origem == null) 0f else 1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
        CartaoDeBotoes(Modifier.padding(MARGEM_DO_CARTAO).surgeNoVoo(), ALTURA_DA_BARRA) {
            BotaoIcone(voltar) { Icon(painterResource(R.drawable.ed_arrow_back), sair) }
            Text(
                titulo,
                // Só um dos dois títulos existe para o leitor de tela.
                Modifier.weight(1f).padding(horizontal = 4.dp).graphicsLayer { alpha = ((estado.collapsedFraction - 0.5f) * 2).coerceIn(0f, 1f) }
                    .then(if (recolhido) Modifier else Modifier.clearAndSetSemantics {}),
                style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            acoes()
        }
        TituloQueRecolhe(
            rolagem, recolhido, Modifier.graphicsLayer { clip = voo?.origem == null },
            // Alinha com o texto da nota, que fica dentro do cartão.
            PaddingValues(start = MARGEM_DO_CARTAO + RECUO_DO_CARTAO, end = MARGEM_DO_CARTAO + RECUO_DO_CARTAO, top = 4.dp, bottom = 12.dp), tituloInteiro,
        )
    }
}

/** O título inteiro, que sobe e some por trás do cartão com a rolagem. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TituloQueRecolhe(rolagem: TopAppBarScrollBehavior, recolhido: Boolean, modifier: Modifier, margem: PaddingValues, titulo: @Composable () -> Unit) {
    val estado = rolagem.state
    Box(
        Modifier.fillMaxWidth().then(modifier)
            .layout { medida, limites ->
                val pronto = medida.measure(limites)
                val limite = -pronto.height.toFloat()
                if (estado.heightOffsetLimit != limite) estado.heightOffsetLimit = limite
                // O título pode ter ficado mais baixo do que já estava recolhido.
                if (estado.heightOffset < limite) estado.heightOffset = limite
                val sobe = estado.heightOffset.roundToInt()
                layout(pronto.width, pronto.height + sobe) { pronto.place(0, sobe) }
            }
            .graphicsLayer { alpha = (1 - estado.collapsedFraction * 2).coerceIn(0f, 1f) }
            .then(if (recolhido) Modifier.clearAndSetSemantics {} else Modifier)
            .padding(margem),
    ) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { titulo() } }
}

/**
 * Barra das abas da tela principal: com a lista no alto, só o título grande; ao rolar, o mesmo cartão das outras barras.
 * O fundo dela é o da tela, para a lista não aparecer em volta do cartão.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BarraDaAba(titulo: String, rolagem: TopAppBarScrollBehavior, acoes: @Composable RowScope.() -> Unit, tituloInteiro: @Composable () -> Unit) {
    val estado = rolagem.state
    val recolhido by remember(estado) { derivedStateOf { estado.collapsedFraction > 0.5f } }
    val cartao = MaterialTheme.colorScheme.surfaceContainer
    Column(Modifier.background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(
            Modifier.padding(MARGEM_DO_CARTAO).fillMaxWidth().clip(CircleShape).drawBehind { drawRect(cartao, alpha = ((estado.collapsedFraction - 0.5f) * 2).coerceIn(0f, 1f)) }
                .heightIn(min = ALTURA_DA_BARRA),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                titulo,
                // Só um dos dois títulos existe para o leitor de tela.
                Modifier.weight(1f).padding(horizontal = 16.dp).graphicsLayer { alpha = ((estado.collapsedFraction - 0.5f) * 2).coerceIn(0f, 1f) }
                    .then(if (recolhido) Modifier else Modifier.clearAndSetSemantics {}),
                style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            acoes()
        }
        TituloQueRecolhe(rolagem, recolhido, Modifier.clipToBounds(), PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            ProvideTextStyle(MaterialTheme.typography.displaySmall, tituloInteiro)
        }
    }
}

/** O título da nota tem a letra de um título `#` da leitura. */
@Composable
fun letraDoTitulo(): TextStyle = MaterialTheme.typography.headlineLargeEmphasized.copy(fontWeight = FontWeight.Bold)

/** A mesma do campo de busca das listas. */
private val ALTURA_DA_BARRA = 56.dp

/** Cartão baixo, de pontas redondas, para uma linha de botões. */
@Composable
internal fun CartaoDeBotoes(modifier: Modifier = Modifier, altura: Dp = 48.dp, conteudo: @Composable RowScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), CircleShape, MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.heightIn(min = altura), verticalAlignment = Alignment.CenterVertically, content = conteudo)
    }

/** A barra da tela principal, embaixo: o mesmo cartão das barras da nota, mais alto para caber ícone com nome. */
@Composable
fun BarraDeBaixo(modifier: Modifier = Modifier, conteudo: @Composable RowScope.() -> Unit) = CartaoDeBotoes(
    modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(MARGEM_DO_CARTAO),
    64.dp, conteudo,
)

/** Linha fina entre as partes de um cartão. A cor é a da letra dele, mais fraca. */
@Composable
fun Separador(modifier: Modifier = Modifier) = HorizontalDivider(modifier, color = LocalContentColor.current.copy(alpha = 0.3f))

/** Tudo menos o alto, que fica com a barra. */
@Composable
fun Modifier.semBordas() = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))

/** Tela inteira com barra do alto, para usar em uma [Camada] ou [Tela], que cuidam do voltar. Os painéis do editor não usam Dialog. [pe] fica fora da margem do conteúdo, como a barra. */
@Composable
fun PainelComLista(titulo: String, sair: String, fechar: () -> Unit, pe: @Composable () -> Unit = {}, conteudo: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.semBordas()) {
            BarraDoAlto(titulo, sair, fechar)
            Column(Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, top = 8.dp), content = conteudo)
            pe()
        }
    }
}

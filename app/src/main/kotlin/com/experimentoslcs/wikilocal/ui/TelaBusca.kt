package com.experimentoslcs.wikilocal.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.experimentoslcs.wikilocal.editorreader.BotaoDeBarra
import com.experimentoslcs.wikilocal.editorreader.origem
import com.experimentoslcs.wikilocal.editorreader.rememberOrigem
import com.experimentoslcs.wikilocal.editorreader.tituloDaOrigem
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.LocalTextStyle
import com.experimentoslcs.wikilocal.editorreader.Separador
import com.experimentoslcs.wikilocal.editorreader.destaqueEmTexto
import android.text.format.DateUtils
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ListItemDefaults
import com.experimentoslcs.wikilocal.editorreader.CampoDeProcura
import com.experimentoslcs.wikilocal.editorreader.ESPACO_DA_LISTA
import com.experimentoslcs.wikilocal.editorreader.ItemDeLista
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import com.experimentoslcs.wikilocal.editorreader.BotaoIcone
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.CorDaNota
import com.experimentoslcs.wikilocal.EstadoWiki
import com.experimentoslcs.wikilocal.Miniaturas
import com.experimentoslcs.wikilocal.Ordem
import com.experimentoslcs.wikilocal.R
import com.experimentoslcs.wikilocal.Visualizacao
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.Filtro
import com.experimentoslcs.wikilocal.editorreader.ItemDeMenu
import com.experimentoslcs.wikilocal.editorreader.Menu
import com.experimentoslcs.wikilocal.editorreader.R as REditor
import com.experimentoslcs.wikilocal.indexgraph.Achado
import com.experimentoslcs.wikilocal.indexgraph.Area
import com.experimentoslcs.wikilocal.indexgraph.Documento
import com.experimentoslcs.wikilocal.indexgraph.Modelos
import com.experimentoslcs.wikilocal.indexgraph.Origem

/** O primeiro já vem marcado, porque a Entrada tem a aba dela. */
private val CHIPS = listOf("Fora da entrada" to WikiViewModel.FORA_DA_ENTRADA, "Tudo" to "", "Receitas" to "tipo:receita", "Manuais" to "tipo:manual", "Com texto extraído" to "com-ocr")

private val FILTROS = listOf(
    "pasta:caixa-de-entrada" to "Só uma pasta: caixa-de-entrada ou lixeira",
    "tipo:receita" to "Só um tipo: receita ou manual",
    "tag:" to "Com a tag que você escrever",
    "\"\"" to "Frase exata, entre aspas",
    "-" to "Tira dos resultados o que vier depois do traço",
    "nota:" to "Procura só no que você escreveu",
    "ocr:" to "Procura só no texto extraído de fotos e PDFs",
    "arquivo:" to "Procura só dentro de tabelas, JSON e código",
    "garantia<" to "Garantia que vence antes da data (aaaa-mm-dd)",
    "com-anexo" to "Com arquivos", "sem-anexo" to "Sem arquivos", "com-video" to "Com vídeo",
    "conflito:sim" to "Com duas versões para resolver", "link-quebrado" to "Com link para algo que sumiu",
    "orfao" to "Sem ligação com nenhuma outra nota", "beco" to "Recebe links, mas não leva a nenhuma nota",
)

/** As notas da Entrada ou da Wiki, na visualização escolhida para a aba. */
@Composable
fun GradeDeNotas(naEntrada: Boolean, estado: EstadoWiki, modelo: WikiViewModel, margem: PaddingValues) {
    val visual = if (naEntrada) modelo.visualDaEntrada else modelo.visualDaWiki
    val emLista = visual == Visualizacao.LISTA
    val grade = rememberLazyStaggeredGridState()
    // Quem está no alto da lista continua nele quando ela muda de ordem ou ganha uma nota.
    val ordem = if (naEntrada) estado.entrada.map { it.caminho } else estado.achados.map { it.documento.caminho }
    val ordemVista = remember { arrayOf(ordem) }
    SideEffect {
        if (ordemVista[0] != ordem) {
            ordemVista[0] = ordem
            if (!grade.canScrollBackward) grade.requestScrollToItem(0)
        }
    }
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Fixed(if (emLista) 1 else 2), Modifier.fillMaxSize(), grade, contentPadding = margem,
        verticalItemSpacing = if (emLista) ESPACO_DA_LISTA else 8.dp, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (estado.extraindo > 0) item(key = "extraindo", span = StaggeredGridItemSpan.FullLine) {
            Box(Modifier.animateItem()) { Texto("Lendo o texto de ${estado.extraindo} ${if (estado.extraindo == 1) "arquivo" else "arquivos"}...") }
        }
        if (naEntrada) itensDaEntrada(estado, modelo, visual) else itensDaBusca(estado, modelo, visual)
    }
}

/** Fica no alto, à direita, e mostra o ícone da visualização em uso. */
@Composable
fun BotaoDeVisualizacao(atual: Visualizacao, mudar: (Visualizacao) -> Unit) = Box {
    var aberto by remember { mutableStateOf(false) }
    BotaoDeBarra(atual.icone, "Mudar a visualização") { aberto = true }
    Menu(aberto, { aberto = false }) {
        listOf(Visualizacao.entries.map { v -> ItemDeMenu(v.nome, v == atual, v.icone) { mudar(v) } })
    }
}

private fun LazyStaggeredGridScope.itensDaBusca(estado: EstadoWiki, modelo: WikiViewModel, visual: Visualizacao) {
    item(key = "busca", span = StaggeredGridItemSpan.FullLine) { Box(Modifier.animateItem()) { CampoDeBusca(estado, modelo) } }
    val achados = estado.achados
    if (achados.isEmpty() && !estado.lendo) item(span = StaggeredGridItemSpan.FullLine) {
        Texto(
            if (estado.catalogo.documentos.isEmpty()) "Nada aqui ainda. Toque em + para escrever a primeira nota."
            else if (modelo.chip == WikiViewModel.FORA_DA_ENTRADA) "Nada encontrado fora da Entrada. Toque em Tudo para procurar nela também."
            else "Nada encontrado. Confira os filtros ou tente outra palavra.",
        )
    }
    itemsIndexed(achados, key = { _, it -> it.documento.caminho.texto }) { i, achado -> Nota(visual, achado, i, achados.size, estado, modelo, Modifier.animateItem()) }
}

/** O que ainda espera ser organizado. */
private fun LazyStaggeredGridScope.itensDaEntrada(estado: EstadoWiki, modelo: WikiViewModel, visual: Visualizacao) {
    val documentos = estado.entrada
    if (documentos.isEmpty() && !estado.lendo) item(span = StaggeredGridItemSpan.FullLine) {
        Texto("Nada para organizar. O que você criar ou compartilhar com o app chega aqui.")
    }
    itemsIndexed(documentos, key = { _, it -> it.caminho.texto }) { i, documento ->
        Nota(visual, Achado(documento, null), i, documentos.size, estado, modelo, Modifier.animateItem(), chegada(documento))
    }
}

@Composable
private fun Nota(
    visual: Visualizacao, achado: Achado, indice: Int, total: Int, estado: EstadoWiki, modelo: WikiViewModel, modifier: Modifier,
    detalhe: String = resumo(achado.documento),
) = when (visual) {
    Visualizacao.LISTA -> ItemAchado(achado, indice, total, estado, modelo, detalhe, modifier)
    Visualizacao.CARTOES -> CartaoDeNota(achado, mesmaAltura = true, estado, modelo, detalhe, modifier)
    Visualizacao.MURAL -> CartaoDeNota(achado, mesmaAltura = false, estado, modelo, detalhe, modifier)
}

@Composable
private fun CampoDeBusca(estado: EstadoWiki, modelo: WikiViewModel) = Column {
    var filtros by rememberSaveable { mutableStateOf(false) }
    val foco = LocalFocusManager.current
    val busca = modelo.busca
    var ordenando by remember { mutableStateOf(false) }
    val pedidoDeFoco = remember { FocusRequester() }
    LaunchedEffect(modelo.focarBusca) {
        if (modelo.focarBusca) {
            pedidoDeFoco.requestFocus()
            modelo.focarBusca = false
        }
    }
    CampoDeProcura(
        busca, { modelo.busca = it }, "Buscar nas notas", Modifier.focusRequester(pedidoDeFoco),
        KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false), KeyboardActions { foco.clearFocus() },
        fim = {
            Row(Modifier.padding(end = 4.dp)) {
                if (busca.isNotBlank() && busca.trim() !in estado.buscas) BotaoDeBarra(R.drawable.ic_bookmark_add, "Guardar esta busca") { modelo.guardarBusca(busca) }
                if (busca.isNotEmpty()) BotaoDeBarra(REditor.drawable.ed_close, "Limpar busca") { modelo.busca = "" }
                else BotaoDeBarra(R.drawable.ic_filter_list, "Filtros de busca") { filtros = true }
            }
        },
    )
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            CHIPS.forEach { (nome, filtro) -> Filtro(nome, modelo.chip == filtro) { modelo.chip = filtro } }
            estado.buscas.forEach { guardada ->
                InputChip(
                    busca.trim() == guardada, { modelo.busca = guardada }, { Text(guardada) }, InputChipDefaults.shapes(), colors = InputChipDefaults.inputChipColors(trailingIconColor = MaterialTheme.colorScheme.onSurface),
                    trailingIcon = {
                        BotaoIcone({ modelo.esquecerBusca(guardada) }, Modifier.size(24.dp)) {
                            Icon(painterResource(REditor.drawable.ed_close), "Esquecer a busca $guardada", Modifier.size(18.dp))
                        }
                    },
                )
            }
        }
        // Fica fora da rolagem porque muda a ordem da lista, e não o que aparece nela.
        Box {
            BotaoDeBarra(R.drawable.ic_sort, "Ordem da lista") { ordenando = true }
            Menu(ordenando, { ordenando = false }) {
                listOf(Ordem.entries.map { ordem -> ItemDeMenu(ordem.nome, modelo.ordem == ordem) { modelo.ordenarPor(ordem) } })
            }
        }
    }
    if (filtros) FolhaDeCaptura("Filtros de busca", { filtros = false }) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(ESPACO_DA_LISTA)) {
            FILTROS.forEachIndexed { i, (filtro, explicacao) ->
                ItemDeLista({ modelo.busca = filtro; filtros = false }, i, FILTROS.size, detalhe = { Text(explicacao) }) { Text(filtro) }
            }
        }
    }
}

@Composable
private fun ItemAchado(achado: Achado, indice: Int, total: Int, estado: EstadoWiki, modelo: WikiViewModel, detalhe: String, modifier: Modifier) =
    ComCorDaNota(achado.documento, estado) { propria -> Item(achado, propria, indice, total, estado, modelo, detalhe, modifier) }

@Composable
private fun Item(achado: Achado, propria: CorDaNota?, indice: Int, total: Int, estado: EstadoWiki, modelo: WikiViewModel, detalhe: String, modifier: Modifier) {
    val documento = achado.documento
    val vibrar = LocalHapticFeedback.current
    val marcar = { modelo.marcar(documento.caminho) }
    val capa = documento.arquivos.firstOrNull(Miniaturas::existePara)
    val fixada = documento.id?.texto in estado.fixadas
    val origem = rememberOrigem(documento.nota?.texto)
    val cores = MaterialTheme.colorScheme
    val contorno = propria?.pedeBorda(Aparencia.tema) == true
    // O contorno não acompanha a mudança de forma ao toque, então ela não acontece.
    val formas = ListItemDefaults.segmentedShapes(indice, total).let { if (contorno) it.copy(pressedShape = it.shape, focusedShape = it.shape, hoveredShape = it.shape) else it }
    val fundo = if (propria != null) cores.surfaceContainer else cores.surfaceContainerHigh
    SegmentedListItem(
        selected = documento.caminho in estado.selecao,
        onClick = { if (estado.selecao.isEmpty()) { origem?.tocar(); modelo.abrir(documento) } else marcar() },
        shapes = formas, modifier = modifier.fillMaxWidth().origem(origem, formas.shape, fundo)
            .then(if (contorno) Modifier.border(CONTORNO_DA_INVERTIDA, cores.background, formas.shape) else Modifier),
        colors = ListItemDefaults.segmentedColors(containerColor = fundo),
        onLongClickLabel = "Selecionar",
        onLongClick = { vibrar.performHapticFeedback(HapticFeedbackType.LongPress); marcar() },
        trailingContent = if (!fixada && capa == null) null else { {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (fixada) Icon(painterResource(R.drawable.ic_push_pin), "Fixada", Modifier.size(20.dp), MaterialTheme.colorScheme.onSurface)
                if (capa != null) Miniatura(if (documento.temPasta) documento.caminho / capa else documento.caminho, documento.modificadoEmMs, modelo, origem = origem)
            }
        } },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (achado.trecho.isNotEmpty()) {
                    Separador(Modifier.padding(vertical = 4.dp))
                    OndeAchou(achado)
                    Text(destacar(achado), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (detalhe.isNotEmpty()) {
                    Separador(Modifier.padding(vertical = 4.dp))
                    Text(detalhe)
                }
                val garantia = if (documento.tipo == Modelos.MANUAL.tipo) avisoDeGarantia(documento.campos["garantia_ate"]) else null
                if (garantia?.second == true) Text(garantia.first, color = MaterialTheme.colorScheme.error)
            }
        },
    ) { Text(documento.titulo, Modifier.tituloDaOrigem(origem, LocalTextStyle.current), maxLines = 2, overflow = TextOverflow.Ellipsis) }
}

/** Diz quando o trecho não veio do que a pessoa escreveu. */
@Composable
fun OndeAchou(achado: Achado) {
    val onde = when (achado.origem) {
        Origem.EXTRAIDO -> "No texto extraído"
        Origem.CONTEUDO -> "Dentro de um arquivo"
        else -> return
    }
    Text(onde, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
}

/** Na Entrada, dizer a área em cada linha seria repetir o título da tela; a data ajuda mais. */
private fun chegada(documento: Documento) = (listOfNotNull(quando(documento)) + oQueTem(documento)).joinToString("  ")

private fun quando(documento: Documento) = documento.modificadoEmMs.takeIf { it > 0 }?.let { DateUtils.getRelativeTimeSpanString(it).toString() }

private fun oQueTem(documento: Documento): List<String> {
    val arquivos = when (val quantos = documento.arquivos.size) { 0 -> null; 1 -> "1 arquivo"; else -> "$quantos arquivos" }
    return listOfNotNull(documento.tipo?.let { Modelos.doTipo(it)?.nome ?: it }, arquivos) + documento.tags.map { "#$it" }
}

/** Só o que diferencia uma nota da outra. Sem nada disso, a data. */
fun resumo(documento: Documento): String {
    val area = when (documento.area) {
        Area.CAIXA_DE_ENTRADA -> "Caixa de entrada"
        Area.ITENS, Area.NOTAS -> null
        Area.LIXEIRA -> "Lixeira"
    }
    return (listOfNotNull(area) + oQueTem(documento)).ifEmpty { listOfNotNull(quando(documento)) }.joinToString("  ")
}

@Composable
fun destacar(achado: Achado): AnnotatedString {
    val estilo = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.destaqueEmTexto)
    return buildAnnotatedString {
        append(achado.trecho)
        if (!achado.destaque.isEmpty()) addStyle(estilo, achado.destaque.first, achado.destaque.last + 1)
    }
}

@Composable
fun Texto(texto: String) = Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

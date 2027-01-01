package com.notas.offline.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notas.offline.R
import com.notas.offline.editorreader.Botao
import com.notas.offline.editorreader.BotaoIcone
import com.notas.offline.editorreader.BotaoIconeTonal
import com.notas.offline.editorreader.BotaoTexto
import com.notas.offline.editorreader.CampoDeTexto
import com.notas.offline.editorreader.Filtro
import com.notas.offline.editorreader.LocalRiscarMarcados
import com.notas.offline.editorreader.MARGEM_DO_CARTAO
import com.notas.offline.editorreader.R as REditor
import com.notas.offline.editorreader.Separador
import com.notas.offline.editorreader.caixaDeTexto
import com.notas.offline.editorreader.cursorSobre
import com.notas.offline.editorreader.molaFirme
import com.notas.offline.editorreader.saiDoCartaoDaLista
import com.notas.offline.indexgraph.Comodo
import com.notas.offline.indexgraph.Enxoval
import com.notas.offline.indexgraph.ItemDoEnxoval
import com.notas.offline.indexgraph.Nivel
import com.notas.offline.indexgraph.NomeArquivo
import com.notas.offline.indexgraph.Soma
import com.notas.offline.indexgraph.emOrdem
import com.notas.offline.indexgraph.somar
import java.io.Serializable

/** Grava o texto novo. Com um aviso, dá para desfazer. O último valor diz que só uma marca mudou. */
typealias MudarEnxoval = (corpo: String, aviso: String?, soMarca: Boolean) -> Unit

/** O que a folha de baixo edita. [linha] é a do cômodo ou a do item no texto. */
data class FolhaDoEnxoval(val tipo: Tipo, val linha: Int = -1) : Serializable {
    enum class Tipo { NOVO_COMODO, COMODO, NOVO_ITEM, ITEM }
}

/** A leitura de uma nota do tipo enxoval. Com [mudar] nulo, só mostra. */
@Composable
fun TelaEnxoval(corpo: String, mudar: MudarEnxoval?, abrirFolha: (FolhaDoEnxoval) -> Unit, folga: Dp, rodape: (@Composable () -> Unit)?) {
    val enxoval = remember(corpo) { Enxoval.ler(corpo) }
    var comprados by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var nivel by rememberSaveable { mutableStateOf<Nivel?>(null) }
    val filtrando = comprados != null || nivel != null
    val visiveis = enxoval.comodos.map { c -> c to c.itens.filter { (comprados == null || it.comprado == comprados) && (nivel == null || it.nivel == nivel) }.emOrdem() }
        .filter { !filtrando || it.second.isNotEmpty() }
    LazyColumn(
        Modifier.fillMaxSize().saiDoCartaoDaLista(),
        contentPadding = PaddingValues(start = MARGEM_DO_CARTAO, end = MARGEM_DO_CARTAO, bottom = folga), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "totais") { Totais(enxoval.itens) }
        item(key = "filtros") {
            ForaDoCartao {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    Filtro("Todos", !filtrando) { comprados = null; nivel = null }
                    Filtro("A comprar", comprados == false) { comprados = if (comprados == false) null else false }
                    Filtro("Comprados", comprados == true) { comprados = if (comprados == true) null else true }
                    Nivel.entries.forEach { Filtro(it.nome, nivel == it) { nivel = if (nivel == it) null else it } }
                }
            }
        }
        items(visiveis, key = { it.first.linha }) { (comodo, itens) ->
            // Com um filtro, um cômodo recolhido esconderia o que se procura.
            CartaoDoComodo(comodo, itens, filtrando || !comodo.fechado, enxoval, mudar, abrirFolha, podeRecolher = !filtrando)
        }
        if (visiveis.isEmpty() || enxoval.temOutroTexto) item(key = "aviso") {
            ForaDoCartao {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    if (visiveis.isEmpty()) Texto(if (filtrando) "Nenhum item com este filtro." else "Ainda não há cômodos. Toque em Cômodo para criar o primeiro.")
                    if (enxoval.temOutroTexto) Texto("Esta nota tem mais texto, que não aparece aqui. Para ver, escolha Editar título e texto no menu.")
                }
            }
        }
        rodape?.let { item(key = "rodape") { ForaDoCartao { Box(Modifier.padding(top = 16.dp)) { it() } } } }
    }
}

/** Em uma nota com cor própria, a letra do cartão pode não servir para o fundo da tela. */
@Composable
private fun ForaDoCartao(conteudo: @Composable () -> Unit) = MaterialTheme.colorScheme.run {
    ComCores(if (onBackground == onSurface) this else copy(onSurfaceVariant = onBackground, outlineVariant = onBackground.copy(alpha = 0.45f))) {
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides onBackground, conteudo)
    }
}

@Composable
private fun Cartao(conteudo: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface) { conteudo() }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Totais(itens: List<ItemDoEnxoval>) = Cartao {
    val soma = itens.somar()
    val parte by animateFloatAsState(if (soma.gasto == 0L) 0f else (soma.gasto.toDouble() / (soma.gasto + soma.falta)).toFloat(), molaFirme(), label = "gasto")
    val letra = MaterialTheme.typography
    val suave = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) {
            Column {
                Text("Falta", style = letra.bodyMedium, color = suave)
                Text(Enxoval.emReais(soma.falta), style = letra.headlineLargeEmphasized, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Gasto", style = letra.bodyMedium, color = suave)
                Text(Enxoval.emReais(soma.gasto), style = letra.titleLarge)
            }
        }
        LinearWavyProgressIndicator({ parte.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Nivel.entries.chunked(2).forEachIndexed { linha, par ->
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(4.dp)) {
                    par.forEachIndexed { coluna, nivel -> TotalDoNivel(nivel, itens.filter { it.nivel == nivel }.somar(), linha * 2 + coluna, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

/** Os quatro juntos formam um bloco: só os cantos de fora são mais redondos. */
@Composable
private fun TotalDoNivel(nivel: Nivel, soma: Soma, canto: Int, modifier: Modifier) {
    fun raio(i: Int) = if (i == canto) 16.dp else 4.dp
    Surface(modifier, RoundedCornerShape(raio(0), raio(1), raio(3), raio(2)), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(nivel.nome, style = MaterialTheme.typography.bodyMedium)
            Text(Enxoval.emReais(soma.falta), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            // Ao lado do outro, não caberia quando os dois são grandes.
            Text("gasto ${Enxoval.emReais(soma.gasto)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CartaoDoComodo(
    comodo: Comodo, itens: List<ItemDoEnxoval>, aberto: Boolean, enxoval: Enxoval, mudar: MudarEnxoval?, abrirFolha: (FolhaDoEnxoval) -> Unit, podeRecolher: Boolean,
) = Cartao {
    var tocado by rememberSaveable { mutableStateOf(-1) }
    val giro by animateFloatAsState(if (aberto) 180f else 0f, molaFirme(), label = "seta")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                    .clickable(mudar != null, "Renomear ou excluir o cômodo", Role.Button) { abrirFolha(FolhaDoEnxoval(FolhaDoEnxoval.Tipo.COMODO, comodo.linha)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(Modifier.size(40.dp), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) {
                    Box(contentAlignment = Alignment.Center) { Icon(painterResource(iconeDoComodo(comodo.nome)), null) }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(comodo.nome, style = MaterialTheme.typography.titleMediumEmphasized, fontWeight = FontWeight.Bold)
                    // Se não couber em uma linha, a quebra é entre os dois valores.
                    val soma = comodo.itens.somar()
                    Text("falta ${Enxoval.emReais(soma.falta)} ·".replace(' ', '\u00A0') + " " + "gasto ${Enxoval.emReais(soma.gasto)}".replace(' ', '\u00A0'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (mudar != null) BotaoIconeTonal({ abrirFolha(FolhaDoEnxoval(FolhaDoEnxoval.Tipo.NOVO_ITEM, comodo.linha)) }) {
                Icon(painterResource(R.drawable.ic_add), "Adicionar item em ${comodo.nome}")
            }
            BotaoIcone({ mudar?.invoke(enxoval.alternar(comodo), null, true) }, enabled = mudar != null && podeRecolher && comodo.itens.isNotEmpty()) {
                Icon(painterResource(REditor.drawable.ed_keyboard_arrow_down), if (aberto) "Recolher ${comodo.nome}" else "Abrir ${comodo.nome}", Modifier.graphicsLayer { rotationZ = giro })
            }
        }
        AnimatedVisibility(aberto && itens.isNotEmpty()) {
            // Um item marcado desliza até o fim da lista.
            LookaheadScope {
                Column(Modifier.padding(top = 12.dp)) {
                    itens.forEach { item ->
                        key(item.linha) {
                            Column(Modifier.animateBounds(this@LookaheadScope)) {
                                Separador()
                                LinhaDoItem(
                                    item, tocado == item.linha, { tocado = if (tocado == item.linha) -1 else item.linha },
                                    mudar?.let { { it(enxoval.marcar(item), null, true) } }, mudar?.let { { abrirFolha(FolhaDoEnxoval(FolhaDoEnxoval.Tipo.ITEM, item.linha)) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaDoItem(item: ItemDoEnxoval, aberto: Boolean, tocar: () -> Unit, marcar: (() -> Unit)?, editar: (() -> Unit)?) {
    val cores = MaterialTheme.colorScheme
    val letra = MaterialTheme.typography
    val cor by animateColorAsState(if (item.comprado) cores.onSurfaceVariant.copy(alpha = 0.6f) else cores.onSurface, molaFirme(), label = "comprado")
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = if (aberto) "Esconder detalhes" else "Ver detalhes", onClick = tocar)) {
        Row(Modifier.heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // O desenho começa na linha do separador; a área de toque continua com 48 dp.
            Checkbox(item.comprado, marcar?.let { { _ -> it() } }, Modifier.offset(x = (-6).dp).size(32.dp).semantics { contentDescription = "${item.nome}, comprado" }, enabled = marcar != null)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(item.nome, style = letra.bodyLarge, color = cor, textDecoration = if (item.comprado && LocalRiscarMarcados.current) TextDecoration.LineThrough else null)
                Text(item.nivel.nome + if (item.quantidade > 1) " · ${item.quantidade} un." else "", style = letra.bodySmall, color = cores.onSurfaceVariant)
            }
            Text(item.total?.let { Enxoval.emReais(it) } ?: "sem preço", style = if (item.total == null) letra.bodySmall else letra.bodyLarge, color = if (item.total == null) cores.onSurfaceVariant else cor)
        }
        AnimatedVisibility(aberto) {
            Column(Modifier.padding(start = 40.dp, bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
                if (item.descricao.isNotEmpty()) Text(item.descricao, style = letra.bodyMedium)
                item.preco?.let { Text("Preço unitário: ${Enxoval.emReais(it, comCentavos = true)}", style = letra.bodyMedium) }
                // A letra fica na linha do texto.
                if (editar != null) BotaoTexto(editar, Modifier.graphicsLayer { translationX = -16.dp.toPx() }) { Text("Editar item") }
                else Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** Pelo nome do cômodo; uma casa quando ele não diz nada. */
@DrawableRes
internal fun iconeDoComodo(nome: String): Int {
    val partes = NomeArquivo.slug(nome).split('-')
    fun tem(vararg comecos: String) = partes.any { p -> comecos.any { p.startsWith(it) } }
    return when {
        tem("cozinha", "copa") -> R.drawable.ic_soup_kitchen
        tem("bebe", "berc") -> R.drawable.ic_crib
        tem("lavander", "servico") -> R.drawable.ic_lavadora
        tem("banh", "lavabo") -> R.drawable.ic_bathtub
        tem("escritor", "estud", "home", "trabalh") -> R.drawable.ic_desk
        tem("jantar") -> R.drawable.ic_dining
        tem("quarto", "suite", "dormitor") -> R.drawable.ic_bed
        tem("sala", "estar") -> R.drawable.ic_chair
        tem("varanda", "sacada", "churrasq", "terraco") -> R.drawable.ic_deck
        tem("jardim", "quintal") -> R.drawable.ic_yard
        tem("garage") -> R.drawable.ic_garage
        else -> R.drawable.ic_home
    }
}

// --- Folhas ---

/** Uma folha para um cômodo ou item que não existe mais no texto não aparece. */
@Composable
fun FolhaAberta(folha: FolhaDoEnxoval, corpo: String, fechar: () -> Unit, mudar: MudarEnxoval) {
    val enxoval = remember(corpo) { Enxoval.ler(corpo) }
    val comodo = enxoval.comodos.firstOrNull { folha.linha in it.linha until it.fim }
    fun gravar(novo: String, aviso: String? = null) { fechar(); mudar(novo, aviso, false) }
    when (folha.tipo) {
        FolhaDoEnxoval.Tipo.NOVO_COMODO -> FolhaDoComodo("Novo cômodo", "", fechar, null) { gravar(Enxoval.comComodo(corpo, it)) }
        FolhaDoEnxoval.Tipo.COMODO -> if (comodo != null) FolhaDoComodo("Editar cômodo", comodo.nome, fechar, { gravar(enxoval.semComodo(comodo), "${comodo.nome} saiu do enxoval.") }) { gravar(enxoval.renomear(comodo, it)) }
        FolhaDoEnxoval.Tipo.NOVO_ITEM -> if (comodo != null) FolhaDoItem(null, comodo.nome, fechar, null) { gravar(enxoval.comItem(comodo, it)) }
        FolhaDoEnxoval.Tipo.ITEM -> comodo?.itens?.firstOrNull { it.linha == folha.linha }?.let { item ->
            FolhaDoItem(item, comodo.nome, fechar, { gravar(enxoval.semItem(item), "${item.nome} saiu do enxoval.") }) { gravar(enxoval.trocarItem(item, it)) }
        }
    }
}

@Composable
private fun BotoesDaFolha(nome: String, pode: Boolean, fechar: () -> Unit, excluir: (() -> Unit)?, confirmar: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (excluir != null) BotaoTexto(excluir) { Text("Excluir") }
        Spacer(Modifier.weight(1f))
        BotaoTexto(fechar) { Text("Cancelar") }
        Botao(confirmar, enabled = pode) { Text(nome) }
    }

private val FRASES = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)

@Composable
private fun FolhaDoComodo(titulo: String, antes: String, fechar: () -> Unit, excluir: (() -> Unit)?, confirmar: (String) -> Unit) = FolhaDeCaptura(titulo, fechar) {
    var nome by rememberSaveable { mutableStateOf(antes) }
    Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
        CampoDeTexto(nome, { nome = it }, "Nome do cômodo", Modifier.fillMaxWidth(), opcoes = FRASES.copy(imeAction = ImeAction.Done))
        BotoesDaFolha(if (excluir == null) "Adicionar" else "Salvar", nome.isNotBlank() && nome.trim() != antes, fechar, excluir) { confirmar(nome) }
    }
}

@Composable
private fun FolhaDoItem(antes: ItemDoEnxoval?, comodo: String, fechar: () -> Unit, excluir: (() -> Unit)?, confirmar: (ItemDoEnxoval) -> Unit) =
    FolhaDeCaptura(if (antes == null) "Novo item" else "Editar item", fechar) {
        var nome by rememberSaveable { mutableStateOf(antes?.nome.orEmpty()) }
        var descricao by rememberSaveable { mutableStateOf(antes?.descricao.orEmpty()) }
        var quantas by rememberSaveable { mutableStateOf((antes?.quantidade ?: 1).toString()) }
        var valor by rememberSaveable { mutableStateOf(antes?.preco?.let { Enxoval.emReais(it, comCentavos = true).removePrefix("R$ ") }.orEmpty()) }
        var nivel by rememberSaveable { mutableStateOf(antes?.nivel ?: Nivel.NORMAL) }
        val quantidade = quantas.toIntOrNull()?.takeIf { it > 0 }
        val preco = Enxoval.lerPreco(valor)
        val precoErrado = valor.isNotBlank() && preco == null
        Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
            Texto(comodo)
            CampoDeTexto(nome, { nome = it }, "Nome", Modifier.fillMaxWidth(), opcoes = FRASES)
            CampoDeTexto(descricao, { descricao = it }, "Descrição (opcional)", Modifier.fillMaxWidth(), opcoes = FRASES)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoDeQuantidade(quantas, quantidade, Modifier.weight(1f)) { quantas = it }
                CampoDeTexto(
                    valor, { novo -> valor = novo.filter { it.isDigit() || it == ',' || it == '.' }.take(14) }, "Preço unitário", Modifier.weight(1f), erro = precoErrado,
                    opcoes = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Preço total", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (precoErrado) "Confira o preço" else Enxoval.emReais((preco ?: 0) * (quantidade ?: 1), comCentavos = true),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                )
            }
            Column {
                Text("Nível", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Nivel.entries.forEach { Filtro(it.nome, nivel == it) { nivel = it } } }
            }
            BotoesDaFolha(if (antes == null) "Adicionar" else "Salvar", nome.isNotBlank() && quantidade != null && !precoErrado, fechar, excluir) {
                confirmar((antes ?: ItemDoEnxoval("")).copy(nome = nome, descricao = descricao, quantidade = quantidade!!, preco = preco, nivel = nivel))
            }
        }
    }

/** Do tamanho de uma caixa de texto, com os botões de menos e mais dentro. O número também pode ser digitado. */
@Composable
private fun CampoDeQuantidade(texto: String, valor: Int?, modifier: Modifier, mudar: (String) -> Unit) {
    val fundo = MaterialTheme.colorScheme.caixaDeTexto
    val maximo = "9".repeat(Enxoval.DIGITOS).toInt()
    Surface(modifier, CircleShape, fundo, MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            BotaoIcone({ mudar(((valor ?: 2) - 1).toString()) }, enabled = valor == null || valor > 1) { Icon(painterResource(R.drawable.ic_remove), "Menos um") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Quantidade", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                BasicTextField(
                    texto, { novo -> mudar(novo.filter(Char::isDigit).take(Enxoval.DIGITOS)) }, Modifier.fillMaxWidth().semantics { contentDescription = "Quantidade" }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), cursorBrush = SolidColor(MaterialTheme.colorScheme.cursorSobre(fundo)),
                )
            }
            BotaoIcone({ mudar(((valor ?: 0) + 1).toString()) }, enabled = valor == null || valor < maximo) { Icon(painterResource(R.drawable.ic_add), "Mais um") }
        }
    }
}

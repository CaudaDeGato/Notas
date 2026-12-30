package com.experimentoslcs.wikilocal.editorreader

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Uma linha do menu. [marcado] só tem valor nos menus em que se escolhe uma opção entre várias.
 * Com [icone], a marca da opção escolhida vai para o fim da linha.
 */
class ItemDeMenu(val nome: String, val marcado: Boolean? = null, @param:DrawableRes val icone: Int? = null, val aoTocar: () -> Unit)

/**
 * Menu suspenso do Material 3 Expressive. Os [grupos] ficam separados por um vão, e grupos vazios somem.
 * Um menu que não cabe na tela rola, e aí vira um bloco só, com divisórias no lugar dos vãos.
 */
@Composable
fun Menu(aberto: Boolean, fechar: () -> Unit, grupos: () -> List<List<ItemDeMenu>>) = DropdownMenuPopup(aberto, fechar) {
    val visiveis = grupos().filter { it.isNotEmpty() }
    val densidade = LocalDensity.current
    val alturaDaTela = with(densidade) { LocalWindowInfo.current.containerSize.height.toDp() }
    val alturaDoMenu = 48.dp * densidade.fontScale.coerceAtLeast(1f) * visiveis.sumOf { it.size } + 16.dp * visiveis.size
    if (alturaDoMenu > alturaDaTela - 96.dp) {
        DropdownMenuGroup(MenuDefaults.groupShape(0, 1)) {
            Column(Modifier.heightIn(max = alturaDaTela * 0.7f).verticalScroll(rememberScrollState())) {
                visiveis.forEachIndexed { i, itens ->
                    if (i > 0) HorizontalDivider(Modifier.padding(MenuDefaults.HorizontalDividerPadding))
                    Itens(itens, fechar)
                }
            }
        }
    } else visiveis.forEachIndexed { i, itens ->
        if (i > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(MenuDefaults.groupShape(i, visiveis.size)) { Itens(itens, fechar) }
    }
}

/** Os símbolos difíceis de achar no teclado, com o nome que o leitor de tela diz. */
private val SIMBOLOS = listOf(
    "²" to "ao quadrado", "³" to "ao cubo", "°" to "grau", "º" to "ordinal masculino", "ª" to "ordinal feminino", "№" to "número",
    "½" to "um meio", "⅓" to "um terço", "⅔" to "dois terços", "¼" to "um quarto", "¾" to "três quartos", "‰" to "por mil",
    "×" to "vezes", "÷" to "dividido por", "±" to "mais ou menos", "≈" to "aproximadamente", "≠" to "diferente de", "∞" to "infinito",
    "≤" to "menor ou igual", "≥" to "maior ou igual", "√" to "raiz quadrada", "µ" to "micro", "π" to "pi", "Ω" to "ohm",
    "→" to "seta para a direita", "←" to "seta para a esquerda", "↑" to "seta para cima", "↓" to "seta para baixo", "↔" to "seta dupla", "•" to "ponto",
    "–" to "meia-risca", "—" to "travessão", "…" to "reticências", "“" to "abrir aspas", "”" to "fechar aspas", "§" to "parágrafo",
    "€" to "euro", "£" to "libra", "©" to "direitos autorais", "®" to "marca registrada", "™" to "marca comercial", "✓" to "certo",
)

@Composable
internal fun MenuDeSimbolos(aberto: Boolean, fechar: () -> Unit, escolher: (String) -> Unit) = DropdownMenuPopup(aberto, fechar) {
    DropdownMenuGroup(MenuDefaults.groupShape(0, 1)) {
        Column(Modifier.heightIn(max = 336.dp).verticalScroll(rememberScrollState())) {
            SIMBOLOS.chunked(6).forEach { linha ->
                Row {
                    linha.forEach { (simbolo, nome) ->
                        BotaoIcone({ fechar(); escolher(simbolo) }, Modifier.semantics { contentDescription = nome }) {
                            Text(simbolo, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Itens(itens: List<ItemDeMenu>, fechar: () -> Unit) = itens.forEachIndexed { i, item ->
    val formas = MenuDefaults.itemShape(i, itens.size)
    val tocar = { fechar(); item.aoTocar() }
    val icone: (@Composable () -> Unit)? = item.icone?.let { { Icon(painterResource(it), null) } }
    val marca = @Composable { Icon(painterResource(R.drawable.ed_check), null) }
    if (item.marcado == null) DropdownMenuItem(tocar, { Text(item.nome) }, formas.shape, leadingIcon = icone, colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurface))
    else SelectableDropdownMenuItem(
        item.marcado, tocar, { Text(item.nome) }, formas,
        leadingIcon = icone, selectedLeadingIcon = icone ?: marca, trailingContent = if (icone != null && item.marcado) marca else null,
        // A mesma cor dos filtros e das abas em uso; a original é a terciária.
        colors = MaterialTheme.colorScheme.run {
            MenuDefaults.selectableItemColors(
                leadingIconColor = onSurface,
                selectedContainerColor = secondaryContainer, selectedTextColor = onSecondaryContainer,
                selectedLeadingIconColor = onSecondaryContainer, selectedTrailingContentColor = onSecondaryContainer,
            )
        },
    )
}

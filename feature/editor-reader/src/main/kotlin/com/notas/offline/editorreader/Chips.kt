package com.notas.offline.editorreader

import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.annotation.DrawableRes
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Filtro do Material 3 Expressive: a forma muda ao marcar, e o marcado ganha um sinal além da cor. */
@Composable
fun Filtro(nome: String, marcado: Boolean, modifier: Modifier = Modifier, aoTocar: () -> Unit) = FilterChip(
    marcado, aoTocar, { Text(nome) }, FilterChipDefaults.shapes(), modifier,
    leadingIcon = if (marcado) { { Icon(painterResource(R.drawable.ed_check), null, Modifier.size(FilterChipDefaults.IconSize)) } } else null,
)

/**
 * Escolha de uma entre poucas opções fixas: botões conectados, no lugar dos antigos botões segmentados. Com [preencher], eles
 * dividem a largura por igual, e a letra diminui se o nome não couber. [naJanela] dá às outras opções uma cor que aparece nela.
 */
@Composable
fun <T> Escolha(opcoes: List<Pair<T, String>>, escolhida: T, modifier: Modifier = Modifier, preencher: Boolean = false, naJanela: Boolean = false, aoEscolher: (T) -> Unit) =
    Row(modifier.selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        opcoes.forEachIndexed { i, (valor, nome) ->
            ToggleButton(
                valor == escolhida, { aoEscolher(valor) }, (if (preencher) Modifier.weight(1f) else Modifier).semantics { role = Role.RadioButton },
                contentPadding = if (preencher) PaddingValues(horizontal = 8.dp) else ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight),
                shapes = formaNaLinha(i, opcoes.size),
                colors = if (naJanela) ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.caixaDeTexto) else ToggleButtonDefaults.colors(),
            ) {
                if (preencher) Text(nome, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, 14.sp)) else Text(nome)
            }
        }
    }

/** Uma ação de [BotoesLigados]. */
class AcaoLigada(@param:DrawableRes val icone: Int, val nome: String, val aoTocar: () -> Unit)

/** Botões conectados que fazem algo, em vez de escolher. Dividem a largura por igual, e só o primeiro tem a cor cheia. */
@Composable
fun BotoesLigados(acoes: List<AcaoLigada>, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        acoes.forEachIndexed { i, acao ->
            val formas = formaNaLinha(i, acoes.size)
            Button(
                acao.aoTocar, ButtonShapes(formas.shape, formas.pressedShape), Modifier.weight(1f).heightIn(min = 48.dp),
                colors = if (i == 0) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(painterResource(acao.icone), null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(acao.nome, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, 14.sp))
            }
        }
    }

/** Só as pontas da linha são redondas. Um botão sozinho nela é redondo dos dois lados. */
@Composable
private fun formaNaLinha(indice: Int, total: Int): ToggleButtonShapes = when {
    total == 1 -> ButtonGroupDefaults.connectedMiddleButtonShapes().let { ToggleButtonShapes(CircleShape, it.pressedShape, it.checkedShape) }
    indice == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    indice == total - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

/** O mesmo que [Escolha], em várias linhas, para muitas opções ou nomes longos. Várias podem dividir a mesma [escolhida]. */
@Composable
fun <T> EscolhaEmLinhas(linhas: List<List<Pair<T, String>>>, escolhida: T, modifier: Modifier = Modifier, aoEscolher: (T) -> Unit) =
    Column(modifier.selectableGroup(), Arrangement.spacedBy(4.dp)) {
        // As linhas ficam tão juntas quanto as colunas; o Material reservaria 48 dp de altura para cada uma.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            linhas.forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    linha.forEachIndexed { i, (valor, nome) ->
                        ToggleButton(
                            valor == escolhida, { aoEscolher(valor) }, Modifier.weight(1f).semantics { role = Role.RadioButton },
                            contentPadding = PaddingValues(horizontal = 8.dp), shapes = formaNaLinha(i, linha.size),
                        ) { Text(nome, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, 14.sp)) }
                    }
                }
            }
        }
    }

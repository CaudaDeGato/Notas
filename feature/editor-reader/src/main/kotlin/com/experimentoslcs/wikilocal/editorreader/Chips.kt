package com.experimentoslcs.wikilocal.editorreader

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
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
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
 * dividem a largura por igual, e a letra diminui se o nome não couber.
 */
@Composable
fun <T> Escolha(opcoes: List<Pair<T, String>>, escolhida: T, modifier: Modifier = Modifier, preencher: Boolean = false, aoEscolher: (T) -> Unit) =
    Row(modifier.selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        opcoes.forEachIndexed { i, (valor, nome) ->
            ToggleButton(
                valor == escolhida, { aoEscolher(valor) }, (if (preencher) Modifier.weight(1f) else Modifier).semantics { role = Role.RadioButton },
                contentPadding = if (preencher) PaddingValues(horizontal = 8.dp) else ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    opcoes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                if (preencher) Text(nome, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, 14.sp)) else Text(nome)
            }
        }
    }

/** O mesmo que [Escolha], em várias linhas, para muitas opções ou nomes longos. Várias podem dividir a mesma [escolhida]. */
@Composable
fun <T> EscolhaEmLinhas(linhas: List<List<Pair<T, String>>>, escolhida: T, modifier: Modifier = Modifier, aoEscolher: (T) -> Unit) =
    Column(modifier.selectableGroup(), Arrangement.spacedBy(4.dp)) {
        // As linhas ficam tão juntas quanto as colunas; o Material reservaria 48 dp de altura para cada uma.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            linhas.forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    linha.forEach { (valor, nome) ->
                        ToggleButton(
                            valor == escolhida, { aoEscolher(valor) }, Modifier.weight(1f).semantics { role = Role.RadioButton },
                            contentPadding = PaddingValues(horizontal = 8.dp), shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                        ) { Text(nome, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, 14.sp)) }
                    }
                }
            }
        }
    }

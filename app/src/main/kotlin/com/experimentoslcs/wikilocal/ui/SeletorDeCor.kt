package com.experimentoslcs.wikilocal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.CorDaNota
import com.experimentoslcs.wikilocal.Tema
import com.experimentoslcs.wikilocal.Tom
import com.experimentoslcs.wikilocal.editorreader.R as REditor

private val MARGEM = 24.dp
private val BOLINHA = 44.dp

/** Painel "Cor da nota", neutro, no tema do app. Abre inteiro e cabe na tela sem rolar. A nota atrás muda a cada toque. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeletorDeCor(atual: CorDaNota?, fechar: () -> Unit, escolher: (CorDaNota?) -> Unit) = ModalBottomSheet(fechar, sheetState = folhaInteira()) {
    // Em uma nota sem cor, a versão fica escolhida aqui até uma bolinha ser tocada.
    var pedida by rememberSaveable { mutableStateOf(false) }
    val invertida = atual?.invertida ?: pedida
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Row(Modifier.padding(start = MARGEM, end = MARGEM - FOLGA), verticalAlignment = Alignment.CenterVertically) {
            Text("Cor da nota", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmallEmphasized)
            SemCor(atual == null) { escolher(null) }
        }
        Row(Modifier.padding(horizontal = MARGEM - FOLGA, vertical = 4.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
            // Sem cor ainda, as miniaturas ficam em azul, no tema do app.
            val modelo = atual ?: CorDaNota(Tom.AZUL, Aparencia.tema)
            listOf(false to "Normal", true to "Invertida").forEach { (versao, nome) ->
                Miniatura(nome, modelo.copy(invertida = versao).esquema, invertida == versao, Modifier.weight(1f)) {
                    pedida = versao
                    if (atual != null) escolher(atual.copy(invertida = versao))
                }
            }
        }
        Tema.entries.forEach { tema ->
            Text(tema.nome, Modifier.padding(horizontal = MARGEM).padding(top = 8.dp, bottom = 2.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmallEmphasized)
            Column(Modifier.padding(horizontal = MARGEM).selectableGroup()) {
                Tom.entries.chunked(5).forEach { linha ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        linha.forEach { tom ->
                            val cor = CorDaNota(tom, tema, invertida)
                            Bolinha(cor, cor == atual) { escolher(cor) }
                        }
                    }
                }
            }
        }
    }
}

/** Entre o que se escolhe e o contorno de escolhido, com a largura dele. */
private val FOLGA = 6.dp

@Composable
private fun Modifier.contornoDeEscolhido(marcado: Boolean, raio: Dp) =
    border(3.dp, if (marcado) MaterialTheme.colorScheme.onSurface else Color.Transparent, RoundedCornerShape(raio)).padding(FOLGA)

@Composable
private fun SemCor(marcado: Boolean, aoTocar: () -> Unit) = Row(
    Modifier.clip(CircleShape).selectable(marcado, role = Role.RadioButton, onClick = aoTocar).padding(start = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val cor = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Sem cor", Modifier.padding(end = 4.dp), color = cor, style = MaterialTheme.typography.titleSmall)
    Box(Modifier.contornoDeEscolhido(marcado, 50.dp).size(BOLINHA - 4.dp).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).drawBehind {
        val meio = 7.dp.toPx()
        drawLine(cor, center + Offset(-meio, meio), center + Offset(meio, -meio), 2.dp.toPx(), StrokeCap.Round)
    })
}

/** A nota em pequeno: barra, título e cartão. */
@Composable
private fun Miniatura(nome: String, cores: ColorScheme, marcada: Boolean, modifier: Modifier, aoTocar: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(24.dp)).selectable(marcada, role = Role.RadioButton, onClick = aoTocar),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Column(
        Modifier.contornoDeEscolhido(marcada, 24.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cores.background).padding(8.dp),
        Arrangement.spacedBy(5.dp),
    ) {
        Spacer(Modifier.fillMaxWidth().height(11.dp).background(cores.surfaceContainer, CircleShape))
        Traco(0.55f, cores.onBackground, 6.dp, Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().background(cores.surfaceContainer, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 9.dp), Arrangement.spacedBy(6.dp)) {
            Traco(0.75f, cores.onSurface, 4.dp)
            Traco(0.45f, cores.primary, 4.dp)
        }
    }
    Text(nome, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun Traco(largura: Float, cor: Color, altura: Dp, modifier: Modifier = Modifier) =
    Spacer(modifier.fillMaxWidth(largura).height(altura).background(cor, CircleShape))

/** O anel é o fundo da nota, e o centro é o cartão. */
@Composable
private fun Bolinha(cor: CorDaNota, marcada: Boolean, aoTocar: () -> Unit) {
    val cores = cor.esquema
    Box(
        Modifier.clip(CircleShape).selectable(marcada, role = Role.RadioButton, onClick = aoTocar)
            .semantics { contentDescription = "${cor.tom.nome}, ${cor.tema.nome}" }
            .contornoDeEscolhido(marcada, 50.dp).size(BOLINHA - 2.dp)
            // Separa do painel um fundo parecido com ele.
            .background(cores.background, CircleShape).border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
        Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).background(cores.surfaceContainer, CircleShape), Alignment.Center) {
            if (marcada) Icon(painterResource(REditor.drawable.ed_check), null, Modifier.size(18.dp), cores.onSurface)
        }
    }
}

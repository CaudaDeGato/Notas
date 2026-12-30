package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.mola
import com.experimentoslcs.wikilocal.editorreader.molaFirme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.experimentoslcs.wikilocal.Aparencia
import com.experimentoslcs.wikilocal.Destaque
import com.experimentoslcs.wikilocal.Tema
import com.experimentoslcs.wikilocal.editorreader.Escolha
import com.experimentoslcs.wikilocal.editorreader.R as REditor

@Composable
fun CartaoAparencia() = Cartao {
    val contexto = LocalContext.current
    val escolhido = Aparencia.destaque
    Text("Tema", style = MaterialTheme.typography.titleMedium)
    Escolha(Tema.entries.map { it to it.nome }, Aparencia.tema, Modifier.fillMaxWidth(), preencher = true) { Aparencia.mudarTema(contexto, it) }
    Text("Cor de destaque", style = MaterialTheme.typography.titleMedium)
    Texto(escolhido.nome)
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(4.dp)) {
        Destaque.entries.chunked(5).forEach { linha ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                linha.forEach { Amostra(it, it == escolhido) { Aparencia.mudarDestaque(contexto, it) } }
            }
        }
    }
}

@Composable
private fun Amostra(cor: Destaque, marcada: Boolean, aoTocar: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).selectable(marcada, role = Role.RadioButton, onClick = aoTocar)
        .semantics { contentDescription = cor.nome },
    Alignment.Center,
) {
    // A marcada muda de forma, além de ganhar o sinal.
    val canto by animateDpAsState(if (marcada) 12.dp else 20.dp, molaFirme(), label = "canto da amostra")
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(canto)).background(Color(cor.argb)), Alignment.Center) {
        AnimatedVisibility(marcada, enter = fadeIn(molaFirme()) + scaleIn(mola()), exit = fadeOut(molaFirme()) + scaleOut(molaFirme())) {
            Icon(painterResource(REditor.drawable.ed_check), null, tint = letraSobre(cor))
        }
    }
}

/** Branco quando dá para ler bem sobre a cor; senão, preto. */
internal fun letraSobre(cor: Destaque) = if (ColorUtils.calculateContrast(Color.White.toArgb(), cor.argb) >= 4.4) Color.White else Color.Black

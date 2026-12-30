package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.BarraDoAlto
import com.experimentoslcs.wikilocal.editorreader.semBordas
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import com.experimentoslcs.wikilocal.editorreader.Botao
import androidx.compose.material3.Card
import com.experimentoslcs.wikilocal.editorreader.BotaoTonal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.experimentoslcs.wikilocal.editorreader.BotaoTexto
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.syncreconcile.Bloco
import com.experimentoslcs.wikilocal.syncreconcile.Comparacao
import com.experimentoslcs.wikilocal.syncreconcile.Comparado
import com.experimentoslcs.wikilocal.syncreconcile.Decisao

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaConflito(comparado: Comparado, ocupado: Boolean, modelo: WikiViewModel) {
    val conflito = comparado.conflito
    val textoA = comparado.a.texto
    val textoB = comparado.b.texto
    val blocos = remember(comparado) {
        if (textoA != null && textoB != null) Comparacao.blocos(textoA, textoB) else emptyList()
    }
    val rolagem = TopAppBarDefaults.pinnedScrollBehavior()
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.semBordas().nestedScroll(rolagem.nestedScrollConnection)) {
            BarraDoAlto("Qual versão vale?", "Voltar", modelo::adiarConflito, conflito.titulo, rolagem)
            BoxWithConstraints(Modifier.weight(1f)) {
                val largo = maxWidth >= 840.dp
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Text(
                            "A versão que não ficar vai para a pasta lixeira. Nada é apagado.",
                            Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item { Versao("A", conflito.a, comparado.a, MaterialTheme.colorScheme.primaryContainer) }
                    item { Versao("B", conflito.b, comparado.b, MaterialTheme.colorScheme.tertiaryContainer) }
                    if (blocos.isNotEmpty()) item {
                        Text("Diferenças", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }
                    items(blocos) { BlocoComparado(it, largo) }
                }
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Botao({ modelo.resolver(Decisao.MANTER_A) }, enabled = !ocupado) { Text("Manter A") }
                    Botao({ modelo.resolver(Decisao.MANTER_B) }, enabled = !ocupado) { Text("Manter B") }
                    if (comparado.comparavel) {
                        BotaoTonal({ modelo.resolver(Decisao.MESCLAR) }, enabled = !ocupado) { Text("Juntar as duas") }
                    }
                    if (!conflito.copiaNaMesmaPasta) {
                        BotaoTonal({ modelo.resolver(Decisao.SEPARAR) }, enabled = !ocupado) { Text("São coisas diferentes") }
                    }
                    BotaoTexto(modelo::adiarConflito, enabled = !ocupado) { Text("Deixar para depois") }
                }
            }
        }
    }
}

@Composable
private fun Versao(letra: String, caminho: CaminhoWiki, versao: Comparado.Versao, cor: Color) {
    val contexto = LocalContext.current
    Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(letra, Modifier.clip(MaterialTheme.shapes.medium).background(cor).padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleLargeEmphasized)
            Column {
                Text(caminho.texto, style = MaterialTheme.typography.titleSmall)
                val partes = listOfNotNull(
                    versao.tamanho.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(contexto, it) },
                    versao.modificadoEmMs.takeIf { it > 0 }?.let {
                        DateUtils.formatDateTime(contexto, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR)
                    },
                )
                Text(partes.joinToString(", "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun BlocoComparado(bloco: Bloco, largo: Boolean) {
    val a = MaterialTheme.colorScheme.primaryContainer
    val b = MaterialTheme.colorScheme.tertiaryContainer
    when {
        bloco.iguais -> {
            // Trechos iguais longos só dão contexto.
            val linhas = if (bloco.a.size <= 6) bloco.a else bloco.a.take(2) + "(${bloco.a.size - 4} linhas iguais)" + bloco.a.takeLast(2)
            Linhas(linhas, Color.Transparent, Modifier.fillMaxWidth())
        }
        largo -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Linhas(bloco.a, a, Modifier.weight(1f))
            Linhas(bloco.b, b, Modifier.weight(1f))
        }
        else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (bloco.a.isNotEmpty()) Linhas(bloco.a, a, Modifier.fillMaxWidth())
            if (bloco.b.isNotEmpty()) Linhas(bloco.b, b, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Linhas(linhas: List<String>, fundo: Color, modifier: Modifier) = SelectionContainer(
    modifier.clip(MaterialTheme.shapes.medium).background(fundo).padding(horizontal = 12.dp, vertical = 6.dp),
) { Text(linhas.joinToString("\n"), style = MaterialTheme.typography.bodyMedium) }

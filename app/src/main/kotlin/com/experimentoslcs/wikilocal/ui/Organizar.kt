package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.Separador
import com.experimentoslcs.wikilocal.editorreader.NumeroQueRola
import com.experimentoslcs.wikilocal.editorreader.Voltar
import com.experimentoslcs.wikilocal.editorreader.rememberOrigem
import com.experimentoslcs.wikilocal.editorreader.tituloDaOrigem
import com.experimentoslcs.wikilocal.editorreader.BarraDeBaixo
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import com.experimentoslcs.wikilocal.editorreader.Botao
import com.experimentoslcs.wikilocal.editorreader.BotaoTonal
import androidx.compose.material3.Icon
import com.experimentoslcs.wikilocal.editorreader.BotaoIcone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.experimentoslcs.wikilocal.editorreader.BotaoTexto
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.layout.Column
import com.experimentoslcs.wikilocal.editorreader.ESPACO_DA_LISTA
import com.experimentoslcs.wikilocal.editorreader.coresDaLista
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.EstadoWiki
import com.experimentoslcs.wikilocal.R
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.ItemDeMenu
import com.experimentoslcs.wikilocal.editorreader.Menu
import com.experimentoslcs.wikilocal.editorreader.PainelComLista
import com.experimentoslcs.wikilocal.editorreader.R as REditor
import com.experimentoslcs.wikilocal.indexgraph.Documento

/** Toma o lugar das abas enquanto há notas marcadas. */
@Composable
fun BarraDaSelecao(estado: EstadoWiki, modelo: WikiViewModel, ativa: Boolean) {
    var menu by remember { mutableStateOf(false) }
    var marcando by rememberSaveable { mutableStateOf(false) }
    var excluindo by rememberSaveable { mutableStateOf(false) }
    var juntando by rememberSaveable { mutableStateOf(false) }
    Voltar(ativa, modelo::desmarcarTudo)
    val quantas = estado.selecao.size
    val naEntrada = estado.entrada.any { it.caminho in estado.selecao }
    BarraDeBaixo {
        Spacer(Modifier.width(8.dp))
        BotaoIcone(modelo::desmarcarTudo) { Icon(painterResource(REditor.drawable.ed_close), "Cancelar a seleção") }
        NumeroQueRola(quantas, Modifier.weight(1f).padding(horizontal = 4.dp), if (quantas == 1) " marcada" else " marcadas", MaterialTheme.typography.titleMedium)
        BotaoIcone({ marcando = true }) { Icon(painterResource(R.drawable.ic_label), "Pôr uma tag") }
        BotaoIcone({ excluindo = true }) { Icon(painterResource(R.drawable.ic_delete), "Enviar para a lixeira") }
        Box {
            BotaoIcone({ menu = true }) { Icon(painterResource(R.drawable.ic_more_vert), "Mais opções") }
            Menu(menu, { menu = false }) {
                listOf(
                    listOf(ItemDeMenu("Marcar tudo o que aparece") { modelo.marcarTudo() }),
                    listOfNotNull(
                        if (naEntrada) ItemDeMenu("Tirar da Entrada") { modelo.tirarSelecaoDaEntrada() } else null,
                        if (quantas > 1) ItemDeMenu("Juntar em uma nota só") { juntando = true } else null,
                        ItemDeMenu("Fazer lista de compras") { modelo.comprasDaSelecao() },
                    ),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
    }
    if (marcando) {
        var texto by rememberSaveable { mutableStateOf("") }
        val tags = texto.split(',').map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }.distinct()
        FolhaDeCaptura("Pôr uma tag", { marcando = false }) {
            OutlinedTextField(
                texto, { texto = it }, Modifier.fillMaxWidth().padding(horizontal = 24.dp), singleLine = true, label = { Text("Tags, separadas por vírgula") },
            )
            Botao({ marcando = false; modelo.marcarSelecao(tags) }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), enabled = tags.isNotEmpty()) {
                Text("Pôr nas marcadas")
            }
        }
    }
    if (juntando) {
        val marcadas = modelo.aVista(estado).filter { it.caminho in estado.selecao }
        var fica by rememberSaveable { mutableStateOf(marcadas.firstOrNull()?.caminho?.texto) }
        FolhaDeCaptura("Qual nota fica?", { juntando = false }) {
            Text(
                "As outras entram nela como seções, com os anexos, e vão para a lixeira. Os links para elas passam a abrir a seção certa.",
                Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                marcadas.forEachIndexed { i, doc ->
                    val escolhida = doc.caminho.texto == fica
                    SegmentedListItem(
                        selected = escolhida, onClick = { fica = doc.caminho.texto }, shapes = ListItemDefaults.segmentedShapes(i, marcadas.size),
                        modifier = Modifier.fillMaxWidth().semantics { role = Role.RadioButton }, colors = coresDaLista(),
                        leadingContent = { RadioButton(escolhida, null) },
                    ) { Text(doc.titulo) }
                }
            }
            val principal = marcadas.firstOrNull { it.caminho.texto == fica }
            Botao(
                { juntando = false; modelo.juntar(principal!!, marcadas - principal) },
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), enabled = principal != null && marcadas.size > 1,
            ) { Text("Juntar") }
        }
    }
    if (excluindo) {
        // Quem fica e tem link para alguma das marcadas.
        val afetadas = remember(estado.catalogo, estado.selecao) {
            estado.catalogo.documentos.filter { it.caminho in estado.selecao }.flatMap(estado.catalogo::referenciasA)
                .filter { it.caminho !in estado.selecao }.distinctBy { it.caminho }
        }
        AlertDialog(
            onDismissRequest = { excluindo = false },
            title = { Text(if (quantas == 1) "Enviar 1 para a lixeira?" else "Enviar $quantas para a lixeira?") },
            text = {
                Text(
                    if (afetadas.isEmpty()) "Os arquivos vão para a pasta lixeira e não são excluídos."
                    else "Estes documentos ficarão com link quebrado:\n" + afetadas.take(8).joinToString("\n") { "• ${it.titulo}" } +
                        if (afetadas.size > 8) "\ne mais ${afetadas.size - 8}" else "",
                )
            },
            confirmButton = { BotaoTexto({ excluindo = false; modelo.selecaoParaLixeira() }) { Text("Enviar para a lixeira") } },
            dismissButton = { BotaoTexto({ excluindo = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun TelaLixeira(documentos: List<Documento>, modelo: WikiViewModel) {
    Surface(Modifier.fillMaxSize()) {
        Box {
            PainelComLista("Lixeira", "Fechar", modelo::fecharLixeira) {
                Texto("O app nunca esvazia a lixeira. Para liberar espaço, apague os arquivos no Meus Arquivos.")
                if (documentos.isEmpty()) Text("A lixeira está vazia.", Modifier.padding(top = 16.dp))
                LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(documentos.sortedByDescending { it.modificadoEmMs }, key = { it.caminho.texto }) { doc ->
                        val origem = rememberOrigem(doc.nota?.texto)
                        Cartao(Modifier.animateItem(), origem) {
                            Text(doc.titulo, Modifier.tituloDaOrigem(origem, MaterialTheme.typography.titleMedium), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val data = if (doc.modificadoEmMs > 0) "\nAlterado ${DateUtils.getRelativeTimeSpanString(doc.modificadoEmMs)}" else ""
                            Separador()
                            Texto(doc.caminho.texto + data)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BotaoTonal({ modelo.restaurarDaLixeira(doc) }) {
                                    Icon(painterResource(R.drawable.ic_restore_from_trash), null, Modifier.padding(end = 8.dp))
                                    Text("Restaurar")
                                }
                                BotaoTexto({ if (doc.nota != null) { origem?.tocar(); modelo.abrir(doc) } else modelo.abrirArquivo(doc.caminho) }) { Text("Ver") }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.ESPACO_DA_LISTA
import com.experimentoslcs.wikilocal.editorreader.ItemDeLista
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import com.experimentoslcs.wikilocal.editorreader.Botao
import com.experimentoslcs.wikilocal.editorreader.BotaoTonal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.EstadoWiki
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.PainelComLista
import com.experimentoslcs.wikilocal.indexgraph.TagUsada
import com.experimentoslcs.wikilocal.indexgraph.Tags

private class Troca(val de: List<String>, val para: String?)

@Composable
fun TelaTags(estado: EstadoWiki, modelo: WikiViewModel, verDocumentos: (String) -> Unit) {
    val tags = remember(estado.catalogo) { Tags.contar(estado.catalogo.documentos) }
    val parecidas = remember(tags) { Tags.parecidas(tags) }
    var escolhida by rememberSaveable { mutableStateOf<String?>(null) }
    var troca by remember { mutableStateOf<Troca?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Box {
            PainelComLista("Tags", "Fechar", modelo::fecharTags) {
                Texto(if (tags.isEmpty()) "Nenhuma nota tem tags ainda. Ponha uma em Detalhes, no editor." else "Toque em uma tag para renomear, juntar ou tirar.")
                LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                    items(parecidas, key = { grupo -> "parecidas " + grupo.joinToString { it.nome } }) { grupo ->
                        Cartao(Modifier.animateItem().padding(bottom = 8.dp)) {
                            Text("Parecem a mesma", style = MaterialTheme.typography.titleMedium)
                            Texto(grupo.joinToString("\n") { "#${it.nome}: ${quantos(it.documentos)}" })
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                grupo.forEach { fica ->
                                    BotaoTonal({ troca = Troca(grupo.map { it.nome } - fica.nome, fica.nome) }) { Text("Usar só #${fica.nome}") }
                                }
                            }
                        }
                    }
                    itemsIndexed(tags, key = { _, tag -> "tag " + tag.nome }) { i, tag ->
                        ItemDeLista({ escolhida = tag.nome }, i, tags.size, Modifier.animateItem(), detalhe = { Text(quantos(tag.documentos)) }) { Text("#${tag.nome}") }
                    }
                }
            }
        }
    }
    val atual = tags.firstOrNull { it.nome == escolhida }
    if (atual != null) FolhaDeCaptura("#${atual.nome}", { escolhida = null }) {
        OpcoesDaTag(atual, tags, { escolhida = null; verDocumentos(atual.nome) }) { para, confirmar ->
            escolhida = null
            if (confirmar) troca = Troca(listOf(atual.nome), para) else modelo.trocarTags(listOf(atual.nome), para)
        }
    }
    troca?.let { t ->
        val nomes = t.de.joinToString(" e ") { "#$it" }
        AlertDialog(
            onDismissRequest = { troca = null },
            title = { Text(if (t.para == null) "Tirar $nomes?" else "Trocar $nomes por #${t.para}?") },
            text = {
                Text(
                    if (t.para == null) "A tag sai de todos os documentos. As notas continuam onde estão."
                    else "Depois de juntar, não dá para saber quais documentos tinham cada tag.",
                )
            },
            confirmButton = { BotaoTexto({ troca = null; modelo.trocarTags(t.de, t.para) }) { Text(if (t.para == null) "Tirar" else "Juntar") } },
            dismissButton = { BotaoTexto({ troca = null }) { Text("Cancelar") } },
        )
    }
}

/** [trocar] recebe o nome novo, ou nulo para tirar, e se a mudança precisa de confirmação. */
@Composable
private fun OpcoesDaTag(tag: TagUsada, tags: List<TagUsada>, ver: () -> Unit, trocar: (String?, Boolean) -> Unit) {
    var texto by rememberSaveable { mutableStateOf(tag.nome) }
    val nome = texto.trim().trimStart('#').trim()
    val outra = tags.firstOrNull { it.nome == nome && it.nome != tag.nome }
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            texto, { texto = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nome da tag") },
            supportingText = { if (',' in nome) Text("O nome não pode ter vírgula.") else if (outra != null) Text("Já existe, com ${quantos(outra.documentos)}. As duas viram uma só.") },
        )
        Botao({ trocar(nome, outra != null) }, Modifier.fillMaxWidth(), enabled = nome.isNotEmpty() && nome != tag.nome && ',' !in nome) {
            Text(if (outra != null) "Juntar com #${outra.nome}" else "Renomear")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoTexto(ver) { Text("Ver ${quantos(tag.documentos)}") }
            BotaoTexto({ trocar(null, true) }) { Text("Tirar de todos") }
        }
    }
}

private fun quantos(n: Int) = if (n == 1) "1 documento" else "$n documentos"

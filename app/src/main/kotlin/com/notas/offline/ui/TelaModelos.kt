package com.notas.offline.ui

import com.notas.offline.editorreader.CampoDeTexto
import com.notas.offline.editorreader.ESPACO_DA_LISTA
import com.notas.offline.editorreader.ItemDeLista
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import com.notas.offline.editorreader.Botao
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.notas.offline.editorreader.BotaoTexto
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notas.offline.NotasViewModel
import com.notas.offline.editorreader.PainelComLista
import com.notas.offline.indexgraph.Modelo

/** Só os modelos que a pessoa salvou. Receita, Manual e Enxoval vêm com o app e não têm arquivo. */
@Composable
fun TelaModelos(modelos: List<Modelo>, modelo: NotasViewModel) {
    var escolhido by rememberSaveable { mutableStateOf<String?>(null) }
    var excluindo by remember { mutableStateOf<Modelo?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Box {
            PainelComLista("Modelos", "Fechar", modelo::fecharModelos) {
                Texto(
                    if (modelos.isEmpty()) "Você ainda não salvou nenhum modelo. Abra uma nota e escolha Salvar como modelo, no menu dela."
                    else "Toque em um modelo para renomear ou excluir. Receita, Manual e Enxoval vêm com o app e não mudam.",
                )
                LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                    itemsIndexed(modelos, key = { _, m -> m.arquivo.orEmpty() }) { i, m ->
                        ItemDeLista({ escolhido = m.arquivo }, i, modelos.size, Modifier.animateItem()) { Text(m.nome) }
                    }
                }
            }
        }
    }
    val atual = modelos.firstOrNull { it.arquivo == escolhido }
    if (atual != null) FolhaDeCaptura(atual.nome, { escolhido = null }) {
        var texto by rememberSaveable { mutableStateOf(atual.nome) }
        val nome = texto.trim()
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoDeTexto(texto, { texto = it }, "Nome do modelo", Modifier.fillMaxWidth())
            Botao({ escolhido = null; modelo.renomearModelo(atual, nome) }, Modifier.fillMaxWidth(), enabled = nome.isNotEmpty() && nome != atual.nome) { Text("Renomear") }
            BotaoTexto({ escolhido = null; excluindo = atual }) { Text("Excluir") }
        }
    }
    excluindo?.let { m ->
        AlertDialog(
            onDismissRequest = { excluindo = null },
            title = { Text("Excluir o modelo ${m.nome}?") },
            text = { Text("As notas criadas com ele não mudam. O modelo não vai para a lixeira e não tem como voltar.") },
            confirmButton = { BotaoTexto({ excluindo = null; modelo.excluirModelo(m) }) { Text("Excluir de vez") } },
            dismissButton = { BotaoTexto({ excluindo = null }) { Text("Cancelar") } },
        )
    }
}

package com.notas.offline.ui

import com.notas.offline.indexgraph.Catalogo
import com.notas.offline.indexgraph.LinkInterno
import com.notas.offline.editorreader.Camada
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import com.notas.offline.editorreader.Botao
import com.notas.offline.editorreader.BotaoTonal
import androidx.compose.material3.MaterialTheme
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
import com.notas.offline.NotaAberta
import com.notas.offline.Versao
import com.notas.offline.Versoes
import com.notas.offline.NotasViewModel
import com.notas.offline.editorreader.AcoesLeitura
import com.notas.offline.editorreader.Escolha
import com.notas.offline.editorreader.Leitura
import com.notas.offline.editorreader.PainelComLista
import com.notas.offline.syncreconcile.Comparacao
import java.time.format.DateTimeFormatter

/** O formato de data e hora das versões e do conflito. */
internal val QUANDO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")

@Composable
fun TelaVersoes(nota: NotaAberta, versoes: List<Versao>, catalogo: Catalogo, modelo: NotasViewModel) {
    val existe = remember(catalogo) { { link: LinkInterno -> link.id?.let(catalogo::abrir) != null } }
    var vendo by rememberSaveable { mutableStateOf<String?>(null) }
    var excluindo by remember { mutableStateOf<List<Versao>?>(null) }
    val aberta = versoes.firstOrNull { it.caminho.texto == vendo }
    Surface(Modifier.fillMaxSize()) {
        Box {
            PainelComLista("Versões anteriores", "Fechar", modelo::fecharVersoes) {
                Texto("O app guarda como a nota era antes de cada vez que você salvou. Ficam as ${Versoes.MAXIMO} últimas.")
                if (versoes.isEmpty()) Text("Ainda não há versões desta nota.", Modifier.padding(top = 16.dp))
                LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(versoes, key = { it.caminho.texto }) { versao ->
                        Cartao(Modifier.animateItem()) {
                            Text("Até ${versao.quando.format(QUANDO)}", style = MaterialTheme.typography.titleMedium)
                            val mudancas = remember(versao, nota) { diferenca(versao, nota) }
                            Texto(listOfNotNull(versao.titulo.takeIf { it != nota.titulo }?.let { "Título: $it" }, mudancas).joinToString("\n"))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BotaoTonal({ vendo = versao.caminho.texto }) { Text("Ver") }
                                BotaoTexto({ excluindo = listOf(versao) }) { Text("Excluir") }
                            }
                        }
                    }
                    if (versoes.size > 1) item { BotaoTexto({ excluindo = versoes }) { Text("Excluir todas") } }
                }
            }
            Camada(aberta, { vendo = null }) { versao -> UmaVersao(nota, versao, existe, modelo, { excluindo = listOf(versao) }) { vendo = null } }
        }
    }
    excluindo?.let { lista ->
        AlertDialog(
            onDismissRequest = { excluindo = null },
            title = { Text(if (lista.size == 1) "Excluir esta versão?" else "Excluir as ${lista.size} versões?") },
            text = { Text("A nota de agora não muda. O que for excluído daqui não vai para a lixeira e não tem como voltar.") },
            confirmButton = { BotaoTexto({ excluindo = null; vendo = null; modelo.excluirVersoes(lista) }) { Text("Excluir de vez") } },
            dismissButton = { BotaoTexto({ excluindo = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun UmaVersao(nota: NotaAberta, versao: Versao, existe: (LinkInterno) -> Boolean, modelo: NotasViewModel, excluir: () -> Unit, voltar: () -> Unit) {
    var comparando by rememberSaveable { mutableStateOf(false) }
    PainelComLista("Até ${versao.quando.format(QUANDO)}", "Fechar", voltar) {
        Escolha(listOf(false to "Como era", true to "O que mudou"), comparando) { comparando = it }
        if (comparando) {
            val blocos = remember(versao, nota) { Comparacao.blocos(versao.corpo, nota.corpo) }
            Texto("A primeira cor é a versão antiga, e a segunda é a nota de agora.")
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(blocos) { BlocoComparado(it, false) }
            }
        } else {
            val acoes = remember(existe) { AcoesLeitura(existe, modelo::abrirLinkDaVersao, null, modelo::imagem, modelo::abrirRelativoDaVersao, imagemPronta = modelo::imagemPronta, copiarCor = modelo::copiarCor, copiar = modelo::copiarTexto) }
            Leitura(versao.corpo, acoes, Modifier.weight(1f).fillMaxWidth(), margem = 0.dp, folga = 0.dp, nomeDaNota = versao.titulo, topo = { Text(versao.titulo, style = MaterialTheme.typography.titleLarge) })
        }
        FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao({ modelo.voltarPara(versao) }) { Text("Voltar a esta versão") }
            BotaoTexto(excluir) { Text("Excluir") }
        }
    }
}

/** Resumo do que há de diferente entre a versão e a nota de agora. */
private fun diferenca(versao: Versao, nota: NotaAberta): String {
    val blocos = Comparacao.blocos(versao.corpo, nota.corpo).filter { !it.iguais }
    val saiu = blocos.sumOf { b -> b.a.count { it.isNotBlank() } }
    val entrou = blocos.sumOf { b -> b.b.count { it.isNotBlank() } }
    fun linhas(n: Int) = if (n == 1) "1 linha" else "$n linhas"
    return when {
        saiu == 0 && entrou == 0 -> if (versao.detalhes == nota.detalhes) "Texto igual ao de agora." else "Texto igual; os detalhes mudaram."
        else -> "De lá para cá: ${linhas(entrou)} a mais e ${linhas(saiu)} a menos."
    }
}

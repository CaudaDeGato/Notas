package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.molaFirme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.experimentoslcs.wikilocal.Andamento
import com.experimentoslcs.wikilocal.editorreader.ItemDeLista
import com.experimentoslcs.wikilocal.editorreader.ESPACO_DA_LISTA
import com.experimentoslcs.wikilocal.editorreader.coresDaLista
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearWavyProgressIndicator
import android.Manifest
import android.content.pm.PackageManager
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import com.experimentoslcs.wikilocal.editorreader.Botao
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.experimentoslcs.wikilocal.editorreader.BotaoTexto
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.Conferido
import com.experimentoslcs.wikilocal.EstadoWiki
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.porExtenso

@Composable
fun CartaoBackup(estado: EstadoWiki, modelo: WikiViewModel) = Cartao {
    Texto(
        when {
            estado.pastaBackups == null -> "Escolha antes a pasta de backups, fora da pasta das notas."
            estado.backups.isEmpty() -> "Nenhum backup ainda."
            else -> "Último: ${estado.backups.first().data.porExtenso()}. Nenhum backup é apagado pelo app."
        },
    )
    val ultimo = remember { arrayOf(Andamento("")) }
    estado.andamento?.let { ultimo[0] = it }
    AnimatedVisibility(estado.andamento != null, enter = expandVertically(molaFirme()) + fadeIn(molaFirme()), exit = shrinkVertically(molaFirme()) + fadeOut(molaFirme())) {
        val (texto, parte) = ultimo[0]
        val cheio by animateFloatAsState(parte ?: 0f, molaFirme(), label = "andamento")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Texto(texto)
            if (parte == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth()) else LinearWavyProgressIndicator({ cheio }, Modifier.fillMaxWidth())
        }
    }
    Botao(modelo::fazerBackup, enabled = estado.andamento == null && estado.pastaBackups != null) { Text("Fazer backup agora") }
}

@Composable
fun OpcoesDeBackup(estado: EstadoWiki, modelo: WikiViewModel) = Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(ESPACO_DA_LISTA)) {
    val contexto = LocalContext.current
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { liberou ->
        if (liberou) modelo.ligarLembrete(true) else modelo.avisar("Sem permissão de notificação, o lembrete não aparece.")
    }
    val arquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) modelo.conferirArquivo(uri) }
    val total = 2 + estado.backups.size
    val livre = estado.andamento == null
    ItemComChave("Lembrar toda semana", estado.lembrete, { ligar ->
        if (ligar && contexto.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissao.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else modelo.ligarLembrete(ligar)
    }, 0, total)
    ItemDeLista(
        { arquivo.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }, 1, total,
        enabled = livre && estado.pastaBackups != null,
    ) { Text("Restaurar de outro arquivo") }
    estado.backups.forEachIndexed { i, backup ->
        ItemDeLista(
            { modelo.conferirBackup(backup) }, i + 2, total, enabled = livre,
            detalhe = { Column { Text(Formatter.formatShortFileSize(contexto, backup.tamanho)); Text("Conferir e restaurar") } },
        ) { Text(backup.caminho.nome) }
    }
}

/** O que fazer com um backup já conferido. Nada na wiki mudou até aqui. */
@Composable
fun JanelaDeRestauracao(conferido: Conferido, modelo: WikiViewModel) {
    val c = conferido.conferencia
    val problemas = c.divergentes + c.faltando.map { "$it (não está no arquivo)" } + if (c.temManifesto) c.semRegistro.keys.map { "$it (fora do manifesto)" } else emptyList()
    AlertDialog(
        onDismissRequest = modelo::cancelarRestauracao,
        title = {
            Text(when {
                c.tudoConfere -> "Tudo confere"
                c.temManifesto -> "Este backup tem arquivos alterados"
                else -> "Este arquivo não pode ser conferido"
            })
        },
        text = {
            Text(
                when {
                    c.tudoConfere -> "${c.integros.size} arquivos, todos iguais a quando o backup foi feito. Restaurar traz de volta o que está nele. " +
                        "Se um arquivo das suas notas for diferente, a versão atual vai antes para a lixeira. O que não está no backup continua lá."
                    c.temManifesto -> "A restauração foi bloqueada para proteger as suas notas. O modo recuperação extrai os ${c.integros.size} arquivos íntegros " +
                        "em uma pasta separada, ao lado dos backups.\n\nCom problema:\n" + problemas.joinToString("\n")
                    else -> "Ele não tem o manifesto.sha256, então não dá para saber se algum dos ${c.semRegistro.size} arquivos foi alterado. " +
                        "Restaure só se você confia nele. Versões atuais diferentes vão antes para a lixeira."
                },
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            when {
                c.tudoConfere -> BotaoTexto({ modelo.restaurar(c.integros) }) { Text("Restaurar") }
                c.temManifesto -> BotaoTexto(modelo::recuperarIntegros, enabled = c.integros.isNotEmpty()) { Text("Modo recuperação") }
                else -> BotaoTexto({ modelo.restaurar(c.semRegistro) }) { Text("Restaurar mesmo assim") }
            }
        },
        dismissButton = { BotaoTexto(modelo::cancelarRestauracao) { Text("Cancelar") } },
    )
}

/** Item de lista que liga e desliga uma opção. */
@Composable
fun ItemComChave(nome: String, ligado: Boolean, mudar: (Boolean) -> Unit, indice: Int, total: Int, detalhe: String? = null) = SegmentedListItem(
    ligado, mudar, ListItemDefaults.segmentedShapes(indice, total), Modifier.fillMaxWidth(),
    // A chave já mostra o estado; a linha inteira não precisa mudar de cor.
    colors = coresDaLista().let { it.copy(selectedContainerColor = it.containerColor, selectedContentColor = it.contentColor) },
    trailingContent = { Switch(ligado, null) }, supportingContent = detalhe?.let { { Text(it) } },
) { Text(nome) }

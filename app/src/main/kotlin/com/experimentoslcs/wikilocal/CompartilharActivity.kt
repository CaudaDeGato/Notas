package com.experimentoslcs.wikilocal

import android.app.Application
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.experimentoslcs.wikilocal.ui.folhaInteira
import com.experimentoslcs.wikilocal.editorreader.Botao
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.experimentoslcs.wikilocal.editorreader.BotaoContorno
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.captureocr.Itens
import com.experimentoslcs.wikilocal.saf.ArquivosSaf
import com.experimentoslcs.wikilocal.saf.Pasta
import com.experimentoslcs.wikilocal.saf.PastasEscolhidas
import com.experimentoslcs.wikilocal.ui.TemaWikiLocal
import com.experimentoslcs.wikilocal.ui.entradaDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** O que outro aplicativo mandou para o app. */
class Recebido(val titulo: String, val texto: String, val arquivos: List<Uri>) {
    val endereco: String? = ENDERECO.find(texto)?.value?.trimEnd('.', ',', ')', ';')

    companion object {
        private val ENDERECO = Regex("https?://\\S+")

        fun de(intent: Intent, pacote: String, nomeDe: (Uri) -> String): Recebido {
            val texto = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().trim()
            val arquivos = (IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).takeIf { intent.action == Intent.ACTION_SEND_MULTIPLE }
                ?: listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)))
                // Um endereço file:// ou do próprio app faria copiar arquivos internos para a wiki.
                .filter { it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.startsWith(pacote) != true }
            val endereco = ENDERECO.find(texto)?.value
            val titulo = listOfNotNull(
                intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getStringExtra(Intent.EXTRA_TITLE),
                texto.lineSequence().map { it.replace(ENDERECO, "").trim() }.firstOrNull { it.isNotEmpty() },
                endereco?.let { Uri.parse(it).host?.removePrefix("www.") },
                arquivos.singleOrNull()?.let(nomeDe)?.substringBeforeLast('.'),
            ).firstOrNull { it.isNotBlank() } ?: "Captura de ${LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))}"
            return Recebido(titulo.replace('\n', ' ').trim().take(80), texto, arquivos)
        }
    }
}

class CompartilharViewModel(app: Application) : AndroidViewModel(app) {
    var titulo by mutableStateOf<String?>(null)
    var salvando by mutableStateOf(false)
        private set
    var erro by mutableStateOf<String?>(null)
        private set
    /** Caminho salvo e se é para abrir em seguida. */
    var pronto by mutableStateOf<Pair<CaminhoWiki, Boolean>?>(null)
        private set

    fun salvar(recebido: Recebido, abrir: Boolean) {
        if (salvando || pronto != null) return
        val app = getApplication<Application>()
        val pasta = PastasEscolhidas(app).atual(Pasta.WIKI)
        if (pasta == null) {
            erro = "Abra o app uma vez e escolha a pasta das notas."
            return
        }
        salvando = true
        erro = null
        viewModelScope.launch {
            try {
                val caminho = withContext(Dispatchers.IO) {
                    Disco.umaPorVez.withLock {
                        val ops = ArquivosSaf(app.contentResolver, pasta)
                        EstruturaWiki.garantir(ops)
                        val itens = Itens(ops, EscritaAtomica(ops), medir = { caminho -> LeitorDeImagem.medidas { ops.abrirDescritor(caminho) } })
                        val nome = titulo?.trim().orEmpty().ifEmpty { recebido.titulo }
                        val origem = recebido.endereco?.let { endereco ->
                            listOfNotNull(
                                "origem_url" to endereco, Uri.parse(endereco).host?.let { "origem_dominio" to it.removePrefix("www.") },
                                "capturado_em" to LocalDate.now().toString(),
                            ).toMap()
                        }.orEmpty()
                        if (recebido.arquivos.isEmpty()) itens.criarNota(nome, recebido.texto + "\n") { nota ->
                            origem.entries.fold(nota) { n, (chave, valor) -> n.com(chave, valor) }
                        } else itens.criarComAnexos(nome, recebido.texto, origem, recebido.arquivos.map { entradaDe(app.contentResolver, it) })
                    }
                }
                pronto = caminho to abrir
            } catch (falha: IOException) {
                erro = "Não foi possível salvar: ${falha.message}"
            } finally {
                salvando = false
            }
        }
    }
}

/** Aparece por cima do aplicativo de origem, com o título já preenchido. */
class CompartilharActivity : ComponentActivity() {
    private val modelo: CompartilharViewModel by viewModels { viewModelFactory { initializer { CompartilharViewModel(application) } } }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Aparencia.carregar(this)
        Ajustes.carregar(this)
        val recebido = Recebido.de(intent, packageName) { entradaDe(contentResolver, it).nome }
        if (recebido.texto.isEmpty() && recebido.arquivos.isEmpty()) {
            Toast.makeText(this, "Nada para guardar.", Toast.LENGTH_SHORT).show()
            return finish()
        }
        if (modelo.titulo == null) modelo.titulo = recebido.titulo
        setContent {
            TemaWikiLocal {
                LaunchedEffect(modelo.pronto) {
                    val (caminho, abrir) = modelo.pronto ?: return@LaunchedEffect
                    if (abrir) startActivity(
                        Intent(this@CompartilharActivity, PrincipalActivity::class.java).putExtra(PrincipalActivity.ABRIR, caminho.texto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    ) else Toast.makeText(this@CompartilharActivity, "Salvo na caixa de entrada", Toast.LENGTH_SHORT).show()
                    finish()
                }
                // Fechar no meio da cópia tiraria o acesso aos arquivos do outro aplicativo.
                ModalBottomSheet({ if (!modelo.salvando) finish() }, sheetState = folhaInteira()) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Guardar em ${Ajustes.nomeDoApp.nome}", style = MaterialTheme.typography.headlineSmallEmphasized)
                        OutlinedTextField(
                            modelo.titulo.orEmpty(), { modelo.titulo = it.replace('\n', ' ') }, Modifier.fillMaxWidth(),
                            enabled = !modelo.salvando, singleLine = true, label = { Text("Título") },
                        )
                        if (recebido.texto.isNotEmpty()) Text(recebido.texto, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        if (recebido.arquivos.isNotEmpty()) Text(
                            if (recebido.arquivos.size == 1) "1 arquivo" else "${recebido.arquivos.size} arquivos", style = MaterialTheme.typography.bodyMedium,
                        )
                        modelo.erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BotaoContorno({ modelo.salvar(recebido, true) }, Modifier.weight(1f), enabled = !modelo.salvando) { Text("Salvar e abrir") }
                            Botao({ modelo.salvar(recebido, false) }, Modifier.weight(1f), enabled = !modelo.salvando) { Text(if (modelo.salvando) "Salvando..." else "Salvar") }
                        }
                    }
                }
            }
        }
    }
}

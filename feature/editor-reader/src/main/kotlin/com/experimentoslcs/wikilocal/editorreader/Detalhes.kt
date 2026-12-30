package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.indexgraph.CampoDoModelo
import com.experimentoslcs.wikilocal.indexgraph.Modelos
import com.experimentoslcs.wikilocal.indexgraph.TipoCampo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Metadados que o usuário edita junto com o texto. */
data class Detalhes(
    val tipo: String? = null,
    val campos: Map<String, String> = emptyMap(),
    val tags: List<String> = emptyList(),
)

fun dataOuNulo(texto: String?): LocalDate? = try { texto?.let(LocalDate::parse) } catch (_: DateTimeParseException) { null }
fun LocalDate.porExtenso(): String = format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

@Composable
internal fun PainelDetalhes(estado: EstadoEditor, fechar: () -> Unit) = PainelComLista("Detalhes", "Pronto", fechar) {
    val detalhes = estado.detalhes
    val modelo = Modelos.doTipo(detalhes.tipo)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Trocar o tipo não apaga os campos já preenchidos: eles voltam se o tipo voltar.
            Filtro("Nota", modelo == null) { estado.detalhes = detalhes.copy(tipo = null) }
            Modelos.EMBUTIDOS.forEach { m ->
                Filtro(m.nome, modelo == m) { estado.detalhes = detalhes.copy(tipo = m.tipo) }
            }
        }
        var tags by rememberSaveable { mutableStateOf(detalhes.tags.joinToString(", ")) }
        OutlinedTextField(
            tags,
            { novo ->
                tags = novo
                estado.detalhes = estado.detalhes.copy(tags = novo.split(',').map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }.distinct())
            },
            Modifier.fillMaxWidth(), singleLine = true, label = { Text("Tags, separadas por vírgula") },
        )
        modelo?.campos?.forEach { campo ->
            val valor = detalhes.campos[campo.chave].orEmpty()
            val mudar = { novo: String ->
                estado.detalhes = estado.detalhes.let { d ->
                    d.copy(campos = if (novo.isBlank()) d.campos - campo.chave else d.campos + (campo.chave to novo))
                }
            }
            if (campo.tipo == TipoCampo.DATA) CampoData(campo, valor, mudar)
            else OutlinedTextField(
                valor, { mudar(if (campo.tipo == TipoCampo.NUMERO) it.filter(Char::isDigit).take(5) else it) },
                Modifier.fillMaxWidth(), singleLine = true, label = { Text(campo.nome) },
                keyboardOptions = KeyboardOptions(keyboardType = when (campo.tipo) {
                    TipoCampo.NUMERO -> KeyboardType.Number
                    TipoCampo.ENDERECO -> KeyboardType.Uri
                    else -> KeyboardType.Text
                }),
            )
        }
        if (modelo != null) BotaoContorno({
            estado.aplicar { e -> Modelos.completar(e.texto, modelo).let { if (it == e.texto) e else Edicao(it, e.inicio, e.fim) } }
            fechar()
        }) { Text("Acrescentar as seções de ${modelo.nome.lowercase()} que faltam") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoData(campo: CampoDoModelo, valor: String, mudar: (String) -> Unit) {
    var escolhendo by rememberSaveable { mutableStateOf(false) }
    val data = dataOuNulo(valor)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(campo.nome, Modifier.weight(1f))
        BotaoContorno({ escolhendo = true }) { Text(data?.porExtenso() ?: valor.ifEmpty { "Escolher data" }) }
        if (valor.isNotEmpty()) BotaoTexto({ mudar("") }) { Text("Limpar") }
    }
    if (escolhendo) {
        val calendario = rememberDatePickerState((data ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { escolhendo = false },
            confirmButton = {
                BotaoTexto({
                    calendario.selectedDateMillis?.let { mudar(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    escolhendo = false
                }) { Text("Escolher") }
            },
            dismissButton = { BotaoTexto({ escolhendo = false }) { Text("Cancelar") } },
        ) { DatePicker(calendario) }
    }
}

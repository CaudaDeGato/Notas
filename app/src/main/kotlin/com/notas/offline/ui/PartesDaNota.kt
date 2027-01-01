package com.notas.offline.ui

import com.notas.offline.editorreader.NumeroQueRola
import com.notas.offline.editorreader.origem
import com.notas.offline.editorreader.rememberOrigem
import com.notas.offline.editorreader.tituloDaOrigem
import androidx.compose.material3.LocalContentColor
import com.notas.offline.editorreader.ESPACO_DA_LISTA
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.notas.offline.editorreader.BotaoIconeTonal
import androidx.compose.material3.Icon
import com.notas.offline.editorreader.BotaoIcone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.notas.offline.editorreader.AcaoLigada
import com.notas.offline.editorreader.BotaoTexto
import com.notas.offline.editorreader.BotoesLigados
import com.notas.offline.editorreader.R as REditor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notas.offline.AnexoVisto
import com.notas.offline.NotaAberta
import com.notas.offline.R
import com.notas.offline.NotasViewModel
import com.notas.offline.editorreader.dataOuNulo
import com.notas.offline.editorreader.porExtenso
import com.notas.offline.indexgraph.Documento
import com.notas.offline.indexgraph.Modelos
import com.notas.offline.indexgraph.TextoPorArquivo
import com.notas.offline.indexgraph.TipoCampo
import com.notas.offline.indexgraph.TipoDeArquivo
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val ENDERECO = Regex("https?://.+")

/** Aviso de garantia, ou nulo se não houver data. O segundo valor diz se merece destaque. */
fun avisoDeGarantia(garantiaAte: String?, hoje: LocalDate = LocalDate.now()): Pair<String, Boolean>? {
    val fim = dataOuNulo(garantiaAte) ?: return null
    val dias = ChronoUnit.DAYS.between(hoje, fim)
    return when {
        dias < 0 -> "Garantia vencida em ${fim.porExtenso()}" to true
        dias == 0L -> "A garantia vence hoje" to true
        dias <= 30 -> "A garantia vence em $dias ${if (dias == 1L) "dia" else "dias"} (${fim.porExtenso()})" to true
        else -> "Garantia até ${fim.porExtenso()}" to false
    }
}

/** O que o cartão do alto da nota mostra, além das porções. */
private class Topo(nota: NotaAberta) {
    val campos = nota.detalhes.campos
    val doModelo = Modelos.doTipo(nota.detalhes.tipo)?.campos.orEmpty()
    val linhas = doModelo.filter { it.chave != "porcoes" && it.chave != "garantia_ate" }
        .mapNotNull { campo -> campos[campo.chave]?.let { campo to it } }
    val garantia = if (nota.detalhes.tipo == Modelos.MANUAL.tipo) avisoDeGarantia(campos["garantia_ate"]) else null
    val origem = campos["origem_url"]?.takeIf { ENDERECO.matches(it) }
    val captura = listOfNotNull(campos["origem_dominio"]?.let { "De $it" }, dataOuNulo(campos["capturado_em"])?.let { "guardado em ${it.porExtenso()}" })
        .joinToString(", ").replaceFirstChar { it.uppercase() }

    fun vazio(porcoes: Int?, cozinhando: Boolean) =
        porcoes == null && garantia == null && (cozinhando || linhas.isEmpty() && origem == null && captura.isEmpty())
}

fun temTopo(nota: NotaAberta, porcoes: Int?, cozinhando: Boolean) = !Topo(nota).vazio(porcoes, cozinhando)
fun temRodape(nota: NotaAberta, referencias: List<Documento>) = nota.anexos.isNotEmpty() || nota.detalhes.tags.isNotEmpty() || referencias.isNotEmpty()

@Composable
fun TopoDaNota(nota: NotaAberta, porcoes: Int?, mudarPorcoes: (Int) -> Unit, cozinhando: Boolean) {
    val topo = Topo(nota)
    if (topo.vazio(porcoes, cozinhando)) return
    val navegador = LocalUriHandler.current
    val destaque = topo.garantia?.second == true
    Card(
        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(if (destaque) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            topo.garantia?.let { Text(it.first, style = MaterialTheme.typography.titleMedium) }
            if (porcoes != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumeroQueRola(porcoes, Modifier.weight(1f), if (porcoes == 1) " porção" else " porções", MaterialTheme.typography.titleMedium)
                BotaoIconeTonal({ mudarPorcoes(porcoes - 1) }, enabled = porcoes > 1) { Icon(painterResource(R.drawable.ic_remove), "Menos porções") }
                BotaoIconeTonal({ mudarPorcoes(porcoes + 1) }) { Icon(painterResource(R.drawable.ic_add), "Mais porções") }
            }
            val original = topo.campos["porcoes"]?.toIntOrNull()
            AnimatedVisibility(porcoes != null && porcoes != original) {
                Text("Quantidades recalculadas só na tela. A receita rende $original.", style = MaterialTheme.typography.bodySmall)
            }
            if (!cozinhando) {
                topo.linhas.forEach { (campo, valor) ->
                    if (campo.tipo == TipoCampo.ENDERECO && ENDERECO.matches(valor)) {
                        BotaoTexto({ runCatching { navegador.openUri(valor) } }) { Text("Abrir a origem") }
                    } else Text("${campo.nome}: ${dataOuNulo(valor)?.takeIf { campo.tipo == TipoCampo.DATA }?.porExtenso() ?: valor}", style = MaterialTheme.typography.bodyMedium)
                }
                if (topo.captura.isNotEmpty()) Text(topo.captura, style = MaterialTheme.typography.bodyMedium)
                val origem = topo.origem
                // Nos modelos que têm o campo de origem, o botão já apareceu acima.
                if (origem != null && topo.doModelo.none { it.chave == "origem_url" }) BotaoTexto({ runCatching { navegador.openUri(origem) } }) { Text("Abrir a origem") }
            }
        }
    }
}

/** Fora do cartão da nota, na largura dele: tags, arquivos e as notas que levam a esta. */
@Composable
fun RodapeDaNota(nota: NotaAberta, referencias: List<Documento>, modelo: NotasViewModel, abrirFora: (AnexoVisto) -> Unit, abrir: (Documento) -> Unit) {
    if (!temRodape(nota, referencias)) return
    val recuo = Modifier.padding(horizontal = 16.dp) // alinha com o texto da nota
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (nota.detalhes.tags.isNotEmpty()) EmLinhas(recuo) { nota.detalhes.tags.forEach { Etiqueta("#$it") } }
        if (nota.anexos.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Arquivos", recuo, style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                nota.anexos.forEachIndexed { i, anexo ->
                    CartaoAnexo(anexo, nota.textos[anexo.caminho.nome], nota.editavel, modelo, ListItemDefaults.segmentedShapes(i, nota.anexos.size).shape) { abrirFora(anexo) }
                }
            }
        }
        if (referencias.isNotEmpty()) Column(recuo, Arrangement.spacedBy(8.dp)) {
            Text("Referenciado em", style = MaterialTheme.typography.titleMedium)
            // A área de toque de cada um já passa do desenho, e afasta as linhas.
            EmLinhas(entreLinhas = 0.dp) { referencias.forEach { ChipDeNota(it) { abrir(it) } } }
        }
    }
}

@Composable
private fun EmLinhas(modifier: Modifier = Modifier, entreLinhas: Dp = 8.dp, conteudo: @Composable () -> Unit) =
    FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(entreLinhas)) { conteudo() }

/** Cheio, na cor do cartão, para não se confundir com uma tag. A nota se abre a partir dele. */
@Composable
private fun ChipDeNota(documento: Documento, abrir: () -> Unit) {
    val origem = rememberOrigem(documento.nota?.texto)
    val forma = MaterialTheme.shapes.medium
    val cor = MaterialTheme.colorScheme.surfaceContainer
    val letra = MaterialTheme.typography.labelLarge
    Surface({ origem?.tocar(); abrir() }, Modifier.semantics { role = Role.Button }.origem(origem, forma, cor), shape = forma, color = cor, contentColor = MaterialTheme.colorScheme.onSurface) {
        Text(documento.titulo, Modifier.padding(horizontal = 14.dp, vertical = 6.dp).tituloDaOrigem(origem, letra), style = letra, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Só informa, por isso não é um botão. */
@Composable
private fun Etiqueta(texto: String) = Surface(
    shape = MaterialTheme.shapes.medium, color = Color.Transparent, contentColor = LocalContentColor.current.copy(alpha = 0.8f),
    border = BorderStroke(1.dp, LocalContentColor.current.copy(alpha = 0.45f)),
) { Text(texto, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge) }

@Composable
private fun CartaoAnexo(anexo: AnexoVisto, texto: String?, porNaNota: Boolean, modelo: NotasViewModel, forma: Shape, abrirFora: () -> Unit) {
    var aberto by rememberSaveable(anexo.caminho.texto) { mutableStateOf(false) }
    val foto = rememberOrigem(chaveDoArquivo(anexo.caminho).takeIf { TipoDeArquivo.de(anexo.caminho.nome) == TipoDeArquivo.IMAGEM }, marca = "anexo")
    Card(Modifier.fillMaxWidth(), shape = forma, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Miniatura(anexo.caminho, anexo.tamanho, modelo, Modifier.padding(end = 12.dp), propria = foto)
                Column(Modifier.weight(1f)) {
                    Text(anexo.caminho.nome, style = MaterialTheme.typography.bodyLarge)
                    Text(Formatter.formatShortFileSize(LocalContext.current, anexo.tamanho) + anexo.medidas?.let { (l, a) -> ", $l × $a pixels" }.orEmpty(), style = MaterialTheme.typography.bodySmall)
                }
                if (TipoDeArquivo.de(anexo.caminho.nome) != TipoDeArquivo.OUTRO) BotaoTexto({ foto?.tocar(); modelo.abrirArquivo(anexo.caminho) }) { Text("Abrir") }
                BotaoIcone(abrirFora) { Icon(painterResource(R.drawable.ic_abrir_fora), "Abrir ${anexo.caminho.nome} com outro app") }
            }
            if (texto != null) {
                BotaoTexto({ aberto = !aberto }, Modifier.offset(x = (-12).dp)) { // a letra fica na linha do texto
                    Text(if (aberto) "Esconder o texto extraído" else "Ver o texto extraído")
                }
                AnimatedVisibility(aberto) {
                    // À direita, o cartão só reserva o espaço do botão de abrir fora.
                    Column(Modifier.padding(end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(texto, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium)
                        if (texto != TextoPorArquivo.SEM_TEXTO) BotoesLigados(listOfNotNull(
                            AcaoLigada(REditor.drawable.ed_content_copy, "Copiar texto") { modelo.copiarTexto(texto) },
                            if (porNaNota) AcaoLigada(R.drawable.ic_por_na_nota, "Pôr na nota") { modelo.porNaNota(texto) } else null,
                        ))
                    }
                }
            }
        }
    }
}

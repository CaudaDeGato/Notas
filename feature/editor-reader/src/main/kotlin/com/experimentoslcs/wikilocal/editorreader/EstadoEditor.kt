package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Texto em edição, com histórico próprio para que os comandos da barra também possam ser desfeitos. */
class EstadoEditor(textoInicial: String, tituloInicial: String = "", detalhesIniciais: Detalhes = Detalhes()) {
    private class Passo(val texto: String, val selecao: TextRange)

    var titulo by mutableStateOf(tituloInicial)
    var detalhes by mutableStateOf(detalhesIniciais)
    var valor by mutableStateOf(TextFieldValue(textoInicial, TextRange(textoInicial.length)))
        private set
    var podeDesfazer by mutableStateOf(false)
        private set
    var podeRefazer by mutableStateOf(false)
        private set

    val texto: String get() = valor.text

    private val desfeitos = ArrayDeque<Passo>()
    private val feitos = ArrayDeque<Passo>()
    private var digitandoDesde = Tipo.OUTRO

    private enum class Tipo { DIGITAR, APAGAR, OUTRO }

    /** Mudança vinda do teclado. */
    fun aoDigitar(novo: TextFieldValue) {
        val antes = valor
        if (novo.text == antes.text) {
            // Mover o cursor fecha o passo atual do histórico.
            if (novo.selection != antes.selection && novo.composition == null) digitandoDesde = Tipo.OUTRO
            valor = novo
            return
        }
        val quebrou = inseriuQuebra(antes, novo)
        val diferenca = novo.text.length - antes.text.length
        val tipo = when {
            quebrou || !antes.selection.collapsed -> Tipo.OUTRO
            diferenca in 0..1 -> Tipo.DIGITAR
            diferenca == -1 -> Tipo.APAGAR
            novo.composition != null -> Tipo.DIGITAR // o teclado trocou a palavra em composição
            else -> Tipo.OUTRO
        }
        // Digitação seguida vira um passo só, separado por palavra.
        val fimDePalavra = tipo == Tipo.DIGITAR && diferenca == 1 && novo.selection.start > 0 &&
            novo.text[novo.selection.start - 1].isWhitespace()
        if (tipo == Tipo.OUTRO || tipo != digitandoDesde) guardar(antes)
        digitandoDesde = if (fimDePalavra) Tipo.OUTRO else tipo

        val continuado = if (quebrou) Comandos.aoQuebrarLinha(novo.edicao()) else null
        valor = continuado?.valor() ?: novo
        limparRefazer()
    }

    fun aplicar(comando: (Edicao) -> Edicao) {
        val antes = valor
        val novo = comando(antes.edicao())
        if (novo == antes.edicao()) return
        guardar(antes)
        digitandoDesde = Tipo.OUTRO
        valor = novo.valor()
        limparRefazer()
    }

    fun selecionar(inicio: Int, fim: Int = inicio) {
        digitandoDesde = Tipo.OUTRO
        valor = valor.copy(selection = TextRange(inicio.coerceIn(0, texto.length), fim.coerceIn(0, texto.length)), composition = null)
    }

    /** A seleção que cresce enquanto a tela rola. */
    internal fun mostrarSelecao(novo: TextFieldValue) {
        if (novo.text == texto && novo.selection != valor.selection) valor = novo
    }

    fun desfazer() = voltar(feitos, desfeitos)
    fun refazer() = voltar(desfeitos, feitos)

    private fun voltar(de: ArrayDeque<Passo>, para: ArrayDeque<Passo>) {
        val passo = de.removeLastOrNull() ?: return
        para.addLast(Passo(valor.text, valor.selection))
        valor = TextFieldValue(passo.texto, passo.selecao)
        digitandoDesde = Tipo.OUTRO
        atualizarBotoes()
    }

    private fun guardar(antes: TextFieldValue) {
        feitos.addLast(Passo(antes.text, antes.selection))
        // Limita pela memória, não só pela quantidade: notas longas pesam a cada passo.
        while (feitos.size > 1 && (feitos.size > 300 || feitos.sumOf { it.texto.length.toLong() } > 8_000_000)) feitos.removeFirst()
    }

    private fun limparRefazer() {
        desfeitos.clear()
        atualizarBotoes()
    }

    private fun atualizarBotoes() {
        podeDesfazer = feitos.isNotEmpty()
        podeRefazer = desfeitos.isNotEmpty()
    }

    private fun inseriuQuebra(antes: TextFieldValue, novo: TextFieldValue): Boolean {
        val cursor = novo.selection.start
        return antes.selection.collapsed && novo.selection.collapsed && cursor > 0 &&
            novo.text.length == antes.text.length + 1 && novo.text[cursor - 1] == '\n' &&
            antes.text.regionMatches(0, novo.text, 0, cursor - 1) &&
            antes.text.regionMatches(cursor - 1, novo.text, cursor, novo.text.length - cursor)
    }

    companion object {
        /**
         * Para criar fora da thread principal. Um estado do Compose criado direto em outra thread pode ainda não existir
         * para a tela que o lê logo em seguida, e o app fecharia; criado dentro de um snapshot, vale para todas.
         */
        fun novo(texto: String, titulo: String = "", detalhesIniciais: Detalhes = Detalhes()): EstadoEditor =
            Snapshot.withMutableSnapshot { EstadoEditor(texto, titulo, detalhesIniciais) }
    }

    private fun TextFieldValue.edicao() = Edicao(text, selection.min, selection.max)
    private fun Edicao.valor() = TextFieldValue(texto, TextRange(inicio, fim))
}

/** Ocorrências de [termo], sem diferenciar maiúsculas. */
fun ocorrencias(texto: String, termo: String): List<IntRange> {
    if (termo.isEmpty()) return emptyList()
    return generateSequence(texto.indexOf(termo, 0, ignoreCase = true)) { texto.indexOf(termo, it + termo.length, ignoreCase = true) }
        .takeWhile { it >= 0 }.map { it until it + termo.length }.toList()
}

fun substituirTudo(e: Edicao, termo: String, por: String): Edicao {
    val achados = ocorrencias(e.texto, termo)
    if (achados.isEmpty()) return e
    val novo = StringBuilder(e.texto)
    achados.asReversed().forEach { novo.replace(it.first, it.last + 1, por) }
    return Edicao(novo.toString(), e.inicio.coerceAtMost(novo.length))
}

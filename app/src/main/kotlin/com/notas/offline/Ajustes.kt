package com.notas.offline

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Os nomes que o app pode ter na tela inicial, escolhidos em 26/12/2026. [chave] entra no nome do ícone no manifesto. */
enum class NomeDoApp(val nome: String, val chave: String) {
    NOTAS("Notas", ""),
    ANOTA_AI("Anota Aí", "AnotaAi"),
    CADERNO("Caderno", "Caderno"),
    FICHARIO("Fichário", "Fichario"),
    ENCICLOPEDIA("Enciclopédia", "Enciclopedia"),
    WIKI("Wiki", "Wiki"),
    ACERVO("Acervo", "Acervo"),
    GUARDEI("Guardei", "Guardei"),
    ACERVY("Acervy", "Acervy"),
    ANOTEI_E_ESQUECI("Anotei e Esqueci", "AnoteiEEsqueci"),
    WIKIPOBRE("Wikipobre, a Enciclopédia Livre", "Wikipobre"),
    /** Tem uma foto no lugar do ícone, que não acompanha a cor de destaque. */
    ANOTADO_AMORE("Anotado amore", "AnotadoAmore"),
}

/** Preferências do aparelho que não são de aparência. A tela chama [carregar] ao ser criada. */
object Ajustes {
    var nomeDoApp by mutableStateOf(NomeDoApp.NOTAS)
        private set

    /** O app abre na aba Notas, e não na Entrada. */
    var abrirNasNotas by mutableStateOf(false)
        private set

    /** O sumário sai da barra da nota e vai para o menu de três pontos. */
    var sumarioNoMenu by mutableStateOf(false)
        private set

    /** Na leitura, o texto das caixas marcadas aparece riscado. O arquivo não muda. */
    var riscarMarcados by mutableStateOf(false)
        private set

    private fun preferencias(contexto: Context) = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun carregar(contexto: Context) = preferencias(contexto).run {
        nomeDoApp = getString("nome", null).let { guardado -> NomeDoApp.entries.firstOrNull { it.name == guardado } } ?: NomeDoApp.NOTAS
        abrirNasNotas = getBoolean("abrir_na_wiki", false)
        sumarioNoMenu = getBoolean("sumario_no_menu", false)
        riscarMarcados = getBoolean("riscar_marcados", false)
    }

    fun mudarNome(contexto: Context, novo: NomeDoApp) {
        nomeDoApp = novo
        preferencias(contexto).edit().putString("nome", novo.name).apply()
    }

    fun mudarAbertura(contexto: Context, nasNotas: Boolean) {
        abrirNasNotas = nasNotas
        preferencias(contexto).edit().putBoolean("abrir_na_wiki", nasNotas).apply()
    }

    fun mudarSumario(contexto: Context, noMenu: Boolean) {
        sumarioNoMenu = noMenu
        preferencias(contexto).edit().putBoolean("sumario_no_menu", noMenu).apply()
    }

    fun mudarRiscar(contexto: Context, riscar: Boolean) {
        riscarMarcados = riscar
        preferencias(contexto).edit().putBoolean("riscar_marcados", riscar).apply()
    }
}

package com.experimentoslcs.wikilocal

import android.app.UiModeManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** [modoNoturno] é o que o Android recebe. */
enum class Tema(val nome: String, val modoNoturno: Int) {
    CLARO("Claro", UiModeManager.MODE_NIGHT_NO),
    ESCURO("Escuro", UiModeManager.MODE_NIGHT_YES),
    AMOLED("AMOLED", UiModeManager.MODE_NIGHT_YES),
}

/** Cores de destaque, escolhidas em 25/12/2026. */
enum class Destaque(val nome: String, val argb: Int) {
    AZUL("Azul", 0xFF1A73E9.toInt()),
    CIANO("Ciano", 0xFF0097B2.toInt()),
    TURQUESA("Turquesa", 0xFF00887A.toInt()),
    VERDE("Verde", 0xFF2D9E44.toInt()),
    LIMA("Lima", 0xFF799A01.toInt()),
    AMARELO("Amarelo", 0xFFD6A000.toInt()),
    LARANJA("Laranja", 0xFFEF6C1A.toInt()),
    VERMELHO("Vermelho", 0xFFDC3546.toInt()),
    ROSA("Rosa", 0xFFD63384.toInt()),
    VIOLETA("Violeta", 0xFF7C4DFF.toInt()),
}

/** Tema e cor do app, uma preferência do aparelho. Cada tela chama [carregar] ao ser criada. */
object Aparencia {
    var tema by mutableStateOf(Tema.CLARO)
        private set

    var destaque by mutableStateOf(Destaque.AZUL)
        private set

    /** Fundo da nota com cor própria que ocupa a tela; nulo quando vale o do tema. */
    var fundoDaNota: Color? by mutableStateOf(null)

    private fun preferencias(contexto: Context) = contexto.getSharedPreferences("aparencia", Context.MODE_PRIVATE)

    fun carregar(contexto: Context) {
        val guardadas = preferencias(contexto)
        val guardado = guardadas.getString("tema", null).let { nome -> Tema.entries.firstOrNull { it.name == nome } }
        // Sem escolha ainda, o app começa no modo em que o aparelho está e fica nele.
        if (guardado != null) tema = guardado else mudarTema(contexto, if (contexto.resources.configuration.isNightModeActive) Tema.ESCURO else Tema.CLARO)
        destaque = guardadas.getString("destaque", null).let { nome -> Destaque.entries.firstOrNull { it.name == nome } } ?: Destaque.AZUL
    }

    fun mudarTema(contexto: Context, novo: Tema) {
        tema = novo
        preferencias(contexto).edit().putString("tema", novo.name).apply()
        // O Android guarda a escolha e a aplica também à abertura do app, às barras do sistema e ao visor de PDF.
        contexto.getSystemService(UiModeManager::class.java).setApplicationNightMode(novo.modoNoturno)
    }

    fun mudarDestaque(contexto: Context, novo: Destaque) {
        destaque = novo
        preferencias(contexto).edit().putString("destaque", novo.name).apply()
    }
}

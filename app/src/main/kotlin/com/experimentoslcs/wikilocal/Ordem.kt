package com.experimentoslcs.wikilocal

import androidx.annotation.DrawableRes
import com.experimentoslcs.wikilocal.indexgraph.Achado
import com.experimentoslcs.wikilocal.indexgraph.Modelos
import java.text.Collator
import java.util.Locale

/** Opções do ícone do app. */
enum class Atalho(val chave: String) { NOTA("nota"), FOTO("foto"), BUSCA("busca") }

enum class Ordem(val nome: String) {
    RECENTES("Alteradas há pouco primeiro"),
    ANTIGAS("Alteradas há mais tempo primeiro"),
    NOME("Nome, de A a Z"),
    TIPO("Tipo: receitas, manuais e outras"),
}

/** Como as notas aparecem na Entrada e na Wiki. Cada aba guarda a própria escolha. */
enum class Visualizacao(val nome: String, @param:DrawableRes val icone: Int) {
    LISTA("Lista", R.drawable.ic_table_rows),
    /** Dois por linha, todos da mesma altura. */
    CARTOES("Cartões", R.drawable.ic_grid_view),
    /** Dois por linha, cada um com a altura de que precisa. */
    MURAL("Mural", R.drawable.ic_dashboard),
}

/** Na ordem padrão, uma busca continua com o que combina melhor primeiro. As fixadas só sobem sem texto na busca. */
fun ordenar(achados: List<Achado>, ordem: Ordem, fixadas: Set<String>, comTexto: Boolean): List<Achado> {
    val alfabeto = Collator.getInstance(Locale.forLanguageTag("pt-BR"))
    val porNome = Comparator<Achado> { a, b -> alfabeto.compare(a.documento.titulo, b.documento.titulo) }
    val emOrdem = when (ordem) {
        Ordem.RECENTES -> achados
        Ordem.ANTIGAS -> achados.sortedBy { it.documento.modificadoEmMs }
        Ordem.NOME -> achados.sortedWith(porNome)
        Ordem.TIPO -> achados.sortedWith(
            compareBy<Achado> { a -> Modelos.EMBUTIDOS.indexOfFirst { it.tipo == a.documento.tipo }.let { if (it < 0) Int.MAX_VALUE else it } }.then(porNome),
        )
    }
    return if (comTexto) emOrdem else emOrdem.sortedBy { it.documento.id?.texto !in fixadas }
}

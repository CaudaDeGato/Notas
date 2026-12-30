package com.experimentoslcs.wikilocal

/**
 * As dez cores que uma nota pode ter. O tom forte é dado em OKLCH, um para o Claro e outro para o Escuro e o AMOLED; os
 * outros tons saem do matiz.
 */
enum class Tom(
    val nome: String, val matiz: Double,
    val claridade: Double, val croma: Double,
    val claridadeNoEscuro: Double, val cromaNoEscuro: Double,
) {
    VERMELHO("Vermelho", 20.0, .55, .19, .375, .125),
    LARANJA("Laranja", 47.0, .72, .17, .42, .11),
    AMARELO("Amarelo", 85.0, .80, .16, .43, .09),
    LIMA("Lima", 122.0, .76, .17, .41, .1),
    VERDE("Verde", 147.0, .53, .15, .38, .09),
    TURQUESA("Turquesa", 180.0, .53, .1, .38, .075),
    CIANO("Ciano", 215.0, .53, .11, .38, .075),
    AZUL("Azul", 258.0, .55, .19, .38, .12),
    VIOLETA("Violeta", 290.0, .54, .21, .38, .15),
    ROSA("Rosa", 355.0, .56, .2, .39, .13),
}

/**
 * Cor própria de uma nota. Ela não acompanha o tema nem o destaque do app. Na versão normal, o cartão e as barras são
 * fortes sobre um fundo fraco; na [invertida], o contrário.
 */
data class CorDaNota(val tom: Tom, val tema: Tema, val invertida: Boolean = false) {
    /**
     * Nas listas, a invertida só precisa de borda onde o cartão se confunde com o fundo do app: a clara no tema Claro, a escura
     * nos outros dois. Regra aprovada em 26/12/2026.
     */
    fun pedeBorda(temaDoApp: Tema) = invertida && (tema == Tema.CLARO) == (temaDoApp == Tema.CLARO)

    /** Uma linha de `_sistema/cores.json`. */
    fun escrita(id: String) = listOfNotNull(id, tom.name.lowercase(), tema.name.lowercase(), "invertida".takeIf { invertida }).joinToString(" ")

    companion object {
        /** O ID da nota de uma linha, mesmo que o resto dela não faça sentido para esta versão do app. */
        fun idDe(linha: String) = linha.substringBefore(' ')

        fun ler(linhas: List<String>): Map<String, CorDaNota> = linhas.mapNotNull { linha ->
            val partes = linha.split(' ')
            val tom = Tom.entries.firstOrNull { it.name.lowercase() == partes.getOrNull(1) }
            val tema = Tema.entries.firstOrNull { it.name.lowercase() == partes.getOrNull(2) }
            if (tom == null || tema == null) null else partes[0] to CorDaNota(tom, tema, partes.getOrNull(3) == "invertida")
        }.toMap()
    }
}

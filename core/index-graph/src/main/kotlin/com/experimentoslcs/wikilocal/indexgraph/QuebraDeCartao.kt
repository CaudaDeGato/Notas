package com.experimentoslcs.wikilocal.indexgraph

/**
 * `&nc;` sozinho em uma linha: na leitura, o que vem depois começa em outro cartão. Não é Markdown nem um código de HTML;
 * é uma marca só deste app, ideia de 26/12/2026.
 */
object QuebraDeCartao {
    const val MARCA = "&nc;"
    private val LINHA = Regex(" {0,3}&nc;\\s*")

    fun ehMarca(linha: String) = LINHA.matches(linha)

    /** Põe [por] no lugar de cada marca. O número de linhas não muda, e o que está em bloco de código fica como está. */
    fun trocar(markdown: String, por: String): String = trocarLinhas(markdown, MARCA) { if (ehMarca(it)) por else it }

    /** O texto sem esta marca e sem as de [CartaoQueFecha], para listas, busca e compartilhar. */
    fun tirar(markdown: String) = CartaoQueFecha.tirar(trocar(markdown, ""))

    /** Um bloco de código sem fim engoliria o que viesse depois dele; aqui ele ganha a cerca que falta. */
    fun fecharCodigo(markdown: String): String = LeitorLinks.cercaAberta(markdown)?.let { "$markdown\n$it" } ?: markdown
}

/**
 * `&fca;` ou `&fcf;` sozinho em uma linha: o cartão em que está ganha uma seta que o fecha até sobrar a primeira linha. A marca
 * diz também como ele está, aberto ou fechado, e a seta troca uma pela outra. Ideia de 26/12/2026.
 */
object CartaoQueFecha {
    const val ABERTO = "&fca;"
    const val FECHADO = "&fcf;"
    private const val COMECO = "&fc"
    private val LINHA = Regex("( {0,3}&fc)([af])(;\\s*)")

    fun ehMarca(linha: String) = LINHA.matches(linha)

    /** A linha com a outra marca, ou nulo se não houver uma nela. */
    fun trocar(linha: String): String? = LINHA.matchEntire(linha)?.destructured?.let { (antes, estado, depois) -> antes + (if (estado == "a") "f" else "a") + depois }

    /** A linha de cada marca, contada do zero, e se ela é a de fechado. */
    fun encontrar(markdown: String): List<Pair<Int, Boolean>> = if (COMECO !in markdown) emptyList()
    else LeitorLinks.linhas(markdown).mapIndexedNotNull { i, (linha, emCodigo) -> if (emCodigo || !ehMarca(linha)) null else i to (FECHADO in linha) }

    fun tirar(markdown: String) = trocarLinhas(markdown, COMECO) { if (ehMarca(it)) "" else it }
}

private fun trocarLinhas(markdown: String, procura: String, mudar: (String) -> String): String = if (procura !in markdown) markdown
else LeitorLinks.linhas(markdown).joinToString("\n") { (linha, emCodigo) -> if (emCodigo) linha else mudar(linha) }

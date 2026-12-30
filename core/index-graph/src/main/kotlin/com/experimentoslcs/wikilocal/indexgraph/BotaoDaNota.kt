package com.experimentoslcs.wikilocal.indexgraph

/**
 * Um botão escrito na nota, sozinho em uma linha: `&bcopiar; texto | nome`, `&blink; endereço | nome` ou
 * `&bnota; [[id|título]] | nome`. O nome é opcional. São marcas só deste app, ideia de 30/12/2026; o "b" é de botão.
 */
data class BotaoDaNota(val tipo: Tipo, val conteudo: String, val nome: String? = null) {
    enum class Tipo(val marca: String) { COPIAR("&bcopiar;"), LINK("&blink;"), NOTA("&bnota;") }

    /** A nota que um botão [Tipo.NOTA] abre. */
    val link: LinkInterno? by lazy { if (tipo == Tipo.NOTA) LeitorLinks.encontrar(conteudo).singleOrNull() else null }

    /** O que se lê no botão. */
    val rotulo: String get() = nome ?: when (tipo) {
        Tipo.COPIAR -> conteudo
        Tipo.LINK -> conteudo.replace(Regex("^https?://"), "").removeSuffix("/")
        Tipo.NOTA -> link?.rotulo.orEmpty()
    }

    val endereco: String get() = completarEndereco(conteudo)

    /** O botão em texto comum, com o que ele guarda, para onde não dá para tocar. */
    fun porExtenso(): String = when (tipo) {
        Tipo.COPIAR -> if (nome == null) conteudo else "$nome: $conteudo"
        Tipo.LINK -> if (nome == null) endereco else "$nome: $endereco"
        Tipo.NOTA -> rotulo
    }

    /** A linha que vai para a nota. */
    fun paraTexto(): String {
        val limpo = nome?.replace('|', '/')?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        val simples = "${tipo.marca} ${conteudo.trim()}"
        if (limpo.isNotEmpty()) return "$simples | $limpo"
        // Uma barra dentro do próprio conteúdo separaria um nome que não existe; a do fim diz que não há nome.
        return if (ler(simples)?.nome == null) simples else "$simples |"
    }

    companion object {
        private const val COMECO = "&b"
        private val LINHA = Regex(" {0,3}&b(copiar|link|nota);\\s*(.*?)\\s*")
        private val COM_NOME = Regex("(.*\\S)\\s+\\|(?:\\s+(.*))?")
        private val SEM_NOME = Regex("(.*)()")
        private val NOTA = Regex("(\\[\\[[^\\[\\]]+]])(?:\\s*\\|\\s*(.*))?")
        private const val ABRE = '\uE010'
        private const val FECHA = '\uE011'
        private val GUARDADO = Regex("$ABRE(\\d+)$FECHA")

        /** O botão desta linha. Nulo se não houver marca, ou se faltar o que copiar ou abrir: aí ela aparece como foi escrita. */
        fun ler(linha: String): BotaoDaNota? {
            val (nomeDoTipo, resto) = LINHA.matchEntire(linha)?.destructured ?: return null
            val tipo = Tipo.entries.first { it.marca == "&b$nomeDoTipo;" }
            val (conteudo, nome) = if (tipo == Tipo.NOTA) NOTA.matchEntire(resto)?.destructured ?: return null
            else COM_NOME.matchEntire(resto)?.destructured ?: SEM_NOME.matchEntire(resto)!!.destructured
            if (conteudo.isEmpty() || conteudo == "|" || conteudo.startsWith("| ")) return null
            if (tipo == Tipo.LINK && conteudo.any { it.isWhitespace() }) return null
            return BotaoDaNota(tipo, conteudo, nome.trim().ifEmpty { null })
        }

        /** Os botões do texto e a linha de cada um, contada do zero. Em bloco de código não há botão. */
        fun encontrar(markdown: String): Map<Int, BotaoDaNota> = if (COMECO !in markdown) emptyMap()
        else buildMap { LeitorLinks.linhas(markdown).forEachIndexed { i, (linha, emCodigo) -> if (!emCodigo) ler(linha)?.let { put(i, it) } } }

        /** O número de linhas não muda. */
        fun trocar(markdown: String, por: (BotaoDaNota) -> String): String {
            val botoes = encontrar(markdown)
            return if (botoes.isEmpty()) markdown else markdown.split('\n').mapIndexed { i, linha -> botoes[i]?.let(por) ?: linha }.joinToString("\n")
        }

        /** Tira os botões do caminho de [tratar], que mexeria no que eles guardam, e depois põe [por] no lugar de cada um. */
        internal fun protegendo(markdown: String, por: (BotaoDaNota) -> String, tratar: (String) -> String): String {
            val botoes = mutableListOf<BotaoDaNota>()
            val tratado = tratar(trocar(markdown) { botoes += it; "$ABRE${botoes.lastIndex}$FECHA" })
            return GUARDADO.replace(tratado) { m -> botoes.getOrNull(m.groupValues[1].toInt())?.let(por) ?: m.value }
        }

        /** Põe `https://` no que foi escrito sem isso, como `exemplo.com` e `exemplo.com:8080`. */
        fun completarEndereco(texto: String) =
            if (Regex("[a-zA-Z][\\w+.-]*:.*").matches(texto) && !Regex("[\\w-]+(?:\\.[\\w-]+)+:\\d+(?:/.*)?").matches(texto)) texto else "https://$texto"
    }
}

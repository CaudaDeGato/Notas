package com.experimentoslcs.wikilocal.indexgraph

/** Trecho do destino para onde o link aponta (seção 3.2). */
sealed interface Recorte {
    data class Pagina(val numero: Int) : Recorte
    data class Secao(val slug: String) : Recorte
    data class Tempo(val segundos: Int) : Recorte

    /** Recorte reconhecido, mas com valor ilegível: abre o arquivo inteiro e vai para Pendências. */
    data class Ilegivel(val texto: String) : Recorte
}

/**
 * Um `[[id|rótulo#recorte]]` encontrado no texto. [id] é nulo em links escritos à mão só com o nome,
 * que contam como quebrados até serem relinkados.
 */
data class LinkInterno(
    val id: IdEstavel?,
    val rotulo: String,
    val recorte: Recorte?,
    val posicao: IntRange = IntRange.EMPTY,
) {
    fun paraTexto(): String {
        val fim = when (recorte) {
            null -> ""
            is Recorte.Pagina -> "#pag=${recorte.numero}"
            is Recorte.Secao -> "#sec=${recorte.slug}"
            is Recorte.Tempo -> "#t=" + tempo(recorte.segundos)
            is Recorte.Ilegivel -> "#${recorte.texto}"
        }
        // Esses caracteres encerrariam o link antes da hora.
        val seguro = rotulo.replace(Regex("[\\[\\]|\\r\\n]+"), " ").trim()
        return if (id == null) "[[$seguro$fim]]" else "[[$id|$seguro$fim]]"
    }

    private fun tempo(total: Int): String {
        val h = total / 3600
        return (if (h > 0) "%02dh".format(h) else "") + "%02dm%02ds".format(total / 60 % 60, total % 60)
    }
}

object LeitorLinks {
    private val LINK = Regex("\\[\\[([^\\[\\]\\r\\n]+)]]")
    private val RECORTE = Regex("#((pag|sec|t)=([^#]*))$")
    private val TEMPO = Regex("(?:(\\d{1,3})h)?(?:(\\d{1,4})m)?(?:(\\d{1,5})s)?")
    private val CERCA = Regex(" {0,3}(`{3,}|~{3,}).*")
    private val CODIGO = Regex("(`+)(?!`).*?(?<!`)\\1(?!`)")

    /** Links do texto, em ordem, ignorando os que estão dentro de blocos ou trechos de código. */
    fun encontrar(markdown: String): List<LinkInterno> {
        val saida = mutableListOf<LinkInterno>()
        var inicio = 0
        for ((linha, emCodigo) in linhas(markdown)) {
            if (!emCodigo) {
                val codigo = trechosDeCodigo(linha)
                LINK.findAll(linha).filter { m -> codigo.none { m.range.first in it } }.forEach { m ->
                    saida += interpretar(m.groupValues[1])
                        .copy(posicao = (inicio + m.range.first)..(inicio + m.range.last))
                }
            }
            inicio += linha.length + 1
        }
        return saida
    }

    /** Cada linha, com verdadeiro nas que fazem parte de um bloco de código, contando as cercas. */
    internal fun linhas(markdown: String): List<Pair<String, Boolean>> = comCercas(markdown).first

    /** A cerca de um bloco de código que não termina, ou nulo. */
    internal fun cercaAberta(markdown: String): String? = comCercas(markdown).second

    private fun comCercas(markdown: String): Pair<List<Pair<String, Boolean>>, String?> {
        var cerca: String? = null
        val linhas = markdown.split('\n').map { linha ->
            val marca = CERCA.matchEntire(linha.removeSuffix("\r"))?.groupValues?.get(1)
            val aberta = cerca
            if (aberta != null) {
                val fecha = marca != null && marca[0] == aberta[0] && marca.length >= aberta.length && linha.trim().all { it == aberta[0] }
                if (fecha) cerca = null
            } else cerca = marca
            linha to (aberta != null || marca != null)
        }
        return linhas to cerca
    }

    internal fun trechosDeCodigo(linha: String): List<IntRange> = CODIGO.findAll(linha).map { it.range }.toList()

    private fun interpretar(conteudo: String): LinkInterno {
        val achado = RECORTE.find(conteudo)
        val semRecorte = if (achado == null) conteudo else conteudo.substring(0, achado.range.first)
        val recorte = achado?.let { recorte(it.groupValues[1], it.groupValues[2], it.groupValues[3].trim()) }
        val id = IdEstavel.lerOuNulo(semRecorte.substringBefore('|'))
        val rotulo = if (id == null) semRecorte.substringAfter('|') else semRecorte.substringAfter('|', id.texto)
        return LinkInterno(id, rotulo.trim(), recorte)
    }

    private fun recorte(texto: String, tipo: String, valor: String): Recorte = when (tipo) {
        "pag" -> valor.toIntOrNull()?.takeIf { it > 0 }?.let(Recorte::Pagina)
        "sec" -> NomeArquivo.slug(valor).takeIf { it.isNotEmpty() }?.let(Recorte::Secao)
        else -> TEMPO.matchEntire(valor)?.takeIf { valor.isNotEmpty() }?.destructured?.let { (h, m, s) ->
            Recorte.Tempo((h.toIntOrNull() ?: 0) * 3600 + (m.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0))
        }
    } ?: Recorte.Ilegivel(texto)
}

/** Títulos `#` a `######` de uma nota, já no formato usado por `#sec=`. */
fun secoes(markdown: String): Set<String> {
    var emCodigo = false
    return markdown.lineSequence().mapNotNull { linha ->
        if (linha.trimStart().startsWith("```") || linha.trimStart().startsWith("~~~")) emCodigo = !emCodigo
        if (emCodigo) null
        else Regex(" {0,3}#{1,6}\\s+(.+?)\\s*#*\\s*").matchEntire(linha)?.let { NomeArquivo.slug(it.groupValues[1]) }
    }.toSet()
}

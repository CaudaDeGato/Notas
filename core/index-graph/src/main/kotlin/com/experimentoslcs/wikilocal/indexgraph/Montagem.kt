package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import java.net.URLDecoder

/** Um título `#` com tudo o que está sob ele. [inicio] é a linha do título; [fim], a primeira linha depois da seção. */
data class SecaoDaNota(val nivel: Int, val titulo: String, val inicio: Int, val fim: Int) {
    val slug: String get() = NomeArquivo.slug(titulo)
}

/** Operações sobre o texto de uma nota para juntar e separar. Blocos e trechos de código nunca são alterados. */
object Montagem {
    private val TITULO = Regex("^( {0,3})(#{1,6})(\\s+(.+?)\\s*#*\\s*)$")
    private val ENDERECO = Regex("(]\\()(?:<([^>]*)>|([^)\\s<][^)\\s]*))")
    private val EXTERNO = Regex("^(?:[A-Za-z][A-Za-z0-9+.-]*:|#|/).*")
    /** Só o que é mesmo um recorte: `#` também pode fazer parte do nome do arquivo. */
    private val RECORTE = Regex("#(?:pag|sec|t)=[^#]*$|(?<=\\.md)#[^#]*$")
    private val NOTA_DE_RODAPE = Regex("\\[\\^([^\\]\\s]+)]")
    private val DEFINICAO = Regex("^ {0,3}\\[\\^([^\\]\\s]+)]:.*")

    fun secoes(corpo: String): List<SecaoDaNota> {
        val linhas = LeitorLinks.linhas(corpo)
        val titulos = linhas.mapIndexedNotNull { i, (linha, emCodigo) ->
            if (emCodigo) null else TITULO.matchEntire(linha)?.let { Triple(i, it.groupValues[2].length, it.groupValues[4]) }
        }
        return titulos.mapIndexed { n, (i, nivel, titulo) ->
            SecaoDaNota(nivel, titulo, i, titulos.drop(n + 1).firstOrNull { it.second <= nivel }?.first ?: linhas.size)
        }
    }

    // --- Links e endereços ---

    /** Troca os links internos para os quais [mudar] devolve outro. */
    fun trocarLinks(corpo: String, mudar: (LinkInterno) -> LinkInterno?): String {
        val saida = StringBuilder(corpo)
        LeitorLinks.encontrar(corpo).asReversed().forEach { link ->
            mudar(link)?.let { saida.replace(link.posicao.first, link.posicao.last + 1, it.paraTexto()) }
        }
        return saida.toString()
    }

    /** Arquivos citados por endereço relativo, vistos da pasta [base]. */
    fun citados(corpo: String, base: CaminhoWiki): Set<CaminhoWiki> = buildSet {
        trocarEnderecos(corpo) { endereco -> resolver(base, endereco)?.let { add(it.first) }; null }
    }

    /** Refaz os endereços relativos de um texto que passa da pasta [de] para a pasta [para]. [levados] são os arquivos copiados junto, com o nome novo. */
    fun mudarDePasta(corpo: String, de: CaminhoWiki, para: CaminhoWiki, levados: Map<CaminhoWiki, String> = emptyMap()): String {
        if (de == para && levados.isEmpty()) return corpo
        return trocarEnderecos(corpo) { endereco ->
            val (alvo, recorte) = resolver(de, endereco) ?: return@trocarEnderecos null
            (levados[alvo] ?: relativo(para, alvo)) + recorte
        }
    }

    private fun trocarEnderecos(corpo: String, mudar: (String) -> String?) = trocar(corpo, ENDERECO) { m ->
        val endereco = m.groupValues[2] + m.groupValues[3]
        val novo = if (endereco.isEmpty() || EXTERNO.matches(endereco)) null else mudar(endereco)
        if (novo == null) m.value else m.groupValues[1] + if (novo.any { it.isWhitespace() || it in "()" }) "<$novo>" else novo
    }

    private fun resolver(base: CaminhoWiki, endereco: String): Pair<CaminhoWiki, String>? {
        val recorte = RECORTE.find(endereco)?.value.orEmpty()
        val limpo = endereco.removeSuffix(recorte)
        val lido = try { URLDecoder.decode(limpo.replace("+", "%2B"), "UTF-8") } catch (_: IllegalArgumentException) { limpo }
        val partes = base.partes.toMutableList()
        lido.split('/').forEach {
            when (it) {
                "", "." -> Unit
                ".." -> if (partes.removeLastOrNull() == null) return null
                else -> partes += it
            }
        }
        return try { CaminhoWiki.de(partes.joinToString("/")) to recorte } catch (_: IllegalArgumentException) { null }
    }

    private fun relativo(base: CaminhoWiki, alvo: CaminhoWiki): String {
        val comum = base.partes.zip(alvo.partes).takeWhile { (a, b) -> a == b }.size
        return (List(base.partes.size - comum) { ".." } + alvo.partes.drop(comum)).joinToString("/").replace("%", "%25")
    }

    // --- Juntar ---

    /** Nota que entra em outra. [linhas] são os campos dela, que não cabem nos campos da principal. */
    class Parte(val titulo: String, val linhas: List<String>, val corpo: String)

    class Juntada(val corpo: String, private val titulos: List<String>, private val secoes: List<Set<String>>) {
        /** Onde foi parar a seção [slug] da parte [i]; sem seção, ou se o nome já existia na nota, o começo da parte. */
        fun secao(i: Int, slug: String?): String = slug?.takeIf { it in secoes[i] } ?: titulos[i]
    }

    /** Cada parte vira uma seção `##` no fim da principal, com os títulos dela um degrau abaixo. */
    fun juntar(principal: String, partes: List<Parte>): Juntada {
        val saida = StringBuilder(principal.trimEnd())
        val usadas = secoes(principal).map { it.slug }.toMutableSet()
        val rodapes = NOTA_DE_RODAPE.findAll(principal).map { it.groupValues[1] }.toMutableSet()
        val titulos = mutableListOf<String>()
        val secoesLivres = mutableListOf<Set<String>>()
        partes.forEach { parte ->
            val limpo = parte.titulo.replace(Regex("[\\r\\n]+"), " ").trim().ifEmpty { "Sem título" }
            val titulo = generateSequence(1) { it + 1 }.map { if (it == 1) limpo else "$limpo ($it)" }.first { NomeArquivo.slug(it) !in usadas }
            usadas += NomeArquivo.slug(titulo)
            var corpo = semTituloRepetido(parte.corpo, parte.titulo)
            val internas = secoes(corpo)
            corpo = mudarNiveis(corpo, 3 - (internas.minOfOrNull { it.nivel } ?: 3))
            val renomeados = NOTA_DE_RODAPE.findAll(corpo).map { it.groupValues[1] }.toSet().filter { it in rodapes }
                .associateWith { r -> generateSequence(2) { it + 1 }.map { "$r-$it" }.first { it !in rodapes } }
            corpo = trocar(corpo, NOTA_DE_RODAPE) { m -> "[^${renomeados[m.groupValues[1]] ?: m.groupValues[1]}]" }
            rodapes += NOTA_DE_RODAPE.findAll(corpo).map { it.groupValues[1] }
            val livres = internas.map { it.slug }.toSet() - usadas
            usadas += livres
            titulos += NomeArquivo.slug(titulo)
            secoesLivres += livres
            if (saida.isNotEmpty()) saida.append("\n\n")
            saida.append("## ").append(titulo)
            if (parte.linhas.isNotEmpty()) saida.append("\n\n").append(parte.linhas.joinToString("\n") { "- $it" })
            // Uma nota pode começar em recuo de código; só as linhas vazias saem.
            corpo.trimEnd().lines().dropWhile { it.isBlank() }.joinToString("\n").let { if (it.isNotEmpty()) saida.append("\n\n").append(it) }
        }
        return Juntada(saida.append("\n").toString(), titulos, secoesLivres)
    }

    private fun semTituloRepetido(corpo: String, titulo: String): String {
        val primeira = secoes(corpo).firstOrNull() ?: return corpo
        val linhas = corpo.split('\n')
        val repete = primeira.nivel == 1 && primeira.slug == NomeArquivo.slug(titulo) && linhas.take(primeira.inicio).all { it.isBlank() }
        return if (repete) linhas.drop(primeira.inicio + 1).joinToString("\n") else corpo
    }

    private fun mudarNiveis(corpo: String, degraus: Int) = if (degraus == 0) corpo else trocar(corpo, TITULO) { m ->
        m.groupValues[1] + "#".repeat((m.groupValues[2].length + degraus).coerceIn(1, 6)) + m.groupValues[3]
    }

    // --- Separar ---

    /** [resto] ainda tem [MARCA] na linha em que entra o link para a nota nova. */
    class Separada(val nova: String, val resto: String) {
        /** Seções que só existem agora na nota nova. */
        val levadas: Set<String> = secoes(nova).map { it.slug }.toSet() - secoes(resto).map { it.slug }.toSet()
        fun restoCom(link: String) = resto.replace(MARCA, link)
    }

    fun separar(corpo: String, secao: SecaoDaNota): Separada {
        val linhas = corpo.split('\n')
        val pedaco = linhas.subList(secao.inicio + 1, secao.fim).joinToString("\n").trim('\n', ' ')
        val antes = linhas.take(secao.inicio).joinToString("\n").trimEnd()
        val depois = linhas.drop(secao.fim).joinToString("\n").trim('\n')
        val resto = listOf(antes, MARCA, depois).filter { it.isNotBlank() }.joinToString("\n\n")
        val nivel = secoes(pedaco).minOfOrNull { it.nivel } ?: 2
        // Uma nota de rodapé citada dos dois lados precisa da definição nos dois.
        return Separada(comRodapes(mudarNiveis(pedaco, minOf(0, 2 - nivel)), corpo), comRodapes(resto, corpo))
    }

    private fun comRodapes(texto: String, original: String): String {
        fun definicoes(t: String) = LeitorLinks.linhas(t).filter { !it.second }.mapNotNull { (l, _) -> DEFINICAO.matchEntire(l)?.let { it.groupValues[1] to l } }.toMap()
        val aqui = definicoes(texto)
        val faltam = definicoes(original).filter { (nome, _) -> nome !in aqui && "[^$nome]" in texto }.values
        return texto.trimEnd() + "\n" + if (faltam.isEmpty()) "" else "\n" + faltam.joinToString("\n") + "\n"
    }

    const val MARCA = "\uE002"

    private fun trocar(corpo: String, padrao: Regex, mudar: (MatchResult) -> String): String =
        LeitorLinks.linhas(corpo).joinToString("\n") { (linha, emCodigo) ->
            if (emCodigo) return@joinToString linha
            val codigo = LeitorLinks.trechosDeCodigo(linha)
            padrao.replace(linha) { m -> if (codigo.any { m.range.first in it }) m.value else mudar(m) }
        }
}

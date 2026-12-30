package com.experimentoslcs.wikilocal.editorreader

import com.experimentoslcs.wikilocal.indexgraph.BotaoDaNota
import com.experimentoslcs.wikilocal.indexgraph.CartaoQueFecha
import com.experimentoslcs.wikilocal.indexgraph.LeitorLinks
import com.experimentoslcs.wikilocal.indexgraph.QuebraDeCartao
import java.net.URLEncoder

/** Texto com seleção. [inicio] e [fim] são iguais quando só há o cursor. */
data class Edicao(val texto: String, val inicio: Int, val fim: Int = inicio) {
    val selecionado: String get() = texto.substring(inicio, fim)

    internal fun trocar(de: Int, ate: Int, novo: String, inicio: Int, fim: Int = inicio) =
        Edicao(texto.replaceRange(de, ate, novo), inicio, fim)
}

enum class Lista { MARCADORES, NUMERADA, TAREFAS, CITACAO }

/** Operações de edição Markdown, sem depender da tela. */
object Comandos {
    private val LISTA = Regex("^(\\s*)(?:([-*+])\\s(?:\\[([ xX])]\\s)?|(\\d{1,9})([.)])\\s)")
    private val CITACAO = Regex("^\\s{0,3}(?:>\\s?)+")
    private val TITULO = Regex("^#{1,6}\\s+")

    /** Liga ou desliga negrito, itálico etc. Sem seleção, age na palavra do cursor. */
    fun envolver(e: Edicao, marca: String): Edicao {
        val m = marca.length
        val t = e.texto
        // Só a marca vazia em volta do cursor: desfaz.
        if (e.inicio == e.fim && temMarca(t, e.inicio, e.fim, marca)) {
            return e.trocar(e.inicio - m, e.fim + m, "", e.inicio - m)
        }
        var inicio = e.inicio
        var fim = e.fim
        if (inicio == fim) {
            while (inicio > 0 && t[inicio - 1].isLetterOrDigit()) inicio--
            while (fim < t.length && t[fim].isLetterOrDigit()) fim++
        } else {
            // Espaço junto da marca impede o Markdown de reconhecê-la.
            while (inicio < fim && t[inicio].isWhitespace()) inicio++
            while (fim > inicio && t[fim - 1].isWhitespace()) fim--
        }
        val dentro = t.substring(inicio, fim)
        val cursorSolto = e.inicio == e.fim
        return when {
            temMarca(t, inicio, fim, marca) -> {
                val c = e.inicio - m
                e.trocar(inicio - m, fim + m, dentro, if (cursorSolto) c else inicio - m, if (cursorSolto) c else fim - m)
            }
            dentro.length > 2 * m && temMarca(t, inicio + m, fim - m, marca) ->
                e.trocar(inicio, fim, dentro.substring(m, dentro.length - m), inicio, fim - 2 * m)
            else -> {
                val c = e.inicio + m
                e.trocar(inicio, fim, marca + dentro + marca, if (cursorSolto) c else inicio + m, if (cursorSolto) c else fim + m)
            }
        }
    }

    /** `*` sozinho não pode ser confundido com metade de `**`. */
    private fun temMarca(t: String, inicio: Int, fim: Int, marca: String): Boolean {
        val m = marca.length
        if (inicio < m || fim + m > t.length) return false
        if (!t.startsWith(marca, inicio - m) || !t.startsWith(marca, fim)) return false
        val c = marca[0]
        var antes = 0
        while (inicio - 1 - antes >= 0 && t[inicio - 1 - antes] == c) antes++
        var depois = 0
        while (fim + depois < t.length && t[fim + depois] == c) depois++
        val n = minOf(antes, depois)
        return if (c == '*' && m == 1) n % 2 == 1 else n >= m
    }

    /** Título do nível dado; repetir o mesmo nível volta a parágrafo. */
    fun titulo(e: Edicao, nivel: Int): Edicao = porLinha(e) { linha, _ ->
        val atual = TITULO.find(linha)?.value
        val corpo = linha.removePrefix(atual.orEmpty())
        if (atual?.trim()?.length == nivel) corpo else "#".repeat(nivel) + " " + corpo
    }

    /** Liga, troca ou desliga o tipo de lista das linhas selecionadas. */
    fun lista(e: Edicao, tipo: Lista): Edicao {
        val linhas = linhasDe(e).filter { it.isNotBlank() }
        val desligar = linhas.isNotEmpty() && linhas.all { tipoDe(it) == tipo }
        var numero = 0
        return porLinha(e) { linha, unica ->
            when {
                linha.isBlank() && !unica -> linha
                tipo == Lista.CITACAO -> if (desligar) linha.replaceFirst(Regex("^(\\s{0,3})>\\s?"), "$1") else "> $linha"
                else -> {
                    val achado = LISTA.find(linha)
                    val recuo = achado?.groupValues?.get(1) ?: linha.takeWhile { it == ' ' || it == '\t' }
                    val corpo = linha.substring(achado?.value?.length ?: recuo.length)
                    recuo + when {
                        desligar -> ""
                        tipo == Lista.MARCADORES -> "- "
                        tipo == Lista.TAREFAS -> "- [ ] "
                        else -> "${++numero}. "
                    } + corpo
                }
            }
        }.let(::renumerar)
    }

    private fun tipoDe(linha: String): Lista? {
        val g = LISTA.find(linha)?.groups ?: return if (CITACAO.containsMatchIn(linha)) Lista.CITACAO else null
        return when {
            g[4] != null -> Lista.NUMERADA
            g[3] != null -> Lista.TAREFAS
            else -> Lista.MARCADORES
        }
    }

    fun avancar(e: Edicao): Edicao = porLinha(e) { linha, unica -> if (linha.isBlank() && !unica) linha else RECUO + linha }.let(::renumerar)

    fun recuar(e: Edicao): Edicao = porLinha(e) { linha, _ ->
        if (linha.startsWith('\t')) linha.drop(1) else linha.drop(linha.take(RECUO.length).takeWhile { it == ' ' }.length)
    }.let(::renumerar)

    /** Troca as linhas selecionadas com a vizinha de cima (-1) ou de baixo (+1). */
    fun moverLinhas(e: Edicao, direcao: Int): Edicao {
        val (inicio, fim) = limites(e)
        val t = e.texto
        val bloco = t.substring(inicio, fim)
        return if (direcao < 0) {
            if (inicio == 0) return e
            val acima = t.lastIndexOf('\n', inicio - 2) + 1
            val vizinha = t.substring(acima, inicio - 1)
            val salto = vizinha.length + 1
            e.trocar(acima, fim, "$bloco\n$vizinha", e.inicio - salto, e.fim - salto)
        } else {
            if (fim == t.length) return e
            val abaixo = t.indexOf('\n', fim + 1).let { if (it < 0) t.length else it }
            val vizinha = t.substring(fim + 1, abaixo)
            val salto = vizinha.length + 1
            e.trocar(inicio, abaixo, "$vizinha\n$bloco", e.inicio + salto, e.fim + salto)
        }.let(::renumerar)
    }

    /**
     * Continuação automática depois de Enter. [e] já contém a quebra e o cursor está logo depois dela.
     * Em um item vazio, Enter encerra a lista. Devolve `null` se não houver nada a continuar.
     */
    fun aoQuebrarLinha(e: Edicao): Edicao? {
        if (e.inicio != e.fim || e.inicio == 0 || e.texto[e.inicio - 1] != '\n') return null
        val quebra = e.inicio - 1
        val comeco = e.texto.lastIndexOf('\n', quebra - 1).let { if (quebra == 0) 0 else it + 1 }
        val linha = e.texto.substring(comeco, quebra)
        if (emBlocoDeCodigo(e.texto, comeco)) {
            val recuo = linha.takeWhile { it == ' ' || it == '\t' }
            return if (recuo.isEmpty()) null else e.trocar(e.inicio, e.inicio, recuo, e.inicio + recuo.length)
        }
        val achado = LISTA.find(linha)
        val marca = achado?.value ?: CITACAO.find(linha)?.value ?: return null
        if (linha.substring(marca.length).isBlank()) return e.trocar(comeco, e.inicio, "", comeco)
        val nova = when {
            achado == null -> marca
            achado.groups[4] != null ->
                "${achado.groupValues[1]}${achado.groupValues[4].toLong() + 1}${achado.groupValues[5]} "
            achado.groups[3] != null -> "${achado.groupValues[1]}${achado.groupValues[2]} [ ] "
            else -> marca
        }
        return renumerar(e.trocar(e.inicio, e.inicio, nova, e.inicio + nova.length))
    }

    /** Insere um bloco em linhas próprias, com uma linha em branco antes e depois quando preciso. */
    fun bloco(e: Edicao, conteudo: String, cursorEm: Int = conteudo.length, selecionar: Int = 0): Edicao {
        val antes = e.texto.substring(0, e.inicio)
        val depois = e.texto.substring(e.fim)
        val prefixo = when {
            antes.isEmpty() || antes.endsWith("\n\n") -> ""
            antes.endsWith("\n") -> if (antes.isBlank()) "" else "\n"
            else -> "\n\n"
        }
        val sufixo = when {
            depois.isEmpty() -> "\n"
            depois.startsWith("\n\n") -> ""
            depois.startsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val cursor = e.inicio + prefixo.length + cursorEm
        return e.trocar(e.inicio, e.fim, prefixo + conteudo + sufixo, cursor, cursor + selecionar)
    }

    /** Um link sozinho no parágrafo aparece como cartão na leitura; o cursor fica no parágrafo seguinte. */
    fun linkEmCartao(e: Edicao, link: String): Edicao = bloco(e, "$link\n", cursorEm = link.length + 2)

    fun blocoDeCodigo(e: Edicao): Edicao {
        val dentro = e.selecionado.trim('\n')
        val cerca = "`".repeat(maxOf(3, (Regex("`+").findAll(dentro).maxOfOrNull { it.value.length } ?: 0) + 1))
        return bloco(e, "$cerca\n$dentro\n$cerca", cursorEm = cerca.length + 1 + dentro.length)
    }

    fun linhaHorizontal(e: Edicao): Edicao = bloco(e.copy(inicio = e.fim), "---", cursorEm = 4)

    fun inserir(e: Edicao, texto: String): Edicao = e.trocar(e.inicio, e.fim, texto, e.inicio + texto.length)

    fun linkExterno(e: Edicao, rotulo: String, endereco: String): Edicao {
        val texto = rotulo.ifBlank { endereco }.replace(Regex("([\\[\\]])"), "\\\\$1").replace('\n', ' ')
        val destino = if (endereco.any { it.isWhitespace() || it == '(' || it == ')' }) "<$endereco>" else endereco
        return inserir(e, "[$texto]($destino)")
    }

    /**
     * Põe o botão em uma linha só dele. Logo abaixo de outro, os dois ficam lado a lado na leitura. O que estava selecionado só
     * sai do texto quando era a linha inteira: no meio de uma frase, ela perderia um pedaço.
     */
    fun botao(e: Edicao, botao: BotaoDaNota): Edicao {
        fun ehBotao(linha: String) = BotaoDaNota.ler(linha) != null
        val onde = tabelaEm(e)?.fim ?: e.fim
        val inicio = e.texto.lastIndexOf('\n', onde - 1) + 1
        val fim = e.texto.indexOf('\n', onde).let { if (it < 0) e.texto.length else it }
        val linha = e.texto.substring(inicio, fim)
        val noLugar = linha.isBlank() || e.inicio in inicio..<e.fim && e.selecionado.trim() == linha.trim()
        val antes = e.texto.substring(0, inicio)
        val anterior = antes.removeSuffix("\n").substringAfterLast('\n')
        val prefixo = when {
            noLugar -> if (anterior.isBlank() || ehBotao(anterior)) "" else "\n"
            else -> if (ehBotao(linha)) "\n" else "\n\n"
        }
        val seguinte = e.texto.substring(fim).removePrefix("\n").substringBefore('\n')
        val sufixo = if (fim == e.texto.length || seguinte.isNotBlank() && !ehBotao(seguinte)) "\n" else ""
        val marca = prefixo + botao.paraTexto()
        val de = if (noLugar) inicio else fim
        return e.trocar(de, fim, marca + sufixo, de + marca.length + 1)
    }

    fun notaDeRodape(e: Edicao): Edicao {
        val numero = (Regex("\\[\\^(\\d{1,6})]").findAll(e.texto).maxOfOrNull { it.groupValues[1].toInt() } ?: 0) + 1
        val com = e.texto.replaceRange(e.fim, e.fim, "[^$numero]").trimEnd('\n')
        val texto = "$com\n\n[^$numero]: "
        return Edicao(texto, texto.length)
    }

    /** Espaço extra entre parágrafos; dentro de uma tabela, uma quebra de linha na célula. */
    fun linhaEmBranco(e: Edicao): Edicao {
        if (emTabela(e)) return naCelula(e, "<br>")
        return emLinhaPropria(e, ESPACO)
    }

    /** Na leitura, o que vem depois do cursor começa em outro cartão. */
    fun novoCartao(e: Edicao): Edicao {
        // Uma marca no meio da tabela a partiria em duas.
        val fim = tabelaEm(e)?.fim ?: e.fim
        return emLinhaPropria(e.copy(inicio = fim, fim = fim), QuebraDeCartao.MARCA)
    }

    /** Dá uma seta ao cartão do cursor, para ele fechar e abrir na leitura. Se ele já tem uma, seleciona a marca. */
    fun cartaoQueFecha(e: Edicao): Edicao {
        val linhas = e.texto.split('\n')
        val inicios = linhas.runningFold(0) { soma, linha -> soma + linha.length + 1 }
        val atual = linhas.indices.last { inicios[it] <= e.fim }
        val separadas = QuebraDeCartao.trocar(e.texto, "\uE002").split('\n')
        val doCartao = (separadas.take(atual).lastIndexOf("\uE002") + 1)..<(atual + separadas.drop(atual).indexOf("\uE002").let { if (it < 0) linhas.size - atual else it })
        CartaoQueFecha.encontrar(e.texto).firstOrNull { it.first in doCartao }?.let { (linha, _) ->
            val inicio = inicios[linha] + linhas[linha].indexOf('&')
            return e.copy(inicio = inicio, fim = inicio + CartaoQueFecha.ABERTO.length)
        }
        // No fim do parágrafo, para não partir a frase em que está o cursor.
        val ultima = (atual until linhas.size).takeWhile { it == atual || it in doCartao && linhas[it].isNotBlank() }.last()
        val fim = if (linhas[atual].isBlank()) e.fim else inicios[ultima] + linhas[ultima].length
        return emLinhaPropria(e.copy(inicio = fim, fim = fim), CartaoQueFecha.ABERTO)
    }

    /** Troca a marca de aberto pela de fechado, ou o contrário. Nulo se ela não está nesta linha. */
    fun alternarCartao(texto: String, linha: Int): String? {
        val linhas = texto.split('\n').toMutableList()
        linhas[linha] = linhas.getOrNull(linha)?.let(CartaoQueFecha::trocar) ?: return null
        return linhas.joinToString("\n")
    }

    private fun emLinhaPropria(e: Edicao, marca: String): Edicao {
        val antes = e.texto.substring(0, e.fim)
        val prefixo = if (antes.isBlank()) "" else "\n".repeat(2 - antes.takeLast(2).reversed().takeWhile { it == '\n' }.length)
        val sufixo = "\n".repeat(2 - e.texto.substring(e.fim).take(2).takeWhile { it == '\n' }.length)
        // O cursor fica no parágrafo seguinte.
        return e.trocar(e.fim, e.fim, prefixo + marca + sufixo, e.fim + prefixo.length + marca.length + 2)
    }

    /** Liga ou desliga o recuo do começo de cada parágrafo selecionado. */
    fun recuoNaPrimeiraLinha(e: Edicao): Edicao {
        if (emTabela(e)) return naCelula(e, RECUO_VISIVEL)
        fun marca(linha: String) = (LISTA.find(linha) ?: CITACAO.find(linha) ?: TITULO.find(linha))?.value.orEmpty()
        fun List<String>.comeca(i: Int) = this[i].isNotBlank() && (i == 0 || this[i - 1].isBlank())
        val linhas = linhasDe(e)
        val alvos = linhas.indices.filter { linhas.comeca(it) || linhas.size == 1 }
        val desligar = alvos.isNotEmpty() && alvos.all { linhas[it].startsWith(RECUO_VISIVEL, marca(linhas[it]).length) }
        var i = -1
        return porLinha(e) { linha, _ ->
            i++
            val m = marca(linha)
            if (i !in alvos) linha else if (desligar) m + linha.substring(m.length + RECUO_VISIVEL.length) else m + RECUO_VISIVEL + linha.substring(m.length)
        }
    }

    /** Escreve um comentário, que a leitura não mostra, ou volta a mostrar os comentários das linhas selecionadas. */
    fun comentario(e: Edicao): Edicao {
        val linhas = linhasDe(e).filter { it.isNotBlank() }
        if (linhas.isNotEmpty() && linhas.all { COMENTARIO.matches(it) }) {
            return porLinha(e) { linha, _ -> COMENTARIO.matchEntire(linha)?.groupValues?.get(1)?.let { it.substring(1, it.length - 1) } ?: linha }
                // O sinal de fechar também saiu, e ele estava depois do cursor.
                .let { if (e.inicio == e.fim) it.copy(inicio = minOf(it.inicio + 1, limites(it).second)).run { copy(fim = inicio) } else it }
        }
        val partes = e.selecionado.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.isEmpty()) return bloco(e.copy(inicio = e.fim), "[//]: # ()", cursorEm = 9)
        return bloco(e, partes.joinToString("\n") { t ->
            // O texto não pode ter o mesmo sinal que o cerca, e uma barra invertida no fim desligaria o sinal de fechar.
            val dentro = if (t.endsWith('\\')) "$t " else t
            "[//]: # " + if (dentro.none { it in "()" }) "($dentro)" else "\"${dentro.replace('"', '”')}\""
        })
    }

    fun enderecoDeEmail(texto: String): String = "mailto:" + texto.trim().removePrefix("mailto:")

    fun enderecoDeTelefone(texto: String): String = "tel:" + texto.filter { it.isDigit() || it in "+*#" }.replace("#", "%23")

    fun enderecoNoMapa(texto: String): String = "geo:0,0?q=" + URLEncoder.encode(texto.trim(), "UTF-8")

    /** Legenda em itálico, em um parágrafo logo abaixo da foto da linha do cursor ou da foto mais próxima acima dela. */
    fun legenda(e: Edicao): Edicao {
        if (e.selecionado.isNotBlank() && !FOTO.containsMatchIn(e.selecionado)) {
            return bloco(e, "*" + e.selecionado.trim().replace(Regex("\\s*\\n\\s*"), " ") + "*")
        }
        var (inicio, fim) = limites(e)
        while (e.texto.substring(inicio, fim).isBlank() && inicio > 0) {
            fim = inicio - 1
            inicio = e.texto.lastIndexOf('\n', fim - 1).let { if (fim == 0) 0 else it + 1 }
        }
        val lugar = if (FOTO.containsMatchIn(e.texto.substring(inicio, fim))) fim else e.fim
        return bloco(Edicao(e.texto, lugar), "*Legenda*", cursorEm = 1, selecionar = 7)
    }

    /** Repete as linhas selecionadas logo abaixo; a seleção passa para a cópia. */
    fun duplicarLinhas(e: Edicao): Edicao {
        val (inicio, fim) = limites(e)
        val salto = fim - inicio + 1
        return e.trocar(fim, fim, "\n" + e.texto.substring(inicio, fim), e.inicio + salto, e.fim + salto).let(::renumerar)
    }

    fun excluirLinhas(e: Edicao): Edicao {
        val (inicio, fim) = limites(e)
        if (fim == e.texto.length) {
            // A última linha leva junto a quebra de antes dela.
            val de = maxOf(0, inicio - 1)
            return e.trocar(de, fim, "", de)
        }
        // O item seguinte assume o número do excluído, para a lista não passar a começar do 2.
        val excluido = LISTA.find(e.texto.substring(inicio, fim).substringBefore('\n'))
        val seguinte = LISTA.find(e.texto.substring(fim + 1).substringBefore('\n'))
        val numero = seguinte?.groups?.get(4)?.takeIf { excluido?.groups?.get(4) != null && excluido.groupValues[1] == seguinte.groupValues[1] }
        val texto = if (numero == null) e.texto
        else e.texto.replaceRange(fim + 1 + numero.range.first, fim + 2 + numero.range.last, excluido!!.groupValues[4])
        return Edicao(texto.removeRange(inicio, fim + 1), inicio).let(::renumerar)
    }

    /**
     * Tira negrito, itálico, tachado, código na linha, título e citação do que está selecionado, ou da linha do cursor.
     * Listas, links, fotos e tabelas ficam, porque não são só aparência.
     */
    fun limparFormatacao(e: Edicao): Edicao {
        val soCursor = e.inicio == e.fim
        val (comeco, final) = limites(e)
        var atual = if (soCursor) Edicao(e.texto, comeco, final) else e
        var cursor = e.inicio
        // Um efeito dentro do outro só aparece depois que o de fora sai.
        while (true) {
            val cortes = marcasEm(atual)
            if (cortes.isEmpty()) break
            fun nova(p: Int) = p - cortes.sumOf { (p.coerceAtMost(it.last + 1) - it.first).coerceAtLeast(0) }
            cursor = nova(cursor)
            val texto = StringBuilder(atual.texto).apply { cortes.asReversed().forEach { delete(it.first, it.last + 1) } }.toString()
            atual = Edicao(texto, nova(atual.inicio), nova(atual.fim))
        }
        return if (soCursor) Edicao(atual.texto, cursor) else atual
    }

    /** Os sinais a tirar em uma passada, em ordem e sem se sobrepor. */
    private fun marcasEm(e: Edicao): List<IntRange> {
        val cortes = mutableListOf<IntRange>()
        fun cortar(r: IntRange) { if (cortes.none { r.first <= it.last && it.first <= r.last }) cortes += r }
        Realce.trechos(e.texto).filter { it.inicio < e.fim && e.inicio < it.fim }.forEach { t ->
            val linha = e.texto.substring(t.inicio, t.fim)
            val marca = when (t.estilo) {
                Estilo.NEGRITO, Estilo.TACHADO -> 2
                Estilo.ITALICO -> 1
                Estilo.CODIGO -> if (CODIGO_NA_LINHA.matches(linha) && !emBlocoDeCodigo(e.texto, t.inicio)) linha.takeWhile { it == '`' }.length else return@forEach
                Estilo.TITULO, Estilo.CITACAO -> {
                    // Só quando a seleção pega todo o texto da linha.
                    val prefixo = (if (t.estilo == Estilo.TITULO) TITULO else CITACAO).find(linha)?.value.orEmpty()
                    if (prefixo.isNotEmpty() && e.inicio <= t.inicio + prefixo.length && e.fim >= t.fim) cortar(t.inicio until t.inicio + prefixo.length)
                    return@forEach
                }
                else -> return@forEach
            }
            val abre = t.inicio until t.inicio + marca
            val fecha = t.fim - marca until t.fim
            if (cortes.none { c -> listOf(abre, fecha).any { it.first <= c.last && c.first <= it.last } }) {
                cortar(abre)
                cortar(fecha)
            }
        }
        return cortes.sortedBy { it.first }
    }

    /** Insere na célula do cursor, mesmo com ele antes da primeira barra ou depois da última. */
    private fun naCelula(e: Edicao, texto: String): Edicao {
        val inicio = e.texto.lastIndexOf('\n', e.fim - 1).let { if (e.fim == 0) 0 else it + 1 }
        val linha = e.texto.substring(inicio).substringBefore('\n')
        if (DIVISOR.matches(linha)) return e
        val barras = barras(linha)
        var lugar = e.fim - inicio
        if (linha.trimStart().startsWith('|')) lugar = maxOf(lugar, barras.first() + 1)
        if (barras.size > 1 && linha.trimEnd().endsWith('|')) lugar = minOf(lugar, barras.last())
        return inserir(Edicao(e.texto, inicio + lugar), texto)
    }

    /** Marca ou desmarca a tarefa da linha dada; nulo se a linha não for uma tarefa. */
    fun alternarTarefa(texto: String, linha: Int): String? {
        var inicio = 0
        repeat(linha) { inicio = texto.indexOf('\n', inicio).also { if (it < 0) return null } + 1 }
        val fim = texto.indexOf('\n', inicio).let { if (it < 0) texto.length else it }
        val achado = Regex("^((?:\\s|>)*(?:[-*+]|\\d{1,9}[.)])\\s+\\[)([ xX])]").find(texto.substring(inicio, fim)) ?: return null
        val posicao = inicio + achado.groupValues[1].length
        return texto.replaceRange(posicao, posicao + 1, if (achado.groupValues[2] == " ") "x" else " ")
    }

    // --- Tabelas ---

    fun novaTabela(e: Edicao, linhas: Int, colunas: Int): Edicao {
        val cabecalho = List(colunas) { "Coluna ${it + 1}" }
        val tabela = Tabela(List(linhas + 1) { if (it == 0) cabecalho else List(colunas) { "" } }, List(colunas) { "" })
        return bloco(e.copy(inicio = e.fim), tabela.paraTexto(), cursorEm = 2, selecionar = cabecalho[0].length)
    }

    fun emTabela(e: Edicao): Boolean = tabelaEm(e) != null

    fun linhaNaTabela(e: Edicao): Edicao = naTabela(e) { t, linha, _ ->
        t.copy(celulas = t.celulas.toMutableList().apply { add(linha + 1, List(t.alinhamentos.size) { "" }) }) to (linha + 1 to 0)
    }

    fun colunaNaTabela(e: Edicao): Edicao = naTabela(e) { t, linha, coluna ->
        fun <T> List<T>.com(v: T) = toMutableList().apply { add(coluna + 1, v) }
        Tabela(t.celulas.map { it.com("") }, t.alinhamentos.com("")) to (linha to coluna + 1)
    }

    fun excluirLinhaDaTabela(e: Edicao): Edicao = naTabela(e) { t, linha, coluna ->
        if (linha == 0) t to (0 to coluna)
        else t.copy(celulas = t.celulas.filterIndexed { i, _ -> i != linha }) to (linha - 1 to coluna)
    }

    fun excluirColunaDaTabela(e: Edicao): Edicao = naTabela(e) { t, linha, coluna ->
        fun <T> List<T>.sem() = filterIndexed { i, _ -> i != coluna }
        if (t.alinhamentos.size == 1) t to (linha to 0)
        else Tabela(t.celulas.map { it.sem() }, t.alinhamentos.sem()) to (linha to maxOf(0, coluna - 1))
    }

    /** Alterna a coluna entre padrão, esquerda, centro e direita. */
    fun alinharColuna(e: Edicao): Edicao = naTabela(e) { t, linha, coluna ->
        val ordem = listOf("", "e", "c", "d")
        val novo = ordem[(ordem.indexOf(t.alinhamentos[coluna]) + 1) % ordem.size]
        t.copy(alinhamentos = t.alinhamentos.mapIndexed { i, a -> if (i == coluna) novo else a }) to (linha to coluna)
    }

    private data class Tabela(val celulas: List<List<String>>, val alinhamentos: List<String>) {
        val larguras = alinhamentos.indices.map { c -> maxOf(3, celulas.maxOf { it[c].length }) }

        fun paraTexto(): String {
            fun linha(partes: List<String>) = partes.joinToString(" | ", "| ", " |")
            val divisor = alinhamentos.mapIndexed { c, a ->
                val n = larguras[c]
                when (a) {
                    "e" -> ":" + "-".repeat(n - 1)
                    "d" -> "-".repeat(n - 1) + ":"
                    "c" -> ":" + "-".repeat(n - 2) + ":"
                    else -> "-".repeat(n)
                }
            }
            val corpo = celulas.map { l -> linha(l.mapIndexed { c, v -> v.padEnd(larguras[c]) }) }
            return (listOf(corpo.first(), linha(divisor)) + corpo.drop(1)).joinToString("\n")
        }

        /** Posição da célula dentro de [paraTexto]. */
        fun posicao(linha: Int, coluna: Int): Int {
            val porLinha = 1 + larguras.sumOf { it + 3 } + 1
            return (if (linha == 0) 0 else linha + 1) * porLinha + 2 + larguras.take(coluna).sumOf { it + 3 }
        }
    }

    private class NoTexto(val tabela: Tabela, val inicio: Int, val fim: Int, val linha: Int, val coluna: Int)

    private val DIVISOR = Regex("\\s*\\|?\\s*:?-+:?\\s*(?:\\|\\s*:?-+:?\\s*)*\\|?\\s*")

    /** Onde uma célula termina e outra começa. A barra de `[[id|nome]]` e a escrita como `\|` não separam. */
    private fun barras(linha: String): List<Int> {
        val links = LeitorLinks.encontrar(linha).map { it.posicao }
        return Regex("(?<!\\\\)\\|").findAll(linha).map { it.range.first }.filter { p -> links.none { p in it } }.toList()
    }

    private fun celulas(linha: String): List<String> {
        val t = linha.trim().removePrefix("|").let { if (it.endsWith("|") && !it.endsWith("\\|")) it.dropLast(1) else it }
        val cortes = barras(t)
        return (listOf(-1) + cortes).zip(cortes + t.length) { de, ate -> t.substring(de + 1, ate).trim() }
    }

    private fun tabelaEm(e: Edicao): NoTexto? {
        val linhas = e.texto.split('\n')
        val atual = e.texto.substring(0, e.inicio).count { it == '\n' }
        if ('|' !in linhas[atual]) return null
        var de = atual
        while (de > 0 && barras(linhas[de - 1]).isNotEmpty()) de--
        var ate = atual
        while (ate < linhas.lastIndex && '|' in linhas[ate + 1]) ate++
        if (ate == de || !DIVISOR.matches(linhas[de + 1])) return null

        val alinhamentos = celulas(linhas[de + 1]).map {
            when (it.startsWith(':') to it.endsWith(':')) {
                true to true -> "c"; true to false -> "e"; false to true -> "d"; else -> ""
            }
        }
        val corpo = (listOf(linhas[de]) + linhas.subList(de + 2, ate + 1)).map(::celulas)
        val n = maxOf(alinhamentos.size, corpo.maxOf { it.size })
        val tabela = Tabela(corpo.map { l -> List(n) { l.getOrElse(it) { "" } } }, List(n) { alinhamentos.getOrElse(it) { "" } })
        val inicio = linhas.take(de).sumOf { it.length + 1 }
        val fim = inicio + linhas.subList(de, ate + 1).sumOf { it.length + 1 } - 1
        val comecoDaLinha = linhas.take(atual).sumOf { it.length + 1 }
        val antes = barras(linhas[atual]).count { it < e.inicio - comecoDaLinha }
        val coluna = (if (linhas[atual].trimStart().startsWith('|')) antes - 1 else antes).coerceIn(0, n - 1)
        return NoTexto(tabela, inicio, fim, (atual - de).let { if (it <= 1) 0 else it - 1 }, coluna)
    }

    private fun naTabela(e: Edicao, acao: (Tabela, Int, Int) -> Pair<Tabela, Pair<Int, Int>>): Edicao {
        val onde = tabelaEm(e) ?: return e
        val (nova, celula) = acao(onde.tabela, onde.linha, onde.coluna)
        val inicio = onde.inicio + nova.posicao(celula.first, celula.second)
        return e.trocar(onde.inicio, onde.fim, nova.paraTexto(), inicio, inicio + nova.celulas[celula.first][celula.second].length)
    }

    // --- Apoio ---

    private const val RECUO = "    "
    private const val ESPACO = "&nbsp;"
    private const val RECUO_VISIVEL = "&emsp;"
    private val COMENTARIO = Regex("^ {0,3}\\[//]: # (\\(.*\\)|\".*\"|'.*')\\s*$")
    private val FOTO = Regex("!\\[[^\\]\\n]*]\\((?:<[^>\\n]*>|[^)\\n]*)\\)")
    private val CODIGO_NA_LINHA = Regex("(`+)[^`].*?\\1|(`+)[^`]\\2")

    private fun limites(e: Edicao): Pair<Int, Int> {
        val inicio = if (e.inicio == 0) 0 else e.texto.lastIndexOf('\n', e.inicio - 1) + 1
        // Uma seleção que termina no começo de uma linha não inclui essa linha.
        val ultimo = if (e.fim > e.inicio && e.texto[e.fim - 1] == '\n') e.fim - 1 else e.fim
        return inicio to e.texto.indexOf('\n', ultimo).let { if (it < 0) e.texto.length else it }
    }

    private fun linhasDe(e: Edicao) = limites(e).let { (i, f) -> e.texto.substring(i, f).split('\n') }

    private fun porLinha(e: Edicao, mudar: (String, unica: Boolean) -> String): Edicao {
        val (inicio, fim) = limites(e)
        val linhas = e.texto.substring(inicio, fim).split('\n')
        val novas = linhas.map { mudar(it, linhas.size == 1) }
        val novo = novas.joinToString("\n")
        if (e.inicio != e.fim) return e.trocar(inicio, fim, novo, inicio, inicio + novo.length)
        // O cursor acompanha o texto da linha.
        val cursor = (e.inicio + novo.length - (fim - inicio)).coerceIn(inicio, inicio + novo.length)
        return e.trocar(inicio, fim, novo, cursor)
    }

    private fun emBlocoDeCodigo(texto: String, ate: Int): Boolean {
        var aberto = false
        texto.substring(0, ate).lineSequence().forEach {
            if (it.trimStart().startsWith("```") || it.trimStart().startsWith("~~~")) aberto = !aberto
        }
        return aberto
    }

    /** Refaz a sequência da lista numerada em volta do cursor, a partir do primeiro número dela. */
    internal fun renumerar(e: Edicao): Edicao {
        val linhas = e.texto.split('\n').toMutableList()
        val atual = e.texto.substring(0, e.inicio).count { it == '\n' }
        if (emBlocoDeCodigo(e.texto, linhas.take(atual).sumOf { it.length + 1 })) return e
        fun faz(i: Int) = i in linhas.indices && (LISTA.containsMatchIn(linhas[i]) || (linhas[i].startsWith(" ") && linhas[i].isNotBlank()))
        if (!faz(atual)) return e
        var de = atual
        while (faz(de - 1)) de--
        var ate = atual
        while (faz(ate + 1)) ate++

        // Mover uma linha para o topo não pode mudar por onde a lista começa.
        val primeiro = (de..ate).mapNotNull { LISTA.find(linhas[it])?.takeIf { m -> m.groupValues[1].isEmpty() }?.groups?.get(4)?.value?.toLong() }.minOrNull()
        val contadores = sortedMapOf<Int, Long>()
        var inicio = e.inicio
        var fim = e.fim
        var posicao = linhas.take(de).sumOf { it.length + 1 }
        for (i in de..ate) {
            val linha = linhas[i]
            val achado = LISTA.find(linha)
            if (achado != null) {
                val recuo = achado.groupValues[1].length
                contadores.tailMap(recuo + 1).clear()
                val numero = achado.groups[4]
                if (numero == null) contadores.remove(recuo) else {
                    // Um nível recém-aberto pelo recuo recomeça do 1; no nível de fora, vale o número escrito.
                    val novo = contadores[recuo]?.plus(1) ?: if (recuo > 0) 1 else primeiro!!
                    contadores[recuo] = novo
                    linhas[i] = linha.replaceRange(numero.range, novo.toString())
                    val diferenca = linhas[i].length - linha.length
                    val depoisDoNumero = posicao + numero.range.last + 1
                    if (inicio >= depoisDoNumero) inicio += diferenca
                    if (fim >= depoisDoNumero) fim += diferenca
                }
            }
            posicao += linhas[i].length + 1
        }
        return Edicao(linhas.joinToString("\n"), inicio, fim)
    }
}

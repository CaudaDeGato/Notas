package com.notas.offline.indexgraph

/** Quando comprar. A ordem é a da lista; os nomes e o sentido foram escolhidos em 01/01/2027. */
enum class Nivel(val nome: String) {
    /** Precisa ter no dia em que mudar. */
    ESSENCIAL("Essencial"),
    /** Compra nos primeiros meses. */
    IMPORTANTE("Importante"),
    /** Deve ser comprado, mas não é importante. */
    NORMAL("Normal"),
    /** Só se sobrar dinheiro. */
    OPCIONAL("Opcional"),
}

/** [preco] é o de uma unidade, em centavos. [linha] e [fim] dizem onde o item está no texto, com a descrição. */
data class ItemDoEnxoval(
    val nome: String, val descricao: String = "", val quantidade: Int = 1, val preco: Long? = null, val nivel: Nivel = Nivel.NORMAL,
    val comprado: Boolean = false, val linha: Int = -1, val fim: Int = linha + 1,
) {
    val total: Long? get() = preco?.times(quantidade)
}

/** Vai da [linha] do título até antes de [fim]. */
class Comodo(val nome: String, val linha: Int, val fim: Int, val fechado: Boolean, val itens: List<ItemDoEnxoval>)

/** Em centavos. Um item sem preço não conta. */
data class Soma(val falta: Long, val gasto: Long)

fun Iterable<ItemDoEnxoval>.somar() = Soma(filter { !it.comprado }.sumOf { it.total ?: 0 }, filter { it.comprado }.sumOf { it.total ?: 0 })

/** Do Essencial ao Opcional, com os comprados no fim. */
fun Iterable<ItemDoEnxoval>.emOrdem() = sortedWith(compareBy({ it.comprado }, { it.nivel }))

/**
 * O enxoval de uma casa, guardado como Markdown comum: cada cômodo é um título `##`, e cada item é uma tarefa, como
 * `- [ ] Copos · Normal · 12 × R$ 8,00`, com a descrição recuada na linha de baixo. [temOutroTexto] avisa que há algo mais na
 * nota, que não é mexido. As mudanças recebem o mesmo texto que foi lido e devolvem o novo.
 */
class Enxoval private constructor(private val linhas: List<String>, val comodos: List<Comodo>, val temOutroTexto: Boolean) {
    val itens: List<ItemDoEnxoval> get() = comodos.flatMap { it.itens }

    private fun trocar(de: Int, ate: Int, por: List<String>) = (linhas.take(de) + por + linhas.drop(ate)).joinToString("\n")

    /** O item novo entra no fim do cômodo, que se abre se estiver fechado. */
    fun comItem(comodo: Comodo, item: ItemDoEnxoval): String {
        val dele = linhas.subList(comodo.linha, comodo.fim).map { if (CartaoQueFecha.FECHADO in it && CartaoQueFecha.ehMarca(it)) CartaoQueFecha.ABERTO else it }
        val onde = dele.indexOfLast { it.isNotBlank() && !QuebraDeCartao.ehMarca(it) } + 1
        return trocar(comodo.linha, comodo.fim, dele.take(onde) + escrever(item) + dele.drop(onde))
    }

    fun trocarItem(antes: ItemDoEnxoval, depois: ItemDoEnxoval): String {
        val novas = escrever(depois)
        // Uma descrição de várias linhas, feita à mão, só muda se ela mesma for editada.
        return trocar(antes.linha, antes.fim, if (antes.descricao == umaLinha(depois.descricao)) novas.take(1) + linhas.subList(antes.linha + 1, antes.fim) else novas)
    }

    fun semItem(item: ItemDoEnxoval) = trocar(item.linha, item.fim, emptyList())

    /** Só a marca muda; o resto da linha fica como foi escrito. */
    fun marcar(item: ItemDoEnxoval): String {
        val linha = linhas[item.linha]
        val onde = linha.indexOf('[') + 1
        return trocar(item.linha, item.linha + 1, listOf(linha.replaceRange(onde, onde + 1, if (item.comprado) " " else "x")))
    }

    /** Recolhe ou abre, com a mesma marca dos cartões da leitura. */
    fun alternar(comodo: Comodo): String {
        val marca = (comodo.linha + 1 until comodo.fim).firstOrNull { CartaoQueFecha.ehMarca(linhas[it]) }
            ?: return trocar(comodo.linha + 1, comodo.linha + 1, listOf(CartaoQueFecha.FECHADO))
        return trocar(marca, marca + 1, listOf(CartaoQueFecha.trocar(linhas[marca])!!))
    }

    fun renomear(comodo: Comodo, nome: String) = trocar(comodo.linha, comodo.linha + 1, listOf("## ${umaLinha(nome)}"))

    fun semComodo(comodo: Comodo) = trocar(comodo.linha, comodo.fim, emptyList())

    companion object {
        private val TITULO = Regex(" {0,3}##\\s+(.*?)(?:\\s+#+)?\\s*")
        private val ITEM = Regex("[-*+] \\[([ xX])]\\s+(\\S.*?)\\s*")
        private val CAMPOS = Regex(
            "(.*\\S) · (${Nivel.entries.joinToString("|") { it.nome }})(?: · (?:(\\d{1,$DIGITOS}) × )?R\\$\\s?([\\d.]+(?:,\\d{1,2})?)| · (\\d{1,$DIGITOS}) un\\.)?",
            RegexOption.IGNORE_CASE,
        )
        private val DESCRICAO = Regex("(?: {2,}|\\t)\\s*(\\S.*?)\\s*")
        private val ESPACOS = Regex("\\s+")
        const val DIGITOS = 4
        private const val DIGITOS_DO_PRECO = 9

        fun ler(corpo: String): Enxoval {
            val linhas = corpo.split('\n')
            val titulos = linhas.indices.filter { TITULO.matches(linhas[it]) }
            var outro = linhas.take(titulos.firstOrNull() ?: linhas.size).any { it.isNotBlank() && !ehMarca(it) }
            val comodos = titulos.mapIndexed { n, inicio ->
                val fim = titulos.getOrElse(n + 1) { linhas.size }
                val itens = mutableListOf<ItemDoEnxoval>()
                var i = inicio + 1
                while (i < fim) {
                    val achado = ITEM.matchEntire(linhas[i])
                    if (achado == null) {
                        if (linhas[i].isNotBlank() && !ehMarca(linhas[i]) && linhas[i].trim() != "- [ ]") outro = true
                        i++
                        continue
                    }
                    val comeco = i++
                    val descricao = mutableListOf<String>()
                    while (i < fim) descricao += (DESCRICAO.matchEntire(linhas[i]) ?: break).groupValues[1].also { i++ }
                    itens += lerItem(achado.groupValues[2]).copy(comprado = achado.groupValues[1] != " ", descricao = descricao.joinToString(" "), linha = comeco, fim = i)
                }
                val fechado = (inicio until fim).firstOrNull { CartaoQueFecha.ehMarca(linhas[it]) }?.let { CartaoQueFecha.FECHADO in linhas[it] } == true
                Comodo(TITULO.matchEntire(linhas[inicio])!!.groupValues[1], inicio, fim, fechado, itens)
            }
            return Enxoval(linhas, comodos, outro)
        }

        private fun ehMarca(linha: String) = QuebraDeCartao.ehMarca(linha) || CartaoQueFecha.ehMarca(linha)

        /** Uma tarefa escrita à mão, só com o nome, também vale. */
        private fun lerItem(texto: String): ItemDoEnxoval {
            val (nome, nivel, quantas, preco, unidades) = CAMPOS.matchEntire(texto)?.destructured ?: return ItemDoEnxoval(texto)
            return ItemDoEnxoval(
                nome, quantidade = (quantas + unidades).toIntOrNull()?.coerceAtLeast(1) ?: 1, preco = lerPreco(preco),
                nivel = Nivel.entries.first { it.nome.equals(nivel, ignoreCase = true) },
            )
        }

        private fun umaLinha(texto: String) = texto.trim().replace(ESPACOS, " ")

        private fun escrever(item: ItemDoEnxoval): List<String> {
            val preco = item.preco?.let { emReais(it, comCentavos = true) }
            val conta = when {
                preco != null -> if (item.quantidade > 1) "${item.quantidade} × $preco" else preco
                item.quantidade > 1 -> "${item.quantidade} un."
                else -> null
            }
            val linha = "- [${if (item.comprado) "x" else " "}] " + listOfNotNull(umaLinha(item.nome), item.nivel.nome, conta).joinToString(" · ")
            return listOfNotNull(linha, umaLinha(item.descricao).takeIf { it.isNotEmpty() }?.let { "  $it" })
        }

        /** O texto com mais um cômodo no fim, em um cartão só dele. */
        fun comComodo(corpo: String, nome: String): String {
            val antes = corpo.trimEnd()
            val separado = antes.isEmpty() || QuebraDeCartao.ehMarca(antes.substringAfterLast('\n'))
            return antes + (if (separado) "" else "\n\n${QuebraDeCartao.MARCA}") + (if (antes.isEmpty()) "" else "\n\n") + "## ${umaLinha(nome)}\n${CartaoQueFecha.ABERTO}\n"
        }

        /** `R$ 1.200` ou `R$ 8,50`. */
        fun emReais(centavos: Long, comCentavos: Boolean = false): String {
            val inteiro = (centavos / 100).toString().reversed().chunked(3).joinToString(".").reversed()
            val resto = centavos % 100
            return "R$ $inteiro" + if (comCentavos || resto != 0L) ",${resto.toString().padStart(2, '0')}" else ""
        }

        /** Em centavos. Aceita `1.200`, `1.200,50`, `8,5` e `8.50`; nulo se não for um preço. */
        fun lerPreco(texto: String): Long? {
            val limpo = texto.trim().removePrefix("R$").trim()
            // Sem vírgula, um ponto seguido de três números separa o milhar; seguido de um ou dois, os centavos.
            val comVirgula = if (',' !in limpo && Regex("\\d+\\.\\d{1,2}").matches(limpo)) limpo.replace('.', ',') else limpo
            val (inteiro, centavos) = Regex("(\\d+|\\d{1,3}(?:\\.\\d{3})+)(?:,(\\d{0,2}))?").matchEntire(comVirgula)?.destructured ?: return null
            val reais = inteiro.replace(".", "").takeIf { it.length <= DIGITOS_DO_PRECO } ?: return null
            return reais.toLong() * 100 + centavos.padEnd(2, '0').toLong()
        }
    }
}

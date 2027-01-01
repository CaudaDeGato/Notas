package com.notas.offline.indexgraph

enum class TipoCampo { TEXTO, NUMERO, DATA, ENDERECO }

data class CampoDoModelo(val chave: String, val nome: String, val tipo: TipoCampo = TipoCampo.TEXTO)

/**
 * Esqueleto de nota (seção 6). [tipo] vai para os metadados; [corpo] é só um ponto de partida em Markdown.
 * [arquivo] é o nome em `_sistema/templates/`, nulo nos que vêm com o app.
 */
data class Modelo(val tipo: String?, val nome: String, val corpo: String, val campos: List<CampoDoModelo> = emptyList(), val arquivo: String? = null)

object Modelos {
    val RECEITA = Modelo(
        "receita", "Receita",
        """
        ## Ingredientes
        - [ ]${' '}

        &nc;

        ## Modo de preparo
        1.${' '}

        &nc;

        ## Substituições

        &nc;

        ## Observações de bancada
        """.trimIndent() + "\n",
        listOf(
            CampoDoModelo("porcoes", "Porções", TipoCampo.NUMERO),
            CampoDoModelo("tempo_minutos", "Tempo (minutos)", TipoCampo.NUMERO),
            CampoDoModelo("origem_url", "Origem (link)", TipoCampo.ENDERECO),
        ),
    )
    val MANUAL = Modelo(
        "manual", "Manual",
        """
        ## Resumo do equipamento

        ## Peças e consumíveis

        ## Procedimentos críticos

        ## Códigos de erro

        ## Histórico de manutenção
        """.trimIndent() + "\n",
        listOf(
            CampoDoModelo("marca", "Marca"),
            CampoDoModelo("modelo", "Modelo"),
            CampoDoModelo("serie", "Número de série"),
            CampoDoModelo("compra_data", "Data da compra", TipoCampo.DATA),
            CampoDoModelo("garantia_ate", "Garantia até", TipoCampo.DATA),
            CampoDoModelo("local_fisico", "Onde fica"),
        ),
    )
    /** Começa só com os cômodos, sem itens. A leitura dele é uma tela própria, e por isso não passa pelo editor ao ser criado. */
    val ENXOVAL = Modelo("enxoval", "Enxoval", listOf("Cozinha", "Sala", "Quarto", "Banheiro", "Lavanderia", "Escritório").fold("", Enxoval::comComodo))
    val EMBUTIDOS = listOf(RECEITA, MANUAL, ENXOVAL)

    fun doTipo(tipo: String?): Modelo? = EMBUTIDOS.firstOrNull { it.tipo == tipo }

    /** Lê um modelo de `_sistema/templates/`. O nome vem do cabeçalho ou do arquivo. */
    fun ler(nomeDoArquivo: String, texto: String): Modelo {
        val nota = Frontmatter.ler(texto)
        val tipo = nota.texto("tipo")
        return Modelo(tipo, nota.texto("nome") ?: nomeDoArquivo.substringBeforeLast('.'), nota.corpo, doTipo(tipo)?.campos.orEmpty())
    }

    fun escrever(modelo: Modelo): String {
        var nota = Frontmatter.ler("").com("nome", modelo.nome)
        modelo.tipo?.let { nota = nota.com("tipo", it) }
        return nota.comCorpo(modelo.corpo).toString()
    }

    /** Acrescenta no fim só as seções que ainda não existem. Nada do texto atual muda. */
    fun completar(corpo: String, modelo: Modelo): String {
        if (corpo.isBlank()) return modelo.corpo
        val tem = secoes(corpo)
        fun String.acabaComMarca() = trimEnd().substringAfterLast('\n').let(QuebraDeCartao::ehMarca)
        val novo = StringBuilder(corpo.trimEnd())
        var emOutroCartao = false
        var faltou = false
        modelo.corpo.split(Regex("(?m)^(?=#{1,6} )")).forEach { parte ->
            // A marca no fim de uma seção do modelo separa a seguinte, e vai junto com ela.
            val texto = if (parte.acabaComMarca()) parte.trimEnd().removeSuffix(QuebraDeCartao.MARCA) else parte
            if (secoes(texto).let { it.isNotEmpty() && it.first() !in tem }) {
                if (emOutroCartao && !novo.toString().acabaComMarca()) novo.append("\n\n").append(QuebraDeCartao.MARCA)
                novo.append("\n\n").append(texto.trimEnd('\n'))
                faltou = true
            }
            emOutroCartao = parte.acabaComMarca()
        }
        return if (faltou) novo.append("\n").toString() else corpo
    }
}

/** Chaves do cabeçalho que têm lugar próprio e não são campos do modelo. */
/** `privado` está na especificação, mas o app não o usa: fica no arquivo como estiver e não aparece como campo. */
private val RESERVADAS = setOf("id", "tipo", "titulo", "tags", "privado", "criado_em", "atualizado_em", "ultimo_nome_conhecido")

fun Frontmatter.campos(): Map<String, String> =
    valores.keys.filter { it !in RESERVADAS }.mapNotNull { chave -> texto(chave)?.let { chave to it } }.toMap()

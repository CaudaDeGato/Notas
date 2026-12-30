package com.experimentoslcs.wikilocal.indexgraph

enum class TipoCampo { TEXTO, NUMERO, DATA, ENDERECO }

data class CampoDoModelo(val chave: String, val nome: String, val tipo: TipoCampo = TipoCampo.TEXTO)

/** Esqueleto de nota (seção 6). [tipo] vai para os metadados; [corpo] é só um ponto de partida em Markdown. */
data class Modelo(val tipo: String?, val nome: String, val corpo: String, val campos: List<CampoDoModelo> = emptyList())

object Modelos {
    val RECEITA = Modelo(
        "receita", "Receita",
        """
        ## Ingredientes
        - [ ]${' '}

        ## Modo de preparo
        1.${' '}

        ## Substituições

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
    val EMBUTIDOS = listOf(RECEITA, MANUAL)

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
        val faltam = modelo.corpo.split(Regex("(?m)^(?=#{1,6} )")).filter { parte ->
            parte.isNotBlank() && secoes(parte).let { it.isNotEmpty() && it.first() !in tem }
        }
        if (faltam.isEmpty()) return corpo
        return corpo.trimEnd() + "\n\n" + faltam.joinToString("")
    }
}

/** Chaves do cabeçalho que têm lugar próprio e não são campos do modelo. */
/** `privado` está na especificação, mas o app não o usa: fica no arquivo como estiver e não aparece como campo. */
private val RESERVADAS = setOf("id", "tipo", "titulo", "tags", "privado", "criado_em", "atualizado_em", "ultimo_nome_conhecido")

fun Frontmatter.campos(): Map<String, String> =
    valores.keys.filter { it !in RESERVADAS }.mapNotNull { chave -> texto(chave)?.let { chave to it } }.toMap()

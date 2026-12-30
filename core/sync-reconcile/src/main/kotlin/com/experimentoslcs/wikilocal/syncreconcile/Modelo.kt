package com.experimentoslcs.wikilocal.syncreconcile

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.indexgraph.IdEstavel

enum class TipoConflito(val chave: String) {
    ID_DUPLICADO("id_duplicado"),
    TEXTO_DIVERGENTE("texto_divergente"),
    MIDIA_DIVERGENTE("midia_divergente"),
}

/**
 * Duas versões que disputam o mesmo lugar. [a] é a que já ocupava esse lugar; [b], a que apareceu depois.
 *
 * Com [copiaNaMesmaPasta], as versões são arquivos (`nota.md` e `nota (1).md`). Sem ela, são documentos
 * inteiros com o mesmo ID: uma pasta de item ou uma nota.
 */
data class Conflito(
    val tipo: TipoConflito,
    val alvoId: IdEstavel?,
    /** Documento que fica bloqueado enquanto o conflito existir. */
    val documento: CaminhoWiki,
    val titulo: String,
    val a: CaminhoWiki,
    val b: CaminhoWiki,
    /** Arquivos de texto para comparar, quando os dois lados têm um. */
    val textoA: CaminhoWiki?,
    val textoB: CaminhoWiki?,
    val copiaNaMesmaPasta: Boolean,
) {
    val chave: String get() = "${tipo.chave}|$a|$b"
    fun bloqueia(caminho: CaminhoWiki) = caminho == documento || (!copiaNaMesmaPasta && caminho == b)
}

/** Proposta que só acontece se o usuário aceitar. */
sealed interface Sugestao {
    val arquivo: CaminhoWiki
    val titulo: String
    val porConteudo: Boolean
    val chave: String

    /** [arquivo] parece ser um documento que sumiu do lugar e perdeu o ID: aceitar devolve o ID a ele. */
    data class Religar(
        override val arquivo: CaminhoWiki,
        val id: IdEstavel,
        override val titulo: String,
        override val porConteudo: Boolean,
    ) : Sugestao {
        override val chave get() = "religar|$arquivo|$id"
    }

    /** [arquivo] solto parece pertencer a um item: aceitar move o arquivo para a pasta dele. */
    data class Anexar(
        override val arquivo: CaminhoWiki,
        val item: CaminhoWiki,
        override val titulo: String,
    ) : Sugestao {
        override val porConteudo get() = false
        override val chave get() = "anexar|$arquivo|$item"
    }
}

enum class Decisao(val chave: String) {
    MANTER_A("manter_a"),
    MANTER_B("manter_b"),
    MESCLAR("mesclar"),

    /** Ficam os dois documentos; o segundo recebe um ID novo. */
    SEPARAR("separar"),
}

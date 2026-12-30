package com.experimentoslcs.wikilocal.indexgraph

data class TagUsada(val nome: String, val documentos: Int)

object Tags {
    /** Todas as tags em uso, em ordem alfabética. */
    fun contar(documentos: List<Documento>): List<TagUsada> = documentos.flatMap { it.tags.distinct() }.groupingBy { it }.eachCount()
        .map { TagUsada(it.key, it.value) }.sortedWith(compareBy({ dobrar(it.nome) }, { it.nome }))

    /** Grupos que só diferem em acento, maiúscula, espaço, traço ou plural simples. A mais usada vem primeiro. */
    fun parecidas(tags: List<TagUsada>): List<List<TagUsada>> = tags.groupBy { chave(it.nome) }.values
        .filter { it.size > 1 }.map { grupo -> grupo.sortedByDescending { it.documentos } }

    private fun chave(nome: String) = dobrar(nome).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        .joinToString("") { if (it.length > 3) it.removeSuffix("s") else it }.ifEmpty { nome }
}

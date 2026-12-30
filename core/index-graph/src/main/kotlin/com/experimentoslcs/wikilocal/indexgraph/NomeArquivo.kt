package com.experimentoslcs.wikilocal.indexgraph

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Nome no padrão `base--sufixo--aaaa-mm-dd` (seção 2.2). Não inclui a extensão. */
data class NomeArquivo(val base: String, val sufixos: List<String> = emptyList()) {
    val data: LocalDate? get() = sufixos.firstNotNullOfOrNull(::dataOuNulo)
    override fun toString() = (listOf(base) + sufixos).joinToString(DELIMITADOR)

    companion object {
        const val DELIMITADOR = "--"
        private val FORMATO_DATA = Regex("\\d{4}-\\d{2}-\\d{2}")

        fun ler(nomeSemExtensao: String): NomeArquivo {
            val partes = nomeSemExtensao.split(DELIMITADOR)
            return NomeArquivo(partes.first(), partes.drop(1).filter { it.isNotEmpty() })
        }

        fun novo(titulo: String, data: LocalDate): NomeArquivo =
            NomeArquivo(slug(titulo).ifEmpty { "sem-titulo" }.take(80).trimEnd('-'), listOf(data.toString()))

        /** "Códigos de erro" → "codigos-de-erro". Serve para nomes e para `#sec=`. */
        fun slug(texto: String): String =
            Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')

        private fun dataOuNulo(texto: String): LocalDate? =
            if (!FORMATO_DATA.matches(texto)) null
            else try { LocalDate.parse(texto) } catch (_: DateTimeParseException) { null }
    }
}

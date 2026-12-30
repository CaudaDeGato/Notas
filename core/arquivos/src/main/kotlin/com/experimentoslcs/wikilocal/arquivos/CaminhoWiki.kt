package com.experimentoslcs.wikilocal.arquivos

/** Caminho relativo à raiz da wiki, sempre com `/` e sem `.`/`..`. A raiz é o caminho vazio. */
@JvmInline
value class CaminhoWiki private constructor(val texto: String) {
    val partes: List<String> get() = if (texto.isEmpty()) emptyList() else texto.split('/')
    val nome: String get() = texto.substringAfterLast('/')
    val ehRaiz: Boolean get() = texto.isEmpty()
    val pai: CaminhoWiki get() = CaminhoWiki(texto.substringBeforeLast('/', ""))
    val extensao: String get() = nome.substringAfterLast('.', "").lowercase()

    operator fun div(filho: String): CaminhoWiki = de(if (ehRaiz) filho else "$texto/$filho")
    fun irmao(novoNome: String): CaminhoWiki = pai / novoNome
    override fun toString(): String = texto

    companion object {
        val RAIZ = CaminhoWiki("")

        fun de(texto: String): CaminhoWiki {
            val partes = texto.split('/').filter { it.isNotEmpty() }
            require(partes.none { it == "." || it == ".." || '\u0000' in it }) { "Caminho inválido: $texto" }
            return CaminhoWiki(partes.joinToString("/"))
        }
    }
}

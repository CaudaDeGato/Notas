package com.notas.offline.arquivos

/** Caminho relativo à raiz das notas, sempre com `/` e sem `.`/`..`. A raiz é o caminho vazio. */
@JvmInline
value class Caminho private constructor(val texto: String) {
    val partes: List<String> get() = if (texto.isEmpty()) emptyList() else texto.split('/')
    val nome: String get() = texto.substringAfterLast('/')
    val ehRaiz: Boolean get() = texto.isEmpty()
    val pai: Caminho get() = Caminho(texto.substringBeforeLast('/', ""))
    val extensao: String get() = nome.substringAfterLast('.', "").lowercase()

    operator fun div(filho: String): Caminho = de(if (ehRaiz) filho else "$texto/$filho")
    fun irmao(novoNome: String): Caminho = pai / novoNome
    override fun toString(): String = texto

    companion object {
        val RAIZ = Caminho("")

        fun de(texto: String): Caminho {
            val partes = texto.split('/').filter { it.isNotEmpty() }
            require(partes.none { it == "." || it == ".." || '\u0000' in it }) { "Caminho inválido: $texto" }
            return Caminho(partes.joinToString("/"))
        }
    }
}

package com.experimentoslcs.wikilocal.indexgraph

import java.security.SecureRandom

/** ID estável no formato `itm_`/`att_` + ULID minúsculo (ordenável por data de criação). */
@JvmInline
value class IdEstavel private constructor(val texto: String) {
    val ehItem: Boolean get() = texto.startsWith(PREFIXO_ITEM)
    val ehAnexo: Boolean get() = texto.startsWith(PREFIXO_ANEXO)
    override fun toString() = texto

    companion object {
        private const val PREFIXO_ITEM = "itm_"
        private const val PREFIXO_ANEXO = "att_"
        private const val ALFABETO = "0123456789abcdefghjkmnpqrstvwxyz"
        private val FORMATO = Regex("(itm|att)_[0-9a-z]{4,64}")
        private val aleatorio = SecureRandom()

        /** Aceita qualquer sufixo alfanumérico, para não rejeitar IDs escritos à mão. */
        fun lerOuNulo(texto: String): IdEstavel? = texto.trim().takeIf(FORMATO::matches)?.let(::IdEstavel)

        fun novoItem(agoraMs: Long = System.currentTimeMillis()) = IdEstavel(PREFIXO_ITEM + ulid(agoraMs))
        fun novoAnexo(agoraMs: Long = System.currentTimeMillis()) = IdEstavel(PREFIXO_ANEXO + ulid(agoraMs))

        private fun ulid(agoraMs: Long) = buildString(26) {
            for (i in 9 downTo 0) append(ALFABETO[((agoraMs ushr (i * 5)) and 31).toInt()])
            repeat(16) { append(ALFABETO[aleatorio.nextInt(32)]) }
        }
    }
}

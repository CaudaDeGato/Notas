package com.experimentoslcs.wikilocal.arquivos

import java.io.InputStream
import java.security.MessageDigest

internal fun novoSha256(): MessageDigest = MessageDigest.getInstance("SHA-256")
internal fun MessageDigest.emHex(): String = digest().joinToString("") { "%02x".format(it) }

fun ByteArray.sha256(): String = novoSha256().also { it.update(this) }.emHex()

/** Lê até o fim, sem carregar o arquivo inteiro na memória. Não fecha o fluxo. */
fun InputStream.sha256(): String {
    val resumo = novoSha256()
    val bloco = ByteArray(64 * 1024)
    while (true) {
        val lidos = read(bloco)
        if (lidos < 0) return resumo.emHex()
        resumo.update(bloco, 0, lidos)
    }
}

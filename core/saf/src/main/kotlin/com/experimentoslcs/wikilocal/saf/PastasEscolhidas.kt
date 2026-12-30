package com.experimentoslcs.wikilocal.saf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit

enum class Pasta(internal val chave: String) { WIKI("pasta_wiki"), BACKUPS("pasta_backups") }

enum class RecusaPasta { SEM_PERMISSAO, UMA_DENTRO_DA_OUTRA }

/** Guarda as pastas escolhidas e mantém a permissão de acesso entre reinícios do aparelho. */
class PastasEscolhidas(contexto: Context) {
    private val resolver = contexto.contentResolver
    private val preferencias = contexto.getSharedPreferences("pastas", Context.MODE_PRIVATE)

    /** `null` se ainda não foi escolhida ou se o usuário revogou o acesso. */
    fun atual(pasta: Pasta): Uri? = salva(pasta)?.takeIf { uri ->
        resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }
    }

    /** Devolve o motivo da recusa, ou `null` se a pasta foi aceita. */
    fun escolher(pasta: Pasta, uri: Uri): RecusaPasta? {
        val outra = salva(Pasta.entries.first { it != pasta })
        if (outra != null && sobrepostas(uri, outra)) return RecusaPasta.UMA_DENTRO_DA_OUTRA
        try {
            resolver.takePersistableUriPermission(uri, PERMISSOES)
        } catch (_: SecurityException) {
            return RecusaPasta.SEM_PERMISSAO
        }
        val anterior = salva(pasta)
        preferencias.edit(commit = true) { putString(pasta.chave, uri.toString()) }
        if (anterior != null && anterior != uri) {
            try { resolver.releasePersistableUriPermission(anterior, PERMISSOES) } catch (_: SecurityException) { }
        }
        return null
    }

    fun nome(uri: Uri): String =
        DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifEmpty { "Armazenamento interno" }

    private fun salva(pasta: Pasta): Uri? = preferencias.getString(pasta.chave, null)?.let(Uri::parse)

    /** No armazenamento do aparelho o ID é `volume:caminho`, o que permite comparar as duas pastas. */
    private fun sobrepostas(a: Uri, b: Uri): Boolean {
        if (a.authority != b.authority) return false
        fun id(uri: Uri) = DocumentsContract.getTreeDocumentId(uri).trimEnd('/').let { if (it.endsWith(':')) it else "$it/" }
        return id(a).startsWith(id(b)) || id(b).startsWith(id(a))
    }

    private companion object {
        const val PERMISSOES = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

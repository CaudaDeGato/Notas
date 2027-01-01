package com.notas.offline

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException

/** Imita o armazenamento do aparelho: ao colidir, criar e renomear geram `nome (1).ext` em vez de falhar. */
class ProvedorFalso : DocumentsProvider() {
    override fun onCreate() = true
    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf("root_id"))

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        cursor(projection).also { linha(it, arquivo(documentId)) }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        cursor(projection).also { c -> aoListar(parentDocumentId); arquivo(parentDocumentId).listFiles().orEmpty().forEach { linha(c, it) } }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(arquivo(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val novo = unico(arquivo(parentDocumentId), displayName)
        if (mimeType == Document.MIME_TYPE_DIR) novo.mkdir() else novo.createNewFile()
        return id(novo)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val origem = arquivo(documentId)
        val destino = unico(origem.parentFile!!, displayName)
        origem.renameTo(destino)
        return id(destino)
    }

    override fun moveDocument(sourceDocumentId: String, sourceParentDocumentId: String, targetParentDocumentId: String): String {
        val origem = arquivo(sourceDocumentId)
        val destino = unico(arquivo(targetParentDocumentId), origem.name)
        origem.renameTo(destino)
        return id(destino)
    }

    /** No fim de um teste, a pasta temporária some enquanto o app ainda pode estar gravando: o arquivo que sumiu é um erro comum de disco. */
    override fun deleteDocument(documentId: String) {
        val alvo = arquivo(documentId)
        if (alvo.isDirectory) alvo.deleteRecursively() else if (!alvo.delete()) throw FileNotFoundException(documentId)
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String) = documentId.startsWith(parentDocumentId)

    private fun unico(pasta: File, nome: String): File {
        val ponto = nome.lastIndexOf('.').let { if (it <= 0) nome.length else it }
        return generateSequence(0) { it + 1 }
            .map { File(pasta, if (it == 0) nome else "${nome.take(ponto)} ($it)${nome.drop(ponto)}") }
            .first { !it.exists() }
    }

    private fun arquivo(id: String) = File(raiz, id.substringAfter(':')).also { if (!it.exists()) throw FileNotFoundException(id) }
    private fun id(arquivo: File) = "primary:" + arquivo.relativeTo(raiz).path
    private fun cursor(projection: Array<out String>?) = MatrixCursor(projection ?: arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS))
    private fun linha(c: MatrixCursor, arquivo: File) {
        c.addRow(c.columnNames.map {
            when (it) {
                Document.COLUMN_DOCUMENT_ID -> id(arquivo)
                Document.COLUMN_DISPLAY_NAME -> arquivo.name
                Document.COLUMN_MIME_TYPE -> if (arquivo.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream"
                Document.COLUMN_SIZE -> arquivo.length()
                Document.COLUMN_LAST_MODIFIED -> arquivo.lastModified()
                else -> null
            }
        })
    }

    companion object {
        lateinit var raiz: File
        /** Chamado, fora da thread principal, a cada pasta listada. */
        @Volatile var aoListar: (String) -> Unit = {}
    }
}

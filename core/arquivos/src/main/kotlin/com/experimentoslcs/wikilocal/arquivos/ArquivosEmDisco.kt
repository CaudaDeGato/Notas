package com.experimentoslcs.wikilocal.arquivos

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Implementação sobre `java.io`, para testes e para pastas privadas do app. */
class ArquivosEmDisco(private val raiz: File) : OperacoesArquivo {
    private fun arquivo(caminho: CaminhoWiki) = if (caminho.ehRaiz) raiz else File(raiz, caminho.texto)

    override fun info(caminho: CaminhoWiki): EntradaArquivo? =
        arquivo(caminho).takeIf { it.exists() }?.let { entrada(caminho, it) }

    override fun listar(pasta: CaminhoWiki): List<EntradaArquivo> =
        arquivo(pasta).listFiles().orEmpty().map { entrada(pasta / it.name, it) }.sortedBy { it.caminho.texto }

    override fun abrirLeitura(caminho: CaminhoWiki): InputStream {
        val alvo = arquivo(caminho)
        if (!alvo.isFile) throw ArquivoNaoEncontrado(caminho)
        return alvo.inputStream()
    }

    override fun criar(caminho: CaminhoWiki, escrever: (OutputStream) -> Unit) {
        val alvo = arquivo(caminho)
        if (!alvo.createNewFile()) throw ArquivoJaExiste(caminho)
        FileOutputStream(alvo).use {
            escrever(it)
            it.fd.sync()
        }
    }

    override fun criarPasta(caminho: CaminhoWiki) {
        val alvo = arquivo(caminho)
        if (!alvo.isDirectory && !alvo.mkdirs()) throw IOException("Não foi possível criar a pasta: $caminho")
    }

    override fun renomear(caminho: CaminhoWiki, novoNome: String) {
        val destino = caminho.irmao(novoNome)
        if (arquivo(destino).exists()) throw ArquivoJaExiste(destino)
        if (!arquivo(caminho).renameTo(arquivo(destino))) throw IOException("Não foi possível renomear: $caminho")
    }

    override fun mover(caminho: CaminhoWiki, novaPasta: CaminhoWiki) {
        val destino = novaPasta / caminho.nome
        if (arquivo(destino).exists()) throw ArquivoJaExiste(destino)
        if (!arquivo(caminho).renameTo(arquivo(destino))) throw IOException("Não foi possível mover: $caminho")
    }

    override fun excluirArquivo(caminho: CaminhoWiki) {
        val alvo = arquivo(caminho)
        if (!alvo.isFile || !alvo.delete()) throw IOException("Não foi possível excluir: $caminho")
    }

    private fun entrada(caminho: CaminhoWiki, arquivo: File) =
        EntradaArquivo(caminho, arquivo.isDirectory, if (arquivo.isDirectory) 0 else arquivo.length(), arquivo.lastModified())
}

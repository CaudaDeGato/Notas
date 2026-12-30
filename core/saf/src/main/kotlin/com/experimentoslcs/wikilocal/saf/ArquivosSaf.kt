package com.experimentoslcs.wikilocal.saf

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.experimentoslcs.wikilocal.arquivos.ArquivoJaExiste
import com.experimentoslcs.wikilocal.arquivos.ArquivoNaoEncontrado
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EntradaArquivo
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Acesso à pasta escolhida pelo usuário via Storage Access Framework.
 *
 * IDs de documento são opacos, então cada caminho é resolvido listando a pasta acima dele. Os IDs vistos ficam
 * em cache só para localizar e abrir; a existência é sempre conferida no disco. Se um ID deixar de valer, o
 * cache é descartado e a busca é refeita.
 */
class ArquivosSaf(private val resolver: ContentResolver, private val arvore: Uri) : OperacoesArquivo {
    private class Doc(val id: String, val entrada: EntradaArquivo)

    private val idRaiz = DocumentsContract.getTreeDocumentId(arvore)
    private val pastas = HashMap<CaminhoWiki, String>()
    private val arquivos = HashMap<CaminhoWiki, String>()

    override fun info(caminho: CaminhoWiki): EntradaArquivo? = achar(caminho)?.entrada

    /** Acesso por posição, que o leitor de PDF exige. Quem chama fecha. */
    fun abrirDescritor(caminho: CaminhoWiki): android.os.ParcelFileDescriptor? = traduzir { uriDe(caminho)?.let { resolver.openFileDescriptor(it, "r") } }

    /** Endereço para outro aplicativo abrir o arquivo. */
    fun uriDe(caminho: CaminhoWiki): Uri? = achar(caminho)?.takeIf { !it.entrada.ehPasta }?.let { uri(it.id) }

    override fun listar(pasta: CaminhoWiki): List<EntradaArquivo> = filhos(pasta).map { it.entrada }

    override fun abrirLeitura(caminho: CaminhoWiki): InputStream = traduzir {
        // Sem este atalho, ler uma pasta com N notas custaria N listagens dela.
        synchronized(pastas) { arquivos[caminho] }?.let { id ->
            try {
                resolver.openInputStream(uri(id))?.let { return@traduzir it }
            } catch (_: IOException) {
            } catch (_: RuntimeException) {
            }
        }
        val doc = achar(caminho)?.takeIf { !it.entrada.ehPasta } ?: throw ArquivoNaoEncontrado(caminho)
        resolver.openInputStream(uri(doc.id)) ?: throw ArquivoNaoEncontrado(caminho)
    }

    override fun criar(caminho: CaminhoWiki, escrever: (OutputStream) -> Unit) = traduzir {
        if (achar(caminho) != null) throw ArquivoJaExiste(caminho)
        val criado = criarDocumento(caminho, TIPO_BINARIO)
        val descritor = resolver.openFileDescriptor(criado, "w") ?: throw IOException("Sem acesso para gravar: $caminho")
        descritor.use {
            FileOutputStream(it.fileDescriptor).use { saida ->
                escrever(saida)
                saida.flush()
                it.fileDescriptor.sync()
            }
        }
    }

    override fun criarPasta(caminho: CaminhoWiki): Unit = traduzir {
        if (caminho.ehRaiz) return@traduzir
        val atual = achar(caminho)
        if (atual != null) {
            if (!atual.entrada.ehPasta) throw IOException("Existe um arquivo no lugar da pasta: $caminho")
            return@traduzir
        }
        criarPasta(caminho.pai)
        criarDocumento(caminho, Document.MIME_TYPE_DIR)
    }

    override fun renomear(caminho: CaminhoWiki, novoNome: String) = traduzir {
        val destino = caminho.irmao(novoNome)
        if (achar(destino) != null) throw ArquivoJaExiste(destino)
        val origem = achar(caminho) ?: throw ArquivoNaoEncontrado(caminho)
        esquecer(origem.entrada)
        // Alguns provedores devolvem null quando o ID não muda.
        val renomeado = DocumentsContract.renameDocument(resolver, uri(origem.id), novoNome) ?: uri(origem.id)
        val obtido = nomeDe(renomeado)
        if (obtido != novoNome) {
            DocumentsContract.renameDocument(resolver, renomeado, caminho.nome)
            throw IOException("O armazenamento trocou o nome \"$novoNome\" por \"$obtido\"")
        }
    }

    override fun mover(caminho: CaminhoWiki, novaPasta: CaminhoWiki) = traduzir {
        val destino = novaPasta / caminho.nome
        if (achar(destino) != null) throw ArquivoJaExiste(destino)
        val origem = achar(caminho) ?: throw ArquivoNaoEncontrado(caminho)
        val pai = idDaPasta(caminho.pai) ?: throw ArquivoNaoEncontrado(caminho.pai)
        val novoPai = idDaPasta(novaPasta) ?: throw ArquivoNaoEncontrado(novaPasta)
        esquecer(origem.entrada)
        DocumentsContract.moveDocument(resolver, uri(origem.id), uri(pai), uri(novoPai))
        if (achar(destino) == null) throw IOException("Não foi possível mover: $caminho")
    }

    override fun excluirArquivo(caminho: CaminhoWiki) = traduzir {
        val doc = achar(caminho) ?: throw ArquivoNaoEncontrado(caminho)
        if (doc.entrada.ehPasta) throw IOException("Não é um arquivo: $caminho")
        esquecer(doc.entrada)
        if (!DocumentsContract.deleteDocument(resolver, uri(doc.id))) throw IOException("Não foi possível excluir: $caminho")
    }

    /** O provedor pode ajustar o nome pedido; nesse caso desfaz, para nada ficar com nome inesperado. */
    private fun criarDocumento(caminho: CaminhoWiki, tipo: String): Uri {
        val pai = idDaPasta(caminho.pai) ?: throw ArquivoNaoEncontrado(caminho.pai)
        val criado = DocumentsContract.createDocument(resolver, uri(pai), tipo, caminho.nome)
            ?: throw IOException("Não foi possível criar: $caminho")
        val obtido = nomeDe(criado)
        if (obtido != caminho.nome) {
            DocumentsContract.deleteDocument(resolver, criado)
            throw IOException("O armazenamento trocou o nome \"${caminho.nome}\" por \"$obtido\"")
        }
        return criado
    }

    private fun achar(caminho: CaminhoWiki): Doc? {
        if (caminho.ehRaiz) return Doc(idRaiz, EntradaArquivo(caminho, true, 0, 0))
        return filhos(caminho.pai).firstOrNull { it.entrada.caminho == caminho }
    }

    private fun idDaPasta(caminho: CaminhoWiki): String? {
        if (caminho.ehRaiz) return idRaiz
        synchronized(pastas) { pastas[caminho] }?.let { return it }
        return achar(caminho)?.takeIf { it.entrada.ehPasta }?.id
    }

    private fun filhos(pasta: CaminhoWiki): List<Doc> = traduzir {
        val emCache = synchronized(pastas) { pasta in pastas }
        val id = idDaPasta(pasta) ?: return@traduzir emptyList()
        try {
            consultar(pasta, id)
        } catch (erro: Exception) {
            if (!emCache) throw erro
            esquecerPastas()
            idDaPasta(pasta)?.let { consultar(pasta, it) }.orEmpty()
        }
    }

    private fun consultar(pasta: CaminhoWiki, id: String): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, id)
        val docs = mutableListOf<Doc>()
        val cursor = resolver.query(uri, COLUNAS, null, null) ?: throw IOException("Sem resposta ao listar: $pasta")
        cursor.use {
            while (it.moveToNext()) {
                val nome = it.getString(1) ?: continue
                if (nome.isEmpty() || nome == "." || nome == ".." || '/' in nome) continue
                val ehPasta = it.getString(2) == Document.MIME_TYPE_DIR
                val tamanho = if (it.isNull(3)) 0 else it.getLong(3)
                val modificado = if (it.isNull(4)) 0 else it.getLong(4)
                docs += Doc(it.getString(0), EntradaArquivo(pasta / nome, ehPasta, tamanho, modificado))
            }
        }
        synchronized(pastas) {
            arquivos.keys.removeAll { it.pai == pasta }
            docs.forEach { (if (it.entrada.ehPasta) pastas else arquivos)[it.entrada.caminho] = it.id }
        }
        return docs.sortedBy { it.entrada.caminho.texto }
    }

    private fun esquecer(entrada: EntradaArquivo) {
        if (entrada.ehPasta) esquecerPastas() else synchronized(pastas) { arquivos.remove(entrada.caminho) }
    }

    private fun esquecerPastas() = synchronized(pastas) { pastas.clear(); arquivos.clear() }

    private fun nomeDe(uri: Uri): String? =
        resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun uri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(arvore, id)

    /** Provedores sinalizam falhas com exceções variadas; quem chama só precisa tratar [IOException]. */
    private inline fun <T> traduzir(acao: () -> T): T = try {
        acao()
    } catch (erro: SecurityException) {
        throw SemPermissao(erro)
    } catch (erro: IllegalArgumentException) {
        throw IOException(erro.message, erro)
    } catch (erro: IllegalStateException) {
        throw IOException(erro.message, erro)
    } catch (erro: UnsupportedOperationException) {
        throw IOException("Operação não suportada por este armazenamento", erro)
    }

    private companion object {
        /** Tipo genérico: com `text/markdown`, o provedor acrescentaria uma extensão aos temporários. */
        const val TIPO_BINARIO = "application/octet-stream"
        val COLUNAS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}

class SemPermissao(causa: Throwable) : IOException("O acesso à pasta foi perdido. Escolha a pasta de novo.", causa)

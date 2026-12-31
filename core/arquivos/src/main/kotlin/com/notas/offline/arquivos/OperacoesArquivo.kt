package com.notas.offline.arquivos

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

data class EntradaArquivo(
    val caminho: Caminho,
    val ehPasta: Boolean,
    val tamanho: Long,
    val modificadoEmMs: Long,
)

/**
 * Operações mínimas que o app precisa do armazenamento. São bloqueantes: chame fora da thread principal.
 * Nenhuma delas substitui um arquivo existente; quem substitui, com segurança, é [EscritaAtomica].
 */
interface OperacoesArquivo {
    /** `null` quando não existe. */
    fun info(caminho: Caminho): EntradaArquivo?

    /** Conteúdo direto da pasta; lista vazia quando ela não existe. */
    fun listar(pasta: Caminho): List<EntradaArquivo>

    fun abrirLeitura(caminho: Caminho): InputStream

    /** Cria um arquivo novo e só retorna depois de o conteúdo ter ido para o disco. Falha se ele já existir. */
    fun criar(caminho: Caminho, escrever: (OutputStream) -> Unit)

    /** Cria a pasta e as que faltarem acima dela. Não faz nada se já existir. */
    fun criarPasta(caminho: Caminho)

    /** Renomeia dentro da mesma pasta. Falha se o destino já existir. */
    fun renomear(caminho: Caminho, novoNome: String)

    /** Move um arquivo ou uma pasta inteira para dentro de outra pasta. Falha se já houver algo com o nome lá. */
    fun mover(caminho: Caminho, novaPasta: Caminho)

    /** Exclui um arquivo. Usado somente nos temporários do próprio app e nas versões antigas em `_sistema/versoes/`. */
    fun excluirArquivo(caminho: Caminho)
}

class ArquivoJaExiste(caminho: Caminho) : IOException("Já existe: $caminho")
class ArquivoNaoEncontrado(caminho: Caminho) : IOException("Não encontrado: $caminho")

fun OperacoesArquivo.lerBytes(caminho: Caminho): ByteArray = abrirLeitura(caminho).use { it.readBytes() }
fun OperacoesArquivo.lerTexto(caminho: Caminho): String = lerBytes(caminho).toString(Charsets.UTF_8)
fun OperacoesArquivo.sha256(caminho: Caminho): String = abrirLeitura(caminho).use { it.sha256() }

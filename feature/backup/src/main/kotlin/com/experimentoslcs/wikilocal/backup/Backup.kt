package com.experimentoslcs.wikilocal.backup

import com.experimentoslcs.wikilocal.arquivos.ArquivoNaoEncontrado
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EntradaArquivo
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.sha256
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ArquivoDeBackup(val caminho: CaminhoWiki, val data: LocalDate, val tamanho: Long)

/** Resultado de recalcular o SHA-256 de cada arquivo de um `.zip`, sem tocar na wiki. */
data class Conferencia(
    val temManifesto: Boolean,
    val integros: Map<String, String>,
    /** Conteúdo diferente do manifesto. */
    val divergentes: List<String>,
    /** Estão no manifesto, mas não no `.zip`. */
    val faltando: List<String>,
    /** Estão no `.zip`, mas não no manifesto. Sem manifesto, são todos. */
    val semRegistro: Map<String, String>,
) {
    val tudoConfere: Boolean get() = temManifesto && divergentes.isEmpty() && faltando.isEmpty() && semRegistro.isEmpty()
}

data class Restaurados(val novos: Int, val trocados: Int, val iguais: Int, val pasta: CaminhoWiki?)

/**
 * Cópia da wiki inteira em um `.zip` na pasta de backups (seção 8). Nenhum backup é excluído pelo app, e
 * restaurar nunca perde o que está na wiki: a versão atual de um arquivo trocado vai antes para `lixeira/`.
 */
class Backup(
    private val wiki: OperacoesArquivo,
    private val escritaWiki: EscritaAtomica,
    private val backups: OperacoesArquivo,
    private val relogio: Clock = Clock.systemDefaultZone(),
    /** Chamado em volta da leitura de cada arquivo, para não pegar uma gravação do app pela metade. */
    private val comTrava: (() -> Unit) -> Unit = { it() },
) {
    private val escritaBackups = EscritaAtomica(backups)

    fun listar(): List<ArquivoDeBackup> = backups.listar(CaminhoWiki.RAIZ).mapNotNull { entrada ->
        val data = NOME.matchEntire(entrada.caminho.nome)?.takeIf { !entrada.ehPasta }?.groupValues?.get(1) ?: return@mapNotNull null
        try { ArquivoDeBackup(entrada.caminho, LocalDate.parse(data), entrada.tamanho) } catch (_: DateTimeParseException) { null }
    }.sortedWith(compareByDescending<ArquivoDeBackup> { it.data }.thenByDescending { it.caminho.nome.length }.thenByDescending { it.caminho.nome })

    fun criar(progresso: (feitos: Int, total: Int) -> Unit = { _, _ -> }): CaminhoWiki {
        limparInterrompidos()
        val base = "wiki-backup--${LocalDate.now(relogio)}"
        val destino = generateSequence(1) { it + 1 }.map { CaminhoWiki.de(if (it == 1) "$base.zip" else "$base--$it.zip") }
            .first { backups.info(it) == null }
        val entradas = mutableListOf<EntradaArquivo>()
        comTrava { entradas += tudoEm(CaminhoWiki.RAIZ) }
        val total = entradas.count { !it.ehPasta }
        val hashes = LinkedHashMap<String, String>()
        escritaBackups.gravar(destino, Precondicao.NaoExiste, validar = { pronto -> validar(pronto, hashes) }) { saida ->
            val zip = ZipOutputStream(saida)
            entradas.forEach { entrada ->
                if (entrada.ehPasta) {
                    zip.putNextEntry(ZipEntry("${entrada.caminho}/").apply { time = entrada.modificadoEmMs })
                    zip.closeEntry()
                    return@forEach
                }
                zip.putNextEntry(ZipEntry(entrada.caminho.texto).apply { time = entrada.modificadoEmMs })
                val resumo = MessageDigest.getInstance("SHA-256")
                comTrava {
                    try {
                        wiki.abrirLeitura(entrada.caminho).use { it.copyTo(DigestOutputStream(zip, resumo)) }
                    } catch (erro: ArquivoNaoEncontrado) {
                        throw IOException("As notas mudaram durante o backup. Tente de novo.", erro)
                    }
                }
                zip.closeEntry()
                hashes[entrada.caminho.texto] = resumo.emHex()
                progresso(hashes.size, total)
            }
            zip.putNextEntry(ZipEntry(Manifesto.NOME))
            zip.write(Manifesto.escrever(hashes).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
        }
        return destino
    }

    fun conferir(backup: CaminhoWiki): Conferencia = conferir { backups.abrirLeitura(backup) }

    fun conferir(abrir: () -> InputStream): Conferencia {
        val calculados = LinkedHashMap<String, String>()
        var manifesto: Map<String, String>? = null
        val ilegiveis = mutableListOf<String>()
        percorrer(abrir) { nome, conteudo ->
            if (nome == Manifesto.NOME) manifesto = Manifesto.ler(conteudo.readBytes().toString(Charsets.UTF_8))
            else {
                CaminhoWiki.de(nome) // recusa caminhos que sairiam da pasta de destino
                if (nome in calculados) ilegiveis += nome
                calculados[nome] = conteudo.sha256()
            }
        }
        val esperados = manifesto ?: return Conferencia(false, emptyMap(), emptyList(), emptyList(), calculados)
        return Conferencia(
            temManifesto = true,
            integros = calculados.filter { esperados[it.key] == it.value && it.key !in ilegiveis },
            divergentes = calculados.keys.filter { it in esperados && (esperados[it] != calculados[it] || it in ilegiveis) },
            faltando = esperados.keys.filter { it !in calculados },
            semRegistro = calculados.filterKeys { it !in esperados },
        )
    }

    fun abrir(backup: CaminhoWiki): InputStream = backups.abrirLeitura(backup)

    /** Põe na wiki os arquivos de [aceitos] (caminho e hash). O que só existe na wiki continua lá. */
    fun restaurar(aceitos: Map<String, String>, abrir: () -> InputStream): Restaurados {
        EstruturaWiki.garantir(wiki)
        var novos = 0
        var trocados = 0
        var iguais = 0
        val guarda by lazy { pastaLivre(wiki, EstruturaWiki.LIXEIRA / "restauracao--${LocalDate.now(relogio)}") }
        percorrer(abrir) { nome, conteudo ->
            val esperado = aceitos[nome] ?: return@percorrer
            val caminho = CaminhoWiki.de(nome)
            // O índice descreve a wiki de quando o backup foi feito; a próxima leitura monta outro.
            if (caminho == EstruturaWiki.INDICE || EscritaAtomica.ehTemporario(caminho.nome)) return@percorrer
            comTrava {
                val atual = wiki.info(caminho)
                if (atual?.ehPasta == true) throw IOException("Existe uma pasta no lugar do arquivo: $caminho")
                val hash = atual?.let { wiki.sha256(caminho) }
                if (hash == esperado) iguais++ else {
                    if (hash != null) {
                        val copia = guarda / caminho.texto
                        wiki.criarPasta(copia.pai)
                        wiki.criar(copia) { saida -> wiki.abrirLeitura(caminho).use { it.copyTo(saida) } }
                        if (wiki.sha256(copia) != hash) throw IOException("A cópia de segurança não confere: $copia")
                    }
                    gravarConferido(wiki, escritaWiki, caminho, hash, esperado, conteudo)
                    if (hash == null) novos++ else trocados++
                }
            }
        }
        return Restaurados(novos, trocados, iguais, if (trocados > 0) guarda else null)
    }

    /** Modo recuperação: extrai só os íntegros, em uma pasta nova ao lado dos backups. */
    fun recuperar(aceitos: Map<String, String>, abrir: () -> InputStream): Restaurados {
        val pasta = pastaLivre(backups, CaminhoWiki.de("recuperacao--${LocalDate.now(relogio)}"))
        backups.criarPasta(pasta)
        var novos = 0
        percorrer(abrir) { nome, conteudo ->
            val esperado = aceitos[nome] ?: return@percorrer
            gravarConferido(backups, escritaBackups, pasta / nome, null, esperado, conteudo)
            novos++
        }
        return Restaurados(novos, 0, 0, pasta)
    }

    // --- Partes ---

    private fun gravarConferido(ops: OperacoesArquivo, escrita: EscritaAtomica, caminho: CaminhoWiki, atual: String?, esperado: String, conteudo: InputStream) {
        val condicao = atual?.let(Precondicao::SemMudancaDesde) ?: Precondicao.NaoExiste
        escrita.gravar(caminho, condicao, validar = { novo ->
            if (ops.sha256(novo) != esperado) throw IOException("O arquivo mudou dentro do backup durante a leitura: $caminho")
        }) { conteudo.copyTo(it) }
    }

    /** Relê o `.zip` já gravado e confere cada arquivo antes de ele receber o nome definitivo. */
    private fun validar(pronto: CaminhoWiki, hashes: Map<String, String>) {
        val lido = conferir { backups.abrirLeitura(pronto) }
        if (!lido.tudoConfere || lido.integros != hashes) throw IOException("O backup gravado não confere com as notas. Tente de novo.")
    }

    private fun percorrer(abrir: () -> InputStream, acao: (String, InputStream) -> Unit) = try {
        ZipInputStream(abrir().buffered()).use { zip ->
            var entradas = 0
            while (true) {
                val entrada = zip.nextEntry ?: break
                entradas++
                if (!entrada.isDirectory) acao(entrada.name, object : FilterInputStream(zip) { override fun close() = Unit })
            }
            if (entradas == 0) throw IOException("Este arquivo não é um .zip válido.")
        }
    } catch (erro: ZipException) {
        throw IOException("O .zip está danificado: ${erro.message}", erro)
    } catch (erro: IllegalArgumentException) {
        throw IOException("O .zip tem um caminho inválido e não foi usado.", erro)
    }

    /** Pastas vazias entram como entrada própria; as outras são recriadas pelos arquivos. */
    private fun tudoEm(pasta: CaminhoWiki): List<EntradaArquivo> = wiki.listar(pasta).filter { !EscritaAtomica.ehTemporario(it.caminho.nome) }.flatMap {
        if (it.ehPasta) tudoEm(it.caminho).ifEmpty { listOf(it) } else listOf(it)
    }

    /** Um backup que parou no meio deixa só o temporário, que nunca chegou a ser um backup. */
    private fun limparInterrompidos() {
        val nomes = backups.listar(CaminhoWiki.RAIZ).map { it.caminho }
        nomes.filter { it.nome.startsWith("wiki-backup--") && it.nome.endsWith(EscritaAtomica.SUFIXO_NOVO) }.forEach(backups::excluirArquivo)
    }

    private fun pastaLivre(ops: OperacoesArquivo, base: CaminhoWiki): CaminhoWiki =
        generateSequence(1) { it + 1 }.map { if (it == 1) base else base.irmao("${base.nome}--$it") }.first { ops.info(it) == null }

    private fun MessageDigest.emHex() = digest().joinToString("") { "%02x".format(it) }

    private companion object { val NOME = Regex("wiki-backup--(\\d{4}-\\d{2}-\\d{2})(?:--\\d+)?\\.zip") }
}

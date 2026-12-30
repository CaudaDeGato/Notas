package com.experimentoslcs.wikilocal.syncreconcile

import com.experimentoslcs.wikilocal.arquivos.ArquivoNaoEncontrado
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EntradaArquivo
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.MudouForaDoApp
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.lerBytes
import com.experimentoslcs.wikilocal.arquivos.lerTexto
import com.experimentoslcs.wikilocal.arquivos.sha256
import com.experimentoslcs.wikilocal.indexgraph.Area
import com.experimentoslcs.wikilocal.indexgraph.Catalogo
import com.experimentoslcs.wikilocal.indexgraph.Documento
import com.experimentoslcs.wikilocal.indexgraph.Frontmatter
import com.experimentoslcs.wikilocal.indexgraph.IdEstavel
import com.experimentoslcs.wikilocal.indexgraph.LeituraMeta
import com.experimentoslcs.wikilocal.indexgraph.MetaItem
import com.experimentoslcs.wikilocal.indexgraph.MetaJson
import com.experimentoslcs.wikilocal.indexgraph.NomeArquivo
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

data class Pendencias(val conflitos: List<Conflito> = emptyList(), val sugestoes: List<Sugestao> = emptyList())

/** As duas versões de um conflito, como estavam ao abrir a tela. */
data class Comparado(
    val conflito: Conflito,
    val a: Versao,
    val b: Versao,
) {
    /** [texto] só existe quando os dois lados têm texto legível em UTF-8. */
    data class Versao(val texto: String?, val sha256: String?, val tamanho: Long, val modificadoEmMs: Long)

    val comparavel: Boolean get() = a.texto != null && b.texto != null
}

/**
 * Compara o disco com a última varredura (seção 4). A varredura só escreve em `_sistema/` e no campo
 * `ultimo_nome_conhecido`; o resto depende de uma decisão do usuário. Nada é excluído: a versão preterida
 * vai para `lixeira/`.
 */
class Reconciliador(
    private val ops: OperacoesArquivo,
    private val escrita: EscritaAtomica,
    private val relogio: Clock = Clock.systemDefaultZone(),
) {
    fun varrer(catalogo: Catalogo): Pendencias {
        val anterior = lerIndice()
        val arquivos = LinkedHashMap<CaminhoWiki, ArquivoVisto>()
        val porDocumento = catalogo.documentos.associate { doc -> doc.caminho to arquivosDe(doc) }
        porDocumento.values.flatten().forEach { arquivos[it.caminho] = assinatura(it, anterior) }

        // Camada 1: o ID diz quem é, onde quer que esteja.
        val porId = catalogo.documentos.filter { it.id != null }.groupBy { it.id!! }
        val vistos = porId.mapValues { (id, docs) ->
            val oficial = docs.firstOrNull { it.caminho == anterior.documentos[id]?.caminho }
                ?: docs.minWith(compareBy({ it.caminho.nome.length }, { it.caminho.texto }))
            DocumentoVisto(id, oficial.caminho, oficial.titulo)
        }
        porId.values.mapNotNull { it.singleOrNull() }.forEach(::atualizarNomeConhecido)

        val conflitos = buildList {
            porId.forEach { (id, docs) ->
                val oficial = docs.first { it.caminho == vistos.getValue(id).caminho }
                docs.filter { it !== oficial }.forEach { add(duplicado(oficial, it, arquivos)) }
            }
            catalogo.documentos.filter { it.area == Area.ITENS || it.temPasta }
                .forEach { addAll(copias(it, porDocumento.getValue(it.caminho), arquivos)) }
        }

        val sumidos = anterior.documentos.filterKeys { it !in vistos }
        val sugestoes = sugerir(catalogo, sumidos.values, porDocumento, arquivos, anterior)
            .filter { it.chave !in anterior.ignoradas }

        val novos = conflitos.filter { it.chave !in anterior.registrados }
        if (novos.isNotEmpty()) registrar(novos.map { linha(it, "pendente", null) })

        gravarIndice(anterior, Indice(
            // Mantém as assinaturas do que sumiu, para reconhecer o arquivo se ele reaparecer em outro lugar.
            arquivos = anterior.arquivos.filterKeys { c -> sumidos.values.any { c.dentroDe(it.caminho) } } + arquivos,
            documentos = sumidos + vistos,
            registrados = conflitos.map { it.chave }.toSet(),
            ignoradas = anterior.ignoradas,
        ))
        return Pendencias(conflitos, sugestoes)
    }

    fun comparar(conflito: Conflito): Comparado {
        fun versao(caminho: CaminhoWiki, texto: CaminhoWiki?): Comparado.Versao {
            val info = ops.info(texto ?: caminho) ?: throw ArquivoNaoEncontrado(caminho)
            if (texto == null) {
                val hash = if (info.ehPasta || info.tamanho > LIMITE_ASSINATURA) null else ops.sha256(caminho)
                return Comparado.Versao(null, hash, info.tamanho, info.modificadoEmMs)
            }
            val bytes = ops.lerBytes(texto)
            val lido = bytes.toString(Charsets.UTF_8).takeIf { it.toByteArray(Charsets.UTF_8).contentEquals(bytes) }
            return Comparado.Versao(lido, bytes.sha256(), info.tamanho, info.modificadoEmMs)
        }
        return Comparado(conflito, versao(conflito.a, conflito.textoA), versao(conflito.b, conflito.textoB))
    }

    /** Aplica a decisão. Falha com [MudouForaDoApp] se uma das versões mudou desde [comparar]. */
    fun resolver(comparado: Comparado, decisao: Decisao) {
        val conflito = comparado.conflito
        conferir(conflito.a, conflito.textoA, comparado.a)
        conferir(conflito.b, conflito.textoB, comparado.b)
        when (decisao) {
            Decisao.MANTER_A -> arquivar(conflito.b)
            Decisao.MANTER_B -> when {
                !conflito.copiaNaMesmaPasta -> arquivar(conflito.a)
                comparado.comparavel -> {
                    // Copia antes de trocar: em nenhum momento o item fica sem nota.
                    arquivarCopia(conflito.a)
                    escrita.gravarTexto(conflito.a, comparado.b.texto!!, Precondicao.SemMudancaDesde(comparado.a.sha256!!))
                    arquivar(conflito.b)
                }
                else -> {
                    arquivar(conflito.a)
                    ops.renomear(conflito.b, conflito.a.nome)
                }
            }
            Decisao.MESCLAR -> {
                require(comparado.comparavel) { "Só textos podem ser mesclados" }
                val destino = conflito.textoA!!
                arquivarCopia(destino)
                escrita.gravarTexto(destino, mesclado(comparado), Precondicao.SemMudancaDesde(comparado.a.sha256!!))
                arquivar(conflito.b)
            }
            Decisao.SEPARAR -> {
                require(!conflito.copiaNaMesmaPasta) { "Só documentos inteiros podem ser separados" }
                gravarId(conflito.b, IdEstavel.novoItem(relogio.millis()))
            }
        }
        registrar(listOf(linha(conflito, "resolvido", decisao.chave)))
    }

    /** Cabeçalho de A, para manter ID e campos, com os dois corpos. */
    fun mesclado(comparado: Comparado): String {
        val a = Frontmatter.ler(comparado.a.texto!!)
        val b = Frontmatter.ler(comparado.b.texto!!)
        return comparado.a.texto.removeSuffix(a.corpo) + Comparacao.mesclar(a.corpo, b.corpo)
    }

    fun aceitar(sugestao: Sugestao) {
        when (sugestao) {
            is Sugestao.Religar -> gravarId(sugestao.arquivo, sugestao.id, sugestao.titulo)
            is Sugestao.Anexar -> ops.mover(sugestao.arquivo, sugestao.item)
        }
    }

    /** ID do documento, criando um se ele ainda não tiver. Necessário para poder ligar a ele. */
    fun garantirId(documento: Documento): IdEstavel =
        documento.id ?: IdEstavel.novoItem(relogio.millis()).also { gravarId(documento.caminho, it, documento.titulo) }

    fun ignorar(sugestao: Sugestao) {
        val indice = lerIndice()
        gravarIndice(indice, indice.copy(ignoradas = indice.ignoradas + sugestao.chave))
    }

    // --- Detecção ---

    private fun duplicado(a: Documento, b: Documento, arquivos: Map<CaminhoWiki, ArquivoVisto>): Conflito {
        val notaA = a.nota
        val notaB = b.nota
        val textoDiverge = notaA != null && notaB != null && arquivos[notaA]?.sha256 != arquivos[notaB]?.sha256
        return Conflito(
            tipo = if (textoDiverge) TipoConflito.TEXTO_DIVERGENTE else TipoConflito.ID_DUPLICADO,
            alvoId = a.id,
            documento = a.caminho,
            titulo = a.titulo,
            a = a.caminho,
            b = b.caminho,
            textoA = notaA.takeIf { notaB != null },
            textoB = notaB.takeIf { notaA != null },
            copiaNaMesmaPasta = false,
        )
    }

    /** `x (1).pdf` ao lado de `x.pdf`, com conteúdo diferente. Cópias idênticas não são conflito. */
    private fun copias(
        doc: Documento,
        conteudo: List<EntradaArquivo>,
        arquivos: Map<CaminhoWiki, ArquivoVisto>,
    ): List<Conflito> = conteudo.mapNotNull { entrada ->
        val copia = entrada.caminho
        val nomeOriginal = nomeSemMarcaDeCopia(copia.nome) ?: return@mapNotNull null
        val original = copia.irmao(nomeOriginal)
        val assinaturaA = arquivos[original] ?: return@mapNotNull null
        val assinaturaB = arquivos.getValue(copia)
        if (assinaturaA.tamanho == assinaturaB.tamanho && assinaturaA.sha256 == assinaturaB.sha256) return@mapNotNull null
        val ehTexto = original == doc.nota
        Conflito(
            tipo = if (ehTexto) TipoConflito.TEXTO_DIVERGENTE else TipoConflito.MIDIA_DIVERGENTE,
            alvoId = doc.anexos.firstOrNull { doc.caminho / it.arquivo == original }?.id ?: doc.id,
            documento = doc.caminho,
            titulo = if (ehTexto) doc.titulo else "${doc.titulo}: $nomeOriginal",
            a = original,
            b = copia,
            textoA = original.takeIf { ehTexto },
            textoB = copia.takeIf { ehTexto },
            copiaNaMesmaPasta = true,
        )
    }

    /** Camadas 2 (conteúdo) e 3 (nome e vizinhança). */
    private fun sugerir(
        catalogo: Catalogo,
        sumidos: Collection<DocumentoVisto>,
        porDocumento: Map<CaminhoWiki, List<EntradaArquivo>>,
        arquivos: Map<CaminhoWiki, ArquivoVisto>,
        anterior: Indice,
    ): List<Sugestao> {
        val assinaturaDosSumidos = sumidos.associateWith { sumido ->
            anterior.arquivos.filterKeys { it.dentroDe(sumido.caminho) }.values.mapNotNull { it.sha256 }.toSet()
        }
        val itens = catalogo.documentos.filter { it.area == Area.ITENS && it.id != null && it.nota != it.caminho }
        val usados = mutableSetOf<IdEstavel>()
        return catalogo.documentos.filter { it.id == null }.mapNotNull { doc ->
            val hashes = porDocumento.getValue(doc.caminho).filter { it.tamanho > 0 }
                .mapNotNull { arquivos.getValue(it.caminho).sha256 }.toSet()
            val livres = sumidos.filter { it.id !in usados }
            val porConteudo = livres.firstOrNull { s -> assinaturaDosSumidos.getValue(s).any { it in hashes } }
            val sumido = porConteudo ?: livres.filter { parecidos(doc.caminho.nome, it.caminho.nome) }.singleOrNull()
            val podeTerId = doc.area == Area.ITENS && doc.nota != doc.caminho || doc.nota != null
            if (sumido != null && podeTerId) {
                usados += sumido.id
                return@mapNotNull Sugestao.Religar(doc.caminho, sumido.id, sumido.titulo, porConteudo != null)
            }
            // Arquivo solto com o nome de um item que já existe.
            val ehArquivo = porDocumento.getValue(doc.caminho).singleOrNull()?.caminho == doc.caminho
            itens.filter { ehArquivo && parecidos(doc.caminho.nome, it.caminho.nome) }.singleOrNull()
                ?.takeIf { ops.info(it.caminho / doc.caminho.nome) == null }
                ?.let { Sugestao.Anexar(doc.caminho, it.caminho, it.titulo) }
        }
    }

    /** Mesmo nome base antes do `--` e, se os dois tiverem data, a mesma data. */
    private fun parecidos(a: String, b: String): Boolean {
        fun nome(texto: String) = NomeArquivo.ler((nomeSemMarcaDeCopia(texto) ?: texto).replace(EXTENSAO, ""))
        val x = nome(a)
        val y = nome(b)
        val base = NomeArquivo.slug(x.base)
        return base.length >= 4 && base == NomeArquivo.slug(y.base) && (x.data == null || y.data == null || x.data == y.data)
    }

    private fun arquivosDe(doc: Documento): List<EntradaArquivo> {
        fun descer(pasta: CaminhoWiki): List<EntradaArquivo> = ops.listar(pasta)
            // Derivados são refeitos pelo app, e dois itens podem ter o mesmo texto extraído.
            .filter { !it.caminho.nome.startsWith('.') && it.caminho.nome != EstruturaWiki.DERIVADOS && !EscritaAtomica.ehTemporario(it.caminho.nome) }
            .flatMap { if (it.ehPasta) descer(it.caminho) else listOf(it) }
        if (doc.nota == doc.caminho) return listOfNotNull(ops.info(doc.caminho))
        val info = ops.info(doc.caminho) ?: return emptyList()
        return if (info.ehPasta) descer(doc.caminho) else listOf(info)
    }

    private fun assinatura(entrada: EntradaArquivo, anterior: Indice): ArquivoVisto {
        val antes = anterior.arquivos[entrada.caminho]
        if (antes != null && antes.tamanho == entrada.tamanho && antes.modificadoEmMs == entrada.modificadoEmMs &&
            entrada.modificadoEmMs > 0
        ) return antes
        val hash = if (entrada.tamanho > LIMITE_ASSINATURA) null else ops.sha256(entrada.caminho)
        return ArquivoVisto(entrada.tamanho, entrada.modificadoEmMs, hash)
    }

    private fun atualizarNomeConhecido(doc: Documento) {
        if (doc.nota == doc.caminho) return
        val caminho = doc.caminho / EstruturaWiki.META
        if (ops.info(caminho) == null) return
        val texto = ops.lerTexto(caminho)
        val meta = (MetaJson.ler(texto) as? LeituraMeta.Valida)?.meta ?: return
        if (meta.ultimoNomeConhecido == doc.caminho.nome) return
        val novo = MetaJson.alterar(texto, mapOf("ultimo_nome_conhecido" to JsonPrimitive(doc.caminho.nome)))
        try {
            escrita.gravarTexto(caminho, novo, Precondicao.SemMudancaDesde(texto.toByteArray(Charsets.UTF_8).sha256()))
        } catch (_: MudouForaDoApp) {
            // Outro programa está mexendo neste item agora; a próxima varredura resolve.
        }
    }

    // --- Decisões ---

    private fun conferir(caminho: CaminhoWiki, texto: CaminhoWiki?, versao: Comparado.Versao) {
        val alvo = texto ?: caminho
        if (ops.info(alvo) == null) throw MudouForaDoApp(alvo)
        if (versao.sha256 != null && ops.sha256(alvo) != versao.sha256) throw MudouForaDoApp(alvo)
    }

    private fun arquivar(caminho: CaminhoWiki) = ops.mover(caminho, novaPastaNaLixeira(caminho))

    private fun arquivarCopia(caminho: CaminhoWiki) {
        val destino = novaPastaNaLixeira(caminho) / caminho.nome
        ops.criar(destino) { saida -> ops.abrirLeitura(caminho).use { it.copyTo(saida) } }
        if (ops.sha256(destino) != ops.sha256(caminho)) throw IOException("A cópia de segurança não confere: $destino")
    }

    /** Uma pasta por versão arquivada, com o caminho de origem no nome, para dar para achar no Meus Arquivos. */
    private fun novaPastaNaLixeira(origem: CaminhoWiki): CaminhoWiki {
        val nome = NomeArquivo.slug(origem.texto).take(80)
        val base = "conflito-$nome--${LocalDate.now(relogio)}"
        val pasta = generateSequence(1) { it + 1 }
            .map { EstruturaWiki.LIXEIRA / if (it == 1) base else "$base--$it" }
            .first { ops.info(it) == null }
        ops.criarPasta(pasta)
        return pasta
    }

    private fun gravarId(documento: CaminhoWiki, id: IdEstavel, titulo: String? = null) {
        val info = ops.info(documento) ?: throw ArquivoNaoEncontrado(documento)
        val alvo = if (info.ehPasta) documento / EstruturaWiki.META else documento
        val atual = if (ops.info(alvo) == null) null else ops.lerBytes(alvo)
        if (atual == null) {
            val agora = OffsetDateTime.now(relogio).truncatedTo(ChronoUnit.SECONDS)
            val meta = MetaItem(
                id, titulo ?: documento.nome, ultimoNomeConhecido = documento.nome, criadoEm = agora, atualizadoEm = agora,
            )
            escrita.gravarTexto(alvo, MetaJson.escrever(meta), Precondicao.NaoExiste)
            return
        }
        val texto = atual.toString(Charsets.UTF_8)
        if (!texto.toByteArray(Charsets.UTF_8).contentEquals(atual)) throw IOException("O arquivo não está em UTF-8: $alvo")
        val novo = if (!info.ehPasta) Frontmatter.ler(texto).com("id", id.texto).toString() else try {
            MetaJson.alterar(texto, mapOf("id" to JsonPrimitive(id.texto)))
        } catch (erro: RuntimeException) {
            throw IOException("O meta.json está danificado e precisa ser corrigido antes: $alvo", erro)
        }
        escrita.gravarTexto(alvo, novo, Precondicao.SemMudancaDesde(atual.sha256()))
    }

    // --- _sistema/ ---

    private fun linha(conflito: Conflito, estado: String, decisao: String?) = JsonObject(linkedMapOf(
        "timestamp" to JsonPrimitive(OffsetDateTime.now(relogio).truncatedTo(ChronoUnit.SECONDS).toString()),
        "tipo_conflito" to JsonPrimitive(conflito.tipo.chave),
        "alvo_id" to JsonPrimitive(conflito.alvoId?.texto),
        "caminhos" to JsonArray(listOf(conflito.a, conflito.b).map { JsonPrimitive(it.texto) }),
        "estado" to JsonPrimitive(estado),
        "decisao" to JsonPrimitive(decisao),
    )).toString()

    /** Backup com arquivos que não batem com o `manifesto.sha256`. [decisao] nula é o achado; com valor, o que foi feito. */
    fun registrarManifesto(arquivos: List<String>, decisao: String? = null) = registrar(listOf(JsonObject(linkedMapOf(
        "timestamp" to JsonPrimitive(OffsetDateTime.now(relogio).truncatedTo(ChronoUnit.SECONDS).toString()),
        "tipo_conflito" to JsonPrimitive("manifesto"),
        "alvo_id" to JsonNull,
        "caminhos" to JsonArray(arquivos.map(::JsonPrimitive)),
        "estado" to JsonPrimitive(if (decisao == null) "pendente" else "resolvido"),
        "decisao" to JsonPrimitive(decisao),
    )).toString()))

    private fun registrar(linhas: List<String>) {
        val caminho = EstruturaWiki.LOGS / "reconciliacao--${LocalDate.now(relogio)}.jsonl"
        val atual = if (ops.info(caminho) == null) null else ops.lerBytes(caminho)
        escrita.gravar(caminho, atual?.let { Precondicao.SemMudancaDesde(it.sha256()) } ?: Precondicao.NaoExiste) { saida ->
            atual?.let(saida::write)
            linhas.forEach { saida.write("$it\n".toByteArray(Charsets.UTF_8)) }
        }
    }

    private fun lerIndice(): Indice =
        if (ops.info(EstruturaWiki.INDICE) == null) Indice() else Indice.ler(ops.lerTexto(EstruturaWiki.INDICE))

    private fun gravarIndice(anterior: Indice, novo: Indice) {
        val existe = ops.info(EstruturaWiki.INDICE) != null
        if (existe && anterior == novo) return
        val condicao = if (existe) Precondicao.SemMudancaDesde(ops.sha256(EstruturaWiki.INDICE)) else Precondicao.NaoExiste
        escrita.gravarTexto(EstruturaWiki.INDICE, novo.paraJson(), condicao)
    }

    private fun CaminhoWiki.dentroDe(pasta: CaminhoWiki) = this == pasta || texto.startsWith("${pasta.texto}/")

    companion object {
        private const val LIMITE_ASSINATURA = 16L * 1024 * 1024
        private val EXTENSAO = Regex("\\.[A-Za-z0-9]{1,8}$")

        /** Marcas deixadas por Android, Windows e Syncthing ao copiar por cima. */
        private val MARCA_DE_COPIA =
            Regex("(.+?)(?: ?\\(\\d+\\)| - (?:C[oó]pia|Copy)(?: \\(\\d+\\))?|\\.sync-conflict-[\\w-]+)(\\.[^.]+)?")

        internal fun nomeSemMarcaDeCopia(nome: String): String? =
            MARCA_DE_COPIA.matchEntire(nome)?.let { it.groupValues[1] + it.groupValues[2] }
    }
}

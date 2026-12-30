package com.experimentoslcs.wikilocal.captureocr

import com.experimentoslcs.wikilocal.arquivos.ArquivoJaExiste
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EntradaArquivo
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import com.experimentoslcs.wikilocal.arquivos.OperacoesArquivo
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.lerTexto
import com.experimentoslcs.wikilocal.arquivos.sha256
import com.experimentoslcs.wikilocal.indexgraph.Anexo
import com.experimentoslcs.wikilocal.indexgraph.Documento
import com.experimentoslcs.wikilocal.indexgraph.Frontmatter
import com.experimentoslcs.wikilocal.indexgraph.IdEstavel
import com.experimentoslcs.wikilocal.indexgraph.LeituraMeta
import com.experimentoslcs.wikilocal.indexgraph.MetaItem
import com.experimentoslcs.wikilocal.indexgraph.MetaJson
import com.experimentoslcs.wikilocal.arquivos.lerBytes
import com.experimentoslcs.wikilocal.indexgraph.comCabecalho
import com.experimentoslcs.wikilocal.indexgraph.Montagem
import com.experimentoslcs.wikilocal.indexgraph.NomeArquivo
import com.experimentoslcs.wikilocal.indexgraph.TipoDeArquivo
import com.experimentoslcs.wikilocal.indexgraph.campos
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.io.InputStream
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Arquivo que vai entrar na wiki. [abrir] é chamado uma vez, na hora de copiar. */
class Entrada(val nome: String, val abrir: () -> InputStream)

/**
 * Criação e triagem de documentos. Os arquivos recebidos são copiados byte a byte, e nada é excluído:
 * remover é mover para `lixeira/`.
 */
class Itens(
    private val ops: OperacoesArquivo,
    private val escrita: EscritaAtomica,
    private val relogio: Clock = Clock.systemDefaultZone(),
    /** Largura e altura de uma imagem já copiada, ou nulo se não der para saber. */
    private val medir: (CaminhoWiki) -> Pair<Int, Int>? = { null },
) {
    /** Nota solta na caixa de entrada. */
    fun criarNota(titulo: String, corpo: String, completar: (Frontmatter) -> Frontmatter = { it }): CaminhoWiki {
        val conteudo = completar(Frontmatter.ler("").com("id", IdEstavel.novoItem(relogio.millis()).texto).com("titulo", titulo)).comCorpo(corpo)
        return nomesLivres(titulo).map { EstruturaWiki.CAIXA_DE_ENTRADA / "$it.md" }.first { caminho ->
            try {
                escrita.gravarTexto(caminho, conteudo.toString(), Precondicao.NaoExiste)
                true
            } catch (_: ArquivoJaExiste) {
                false
            }
        }
    }

    /** Documento com pasta própria na caixa de entrada. Devolve o caminho da `nota.md`. */
    fun criarComAnexos(titulo: String, texto: String, campos: Map<String, String>, entradas: List<Entrada>): CaminhoWiki {
        val pasta = novaPasta(EstruturaWiki.CAIXA_DE_ENTRADA, nomesLivres(titulo))
        val anexos = copiar(pasta, entradas)
        val corpo = listOf(texto.trim(), anexos.joinToString("\n\n") { referencia(it.arquivo) }).filter { it.isNotEmpty() }.joinToString("\n\n") + "\n"
        val nota = pasta / EstruturaWiki.NOTA
        escrita.gravarTexto(nota, corpo, Precondicao.NaoExiste)
        gravarMeta(pasta, IdEstavel.novoItem(relogio.millis()), titulo, Frontmatter.ler(""), anexos, campos)
        return nota
    }

    /** Copia arquivos para o documento e devolve o caminho atual da nota e os nomes usados. */
    fun anexar(nota: CaminhoWiki, entradas: List<Entrada>): Pair<CaminhoWiki, List<String>> {
        val atual = if (temPasta(nota)) nota else darPasta(nota, areaDe(nota).let { if (it == EstruturaWiki.NOTAS) EstruturaWiki.ITENS else it })
        val anexos = copiar(atual.pai, entradas)
        val meta = atual.pai / EstruturaWiki.META
        if (ops.info(meta) != null) {
            val texto = ops.lerTexto(meta)
            val lido = (MetaJson.ler(texto) as? LeituraMeta.Valida)?.takeIf { it.avisos.isEmpty() }?.meta
            // Com o meta.json danificado os arquivos ficam na pasta mesmo assim; só não ganham ID ainda.
            if (lido != null) escrita.gravarTexto(
                meta, MetaJson.escrever(lido.copy(anexos = lido.anexos + anexos, atualizadoEm = agora())),
                Precondicao.SemMudancaDesde(texto.toByteArray(Charsets.UTF_8).sha256()),
            )
        }
        return atual to anexos.map { it.arquivo }
    }

    /** Um arquivo solto (foto, PDF) vira um documento com pasta, mantendo o original intacto. */
    fun adotar(arquivo: CaminhoWiki, titulo: String): CaminhoWiki {
        val pasta = novaPasta(areaDe(arquivo).let { if (it == EstruturaWiki.NOTAS) EstruturaWiki.ITENS else it }, nomesLivres(arquivo.nome.substringBeforeLast('.'), comData = false))
        ops.mover(arquivo, pasta)
        val nota = pasta / EstruturaWiki.NOTA
        escrita.gravarTexto(nota, referencia(arquivo.nome) + "\n", Precondicao.NaoExiste)
        gravarMeta(pasta, IdEstavel.novoItem(relogio.millis()), titulo, Frontmatter.ler(""), listOf(anexo(pasta / arquivo.nome)), emptyMap())
        return nota
    }

    /** Tira da caixa de entrada: com pasta vai para `itens/`, e solta vai para `notas/`. Os links seguem o ID e continuam valendo. */
    fun tirarDaEntrada(documento: Documento): CaminhoWiki {
        val nota = documento.nota ?: throw IOException("Este documento ainda não tem texto.")
        return if (documento.temPasta) ops.moverComNomeLivre(documento.caminho, EstruturaWiki.ITENS) / nota.nome
        else ops.moverComNomeLivre(nota, EstruturaWiki.NOTAS)
    }

    /** Tira da lixeira: item volta para `itens/`, nota para `notas/` e arquivo solto para a caixa de entrada. */
    fun restaurar(documento: Documento): CaminhoWiki {
        val ehPasta = ops.info(documento.caminho)?.ehPasta ?: throw IOException("Não encontrado: ${documento.caminho}")
        return ops.moverComNomeLivre(documento.caminho, when {
            ehPasta -> EstruturaWiki.ITENS
            documento.nota != null -> EstruturaWiki.NOTAS
            else -> EstruturaWiki.CAIXA_DE_ENTRADA
        })
    }

    /** Acrescenta [tags] às que o documento já tem. */
    fun marcar(documento: Documento, tags: List<String>) = mudarTags(documento) { it + tags }

    /** Troca as tags [de] por [para], ou só as tira quando [para] é nulo. */
    fun trocarTags(documento: Documento, de: Collection<String>, para: String?) =
        mudarTags(documento) { atuais -> atuais.mapNotNull { if (it in de) para else it } }

    /** Muda as tags no mesmo lugar em que elas moram. */
    private fun mudarTags(documento: Documento, mudar: (List<String>) -> List<String>) {
        val nota = documento.nota ?: throw IOException("Este documento ainda não tem texto.")
        val bytes = ops.lerBytes(nota)
        val texto = bytes.toString(Charsets.UTF_8)
        if (!texto.toByteArray(Charsets.UTF_8).contentEquals(bytes)) throw IOException("O arquivo não está em UTF-8.")
        val cabecalho = Frontmatter.ler(texto)
        var atuais = cabecalho.lista("tags")
        if (documento.temPasta) {
            val caminho = documento.caminho / EstruturaWiki.META
            val json = ops.lerTexto(caminho)
            val meta = (MetaJson.ler(json) as? LeituraMeta.Valida)?.meta ?: throw IOException("O meta.json está danificado.")
            val notaMaisNova = (ops.info(nota)?.modificadoEmMs ?: 0) > (ops.info(caminho)?.modificadoEmMs ?: 0)
            atuais = meta.comCabecalho(cabecalho, notaMaisNova).first.tags
            escrita.gravarTexto(caminho, MetaJson.alterar(json, mapOf(
                "tags" to JsonArray(mudar(atuais).distinct().map(::JsonPrimitive)),
                "atualizado_em" to JsonPrimitive(agora().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
            )), Precondicao.SemMudancaDesde(json.toByteArray(Charsets.UTF_8).sha256()))
            if ("tags" !in cabecalho.valores) return
        }
        val novas = mudar(atuais).distinct()
        if (novas != cabecalho.lista("tags")) escrita.gravarTexto(nota, cabecalho.comLista("tags", novas).toString(), Precondicao.SemMudancaDesde(bytes.sha256()))
    }

    fun paraLixeira(caminho: CaminhoWiki): CaminhoWiki = ops.moverComNomeLivre(caminho, EstruturaWiki.LIXEIRA)

    /** Originais da pasta, sem os arquivos do próprio app. */
    fun anexosDe(pasta: CaminhoWiki): List<EntradaArquivo> = ops.listar(pasta).filter {
        !it.ehPasta && it.caminho.nome != EstruturaWiki.NOTA && it.caminho.nome != EstruturaWiki.META &&
            !it.caminho.nome.startsWith('.') && !EscritaAtomica.ehTemporario(it.caminho.nome)
    }

    // --- Partes ---

    private fun darPasta(nota: CaminhoWiki, area: CaminhoWiki): CaminhoWiki {
        val cabecalho = Frontmatter.ler(ops.lerTexto(nota))
        val nome = nota.nome.substringBeforeLast('.')
        val pasta = novaPasta(area, nomesLivres(nome, comData = false))
        val id = cabecalho.texto("id")?.let(IdEstavel::lerOuNulo)?.takeIf { it.ehItem } ?: IdEstavel.novoItem(relogio.millis())
        ops.mover(nota, pasta)
        if (nota.nome != EstruturaWiki.NOTA) ops.renomear(pasta / nota.nome, EstruturaWiki.NOTA)
        val titulo = cabecalho.texto("titulo")
            ?: cabecalho.corpo.lineSequence().firstOrNull { it.startsWith("# ") }?.drop(2)?.trim()?.ifEmpty { null } ?: nome
        gravarMeta(pasta, id, titulo, cabecalho, emptyList(), cabecalho.campos())
        val nova = pasta / EstruturaWiki.NOTA
        // Na pasta nova, um endereço relativo como `../foto.jpg` apontaria para outro lugar.
        val bytes = ops.lerBytes(nova)
        val corpo = Montagem.mudarDePasta(cabecalho.corpo, nota.pai, pasta)
        if (corpo != cabecalho.corpo && bytes.toString(Charsets.UTF_8).toByteArray(Charsets.UTF_8).contentEquals(bytes)) {
            escrita.gravarTexto(nova, cabecalho.comCorpo(corpo).toString(), Precondicao.SemMudancaDesde(bytes.sha256()))
        }
        return nova
    }

    private fun gravarMeta(
        pasta: CaminhoWiki, id: IdEstavel, titulo: String, cabecalho: Frontmatter, anexos: List<Anexo>, campos: Map<String, String>,
    ) {
        val meta = MetaItem(
            id, titulo, cabecalho.texto("tipo"), pasta.nome, agora(), agora(), cabecalho.lista("tags"),
            campos.mapValues { (chave, valor) -> valorDoCampo(chave, valor) }, anexos,
        )
        escrita.gravarTexto(pasta / EstruturaWiki.META, MetaJson.escrever(meta), Precondicao.NaoExiste)
    }

    private fun copiar(pasta: CaminhoWiki, entradas: List<Entrada>): List<Anexo> = entradas.map { entrada ->
        val limpo = nomeSeguro(entrada.nome)
        val base = limpo.substringBeforeLast('.')
        val extensao = limpo.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        val destino = generateSequence(1) { it + 1 }.map { pasta / if (it == 1) limpo else "$base--$it$extensao" }.first { ops.info(it) == null }
        escrita.gravar(destino, Precondicao.NaoExiste) { saida -> entrada.abrir().use { it.copyTo(saida) } }
        anexo(destino)
    }

    private fun anexo(caminho: CaminhoWiki) =
        Anexo(IdEstavel.novoAnexo(relogio.millis()), caminho.nome, ops.sha256(caminho), ops.info(caminho)?.tamanho, if (ehImagem(caminho.nome)) medir(caminho) else null)

    private fun novaPasta(area: CaminhoWiki, nomes: Sequence<String>): CaminhoWiki =
        nomes.map { area / it }.first { ops.info(it) == null }.also(ops::criarPasta)

    private fun nomesLivres(titulo: String, comData: Boolean = true): Sequence<String> {
        val nome = if (comData) NomeArquivo.novo(titulo, LocalDate.now(relogio)).toString() else titulo
        return generateSequence(1) { it + 1 }.map { if (it == 1) nome else "$nome${NomeArquivo.DELIMITADOR}$it" }
    }

    private fun temPasta(nota: CaminhoWiki) = nota.nome == EstruturaWiki.NOTA && nota.partes.size > 2
    private fun areaDe(caminho: CaminhoWiki) = CaminhoWiki.de(caminho.partes.first())
    private fun agora() = OffsetDateTime.now(relogio).truncatedTo(ChronoUnit.SECONDS)

    companion object {
        private val NUMERICOS = setOf("porcoes", "tempo_minutos")

        fun ehImagem(nome: String) = TipoDeArquivo.de(nome) == TipoDeArquivo.IMAGEM
        fun ehPdf(nome: String) = TipoDeArquivo.de(nome) == TipoDeArquivo.PDF

        /** Markdown que mostra a imagem ou liga ao arquivo. */
        fun referencia(nome: String): String {
            val endereco = if (nome.any { it.isWhitespace() || it in "()<>" }) "<${nome.replace("<", "").replace(">", "")}>" else nome
            val rotulo = nome.substringBeforeLast('.').replace(Regex("[\\[\\]]"), "")
            return if (ehImagem(nome)) "![$rotulo]($endereco)" else "[${nome.replace(Regex("[\\[\\]]"), "")}]($endereco)"
        }

        fun valorDoCampo(chave: String, valor: String): JsonPrimitive =
            (if (chave in NUMERICOS) valor.toLongOrNull()?.let(::JsonPrimitive) else null) ?: JsonPrimitive(valor)

        /** Mantém o nome original, trocando só o que o armazenamento do Android não aceita. */
        internal fun nomeSeguro(nome: String): String {
            val limpo = nome.substringAfterLast('/').replace(Regex("[\\p{Cntrl}\\\\:*?\"<>|]"), "-").trim().trimStart('.').trimEnd('.', ' ')
            val extensao = limpo.substringAfterLast('.', "").take(10)
            val base = limpo.removeSuffix(".$extensao").take(80).trim()
            val pronto = if (extensao.isEmpty() || extensao == limpo) limpo.take(80) else "$base.$extensao"
            return when {
                pronto.isBlank() || base.isEmpty() -> "arquivo" + if (extensao.isNotEmpty() && extensao != limpo) ".$extensao" else ""
                pronto.lowercase() == EstruturaWiki.NOTA || pronto.lowercase() == EstruturaWiki.META -> "original-$pronto"
                else -> pronto
            }
        }
    }
}

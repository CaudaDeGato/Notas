package com.notas.offline.indexgraph

import com.notas.offline.arquivos.CaminhoWiki
import com.notas.offline.arquivos.EntradaArquivo
import com.notas.offline.arquivos.EscritaAtomica
import com.notas.offline.arquivos.EstruturaWiki
import com.notas.offline.arquivos.OperacoesArquivo
import com.notas.offline.arquivos.lerTexto
import java.io.IOException

enum class Area { CAIXA_DE_ENTRADA, ITENS, NOTAS, LIXEIRA }

data class Documento(
    val area: Area,
    /** Pasta do item, ou o próprio arquivo em `notas/` e `caixa-de-entrada/`. */
    val caminho: CaminhoWiki,
    /** Arquivo de texto principal; nulo se for mídia solta ou item sem `nota.md`. */
    val nota: CaminhoWiki?,
    val id: IdEstavel?,
    val titulo: String,
    val tipo: String?,
    val tags: List<String>,
    val modificadoEmMs: Long,
    val links: List<LinkInterno>,
    val secoes: Set<String>,
    val anexos: List<Anexo> = emptyList(),
    /** Campos do modelo (`garantia_ate`, `porcoes`...), do `meta.json` ou do cabeçalho da nota. */
    val campos: Map<String, String> = emptyMap(),
    /** Corpo da nota, sem o cabeçalho. */
    val texto: String = "",
    /** Conteúdo de `derivados/ocr.txt`. */
    val textoExtraido: String = "",
    /** Originais da pasta do item, ou o próprio arquivo quando ele está solto. */
    val arquivos: List<String> = emptyList(),
    /** Começo do conteúdo de tabelas, JSON e código guardados junto da nota. */
    val textoDosArquivos: String = "",
) {
    /** Tem pasta própria, com `nota.md`, `meta.json` e anexos. */
    val temPasta: Boolean get() = nota != null && nota != caminho
}

data class Problema(val caminho: CaminhoWiki, val descricao: String)

data class Catalogo(val documentos: List<Documento>, val problemas: List<Problema>) {
    private val porId: Map<IdEstavel, Documento> = buildMap {
        documentos.forEach { doc ->
            doc.id?.let { putIfAbsent(it, doc) }
            doc.anexos.forEach { putIfAbsent(it.id, doc) }
        }
    }

    fun abrir(id: IdEstavel): Documento? = porId[id]

    /** Documentos com links para [alvo] ou para um anexo dele. */
    fun referenciasA(alvo: Documento): List<Documento> =
        documentos.filter { doc -> doc.caminho != alvo.caminho && doc.links.any { it.id?.let(::abrir)?.caminho == alvo.caminho } }
}

/** O título do cabeçalho ou, sem ele, o primeiro `# ` do texto. */
internal fun Frontmatter.titulo() = texto("titulo")
    ?: corpo.lineSequence().firstOrNull { it.startsWith("# ") }?.drop(2)?.trim()?.takeIf { it.isNotEmpty() }

private fun tituloDoNome(nome: String) =
    NomeArquivo.ler(nome).base.replace('-', ' ').trim().replaceFirstChar { it.uppercase() }.ifEmpty { nome }

/** O título com que as listas mostram a nota do arquivo [nota], quando ela não tem `meta.json`. */
fun tituloDaNota(nota: CaminhoWiki, conteudo: Frontmatter): String = conteudo.titulo()
    ?: tituloDoNome(if (nota.nome == EstruturaWiki.NOTA && nota.partes.size > 2) nota.pai.nome else nota.nome.substringBeforeLast('.'))

/** Lê a wiki inteira a partir dos arquivos. Somente leitura: nada é criado, movido ou corrigido aqui. */
class LeitorDaWiki(private val ops: OperacoesArquivo) {

    fun ler(): Catalogo {
        val problemas = mutableListOf<Problema>()
        val documentos = buildList {
            visiveis(EstruturaWiki.CAIXA_DE_ENTRADA).mapNotNullTo(this) { ler(Area.CAIXA_DE_ENTRADA, it, problemas) }
            visiveis(EstruturaWiki.ITENS).mapNotNullTo(this) { ler(Area.ITENS, it, problemas) }
            arquivosDe(EstruturaWiki.NOTAS).mapNotNullTo(this) { ler(Area.NOTAS, it, problemas) }
        }
        val catalogo = Catalogo(documentos, problemas)
        documentos.forEach { doc ->
            doc.links.forEach { link -> diagnosticar(link, catalogo)?.let { problemas += Problema(doc.caminho, it) } }
        }
        return catalogo.copy(problemas = problemas.toList())
    }

    /** Conteúdo da lixeira. Fica fora de [ler]: nada de lá conta como link, conflito ou pendência. */
    fun lerLixeira(): List<Documento> {
        val ignorados = mutableListOf<Problema>()
        fun descer(entrada: EntradaArquivo): List<Documento> {
            val filhos = if (entrada.ehPasta) visiveis(entrada.caminho) else return listOfNotNull(ler(Area.LIXEIRA, entrada, ignorados))
            return if (filhos.any { it.caminho.nome == EstruturaWiki.NOTA || it.caminho.nome == EstruturaWiki.META }) listOfNotNull(ler(Area.LIXEIRA, entrada, ignorados)) else filhos.flatMap(::descer)
        }
        return visiveis(EstruturaWiki.LIXEIRA).flatMap(::descer)
    }

    private fun diagnosticar(link: LinkInterno, catalogo: Catalogo): String? {
        val destino = link.id?.let(catalogo::abrir) ?: return "Link quebrado: ${link.rotulo}"
        val recorte = link.recorte
        return when {
            recorte is Recorte.Ilegivel -> "Recorte ilegível em \"${link.rotulo}\": ${recorte.texto}"
            // Um item sem nota.md pode ter a seção em outro arquivo; só acusa quando há texto para conferir.
            recorte is Recorte.Secao && link.id.ehItem && destino.nota != null && recorte.slug !in destino.secoes ->
                "Seção não encontrada em \"${link.rotulo}\": ${recorte.slug}"
            recorte is Recorte.Pagina -> pdfDe(link.id, destino)?.let { TextoPorArquivo.paginas(destino.textoExtraido, it) }
                ?.takeIf { recorte.numero > it }?.let { "Página ${recorte.numero} não existe em \"${link.rotulo}\": o PDF tem $it" }
            else -> null
        }
    }

    /** O PDF a que um link de página se refere: o anexo citado ou o único do item. */
    private fun pdfDe(id: IdEstavel, destino: Documento): String? = destino.anexos.firstOrNull { it.id == id }?.arquivo
        ?: destino.arquivos.singleOrNull { TipoDeArquivo.de(it) == TipoDeArquivo.PDF }

    private fun ler(area: Area, entrada: EntradaArquivo, problemas: MutableList<Problema>): Documento? = try {
        if (entrada.ehPasta) lerPasta(area, entrada) { problemas += Problema(entrada.caminho, it) }
        else lerArquivo(area, entrada)
    } catch (erro: IOException) {
        problemas += Problema(entrada.caminho, "Não foi possível ler: ${erro.message}")
        null
    }

    private fun lerPasta(area: Area, pasta: EntradaArquivo, avisar: (String) -> Unit): Documento {
        val conteudo = visiveis(pasta.caminho)
        val nota = conteudo.firstOrNull { !it.ehPasta && it.caminho.nome == EstruturaWiki.NOTA }
        val arquivoMeta = conteudo.firstOrNull { !it.ehPasta && it.caminho.nome == EstruturaWiki.META }
        val metaLido = when (val leitura = arquivoMeta?.let { MetaJson.ler(ops.lerTexto(it.caminho)) }) {
            null -> null.also { avisar("Pasta sem meta.json") }
            is LeituraMeta.Invalida -> null.also { avisar(leitura.motivo) }
            is LeituraMeta.Valida -> leitura.meta.also { leitura.avisos.forEach(avisar) }
        }
        val cabecalho = nota?.let { Frontmatter.ler(ops.lerTexto(it.caminho)) }
        val meta = if (metaLido == null || cabecalho == null) metaLido else {
            val (junto, divergencias) = metaLido.comCabecalho(cabecalho, nota.modificadoEmMs > arquivoMeta!!.modificadoEmMs)
            if (divergencias.isNotEmpty()) avisar("nota.md e meta.json discordam em: ${divergencias.joinToString()}. Edite e salve a nota para igualar.")
            junto
        }
        val originais = conteudo.filter { !it.ehPasta && it.caminho.nome != EstruturaWiki.NOTA && it.caminho.nome != EstruturaWiki.META }
        return Documento(
            area = area,
            caminho = pasta.caminho,
            nota = nota?.caminho,
            id = meta?.id ?: cabecalho?.id(),
            titulo = meta?.titulo ?: cabecalho?.titulo() ?: tituloDoNome(pasta.caminho.nome),
            tipo = meta?.tipo ?: cabecalho?.texto("tipo"),
            tags = meta?.tags ?: cabecalho?.lista("tags").orEmpty(),
            modificadoEmMs = maxOf(nota?.modificadoEmMs ?: 0, arquivoMeta?.modificadoEmMs ?: 0, pasta.modificadoEmMs),
            links = cabecalho?.let { LeitorLinks.encontrar(it.corpo) }.orEmpty(),
            secoes = cabecalho?.let { secoes(it.corpo) }.orEmpty(),
            anexos = meta?.anexos.orEmpty(),
            texto = cabecalho?.corpo.orEmpty(),
            textoExtraido = conteudo.firstOrNull { it.ehPasta && it.caminho.nome == EstruturaWiki.DERIVADOS }
                ?.let { pasta -> ops.listar(pasta.caminho).firstOrNull { it.caminho.nome == EstruturaWiki.TEXTO_EXTRAIDO } }
                ?.let { ops.lerTexto(it.caminho) }.orEmpty(),
            arquivos = originais.map { it.caminho.nome },
            textoDosArquivos = originais.filter { TipoDeArquivo.de(it.caminho.nome).temTexto }.joinToString("\n") { comecoDe(it.caminho) },
            campos = meta?.let { m -> m.campos.keys.mapNotNull { k -> m.campo(k)?.let { k to it } }.toMap() } ?: cabecalho?.campos().orEmpty(),
        )
    }

    private fun lerArquivo(area: Area, arquivo: EntradaArquivo): Documento {
        val ehTexto = arquivo.caminho.extensao in setOf("md", "markdown", "txt")
        val cabecalho = if (ehTexto) Frontmatter.ler(ops.lerTexto(arquivo.caminho)) else null
        return Documento(
            area = area,
            caminho = arquivo.caminho,
            nota = arquivo.caminho.takeIf { ehTexto },
            id = cabecalho?.id(),
            titulo = cabecalho?.titulo() ?: tituloDoNome(arquivo.caminho.nome.substringBeforeLast('.')),
            tipo = cabecalho?.texto("tipo"),
            tags = cabecalho?.lista("tags").orEmpty(),
            modificadoEmMs = arquivo.modificadoEmMs,
            links = cabecalho?.let { LeitorLinks.encontrar(it.corpo) }.orEmpty(),
            secoes = cabecalho?.let { secoes(it.corpo) }.orEmpty(),
            campos = cabecalho?.campos().orEmpty(),
            texto = cabecalho?.corpo.orEmpty(),
            arquivos = if (ehTexto) emptyList() else listOf(arquivo.caminho.nome),
            textoDosArquivos = if (!ehTexto && TipoDeArquivo.de(arquivo.caminho.nome).temTexto) comecoDe(arquivo.caminho) else "",
        )
    }

    /** Um anexo que não abre não pode esconder a nota da busca. */
    private fun comecoDe(arquivo: CaminhoWiki): String = try {
        ConteudoDeTexto.decodificar(ops.abrirLeitura(arquivo).use { it.readNBytes(ConteudoDeTexto.LIMITE_NA_BUSCA) })
    } catch (_: IOException) {
        ""
    }

    private fun Frontmatter.id() = texto("id")?.let(IdEstavel::lerOuNulo)

    private fun visiveis(pasta: CaminhoWiki) = ops.listar(pasta)
        .filter { !it.caminho.nome.startsWith('.') && !EscritaAtomica.ehTemporario(it.caminho.nome) }

    /** `notas/` pode ter subpastas de organização criadas pelo usuário. */
    private fun arquivosDe(pasta: CaminhoWiki): List<EntradaArquivo> =
        visiveis(pasta).flatMap { if (it.ehPasta) arquivosDe(it.caminho) else listOf(it) }
}

package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeParseException

enum class Origem { TITULO, TAG, NOTA, EXTRAIDO, CONTEUDO, ARQUIVO }

/** [trecho] é o texto em volta do que foi achado, e [destaque] a posição dele no trecho. */
data class Achado(val documento: Documento, val origem: Origem?, val trecho: String = "", val destaque: IntRange = IntRange.EMPTY)

/**
 * Consulta digitada (seção 7.2). Todas as partes precisam valer; `-` na frente nega.
 * Um filtro escrito errado vira texto comum, para a busca nunca falhar enquanto se digita.
 */
class Consulta private constructor(internal val partes: List<Parte>) {
    val vazia: Boolean get() = partes.isEmpty()
    val pedeLixeira: Boolean get() = partes.any { !it.nega && it.condicao == Condicao.Pasta(Area.LIXEIRA) }

    internal class Parte(val nega: Boolean, val condicao: Condicao)

    internal sealed interface Condicao {
        data class Texto(val termo: String, val em: Origem?) : Condicao
        data class Pasta(val area: Area) : Condicao
        data class Tipo(val tipo: String) : Condicao
        data class Tag(val tag: String, val comCerquilha: Boolean = false) : Condicao
        data class Garantia(val sinal: Char, val data: LocalDate) : Condicao
        data class Marca(val marca: String) : Condicao
    }

    /** `#2d9e44` procura a cor no texto, a não ser que exista uma tag com esse nome. */
    internal fun comCores(ehTag: (String) -> Boolean) = Consulta(partes.map { p ->
        val tag = (p.condicao as? Condicao.Tag)?.takeIf { it.comCerquilha && CorEscrita.ehCor("#${it.tag}") && !ehTag(it.tag) }
        if (tag == null) p else Parte(p.nega, Condicao.Texto("#${tag.tag}", null))
    })

    companion object {
        val MARCAS = listOf("sem-anexo", "com-anexo", "com-ocr", "com-video", "orfao", "beco", "link-quebrado", "conflito")
        private val PARTE = Regex("(-?)(?:(nota|ocr|arquivo|tag):)?(?:\"([^\"]*)\"?|(\\S+))")
        private val PASTAS = mapOf("itens" to Area.ITENS, "notas" to Area.NOTAS, "caixa-de-entrada" to Area.CAIXA_DE_ENTRADA, "lixeira" to Area.LIXEIRA)

        fun ler(texto: String): Consulta = Consulta(PARTE.findAll(texto).mapNotNull { m ->
            val em = when (m.groupValues[2]) { "nota" -> Origem.NOTA; "ocr" -> Origem.EXTRAIDO; "arquivo" -> Origem.CONTEUDO; else -> null }
            val palavra = m.groupValues[4]
            val condicao = (if (m.groupValues[2] == "tag") Condicao.Tag(dobrar(m.groupValues[3] + palavra).trim().removePrefix("#")).takeIf { it.tag.isNotEmpty() }
                else if (em == null && palavra.isNotEmpty()) filtro(palavra) else null)
                ?: Condicao.Texto(dobrar((m.groupValues[3] + palavra).trim()), em).takeIf { it.termo.isNotEmpty() }
            condicao?.let { Parte(m.groupValues[1] == "-", it) }
        }.toList())

        private fun filtro(palavra: String): Condicao? {
            val limpa = dobrar(palavra)
            if (limpa in MARCAS && limpa != "conflito") return Condicao.Marca(limpa)
            if (limpa.startsWith("#") && limpa.length > 1) return Condicao.Tag(limpa.drop(1), comCerquilha = true)
            Regex("garantia([<>=:])(.+)").matchEntire(limpa)?.let { m ->
                val data = try { LocalDate.parse(m.groupValues[2]) } catch (_: DateTimeParseException) { return null }
                return Condicao.Garantia(m.groupValues[1][0], data)
            }
            val valor = limpa.substringAfter(':', "").ifEmpty { return null }
            return when (limpa.substringBefore(':')) {
                "pasta" -> PASTAS[valor]?.let(Condicao::Pasta)
                "tipo" -> Condicao.Tipo(valor)
                "conflito" -> Condicao.Marca("conflito").takeIf { valor == "sim" }
                else -> null
            }
        }
    }
}

/** Tira acentos e maiúsculas sem mudar o comprimento, para as posições valerem no texto original. */
fun dobrar(texto: String): String = buildString(texto.length) {
    texto.forEach { c ->
        append(
            if (c.code < 128) c.lowercaseChar()
            else if (c.isSurrogate()) c
            else Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first().lowercaseChar(),
        )
    }
}

/** Busca em memória sobre o catálogo. É refeita a partir dos arquivos a cada leitura da wiki. */
class Buscador(private val catalogo: Catalogo, private val emConflito: Set<CaminhoWiki> = emptySet()) {
    private class Fonte(val origem: Origem, val texto: String) { val dobrado by lazy { dobrar(texto) } }
    private class Entrada(val doc: Documento) {
        val fontes = listOf(
            Fonte(Origem.TITULO, compor(doc.titulo)), Fonte(Origem.TAG, compor(doc.tags.joinToString(" "))),
            Fonte(Origem.NOTA, compor(semMarcas(doc.texto))), Fonte(Origem.EXTRAIDO, compor(doc.textoExtraido)),
            Fonte(Origem.CONTEUDO, compor(doc.textoDosArquivos)),
            Fonte(Origem.ARQUIVO, compor((doc.arquivos + doc.campos.values).joinToString(" "))),
        )
    }

    private val entradas by lazy { catalogo.documentos.map(::Entrada) }
    private val ligacoes by lazy { Ligacoes(catalogo) }

    fun buscar(pedida: Consulta, lixeira: List<Documento> = emptyList()): List<Achado> {
        val candidatos = if (pedida.pedeLixeira) lixeira.map(::Entrada) else entradas
        val consulta = pedida.comCores { tag -> candidatos.any { e -> e.doc.tags.any { dobrar(it) == tag } } }
        return candidatos.filter { e -> consulta.partes.all { atende(e, it.condicao) != it.nega } }
            .map { e -> achado(e, consulta) }
            .sortedWith(compareBy<Achado> { if (it.origem == null) 0 else it.origem.ordinal }.thenByDescending { it.documento.modificadoEmMs })
    }

    private fun atende(e: Entrada, c: Consulta.Condicao): Boolean = when (c) {
        is Consulta.Condicao.Texto -> fontes(e, c).any { c.termo in it.dobrado }
        is Consulta.Condicao.Pasta -> e.doc.area == c.area
        is Consulta.Condicao.Tipo -> dobrar(e.doc.tipo.orEmpty()) == c.tipo
        is Consulta.Condicao.Tag -> e.doc.tags.any { dobrar(it) == c.tag }
        is Consulta.Condicao.Garantia -> {
            val data = try { e.doc.campos["garantia_ate"]?.let(LocalDate::parse) } catch (_: DateTimeParseException) { null }
            data != null && when (c.sinal) { '<' -> data < c.data; '>' -> data > c.data; else -> data == c.data }
        }
        is Consulta.Condicao.Marca -> when (c.marca) {
            "sem-anexo" -> e.doc.arquivos.isEmpty()
            "com-anexo" -> e.doc.arquivos.isNotEmpty()
            "com-ocr" -> e.doc.textoExtraido.isNotBlank()
            "com-video" -> e.doc.arquivos.any { TipoDeArquivo.de(it) == TipoDeArquivo.VIDEO }
            "conflito" -> e.doc.caminho in emConflito
            "orfao" -> ligacoes.ehIlha(e.doc)
            "beco" -> ligacoes.ehBeco(e.doc)
            else -> ligacoes.temQuebrado(e.doc)
        }
    }

    private fun fontes(e: Entrada, c: Consulta.Condicao.Texto) = e.fontes.filter { c.em == null || it.origem == c.em }

    private fun achado(e: Entrada, consulta: Consulta): Achado {
        val termos = consulta.partes.filter { !it.nega }.mapNotNull { it.condicao as? Consulta.Condicao.Texto }
        if (termos.isEmpty()) return Achado(e.doc, null)
        // Mostra a origem mais forte; o trecho vem do primeiro termo achado fora do título, que já está à vista.
        val origem = termos.minOf { t -> fontes(e, t).first { t.termo in it.dobrado }.origem }
        val (fonte, termo) = termos.firstNotNullOfOrNull { t ->
            fontes(e, t).firstOrNull { it.origem != Origem.TITULO && t.termo in it.dobrado }?.let { it to t.termo }
        } ?: return Achado(e.doc, origem)
        val posicao = fonte.dobrado.indexOf(termo)
        val inicio = if (posicao <= ANTES) 0 else fonte.texto.indexOf(' ', posicao - ANTES).let { if (it in 0 until posicao) it + 1 else posicao - ANTES }
        val fim = (posicao + termo.length + DEPOIS).coerceAtMost(fonte.texto.length)
        val prefixo = if (inicio > 0) "…" else ""
        val trecho = prefixo + fonte.texto.substring(inicio, fim).replace(Regex("\\s"), " ") + if (fim < fonte.texto.length) "…" else ""
        val comeco = prefixo.length + posicao - inicio
        return Achado(e.doc, fonte.origem.takeIf { origem != Origem.TITULO } ?: origem, trecho, comeco until comeco + termo.length)
    }

    private companion object {
        const val ANTES = 40
        const val DEPOIS = 90
        private val LINK = Regex("\\[\\[(?:[^\\]|\\r\\n]*\\|)?([^\\]#\\r\\n]*)[^\\]\\r\\n]*]]")
        private val MARCAS = Regex("(?m)^ {0,3}(?:#{1,6} |[-*+] \\[[ xX]] )")

        /** Tira do trecho o que só faz sentido no editor: IDs de links, `#` de títulos e caixas de checklist. */
        fun semMarcas(texto: String): String = QuebraDeCartao.tirar(BotaoDaNota.trocar(texto, BotaoDaNota::porExtenso)).replace(LINK, "$1").replace(MARCAS, "")
        fun compor(texto: String): String = Normalizer.normalize(texto, Normalizer.Form.NFC)
    }
}

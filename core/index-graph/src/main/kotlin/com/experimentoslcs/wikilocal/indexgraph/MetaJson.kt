package com.experimentoslcs.wikilocal.indexgraph

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Identidade de um arquivo da pasta do item. [arquivo] é relativo a ela. */
data class Anexo(
    val id: IdEstavel,
    val arquivo: String,
    val sha256: String? = null,
    val tamanho: Long? = null,
    /** Largura e altura em pixels, só nas imagens. */
    val medidas: Pair<Int, Int>? = null,
    internal val original: JsonObject = JsonObject(emptyMap()),
)

/**
 * Conteúdo de `meta.json` (seção 3.1).
 *
 * [original] guarda o objeto lido: chaves que esta versão do app não conhece voltam para o disco intactas.
 */
data class MetaItem(
    val id: IdEstavel,
    val titulo: String,
    val tipo: String? = null,
    val ultimoNomeConhecido: String? = null,
    val criadoEm: OffsetDateTime? = null,
    val atualizadoEm: OffsetDateTime? = null,
    val tags: List<String> = emptyList(),
    val campos: Map<String, JsonElement> = emptyMap(),
    val anexos: List<Anexo> = emptyList(),
    internal val original: JsonObject = JsonObject(emptyMap()),
) {
    /** Texto do campo, seja ele string ou número no JSON. */
    fun campo(nome: String): String? = (campos[nome] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
}

/**
 * Junta o `meta.json` com o que alguém escreveu no cabeçalho da `nota.md` fora do app (seção 3.1). Vale o arquivo
 * mexido por último. O segundo valor lista os campos em que os dois discordam.
 */
fun MetaItem.comCabecalho(nota: Frontmatter, notaMaisNova: Boolean): Pair<MetaItem, List<String>> {
    val divergencias = mutableListOf<String>()
    fun <T> escolher(chave: String, atual: T, doCabecalho: T?): T {
        if (doCabecalho == null || doCabecalho == atual) return atual
        divergencias += chave
        return if (notaMaisNova) doCabecalho else atual
    }
    val doCabecalho = nota.campos()
    val novos = campos.toMutableMap()
    doCabecalho.forEach { (chave, valor) ->
        if (escolher(chave, campo(chave), valor) != campo(chave)) novos[chave] = JsonPrimitive(valor)
    }
    val junto = copy(
        titulo = escolher("titulo", titulo, nota.texto("titulo")),
        tipo = escolher("tipo", tipo, nota.texto("tipo")),
        tags = escolher("tags", tags, nota.lista("tags").takeIf { "tags" in nota.valores }),
        campos = novos,
    )
    return junto to divergencias
}

private val CONHECIDAS = setOf(
    "id", "tipo", "titulo", "ultimo_nome_conhecido", "criado_em", "atualizado_em", "tags", "privado", "campos", "anexos", "esquema",
)

/**
 * O cabeçalho que [nota] precisa ter para viver sem o `meta.json`. Só muda o que falta ou está diferente.
 * Nulo quando algo do `meta.json` não caberia no cabeçalho sem perda.
 */
fun MetaItem.paraNotaSolta(nota: Frontmatter, notaMaisNova: Boolean): Frontmatter? {
    if (anexos.isNotEmpty() || original.keys.any { it !in CONHECIDAS } || campos.values.any { it !is JsonPrimitive }) return null
    val junto = comCabecalho(nota, notaMaisNova).first
    val textos = junto.campos.keys.mapNotNull { chave -> junto.campo(chave)?.takeIf { it.isNotBlank() }?.let { chave to it } }.toMap()
    if (textos.keys.any { !Frontmatter.chaveValida(it) }) return null
    var nova = nota
    fun mudar(mudanca: Frontmatter) { nova = mudanca }
    if (nota.texto("id") != id.texto) mudar(nova.com("id", id.texto))
    if (nota.titulo() != junto.titulo) mudar(nova.com("titulo", junto.titulo))
    if (nota.texto("tipo") != junto.tipo) mudar(junto.tipo?.let { nova.com("tipo", it) } ?: nova.sem("tipo"))
    if (nota.lista("tags") != junto.tags) mudar(if (junto.tags.isEmpty()) nova.sem("tags") else nova.comLista("tags", junto.tags))
    val antes = nota.campos()
    (antes.keys - textos.keys).forEach { mudar(nova.sem(it)) }
    textos.forEach { (chave, valor) -> if (antes[chave] != valor) mudar(nova.com(chave, valor)) }
    if ((original["privado"] as? JsonPrimitive)?.content == "true" && "privado" !in nota.valores) mudar(nova.com("privado", "true"))
    if (nova !== nota && criadoEm != null && "criado_em" !in nota.valores) mudar(nova.com("criado_em", criadoEm.toString()))
    val relida = Frontmatter.ler(nova.toString())
    return nova.takeIf {
        relida.texto("id") == id.texto && relida.titulo() == junto.titulo && relida.texto("tipo") == junto.tipo &&
            relida.lista("tags") == junto.tags && relida.campos() == textos
    }
}

sealed interface LeituraMeta {
    /** [avisos] lista valores ignorados; o arquivo continua utilizável, mas não deve ser regravado sem revisão. */
    data class Valida(val meta: MetaItem, val avisos: List<String>) : LeituraMeta
    data class Invalida(val motivo: String) : LeituraMeta
}

object MetaJson {
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val json = Json { prettyPrint = true; prettyPrintIndent = "  " }

    fun ler(texto: String): LeituraMeta {
        val raiz = try {
            json.parseToJsonElement(texto.removePrefix("\uFEFF")) as? JsonObject
                ?: return LeituraMeta.Invalida("meta.json não contém um objeto JSON")
        } catch (erro: SerializationException) {
            return LeituraMeta.Invalida("JSON inválido: ${erro.message?.lineSequence()?.first()}")
        }
        val id = raiz.texto("id")?.let(IdEstavel::lerOuNulo)?.takeIf { it.ehItem }
            ?: return LeituraMeta.Invalida("Campo \"id\" ausente ou fora do formato itm_...")

        val avisos = mutableListOf<String>()
        fun data(chave: String): OffsetDateTime? = raiz.texto(chave)?.let {
            try { OffsetDateTime.parse(it) } catch (_: DateTimeParseException) {
                avisos += "Data inválida em \"$chave\": $it"
                null
            }
        }
        fun <T> tipado(chave: String, padrao: T, converter: (JsonElement) -> T?): T {
            val valor = raiz[chave]?.takeIf { it !is JsonNull } ?: return padrao
            return converter(valor) ?: padrao.also { avisos += "Valor inesperado em \"$chave\"" }
        }

        val meta = MetaItem(
            id = id,
            titulo = raiz.texto("titulo") ?: raiz.texto("ultimo_nome_conhecido") ?: id.texto,
            tipo = raiz.texto("tipo"),
            ultimoNomeConhecido = raiz.texto("ultimo_nome_conhecido"),
            criadoEm = data("criado_em"),
            atualizadoEm = data("atualizado_em"),
            tags = tipado("tags", emptyList()) { v -> (v as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } },
            campos = tipado("campos", emptyMap()) { it as? JsonObject },
            anexos = tipado("anexos", emptyList()) { v ->
                (v as? JsonArray)?.mapNotNull { anexo(it) ?: null.also { avisos += "Anexo ignorado: sem id ou arquivo" } }
            },
            original = raiz,
        )
        return LeituraMeta.Valida(meta, avisos)
    }

    /** Troca só as chaves dadas; todo o resto fica como estava, inclusive valores que o app não entende. */
    fun alterar(texto: String, mudancas: Map<String, JsonElement>): String {
        val raiz = json.parseToJsonElement(texto.removePrefix("\uFEFF")) as JsonObject
        return json.encodeToString(JsonElement.serializer(), JsonObject(raiz + mudancas)) + "\n"
    }

    fun escrever(meta: MetaItem): String {
        val saida = LinkedHashMap<String, JsonElement>(meta.original)
        fun por(chave: String, valor: JsonElement?) { if (valor == null) saida.remove(chave) else saida[chave] = valor }
        por("id", JsonPrimitive(meta.id.texto))
        por("tipo", meta.tipo?.let(::JsonPrimitive))
        por("titulo", JsonPrimitive(meta.titulo))
        por("ultimo_nome_conhecido", meta.ultimoNomeConhecido?.let(::JsonPrimitive))
        por("criado_em", meta.criadoEm?.let { JsonPrimitive(DATA.format(it)) })
        por("atualizado_em", meta.atualizadoEm?.let { JsonPrimitive(DATA.format(it)) })
        por("tags", JsonArray(meta.tags.map(::JsonPrimitive)))
        por("campos", JsonObject(meta.campos))
        if (meta.anexos.isNotEmpty() || "anexos" in saida) {
            por("anexos", JsonArray(meta.anexos.map { a ->
                JsonObject(LinkedHashMap<String, JsonElement>(a.original).apply {
                    put("id", JsonPrimitive(a.id.texto))
                    put("arquivo", JsonPrimitive(a.arquivo))
                    a.sha256?.let { put("sha256", JsonPrimitive(it)) }
                    a.tamanho?.let { put("tamanho", JsonPrimitive(it)) }
                    a.medidas?.let { (largura, altura) -> put("largura", JsonPrimitive(largura)); put("altura", JsonPrimitive(altura)) }
                })
            }))
        }
        return json.encodeToString(JsonElement.serializer(), JsonObject(saida)) + "\n"
    }

    private val DATA: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")

    private fun anexo(valor: JsonElement): Anexo? {
        val objeto = valor as? JsonObject ?: return null
        val id = objeto.texto("id")?.let(IdEstavel::lerOuNulo)?.takeIf { it.ehAnexo } ?: return null
        return Anexo(
            id = id,
            arquivo = objeto.texto("arquivo") ?: return null,
            sha256 = objeto.texto("sha256"),
            tamanho = objeto.texto("tamanho")?.toLongOrNull(),
            medidas = objeto.texto("largura")?.toIntOrNull()?.let { l -> objeto.texto("altura")?.toIntOrNull()?.let { l to it } },
            original = objeto,
        )
    }

    private fun JsonObject.texto(chave: String): String? =
        (this[chave] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }
}

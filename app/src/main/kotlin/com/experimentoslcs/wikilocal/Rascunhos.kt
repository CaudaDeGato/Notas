package com.experimentoslcs.wikilocal

import com.experimentoslcs.wikilocal.arquivos.ArquivosEmDisco
import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EscritaAtomica
import com.experimentoslcs.wikilocal.arquivos.Precondicao
import com.experimentoslcs.wikilocal.arquivos.lerTexto
import com.experimentoslcs.wikilocal.arquivos.sha256
import com.experimentoslcs.wikilocal.editorreader.Detalhes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

data class Rascunho(
    val pasta: String,
    val caminho: CaminhoWiki?,
    val sha256: String?,
    val titulo: String,
    val texto: String,
    val detalhes: Detalhes = Detalhes(),
    /** Só de uma nota nova; a de uma nota salva já está guardada. */
    val cor: CorDaNota? = null,
)

/** Guarda, na área privada do app, o texto ainda não salvo. Sobrevive se o Android encerrar o app. */
class Rascunhos(pasta: File) {
    private val ops = ArquivosEmDisco(pasta)
    private val escrita = EscritaAtomica(ops)
    private val arquivo = CaminhoWiki.de("rascunho.json")

    @Synchronized
    fun guardar(rascunho: Rascunho) {
        val json = buildJsonObject {
            put("pasta", JsonPrimitive(rascunho.pasta))
            put("caminho", JsonPrimitive(rascunho.caminho?.texto))
            put("sha256", JsonPrimitive(rascunho.sha256))
            put("titulo", JsonPrimitive(rascunho.titulo))
            put("texto", JsonPrimitive(rascunho.texto))
            put("tipo", JsonPrimitive(rascunho.detalhes.tipo))
            put("cor", JsonPrimitive(rascunho.cor?.escrita("nova")))
            put("tags", JsonArray(rascunho.detalhes.tags.map(::JsonPrimitive)))
            put("campos", JsonObject(rascunho.detalhes.campos.mapValues { JsonPrimitive(it.value) }))
        }.toString()
        val condicao = if (ops.info(arquivo) == null) Precondicao.NaoExiste else Precondicao.SemMudancaDesde(ops.sha256(arquivo))
        escrita.gravarTexto(arquivo, json, condicao)
    }

    @Synchronized
    fun ler(): Rascunho? {
        escrita.recuperar(arquivo)
        if (ops.info(arquivo) == null) return null
        return try {
            val o = Json.parseToJsonElement(ops.lerTexto(arquivo)).jsonObject
            fun campo(nome: String) = o.getValue(nome).jsonPrimitive.contentOrNull
            Rascunho(campo("pasta")!!, campo("caminho")?.let(CaminhoWiki::de), campo("sha256"), campo("titulo")!!, campo("texto")!!, Detalhes(
                tipo = o["tipo"]?.jsonPrimitive?.contentOrNull,
                campos = o["campos"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty(),
                tags = o["tags"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
            ), CorDaNota.ler(listOfNotNull(o["cor"]?.jsonPrimitive?.contentOrNull)).values.firstOrNull())
        } catch (_: RuntimeException) {
            null
        }
    }

    @Synchronized
    fun apagar() {
        if (ops.info(arquivo) != null) ops.excluirArquivo(arquivo)
    }
}

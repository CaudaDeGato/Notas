package com.experimentoslcs.wikilocal.syncreconcile

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.indexgraph.IdEstavel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/** [sha256] é nulo em arquivos grandes demais para reler a cada mudança. */
internal data class ArquivoVisto(val tamanho: Long, val modificadoEmMs: Long, val sha256: String?)

internal data class DocumentoVisto(val id: IdEstavel, val caminho: CaminhoWiki, val titulo: String)

/**
 * O que a última varredura viu. Só existe para comparar com a próxima: se for apagado ou corrompido, a
 * varredura seguinte recomeça do zero e nenhum dado do usuário se perde.
 */
internal data class Indice(
    val arquivos: Map<CaminhoWiki, ArquivoVisto> = emptyMap(),
    /** Inclui documentos que sumiram do disco, para poder reconhecê-los se voltarem. */
    val documentos: Map<IdEstavel, DocumentoVisto> = emptyMap(),
    val registrados: Set<String> = emptySet(),
    val ignoradas: Set<String> = emptySet(),
) {
    fun paraJson(): String = buildJsonObject {
        put("versao", VERSAO)
        put("arquivos", JsonObject(arquivos.entries.associate { (caminho, a) ->
            caminho.texto to buildJsonObject {
                put("tamanho", a.tamanho)
                put("modificado", a.modificadoEmMs)
                a.sha256?.let { put("sha256", it) }
            }
        }))
        put("documentos", JsonObject(documentos.entries.associate { (id, d) ->
            id.texto to buildJsonObject { put("caminho", d.caminho.texto); put("titulo", d.titulo) }
        }))
        put("registrados", JsonArray(registrados.sorted().map(::JsonPrimitive)))
        put("ignoradas", JsonArray(ignoradas.sorted().map(::JsonPrimitive)))
    }.toString()

    companion object {
        private const val VERSAO = 1

        fun ler(texto: String): Indice = try {
            val raiz = Json.parseToJsonElement(texto).jsonObject
            fun textos(chave: String) = raiz.getValue(chave).jsonArray.map { it.jsonPrimitive.content }.toSet()
            if (raiz.getValue("versao").jsonPrimitive.long != VERSAO.toLong()) Indice()
            else Indice(
                arquivos = raiz.getValue("arquivos").jsonObject.entries.associate { (caminho, v) ->
                    val o = v.jsonObject
                    CaminhoWiki.de(caminho) to ArquivoVisto(
                        o.getValue("tamanho").jsonPrimitive.long,
                        o.getValue("modificado").jsonPrimitive.long,
                        o["sha256"]?.jsonPrimitive?.contentOrNull,
                    )
                },
                documentos = raiz.getValue("documentos").jsonObject.entries.mapNotNull { (texto, v) ->
                    IdEstavel.lerOuNulo(texto)?.let { id ->
                        id to DocumentoVisto(
                            id,
                            CaminhoWiki.de(v.jsonObject.getValue("caminho").jsonPrimitive.content),
                            v.jsonObject.getValue("titulo").jsonPrimitive.content,
                        )
                    }
                }.toMap(),
                registrados = textos("registrados"),
                ignoradas = textos("ignoradas"),
            )
        } catch (_: IllegalArgumentException) { // inclui SerializationException
            Indice()
        } catch (_: NoSuchElementException) {
            Indice()
        }
    }
}

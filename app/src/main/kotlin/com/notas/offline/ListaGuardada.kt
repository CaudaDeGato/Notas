package com.notas.offline

import com.notas.offline.arquivos.CaminhoWiki
import com.notas.offline.arquivos.EscritaAtomica
import com.notas.offline.arquivos.OperacoesArquivo
import com.notas.offline.arquivos.Precondicao
import com.notas.offline.arquivos.lerTexto
import com.notas.offline.arquivos.sha256
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Lista simples de textos em `_sistema/`: as buscas guardadas, os IDs das notas fixadas e as cores das notas. */
class ListaGuardada(private val ops: OperacoesArquivo, private val escrita: EscritaAtomica, private val caminho: CaminhoWiki) {
    fun ler(): List<String> = if (ops.info(caminho) == null) emptyList() else try {
        Json.parseToJsonElement(ops.lerTexto(caminho)).jsonArray.map { it.jsonPrimitive.content }
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    fun gravar(textos: List<String>) {
        val condicao = if (ops.info(caminho) == null) Precondicao.NaoExiste else Precondicao.SemMudancaDesde(ops.sha256(caminho))
        escrita.gravarTexto(caminho, JsonArray(textos.map(::JsonPrimitive)).toString() + "\n", condicao)
    }
}

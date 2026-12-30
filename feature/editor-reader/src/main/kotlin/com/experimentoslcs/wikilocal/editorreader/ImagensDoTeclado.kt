package com.experimentoslcs.wikilocal.editorreader

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputContentInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Faz os campos de [conteudo] aceitarem imagens enviadas pelo teclado (área de transferência, GIFs e figurinhas do
 * Gboard). O campo de texto usado no editor só entende texto, então a conexão com o teclado é completada aqui.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ComImagensDoTeclado(aoReceber: (InputContentInfo) -> Unit, conteudo: @Composable () -> Unit) {
    val receber by rememberUpdatedState(aoReceber)
    val interceptador = remember {
        PlatformTextInputInterceptor { pedido, sessao ->
            sessao.startInputMethod(object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                    val conexao = pedido.createInputConnection(outAttributes)
                    outAttributes.contentMimeTypes = arrayOf("image/*")
                    return ConexaoComImagens(conexao) { receber(it) }
                }
            })
        }
    }
    InterceptPlatformTextInput(interceptador, conteudo)
}

private class ConexaoComImagens(conexao: InputConnection, private val receber: (InputContentInfo) -> Unit) : InputConnectionWrapper(conexao, false) {
    override fun commitContent(conteudo: InputContentInfo, marcas: Int, opcoes: Bundle?): Boolean {
        if (!conteudo.description.hasMimeType("image/*")) return false
        if (marcas and InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0) try {
            conteudo.requestPermission()
        } catch (_: RuntimeException) { // o teclado desistiu ou foi encerrado
            return false
        }
        receber(conteudo)
        return true
    }
}

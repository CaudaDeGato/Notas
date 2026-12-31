package com.notas.offline.editorreader

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * A cor de destaque para letras. Os botões usam `primary` exata, mas algumas cores, como o amarelo no tema claro, não dão
 * para ler como texto. Aqui a cor se aproxima da cor do texto comum só até ter contraste de 4,5 com o fundo dos cartões.
 */
val ColorScheme.destaqueEmTexto: Color
    get() = (0..19).map { lerp(primary, onSurface, it / 20f) }.firstOrNull { cor ->
        // Em uma nota no Claro, a letra do cartão não serve para o fundo da tela, e nada nessa cor fica sobre ele.
        val fundos = listOf(surfaceContainerHigh, surfaceContainer) + listOf(surface).filter { contraste(onSurface, it) >= 4.5f }
        fundos.all { contraste(cor, it) >= 4.5f }
    } ?: onSurface

/** O fundo das caixas de texto e das opções dentro de uma janela. Nunca é o mesmo da janela, da tela nem do cartão, em nenhum esquema. */
val ColorScheme.caixaDeTexto: Color get() = surfaceDim

/** O cursor do título, que fica fora do cartão. Em uma nota com cor própria, o destaque pode ser quase igual ao fundo. */
internal val ColorScheme.cursorNoFundo: Color get() = if (contraste(primary, background) >= 1.5f) primary else onBackground

/** O cursor de um campo com este [fundo], na cor da letra quando o destaque some nele. */
fun ColorScheme.cursorSobre(fundo: Color): Color = if (contraste(primary, fundo) >= 1.5f) primary else onSurface

private fun contraste(a: Color, b: Color): Float {
    val (claro, escuro) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (claro + 0.05f) / (escuro + 0.05f)
}

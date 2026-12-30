package com.experimentoslcs.wikilocal.indexgraph

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Código de cor escrito no texto. Em hexadecimal, `#2D9E44` ou `#FFF`; com três dígitos, precisa de uma letra, porque `#123`
 * costuma ser um número de pedido ou de página. Os outros jeitos só valem com parênteses, como `rgb(45, 158, 68)`, para não
 * confundir com números comuns.
 */
object CorEscrita {
    private val HEX = Regex("(?<![\\p{L}\\p{N}_#&/-])#(?:[0-9a-fA-F]{6}|(?=[0-9]{0,2}[a-fA-F])[0-9a-fA-F]{3})(?![\\p{L}\\p{N}_-])")
    private val FUNCAO = Regex("(?<![\\p{L}\\p{N}_#&/-])(rgba?|hsla?|hsv|hsb|hwb|cmyk|oklab|oklch|lab|lch)\\(([^()\\n]{1,60})\\)", RegexOption.IGNORE_CASE)
    private val NUMERO = Regex("([+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+))(%|deg|°)?", RegexOption.IGNORE_CASE)
    private val SEPARADOR = Regex("\\s*[,/]\\s*|\\s+")

    fun encontrar(texto: String): Sequence<MatchResult> =
        if ('(' !in texto) HEX.findAll(texto)
        else (HEX.findAll(texto) + FUNCAO.findAll(texto).filter { ler(it.value) != null }).sortedBy { it.range.first }

    /** Só em hexadecimal, a única forma que também pode ser uma tag. */
    fun ehCor(codigo: String): Boolean = HEX.matches(codigo)

    /** Como o tipo do código aparece no aviso de cópia. */
    fun tipo(codigo: String): String = if (codigo.startsWith("#")) "hexadecimal" else when (val nome = codigo.substringBefore('(').lowercase()) {
        "rgba", "hsla" -> nome.dropLast(1).uppercase()
        "oklab", "oklch" -> "OK" + nome.drop(2).uppercase()
        else -> nome.uppercase()
    }

    /** A cor em ARGB. A de CMYK é aproximada, porque a de verdade depende da impressão. */
    fun argb(codigo: String): Int {
        if (!codigo.startsWith("#")) return ler(codigo) ?: 0
        val digitos = codigo.removePrefix("#").let { d -> if (d.length == 3) d.map { "$it$it" }.joinToString("") else d }
        return digitos.toInt(16) or (0xFF shl 24)
    }

    private class Valor(val numero: Double, val porcento: Boolean, val grau: Boolean) {
        /** De 0 a 1, para um número que por extenso iria até [cheio]. */
        fun parte(cheio: Double) = if (porcento) numero / 100 else numero / cheio
    }

    /** Nulo quando os números não formam uma cor daquele tipo. */
    private fun ler(codigo: String): Int? {
        val (nome, miolo) = FUNCAO.matchEntire(codigo)?.destructured ?: return null
        val valores = miolo.trim().split(SEPARADOR).map { parte ->
            val (numero, unidade) = NUMERO.matchEntire(parte)?.destructured ?: return null
            Valor(numero.toDouble(), unidade == "%", unidade.isNotEmpty() && unidade != "%")
        }
        val tipo = nome.lowercase()
        val quantos = if (tipo == "cmyk") 4 else 3
        if (valores.size !in quantos..quantos + 1) return null
        // Só o matiz pode vir em graus.
        val matiz = when (tipo) { "hsl", "hsla", "hsv", "hsb", "hwb" -> 0; "lch", "oklch" -> 2; else -> -1 }
        if (valores.withIndex().any { (i, v) -> v.grau && i != matiz || v.porcento && i == matiz }) return null
        val opaco = valores.getOrNull(quantos)?.parte(1.0) ?: 1.0
        val (a, b, c) = valores
        fun cem(v: Valor) = v.parte(100.0)
        fun dentro(vararg partes: Double) = partes.all { it in 0.0..1.0 }
        val cor = when (tipo) {
            "rgb", "rgba" -> Triple(a.parte(255.0), b.parte(255.0), c.parte(255.0)).takeIf { dentro(it.first, it.second, it.third) }
            "hsl", "hsla" -> if (!dentro(cem(b), cem(c))) null else {
                val v = cem(c) + cem(b) * minOf(cem(c), 1 - cem(c))
                hsv(a.numero, if (v == 0.0) 0.0 else 2 * (1 - cem(c) / v), v)
            }
            "hsv", "hsb" -> if (dentro(cem(b), cem(c))) hsv(a.numero, cem(b), cem(c)) else null
            "hwb" -> if (!dentro(cem(b), cem(c))) null else {
                val soma = maxOf(1.0, cem(b) + cem(c))
                val branco = cem(b) / soma
                val v = 1 - cem(c) / soma
                hsv(a.numero, if (v == 0.0) 0.0 else 1 - branco / v, v)
            }
            "cmyk" -> {
                val k = cem(valores[3])
                if (dentro(cem(a), cem(b), cem(c), k)) Triple((1 - cem(a)) * (1 - k), (1 - cem(b)) * (1 - k), (1 - cem(c)) * (1 - k)) else null
            }
            "lab" -> if (dentro(cem(a))) lab(cem(a) * 100, b.eixo(125.0), c.eixo(125.0)) else null
            "lch" -> if (dentro(cem(a)) && b.numero >= 0) polar(b.eixo(150.0), c.numero) { x, y -> lab(cem(a) * 100, x, y) } else null
            "oklab" -> if (dentro(a.parte(1.0))) oklab(a.parte(1.0), b.eixo(0.4), c.eixo(0.4)) else null
            else -> if (dentro(a.parte(1.0)) && b.numero >= 0) polar(b.eixo(0.4), c.numero) { x, y -> oklab(a.parte(1.0), x, y) } else null
        }
        if (cor == null || !dentro(opaco)) return null
        fun byte(v: Double) = (v.coerceIn(0.0, 1.0) * 255).roundToInt()
        return (byte(opaco) shl 24) or (byte(cor.first) shl 16) or (byte(cor.second) shl 8) or byte(cor.third)
    }

    private fun Valor.eixo(cheio: Double) = if (porcento) numero / 100 * cheio else numero

    private fun <T> polar(croma: Double, matiz: Double, montar: (Double, Double) -> T): T =
        Math.toRadians(matiz).let { montar(croma * cos(it), croma * sin(it)) }

    private fun hsv(matiz: Double, saturacao: Double, valor: Double): Triple<Double, Double, Double> {
        val sexto = matiz.mod(360.0) / 60
        val forte = valor * saturacao
        val meio = forte * (1 - abs(sexto % 2 - 1))
        val base = valor - forte
        val (r, g, b) = when (sexto.toInt()) {
            0 -> Triple(forte, meio, 0.0)
            1 -> Triple(meio, forte, 0.0)
            2 -> Triple(0.0, forte, meio)
            3 -> Triple(0.0, meio, forte)
            4 -> Triple(meio, 0.0, forte)
            else -> Triple(forte, 0.0, meio)
        }
        return Triple(r + base, g + base, b + base)
    }

    /** CIELAB com branco D50, como no CSS. */
    private fun lab(l: Double, a: Double, b: Double): Triple<Double, Double, Double> {
        val fy = (l + 16) / 116
        fun volta(f: Double) = if (f > 6.0 / 29) f * f * f else 3 * (6.0 / 29).pow(2) * (f - 4.0 / 29)
        val x = volta(fy + a / 500) * 0.9642956
        val y = volta(fy)
        val z = volta(fy - b / 200) * 0.8251046
        return Triple(
            gama(3.1341359 * x - 1.6173863 * y - 0.4906619 * z),
            gama(-0.9787955 * x + 1.9162544 * y + 0.0334427 * z),
            gama(0.0719554 * x - 0.2289768 * y + 1.4053861 * z),
        )
    }

    private fun oklab(claro: Double, a: Double, b: Double): Triple<Double, Double, Double> {
        val l = (claro + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m = (claro - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s = (claro - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        return Triple(
            gama(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
            gama(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
            gama(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s),
        )
    }

    private fun gama(luz: Double) = if (luz <= 0.0031308) 12.92 * luz else 1.055 * luz.pow(1 / 2.4) - 0.055
}

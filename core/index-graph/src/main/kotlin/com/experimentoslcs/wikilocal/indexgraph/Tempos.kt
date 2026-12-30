package com.experimentoslcs.wikilocal.indexgraph

import kotlin.math.roundToInt

/** Acha durações no texto de uma receita, como "30 minutos" ou "1 h 20 min", para ligar um temporizador. */
object Tempos {
    /** Início do endereço dos links criados por [marcar]; o resto são os segundos. */
    const val ESQUEMA = "temporizador:"

    private const val N = "(\\d+(?:[.,]\\d+)?)"
    private const val ATE = "(?:\\s*(?:-|–|a|à|ou|até)\\s*\\d+(?:[.,]\\d+)?)?"
    private const val ANTES = "(?<![\\p{L}\\d.,/:])(?<!às )"
    private const val DEPOIS = "(?![\\p{L}\\d])"
    // Endereços, códigos e links ficam como estão.
    private const val PROTEGIDO = "`[^`]*`|\\[\\[[^\\]]*]]|!?\\[[^\\]]*]\\([^)]*\\)|<?https?://\\S+"
    private val DURACAO = Regex(
        "$PROTEGIDO|$ANTES(?:" +
            "$N$ATE\\s*(?:horas?|hrs?|h)(?:(\\d{1,2})(?:\\s*min(?:utos?)?)?|(?:\\s+e)?\\s+(\\d{1,2})\\s*min(?:utos?)?|\\s+e\\s+(meia))?" +
            "|(meia\\s+hora)|(uma\\s+hora(?:\\s+e\\s+(meia))?)" +
            "|$N$ATE\\s*min(?:utos?)?" +
            "|$N$ATE\\s*seg(?:undos?)?" +
            ")$DEPOIS",
        RegexOption.IGNORE_CASE,
    )

    /** Transforma cada duração em um link `temporizador:`. O número de linhas não muda. */
    fun marcar(corpo: String): String {
        var cerca: String? = null
        return corpo.split('\n').joinToString("\n") { linha ->
            val limpa = linha.trimStart()
            val aberta = cerca
            when {
                aberta != null -> { if (limpa.startsWith(aberta)) cerca = null; linha }
                limpa.startsWith("```") || limpa.startsWith("~~~") -> { cerca = limpa.take(3); linha }
                // Um botão copia o texto como foi escrito.
                BotaoDaNota.ler(linha) != null -> linha
                else -> DURACAO.replace(linha) { m ->
                    val segundos = segundos(m)
                    if (segundos == null) m.value else "[${m.value}]($ESQUEMA$segundos)"
                }
            }
        }
    }

    /** Em "10 a 15 minutos" vale o menor: é quando começar a olhar. Nulo se não for duração, ou se passar de um dia. */
    private fun segundos(m: MatchResult): Int? {
        fun numero(i: Int) = m.groupValues[i].ifEmpty { null }?.replace(',', '.')?.toDouble()
        val total = numero(1)?.let { it * 3600 + ((numero(2) ?: numero(3) ?: 0.0) * 60) + if (m.groupValues[4].isEmpty()) 0 else 1800 }
            ?: (if (m.groupValues[5].isNotEmpty()) 1800.0 else null)
            ?: (if (m.groupValues[6].isNotEmpty()) 3600.0 + (if (m.groupValues[7].isEmpty()) 0 else 1800) else null)
            ?: numero(8)?.times(60)
            ?: numero(9)
        return total?.roundToInt()?.takeIf { it in 1..86_400 }
    }

    /** `1 h 20 min`, `45 s`. */
    fun porExtenso(segundos: Int): String = listOf(segundos / 3600 to "h", segundos / 60 % 60 to "min", segundos % 60 to "s")
        .filter { it.first > 0 }.joinToString(" ") { "${it.first} ${it.second}" }
}

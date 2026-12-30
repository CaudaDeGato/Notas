package com.experimentoslcs.wikilocal.indexgraph

import com.experimentoslcs.wikilocal.arquivos.CaminhoWiki
import com.experimentoslcs.wikilocal.arquivos.EstruturaWiki
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Quem liga a quem, pelos IDs. Um link para um anexo conta como link para o documento dele. */
class Ligacoes(private val catalogo: Catalogo) {
    /** Pares de caminhos, sem repetição e sem ligações de um documento com ele mesmo. */
    val arestas: Set<Pair<CaminhoWiki, CaminhoWiki>> = buildSet {
        catalogo.documentos.forEach { de ->
            de.links.forEach { link ->
                val para = link.id?.let(catalogo::abrir)
                if (para != null && para.caminho != de.caminho) add(de.caminho to para.caminho)
            }
        }
    }
    private val saem = arestas.map { it.first }.toSet()
    private val chegam = arestas.map { it.second }.toSet()

    /** Sem nenhuma ligação com o resto da wiki. */
    fun ehIlha(doc: Documento) = doc.caminho !in saem && doc.caminho !in chegam

    /** Outros apontam para ele, mas ele não leva a lugar nenhum. */
    fun ehBeco(doc: Documento) = doc.caminho in chegam && doc.caminho !in saem
    fun temQuebrado(doc: Documento) = doc.links.any { link -> link.id?.let(catalogo::abrir) == null }
}

data class No(
    val chave: String,
    val titulo: String,
    /** Nulo nos destinos que não são documentos: links quebrados e arquivos. */
    val documento: Documento? = null,
    val quebrado: Boolean = false,
    /** Original de um item, ou o `ocr.txt` com o texto extraído dele. */
    val arquivo: CaminhoWiki? = null,
)

/** Nós e ligações por índice, prontos para desenhar. */
data class Grafo(val nos: List<No>, val arestas: List<Pair<Int, Int>>) {
    companion object {
        /** Só os documentos de [incluir] entram, com as ligações entre eles. */
        fun de(catalogo: Catalogo, comQuebrados: Boolean = false, comArquivos: Boolean = false, incluir: (Documento) -> Boolean = { true }): Grafo {
            val nos = LinkedHashMap<String, No>()
            val arestas = LinkedHashSet<Pair<String, String>>()
            val documentos = catalogo.documentos.filter(incluir)
            documentos.forEach { nos[it.caminho.texto] = No(it.caminho.texto, it.titulo, it) }
            Ligacoes(catalogo).arestas.forEach { (de, para) ->
                // A ida e a volta viram uma linha só.
                val par = if (de.texto < para.texto) de.texto to para.texto else para.texto to de.texto
                if (de.texto in nos && para.texto in nos) arestas += par
            }
            documentos.forEach { doc ->
                if (comQuebrados) doc.links.filter { it.id?.let(catalogo::abrir) == null }.forEach { link ->
                    val chave = "quebrado:${link.id ?: link.rotulo}"
                    nos.getOrPut(chave) { No(chave, link.rotulo, quebrado = true) }
                    arestas += doc.caminho.texto to chave
                }
            }
            if (comArquivos) documentos.filter { it.temPasta }.forEach { doc ->
                val extraidos = TextoPorArquivo.separar(doc.textoExtraido).keys
                val texto = doc.caminho / EstruturaWiki.DERIVADOS / EstruturaWiki.TEXTO_EXTRAIDO
                doc.arquivos.forEach { nome ->
                    val arquivo = doc.caminho / nome
                    nos[arquivo.texto] = No(arquivo.texto, nome, arquivo = arquivo)
                    arestas += doc.caminho.texto to arquivo.texto
                    if (nome in extraidos) {
                        nos.getOrPut(texto.texto) { No(texto.texto, "Texto extraído", arquivo = texto) }
                        arestas += arquivo.texto to texto.texto
                    }
                }
            }
            // Um link para um anexo chega também ao próprio arquivo.
            if (comArquivos) documentos.forEach { doc ->
                doc.links.mapNotNull { it.id }.forEach { id ->
                    val dono = catalogo.abrir(id)
                    val alvo = dono?.anexos?.firstOrNull { it.id == id }?.let { dono.caminho / it.arquivo } ?: return@forEach
                    if (dono.caminho != doc.caminho && alvo.texto in nos) arestas += doc.caminho.texto to alvo.texto
                }
            }
            val indice = nos.keys.withIndex().associate { it.value to it.index }
            return Grafo(nos.values.toList(), arestas.map { indice.getValue(it.first) to indice.getValue(it.second) })
        }

        /** Documentos a até [graus] ligações de [centro]. */
        fun vizinhos(catalogo: Catalogo, centro: CaminhoWiki, graus: Int): Set<CaminhoWiki> {
            val arestas = Ligacoes(catalogo).arestas
            var vistos = setOf(centro)
            repeat(graus) {
                vistos = vistos + arestas.mapNotNull { (a, b) -> if (a in vistos) b else if (b in vistos) a else null }
            }
            return vistos
        }
    }
}

/** Posições calculadas por forças: ligados se atraem, todos se repelem. O mesmo grafo dá sempre o mesmo desenho. */
object Disposicao {
    /** `x0, y0, x1, y1...`, com distância de cerca de 1 entre vizinhos. */
    fun calcular(grafo: Grafo, continuar: () -> Boolean = { true }): FloatArray {
        val n = grafo.nos.size
        val pos = FloatArray(n * 2)
        // Espiral: espalha os pontos por igual, sem sorteio.
        for (i in 0 until n) {
            val angulo = i * PI * (3 - sqrt(5.0))
            val raio = 0.7 * sqrt(i.toDouble())
            pos[2 * i] = (raio * cos(angulo)).toFloat()
            pos[2 * i + 1] = (raio * sin(angulo)).toFloat()
        }
        if (n < 2) return pos
        // O custo cresce com o quadrado dos nós; wikis grandes recebem menos passos.
        val passos = (30_000_000L / (n.toLong() * n)).coerceIn(20, 300).toInt()
        val forca = FloatArray(n * 2)
        for (passo in 0 until passos) {
            if (!continuar()) return pos
            forca.fill(0f)
            for (i in 0 until n) for (j in i + 1 until n) {
                val dx = pos[2 * i] - pos[2 * j]
                val dy = pos[2 * i + 1] - pos[2 * j + 1]
                val d2 = (dx * dx + dy * dy).coerceAtLeast(0.01f)
                val f = 1f / d2
                forca[2 * i] += dx * f; forca[2 * i + 1] += dy * f
                forca[2 * j] -= dx * f; forca[2 * j + 1] -= dy * f
            }
            grafo.arestas.forEach { (a, b) ->
                val dx = pos[2 * a] - pos[2 * b]
                val dy = pos[2 * a + 1] - pos[2 * b + 1]
                val d = sqrt(dx * dx + dy * dy)
                forca[2 * a] -= dx * d; forca[2 * a + 1] -= dy * d
                forca[2 * b] += dx * d; forca[2 * b + 1] += dy * d
            }
            val limite = 0.5f * (1f - passo / passos.toFloat()) + 0.01f
            for (i in 0 until n) {
                // Puxão leve para o centro, para as ilhas não fugirem da tela.
                val fx = forca[2 * i] - pos[2 * i] * 0.15f
                val fy = forca[2 * i + 1] - pos[2 * i + 1] * 0.15f
                val tamanho = sqrt(fx * fx + fy * fy).coerceAtLeast(1e-6f)
                val anda = min(tamanho * 0.1f, limite)
                pos[2 * i] += fx / tamanho * anda
                pos[2 * i + 1] += fy / tamanho * anda
            }
        }
        return pos
    }
}

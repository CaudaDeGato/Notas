package com.notas.offline

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.notas.offline.arquivos.sha256
import com.notas.offline.indexgraph.TipoDeArquivo
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException

/** O `ImageDecoder` aplica a rotação gravada na foto e lê HEIC, AVIF e GIF animado; o `BitmapFactory` não. */
object LeitorDeImagem {
    @Throws(IOException::class)
    fun bitmap(bytes: ByteArray, maximo: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), Reducao(maximo))

    /** Imagens animadas voltam como `Animatable`. */
    @Throws(IOException::class)
    fun desenho(bytes: ByteArray, maximo: Int): Drawable =
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), Reducao(maximo))

    /** Largura e altura como a foto aparece, já girada. */
    fun medidas(abrir: () -> ParcelFileDescriptor?): Pair<Int, Int>? {
        var medidas: Pair<Int, Int>? = null
        try {
            // Só o começo do arquivo é lido: a exceção interrompe antes de a imagem ser montada.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource { AssetFileDescriptor(abrir() ?: throw IOException("Arquivo não encontrado"), 0, AssetFileDescriptor.UNKNOWN_LENGTH) }) { _, info, _ ->
                medidas = info.size.width to info.size.height
                throw CancellationException()
            }
        } catch (_: IOException) {
            // Formato que o aparelho não lê; o arquivo é guardado do mesmo jeito.
        } catch (_: RuntimeException) {
        }
        return medidas
    }

    private class Reducao(private val maximo: Int) : ImageDecoder.OnHeaderDecodedListener {
        override fun onHeaderDecoded(decodificador: ImageDecoder, info: ImageDecoder.ImageInfo, fonte: ImageDecoder.Source) {
            decodificador.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            var reducao = 1
            while (maxOf(info.size.width, info.size.height) / reducao > maximo) reducao *= 2
            decodificador.setTargetSampleSize(reducao)
        }
    }
}

/** Primeira página, com o leitor do próprio Android. */
internal fun primeiraPagina(arquivo: ParcelFileDescriptor, largura: Int): Bitmap = PdfRenderer(arquivo.dup()).use { pdf ->
    pdf.openPage(0).use { pagina ->
        val altura = (largura * pagina.height / pagina.width.coerceAtLeast(1)).coerceIn(1, largura * 2)
        Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.WHITE)
            pagina.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }
}

/**
 * Miniaturas de fotos, PDFs e vídeos. Ficam no cache do app, e não em `derivados/`: podem ser refeitas a qualquer
 * momento e não precisam ocupar a pasta das notas nem os backups.
 */
class Miniaturas(contexto: Context) {
    private val pasta = File(contexto.cacheDir, "miniaturas")
    private val memoria = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Não lê o disco. */
    fun pronta(arquivo: String, capa: Boolean): Bitmap? = memoria[chaveDe(arquivo, capa)]

    private fun chaveDe(arquivo: String, capa: Boolean) = if (capa) "$arquivo#capa" else arquivo

    /** Bloqueante. [arquivo] muda quando o arquivo muda. Uma [capa] ocupa meia tela de largura, e as outras são pequenas. */
    fun obter(arquivo: String, tipo: TipoDeArquivo, capa: Boolean, abrir: () -> ParcelFileDescriptor?): Bitmap? {
        val chave = chaveDe(arquivo, capa)
        val lado = if (capa) LADO_DA_CAPA else LADO
        memoria[chave]?.let { return it }
        val guardada = File(pasta, chave.toByteArray().sha256() + ".webp")
        val pronta = BitmapFactory.decodeFile(guardada.path) ?: try {
            abrir()?.use { gerar(tipo, it, lado) }?.also { nova ->
                pasta.mkdirs()
                guardada.outputStream().use { nova.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, it) }
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) { // PDF com senha ou vídeo que o aparelho não lê
            null
        }
        pronta?.let { memoria.put(chave, it) }
        return pronta
    }

    private fun gerar(tipo: TipoDeArquivo, arquivo: ParcelFileDescriptor, lado: Int): Bitmap? = when (tipo) {
        TipoDeArquivo.IMAGEM -> LeitorDeImagem.bitmap(ParcelFileDescriptor.AutoCloseInputStream(arquivo.dup()).use { it.readBytes() }, lado * 2)
        TipoDeArquivo.PDF -> Disco.capaDoPdf(arquivo, lado)
        TipoDeArquivo.VIDEO -> MediaMetadataRetriever().use { video ->
            video.setDataSource(arquivo.fileDescriptor)
            video.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, lado, lado)
        }
        else -> null
    }

    companion object {
        private const val LADO = 192
        private const val LADO_DA_CAPA = 540
        fun existePara(nome: String) = when (TipoDeArquivo.de(nome)) {
            TipoDeArquivo.IMAGEM, TipoDeArquivo.PDF, TipoDeArquivo.VIDEO -> true
            else -> false
        }
    }
}

/**
 * Fotos grandes já reduzidas para a nota, no cache do app, para não ler e reduzir o original a cada abertura. As usadas há
 * mais tempo saem quando passam de [LIMITE].
 */
class FotosReduzidas(contexto: Context) {
    private val pasta = File(contexto.cacheDir, "fotos-da-nota")

    /** Bloqueante. [chave] muda quando o arquivo muda. */
    fun ler(chave: String): Bitmap? {
        val guardada = arquivo(chave)
        return BitmapFactory.decodeFile(guardada.path)?.also { guardada.setLastModified(System.currentTimeMillis()) }
    }

    /** Bloqueante. Só aparece com o nome final depois de completa. */
    fun guardar(chave: String, foto: Bitmap) = try {
        pasta.mkdirs()
        val parcial = File.createTempFile("parcial", null, pasta)
        val formato = if (foto.hasAlpha()) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG
        val deuCerto = parcial.outputStream().use { foto.compress(formato, 92, it) } && parcial.renameTo(arquivo(chave))
        if (!deuCerto) parcial.delete()
        var total = 0L
        pasta.listFiles().orEmpty().sortedByDescending { it.lastModified() }.forEach {
            total += it.length()
            if (total > LIMITE) it.delete()
        }
    } catch (_: IOException) {
        // Sem espaço no cache, a foto é reduzida de novo na próxima vez.
    }

    private fun arquivo(chave: String) = File(pasta, chave.toByteArray().sha256())

    companion object {
        private const val LIMITE = 150L * 1024 * 1024
        /** Um original menor que isto já abre depressa. */
        const val MINIMO = 1024 * 1024L
    }
}

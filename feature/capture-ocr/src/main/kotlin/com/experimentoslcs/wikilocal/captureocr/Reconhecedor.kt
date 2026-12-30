package com.experimentoslcs.wikilocal.captureocr

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutionException

/** Extrai o texto de uma imagem ou de um PDF. Bloqueante: chame fora da thread principal. */
fun interface Reconhecedor {
    fun ler(arquivo: File): String
}

/** OCR no próprio aparelho, com o modelo incluído no app: funciona sem internet e nada sai do celular. */
class ReconhecedorLocal : Reconhecedor {
    private val motor by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override fun ler(arquivo: File): String = try {
        if (Itens.ehPdf(arquivo.name)) lerPdf(arquivo) else {
            // O ImageDecoder já aplica a rotação gravada na foto.
            val imagem = ImageDecoder.decodeBitmap(ImageDecoder.createSource(arquivo)) { decodificador, info, _ ->
                decodificador.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maior = maxOf(info.size.width, info.size.height)
                if (maior > LADO_MAXIMO) decodificador.setTargetSize(
                    (info.size.width.toLong() * LADO_MAXIMO / maior).toInt().coerceAtLeast(1),
                    (info.size.height.toLong() * LADO_MAXIMO / maior).toInt().coerceAtLeast(1),
                )
            }
            lerImagem(imagem)
        }
    } catch (erro: ExecutionException) {
        throw IOException("Falha ao ler o texto de ${arquivo.name}", erro)
    } catch (erro: SecurityException) { // PDF com senha
        throw IOException("${arquivo.name} é protegido por senha", erro)
    }

    private fun lerPdf(arquivo: File): String = PdfRenderer(ParcelFileDescriptor.open(arquivo, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
        (0 until pdf.pageCount).joinToString("\n\n") { i ->
            pdf.openPage(i).use { pagina ->
                val embutido = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    pagina.textContents.joinToString("\n") { it.text }.trim()
                } else ""
                "[página ${i + 1}]\n" + embutido.ifEmpty { lerImagem(desenhar(pagina)) }
            }
        }
    }

    private fun desenhar(pagina: PdfRenderer.Page): Bitmap {
        val escala = 2400f / maxOf(pagina.width, pagina.height)
        val imagem = Bitmap.createBitmap((pagina.width * escala).toInt().coerceAtLeast(32), (pagina.height * escala).toInt().coerceAtLeast(32), Bitmap.Config.ARGB_8888)
        imagem.eraseColor(Color.WHITE)
        pagina.render(imagem, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return imagem
    }

    private fun lerImagem(imagem: Bitmap): String = try {
        if (imagem.width < 32 || imagem.height < 32) "" else Tasks.await(motor.process(InputImage.fromBitmap(imagem, 0))).text
    } finally {
        imagem.recycle()
    }

    private companion object { const val LADO_MAXIMO = 3000 }
}

package com.notas.offline

import com.notas.offline.editorreader.Folhas
import com.notas.offline.editorreader.FolhasDePdf
import com.notas.offline.captureocr.Reconhecedor
import com.notas.offline.captureocr.ReconhecedorLocal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex

/** Compartilhado pelas telas do app: a de compartilhamento pode gravar enquanto a principal varre a pasta. */
object Disco {
    val umaPorVez = Mutex()

    /** Para gravações que precisam terminar mesmo se a tela fechar logo em seguida. */
    val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Trocado nos testes, que não têm o OCR do aparelho. */
    internal var criarReconhecedor: () -> Reconhecedor = ::ReconhecedorLocal

    /** Trocado nos testes, porque o simulador não tem o leitor de PDF do Android. */
    @Volatile var capaDoPdf: (android.os.ParcelFileDescriptor, Int) -> android.graphics.Bitmap? = ::primeiraPagina

    /** Os testes trocam: o simulador do Android não cria PDFs. */
    var criarFolhas: () -> Folhas = ::FolhasDePdf
}

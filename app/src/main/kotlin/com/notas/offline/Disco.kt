package com.notas.offline

import com.notas.offline.editorreader.Folhas
import com.notas.offline.editorreader.FolhasDePdf
import com.notas.offline.captureocr.Reconhecedor
import com.notas.offline.captureocr.ReconhecedorLocal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicInteger

/** Compartilhado pelas telas do app: a de compartilhamento pode gravar enquanto a principal varre a pasta. */
object Disco {
    val umaPorVez = Mutex()
    private val esperando = AtomicInteger()

    /** Para o que a pessoa pediu: uma leitura completa em curso para e recomeça depois. */
    suspend fun <T> naFrente(acao: suspend () -> T): T {
        var espera = true
        fun chegouAVez() {
            if (espera) esperando.decrementAndGet()
            espera = false
        }
        esperando.incrementAndGet()
        try {
            return umaPorVez.withLock { chegouAVez(); acao() }
        } finally {
            chegouAVez()
        }
    }

    /** Para uma leitura longa que chama [cederAVez] de tempos em tempos. Recomeça do zero quando alguém passa na frente. */
    suspend fun cedendoAVez(acao: suspend () -> Unit) {
        while (true) {
            try {
                return umaPorVez.withLock { acao() }
            } catch (_: DeuAVez) {
                yield()
            }
        }
    }

    fun cederAVez() {
        if (esperando.get() > 0) throw DeuAVez()
    }

    /** Não é uma [java.io.IOException]: quem lê as notas trataria essa como um arquivo com problema. */
    private class DeuAVez : RuntimeException(null, null, false, false)

    /** Para gravações que precisam terminar mesmo se a tela fechar logo em seguida. */
    val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Trocado nos testes, que não têm o OCR do aparelho. */
    internal var criarReconhecedor: () -> Reconhecedor = ::ReconhecedorLocal

    /** Trocado nos testes, porque o simulador não tem o leitor de PDF do Android. */
    @Volatile var capaDoPdf: (android.os.ParcelFileDescriptor, Int) -> android.graphics.Bitmap? = ::primeiraPagina

    /** Os testes trocam: o simulador do Android não cria PDFs. */
    var criarFolhas: () -> Folhas = ::FolhasDePdf
}

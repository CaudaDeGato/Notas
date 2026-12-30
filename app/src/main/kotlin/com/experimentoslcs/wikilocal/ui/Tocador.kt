package com.experimentoslcs.wikilocal.ui

import com.experimentoslcs.wikilocal.editorreader.Carregando
import android.graphics.Color
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import com.experimentoslcs.wikilocal.editorreader.BotaoIcone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.experimentoslcs.wikilocal.ArquivoAberto
import com.experimentoslcs.wikilocal.WikiViewModel
import com.experimentoslcs.wikilocal.editorreader.R as REditor
import com.experimentoslcs.wikilocal.indexgraph.Recorte
import com.experimentoslcs.wikilocal.indexgraph.TipoDeArquivo
import com.experimentoslcs.wikilocal.tempo
import kotlinx.coroutines.delay

/** Toca vídeo e áudio da wiki, começando no segundo pedido pelo link. */
@Composable
fun Tocador(aberto: ArquivoAberto, modelo: WikiViewModel) {
    val inicio = (aberto.recorte as? Recorte.Tempo)?.segundos ?: 0
    // Guardado para girar a tela não voltar ao começo.
    var posicao by rememberSaveable { mutableLongStateOf(inicio * 1000L) }
    val endereco by produceState<Result<Uri?>?>(null, aberto) { value = Result.success(modelo.enderecoDe(aberto.caminho)) }
    MolduraDoArquivo(
        aberto, modelo, legenda = if (inicio > 0) "O link começa em ${tempo(inicio)}" else null,
        acoes = {
            BotaoIcone({ modelo.copiarLink(aberto.caminho, Recorte.Tempo((posicao / 1000).toInt())) }) {
                Icon(painterResource(REditor.drawable.ed_link), "Copiar link deste momento")
            }
        },
    ) {
        val pronto = endereco ?: return@MolduraDoArquivo Carregando()
        val uri = pronto.getOrNull() ?: return@MolduraDoArquivo Aviso("Arquivo não encontrado.")
        Reproducao(uri, aberto.tipo == TipoDeArquivo.VIDEO, posicao, { posicao = it }, modelo)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Reproducao(uri: Uri, ehVideo: Boolean, inicial: Long, aoAndar: (Long) -> Unit, modelo: WikiViewModel) {
    val contexto = LocalContext.current
    var falhou by remember { mutableStateOf(false) }
    val tocador = remember(uri) {
        ExoPlayer.Builder(contexto).build().apply {
            // Para quando outro app toca som ou quando o fone é desconectado.
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(if (ehVideo) C.AUDIO_CONTENT_TYPE_MOVIE else C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setHandleAudioBecomingNoisy(true)
            setMediaItem(MediaItem.fromUri(uri), inicial)
            playWhenReady = true
        }
    }
    DisposableEffect(tocador) {
        tocador.addListener(object : Player.Listener {
            private var conferido = false
            override fun onPlayerError(erro: PlaybackException) { falhou = true }
            override fun onPlaybackStateChanged(estado: Int) {
                val duracao = tocador.duration
                if (conferido || estado == Player.STATE_BUFFERING || duracao == C.TIME_UNSET) return
                conferido = true
                if (inicial > duracao) {
                    tocador.seekTo(0)
                    tocador.play()
                    modelo.avisar("O arquivo tem ${tempo((duracao / 1000).toInt())}; o momento ${tempo((inicial / 1000).toInt())} do link não existe.")
                }
            }
        })
        tocador.prepare()
        onDispose { tocador.release() }
    }
    LaunchedEffect(tocador) {
        while (true) {
            delay(500)
            aoAndar(tocador.currentPosition)
        }
    }
    LifecycleStartEffect(tocador) { onStopOrDispose { tocador.pause() } }
    if (falhou) return Aviso("O aparelho não conseguiu tocar este arquivo. Use o botão no alto para abrir com outro app.")
    AndroidView(
        {
            PlayerView(it).apply {
                player = tocador
                keepScreenOn = ehVideo
                setShowNextButton(false)
                setShowPreviousButton(false)
                if (!ehVideo) {
                    // Sem imagem para ver, os controles ficam sempre à mostra.
                    controllerShowTimeoutMs = 0
                    controllerHideOnTouch = false
                    showController()
                }
                setShutterBackgroundColor(Color.BLACK)
                setBackgroundColor(Color.BLACK)
            }
        },
        Modifier.fillMaxSize(),
        onRelease = { it.player = null },
    )
}

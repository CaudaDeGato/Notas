package com.experimentoslcs.wikilocal

import com.experimentoslcs.wikilocal.ui.cores
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import android.content.Intent
import android.content.IntentSender
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.experimentoslcs.wikilocal.ui.App
import com.experimentoslcs.wikilocal.ui.TemaWikiLocal

class PrincipalActivity : ComponentActivity() {
    /** Cresce a cada toque em "Fazer backup agora" na notificação. */
    private var pedidosDeBackup by mutableIntStateOf(0)
    /** A câmera ou a escolha de arquivo está na frente, e a pessoa vai voltar. Trocar o ícone agora poderia fechar o app. */
    private var abriuOutraTela = false
    private val modelo: WikiViewModel by viewModels { viewModelFactory { initializer { WikiViewModel(application) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Aparencia.carregar(this)
        Ajustes.carregar(this)
        setContent {
            val tema = Aparencia.tema
            val destaque = Aparencia.destaque
            LaunchedEffect(tema, destaque) { window.setBackgroundDrawable(cores(tema, destaque).background.toArgb().toDrawable()) }
            val fundo = Aparencia.fundoDaNota ?: cores(tema, destaque).background
            LaunchedEffect(fundo, tema) { ajustarBarras(fundo) }
            TemaWikiLocal { App(modelo, pedidosDeBackup) }
        }
        if (savedInstanceState == null) abrirPedido(intent)
    }

    override fun onResume() {
        super.onResume()
        abriuOutraTela = false
    }

    // Todo pedido a outro app passa por um destes dois.
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        abriuOutraTela = true
        super.startActivityForResult(intent, requestCode, options)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun startIntentSenderForResult(
        intent: IntentSender, requestCode: Int, fillInIntent: Intent?, flagsMask: Int, flagsValues: Int, extraFlags: Int, options: Bundle?,
    ) {
        abriuOutraTela = true
        super.startIntentSenderForResult(intent, requestCode, fillInIntent, flagsMask, flagsValues, extraFlags, options)
    }

    override fun onStop() {
        super.onStop()
        if (!abriuOutraTela && !isChangingConfigurations) IconeDoApp.usar(this, Aparencia.destaque, Ajustes.nomeDoApp)
    }

    /** Sem recriar a tela, os ícones das barras do sistema não acompanhariam a troca de tema. */
    private fun ajustarBarras(fundo: Color) {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = fundo.luminance() > 0.5f
            isAppearanceLightNavigationBars = isAppearanceLightStatusBars
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirPedido(intent)
    }

    private fun abrirPedido(intent: Intent) {
        intent.getStringExtra(ABRIR)?.let(modelo::abrirCaminho)
        intent.removeExtra(ABRIR)
        intent.getStringExtra(ATALHO)?.let { nome -> Atalho.entries.firstOrNull { it.chave == nome }?.let(modelo::pedirAtalho) }
        intent.removeExtra(ATALHO)
        if (intent.getBooleanExtra(FAZER_BACKUP, false)) pedidosDeBackup++
        intent.removeExtra(FAZER_BACKUP)
    }

    companion object {
        const val ABRIR = "com.experimentoslcs.wikilocal.ABRIR"
        /** Também escrito em `res/xml/atalhos.xml`. */
        const val ATALHO = "com.experimentoslcs.wikilocal.ATALHO"
        const val FAZER_BACKUP = "com.experimentoslcs.wikilocal.FAZER_BACKUP"
    }
}

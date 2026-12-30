package com.experimentoslcs.wikilocal

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * O ícone e o nome do app na tela inicial. O Android não deixa mudar nenhum dos dois: há um `activity-alias` pronto para cada
 * cor e nome, escrito no manifesto por app/build.gradle.kts, e só um fica ligado. O azul com o nome Notas se chama
 * `MainActivity`, como a tela até a 0.17.0, para que o ícone que já estava na tela inicial continue no lugar.
 */
object IconeDoApp {
    fun componente(contexto: Context, destaque: Destaque, nome: NomeDoApp) = ComponentName(
        contexto.packageName,
        "com.experimentoslcs.wikilocal." + when {
            nome == NomeDoApp.ANOTADO_AMORE -> "Icone${nome.chave}"
            destaque == Destaque.AZUL && nome == NomeDoApp.NOTAS -> "MainActivity"
            else -> "Icone${destaque.nome}${nome.chave}"
        },
    )

    /** Só com o app fora da tela: a tela inicial leva alguns segundos para mostrar o ícone novo. */
    fun usar(contexto: Context, destaque: Destaque, nome: NomeDoApp) {
        val pacotes = contexto.packageManager
        val pedido = componente(contexto, destaque, nome)
        val inicio = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(contexto.packageName)
        val ligados = pacotes.queryIntentActivities(inicio, PackageManager.ResolveInfoFlags.of(0)).map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
        fun mudar(qual: ComponentName, estado: Int) = pacotes.setComponentEnabledSetting(qual, estado, PackageManager.DONT_KILL_APP)
        // O novo entra antes de o antigo sair, para o app nunca ficar sem ícone.
        if (pedido !in ligados) mudar(pedido, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        (ligados - pedido).forEach { mudar(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
    }
}

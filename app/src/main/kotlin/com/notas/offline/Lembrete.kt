package com.notas.offline

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.notas.offline.arquivos.EscritaAtomica
import com.notas.offline.backup.Backup
import com.notas.offline.saf.ArquivosSaf
import com.notas.offline.saf.Pasta
import com.notas.offline.saf.PastasEscolhidas
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Lembrete semanal de backup (seção 8). O último backup é a data do `.zip` mais novo na pasta. */
class Lembrete(private val contexto: Context) {
    private val preferencias = contexto.getSharedPreferences("lembrete", Context.MODE_PRIVATE)
    private val avisos = contexto.getSystemService(NotificationManager::class.java)

    val ligado: Boolean get() = preferencias.getBoolean("ligado", false)

    fun ligar(sim: Boolean) {
        preferencias.edit().putBoolean("ligado", sim).apply()
        val agenda = contexto.getSystemService(JobScheduler::class.java)
        if (sim) agenda.schedule(
            JobInfo.Builder(TAREFA, ComponentName(contexto, TarefaDoLembrete::class.java))
                .setPeriodic(24 * 60 * 60 * 1000L).setPersisted(true).build(),
        ) else {
            agenda.cancel(TAREFA)
            avisos.cancel(AVISO)
        }
    }

    /** Refaz a tarefa que se perdeu, como ao atualizar para a 1.0.1, em que [TarefaDoLembrete] mudou de pacote. */
    fun manter() {
        val tarefa = contexto.getSystemService(JobScheduler::class.java).getPendingJob(TAREFA)
        if (ligado && tarefa?.service != ComponentName(contexto, TarefaDoLembrete::class.java)) ligar(true)
    }

    fun adiar(dias: Long) {
        preferencias.edit().putString("silencio_ate", LocalDate.now().plusDays(dias).toString()).apply()
        avisos.cancel(AVISO)
    }

    fun backupFeito() = avisos.cancel(AVISO)

    fun deveAvisar(ultimo: LocalDate?, hoje: LocalDate = LocalDate.now()): Boolean {
        val silencio = preferencias.getString("silencio_ate", null)?.let(LocalDate::parse)
        return ligado && (silencio == null || hoje >= silencio) && (ultimo == null || ChronoUnit.DAYS.between(ultimo, hoje) >= 7)
    }

    fun avisar(ultimo: LocalDate?) {
        if (contexto.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        avisos.createNotificationChannel(NotificationChannel(CANAL, "Lembrete de backup", NotificationManager.IMPORTANCE_DEFAULT))
        val abrir = PendingIntent.getActivity(
            contexto, 0, Intent(contexto, PrincipalActivity::class.java).putExtra(PrincipalActivity.FAZER_BACKUP, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun acao(nome: String, codigo: Int) = PendingIntent.getBroadcast(
            contexto, codigo, Intent(contexto, RespostaAoLembrete::class.java).setAction(nome), PendingIntent.FLAG_IMMUTABLE,
        )
        val dias = ultimo?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) }
        avisos.notify(
            AVISO,
            NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_inicio)
                .setContentTitle("Hora do backup das notas")
                .setContentText(if (dias == null) "Você ainda não fez nenhum backup." else "O último foi há $dias dias.")
                .setContentIntent(abrir).setAutoCancel(true)
                .addAction(0, "Fazer backup agora", abrir)
                .addAction(0, "Adiar", acao(RespostaAoLembrete.ADIAR, 1))
                .addAction(0, "Dispensar", acao(RespostaAoLembrete.DISPENSAR, 2))
                .build(),
        )
    }

    private companion object {
        const val TAREFA = 1
        const val AVISO = 1
        const val CANAL = "backup"
    }
}

class TarefaDoLembrete : JobService() {
    override fun onStartJob(parametros: JobParameters): Boolean {
        Disco.escopo.launch {
            try {
                val lembrete = Lembrete(applicationContext)
                val pastas = PastasEscolhidas(applicationContext)
                val pastaDasNotas = pastas.atual(Pasta.NOTAS)
                if (lembrete.ligado && pastaDasNotas != null) {
                    val ultimo = pastas.atual(Pasta.BACKUPS)?.let {
                        val ops = ArquivosSaf(contentResolver, pastaDasNotas)
                        Backup(ops, EscritaAtomica(ops), ArquivosSaf(contentResolver, it)).listar().firstOrNull()?.data
                    }
                    if (lembrete.deveAvisar(ultimo)) lembrete.avisar(ultimo)
                }
            } catch (_: IOException) {
                // Sem acesso à pasta agora; tenta de novo amanhã.
            } finally {
                jobFinished(parametros, false)
            }
        }
        return true
    }

    override fun onStopJob(parametros: JobParameters) = true
}

class RespostaAoLembrete : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) = Lembrete(contexto).adiar(if (intent.action == ADIAR) 1 else 7)

    companion object {
        const val ADIAR = "adiar"
        const val DISPENSAR = "dispensar"
    }
}

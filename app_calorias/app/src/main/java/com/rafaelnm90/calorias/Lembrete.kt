package com.rafaelnm90.calorias

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/*
 * Os lembretes no celular, como os do nutri_bot: água e comida atrasadas para a
 * hora (das 8h às 22h, regras em Nutricao.kt, objeto Lembretes), o jejum cumprido,
 * o check-in semanal das fases e o relatório do dia. O Android roda a conferência a cada
 * 30 minutos, mesmo com o app fechado.
 */
object Lembrete {
    private const val TRABALHO = "lembretes"
    private const val CANAL = "lembretes"
    const val AVISO_AGUA = 1

    /** Liga ou desliga a conferência periódica. Chamado ao abrir o app e ao salvar os Ajustes. */
    fun agendar(contexto: Context, ligado: Boolean) {
        val wm = WorkManager.getInstance(contexto)
        if (!ligado) {
            wm.cancelUniqueWork(TRABALHO)
            return
        }
        val pedido = PeriodicWorkRequestBuilder<LembreteWorker>(30, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(TRABALHO, ExistingPeriodicWorkPolicy.KEEP, pedido)
    }

    fun notificar(contexto: Context, id: Int, titulo: String, texto: String, botao: NotificationCompat.Action? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val gerente = contexto.getSystemService(NotificationManager::class.java)
        gerente.createNotificationChannel(
            NotificationChannel(CANAL, "Lembretes", NotificationManager.IMPORTANCE_DEFAULT)
        )
        // O mesmo pedido do ícone: traz o app como estava, sem fechar o que estiver aberto por
        // cima (a tela de adicionar, a câmera).
        val doIcone = contexto.packageManager.getLaunchIntentForPackage(contexto.packageName)?.setPackage(null)
            ?: Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val abrir = PendingIntent.getActivity(
            contexto,
            id,
            doIcone,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notificacao = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(abrir)
            .setAutoCancel(true)
        if (botao != null) notificacao.addAction(botao)
        NotificationManagerCompat.from(contexto).notify(id, notificacao.build())
    }

    /** O "+ 1 copo" do aviso de água: soma sem abrir o app. */
    fun botaoDoCopo(contexto: Context): NotificationCompat.Action {
        val pedido = PendingIntent.getBroadcast(
            contexto,
            AVISO_AGUA,
            Intent(contexto, CopoDeAgua::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action(0, "+ 1 copo", pedido)
    }
}

/** Recebe o "+ 1 copo": anota o copo no dia de agora e tira o aviso. */
class CopoDeAgua : BroadcastReceiver() {
    override fun onReceive(contexto: Context, pedido: Intent) {
        val copo = Ajustes.de(contexto).perfil.value.copoMl
        Banco.de(contexto).somarAgua(hoje(), copo)
        NotificationManagerCompat.from(contexto).cancel(Lembrete.AVISO_AGUA)
        Toast.makeText(contexto, "💧 +$copo ml anotados", Toast.LENGTH_SHORT).show()
    }
}

class LembreteWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    private val marcas = contexto.getSharedPreferences("lembretes", Context.MODE_PRIVATE)

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val perfil = Ajustes.de(ctx).perfil.value
        if (!perfil.lembretes) return Result.success()
        val agora = LocalTime.now()
        val fracao = Lembretes.fracaoDoDia(agora.hour, agora.minute) ?: return Result.success()

        val banco = Banco.de(ctx)
        val dia = hoje()
        val registros = banco.registrosDoDia(dia)

        val metaAgua = Calculos.metaAguaMl(perfil) + registros.aguaExtraMl()
        val bebido = banco.aguaMl(dia)
        if (Lembretes.aguaAtrasada(metaAgua, bebido, fracao, horasDesde("agua"))) {
            Lembrete.notificar(
                ctx, Lembrete.AVISO_AGUA, "🔔 Hora de beber água",
                "Você está um pouco atrás na água de hoje: faltam ${umaCasa((metaAgua - bebido) / 1000.0)} L. " +
                    "Que tal um copo agora? 🚰",
                Lembrete.botaoDoCopo(ctx),
            )
            marcar("agua")
        }

        val metaKcal = Calculos.metaKcal(perfil, LocalDate.now().year)
        val consumidas = registros.somar().kcal
        val jejum = banco.jejumAtual()
        // Jejum aberto muito além da meta é esquecimento: os lembretes voltam.
        val emJejum = jejum != null && !jejumEsquecido(jejum.inicio, perfil.metaJejumHoras, System.currentTimeMillis())
        if (Lembretes.comidaAtrasada(metaKcal, consumidas, fracao, horasDesde("comida"), emJejum)) {
            Lembrete.notificar(
                ctx, 2, "🔔 Hora de comer",
                Lembretes.textoComida(perfil.objetivo, registros.isNotEmpty(), inteiro(metaKcal - consumidas)),
            )
            marcar("comida")
        }

        val instante = System.currentTimeMillis()
        if (jejum != null &&
            avisarJejumCumprido(
                jejum.id, jejum.inicio, perfil.metaJejumHoras, instante,
                marcas.getLong("jejum_avisado", 0L), marcas.getLong("jejum_avisado_em", 0L),
            )
        ) {
            Lembrete.notificar(
                ctx, 5, "⏳ Jejum cumprido",
                "Você completou as ${perfil.metaJejumHoras} h de jejum. Quando comer, encerre o jejum no Diário.",
            )
            marcas.edit().putLong("jejum_avisado", jejum.id).putLong("jejum_avisado_em", instante).apply()
        }

        if (CheckIn.pendente(perfil, LocalDate.now()) && !avisouHoje("checkin")) {
            Lembrete.notificar(
                ctx, 3, "🗓️ Check-in semanal",
                "Você completou 7 dias na Fase ${perfil.fase.numero}. Abra o app e conte como estão a fome e a energia.",
            )
            marcar("checkin")
        }

        if (agora.hour == 21 && registros.isNotEmpty() && !avisouHoje("relatorio")) {
            Lembrete.notificar(
                ctx, 4, "📈 Relatório do dia",
                "Seu dia está fechando. Abra o Diário e toque em Relatório do dia para ver a avaliação da IA.",
            )
            marcar("relatorio")
        }
        return Result.success()
    }

    private fun horasDesde(tipo: String): Double {
        val ultimo = marcas.getLong(tipo, 0L)
        if (ultimo == 0L) return Double.MAX_VALUE
        return (System.currentTimeMillis() - ultimo) / 3_600_000.0
    }

    private fun avisouHoje(tipo: String): Boolean = marcas.getString("${tipo}_dia", null) == hoje()

    private fun marcar(tipo: String) {
        marcas.edit()
            .putLong(tipo, System.currentTimeMillis())
            .putString("${tipo}_dia", hoje())
            .apply()
    }
}

package com.koala.hub

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object Notifs {
    private const val NOUVEAU = 1
    private const val CONFIRMER = 2
    const val TRAVAIL = 3

    private fun gestion(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun canaux(c: Context) {
        gestion(c).createNotificationChannel(NotificationChannel("nouveau", "Mises à jour disponibles", NotificationManager.IMPORTANCE_DEFAULT))
        gestion(c).createNotificationChannel(NotificationChannel("confirmer", "Installations à confirmer", NotificationManager.IMPORTANCE_HIGH))
        gestion(c).createNotificationChannel(NotificationChannel("travail", "Installation en cours", NotificationManager.IMPORTANCE_LOW))
    }

    fun autorise(c: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun base(c: Context, canal: String) = NotificationCompat.Builder(c, canal)
        .setSmallIcon(R.drawable.ic_maj)
        .setColor(0xFFFFD23F.toInt())
        .setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).putExtra("maj", true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))

    fun nouveau(c: Context, noms: List<String>) {
        if (!autorise(c)) return
        gestion(c).notify(
            NOUVEAU,
            base(c, "nouveau").setContentTitle(if (noms.size == 1) "1 mise à jour" else "${noms.size} mises à jour").setContentText(noms.joinToString(", ")).build(),
        )
    }

    fun effacerNouveau(c: Context) = gestion(c).cancel(NOUVEAU)

    /** Demande d'Android arrivée pendant que Koalahub n'était pas à l'écran ; null pour l'effacer. */
    fun confirmation(c: Context, app: App?) {
        if (app == null) gestion(c).cancel(CONFIRMER)
        else if (autorise(c)) gestion(c).notify(CONFIRMER, base(c, "confirmer").setContentTitle("${app.nom} attend ta confirmation").setContentText("Touche pour continuer les mises à jour").build())
    }

    fun travail(c: Context): Notification = base(c, "travail").setContentTitle("Mise à jour de tes applis").setOngoing(true).setProgress(0, 0, true).build()
}

/** Garde Koalahub actif pendant les installations, même écran quitté. */
class MajService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        startForeground(Notifs.TRAVAIL, Notifs.travail(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (!Maj.enCours) stopSelf()
        return START_NOT_STICKY
    }
}

/** Vérification régulière : une seule notification, et seulement s'il y a du nouveau. */
class Verification(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        Hub.relire(c)
        if (!Hub.verifier(c)) return Result.retry()
        val maj = Hub.etats.filter { it.aMettreAJour }
        val signature = maj.joinToString(",") { "${it.app.id}=${it.derniere}" }
        val p = Hub.prefs(c)
        if (maj.isEmpty()) Notifs.effacerNouveau(c)
        else if (signature != p.getString("annonce", "") && p.getBoolean("notifs", true) && !Maj.visible && !Maj.enCours) Notifs.nouveau(c, maj.map { it.app.nom })
        p.edit().putString("annonce", signature).apply()
        return Result.success()
    }

    companion object {
        fun programmer(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            "verification", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<Verification>(4, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }
}

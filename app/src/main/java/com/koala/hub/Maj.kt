package com.koala.hub

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class Etape { ATTENTE, TELECHARGE, INSTALLE, CONFIRMER, FINI, ANNULE, ERREUR }

data class Ligne(val app: App, val version: String, val note: String = "", val etape: Etape? = null, val avance: Float = 0f, val message: String = "")

/** File de mises à jour : une appli après l'autre, Koalahub toujours en dernier. */
object Maj {
    var lignes by mutableStateOf(listOf<Ligne>())
        private set
    var enCours by mutableStateOf(false)
        private set
    /** Vrai quand l'écran de Koalahub est visible : on peut alors afficher la demande d'Android. */
    var visible = false

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val resultats = HashMap<Int, CompletableDeferred<Pair<Int, String>>>()
    private var demande: Intent? = null

    fun autorise(c: Context) = c.packageManager.canRequestPackageInstalls()

    fun demanderAutorisation(c: Context) = c.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    private fun poser(app: App, f: (Ligne) -> Ligne) { lignes = lignes.map { if (it.app.id == app.id) f(it) else it } }

    fun lancer(c: Context, etats: List<Etat>) {
        if (enCours) return
        val file = etats.filter { it.derniere != null && it.etiquette != null && it.app.apk != null }.sortedBy { it.app.id == Catalogue.hub.id }
        if (file.isEmpty()) return
        val ctx = c.applicationContext
        enCours = true
        lignes = file.map { Ligne(it.app, it.derniere!!, it.note, Etape.ATTENTE) }
        runCatching { ctx.startForegroundService(Intent(ctx, MajService::class.java)) }
        portee.launch {
            try {
                for (e in file) {
                    val f = File(ctx.cacheDir, "${e.app.id}.apk")
                    try { une(ctx, e, f) }
                    catch (x: Exception) {
                        poser(e.app) { it.copy(etape = Etape.ERREUR, message = if (x is IOException) "Téléchargement impossible" else "Installation impossible") }
                    } finally { f.delete() }
                    Hub.relire(ctx)
                }
            } finally {
                enCours = false
                demande = null
                Notifs.confirmation(ctx, null)
                // Laisse au service le temps de démarrer avant de l'arrêter (exigé par Android)
                portee.launch { delay(2000); if (!enCours) ctx.stopService(Intent(ctx, MajService::class.java)) }
            }
        }
    }

    private suspend fun une(c: Context, e: Etat, f: File) {
        poser(e.app) { it.copy(etape = Etape.TELECHARGE, avance = 0f) }
        withContext(Dispatchers.IO) {
            Versions.telecharger(Versions.adresse(e.app, e.etiquette!!, e.app.apk!!), f) { p ->
                portee.launch { poser(e.app) { if (it.etape == Etape.TELECHARGE) it.copy(avance = p) else it } }
            }
        }
        val recu = c.packageManager.getPackageArchiveInfo(f.path, 0)?.packageName
        if (recu != e.app.paquet) throw IllegalStateException("Fichier inattendu : $recu")
        poser(e.app) { it.copy(etape = Etape.INSTALLE, avance = 1f) }

        val (statut, detail) = installer(c, e.app, f)
        poser(e.app) {
            when (statut) {
                PackageInstaller.STATUS_SUCCESS -> it.copy(etape = Etape.FINI)
                PackageInstaller.STATUS_FAILURE_ABORTED -> it.copy(etape = Etape.ANNULE)
                PackageInstaller.STATUS_FAILURE_CONFLICT -> it.copy(etape = Etape.ERREUR, message = "Conflit avec la version installée")
                PackageInstaller.STATUS_FAILURE_STORAGE -> it.copy(etape = Etape.ERREUR, message = "Plus assez de place")
                else -> it.copy(etape = Etape.ERREUR, message = "Installation impossible" + if (detail.isBlank()) "" else " (${detail.take(60)})")
            }
        }
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    private suspend fun installer(c: Context, app: App, f: File): Pair<Int, String> {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.paquet)
            setSize(f.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Android accepte sans demander si Koalahub a déjà installé cette appli une fois
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = withContext(Dispatchers.IO) { pi.createSession(params) }
        val attente = CompletableDeferred<Pair<Int, String>>()
        resultats[id] = attente
        try {
            withContext(Dispatchers.IO) {
                pi.openSession(id).use { s ->
                    s.openWrite("base.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                    val retour = PendingIntent.getBroadcast(
                        c, id, Intent(c, InstallReceiver::class.java).putExtra("app", app.id),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                    )
                    s.commit(retour.intentSender)
                }
            }
            return attente.await()
        } finally {
            resultats.remove(id)
            runCatching { pi.abandonSession(id) }
        }
    }

    internal fun recevoir(c: Context, i: Intent) {
        val id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val statut = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (statut == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val app = Catalogue.par(i.getStringExtra("app") ?: "") ?: return
            demande = IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            poser(app) { it.copy(etape = Etape.CONFIRMER) }
            if (visible) confirmer(c) else Notifs.confirmation(c, app)
        } else {
            resultats[id]?.complete(statut to (i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""))
        }
    }

    /** Affiche (ou réaffiche) la demande d'installation d'Android. */
    fun confirmer(c: Context) {
        demande?.let { d -> runCatching { c.startActivity(d) } }
    }

    fun vider() { if (!enCours) lignes = emptyList() }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Maj.recevoir(c, i)
}

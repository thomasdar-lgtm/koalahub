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
import androidx.core.content.FileProvider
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
import kotlinx.coroutines.withTimeoutOrNull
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
    /** Vrai dès que la demande d'Android a été affichée ; remis à faux pour chaque appli. */
    private var ouverte = false
    private var quittee = false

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
                // Installations restées en plan lors d'un passage précédent
                withContext(Dispatchers.IO) {
                    val pi = ctx.packageManager.packageInstaller
                    runCatching { pi.mySessions.forEach { s -> abandonner(pi, s.sessionId) } }
                }
                for (e in file) {
                    val f = File(ctx.cacheDir, "${e.app.id}.apk")
                    try { une(ctx, e, f) }
                    catch (x: Exception) {
                        android.util.Log.e("Koalahub", "Installation de ${e.app.nom}", x)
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

        // Certains téléphones refusent l'installation silencieuse : on passe alors par l'installateur du téléphone
        val prefs = Hub.prefs(c)
        if (prefs.getBoolean("classique", false)) return classique(c, e, f)
        val (statut, detail) = installer(c, e.app, f)
        if (secours(statut)) {
            if ("INTERNAL_ERROR" in detail) prefs.edit().putBoolean("classique", true).commit()
            // L'installation a parfois lieu malgré l'erreur annoncée
            repeat(6) { if (aJour(c, e)) return poser(e.app) { it.copy(etape = Etape.FINI) }; delay(500) }
            return classique(c, e, f)
        }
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

    /** Échecs où l'installateur du téléphone peut réussir là où la méthode silencieuse a échoué. */
    internal fun secours(statut: Int) = statut !in setOf(
        PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED,
        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_STORAGE, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
    )

    private fun aJour(c: Context, e: Etat) =
        Hub.versionInstallee(c, e.app.paquet!!)?.let { !Versions.plusRecente(e.derniere!!, it) } ?: false

    /**
     * Installateur du téléphone, une confirmation par appli. Il ne renvoie pas de résultat fiable :
     * on surveille la version installée, et on abandonne si l'utilisateur revient sans avoir installé.
     */
    private suspend fun classique(c: Context, e: Etat, f: File) {
        demande = Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(c, "${c.packageName}.fichiers", f), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ouverte = false; quittee = false
        poser(e.app) { it.copy(etape = Etape.CONFIRMER) }
        var attente = 0; var retour = 0
        try {
            while (attente < 20 * 60) { // 10 minutes
                if (aJour(c, e)) return poser(e.app) { it.copy(etape = Etape.FINI) }
                if (!ouverte) {
                    // Android n'affiche la demande que si Koalahub est à l'écran
                    if (visible) confirmer(c) else if (attente == 8) Notifs.confirmation(c, e.app)
                } else if (!visible) { quittee = true; retour = 0 }
                else if (quittee && ++retour > 16) break
                delay(500); attente++
            }
            poser(e.app) { it.copy(etape = Etape.ANNULE) }
        } finally { demande = null; Notifs.confirmation(c, null) }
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
            return attendre(app, attente)
        } finally {
            resultats.remove(id)
            abandonner(pi, id)
        }
    }

    /** Jamais d'attente sans fin : 2 minutes sans nouvelles, 10 si Android attend une confirmation. */
    private suspend fun attendre(app: App, attente: CompletableDeferred<Pair<Int, String>>): Pair<Int, String> {
        var resultat: Pair<Int, String>? = null
        var tours = 0
        while (resultat == null) {
            resultat = withTimeoutOrNull(1000) { attente.await() }
            if (resultat != null) break
            tours++
            val confirme = lignes.any { it.app.id == app.id && it.etape == Etape.CONFIRMER }
            if (confirme && tours > 600) resultat = PackageInstaller.STATUS_FAILURE_ABORTED to ""
            else if (!confirme && tours > 120) resultat = PackageInstaller.STATUS_FAILURE to "sans réponse"
        }
        return resultat!!
    }

    /** Une session terminée n'existe plus : Android répond alors par une erreur, sans conséquence. */
    private fun abandonner(pi: PackageInstaller, id: Int) {
        try { pi.abandonSession(id) } catch (_: Exception) {}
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
        ouverte = true; quittee = false
        demande?.let { d -> runCatching { c.startActivity(d) } }
    }

    fun vider() { if (!enCours) lignes = emptyList() }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Maj.recevoir(c, i)
}

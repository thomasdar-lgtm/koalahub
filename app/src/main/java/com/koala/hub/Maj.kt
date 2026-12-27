package com.koala.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

        // Installateur normal d'Android : une confirmation par appli. L'installation silencieuse
        // faisait classer Koalahub comme appli malveillante par Play Protect.
        classique(c, e, f)
    }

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

    /** Affiche (ou réaffiche) la demande d'installation d'Android. */
    fun confirmer(c: Context) {
        ouverte = true; quittee = false
        demande?.let { d -> runCatching { c.startActivity(d) } }
    }

    fun vider() { if (!enCours) lignes = emptyList() }
}

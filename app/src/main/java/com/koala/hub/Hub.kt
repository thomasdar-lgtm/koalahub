package com.koala.hub

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Favoris, versions connues et ouverture des applis. Tout est gardé sur le téléphone. */
object Hub {
    var etats by mutableStateOf(Catalogue.suivies.map { Etat(it) } + Catalogue.applis.filter { it.paquet == null }.map { Etat(it) })
        private set
    var favoris by mutableStateOf(listOf<String>())
        private set
    var verifieLe by mutableLongStateOf(0L)
        private set
    var verifie by mutableStateOf(false)
        private set

    fun prefs(c: Context): SharedPreferences = c.applicationContext.getSharedPreferences("hub", Context.MODE_PRIVATE)

    internal fun versionInstallee(c: Context, paquet: String) =
        runCatching { c.packageManager.getPackageInfo(paquet, 0).versionName }.getOrNull()

    /** Relit les favoris, les applis installées et les dernières versions connues. */
    fun relire(c: Context) {
        val p = prefs(c)
        favoris = p.getString("favoris", "")!!.split(",").filter { id -> Catalogue.applis.any { it.id == id } }
        verifieLe = p.getLong("verifieLe", 0)
        etats = (Catalogue.applis + Catalogue.hub).map { a ->
            Etat(
                a,
                installee = a.paquet?.let { versionInstallee(c, it) },
                derniere = p.getString("version_${a.id}", null),
                etiquette = p.getString("etiquette_${a.id}", null),
                note = p.getString("note_${a.id}", "")!!,
            )
        }
    }

    fun basculer(c: Context, id: String) {
        favoris = if (id in favoris) favoris - id else favoris + id
        prefs(c).edit().putString("favoris", favoris.joinToString(",")).apply()
    }

    /** Cherche les dernières versions. Renvoie false si aucune réponse (hors ligne). */
    suspend fun verifier(c: Context): Boolean {
        if (verifie) return true
        verifie = true
        try {
            val p = prefs(c)
            val trouves = withContext(Dispatchers.IO) {
                coroutineScope {
                    Catalogue.suivies.map { a -> async { a to runCatching { Versions.derniere(a) } } }.awaitAll()
                }
            }
            if (trouves.none { it.second.isSuccess }) return false
            val e = p.edit()
            withContext(Dispatchers.IO) {
                coroutineScope {
                    trouves.map { (a, r) ->
                        async {
                            val (etiquette, version) = r.getOrNull() ?: return@async
                            // Publication sans APK Android : on garde la version précédente
                            if (a.apk != null && runCatching { Versions.present(a, etiquette, a.apk) }.getOrDefault(true) == false) {
                                val avant = p.getString("etiquette_${a.id}", null)
                                if (avant == etiquette) synchronized(e) { e.remove("version_${a.id}").remove("etiquette_${a.id}").remove("note_${a.id}") }
                                return@async
                            }
                            val installee = a.paquet?.let { versionInstallee(c, it) }
                            val connue = p.getString("etiquette_${a.id}", null) == etiquette && p.getString("note_${a.id}", "") != ""
                            val note = if (connue) null
                                else if (installee != null && Versions.plusRecente(version, installee)) Versions.note(a, etiquette) else ""
                            synchronized(e) {
                                e.putString("version_${a.id}", version).putString("etiquette_${a.id}", etiquette)
                                if (note != null) e.putString("note_${a.id}", note)
                            }
                        }
                    }.awaitAll()
                }
            }
            e.putLong("verifieLe", System.currentTimeMillis()).apply()
            relire(c)
            return true
        } finally { verifie = false }
    }

    /** PWA installée par le navigateur pour cette adresse, si elle existe. */
    private fun pwa(c: Context, web: String): Intent? {
        val pm = c.packageManager
        val menu = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val dossier = web.substringBeforeLast('/') + "/"
        for (r in pm.queryIntentActivities(menu, 0)) {
            val paquet = r.activityInfo.packageName
            if ("webapk" !in paquet) continue
            val meta = runCatching { pm.getApplicationInfo(paquet, PackageManager.GET_META_DATA).metaData }.getOrNull() ?: continue
            val depart = meta.getString("org.chromium.webapk.shell_apk.startUrl") ?: continue
            if (depart.startsWith(dossier, ignoreCase = true)) return pm.getLaunchIntentForPackage(paquet)
        }
        return null
    }

    fun ouvrir(c: Context, app: App): Boolean {
        val pm = c.packageManager
        app.paquet?.let { p ->
            pm.getLaunchIntentForPackage(p)?.let { c.startActivity(it); return true }
        }
        val web = app.web ?: return false
        pwa(c, web)?.let { c.startActivity(it); return true }
        // Les données des PWA sont dans Chrome : on l'ouvre de préférence
        val lien = Intent(Intent.ACTION_VIEW, Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { c.startActivity(Intent(lien).setPackage("com.android.chrome")) }
            .recoverCatching { c.startActivity(lien) }.isSuccess
    }
}

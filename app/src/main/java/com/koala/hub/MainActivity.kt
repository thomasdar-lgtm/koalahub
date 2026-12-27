package com.koala.hub

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private enum class Vue { MAJ, REGLAGES }

    private var vue by mutableStateOf<Vue?>(null)
    private var edition by mutableStateOf(false)
    private var notifs by mutableStateOf(true)
    private var autorise by mutableStateOf(true)
    /** Applis montrées dans le panneau avant le lancement. */
    private var proposees by mutableStateOf(listOf<String>())
    /** Installation à reprendre au retour des réglages d'Android. */
    private var aReprendre: List<String>? = null

    private val demandeNotifs = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) reglerNotifs(false) }

    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        Notifs.canaux(this)
        Verification.programmer(this)
        Hub.relire(this)
        notifs = Hub.prefs(this).getBoolean("notifs", true)
        if (notifs && Build.VERSION.SDK_INT >= 33 && !Notifs.autorise(this)) demandeNotifs.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (etat == null) suivre(intent)

        setContent {
            HubTheme {
                Box(Modifier.fillMaxSize()) {
                    if (edition) BackHandler { edition = false }
                    Accueil(
                        Hub.etats, Hub.favoris, edition, { edition = it },
                        surApp = ::toucher,
                        surFavori = { Hub.basculer(this@MainActivity, it.id) },
                        surDetail = { proposer(aMettreAJour()) },
                        surToutInstaller = { installer(aMettreAJour()) },
                        surReglages = { vue = Vue.REGLAGES },
                        surVerifier = { verifier(true) },
                        recherche = Hub.verifie,
                    )
                    Panneau(vue == Vue.MAJ, ::fermer) {
                        val lignes = Maj.lignes.ifEmpty {
                            proposees.mapNotNull { id -> Hub.etats.find { it.app.id == id } }.map { Ligne(it.app, it.derniere ?: "", it.note) }
                        }
                        PanneauMaj(lignes, Maj.enCours, { installer(listOf(it.id)) }, { installer(proposees) }, { Maj.confirmer(this@MainActivity) }, ::fermer)
                    }
                    Panneau(vue == Vue.REGLAGES, ::fermer) {
                        PanneauReglages(
                            BuildConfig.VERSION_NAME,
                            if (Hub.verifieLe == 0L) "Pas encore vérifié" else "Vérifié " + DateUtils.getRelativeTimeSpanString(Hub.verifieLe, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().replaceFirstChar { it.lowercase() },
                            Hub.verifie, notifs, autorise, { verifier(true) },
                            { oui ->
                                reglerNotifs(oui)
                                if (oui && Build.VERSION.SDK_INT >= 33 && !Notifs.autorise(this@MainActivity)) demandeNotifs.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            { Maj.demanderAutorisation(this@MainActivity) },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); suivre(i) }

    /** Ouverture depuis une notification. */
    private fun suivre(i: Intent?) {
        if (i?.getBooleanExtra("maj", false) != true) return
        Hub.relire(this)
        if (Maj.enCours) vue = Vue.MAJ else aMettreAJour().let { if (it.isNotEmpty()) proposer(it) }
    }

    override fun onResume() {
        super.onResume()
        Maj.visible = true
        Hub.relire(this)
        autorise = Maj.autorise(this)
        Notifs.effacerNouveau(this)
        aReprendre?.let { r -> aReprendre = null; if (autorise) installer(r) }
        // Une appli ajoutée par une mise à jour de Koalahub n'a pas encore de version connue : on vérifie sans attendre
        val inconnue = Hub.etats.any { it.app.apk != null && it.derniere == null }
        if (inconnue || System.currentTimeMillis() - Hub.verifieLe > 10 * 60_000) verifier(false)
    }

    override fun onPause() { Maj.visible = false; super.onPause() }

    private fun aMettreAJour() = Hub.etats.filter { it.aMettreAJour }.map { it.app.id }

    private fun fermer() { vue = null; Maj.vider() }

    private fun proposer(ids: List<String>) {
        Maj.vider()
        proposees = ids
        vue = Vue.MAJ
    }

    private fun toucher(e: Etat) {
        if (!e.presente) {
            if (e.derniere != null) proposer(listOf(e.app.id)) else chercherPuisProposer(e.app)
        } else if (!Hub.ouvrir(this, e.app)) dire("${e.app.nom} ne peut pas s'ouvrir")
    }

    private fun installer(ids: List<String>) {
        if (Maj.enCours) { vue = Vue.MAJ; return }
        if (!Maj.autorise(this)) {
            aReprendre = ids
            dire("Autorise Koalahub à installer des applis, puis reviens")
            Maj.demanderAutorisation(this)
            return
        }
        proposees = ids
        Maj.lancer(this, ids.mapNotNull { id -> Hub.etats.find { it.app.id == id } })
        vue = Vue.MAJ
    }

    /** Version pas encore connue : on la cherche, puis on propose l'installation sans que Thomas ait à retoucher. */
    private fun chercherPuisProposer(app: App) {
        dire("Recherche de ${app.nom}…")
        lifecycleScope.launch {
            while (Hub.verifie) delay(200)
            fun connue() = Hub.etats.find { it.app.id == app.id }?.derniere != null
            if (!connue()) Hub.verifier(this@MainActivity)
            if (connue()) proposer(listOf(app.id)) else dire("${app.nom} introuvable, regarde ta connexion")
        }
    }

    private fun verifier(dire: Boolean) {
        lifecycleScope.launch {
            val ok = Hub.verifier(this@MainActivity)
            if (!dire) return@launch
            if (!ok) dire("Impossible de vérifier, regarde ta connexion")
            else aMettreAJour().let { if (it.isEmpty()) dire("Tout est à jour") else proposer(it) }
        }
    }

    private fun reglerNotifs(oui: Boolean) { notifs = oui; Hub.prefs(this).edit().putBoolean("notifs", oui).apply() }

    private fun dire(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
}

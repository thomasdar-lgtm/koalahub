package com.koala.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-w360dp-h780dp-xxhdpi")
class EcransTest {
    @get:Rule val r = createComposeRule()
    private val vieilles = setOf("koalacolis", "koalabel", "koalatv")
    private val absentes = setOf("koalants")
    private val etats = (Catalogue.applis + Catalogue.hub).map { a ->
        Etat(a, if (a.paquet == null || a.id in absentes) null else if (a.id in vieilles) "1.0.0" else "2.0", "2.0", "v2.0", "Avancement des colis lisible par Koalanotes")
    }
    private fun photo(nom: String) { r.waitForIdle(); r.onRoot().captureRoboImage("build/captures/$nom.png") }

    private var favoris by mutableStateOf(listOf<String>())
    private var edition by mutableStateOf(false)
    private var touchee: String? = null
    @Composable private fun accueil() = Accueil(etats, favoris, edition, { edition = it }, { touchee = it.app.id }, { a -> favoris = if (a.id in favoris) favoris - a.id else favoris + a.id }, {}, {}, {})

    @Test fun boutonRecherche() {
        var cherche = 0
        r.setContent { HubTheme { Accueil(etats, favoris, false, {}, {}, {}, {}, {}, {}, { cherche++ }) } }
        r.onNodeWithContentDescription("Rechercher les mises à jour").performClick()
        assertEquals(1, cherche)
        photo("0-bouton-recherche")
    }
    @Test fun premierLancement() { r.setContent { HubTheme { accueil() } }; photo("1-premier-lancement") }
    @Test fun avecFavoris() { favoris = listOf("koalagenda", "pokoalashop", "koalacolis", "koalanotes"); r.setContent { HubTheme { accueil() } }; photo("2-accueil") }
    @Test fun troisFavoris() { favoris = listOf("kbg", "koalatv", "koalants"); r.setContent { HubTheme { accueil() } }; photo("3-trois-favoris") }
    @Test fun policeAgrandie() {
        favoris = listOf("koalagenda", "pokoalashop"); org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        r.setContent { HubTheme { accueil() } }; photo("4-police-agrandie")
    }

    @Test fun ajouterEtEnlever() {
        r.setContent { HubTheme { accueil() } }
        r.onNodeWithContentDescription("Ouvrir KBG").performTouchInput { longClick() }
        assertTrue(edition)
        r.onNodeWithContentDescription("Ajouter KBG aux favoris").performClick()
        r.onNodeWithContentDescription("Ajouter Koalair aux favoris").performScrollTo().performClick()
        assertEquals(listOf("kbg", "koalair"), favoris)
        photo("5-modifier")
        r.onNodeWithContentDescription("Enlever KBG des favoris").performScrollTo().performClick()
        assertEquals(listOf("koalair"), favoris)
        r.onNodeWithText("Terminé").performClick()
        r.onNodeWithContentDescription("Ouvrir Koalair").performClick()
        assertEquals("koalair", touchee)
    }

    private fun panneau(nom: String, lignes: List<Ligne>, enCours: Boolean) {
        favoris = listOf("koalagenda", "pokoalashop")
        r.setContent { HubTheme { Box(Modifier.fillMaxSize()) { accueil(); Panneau(true, {}) { PanneauMaj(lignes, enCours, {}, {}, {}, {}) } } } }
        photo(nom)
    }
    private fun l(id: String, e: Etape?, p: Float = 0f, m: String = "") = Ligne(Catalogue.par(id)!!, "1.22.0", "Avancement des colis lisible par Koalanotes", e, p, m)
    @Test fun proposition() = panneau("6-proposition", listOf(l("koalacolis", null), l("koalabel", null), l("koalatv", null)), false)
    @Test fun enCours() = panneau("7-en-cours", listOf(l("koalacolis", Etape.FINI), l("koalabel", Etape.CONFIRMER), l("koalatv", Etape.TELECHARGE, .62f), l("kbg", Etape.ERREUR, m = "Téléchargement impossible")), true)
    @Test fun reglages() {
        r.setContent { HubTheme { Box(Modifier.fillMaxSize()) { accueil(); Panneau(true, {}) { PanneauReglages("1.0.0", "Vérifié il y a 5 minutes", false, true, false, {}, {}, {}) } } } }
        photo("8-reglages")
    }

    @Test fun secours() {
        assertTrue(Maj.secours(android.content.pm.PackageInstaller.STATUS_FAILURE)); assertTrue(Maj.secours(android.content.pm.PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertFalse(Maj.secours(android.content.pm.PackageInstaller.STATUS_SUCCESS)); assertFalse(Maj.secours(android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED))
    }

    @Test fun versions() {
        assertTrue(Versions.plusRecente("1.22.0", "1.9.9")); assertFalse(Versions.plusRecente("2.51", "2.51")); assertFalse(Versions.plusRecente("1.0", "1.0.1"))
        assertEquals("1.0.0", Versions.numero("apk-1.0.0")); assertEquals("2.51", Versions.numero("v2.51"))
        assertEquals("Avancement des colis", Versions.nettoyer("1.22.0 : avancement des colis\n\nCo-Authored-By: x"))
        assertEquals("Logo de Thomas (icône + appli)", Versions.nettoyer("Koalants 1.3.1 : logo de Thomas (icône + appli)"))
        assertEquals("Corrige la synchro", Versions.nettoyer("Corrige la synchro"))
    }
}

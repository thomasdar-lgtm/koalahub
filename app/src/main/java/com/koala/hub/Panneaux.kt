package com.koala.hub

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Panneau qui monte du bas de l'écran. */
@Composable
fun BoxScope.Panneau(ouvert: Boolean, fermer: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    if (ouvert) BackHandler(onBack = fermer)
    AnimatedVisibility(ouvert, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Nuit.copy(alpha = .8f)).clickable(remember { MutableInteractionSource() }, null, onClick = fermer))
    }
    AnimatedVisibility(ouvert, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        val forme = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        Column(
            Modifier.fillMaxWidth().clip(forme).background(Carte).border(1.dp, Trait, forme)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .navigationBarsPadding().padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 18.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 4.dp).clip(CircleShape).background(Color(0xFF3B4F85)))
            Spacer(Modifier.height(16.dp))
            contenu()
        }
    }
}

@Composable
fun PanneauMaj(lignes: List<Ligne>, enCours: Boolean, surUne: (App) -> Unit, surTout: () -> Unit, surConfirmer: () -> Unit, surFermer: () -> Unit) {
    val commence = lignes.any { it.etape != null }
    val reussies = lignes.count { it.etape == Etape.FINI }
    Text(
        when {
            commence && !enCours && reussies == lignes.size -> "C'est à jour"
            commence && !enCours -> "Terminé"
            commence -> "Installation"
            lignes.size == 1 -> "1 mise à jour"
            else -> "${lignes.size} mises à jour"
        },
        fontSize = 23.sp, fontWeight = FontWeight.Black,
    )
    Column(Modifier.padding(top = 4.dp).heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
        lignes.forEachIndexed { i, l ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF253661)))
            LigneMaj(l, seule = lignes.size == 1, surUne, surConfirmer)
        }
    }
    Spacer(Modifier.height(12.dp))
    if (!commence) Bouton(if (lignes.size == 1) "Installer" else "Tout installer", Modifier.fillMaxWidth(), taille = 17.sp, hauteur = 56.dp, action = surTout)
    else Bouton(if (enCours) "Continuer en arrière-plan" else "Fermer", Modifier.fillMaxWidth(), taille = 17.sp, hauteur = 56.dp, action = surFermer)
}

@Composable
private fun LigneMaj(l: Ligne, seule: Boolean, surUne: (App) -> Unit, surConfirmer: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(l.app.logo), null, Modifier.size(56.dp).clip(RoundedCornerShape(17.dp)).background(Nuit), contentScale = ContentScale.Crop)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.app.nom, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(l.version, Modifier.padding(start = 8.dp), color = Sourd, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (l.note.isNotEmpty()) Text(l.note, Modifier.padding(top = 2.dp), color = Doux, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (l.etape != null) {
                val avance by animateFloatAsState(
                    when (l.etape) { Etape.TELECHARGE -> l.avance * .85f; Etape.INSTALLE, Etape.CONFIRMER -> .92f; Etape.FINI -> 1f; else -> 0f }, label = "avance",
                )
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0xFF253661))) {
                    Box(Modifier.fillMaxWidth(avance).height(5.dp).clip(CircleShape).background(Jaune))
                }
                val souci = l.etape == Etape.ERREUR || l.etape == Etape.ANNULE
                Text(
                    when (l.etape) {
                        Etape.ATTENTE -> "En attente"
                        Etape.TELECHARGE -> "Téléchargement ${(l.avance * 100).toInt()} %"
                        Etape.INSTALLE -> "Installation"
                        Etape.CONFIRMER -> "Android attend ta confirmation"
                        Etape.FINI -> "Installée"
                        Etape.ANNULE -> "Annulée"
                        Etape.ERREUR -> l.message
                    },
                    Modifier.padding(top = 5.dp), color = if (souci) Rouge else if (l.etape == Etape.ATTENTE) Sourd else Jaune, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        if (l.etape == null && !seule) { Spacer(Modifier.width(10.dp)); Bouton("Installer", fond = Color(0xFF253661), encre = Color.White, taille = 13.sp) { surUne(l.app) } }
        if (l.etape == Etape.CONFIRMER) { Spacer(Modifier.width(10.dp)); Bouton("Confirmer", taille = 13.sp, action = surConfirmer) }
    }
}

@Composable
fun PanneauReglages(version: String, verifieLe: String, verifie: Boolean, notifs: Boolean, autorise: Boolean, surVerifier: () -> Unit, surNotifs: (Boolean) -> Unit, surAutoriser: () -> Unit) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("Réglages", Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Black)
        Text("Koalahub $version", color = Sourd, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(8.dp))
    Reglage("Me prévenir des mises à jour", "Une seule notification pour toutes les applis") {
        Switch(notifs, surNotifs, colors = SwitchDefaults.colors(checkedTrackColor = Jaune, checkedThumbColor = Nuit, uncheckedTrackColor = Nuit, uncheckedBorderColor = Trait, uncheckedThumbColor = Sourd))
    }
    if (!autorise) Reglage("Autoriser les installations", "Android le demande une seule fois") { Bouton("Autoriser", fond = Color(0xFF253661), encre = Color.White, taille = 13.sp, action = surAutoriser) }
    Text(verifieLe, Modifier.padding(top = 10.dp, bottom = 10.dp), color = Sourd, fontSize = 13.sp)
    Bouton(if (verifie) "Recherche en cours…" else "Rechercher les mises à jour", Modifier.fillMaxWidth(), taille = 16.sp, hauteur = 56.dp, action = surVerifier)
}

@Composable
private fun Reglage(titre: String, detail: String, fin: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(titre, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(detail, Modifier.padding(top = 2.dp), color = Sourd, fontSize = 13.sp)
        }
        fin()
    }
}

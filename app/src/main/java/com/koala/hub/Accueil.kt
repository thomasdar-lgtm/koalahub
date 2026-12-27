package com.koala.hub

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.getValue

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Gris = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun Accueil(
    etats: List<Etat>,
    favoris: List<String>,
    edition: Boolean,
    surEdition: (Boolean) -> Unit,
    surApp: (Etat) -> Unit,
    surFavori: (App) -> Unit,
    surDetail: () -> Unit,
    surToutInstaller: () -> Unit,
    surReglages: () -> Unit,
    surVerifier: () -> Unit = {},
    recherche: Boolean = false,
) {
    val maj = etats.filter { it.aMettreAJour }
    val grille = etats.filter { it.app.id != Catalogue.hub.id }
    val choisis = favoris.mapNotNull { id -> grille.find { it.app.id == id } }
    val autres = grille.filter { it.app.id !in favoris }

    Box(Modifier.fillMaxSize().fondHub()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo_koalahub), null, Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Trait, RoundedCornerShape(14.dp)))
                Spacer(Modifier.width(10.dp))
                Text(buildAnnotatedString { append("Koala"); withStyle(SpanStyle(color = Jaune)) { append("hub") } }, Modifier.weight(1f), maxLines = 1, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = (-.6).sp)
                if (edition) Bouton("Terminé") { surEdition(false) }
                else {
                    val tour = rememberInfiniteTransition(label = "recherche")
                    val angle by tour.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "angle")
                    Box(Modifier.appui(14.dp) { if (!recherche) surVerifier() }.background(Carte).border(1.dp, Trait, RoundedCornerShape(14.dp)).size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_actualiser), if (recherche) "Recherche en cours" else "Rechercher les mises à jour", Modifier.size(21.dp).rotate(if (recherche) angle else 0f), tint = if (recherche) Jaune else Doux)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                if (!edition) Box(Modifier.appui(14.dp) { surReglages() }.background(Carte).border(1.dp, Trait, RoundedCornerShape(14.dp)).size(44.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_reglages), "Réglages", Modifier.size(21.dp), tint = Doux)
                }
            }

            Column(Modifier.animateContentSize()) {
                if (edition) Consigne() else if (maj.isNotEmpty()) BandeauMaj(maj, surDetail, surToutInstaller)
            }

            Titre("Favoris", if (edition || choisis.isEmpty()) null else "Modifier") { surEdition(true) }
            if (choisis.isEmpty()) Pointilles("Choisis tes favoris", Modifier.fillMaxWidth().height(96.dp)) { surEdition(true) }
            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                choisis.chunked(2).forEach { rang ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rang.forEach { e -> Favori(e, edition, Modifier.weight(1f), { surEdition(true) }) { if (edition) surFavori(e.app) else surApp(e) } }
                        if (rang.size == 1) {
                            if (edition) Spacer(Modifier.weight(1f)) else Pointilles("Ajouter", Modifier.weight(1f).height(130.dp)) { surEdition(true) }
                        }
                    }
                }
            }

            if (autres.isNotEmpty()) Titre(if (choisis.isEmpty()) "Toutes mes applis" else "Les autres")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                autres.chunked(5).forEach { rang ->
                    Row {
                        rang.forEach { e -> Petite(e, edition, Modifier.weight(1f), { surEdition(true) }) { if (edition) surFavori(e.app) else surApp(e) } }
                        repeat(5 - rang.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Titre(texte: String, lien: String? = null, action: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texte, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Black)
        if (lien != null) Box(Modifier.appui(12.dp, action = action).height(48.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(lien, color = Jaune, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Consigne() {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(Carte).border(1.dp, Trait, RoundedCornerShape(19.dp)).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_etoile), null, Modifier.size(22.dp), tint = Jaune)
        Spacer(Modifier.width(12.dp))
        Text("Touche une appli pour l'ajouter à tes favoris ou l'en enlever", color = Doux, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BandeauMaj(maj: List<Etat>, surDetail: () -> Unit, surTout: () -> Unit) {
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().appui(19.dp) { surDetail() }.background(Jaune).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.padding(start = 2.dp), horizontalArrangement = Arrangement.spacedBy((-13).dp)) {
            maj.take(if (LocalDensity.current.fontScale > 1.15f) 2 else 3).forEach { e ->
                Image(painterResource(e.app.logo), null, Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Jaune).padding(2.dp).clip(RoundedCornerShape(10.dp)).background(Nuit), contentScale = ContentScale.Crop)
            }
        }
        Text(if (maj.size == 1) "1 mise\nà jour" else "${maj.size} mises\nà jour", Modifier.weight(1f).padding(start = 9.dp), color = Nuit, fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black)
        Bouton(if (maj.size == 1) "Installer" else "Tout installer", fond = Nuit, encre = Color.White, taille = 13.sp, action = surTout)
    }
}

@Composable
private fun Pointilles(texte: String, modifier: Modifier, action: () -> Unit) {
    Column(
        modifier.appui(22.dp, action = action).drawBehind {
            val t = 1.5.dp.toPx()
            drawRoundRect(Trait, androidx.compose.ui.geometry.Offset(t / 2, t / 2), androidx.compose.ui.geometry.Size(size.width - t, size.height - t), CornerRadius(22.dp.toPx()), Stroke(t, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
        },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(24.dp), tint = Jaune)
        Spacer(Modifier.height(6.dp))
        Text(texte, color = Doux, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Etoile(active: Boolean, taille: Int, modifier: Modifier) {
    Box(modifier.size(taille.dp).clip(CircleShape).background(if (active) Jaune else Carte).border(1.5.dp, if (active) Jaune else Color(0xFF6F83B5), CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(if (active) R.drawable.ic_etoile_pleine else R.drawable.ic_etoile), null, Modifier.size((taille * .55f).dp), tint = if (active) Nuit else Doux)
    }
}

private fun libelle(e: Etat, edition: Boolean, favori: Boolean) = when {
    edition -> if (favori) "Enlever ${e.app.nom} des favoris" else "Ajouter ${e.app.nom} aux favoris"
    !e.presente -> "Installer ${e.app.nom}"
    e.aMettreAJour -> "Ouvrir ${e.app.nom}, mise à jour disponible"
    else -> "Ouvrir ${e.app.nom}"
}

@Composable
private fun Favori(e: Etat, edition: Boolean, modifier: Modifier, long: () -> Unit, action: () -> Unit) {
    val forme = RoundedCornerShape(22.dp)
    Box(modifier.semantics { contentDescription = libelle(e, edition, true) }.appui(22.dp, long, action).height(130.dp).background(Carte)) {
        Image(
            painterResource(e.app.logo), null,
            Modifier.fillMaxSize().alpha(if (e.presente) 1f else .45f).drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, .45f to Color.Transparent, .9f to Nuit.copy(alpha = .95f), 1f to Nuit))
            },
            alignment = BiasAlignment(0f, -.56f), contentScale = ContentScale.Crop, colorFilter = if (e.presente) null else Gris,
        )
        Box(Modifier.fillMaxSize().border(1.dp, Trait, forme))
        Text(e.app.nom, Modifier.align(Alignment.BottomStart).padding(start = 13.dp, end = 8.dp, bottom = 10.dp), fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (edition) Etoile(true, 32, Modifier.align(Alignment.TopEnd).padding(9.dp))
        else if (e.aMettreAJour) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp).clip(CircleShape).background(Nuit.copy(alpha = .7f)).padding(4.5.dp).clip(CircleShape).background(Jaune))
    }
}

/** Même taille pour tous : 11 sp, réduite pour que le nom le plus long tienne sous son icône. */
private val plusLong = Catalogue.applis.maxOf { it.nom.length }

@Composable
private fun tailleNom(): TextUnit {
    val colonne = (LocalConfiguration.current.screenWidthDp - 32) / 5f
    val maxi = with(LocalDensity.current) { (colonne * 1.66f / plusLong).dp.toSp() }
    return if (maxi < 11.sp) maxi else 11.sp
}

@Composable
private fun Petite(e: Etat, edition: Boolean, modifier: Modifier, long: () -> Unit, action: () -> Unit) {
    Column(modifier.semantics { contentDescription = libelle(e, edition, false) }.appui(14.dp, long, action).padding(top = 7.dp, bottom = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Image(
                painterResource(e.app.logo), null,
                Modifier.size(54.dp).clip(RoundedCornerShape(17.dp)).alpha(if (e.presente) 1f else .4f).border(1.dp, Trait, RoundedCornerShape(17.dp)),
                contentScale = ContentScale.Crop, colorFilter = if (e.presente) null else Gris,
            )
            if (edition) Etoile(false, 25, Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp))
            else if (!e.presente) Box(Modifier.align(Alignment.Center).size(28.dp).clip(CircleShape).background(Nuit.copy(alpha = .8f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_maj), null, Modifier.size(16.dp), tint = Color.White)
            } else if (e.aMettreAJour) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(15.dp).clip(CircleShape).background(Nuit).padding(2.5.dp).clip(CircleShape).background(Jaune))
        }
        Text(e.app.nom, Modifier.padding(top = 5.dp), color = if (e.presente) Doux else Sourd, fontSize = tailleNom(), fontWeight = FontWeight.Bold, letterSpacing = (-.25).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

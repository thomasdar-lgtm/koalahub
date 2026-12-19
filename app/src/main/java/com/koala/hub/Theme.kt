package com.koala.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Nuit = Color(0xFF00071A)
val Carte = Color(0xFF101C38)
val Trait = Color(0xFF2C4179)
val Jaune = Color(0xFFFFD23F)
val Doux = Color(0xFFC9D3EA)
val Sourd = Color(0xFF93A2C6)
val Rouge = Color(0xFFFF8A80)

val Raleway = FontFamily(
    Font(R.font.raleway_medium, FontWeight.Normal),
    Font(R.font.raleway_bold, FontWeight.Bold),
    Font(R.font.raleway_black, FontWeight.Black),
)

@Composable
fun HubTheme(contenu: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Jaune, onPrimary = Nuit, background = Nuit, surface = Nuit)) {
        // « lnum » : chiffres alignés de Raleway
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Raleway, color = Color.White, fontFeatureSettings = "lnum")) { contenu() }
    }
}

/** Fond bleu nuit avec deux lueurs. */
fun Modifier.fondHub() = background(Nuit).drawBehind {
    drawRect(Brush.radialGradient(listOf(Color(0xFF17398A), Color.Transparent), Offset(size.width * .85f, -size.width * .1f), size.width * .95f))
    drawRect(Brush.radialGradient(listOf(Color(0xFF0D2358), Color.Transparent), Offset(0f, size.height), size.width * .8f))
}

/** Appui avec un léger enfoncement. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.appui(forme: Dp, long: (() -> Unit)? = null, action: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    val presse by source.collectIsPressedAsState()
    val echelle by animateFloatAsState(if (presse) .95f else 1f, label = "appui")
    graphicsLayer { scaleX = echelle; scaleY = echelle }
        .clip(RoundedCornerShape(forme))
        .combinedClickable(source, null, role = Role.Button, onLongClick = long, onClick = action)
}

@Composable
fun Bouton(texte: String, modifier: Modifier = Modifier, fond: Color = Jaune, encre: Color = Nuit, taille: TextUnit = 14.sp, hauteur: Dp = 44.dp, action: () -> Unit) {
    Box(modifier.appui(14.dp, action = action).background(fond).heightIn(min = hauteur).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(texte, color = encre, fontSize = taille, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

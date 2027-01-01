package com.koala.hub

/**
 * Une appli de la famille.
 * - [paquet] : appli Android, mise à jour depuis la dernière publication de son dépôt ([apk]).
 * - [web] : version web ; utilisée seule (PWA), ou quand l'appli Android n'est pas installée.
 * - [fichierVersion] : fichier « numéro version » de la publication, quand la version diffère de celle du dépôt.
 */
data class App(
    val id: String,
    val nom: String,
    val logo: Int,
    val depot: String,
    val paquet: String? = null,
    val apk: String? = null,
    val web: String? = null,
    val fichierVersion: String? = null,
)

private const val PAGES = "https://thomasdar-lgtm.github.io"

object Catalogue {
    /** Koalahub lui-même : jamais affiché dans la grille, toujours mis à jour en dernier. */
    val hub = App("koalahub", "Koalahub", R.drawable.logo_koalahub, "koalahub", BuildConfig.APPLICATION_ID, "Koalahub.apk")

    val applis = listOf(
        App("koalagenda", "Koalagenda", R.drawable.logo_koalagenda, "koalagenda", "com.koala.koalagenda", "Koalagenda.apk"),
        App("kbg", "KBG", R.drawable.logo_kbg, "koala-budget-gestion", "com.koala.kbg", "KBG.apk"),
        App("koalanotes", "Koalanotes", R.drawable.logo_koalanotes, "koalanotes", "com.koala.koalanotes", "Koalanotes.apk"),
        App("koalacartes", "KoalaCartes", R.drawable.logo_koalacartes, "koalacartes", "com.koala.cartes", "KoalaCartes.apk"),
        App("pokoala", "PoKoala", R.drawable.logo_pokoala, "Pokoala", web = "$PAGES/Pokoala/pokoala_mobile.html"),
        App("pokoalashop", "PoKoalaShop", R.drawable.logo_pokoalashop, "PokoalaShop", web = "$PAGES/PokoalaShop/index.html"),
        App("koalabel", "KoaLabel", R.drawable.logo_koalabel, "koalabel", "com.koala.label", "KoaLabel.apk"),
        App("koalacolis", "Koalacolis", R.drawable.logo_koalacolis, "koalacolis", "com.koala.colis", "Koalacolis.apk"),
        App("foodoala", "Foodoala", R.drawable.logo_foodoala, "Foodoala", web = "$PAGES/Foodoala/"),
        App("vinoala", "Vinoala", R.drawable.logo_vinoala, "vinoala", "com.koala.vinoala", "Vinoala.apk"),
        App("koalair", "Koalair", R.drawable.logo_koalair, "koalair", "com.koala.air", "Koalair.apk"),
        App("koalatv", "KoalaTV", R.drawable.logo_koalatv, "koalatv", "com.koala.tv", "KoalaTV.apk"),
        App("koalarcade", "Koalarcade", R.drawable.logo_koalarcade, "koalarcade", "com.koala.arcade", "Koalarcade.apk", "$PAGES/koalarcade/"),
        App("koalants", "Koalants", R.drawable.logo_koalants, "koalants", "com.koala.ants", "Koalants.apk"),
        App("koaladocs", "Koaladocs", R.drawable.logo_koaladocs, "koaladocs", "com.koala.docs", "Koaladocs.apk"),
        App("koalaclean", "Koalaclean", R.drawable.logo_koalaclean, "koalaclean", "com.koala.clean", "Koalaclean.apk"),
        App("koalapage", "Koalapage", R.drawable.logo_koalapage, "koalapage", "com.koala.page", "Koalapage.apk"),
        App("koalastudio", "Koalastudio", R.drawable.logo_koalastudio, "koalastudio", "com.koala.studio", "Koalastudio.apk"),
        App("koalazap", "Koalazap", R.drawable.logo_koalazap, "koalazap", "com.koala.zap", "Koalazap.apk"),
        App("koalaplan", "Koalaplan", R.drawable.logo_koalaplan, "koalaplan", "com.koala.koalaplan", "Koalaplan.apk"),
        App("koalabri", "Koalabri", R.drawable.logo_koalabri, "koalabri", "com.koala.abri", "Koalabri.apk"),
        // jeu : se met à jour tout seul, pas de publication à installer
        App("koalande", "Koalande", R.drawable.logo_koalande, "koalande", "com.koala.barthes"),
        App("koalaquarium", "Koalaquarium", R.drawable.logo_koalaquarium, "koalaquarium", "com.koala.quarium", "Koalaquarium.apk", fichierVersion = "Koalaquarium.txt"),
        App("palworld", "Palworld", R.drawable.logo_palworld, "guide-palworld", web = "$PAGES/guide-palworld/"),
        App("koackpit", "Koackpit", R.drawable.logo_koackpit, "koackpit", "com.koala.koackpit.phone", "KoackpitTelephone.apk", fichierVersion = "KoackpitTelephone.txt"),
    )

    val suivies = applis.filter { it.paquet != null } + hub
    fun par(id: String) = suivies.find { it.id == id } ?: applis.find { it.id == id }
}

/** État d'une appli sur ce téléphone. */
data class Etat(
    val app: App,
    val installee: String? = null,
    val derniere: String? = null,
    val etiquette: String? = null,
    val note: String = "",
) {
    val presente get() = installee != null || app.web != null
    val aMettreAJour get() = installee != null && derniere != null && Versions.plusRecente(derniere, installee)
}

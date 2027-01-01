# Koalahub — reprise
- APK Android (Kotlin/Compose), S25 de Thomas uniquement. Réponses en français, courtes ; maquette à valider avant tout changement visuel.
- Ajouter une appli : une ligne dans `Catalogue.kt` + son logo `drawable-nodpi/logo_<id>.webp` (480 px).
- Versions lues sur la redirection `releases/latest` (pas de quota d'API). Koackpit = appli du téléphone, version lue dans `KoackpitTelephone.txt`.
- Installation par l'installateur normal d'Android (`Maj.classique`), une confirmation par appli à chaque fois. Ne PAS remettre l'installation silencieuse (session PackageInstaller, UPDATE_PACKAGES_WITHOUT_USER_ACTION) : Play Protect classe alors Koalahub comme appli malveillante (déc. 2026).
- Play Protect a classé Koalahub (seul) comme malveillant : chaque nouvelle version de Koalahub oblige Thomas à désactiver Play Protect le temps de l'installer. Thomas a choisi de garder Koalahub tel quel (déc. 2026) : regrouper les modifications pour publier le moins de versions possible.
- À chaque version : monter `versionCode` et `versionName` ; un push sur `main` compile et publie. Comptes rendus et captures : branche `build-logs`.
- `essai/` + workflow « Essai » : vrai essai d'installation sur un téléphone virtuel, à lancer à la main (branche `essai-logs`).
- Branche `koalande` : ajout du jeu Koalande (logo + ligne du catalogue), à fusionner dans `main` avec la prochaine vraie version de Koalahub (pas de version rien que pour ça, à cause de Play Protect).
- Branche `koalaquarium` (contient déjà `koalande`) : ajout du jeu Koalaquarium, à fusionner dans `main` à la même occasion. `Koalaquarium.txt` = version de l'enveloppe Android seulement, le jeu se met à jour tout seul.

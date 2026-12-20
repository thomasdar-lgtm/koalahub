# Koalahub — reprise
- APK Android (Kotlin/Compose), S25 de Thomas uniquement. Réponses en français, courtes ; maquette à valider avant tout changement visuel.
- Ajouter une appli : une ligne dans `Catalogue.kt` + son logo `drawable-nodpi/logo_<id>.webp` (480 px).
- Versions lues sur la redirection `releases/latest` (pas de quota d'API). Koackpit = appli du téléphone, version lue dans `KoackpitTelephone.txt`.
- Installation silencieuse seulement si Koalahub est l'installateur précédent de l'appli : la 1re mise à jour de chacune demande une confirmation.
- Secours (`Maj.classique`) : si la méthode silencieuse échoue (INSTALL_FAILED_INTERNAL_ERROR vu sur un téléphone de Thomas qui n'a pas l'air d'être le S25), on ouvre l'installateur du téléphone, une confirmation par appli ; choix retenu dans la préférence `classique`.
- À chaque version : monter `versionCode` et `versionName` ; un push sur `main` compile et publie. Comptes rendus et captures : branche `build-logs`.
- `essai/` + workflow « Essai » : vrai essai d'installation sur un téléphone virtuel, à lancer à la main (branche `essai-logs`).

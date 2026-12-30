# Light : fiche projet

- App Android qui pilote des ampoules RGB Wi-Fi Tuya (ExtraStar GU10) en réseau local.
- Stack : Kotlin + Jetpack Compose, un seul module `app`, sans bibliothèque réseau.
- applicationId : `fr.camarade.light` ; version de test installable à côté : `fr.camarade.light.test` (buildType `preview`).
- Version : `versionCode` +1 à chaque APK distribué, `versionName` en semver.
- Signature : `preview` = clé debug de la machine. Distribution : à définir (variables `LIGHT_KEYSTORE`, `LIGHT_KEYSTORE_PASSWORD`, `LIGHT_KEY_ALIAS`, `LIGHT_KEY_PASSWORD`).
- Workflow GitHub Actions : à définir.
- Données : SharedPreferences `light`, chiffrées par le Keystore Android (identifiants Tuya, clés locales, dernières IP, noms, ambiances). Sauvegarde Android désactivée.
- Le cloud Tuya ne sert qu'à lire les clés locales ; tout le reste passe par TCP 6668, et par UDP 6666, 6667 et 7000 pour la découverte.
- Connexion : une coupure de moins de 12 s reste invisible et les réglages faits entre-temps sont renvoyés (`LampLink`) ; une ampoule n'accepte qu'une connexion, d'où le port local fixe qui chasse une ancienne connexion perdue ; une ampoule perdue est cherchée sur tout le sous-réseau, reconnue par sa clé (`Finder`) ; la dernière coupure, avec le code système, se lit par appui long sur l'ampoule.
- Design : plein écran sans défilement, dessiné derrière la caméra et la barre des gestes ; ampoules suspendues en verre coloré mat, sans texte (`Opal.kt`, `Lamps.kt`), panneau avec disque, luminosité verticale, nuancier en gélules (`Shades`) et ambiances en petits paysages (`Scenery.kt`) ; aucun halo, toutes les teintes passent par `matte()` ; logo en néon au lancement (`drawBulb`), police Inter. Pas de bouton Letterboxd.
- Couleurs affichées via `shown()` (palette adoucie) ; l'ampoule reçoit toujours la teinte et la saturation exactes.
- Une ambiance contient un réglage par ampoule, dans l'ordre de leurs numéros.
- Gemini : passe par Smart Life relié à Google Home ; rien dans l'app (Android AppFunctions était en aperçu limité fin 2026).

## Vérifier

- APK de test : `./gradlew :app:assemblePreview`
- Tests et captures (`app/build/screens`) : `./gradlew :app:testDebugUnitTest`
- Test du protocole : lancer `tools/fake_bulb.py` pour chaque version, puis les tests avec `LIGHT_FAKE_BULBS="3.3=17033,3.4=17034,3.5=17035"` (sans cette variable, ces tests sont ignorés).

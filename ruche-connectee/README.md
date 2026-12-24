# Ruche connectée

Une balance sous la ruche, lue au téléphone en Bluetooth, pour suivre le poids de la ruche
dans le temps et savoir ce qui se passe à l'intérieur : miellée, consommation des réserves, essaimage.

- `boitier/` : le programme Arduino du boîtier (`ruche_connect_e.ino`), son branchement et un diagnostic par USB.
- `appli/` : l'appli Android « Abeille », qui remplace l'ancienne appli App Inventor.

## Ce que fait l'appli

- Se reconnecte toute seule au dernier boîtier utilisé et lance une pesée.
- Affiche le poids, l'écart depuis la pesée précédente, l'humidité et la température.
- Garde l'historique des pesées (courbe et liste) ; une pesée ratée se supprime en la touchant, dans la liste ou sur la courbe.
- Tare : ce qui est sur la balance compte pour 0 kg. Le boîtier la garde après une coupure.
  Les pesées déjà faites ne sont pas modifiées.
- Historique rangé par boîtier : changer de boîtier n'efface rien.

## Comment l'appli parle au boîtier

Bluetooth classique, port série (SPP), module « ABEILLE » appairé dans les réglages du téléphone.
Dès qu'il est appairé, l'appli s'y connecte toute seule.

1. L'appli envoie `start` (peser) ou `zero` (balance vide : enregistrer le zéro dans le boîtier).
2. Le boîtier répond une ligne en 2 à 4 secondes : `41.20kg/58.45%/20.11°C`.

La ligne peut arriver en plusieurs morceaux, l'appli les recolle. Elle reconnaît chaque valeur à son
unité, et accepte `nan` pour un capteur en panne. Elle lit encore les lignes sans unités de l'ancien programme.

## Installer

Première fois, sur le téléphone (Android 8 minimum) :
https://github.com/cliqueur-fous/rucher-de-la-graviere/releases/latest/download/abeille.apk
Autoriser l'installation depuis cette source, puis ouvrir le fichier.

Ensuite l'appli se met à jour depuis elle-même : à l'ouverture, elle affiche « Nouvelle version » et
un bouton « Mettre à jour » (il faut Internet à ce moment-là). Les pesées sont gardées.

## Publier une mise à jour

1. Augmenter `versionCode` et `versionName` dans `appli/app/build.gradle.kts`, commit, push.
2. `appli/publier.sh "Ce qui change"` : tests, APK signé, publication GitHub.

L'ancienne appli App Inventor (`appinventor.ai_aurelienkurzawa.abeille`) peut rester installée
à côté ; elle peut être désinstallée une fois la nouvelle validée sur le boîtier.

## Développer

- JDK 17 ou plus, SDK Android (plateforme 37), Gradle via `./gradlew`.
- `local.properties` : `sdk.dir=` vers le SDK Android.
- `keystore.properties` (hors dépôt) : `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
  Sans ce fichier, la version release n'est pas signée. Il faut toujours la même clé pour
  qu'une mise à jour s'installe par-dessus sans perdre l'historique.
- Tests sur l'ordinateur : `./gradlew testDebugUnitTest` (lecture des lignes du boîtier,
  historique, formats, graduations de la courbe).
- Tests sur un téléphone ou un émulateur : `./gradlew connectedDebugAndroidTest`
  (stockage réel, parcours de l'écran avec captures).

Kotlin, Jetpack Compose (Material 3), aucune autre dépendance que AndroidX.

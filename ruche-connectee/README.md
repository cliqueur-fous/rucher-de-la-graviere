# Ruche connectée

Une balance sous la ruche, lue au téléphone en Bluetooth, pour suivre le poids de la ruche
dans le temps et savoir ce qui se passe à l'intérieur : miellée, consommation des réserves, essaimage.

- `boitier/` : le programme Arduino du boîtier (`ruche_connect_e.ino`) et son audit.
- `appli/` : l'appli Android « Abeille », qui remplace l'ancienne appli App Inventor.

## Ce que fait l'appli

- Se reconnecte toute seule au dernier boîtier utilisé et lance une pesée.
- Affiche le poids, l'écart depuis la pesée précédente, l'humidité et la température.
- Garde l'historique des pesées (courbe et liste) ; une pesée ratée se supprime d'un toucher.
- Remise à zéro : balance vide, la pesée devient le zéro et sera retirée de toutes les suivantes.
  Les pesées déjà faites ne sont pas modifiées.
- Historique et zéro rangés par boîtier : changer de boîtier n'efface rien.

## Comment l'appli parle au boîtier

Bluetooth classique, port série (SPP), module HC-06 appairé dans les réglages du téléphone (code 1234).

1. L'appli envoie `start`. Le boîtier lance une mesure dès qu'il reçoit n'importe quoi.
2. Le boîtier répond une ligne : `poids/température/humidité/` puis `\r\n`, par exemple `41.20/0.00/61.00/`.
3. Une pesée fait la moyenne de 1 000 lectures : environ 1 min 40 avec un HX711 à 10 mesures par seconde.
   L'appli attend jusqu'à 2 min 30 et la mesure peut être annulée.

La ligne peut arriver en plusieurs morceaux, l'appli les recolle. Elle accepte aussi la ligne
sans `/` final, les virgules décimales et `nan` pour un capteur en panne, ce qui la rend prête
pour un boîtier corrigé. Avec le programme actuel, la température arrive toujours à `0.00`
(voir l'audit) : l'appli affiche alors « Non transmise par le boîtier » plutôt que 0 °C.

## Installer

L'APK signé se construit avec `./gradlew assembleRelease` dans `appli/` et sort dans
`appli/app/build/outputs/apk/release/app-release.apk`. Sur le téléphone : autoriser
l'installation depuis cette source, ouvrir l'APK. Android 8 minimum.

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

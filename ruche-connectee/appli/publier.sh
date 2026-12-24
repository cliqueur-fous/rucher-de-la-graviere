#!/bin/bash
# Publie la version de app/build.gradle.kts : l'appli la propose à sa prochaine ouverture.
# Avant : augmenter versionCode et versionName, puis commit et push.
# Usage : ./publier.sh "Ce qui change, en une ou deux lignes"
set -euo pipefail
cd "$(dirname "$0")"
notes="${1:?Usage : ./publier.sh \"Ce qui change\"}"
code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
nom=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
[ -z "$(git status --porcelain .)" ] || { echo "Modifications non enregistrées : commit d'abord." >&2; exit 1; }
git fetch -q && [ -n "$(git branch -r --contains HEAD)" ] || { echo "Commit pas encore poussé." >&2; exit 1; }
[ -f keystore.properties ] || { echo "keystore.properties absent : l'APK ne serait pas signé." >&2; exit 1; }

./gradlew --console=plain -q testDebugUnitTest assembleRelease
sortie=app/build/outputs/publication
mkdir -p "$sortie"
cp app/build/outputs/apk/release/app-release.apk "$sortie/abeille.apk"
printf '%s\n%s\n%s\n' "$code" "$nom" "$notes" > "$sortie/abeille.txt"
gh release create "abeille-$nom" "$sortie/abeille.apk" "$sortie/abeille.txt" \
  --target "$(git rev-parse HEAD)" --title "Abeille $nom" --notes "$notes" --latest

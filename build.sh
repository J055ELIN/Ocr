#!/usr/bin/env bash
###############################################################################
# build.sh — Screenshot to PDF — Build signé (régime A, Gradle)
#
# Usage : bash build.sh [release|debug]
#
# Cette application suit la SOP MAÎTRESSE (§4.2) :
#   - swap 2 Go requis (déjà configuré côté toolchain)
#   - versionCode incrémenté à chaque publication
#   - signature release via signing.env (mode 600, jamais publié)
#   - contrôle APK locale après build (aapt2 + apksigner)
###############################################################################

set -euo pipefail

PROJECT_DIR="/home/user/ScreenshotToPDF"
BUILD_VARIANT="${1:-release}"

echo "=== Build Screenshot to PDF ==="
echo "Projet : $PROJECT_DIR"
echo "Variante : $BUILD_VARIANT"

cd "$PROJECT_DIR"

# Vérifier que le Gradle Wrapper existe
if [ ! -x "./gradlew" ]; then
    echo "ERREUR : gradlew manquant ou non exécutable"
    exit 1
fi

# Nettoyer les builds précédents (optionnel, commenter pour incrémental)
# ./gradlew clean

echo "--- Lancement du build Gradle ($BUILD_VARIANT) ---"
./gradlew assemble"$BUILD_VARIANT" --no-daemon

# Localiser l'APK produite
APK_PATH="app/build/outputs/apk/$BUILD_VARIANT/app-$BUILD_VARIANT.apk"
if [ ! -f "$APK_PATH" ]; then
    echo "ERREUR : APK introuvable à $APK_PATH"
    exit 1
fi

echo "--- APK construite : $APK_PATH ---"
ls -la "$APK_PATH"

# Contrôle de l'APK (SOP §6)
echo "--- Contrôle de l'APK ---"
if command -v aapt2 >/dev/null 2>&1; then
    aapt2 dump badging "$APK_PATH" | head -5
else
    echo "(aapt2 non disponible dans ce contrôle local — à faire sur la seedbox)"
fi

echo ""
echo "=== Build terminé ==="
echo "APK : $APK_PATH"
echo ""
echo "Prochaines étapes (SOP) :"
echo "  1. Créer signing.env (copier signing.env.template)"
echo "  2. Rebuild en release signé : bash build.sh release"
echo "  3. Générer update.json (voir update.json.template)"
echo "  4. Publier sur Filebrowser : bash publish_release.sh"
echo "  5. Sauvegarder sources + workspace (SOP §10)"

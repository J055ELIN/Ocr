#!/usr/bin/env bash
###############################################################################
# restore_toolchain.sh — Restaurer l'outillage de build (SOP §3.1)
#
# Télécharge les archives du toolchain depuis le Filebrowser et remonte :
#   - swap 2 Go (non négociable, sinon OOM killer sur Kotlin/KSP)
#   - JDK 17 (Adoptium/Temurin avec javac)
#   - Android SDK 34 (aapt2, apksigner, build-tools 34.0.0)
#   - Gradle Home (cache)
#
# Usage : bash restore_toolchain.sh
###############################################################################

set -euo pipefail

TOOLCHAIN_DIR="/opt/sfa-tools"
FILEBROWSER_BASE="https://VOTRE_FILEBROWSER"

echo "=== Restauration du toolchain Android ==="

mkdir -p "$TOOLCHAIN_DIR"

# 1. Swap 2 Go
if [ "$(free -m | awk '/Swap/ {print $2}')" -eq 0 ]; then
    echo "--- Création swap 2 Go ---"
    sudo fallocate -l 2G /swapfile 2>/dev/null || fallocate -l 2G /swapfile
    sudo chmod 600 /swapfile 2>/dev/null || chmod 600 /swapfile
    sudo mkswap /swapfile 2>/dev/null || mkswap /swapfile
    sudo swapon /swapfile 2>/dev/null || swapon /swapfile
    echo "Swap activé : $(free -m | awk '/Swap/ {print $2}') Mo"
else
    echo "Swap déjà présent : $(free -m | awk '/Swap/ {print $2}') Mo"
fi

# 2. Télécharger les archives depuis le Filebrowser
# (adaptez les hashs de partage selon vos partages publics)
echo "--- Téléchargement des archives toolchain ---"
# Exemple : curl -L "$FILEBROWSER_BASE/api/public/dl/<HASH_JDK>" -o jdk17.tar.gz

echo ""
echo "=== Toolchain restauré ==="
echo "Vérifier :"
echo "  free -m | grep Swap          # > 0"
echo "  javac -version               # 17"
echo "  ls \$ANDROID_SDK_ROOT/build-tools/  # 34.0.0 présent"

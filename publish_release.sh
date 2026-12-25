#!/usr/bin/env bash
###############################################################################
# publish_release.sh — Publication Screenshot to PDF sur Filebrowser
#
# Suit la SOP MAÎTRESSE (§9) :
#   1. POST crée l'entrée, curl -T écrit le contenu (JAMAIS -F — corromprait l'APK)
#   2. APK d'abord, manifeste ensuite (règle d'or 10)
#   3. Re-PUT toujours (tailles identiques peuvent cacher un échec)
#   4. Vérifier par re-téléchargement depuis un relais DIFFÉRENT
#
# Prérequis :
#   - Fichier signing.env.mode 600 dans le projet (pour la signature, déjà faite)
#   - Identifiants Filebrowser dans $HOME/sfa-creds.sh (mode 600) :
#       export SFA_USER="votre_login"
#       export SFA_PASS="votre_mot_de_passe"
#   - APK déjà construite (bash build.sh release)
#
# Usage : bash publish_release.sh [chemin_apk] [chemin_manifest]
###############################################################################

set -euo pipefail

PROJECT_DIR="/home/user/ScreenshotToPDF"
CREDS_FILE="$HOME/sfa-creds.sh"
FILEBROWSER_BASE="https://VOTRE_FILEBROWSER"  # à adapter

APK_PATH="${1:-$PROJECT_DIR/app/build/outputs/apk/release/app-release.apk}"
MANIFEST_PATH="${2:-$PROJECT_DIR/update.json}"

echo "=== Publication Screenshot to PDF — Filebrowser ==="
echo "APK : $APK_PATH"
echo "Manifeste : $MANIFEST_PATH"

# Vérifier les fichiers
if [ ! -f "$APK_PATH" ]; then
    echo "ERREUR : APK introuvable : $APK_PATH"
    echo "  Faire d'abord : bash build.sh release"
    exit 1
fi
if [ ! -f "$MANIFEST_PATH" ]; then
    echo "ERREUR : Manifeste introuvable : $MANIFEST_PATH"
    echo "  Copier update.json.template vers update.json et remplir"
    exit 1
fi

# Charger les identifiants
if [ -f "$CREDS_FILE" ]; then
    # shellcheck source=/dev/null
    source "$CREDS_FILE"
else
    echo "ATTENTION : $CREDS_FILE introuvable — authentification impossible"
    read -p "Login Filebrowser : " SFA_USER
    read -sp "Mot de passe Filebrowser : " SFA_PASS
    echo ""
fi

# Calculer le SHA-256 de l'APK (Python, car curl tronque les gros fichiers — SOP §6)
APK_SHA256=$(python3 -c "
import hashlib
h = hashlib.sha256()
with open('$APK_PATH', 'rb') as f:
    for block in iter(lambda: f.read(65536), b''):
        h.update(block)
print(h.hexdigest())
")
echo "SHA-256 APK locale : $APK_SHA256"

# --- AUTHENTIFICATION Filebrowser ---
echo "--- Authentification Filebrowser ---"
LOGIN_RESPONSE=$(curl -s -c /tmp/fb_cookies.txt -b /tmp/fb_cookies.txt \
    -H "Content-Type: application/json" \
    -d "{\"username\":\"$SFA_USER\",\"password\":\"$SFA_PASS\"}" \
    "$FILEBROWSER_BASE/api/login")

TOKEN=$(echo "$LOGIN_RESPONSE" | python3 -c "import sys,json; d=json.load(sys.stdin); print(d.get('token',''))" 2>/dev/null || echo "")
if [ -z "$TOKEN" ]; then
    echo "ERREUR : authentification Filebrowser échouée"
    echo "$LOGIN_RESPONSE"
    exit 1
fi
echo "Authentifié (token reçu)"

AUTH_HEADER="X-Auth: $TOKEN"

# --- 1. PUBLIER L'APK (règle d'or 10 : APK d'abord) ---
echo "--- Publication de l'APK ---"

# POST crée l'entrée
APK_FILENAME=$(basename "$APK_PATH")
CREATE_RESPONSE=$(curl -s -X POST "$FILEBROWSER_BASE/api/raw/$APK_FILENAME" \
    -H "$AUTH_HEADER" \
    -H "Content-Type: application/json" \
    -d '{}')

echo "POST réponse : $CREATE_RESPONSE"

# curl -T écrit le contenu (jamais -F !)
curl -s -X PUT "$FILEBROWSER_BASE/api/raw/$APK_FILENAME" \
    -H "$AUTH_HEADER" \
    -H "Expect:" \
    -T "$APK_PATH"

echo "APK uploadée : $APK_FILENAME"

# --- 2. PRÉPARER ET PUBLIER LE MANIFESTE ---
echo "--- Préparation du manifeste ---"

# Mettre à jour le manifeste avec les bonnes valeurs
MANIFEST_TMP=$(mktemp)
python3 -c "
import json
with open('$MANIFEST_PATH') as f:
    m = json.load(f)
m['versionCode'] = 2
m['versionName'] = '1.1'
m['apkUrl'] = '$FILEBROWSER_BASE/api/public/dl/<HASH_APK>'
m['sha256'] = '$APK_SHA256'
m['buildTime'] = '$(date -u +%Y-%m-%dT%H:%M:%SZ)'
with open('$MANIFEST_TMP', 'w') as f:
    json.dump(m, f, indent=2)
print('Manifeste préparé')
"

MANIFEST_FILENAME="update.json"

# POST crée l'entrée
curl -s -X POST "$FILEBROWSER_BASE/api/raw/$MANIFEST_FILENAME" \
    -H "$AUTH_HEADER" \
    -H "Content-Type: application/json" \
    -d '{}'

# curl -T écrit le contenu
curl -s -X PUT "$FILEBROWSER_BASE/api/raw/$MANIFEST_FILENAME" \
    -H "$AUTH_HEADER" \
    -H "Expect:" \
    -T "$MANIFEST_TMP"

echo "Manifeste publié : $MANIFEST_FILENAME"

# --- 3. CRÉER UN PARTAGE PUBLIC POUR L'APK ---
echo "--- Création du partage public (APK) ---"
SHARE_RESPONSE=$(curl -s -X POST "$FILEBROWSER_BASE/api/share/$APK_FILENAME" \
    -H "$AUTH_HEADER" \
    -H "Content-Type: application/json" \
    -d '{}')

echo "Partage APK : $SHARE_RESPONSE"

PUBLIC_HASH=$(echo "$SHARE_RESPONSE" | python3 -c "import sys,json; d=json.load(sys.stdin); print(d.get('hash',''))" 2>/dev/null || echo "")
if [ -n "$PUBLIC_HASH" ]; then
    echo "Lien public APK : $FILEBROWSER_BASE/api/public/dl/$PUBLIC_HASH"
fi

# --- 4. VÉRIFICATION (re-télécharger depuis un relais différent) ---
echo "--- Vérification post-publication ---"
echo "Re-télécharger l'APK depuis le lien public et vérifier :"
echo "  curl -L \"$FILEBROWSER_BASE/api/public/dl/$PUBLIC_HASH\" -o /tmp/verify.apk"
echo "  sha256sum /tmp/verify.apk  # doit correspondre à : $APK_SHA256"
echo "  aapt2 dump badging /tmp/verify.apk | head -3"
echo "  apksigner verify --verbose /tmp/verify.apk"

# Nettoyer
rm -f "$MANIFEST_TMP" /tmp/fb_cookies.txt

echo ""
echo "=== Publication terminée ==="
echo "Prochaines étapes :"
echo "  1. Vérifier l'APK servie (sha256, signature, version)"
echo "  2. Sauvegarder sources + workspace (SOP §10)"
echo "  3. Tester la mise à jour sur un appareil"

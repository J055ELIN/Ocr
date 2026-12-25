# Procédure de build et publication — Screenshot to PDF

Ce document résume les étapes pour compiler l'APK, la signer, et mettre en place
le système de mise à jour, conformément à la SOP MAÎTRESSE.

---

## 1. Préparer l'environnement de build (sur votre machine)

Ce sandbox n'a pas le SDK Android. Vous devez utiliser **Android Studio** ou
restaurer le toolchain :

```bash
# Sur la seedbox / machine avec outillage :
bash restore_toolchain.sh   # restaure JDK 17 + SDK 34 + swap 2 Go

# Vérifier avant build :
free -m | grep Swap          # > 0
javac -version               # 17
ls $ANDROID_SDK_ROOT/build-tools/  # 34.0.0
```

---

## 2. Configurer la signature (OBLIGATOIRE pour les mises à jour)

La clé de signature est le fichier le plus précieux (SOP §7). Sans la même clé,
Android refuse l'installation d'une mise à jour par-dessus l'app existante.

```bash
# 1. Copier le template
cp signing.env.template signing.env
chmod 600 signing.env

# 2. Remplir signing.env avec vos valeurs réelles

# 3. Générer une première clé (si vous n'en avez pas)
keytool -genkeypair -v -keystore app/release.jks -alias release \
    -keyalg RSA -keysize 2048 -validity 10000

# 4. Éditer signing.env avec le chemin, alias et mots de passe
```

**Ne jamais publier `signing.env` ni le keystore.** Ils restent locaux (règle d'or 11).

---

## 3. Construire l'APK

```bash
cd /home/user/ScreenshotToPDF

# Build release signé
bash build.sh release

# L'APK sort ici :
#   app/build/outputs/apk/release/app-release.apk
```

### Contrôler l'APK après build (SOP §6)

```bash
BT=/opt/sfa-tools/android-sdk/build-tools/34.0.0
$BT/aapt2 dump badging app-release.apk | head -5
$BT/apksigner verify --verbose app-release.apk
```

Vérifier :
- `versionCode` = 2, `versionName` = 1.1
- Libellés français visibles
- Signature valide

---

## 4. Préparer le manifeste de mise à jour

```bash
cp update.json.template update.json
```

Éditer `update.json` avec :
- `versionCode` : 2 (doit être > version installée)
- `versionName` : "1.1"
- `apkUrl` : lien public Filebrowser vers l'APK
- `sha256` : hash de l'APK servie (calculé après publication)
- `notes` : notes de version
- `buildTime` : date ISO

**Règle d'or 10** : publier l'APK d'abord, le manifeste ensuite.

---

## 5. Publier sur le Filebrowser

```bash
# 1. Configurer les identifiants
cp sfa-creds.sh.template sfa-creds.sh
chmod 600 sfa-creds.sh
# Éditer sfa-creds.sh avec vos login/mot de passe

# 2. Publier
bash publish_release.sh
```

Le script :
1. S'authentifie sur le Filebrowser (POST /api/login → JWT)
2. POST crée l'entrée APK, `curl -T` écrit le contenu (jamais -F !)
3. Publie `update.json` de la même manière
4. Crée un partage public pour l'APK
5. Affiche le lien public et le SHA-256 pour vérification

---

## 6. Vérifier après publication (SOP §14)

```bash
# Re-télécharger depuis le lien public (relais différent si possible)
curl -L "https://VOTRE_FILEBROWSER/api/public/dl/<HASH>" -o /tmp/verify.apk

# Vérifier le hash
sha256sum /tmp/verify.apk   # doit correspondre au SHA-256 noté

# Vérifier l'APK
aapt2 dump badging /tmp/verify.apk | head -3
apksigner verify --verbose /tmp/verify.apk
```

---

## 7. Système de mise à jour dans l'app

L'`UpdateChecker` est déjà intégré dans `MainActivity.kt`. Au lancement, il :

1. Lit `https://VOTRE_FILEBROWSER/api/raw/update.json`
2. Compare `versionCode` servi avec celui installé (2)
3. Si supérieur, affiche une boîte de dialogue proposant le téléchargement
4. L'utilisateur clique "Télécharger" → ouvre l'URL de l'APK

Pour activer, éditer `UpdateChecker.kt` et remplacer `MANIFEST_URL` par votre URL réelle.

---

## 8. Sauvegarder (SOP §10)

À chaque publication :

```bash
# Sources du projet
tar czf /sources/screenshot-to-pdf-sources-$(date +%Y-%m-%d).tar.gz \
    --exclude=build --exclude=.gradle .

# Espace de travail
tar czf /workspace/workspace-latest.tar.gz .

# Relire chaque sauvegarde (règle d'or 13) : retélécharger, vérifier taille,
# magique PK, ouvrir le contenu.
```

---

## Structure finale du projet

```
/home/user/ScreenshotToPDF/
├── build.sh                      # Script de build Gradle
├── publish_release.sh            # Script de publication Filebrowser
├── restore_toolchain.sh          # Restauration outillage (référence)
├── signing.env.template          # Template config signature (remplir !)
├── sfa-creds.sh.template         # Template identifiants Filebrowser (remplir !)
├── update.json.template          # Template manifeste de mise à jour
├── LOCAL_BUILD_PROCEDURE.md      # Cette procédure
├── README_BUILD.md               # Guide utilisateur de compilation
├── build.gradle                  # Build racine Gradle
├── settings.gradle               # Settings Gradle
├── gradle.properties             # Propriétés Gradle
├── gradlew                       # Gradle Wrapper
├── gradle/wrapper/               # Wrapper Gradle
├── proguard-rules.pro            # Règles ProGuard
├── AndroidManifest.xml           # Manifest Android
├── app/
│   ├── build.gradle              # Build de l'app (versionCode 2, signing)
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/example/screentoscreenshotpdf/
│   │   │   ├── MainActivity.kt           # Écran d'accueil + UpdateChecker
│   │   │   ├── ResultActivity.kt         # Résultat + export PDF/texte
│   │   │   ├── PdfGenerator.kt           # Génération PDF
│   │   │   ├── OfflineOcr.kt             # OCR hors ligne Tesseract
│   │   │   └── UpdateChecker.kt          # Vérification mise à jour
│   │   ├── res/
│   │   │   ├── layout/activity_main.xml
│   │   │   ├── layout/activity_result.xml
│   │   │   ├── values/strings.xml
│   │   │   ├── values/colors.xml
│   │   │   └── values/themes.xml
│   │   ├── xml/file_paths.xml            # FileProvider
│   │   └── assets/ocr/.placeholder       # Remplacer par fra.traineddata
│   └── ...
```

---

## Notes importantes

- **APK non compilée ici** : ce sandbox n'a pas le SDK Android. La compilation
  doit se faire sur votre machine avec Android Studio ou le toolchain restauré.
- **OCR hors ligne** : remplacez `app/src/main/assets/ocr/.placeholder` par un
  vrai `fra.traineddata` (téléchargeable sur github.com/tesseract-ocr/tessdata).
- **Clé de signature** : sans la même clé, les mises à jour par-dessus l'app
  installée sont impossibles (désinstallation = perte des données).
- **versionCode** : déjà à 2. À incrémenter à chaque nouvelle publication.

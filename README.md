# Screenshot to PDF

Application Android qui transforme une capture d'écran (ou une image) en PDF,
avec possibilité d'OCR (reconnaissance de texte) hors ligne via Tesseract.

## 📱 Aperçu

- Sélection d'une image depuis la galerie / le gestionnaire de fichiers
- OCR hors ligne (Tesseract / tess-two, données `fra.traineddata`)
- Génération d'un PDF à partir de l'image et/ou du texte reconnu
- Export du texte (copier-coller, envoi par mail, …)
- Système de mise à jour automatique via un manifeste (`update.json`) servi
  depuis un canal de publication (Google Drive / Filebrowser selon l'environnement)

## 🗂️ Structure du projet

```
.
├── build.gradle                # Build Gradle racine (AGP 8.2.0, Kotlin 1.9.22)
├── settings.gradle             # Déclaration du module :app
├── gradle.properties           # Propriétés Gradle (mémoire, workers, daemon)
├── gradlew                     # Gradle Wrapper
├── gradle/wrapper/             # Wrapper Gradle
├── proguard-rules.pro          # Règles ProGuard
├── AndroidManifest.xml         # Manifeste Android (racine, hérité du zip d'origine)
├── build.sh                    # Script de build signé (release / debug)
├── publish_release.sh          # Script de publication (canal de mise à jour)
├── restore_toolchain.sh        # Référence : restauration du toolchain (JDK + SDK)
├── LOCAL_BUILD_PROCEDURE.md    # Procédure complète de build et publication
├── README_BUILD.md             # Guide utilisateur de compilation
├── signing.env.template        # Template de config de signature (à copier + remplir)
├── sfa-creds.sh.template       # Template d'identifiants (à copier + remplir)
├── update.json.template        # Template de manifeste de mise à jour
├── app/
│   ├── build.gradle            # Build de l'app (versionCode, signingConfigs)
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/screentoscreenshotpdf/
│       │   ├── MainActivity.kt       # Écran d'accueil + UpdateChecker
│       │   ├── ResultActivity.kt     # Résultat OCR + export PDF/texte
│       │   ├── PdfGenerator.kt       # Génération de PDF
│       │   ├── OfflineOcr.kt         # OCR hors ligne (Tesseract)
│       │   └── UpdateChecker.kt      # Vérification de mise à jour
│       ├── res/
│       │   ├── layout/
│       │   ├── values/
│       │   └── …
│       ├── xml/file_paths.xml      # FileProvider
│       └── assets/ocr/.placeholder # À remplacer par fra.traineddata
└── .gitignore                  # Exclut secrets, chemins locaux et artefacts
```

## ⚠️ Sécurité — ne jamais publier

Conformément à la règle d'or 5 de la SOP projet :

- **`signing.env`** — mots de passe de la clé de signature release (mode 600)
- **`app/release.jks`** / **`app/debug.keystore`** — keystores de signature
- **`sfa-creds.sh`** — identifiants du canal de publication
- **`local.properties`** — chemin du SDK Android local

Ces fichiers sont exclus par `.gitignore`. Les templates fournis
(`signing.env.template`, `sfa-creds.sh.template`) ne contiennent pas de vrais
secrets et peuvent être committés.

## 🛠️ Build

Deux options :

### Option A — GitHub Actions CI (recommandée, fonctionne immédiatement)

Le workflow `.github/workflows/build-release.yml` compile l'APK release signé
sur un runner GitHub (`ubuntu-latest`, 7 Go RAM) qui a accès au SDK Android.

**Avant la première exécution**, ajoutez 3 secrets dans le repo GitHub
(Settings → Secrets and variables → Actions → New repository secret) :

| Secret | Description | Exemple |
|--------|-------------|---------|
| `SIGNING_STORE_PASSWORD` | Mot de passe du keystore de signature | `votre_mdp_keystore` |
| `SIGNING_KEY_ALIAS` | Alias de la clé (défaut `release`) | `release` |
| `SIGNING_KEY_PASSWORD` | Mot de passe de la clé | `votre_mdp_cle` |

Puis lancez le workflow : onglet **Actions** → **Build Release APK** →
**Run workflow**. L'APK produite est téléchargeable depuis l'onglet
**Artifacts** de l'exécution (`ScreenshotToPDF-release-apk`).

### Option B — Build local

Nécessite une machine avec le SDK Android (Android Studio ou toolchain
restauré via `restore_toolchain.sh`). Le sandbox actuel ne contient ni JDK, ni
SDK Android, et ne peut pas les télécharger (hôtes réseau restreints).

```bash
# 1. Configurer la signature (obligatoire pour les mises à jour)
cp signing.env.template signing.env
chmod 600 signing.env
# → remplir avec vos valeurs réelles

# 2. Générer une première clé de release si nécessaire
keytool -genkeypair -v -keystore app/release.jks -alias release \
    -keyalg RSA -keysize 2048 -validity 10000

# 3. Builder l'APK release signé
bash build.sh release

# L'APK sort ici : app/build/outputs/apk/release/app-release.apk
```

Consultez `LOCAL_BUILD_PROCEDURE.md` pour la procédure détaillée (build,
contrôles `aapt2`/`apksigner`, publication, manifeste de mise à jour).

## 🔄 Mise à jour automatique

L'`UpdateChecker` intégré lit `update.json` au lancement, compare le
`versionCode` servi avec celui installé, et propose une mise à jour si le
servi est supérieur. Voir `LOCAL_BUILD_PROCEDURE.md` §4 pour publier le
manifeste et l'APK.

## 📜 Licence / crédits

- `tess-two` (OCR hors ligne) — voir dépendances dans `app/build.gradle`
- Le projet repose sur des composants AndroidX et Material Design

## 📄 Version actuelle

- `versionCode` : 2
- `versionName` : 1.1

Le `versionCode` doit être incrémenté à chaque APK publiée (règle d'or 4).

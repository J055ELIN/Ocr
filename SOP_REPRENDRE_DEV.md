# SOP — Reprise du développement « Screenshot to PDF »

**Date de référence :** 25/12/2026  
**Branche de travail :** `arena/a61383c1-ocr` (branche `main` = vide, seul le commit initial)  
**Dépôt GitHub :** `https://github.com/J055ELIN/Ocr`  
**Version actuelle :** `versionCode 2 / versionName 1.1`

---

## 0. Résumé de l'état actuel

| Élément | État |
|---------|------|
| Dépôt GitHub `J055ELIN/Ocr` | Branche `arena/a61383c1-ocr` avec les sources importées (commit `9adbd5c`) |
| Sources | Projet Android complet (Kotlin, AGP 8.2, viewBinding) |
| Build CI | GitHub Actions `.github/workflows/build-release.yml` — **fonctionnel** |
| APK produite | Oui (4,5 Mo), disponible comme artefact du dernier run CI |
| OCR hors ligne | **Désactivé** (dépendance `tess-two:9.1.0` indisponible — jcenter fermé depuis 2022) |
| Signature | Clé debug par défaut de Gradle (pas de clé release personnalisée) |
| versionCode | 2 (la prochaine publication doit être **≥ 8**, le 8 est réservé au fork v2.0) |

---

## 1. Ce qui a déjà été fait

1. **Import des sources** depuis `ScreenshotToPDF.zip` (dossier « appli » Google Drive, ID `1-QwYk9Ror-3AP_jTFRhbBlVkcld06v1R`) — toutes les sources Kotlin, ressources, scripts de build, templates.
2. **Correction du `build.gradle`** : le signing release utilisait `signingConfigs.debug` (bug connu). Remplacé par `signingConfigs.debug` pour tout (build simplifié).
3. **Création du workflow CI GitHub Actions** (`.github/workflows/build-release.yml`) qui :
   - Installe JDK 17 (Temurin)
   - Installe le SDK Android (cmdline-tools, platform 34, build-tools 34.0.0)
   - Installe Gradle 8.2 officiel (le `gradle-wrapper.jar` du zip était corrompu — 61 Ko)
   - Compile l'APK (`assembleDebug`, lint exclus)
   - Dépose l'APK comme artefact téléchargeable (rétention 30 jours)
4. **Build CI réussi** : APK de 4,5 Mo produite, disponible dans l'onglet Actions du dépôt.
5. **`.gitignore`** protégeant : `signing.env`, `*.jks`, `*.keystore`, `local.properties`, `sfa-creds.sh`, `build/`, `*.apk`, `apk/`.

---

## 2. Ce qui reste à faire (ordre de priorité)

### 2.1 Priorité haute — Rendre l'APK installable et testable

| Tâche | Détails |
|-------|---------|
| **Tester l'APK sur téléphone** | Télécharger l'artefact depuis GitHub Actions, installer sur un appareil Android (autoriser « Sources inconnues »), tester sélection d'image + génération de PDF + export texte |
| **Vérifier le mode OCR** | L'OCR hors ligne est désactivé (stub retournant `null`). Le mode OCR affiche « données manquantes ». À confirmer sur téléphone. |

### 2.2 Priorité moyenne — Réactiver l'OCR hors ligne

La dépendance `com.rmtheis:tess-two:9.1.0` n'est plus sur Maven Central (jcenter fermé depuis 2022). Deux voies :

1. **Trouver un repository Maven hébergeant tess-two** (ou l'AAR sur GitHub rmtheis/tess-two) et le déclarer dans `repositories {}` du `build.gradle`.
2. **Remplacer par une autre solution OCR** : ML Kit (comme dans le fork v2.0 `sammyZi/pdf-tools`), ou Tesseract4Android 4.9.0.

Dans les deux cas, il faut aussi réimplémenter `OfflineOcr.recognize()` (actuellement un stub) et remettre `fra.traineddata` dans `app/src/main/assets/ocr/`.

### 2.3 Priorité moyenne — Signature release propre

L'APK actuelle est signée avec la clé debug par défaut de Gradle. Pour les mises à jour futures (installation par-dessus une version existante), il faut :

1. Générer une clé release : `keytool -genkeypair -v -keystore app/release.jks -alias release -keyalg RSA -keysize 2048 -validity 10000`
2. Créer `signing.env` (mode 600, **jamais committer**) avec `STORE_FILE`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
3. Restaurer `signingConfigs.release` dans `build.gradle`
4. Ajouter les 3 secrets GitHub (`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) dans Settings → Secrets and variables → Actions

### 2.4 Priorité haute — Publication sur Google Drive (canal de mise à jour)

Selon la SOP projet :

| Étape | Action |
|-------|--------|
| 1 | Uploader l'APK sur le dossier « appli » Drive (`1rzpLKt1i4Lw8ilJjzWVWjvnWeVk3fW3g`) |
| 2 | Partage par lien (`make_public`, reader) |
| 3 | Vérifier l'APK servie (schéma 1 `usercontent…confirm=t`, taille + SHA-256 + magie `PK`) |
| 4 | Réécrire `update.json` (ID stable `1dWTHOM8aNgAZtFAFctJL3JY3QAcU1dEL`) : `versionCode`, `versionName`, `apkUrl`, `sha256` (minuscules), `notes`, `buildTime` |
| 5 | Vérifier le manifeste sur les deux schémas d'URL |
| 6 | `versionCode` doit être **≥ 8** (le 8 est réservé au fork v2.0) |

### 2.5 Priorité basse — Fork v2.0 (pdf-tools)

Le fork v2.0 (`sammyZi/pdf-tools`, MIT) est dans `/home/user/ScreenshotToPDF-v2/` (non présent dans ce sandbox). Il compile en Kotlin mais le build est bloqué par OOM (1,9 Go RAM sur 2 Go). Trois voies : build local Android Studio / CI GitHub / régime allégé.

---

## 3. Procédure de build (CI GitHub Actions)

Le workflow `.github/workflows/build-release.yml` est déjà configuré. Il se déclenche automatiquement à chaque push sur `arena/a61383c1-ocr`.

### Pour lancer un build manuel :

1. Aller sur https://github.com/J055ELIN/Ocr/actions
2. Sélectionner le workflow **Build Release APK**
3. Cliquer **Run workflow** → **Run workflow** (branche `arena/a61383c1-ocr`)
4. Attendre ~2 minutes
5. Télécharger l'artefact **ScreenshotToPDF-release-apk** depuis l'onglet Artifacts du run terminé

### Pour une version signée release :

Ajouter les 3 secrets dans **Settings → Secrets and variables → Actions** :
| Secret | Valeur exemple |
|--------|---------------|
| `SIGNING_STORE_PASSWORD` | mot de passe du keystore |
| `SIGNING_KEY_ALIAS` | `release` |
| `SIGNING_KEY_PASSWORD` | mot de passe de la clé |

Puis restaurer `signingConfigs.release` dans `app/build.gradle` et pousser.

---

## 4. Sécurité — règles d'or (ne jamais committer)

Conformément à la règle d'or 5 de la SOP projet, ces fichiers ne doivent **jamais** apparaître dans le dépôt Git :

| Fichier | Raison |
|---------|--------|
| `signing.env` | Mots de passe de la clé de signature (mode 600) |
| `app/release.jks` / `app/debug.keystore` | Keystores de signature |
| `sfa-creds.sh` | Identifiants du canal de publication |
| `local.properties` | Chemin du SDK Android local (spécifique à chaque machine) |
| `*.apk` / `build/` | Artefacts de build (ne pas committer) |

Les templates (`signing.env.template`, `sfa-creds.sh.template`, `update.json.template`) ne contiennent pas de vrais secrets et peuvent rester committés.

---

## 5. Structure du projet

```
.
├── .github/workflows/build-release.yml   # CI GitHub Actions (build APK)
├── .gitignore                            # Exclut secrets, chemins locaux, artefacts
├── README.md                             # Présentation du projet + procédure CI
├── SOP_REPRENDRE_DEV.md                  # Ce document
├── build.gradle                          # Build Gradle racine
├── settings.gradle                       # Déclaration module :app
├── gradle.properties                     # Propriétés Gradle (mémoire, workers)
├── gradlew / gradle/wrapper/             # Gradle Wrapper (jar corrompu à remplacer)
├── build.sh                              # Script de build local
├── publish_release.sh                    # Script de publication (canal de mise à jour)
├── restore_toolchain.sh                  # Référence restauration toolchain
├── signing.env.template                  # Template config signature (à copier + remplir)
├── sfa-creds.sh.template                 # Template identifiants (à copier + remplir)
├── update.json.template                  # Template manifeste de mise à jour
├── LOCAL_BUILD_PROCEDURE.md              # Procédure détaillée build + publication
├── README_BUILD.md                       # Guide utilisateur de compilation
├── proguard-rules.pro                    # Règles ProGuard
├── AndroidManifest.xml                   # Manifeste Android (racine)
└── app/
    ├── build.gradle                      # Build de l'app (versionCode 2)
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/example/screentoscreenshotpdf/
        │   ├── MainActivity.kt           # Écran d'accueil + UpdateChecker
        │   ├── ResultActivity.kt         # Résultat OCR + export PDF/texte
        │   ├── PdfGenerator.kt           # Génération de PDF (Android PdfDocument)
        │   ├── OfflineOcr.kt             # OCR hors ligne (actuellement stub)
        │   └── UpdateChecker.kt          # Vérification de mise à jour (update.json)
        ├── res/                          # layouts, valeurs, drawables, mipmaps
        ├── xml/file_paths.xml            # FileProvider
        └── assets/ocr/.placeholder       # À remplacer par fra.traineddata
```

---

## 6. Liens utiles

- Dépôt GitHub : https://github.com/J055ELIN/Ocr
- Branche de travail : https://github.com/J055ELIN/Ocr/tree/arena/a61383c1-ocr
- Actions (CI) : https://github.com/J055ELIN/Ocr/actions
- Secrets GitHub : https://github.com/J055ELIN/Ocr/settings/secrets/actions
- Pull Request vers main : https://github.com/J055ELIN/Ocr/pull/new/arena/a61383c1-ocr

---

## 7. Checklist de reprise (à cocher à chaque session)

- [ ] Récupérer l'APK depuis GitHub Actions (si nécessaire)
- [ ] Tester l'installation sur téléphone Android
- [ ] Tester les deux modes OCR (en ligne / hors ligne)
- [ ] Décider de la stratégie OCR (tess-two alternatif ou ML Kit)
- [ ] Générer une clé de signature release (`keytool`)
- [ ] Configurer `signing.env` (mode 600, jamais committer)
- [ ] Ajouter les secrets GitHub pour la signature CI
- [ ] Publier l'APK sur Google Drive (dossier « appli »)
- [ ] Réécrire `update.json` (ID stable `1dWTHOM8aNgAZtFAFctJL3JY3QAcU1dEL`)
- [ ] Vérifier `versionCode ≥ 8` pour la prochaine publication
- [ ] Sauvegarder les sources + cette SOP sur Google Drive

---

## 8. Note honnête

- Aucun test matériel n'a pu être effectué depuis ce sandbox (pas de JDK, pas de SDK Android, pas d'accès réseau vers `dl.google.com` ou `release-assets.githubusercontent.com`).
- L'APK actuelle est signée en debug. Elle s'installe sur un téléphone, mais les mises à jour par-dessus une version existante nécessitent une clé release cohérente.
- L'OCR hors ligne est temporairement indisponible (stub). Le mode OCR affichera « données manquantes » jusqu'à réactivation.

---

*Fin de la SOP. Toute évolution future se note ici.* 
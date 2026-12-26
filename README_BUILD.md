# Screenshot to PDF — Comment générer l'APK

Ce projet est une application Android (Kotlin) qui :

1. Permet de choisir une capture d'écran (galerie), d'en prendre une photo, ou d'en recevoir une par partage.
2. Extrait le texte de l'image par reconnaissance optique de caractères (OCR).
   - **En ligne** : Google ML Kit (nécessite Google Play Services / réseau).
   - **Hors ligne** : Tesseract (tess-two) — fonctionne sans internet après configuration.
3. Affiche le texte brut extrait et une zone de texte modifiable pour le réorganiser.
4. Génère un fichier PDF :
   - **PDF avec image** : contient l'image originale + le texte OCR + le texte formaté.
   - **PDF texte seulement** : contient uniquement le texte (document léger).
5. Permet de **copier le texte** dans le presse-papier, ou de l'**envoyer par mail** (texte seule).
6. Permet d'enregistrer ou de partager le PDF généré.

---

## 📁 Prérequis

- **Android Studio** (dernière version stable, ex. Ladybug ou plus récent)
- **JDK 17** (installé avec Android Studio)
- Un appareil Android ou un émulateur (API 24 minimum, recommandé API 34)
- Connexion Internet pour la première synchronisation Gradle (téléchargement des dépendances)

---

## 🚀 Étapes pour compiler l'APK

### 1. Ouvrir le projet dans Android Studio

1. Lancez Android Studio.
2. Choisissez **Open** et sélectionnez le dossier `/home/user/ScreenshotToPDF`.
3. Attendez que Gradle synchronise le projet.

### 2. (Obligatoire pour l'OCR hors ligne) Ajouter le fichier de langue Tesseract

Si vous voulez utiliser le mode **Hors ligne (Tesseract)** :

1. Téléchargez un fichier de langue, par exemple le français, depuis :
   https://github.com/tesseract-ocr/tessdata/tree/main
   (fichier `fra.traineddata`)
2. Placez ce fichier dans le dossier du projet :
   ```
   app/src/main/assets/ocr/fra.traineddata
   ```
   (Un fichier `.placeholder` s'y trouve déjà ; remplacez-le par le vrai fichier.)
3. Recompilez l'application.

> Sans ce fichier, le bouton "Hors ligne" affichera un message d'erreur indiquant que les données de langue manquent.

### 3. (Optionnel) Dépendance tess-two

Le fichier `app/build.gradle` contient déjà la dépendance :
```gradle
implementation 'com.rmtheis:tess-two:9.1.0'
```
Si cette version n'est pas résolue par Gradle (tess-two n'est plus sur Maven Central), vous pouvez :
- Récupérer l'AAR tess-two depuis https://github.com/rmtheis/tess-two et l'ajouter dans `app/libs/`, ou
- Ajouter un repository Maven qui héberge tess-two.

### 4. Générer l'APK

**Depuis Android Studio :**
1. Menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
2. L'APK se trouve ici :
   ```
   app/build/outputs/apk/debug/app-debug.apk
   ```

**En ligne de commande :**
```bash
cd /home/user/ScreenshotToPDF
./gradlew assembleDebug
```

### 5. Installer sur un appareil Android

1. Transférez `app-debug.apk` sur votre téléphone (USB, Bluetooth, email, etc.).
2. Activez l'installation d'applications provenant de sources inconnues (Paramètres → Sécurité → Sources inconnues / Installer des applications inconnues).
3. Ouvrez le fichier APK et installez-le.

---

## 📱 Fonctionnalités de l'app

| Écran | Action |
|-------|--------|
| **Accueil** | Choisir une image (galerie), prendre une photo, recevoir un partage, choisir le mode OCR (en ligne / hors ligne) |
| **Résultat** | Voir l'image originale, le texte OCR, modifier le texte, exporter |
| **Export** | PDF avec image, PDF texte seulement, copier le texte, envoyer par mail (texte seule), partager le PDF |

### Boutons disponibles sur l'écran de résultat

- **Enregistrer le PDF** → crée un PDF avec image + texte OCR + texte formaté.
- **Partager le PDF** → partage le PDF généré (email, WhatsApp, Drive…).
- **PDF texte seulement** → crée un PDF léger sans l'image (texte uniquement).
- **Copier le texte** → copie le texte réorganisé dans le presse-papier (collable dans un mail, un message, etc.).
- **Envoyer par mail (texte seule)** → ouvre le choix d'application d'envoi avec le texte en corps de message.

---

## 🔐 Permissions demandées

- `INTERNET` — pour l'OCR en ligne (ML Kit).
- `CAMERA` — pour prendre une photo de la capture d'écran.
- `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` — pour lire l'image et enregistrer le PDF (Android ≤ 32 ; sur Android 13+ l'accès aux fichiers propres à l'app est automatique).

---

## 🛠 Personnalisation

- **OCR en ligne** : `com.google.mlkit:text-recognition:16.2.4`
- **OCR hors ligne** : `com.rmtheis:tess-two:9.1.0` (wrapper dans `OfflineOcr.kt`)
- **PDF** : génération avec l'API native `android.graphics.pdf.PdfDocument` (aucune dépendance externe lourde).
- **Thème** : modifiez `res/values/colors.xml` et `res/values/themes.xml`.

---

## 📄 Fichiers principaux du projet

- `app/src/main/java/com/example/screentoscreenshotpdf/MainActivity.kt` — écran d'accueil, sélection d'image, choix du mode OCR
- `app/src/main/java/com/example/screentoscreenshotpdf/ResultActivity.kt` — affichage résultat, OCR (en ligne/hors ligne), export PDF, copie/partage texte
- `app/src/main/java/com/example/screentoscreenshotpdf/PdfGenerator.kt` — création des PDF (avec image / texte seulement)
- `app/src/main/java/com/example/screentoscreenshotpdf/OfflineOcr.kt` — wrapper OCR hors ligne Tesseract
- `app/src/main/res/layout/activity_main.xml` — écran d'accueil avec sélecteur de mode OCR
- `app/src/main/res/layout/activity_result.xml` — écran de résultat avec tous les boutons d'export
- `app/build.gradle` — dépendances et configuration de build
- `AndroidManifest.xml` — permissions et déclaration des activités

---

> ⚠️ Ce sandbox ne dispose ni du SDK Android, ni de Gradle, ni de Kotlin. L'APK ne peut pas être compilé ici ; il doit être généré dans Android Studio sur votre machine.

# Screenshot to PDF

Application Android (Kotlin) : assemble des captures d'écran en PDF et lit le texte hors ligne (ML Kit, latin).

- Version : 1.8 (versionCode 9), minSdk 26, targetSdk 34
- Grandes captures : lecture par bandes (`TileSource`), OCR avec recouvrement, une page PDF par bande.
- Mise à jour in-app : `update.json` sur la branche `main` ; APK téléchargée depuis une Release GitHub, SHA-256 vérifié avant installation.

## Compiler

    cp signing.env.template signing.env   # renseigner la clé (ne pas committer)
    echo "sdk.dir=/chemin/vers/android-sdk" > local.properties
    ./gradlew assembleRelease

Sans `signing.env`, l'APK release n'est pas signée.

## Publier une version

1. Incrémenter `versionCode` / `versionName` dans `app/build.gradle.kts`.
2. Compiler, calculer le SHA-256 de l'APK, mettre à jour `update.json` sur `main`.
3. Créer une Release GitHub `vX.Y` et y joindre l'APK sous le nom indiqué dans `apkUrl`.

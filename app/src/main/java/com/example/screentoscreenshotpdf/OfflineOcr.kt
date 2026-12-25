package com.example.screentoscreenshotpdf

import android.content.Context
import android.graphics.Bitmap

object OfflineOcr {

    // OCR hors ligne temporairement désactivé.
    // La dépendance tess-two (com.rmtheis:tess-two) n'est plus disponible
    // sur Maven Central (jcenter fermé depuis 2022). Pour réactiver l'OCR
    // hors ligne, il faut trouver un repository hébergeant cette dépendance
    // ou la remplacer par une autre solution (ex: ML Kit comme dans v2.0).
    fun recognize(context: Context, bitmap: Bitmap): String? {
        return null
    }
}

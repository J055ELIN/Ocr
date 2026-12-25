package com.example.screentoscreenshotpdf

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object OfflineOcr {

    private const val ASSET_DIR = "ocr/"
    private const val LANG_FILE = "fra.traineddata"
    private const val LANG_CODE = "fra"

    fun recognize(context: Context, bitmap: Bitmap): String? {
        return try {
            val dataPath = prepareTessData(context)
            if (dataPath == null) {
                null
            } else {
                val baseApi = com.googlecode.tesseract.android.TessBaseAPI()
                baseApi.init(dataPath, LANG_CODE)
                baseApi.setImage(bitmap)
                val text = baseApi.getUTF8Text()
                baseApi.end()
                text
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun prepareTessData(context: Context): String? {
        val externalDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
        if (externalDir == null) return null

        val tessDataDir = File(externalDir, "tessdata")
        tessDataDir.mkdirs()

        val targetFile = File(tessDataDir, LANG_FILE)
        if (!targetFile.exists()) {
            try {
                val assetName = "$ASSET_DIR$LANG_FILE"
                val inputStream: InputStream = context.assets.open(assetName)
                inputStream.use { stream ->
                    val out = FileOutputStream(targetFile)
                    stream.copyTo(out)
                    out.flush()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                return null
            }
        }

        if (!targetFile.exists() || targetFile.length() <= 0L) {
            return null
        }

        return tessDataDir.absolutePath
    }
}

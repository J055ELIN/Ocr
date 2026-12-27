package com.example.screentoscreenshotpdf

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.IOException

/**
 * Lit une capture par bandes horizontales, sans jamais charger l'image entière
 * en mémoire. Indispensable pour les très longues captures (ex. 1080 x 26 000 px).
 *
 * Si le format n'est pas géré par BitmapRegionDecoder, repli sur un décodage
 * complet réduit (côté maximal ~6000 px).
 */
class TileSource(resolver: ContentResolver, uri: Uri) : Closeable {

    val width: Int
    val height: Int

    private val pfd: ParcelFileDescriptor
    private val decoder: BitmapRegionDecoder?
    private val full: Bitmap?

    init {
        val fd = resolver.openFileDescriptor(uri, "r") ?: throw IOException("ouverture impossible")
        pfd = fd
        val regional: BitmapRegionDecoder? = try {
            BitmapRegionDecoder.newInstance(fd.fileDescriptor, false)
        } catch (e: Exception) {
            null
        }
        if (regional != null) {
            decoder = regional
            full = null
            width = regional.width
            height = regional.height
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("format non reconnu")
            var sample = 1
            while (bounds.outWidth / sample > LIMIT || bounds.outHeight / sample > LIMIT) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded: Bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: throw IOException("décodage impossible")
            val bmp: Bitmap = if (decoded.config == Bitmap.Config.HARDWARE) {
                decoded.copy(Bitmap.Config.ARGB_8888, false).also { decoded.recycle() }
            } else decoded
            decoder = null
            full = bmp
            width = bmp.width
            height = bmp.height
        }
    }

    /** Renvoie la bande [top, bottom) en ARGB_8888 logiciel. À recycler par l'appelant. */
    fun region(top: Int, bottom: Int): Bitmap {
        val t = top.coerceIn(0, height)
        val b = bottom.coerceIn(t + 1, height)
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        decoder?.let {
            return it.decodeRegion(Rect(0, t, width, b), opts)
        }
        val src = full ?: throw IOException("source fermée")
        return Bitmap.createBitmap(src, 0, t, src.width, b - t)
    }

    override fun close() {
        try { decoder?.recycle() } catch (_: Exception) {}
        full?.recycle()
        pfd.close()
    }

    companion object {
        private const val LIMIT = 6000
    }
}

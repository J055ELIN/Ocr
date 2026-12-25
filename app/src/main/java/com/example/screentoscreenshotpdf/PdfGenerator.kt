package com.example.screentoscreenshotpdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfGenerator {

    private const val PAGE_WIDTH = 595f   // A4 en points (72 dpi)
    private const val PAGE_HEIGHT = 842f
    private const val MARGIN = 40f

    /**
     * Crée un PDF lisible (format A4) contenant :
     * - Titre + date
     * - L'image originale de la capture d'écran (si includeImage = true)
     * - Le texte extrait par l'OCR (version brute)
     * - Le texte réorganisé / formaté (version modifiée par l'utilisateur)
     *
     * Chaque bloc occupe sa propre page. Si le texte dépasse une page, il est coupé (limite MVP).
     */
    fun createPdf(
        context: Context,
        pdfFile: File,
        originalImagePath: String?,
        originalImageUri: Uri?,
        extractedText: String,
        formattedText: String
    ) {
        createPdfInternal(
            context = context,
            pdfFile = pdfFile,
            includeImage = true,
            originalImagePath = originalImagePath,
            originalImageUri = originalImageUri,
            extractedText = extractedText,
            formattedText = formattedText
        )
    }

    /**
     * Crée un PDF texte seulement (sans l'image).
     * Utile pour un document léger contenant uniquement le texte OCR et le texte formaté.
     */
    fun createTextOnlyPdf(
        context: Context,
        pdfFile: File,
        extractedText: String,
        formattedText: String
    ) {
        createPdfInternal(
            context = context,
            pdfFile = pdfFile,
            includeImage = false,
            originalImagePath = null,
            originalImageUri = null,
            extractedText = extractedText,
            formattedText = formattedText
        )
    }

    private fun createPdfInternal(
        context: Context,
        pdfFile: File,
        includeImage: Boolean,
        originalImagePath: String?,
        originalImageUri: Uri?,
        extractedText: String,
        formattedText: String
    ) {
        val document = PdfDocument()

        val sectionPaint = android.graphics.Paint().apply {
            textSize = 16f
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#6200EE")
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD
            )
        }
        val textPaint = buildTextPaint(13f, android.graphics.Color.BLACK)
        val lineHeight = textPaint.textSize * 1.55f

        var currentPage = 1

        // ---------- PAGE 1 : titre, date et image ----------
        var page = newPage(document, currentPage++)
        var canvas = page.canvas
        var yPos = MARGIN

        // Titre
        val titlePaint = android.graphics.Paint().apply {
            textSize = 24f
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#6200EE")
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD
            )
        }
        canvas.drawText("Capture d'écran convertie en PDF", MARGIN, yPos, titlePaint)
        yPos += titlePaint.textSize + 16f

        // Date
        val datePaint = android.graphics.Paint().apply {
            textSize = 12f
            color = android.graphics.Color.GRAY
        }
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        canvas.drawText("Généré le $dateStr", MARGIN, yPos, datePaint)
        yPos += datePaint.textSize + 24f

        // Image originale
        if (includeImage) {
            canvas.drawText("Image originale", MARGIN, yPos, sectionPaint)
            yPos += sectionPaint.textSize + 10f

            val imageBitmap = loadBitmap(context, originalImagePath, originalImageUri)
            if (imageBitmap != null) {
                val contentWidth = PAGE_WIDTH - 2 * MARGIN
                val scale = contentWidth / imageBitmap.width.toFloat()
                val imgHeight = imageBitmap.height.toFloat() * scale

                if (yPos + imgHeight + 30f > PAGE_HEIGHT - MARGIN) {
                    // Nouvelle page pour l'image
                    document.finishPage(page)
                    page = newPage(document, currentPage++)
                    canvas = page.canvas
                    yPos = MARGIN
                }

                val rect = android.graphics.RectF(MARGIN, yPos, MARGIN + contentWidth, yPos + imgHeight)
                canvas.drawBitmap(imageBitmap, null, rect, null)
                yPos += imgHeight + 24f
                imageBitmap.recycle()
            } else {
                val noImgPaint = android.graphics.Paint().apply {
                    textSize = 14f
                    color = android.graphics.Color.GRAY
                }
                canvas.drawText("(Image non disponible)", MARGIN, yPos, noImgPaint)
                yPos += 30f
            }
        }

        document.finishPage(page)

        // ---------- PAGE suivante : texte extrait ----------
        page = newPage(document, currentPage++)
        canvas = page.canvas
        yPos = MARGIN

        canvas.drawText("Texte extrait (OCR - version brute)", MARGIN, yPos, sectionPaint)
        yPos += sectionPaint.textSize + 12f

        yPos = drawWrappedText(
            canvas = canvas,
            text = extractedText,
            startY = yPos,
            margin = MARGIN,
            maxWidth = PAGE_WIDTH - 2 * MARGIN,
            pageHeight = PAGE_HEIGHT,
            textPaint = textPaint,
            lineHeight = lineHeight
        )

        document.finishPage(page)

        // ---------- PAGE suivante : texte réorganisé ----------
        page = newPage(document, currentPage++)
        canvas = page.canvas
        yPos = MARGIN

        canvas.drawText("Texte réorganisé (version formatée)", MARGIN, yPos, sectionPaint)
        yPos += sectionPaint.textSize + 12f

        drawWrappedText(
            canvas = canvas,
            text = formattedText,
            startY = yPos,
            margin = MARGIN,
            maxWidth = PAGE_WIDTH - 2 * MARGIN,
            pageHeight = PAGE_HEIGHT,
            textPaint = textPaint,
            lineHeight = lineHeight
        )

        document.finishPage(page)

        // ---------- Écriture du fichier ----------
        pdfFile.parentFile.mkdirs()
        val outputStream = FileOutputStream(pdfFile)
        try {
            document.writeTo(outputStream)
        } finally {
            outputStream.close()
            document.close()
        }
    }

    private fun newPage(document: PdfDocument, index: Int): PdfDocument.Page {
        return document.startPage(PdfDocument.PageInfo.Builder(
            PAGE_WIDTH.toInt(), PAGE_HEIGHT.toInt(), index
        ).create())
    }

    /**
     * Dessine du texte à la ligne (word-wrap). Retourne la position Y finale.
     * Ne gère pas le changement de page automatique (limite MVP : le texte tient sur une page).
     */
    private fun drawWrappedText(
        canvas: android.graphics.Canvas,
        text: String,
        startY: Float,
        margin: Float,
        maxWidth: Float,
        pageHeight: Float,
        textPaint: android.graphics.Paint,
        lineHeight: Float
    ): Float {
        var yPos = startY
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.toTypedArray()
        var currentLine = ""

        fun flushLine() {
            if (currentLine.isNotEmpty()) {
                canvas.drawText(currentLine, margin, yPos, textPaint)
                yPos += lineHeight
                currentLine = ""
            }
        }

        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
            val width = textPaint.measureText(testLine)
            if (width > maxWidth) {
                flushLine()
                currentLine = word
            } else {
                currentLine = testLine
            }
        }
        flushLine()

        return yPos
    }

    private fun buildTextPaint(size: Float, color: Int): android.graphics.Paint =
        android.graphics.Paint().apply {
            textSize = size
            isAntiAlias = true
            this.color = color
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
        }

    private fun loadBitmap(
        context: Context,
        path: String?,
        uri: Uri?
    ): Bitmap? {
        return if (path != null) {
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(path) else null
        } else if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            }
        } else {
            null
        }
    }
}

package com.example.screentoscreenshotpdf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    companion object {
        /** Hauteur d'une bande lue d'un seul coup (px). */
        const val TILE_H = 1600
        /** Recouvrement entre bandes pour ne pas couper une ligne de texte (px). */
        const val OVERLAP = 160
        /** Largeur maximale envoyée à l'OCR (px) ; au-delà, la bande est réduite. */
        const val OCR_MAX_WIDTH = 1600
        /** Côté maximal d'une page PDF en points (limite de la spécification PDF). */
        const val PDF_MAX_SIDE = 14400f
    }

    private val selected = mutableListOf<Uri>()
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var btnPick: Button
    private lateinit var btnRun: Button
    private lateinit var btnSharePdf: Button
    private lateinit var btnCopy: Button
    private lateinit var btnUpdate: Button
    private lateinit var status: TextView
    private lateinit var resultText: TextView

    private var lastPdf: File? = null
    private var pageNo = 0
    private var lastText: String = ""

    private val pickImages = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            selected.clear()
            selected.addAll(uris)
            status.text = getString(R.string.status_selected, selected.size)
            btnRun.isEnabled = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnPick = findViewById(R.id.btnPick)
        btnRun = findViewById(R.id.btnRun)
        btnSharePdf = findViewById(R.id.btnSharePdf)
        btnCopy = findViewById(R.id.btnCopy)
        btnUpdate = findViewById(R.id.btnUpdate)
        status = findViewById(R.id.status)
        resultText = findViewById(R.id.resultText)

        btnPick.setOnClickListener { pickImages.launch(arrayOf("image/*")) }
        btnRun.setOnClickListener { runPipeline() }
        btnSharePdf.setOnClickListener { sharePdf() }
        btnCopy.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("OCR", lastText))
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
        }
        btnUpdate.setOnClickListener { checkForUpdate(silent = false) }

        // Vérification silencieuse au lancement
        checkForUpdate(silent = true)
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun setBusy(busy: Boolean) {
        btnPick.isEnabled = !busy
        btnRun.isEnabled = !busy && selected.isNotEmpty()
        btnUpdate.isEnabled = !busy
    }

    private fun post(block: () -> Unit) = ui.post(block)

    private fun showError(msg: String) = post {
        status.text = getString(R.string.status_error, msg)
        setBusy(false)
    }

    // ------------------------------------------------------------------ PDF + OCR

    /** Pipeline : lecture par bandes → OCR hors ligne → PDF, une capture à la fois. */
    private fun runPipeline() {
        val uris = selected.toList()
        if (uris.isEmpty()) return
        setBusy(true)
        btnSharePdf.isEnabled = false
        btnCopy.isEnabled = false

        worker.execute {
            try {
                val dir = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "ScreenshotToPDF")
                if (!dir.exists() && !dir.mkdirs()) throw IOException("dossier de sortie impossible")
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.FRANCE).format(Date())
                val pdfFile = File(dir, "Captures-$stamp.pdf")
                val txtFile = File(dir, "Captures-$stamp.txt")

                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val pdf = PdfDocument()
                pageNo = 0
                val text = StringBuilder()
                try {
                    uris.forEachIndexed { i, uri ->
                        post { status.text = getString(R.string.status_reading, i + 1, uris.size) }
                        val name = uri.lastPathSegment ?: "?"
                        val src = try {
                            TileSource(contentResolver, uri)
                        } catch (e: IOException) {
                            throw IOException(getString(R.string.status_unreadable, name))
                        }
                        src.use { processCapture(it, i + 1, uris.size, recognizer, pdf, text) }
                    }

                    post { status.text = getString(R.string.status_pdf) }
                    FileOutputStream(pdfFile).use { pdf.writeTo(it) }
                } finally {
                    pdf.close()
                    recognizer.close()
                }

                txtFile.writeText(text.toString().trim(), Charsets.UTF_8)
                lastText = text.toString().trim()
                lastPdf = pdfFile

                post {
                    resultText.text = if (lastText.isEmpty()) getString(R.string.status_no_text) else lastText
                    status.text = getString(R.string.status_done, pdfFile.name)
                    btnSharePdf.isEnabled = true
                    btnCopy.isEnabled = lastText.isNotEmpty()
                    setBusy(false)
                }
            } catch (e: OutOfMemoryError) {
                showError(getString(R.string.status_too_big))
            } catch (e: Exception) {
                showError(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /**
     * Traite une capture de n'importe quelle hauteur sans la charger entièrement :
     *  - chaque bande de TILE_H px devient une page PDF (écrite puis libérée) ;
     *  - l'OCR lit chaque bande avec un recouvrement de OVERLAP px de part et d'autre.
     */
    private fun processCapture(
        src: TileSource,
        index: Int,
        total: Int,
        recognizer: TextRecognizer,
        pdf: PdfDocument,
        text: StringBuilder
    ) {
        val w = src.width
        val h = src.height
        val ocr = StringBuilder()
        var y = 0
        var band = 0
        val bands = (h + TILE_H - 1) / TILE_H
        while (y < h) {
            val th = min(TILE_H, h - y)
            band++
            post { status.text = getString(R.string.status_ocr, index, total) + " ($band/$bands)" }

            // Bande avec recouvrement, pour l'OCR uniquement
            val top = max(0, y - OVERLAP)
            val bottom = min(h, y + th + OVERLAP)
            val ocrSrc = src.region(top, bottom)
            val ocrTile = if (ocrSrc.width > OCR_MAX_WIDTH) {
                val s = OCR_MAX_WIDTH.toFloat() / ocrSrc.width
                Bitmap.createScaledBitmap(ocrSrc, OCR_MAX_WIDTH, max(1, (ocrSrc.height * s).roundToInt()), true)
            } else ocrSrc
            val result = Tasks.await(recognizer.process(InputImage.fromBitmap(ocrTile, 0)))
            if (result.text.isNotBlank()) ocr.append(result.text).append('\n')
            if (ocrTile !== ocrSrc) ocrTile.recycle()
            ocrSrc.recycle()

            // Page PDF : uniquement la bande, sans recouvrement, à l'échelle lisible
            val band0 = src.region(y, y + th)
            val f = min(1f, PDF_MAX_SIDE / max(w, th).toFloat())
            val info = PdfDocument.PageInfo.Builder(
                (w * f).roundToInt().coerceAtLeast(1),
                (th * f).roundToInt().coerceAtLeast(1),
                ++pageNo
            ).create()
            val page = pdf.startPage(info)
            page.canvas.drawBitmap(band0, null, android.graphics.RectF(0f, 0f, w * f, th * f), null)
            pdf.finishPage(page)
            band0.recycle()

            y += th
        }

        if (ocr.isNotBlank()) {
            text.append(getString(R.string.page_header, index)).append('\n')
            text.append(ocr.toString().trim()).append("\n\n")
        }
    }

    private fun sharePdf() {
        val file = lastPdf ?: return
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share_title)))
    }

    // ------------------------------------------------------------------ Mise à jour

    private fun checkForUpdate(silent: Boolean) {
        if (!silent) status.text = getString(R.string.update_checking)
        worker.execute {
            try {
                val m = UpdateChecker.fetchManifest()
                val current = UpdateChecker.installedVersionCode(this)
                post {
                    if (m.versionCode > current) {
                        askToInstall(m)
                    } else if (!silent) {
                        status.text = getString(R.string.update_none, current)
                    }
                }
            } catch (e: Exception) {
                if (!silent) post { status.text = getString(R.string.update_failed, e.message ?: "?") }
            }
        }
    }

    private fun askToInstall(m: UpdateChecker.Manifest) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.update_title, m.versionName))
            .setMessage(m.notes.ifBlank { getString(R.string.update_default_notes) })
            .setPositiveButton(R.string.update_install) { _, _ -> downloadAndInstall(m) }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun downloadAndInstall(m: UpdateChecker.Manifest) {
        setBusy(true)
        status.text = getString(R.string.update_downloading)
        worker.execute {
            try {
                val apk = UpdateChecker.download(this, m)
                post {
                    setBusy(false)
                    if (!UpdateChecker.canInstallUnknownApps(this)) {
                        status.text = getString(R.string.update_allow_source)
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                .setData(Uri.parse("package:$packageName"))
                        )
                    } else {
                        UpdateChecker.install(this, apk)
                    }
                }
            } catch (e: Exception) {
                post {
                    setBusy(false)
                    status.text = getString(R.string.update_failed, e.message ?: "?")
                }
            }
        }
    }
}

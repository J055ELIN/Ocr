package com.example.screentoscreenshotpdf

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.screentoscreenshotpdf.databinding.ActivityResultBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ResultActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResultBinding

    private var imageUri: Uri? = null
    private var imageFilePath: String? = null
    private var tempBitmapPath: String? = null
    private var ocrMode: MainActivity.OcrMode = MainActivity.OcrMode.ONLINE

    private var extractedText: String = ""
    private var generatedPdfFile: File? = null

    companion object {
        const val REQUEST_STORAGE_SAVE = 2001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val intent = intent
        imageUri = intent.getStringExtra(MainActivity.EXTRA_IMAGE_URI)?.let { Uri.parse(it) }
        imageFilePath = intent.getStringExtra(MainActivity.EXTRA_IMAGE_FILE_PATH)
        tempBitmapPath = intent.getStringExtra(MainActivity.EXTRA_TEMP_BITMAP_PATH)

        val modeName = intent.getStringExtra(MainActivity.EXTRA_OCR_MODE)
        ocrMode = if (modeName == MainActivity.OcrMode.OFFLINE.name) {
            MainActivity.OcrMode.OFFLINE
        } else {
            MainActivity.OcrMode.ONLINE
        }

        loadOriginalImage()
        runOcr()

        binding.buttonSavePdf.setOnClickListener {
            checkStorageAndSavePdf(includeImage = true)
        }

        binding.buttonSharePdf.setOnClickListener {
            sharePdf()
        }

        binding.buttonPdfTextOnly.setOnClickListener {
            checkStorageAndSavePdf(includeImage = false)
        }

        binding.buttonCopyText.setOnClickListener {
            copyTextToClipboard()
        }

        binding.buttonShareText.setOnClickListener {
            shareTextOnly()
        }
    }

    private fun loadOriginalImage() {
        val path = tempBitmapPath ?: imageFilePath
        if (path != null) {
            val bitmap = BitmapFactory.decodeFile(path)
            if (bitmap != null) {
                binding.imageOriginal.setImageBitmap(bitmap)
            }
        } else {
            val uri = imageUri
            if (uri != null) {
                try {
                    val inputStream = contentResolver.openInputStream(uri)
                    val bitmap = BitmapFactory.decodeStream(inputStream)
                    inputStream?.close()
                    if (bitmap != null) {
                        binding.imageOriginal.setImageBitmap(bitmap)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun runOcr() {
        binding.progressIndicator.visibility = android.view.View.VISIBLE
        binding.statusText.text = getString(R.string.status_processing)

        val path = tempBitmapPath ?: imageFilePath
        if (path == null) {
            binding.progressIndicator.visibility = android.view.View.GONE
            binding.statusText.text = getString(R.string.error_no_image)
            return
        }

        val bitmap = BitmapFactory.decodeFile(path)
        if (bitmap == null) {
            val uri = imageUri
            if (uri != null) {
                try {
                    contentResolver.openInputStream(uri)?.use { inputStream ->
                        BitmapFactory.decodeStream(inputStream)?.let { b ->
                            processOfflineOcr(b)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    finishOcr(null)
                }
                return
            }
            finishOcr(null)
            return
        }
        processOfflineOcr(bitmap)
    }

    private fun processOfflineOcr(bitmap: Bitmap?) {
        if (bitmap == null) {
            finishOcr(null)
            return
        }

        val text = OfflineOcr.recognize(this, bitmap)
        finishOcr(text)
    }

    private fun finishOcr(text: String?) {
        binding.progressIndicator.visibility = android.view.View.GONE
        if (text != null && text.isNotBlank()) {
            extractedText = text
            binding.textExtracted.text = extractedText
            binding.editText.setText(extractedText)
            binding.statusText.text = getString(R.string.status_ocr_done)
        } else {
            binding.statusText.text = getString(R.string.offline_data_missing)
            Toast.makeText(
                this,
                getString(R.string.offline_data_missing),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun checkStorageAndSavePdf(includeImage: Boolean) {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQUEST_STORAGE_SAVE
            )
        } else {
            promptFileNameAndGeneratePdf(includeImage)
        }
    }

    private fun promptFileNameAndGeneratePdf(includeImage: Boolean) {
        val dialog = MaterialAlertDialogBuilder(this)
        dialog.setTitle(getString(R.string.dialog_save_title))
        val edit = android.widget.EditText(this)
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val defaultName = "screenshot_$timeStamp"
        edit.setText(if (includeImage) "$defaultName.pdf" else "${defaultName}_texte.pdf")
        dialog.setView(edit)
        dialog.setPositiveButton(getString(R.string.btn_save_pdf)) { _, _ ->
            val fileName = edit.text.toString().trim()
            val finalName = if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf"
            generatePdf(finalName, includeImage)
        }
        dialog.setNegativeButton("Annuler") { _, _ -> }
        dialog.show()
    }

    private fun generatePdf(fileName: String, includeImage: Boolean) {
        binding.progressIndicator.visibility = android.view.View.VISIBLE
        binding.statusText.text = getString(R.string.status_processing)

        val formattedText = binding.editText.text.toString().trim()

        val pdfDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
        if (pdfDir == null) {
            binding.progressIndicator.visibility = android.view.View.GONE
            binding.statusText.text = getString(R.string.error_pdf_failed)
            return
        }

        val pdfFile = File(pdfDir, fileName)

        java.lang.Thread(Runnable {
            try {
                if (includeImage) {
                    PdfGenerator.createPdf(
                        context = this@ResultActivity,
                        pdfFile = pdfFile,
                        originalImagePath = tempBitmapPath ?: imageFilePath,
                        originalImageUri = imageUri,
                        extractedText = extractedText,
                        formattedText = formattedText
                    )
                } else {
                    PdfGenerator.createTextOnlyPdf(
                        context = this@ResultActivity,
                        pdfFile = pdfFile,
                        extractedText = extractedText,
                        formattedText = formattedText
                    )
                }

                runOnUiThread {
                    generatedPdfFile = pdfFile
                    binding.progressIndicator.visibility = android.view.View.GONE
                    binding.statusText.text = getString(R.string.status_pdf_ready)
                    Toast.makeText(
                        this@ResultActivity,
                        "PDF enregistré : ${pdfFile.absolutePath}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    binding.progressIndicator.visibility = android.view.View.GONE
                    binding.statusText.text = getString(R.string.error_pdf_failed)
                    Toast.makeText(
                        this@ResultActivity,
                        "Échec PDF : ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }).start()
    }

    private fun copyTextToClipboard() {
        val text = binding.editText.text.toString().trim()
        if (text.isBlank()) {
            Toast.makeText(this, "Aucun texte à copier.", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("texte_ocr", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(this, getString(R.string.text_copied), Toast.LENGTH_SHORT).show()
    }

    private fun shareTextOnly() {
        val text = binding.editText.text.toString().trim()
        if (text.isBlank()) {
            Toast.makeText(this, "Aucun texte à partager.", Toast.LENGTH_SHORT).show()
            return
        }

        val sendIntent = Intent(Intent.ACTION_SEND)
        sendIntent.type = "text/plain"
        sendIntent.putExtra(Intent.EXTRA_SUBJECT, "Texte extrait de la capture d'écran")
        sendIntent.putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(sendIntent, "Envoyer le texte par mail"))
    }

    private fun sharePdf() {
        val file = generatedPdfFile
        if (file == null) {
            Toast.makeText(this, "Aucun PDF généré pour le moment.", Toast.LENGTH_SHORT).show()
            return
        }

        val pdfUri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )

        val shareIntent = Intent(Intent.ACTION_SEND)
        shareIntent.type = "application/pdf"
        shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri)
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(shareIntent, "Partager le PDF"))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_STORAGE_SAVE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Permission accordée, recliquez sur Enregistrer.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Permission stockage refusée", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}

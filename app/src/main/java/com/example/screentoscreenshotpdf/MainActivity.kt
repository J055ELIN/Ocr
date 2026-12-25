package com.example.screentoscreenshotpdf

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.screentoscreenshotpdf.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    companion object {
        const val REQUEST_IMAGE_PICK = 1001
        const val REQUEST_CAMERA = 1002
        const val REQUEST_PERMISSIONS = 1003

        const val EXTRA_IMAGE_URI = "image_uri"
        const val EXTRA_IMAGE_FILE_PATH = "image_file_path"
        const val EXTRA_TEMP_BITMAP_PATH = "temp_bitmap_path"
        const val EXTRA_OCR_MODE = "ocr_mode"
    }

    enum class OcrMode {
        ONLINE, OFFLINE
    }

    private var selectedImageUri: Uri? = null
    private var selectedImageFile: File? = null
    private var selectedBitmap: Bitmap? = null

    private var ocrMode: OcrMode = OcrMode.ONLINE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.radioOcrMode.setOnCheckedChangeListener { _, checkedId ->
            ocrMode = when (checkedId) {
                R.id.radioOffline -> OcrMode.OFFLINE
                else -> OcrMode.ONLINE
            }
        }

        UpdateChecker.check(this, 2, "1.1")

        binding.buttonChooseImage.setOnClickListener {
            checkPermissionsAndPickImage()
        }

        binding.buttonTakePhoto.setOnClickListener {
            checkPermissionsAndTakePhoto()
        }

        handleIncomingImage(intent)
    }

    private fun handleIncomingImage(intent: Intent?) {
        val action = intent?.action
        val type = intent?.type
        if (Intent.ACTION_SEND == action && type != null && type.startsWith("image/")) {
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uri ->
                selectedImageUri = uri
                loadBitmapFromUri(uri)
                Toast.makeText(this, "Image reçue depuis le partage", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkPermissionsAndPickImage() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                REQUEST_PERMISSIONS
            )
        } else {
            openImagePicker()
        }
    }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
        intent.type = "image/*"
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        startActivityForResult(Intent.createChooser(intent, "Choisir une image"), REQUEST_IMAGE_PICK)
    }

    private fun checkPermissionsAndTakePhoto() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                REQUEST_PERMISSIONS
            )
        } else {
            takePhoto()
        }
    }

    private fun takePhoto() {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        intent.resolveActivity(packageManager)?.let {
            val photoFile = createImageFile()
            if (photoFile != null) {
                selectedImageFile = photoFile
                val photoUri = FileProvider.getUriForFile(
                    this,
                    "${packageName}.fileprovider",
                    photoFile
                )
                intent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
                startActivityForResult(intent, REQUEST_CAMERA)
            }
        }
    }

    private fun createImageFile(): File? {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        return if (storageDir != null) {
            File(storageDir, "screenshot_$timeStamp.jpg")
        } else {
            null
        }
    }

    private fun loadBitmapFromUri(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            selectedBitmap = bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Impossible de charger l'image", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode != Activity.RESULT_OK) return

        when (requestCode) {
            REQUEST_IMAGE_PICK -> {
                data?.data?.let { uri ->
                    selectedImageUri = uri
                    selectedImageFile = null
                    loadBitmapFromUri(uri)
                    navigateToResult()
                }
            }
            REQUEST_CAMERA -> {
                selectedImageFile?.let { file ->
                    selectedImageUri = FileProvider.getUriForFile(
                        this,
                        "${packageName}.fileprovider",
                        file
                    )
                    loadBitmapFromUri(selectedImageUri!!)
                    navigateToResult()
                }
            }
        }
    }

    private fun navigateToResult() {
        selectedBitmap?.let { bitmap ->
            val intent = Intent(this, ResultActivity::class.java)
            intent.putExtra(EXTRA_IMAGE_URI, selectedImageUri?.toString())
            intent.putExtra(EXTRA_IMAGE_FILE_PATH, selectedImageFile?.absolutePath)

            saveBitmapToTempFile(bitmap)?.let { tempFile ->
                intent.putExtra(EXTRA_TEMP_BITMAP_PATH, tempFile.absolutePath)
            }

            intent.putExtra(EXTRA_OCR_MODE, ocrMode.name)

            startActivity(intent)
        } ?: run {
            Toast.makeText(this, getString(R.string.error_no_image), Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmapToTempFile(bitmap: Bitmap): File? {
        return try {
            val file = File(cacheDir, "temp_bitmap.png")
            val outputStream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, outputStream)
            outputStream.flush()
            outputStream.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_PERMISSIONS -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "Permission accordée", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Permission refusée", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

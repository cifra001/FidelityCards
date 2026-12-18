package com.fidelity.cards.ui.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.fidelity.cards.R
import com.fidelity.cards.utils.AppPreferences
import com.fidelity.cards.utils.ImageUtils
import com.fidelity.cards.utils.LocaleHelper
import com.fidelity.cards.utils.MediaThumbnailUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Full-screen CameraX capture activity.
 *
 * Extras in:
 *   EXTRA_TARGET  — "front" | "back"  (used to name the output file)
 *
 * Result:
 *   RESULT_OK  + EXTRA_PHOTO_PATH — absolute path of the captured JPEG
 *   RESULT_CANCELED — user pressed back / error
 */
class CameraXActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TARGET     = "cx_target"
        const val EXTRA_PHOTO_PATH = "cx_photo_path"
    }

    private lateinit var previewView: PreviewView
    private lateinit var btnCapture: ImageButton
    private lateinit var btnClose:   ImageButton
    private lateinit var ivThumbnail: ImageView

    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService

    private var target = "front"

    // ── Permission launcher ────────────────────────────────────────────────

    // Optional permission, only needed for the gallery thumbnail. Asked once, after the
    // camera permission has been resolved (two permission dialogs must not overlap).
    private val mediaPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) loadGalleryThumbnail() }

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) { startCamera(); setupGalleryThumbnail() }
        else {
            Toast.makeText(this, R.string.camera_denied, Toast.LENGTH_SHORT).show()
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    // ── Lifecycle ──────────────────────────────────────────────────────────

    override fun attachBaseContext(base: android.content.Context) =
        super.attachBaseContext(LocaleHelper.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camerax)

        target = intent.getStringExtra(EXTRA_TARGET) ?: "front"

        previewView  = findViewById(R.id.cameraPreviewView)
        btnCapture   = findViewById(R.id.btnCameraCapture)
        btnClose     = findViewById(R.id.btnCameraClose)
        ivThumbnail  = findViewById(R.id.ivCameraThumbnail)

        cameraExecutor = Executors.newSingleThreadExecutor()

        btnCapture.setOnClickListener { takePhoto() }
        btnClose.setOnClickListener   { setResult(RESULT_CANCELED); finish() }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) { startCamera(); setupGalleryThumbnail() }
        else permLauncher.launch(Manifest.permission.CAMERA)
    }

    // ── Gallery thumbnail ──────────────────────────────────────────────────

    private fun mediaPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            Manifest.permission.READ_MEDIA_IMAGES
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun setupGalleryThumbnail() {
        val perm = mediaPermission()
        when {
            ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED ->
                loadGalleryThumbnail()
            !AppPreferences.wasMediaPermissionAsked(this) -> {
                AppPreferences.setMediaPermissionAsked(this, true)
                mediaPermLauncher.launch(perm)
            }
            // Already asked and refused: simply no thumbnail
        }
    }

    private fun loadGalleryThumbnail() {
        lifecycleScope.launch {
            val thumb: Bitmap? = withContext(Dispatchers.IO) {
                MediaThumbnailUtils.getLastPhotoThumbnail(this@CameraXActivity)
            }
            if (thumb != null) {
                ivThumbnail.setImageBitmap(thumb)
                ivThumbnail.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    // ── Camera setup ───────────────────────────────────────────────────────

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            try {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                Toast.makeText(this, R.string.camera_denied, Toast.LENGTH_SHORT).show()
                setResult(RESULT_CANCELED)
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // ── Capture ────────────────────────────────────────────────────────────

    private fun takePhoto() {
        val capture = imageCapture ?: return
        val outFile = ImageUtils.createImageFile(this, target.uppercase())
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()

        btnCapture.isEnabled = false

        capture.takePicture(outputOptions, cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    runOnUiThread {
                        btnCapture.isEnabled = true
                        val resultIntent = Intent().putExtra(EXTRA_PHOTO_PATH, outFile.absolutePath)
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    }
                }
                override fun onError(exc: ImageCaptureException) {
                    runOnUiThread {
                        btnCapture.isEnabled = true
                        Toast.makeText(this@CameraXActivity,
                            getString(R.string.image_error), Toast.LENGTH_SHORT).show()
                    }
                }
            })
    }
}

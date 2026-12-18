package com.fidelity.cards.ui.add

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.fidelity.cards.R
import com.fidelity.cards.data.model.FidelityCard
import com.fidelity.cards.databinding.ActivityAddCardBinding
import com.fidelity.cards.ui.camera.CameraXActivity
import com.fidelity.cards.ui.main.MainViewModel
import com.fidelity.cards.utils.BarcodeImageGenerator
import com.fidelity.cards.utils.BarcodeUtils
import com.fidelity.cards.utils.ImageUtils
import com.fidelity.cards.utils.LocaleHelper
import com.yalantis.ucrop.UCrop
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@AndroidEntryPoint
class AddCardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddCardBinding
    private val vm: MainViewModel by viewModels()

    companion object {
        const val EXTRA_COMPANY_ID    = "co_id"
        const val EXTRA_COMPANY_TITLE = "co_title"
        const val EXTRA_COMPANY_FRONT = "co_front"
        const val EXTRA_UPDATE_ID     = "upd_id"
        const val EXTRA_UPDATE_SOURCE = "upd_src"
    }

    // ── State ──────────────────────────────────────────────────────────────
    private var isPreset      = false
    private var companyId: Long? = null
    private var presetTitle: String? = null
    private var presetFront: String? = null
    private var isUpdateMode  = false
    private var updateCardId  = -1L

    private var frontPath: String? = null
    private var backPath: String?  = null

    private var cameraTarget    = "front"
    private var barcodeOnlyMode = false

    // Track the title that was current when back image was loaded
    private var titleAtBackLoad: String? = null

    // ── Launchers ──────────────────────────────────────────────────────────

    /**
     * CameraX launcher — replaces the old ACTION_IMAGE_CAPTURE launcher.
     * Returns the saved file path via CameraXActivity.EXTRA_PHOTO_PATH.
     */
    private val cameraXLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val path = result.data?.getStringExtra(CameraXActivity.EXTRA_PHOTO_PATH)
            if (path != null) confirmPhoto(path)
        }
    }

    private val galleryFrontLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { saveFromGalleryThenCrop(it, "front") } }

    private val galleryBackLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { saveFromGalleryThenCrop(it, "back") } }

    private val cropLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val resultUri = UCrop.getOutput(result.data ?: return@registerForActivityResult)
        if (result.resultCode == RESULT_OK && resultUri != null) {
            applyImageAfterCrop(resultUri.path ?: return@registerForActivityResult)
        } else if (result.resultCode == UCrop.RESULT_ERROR) {
            val error = UCrop.getError(result.data!!)
            Toast.makeText(this, getString(R.string.crop_error, error?.message ?: ""), Toast.LENGTH_SHORT).show()
        }
    }

    // ── Lifecycle ──────────────────────────────────────────────────────────

    override fun attachBaseContext(base: android.content.Context) =
        super.attachBaseContext(LocaleHelper.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddCardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        updateCardId = intent.getLongExtra(EXTRA_UPDATE_ID, -1L)
        isUpdateMode = updateCardId != -1L

        if (isUpdateMode) { handleUpdateMode(); return }

        companyId   = intent.getLongExtra(EXTRA_COMPANY_ID, -1L).takeIf { it != -1L }
        presetTitle = intent.getStringExtra(EXTRA_COMPANY_TITLE)
        presetFront = intent.getStringExtra(EXTRA_COMPANY_FRONT)
        isPreset    = companyId != null

        setupUi()
    }

    // ── Update mode ────────────────────────────────────────────────────────

    private fun handleUpdateMode() {
        binding.groupFront.visibility       = View.GONE
        binding.etTitle.visibility          = View.GONE
        binding.groupBarcodeMode.visibility = View.VISIBLE
        binding.tvStepLabel.text            = getString(R.string.update_back)
        binding.btnSave.visibility          = View.GONE
        cameraTarget = "back"
        val src = intent.getIntExtra(EXTRA_UPDATE_SOURCE, 0)
        if (src == 0) launchCameraX() else galleryBackLauncher.launch("image/*")
    }

    // ── Normal add mode ────────────────────────────────────────────────────

    private fun setupUi() {
        if (isPreset) {
            binding.etTitle.setText(presetTitle)
            binding.etTitle.isEnabled = false
            binding.tvStepLabel.text  = getString(R.string.add_back_only)
            binding.groupFront.visibility  = View.VISIBLE
            binding.btnAddFront.visibility = View.GONE
            presetFront?.let { path ->
                Glide.with(this).load(File(path)).centerCrop().into(binding.ivFrontPreview)
            }
            binding.groupBarcodeMode.visibility = View.VISIBLE
            binding.btnAddBack.isEnabled = true

        } else {
            binding.tvStepLabel.text = getString(R.string.add_new_card)
            binding.groupFront.visibility  = View.VISIBLE
            binding.btnAddFront.visibility = View.VISIBLE
            binding.btnAddFront.setOnClickListener { pickSource("front") }

            binding.groupBarcodeMode.visibility = View.VISIBLE
            updateBackButtonState()

            binding.etTitle.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    updateBackButtonState()
                    if (!backPath.isNullOrEmpty()) {
                        val newTitle = s.toString().trim()
                        if (newTitle != titleAtBackLoad && newTitle.isNotEmpty()) {
                            warnTitleChangedAfterBack()
                        }
                    }
                }
            })
        }

        binding.btnAddBack.setOnClickListener  { pickBackWithModeDialog() }
        binding.btnSave.setOnClickListener     { saveCard() }
        binding.btnCancel.setOnClickListener   { finish() }
    }

    // ── Enable back button only when title is present ─────────────────────

    private fun updateBackButtonState() {
        val hasTitle = binding.etTitle.text.toString().trim().isNotEmpty()
        binding.btnAddBack.isEnabled = hasTitle
        binding.btnAddBack.alpha = if (hasTitle) 1.0f else 0.4f
    }

    // ── Warn if title changes after back was loaded ───────────────────────

    private var warnShown = false

    private fun warnTitleChangedAfterBack() {
        if (warnShown) return
        warnShown = true
        AlertDialog.Builder(this)
            .setTitle(R.string.title_changed_title)
            .setMessage(R.string.title_changed_msg)
            .setPositiveButton(R.string.title_changed_confirm) { _, _ ->
                backPath = null
                titleAtBackLoad = null
                warnShown = false
                binding.ivBackPreview.setImageResource(0)
                binding.ivBackPreview.setBackgroundResource(R.drawable.bg_image_placeholder)
                Toast.makeText(this, R.string.back_cleared, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.title_changed_revert) { _, _ ->
                binding.etTitle.setText(titleAtBackLoad)
                binding.etTitle.setSelection(titleAtBackLoad?.length ?: 0)
                warnShown = false
            }
            .setCancelable(false)
            .show()
    }

    // ── Pick source ────────────────────────────────────────────────────────

    private fun pickSource(target: String) {
        cameraTarget = target
        if (!com.fidelity.cards.utils.AppPreferences.isSeparateGallery(this)) {
            launchCameraX()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.image_source)
            .setItems(arrayOf(getString(R.string.from_camera), getString(R.string.from_gallery))) { _, i ->
                if (i == 0) launchCameraX()
                else if (target == "front") galleryFrontLauncher.launch("image/*")
                else galleryBackLauncher.launch("image/*")
            }.show()
    }

    private fun pickBackWithModeDialog() {
        cameraTarget = "back"
        val separateGallery = com.fidelity.cards.utils.AppPreferences.isSeparateGallery(this)

        fun pickImageSource(onCamera: () -> Unit, onGallery: () -> Unit) {
            if (!separateGallery) {
                onCamera()
            } else {
                AlertDialog.Builder(this)
                    .setTitle(R.string.image_source)
                    .setItems(arrayOf(getString(R.string.from_camera), getString(R.string.from_gallery))) { _, i ->
                        if (i == 0) onCamera() else onGallery()
                    }.show()
            }
        }

        if (!com.fidelity.cards.utils.AppPreferences.isBackFullMode(this)) {
            barcodeOnlyMode = true
            pickImageSource(
                onCamera  = { launchCameraX() },
                onGallery = { galleryBackLauncher.launch("image/*") }
            )
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.back_mode_title)
            .setItems(arrayOf(getString(R.string.back_mode_full), getString(R.string.back_mode_barcode))) { _, which ->
                barcodeOnlyMode = (which == 1)
                pickImageSource(
                    onCamera  = { launchCameraX() },
                    onGallery = { galleryBackLauncher.launch("image/*") }
                )
            }.show()
    }

    // ── CameraX ────────────────────────────────────────────────────────────

    /**
     * Launches CameraXActivity instead of the system camera intent.
     * The result includes the saved file path directly — no FileProvider dance needed.
     */
    private fun launchCameraX() {
        val intent = Intent(this, CameraXActivity::class.java)
            .putExtra(CameraXActivity.EXTRA_TARGET, cameraTarget)
        cameraXLauncher.launch(intent)
    }

    private fun confirmPhoto(path: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_photo)
            .setMessage(R.string.use_or_retake)
            .setPositiveButton(R.string.use_photo) { _, _ -> launchCrop(Uri.fromFile(File(path))) }
            .setNegativeButton(R.string.retake)    { _, _ -> launchCameraX() }
            .show()
    }

    // ── Gallery ────────────────────────────────────────────────────────────

    private fun saveFromGalleryThenCrop(uri: Uri, target: String) {
        cameraTarget = target
        lifecycleScope.launch {
            val dest = ImageUtils.createImageFile(this@AddCardActivity, target.uppercase())
            val ok   = withContext(Dispatchers.IO) {
                ImageUtils.saveUriToFile(this@AddCardActivity, uri, dest)
            }
            if (ok) launchCrop(Uri.fromFile(dest))
            else Toast.makeText(this@AddCardActivity, R.string.image_error, Toast.LENGTH_SHORT).show()
        }
    }

    // ── UCrop ──────────────────────────────────────────────────────────────

    private fun launchCrop(sourceUri: Uri) {
        val destFile = ImageUtils.createImageFile(this, "${cameraTarget.uppercase()}_CROP")
        val destUri  = Uri.fromFile(destFile)
        val options  = UCrop.Options().apply {
            setToolbarTitle(if (cameraTarget == "front") getString(R.string.crop_front) else getString(R.string.crop_back))
            setFreeStyleCropEnabled(true)
            setShowCropGrid(true)
            setShowCropFrame(true)
            setStatusBarColor(getColor(R.color.colorPrimaryDark))
            setToolbarColor(getColor(R.color.colorPrimary))
            setActiveControlsWidgetColor(getColor(R.color.colorAccent))
        }
        cropLauncher.launch(UCrop.of(sourceUri, destUri).withOptions(options).getIntent(this))
    }

    // ── After crop ─────────────────────────────────────────────────────────

    private fun applyImageAfterCrop(croppedPath: String) {
        if (cameraTarget == "back") {
            if (barcodeOnlyMode) generateBarcodeCard(croppedPath)
            else verifyBarcode(croppedPath)
        } else {
            frontPath = croppedPath
            Glide.with(this).load(File(croppedPath)).into(binding.ivFrontPreview)
        }
    }

    // ── Barcode/QR card generation ─────────────────────────────────────────

    /**
     * Reads the back photo, auto-detects barcode OR QR code, and generates
     * a styled card image. For QR codes the card uses a square layout.
     */
    private fun generateBarcodeCard(croppedPath: String) {
        val cardTitle = when {
            !presetTitle.isNullOrBlank()                        -> presetTitle!!
            binding.etTitle.text.toString().trim().isNotBlank() -> binding.etTitle.text.toString().trim()
            else -> getString(R.string.app_name)
        }

        val frontForColor = presetFront ?: frontPath

        lifecycleScope.launch {
            binding.btnAddBack.isEnabled = false
            binding.btnSave.isEnabled    = false

            val result = withContext(Dispatchers.IO) {
                try {
                    val destFile = ImageUtils.createImageFile(this@AddCardActivity, "BACK_CARD")
                    BarcodeImageGenerator.generateFromSourceImage(
                        sourcePath     = croppedPath,
                        companyName    = cardTitle,
                        destFile       = destFile,
                        frontImagePath = frontForColor
                    )
                } catch (e: Exception) { null }
            }

            binding.btnAddBack.isEnabled = true
            binding.btnSave.isEnabled    = true

            if (result != null) {
                setBackImage(result)
                Toast.makeText(this@AddCardActivity, R.string.barcode_card_generated, Toast.LENGTH_SHORT).show()
            } else {
                AlertDialog.Builder(this@AddCardActivity)
                    .setTitle(R.string.barcode_bad)
                    .setMessage(R.string.barcode_autocrop_fail)
                    .setPositiveButton(R.string.retake)     { _, _ -> barcodeOnlyMode = true; launchCameraX() }
                    .setNegativeButton(R.string.use_anyway) { _, _ -> setBackImage(croppedPath) }
                    .show()
            }
        }
    }

    // ── Barcode/QR verification (full-card mode) ──────────────────────────

    private fun verifyBarcode(path: String) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { BarcodeUtils.isReadable(path) }
            if (ok) setBackImage(path)
            else AlertDialog.Builder(this@AddCardActivity)
                .setTitle(R.string.barcode_bad)
                .setMessage(R.string.barcode_bad_msg)
                .setPositiveButton(R.string.retake)     { _, _ -> launchCameraX() }
                .setNegativeButton(R.string.use_anyway) { _, _ -> setBackImage(path) }
                .show()
        }
    }

    private fun setBackImage(path: String) {
        backPath = path
        titleAtBackLoad = if (isPreset) presetTitle
                          else binding.etTitle.text.toString().trim()
        warnShown = false

        Glide.with(this).load(File(path)).into(binding.ivBackPreview)
        if (isUpdateMode) {
            vm.updateBackImage(updateCardId, path)
            Toast.makeText(this, R.string.card_updated, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    // ── Save ───────────────────────────────────────────────────────────────

    private fun saveCard() {
        val title = if (isPreset) presetTitle ?: "" else binding.etTitle.text.toString().trim()
        val front = if (isPreset) presetFront else frontPath
        val back  = backPath

        when {
            title.isEmpty()       -> Toast.makeText(this, R.string.title_required, Toast.LENGTH_SHORT).show()
            front.isNullOrEmpty() -> Toast.makeText(this, R.string.front_required, Toast.LENGTH_SHORT).show()
            back.isNullOrEmpty()  -> Toast.makeText(this, R.string.back_required,  Toast.LENGTH_SHORT).show()
            else -> {
                vm.insertCard(FidelityCard(
                    title          = title,
                    frontImagePath = front,
                    backImagePath  = back,
                    companyId      = companyId
                ))
                Toast.makeText(this, R.string.card_saved, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
}

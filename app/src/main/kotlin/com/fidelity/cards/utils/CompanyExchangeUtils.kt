package com.fidelity.cards.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.fidelity.cards.data.model.PresetCompany
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Format for company exchange between FidelityAdmin and FidelityCards.
 *
 * JSON structure written by AdminApp:
 * {
 *   "version": 1,
 *   "exported_at": "2024-01-01T12:00:00",
 *   "source_app": "FidelityAdmin",
 *   "companies": [
 *     {
 *       "id": 1,
 *       "title": "Company Name",
 *       "front_image_b64": "base64encodedimage...",
 *       "is_active": true
 *     }
 *   ]
 * }
 */
object CompanyExchangeUtils {

    private const val TAG = "CompanyExchange"
    const val EXCHANGE_FILE_NAME = "fidelity_companies.json"
    const val FORMAT_VERSION = 1

    // ── Paths ──────────────────────────────────────────────────────────────

    fun getExchangeFileOnDevice(): File {
        val sdcard = android.os.Environment.getExternalStorageDirectory()
        return File(sdcard, "FidelityCards/$EXCHANGE_FILE_NAME")
    }

    /** Documents/FidelityCards/fidelity_companies.json (the path written in the manual). */
    @Suppress("DEPRECATION")
    fun getExchangeFileInDocuments(): File {
        val docs = android.os.Environment.getExternalStoragePublicDirectory(
            android.os.Environment.DIRECTORY_DOCUMENTS)
        return File(docs, "FidelityCards/$EXCHANGE_FILE_NAME")
    }

    fun getExchangeFileInExternalAppDir(context: Context): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, EXCHANGE_FILE_NAME)
    }

    // ── Data class for imported company ────────────────────────────────────

    data class ImportedCompany(
        val title: String,
        val frontImagePath: String,
        val isActive: Boolean
    )

    // ── Parse JSON from URI (user picked file) ─────────────────────────────

    fun parseFromUri(context: Context, uri: Uri): List<ImportedCompany> {
        return try {
            val json = context.contentResolver
                .openInputStream(uri)
                ?.bufferedReader()
                ?.readText()
                ?: run {
                    Log.e(TAG, "Cannot open URI: $uri")
                    return emptyList()
                }
            Log.d(TAG, "JSON length: ${json.length} chars")
            val imageDir = File(context.filesDir, "images/companies")
            parseExportJson(context, json, imageDir)
        } catch (e: Exception) {
            Log.e(TAG, "parseFromUri failed", e)
            emptyList()
        }
    }

    // ── Parse JSON string ──────────────────────────────────────────────────

    fun parseExportJson(
        context: Context,
        json: String,
        imageDir: File
    ): List<ImportedCompany> {
        val result = mutableListOf<ImportedCompany>()
        try {
            imageDir.mkdirs()

            // Accept both:
            //   { "companies": [...] }   <- AdminApp format
            //   [...]                    <- bare array format
            val arr: JSONArray = when {
                json.trimStart().startsWith("[") -> JSONArray(json)
                else -> {
                    val root = JSONObject(json)
                    when {
                        root.has("companies") -> root.getJSONArray("companies")
                        else -> {
                            Log.e(TAG, "JSON has no 'companies' key. Keys: ${root.keys().asSequence().toList()}")
                            return emptyList()
                        }
                    }
                }
            }

            Log.d(TAG, "Parsing ${arr.length()} companies from JSON")

            for (i in 0 until arr.length()) {
                try {
                    val obj = arr.getJSONObject(i)

                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) {
                        Log.w(TAG, "Company $i: empty title, skipping")
                        continue
                    }

                    // Try both key names for image (robustness)
                    val b64 = when {
                        obj.has("front_image_b64")  -> obj.getString("front_image_b64")
                        obj.has("frontImageBase64") -> obj.getString("frontImageBase64")
                        obj.has("image_b64")        -> obj.getString("image_b64")
                        else -> ""
                    }.trim()

                    val isActive = obj.optBoolean("is_active", true)

                    if (b64.isBlank()) {
                        Log.w(TAG, "Company '$title': no image data, skipping")
                        continue
                    }

                    val imgPath = decodeAndSaveImage(b64, imageDir, "company_${i}_${System.nanoTime()}.jpg")
                    if (imgPath == null) {
                        Log.w(TAG, "Company '$title': image decode/save failed, skipping")
                        continue
                    }

                    result.add(ImportedCompany(title, imgPath, isActive))
                    Log.d(TAG, "Company '$title' imported OK -> $imgPath")

                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing company $i", e)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "parseExportJson failed", e)
        }

        Log.d(TAG, "Import complete: ${result.size} companies")
        return result
    }

    // ── Image decode ───────────────────────────────────────────────────────

    private fun decodeAndSaveImage(b64: String, dir: File, name: String): String? {
        return try {
            // Base64.DEFAULT handles newlines in the encoded string
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            if (bytes.isEmpty()) {
                Log.w(TAG, "Base64 decode produced empty bytes")
                return null
            }

            // Decode to Bitmap first to verify it's a valid image
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bmp == null) {
                Log.w(TAG, "BitmapFactory.decodeByteArray returned null (${bytes.size} bytes)")
                // Save raw bytes anyway — might still be usable
                dir.mkdirs()
                val file = File(dir, name)
                file.writeBytes(bytes)
                return file.absolutePath
            }

            // Scale down if too large
            val scaled = scaleBitmap(bmp)
            dir.mkdirs()
            val file = File(dir, name)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            if (scaled !== bmp) scaled.recycle()

            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "decodeAndSaveImage failed: ${e.message}")
            null
        }
    }

    private fun scaleBitmap(bmp: Bitmap, max: Int = 512): Bitmap {
        val w = bmp.width; val h = bmp.height
        if (w <= max && h <= max) return bmp
        val ratio = w.toFloat() / h
        return if (w > h) Bitmap.createScaledBitmap(bmp, max, (max / ratio).toInt(), true)
        else              Bitmap.createScaledBitmap(bmp, (max * ratio).toInt(), max, true)
    }
}

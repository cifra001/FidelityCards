package com.fidelity.cards.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import androidx.palette.graphics.Palette
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a styled loyalty card back image:
 *   - Header band with DOMINANT COLOR extracted from the front image
 *   - Company name in a CONTRASTING color (readable on the background)
 *   - Barcode OR QR code regenerated from the decoded value
 *   - Code value text below
 *
 * v1.5.0: QR codes are rendered as square (equal width/height) and centred;
 *         barcodes keep the original landscape layout.
 */
object BarcodeImageGenerator {

    private const val TAG     = "BarcodeImageGen"
    private const val CARD_W  = 900
    private const val CARD_H  = 560
    private const val RADIUS  = 32f
    private const val PADDING = 36

    private const val HEADER_H  = 110
    // Barcode (linear) dimensions
    private const val BARCODE_W = 820
    private const val BARCODE_H = 260
    // QR code: square, centred
    private const val QR_SIZE   = 300

    // Fallback color if palette extraction fails
    private const val DEFAULT_HEADER_COLOR = 0xFF4CAF50.toInt()

    // ── Public entry point ─────────────────────────────────────────────────

    /**
     * Reads barcode/QR code from [sourcePath], generates a styled card image,
     * and saves it to [destFile].
     *
     * @param frontImagePath optional path to the front image for color extraction
     * @return dest file path on success, null on failure
     */
    fun generateFromSourceImage(
        sourcePath: String,
        companyName: String,
        destFile: File,
        frontImagePath: String? = null
    ): String? {
        return try {
            val sourceBmp = BitmapFactory.decodeFile(sourcePath) ?: return null
            val result    = BarcodeUtils.decode(sourceBmp) ?: return null

            val headerColor = if (!frontImagePath.isNullOrBlank()) {
                extractDominantColor(frontImagePath) ?: DEFAULT_HEADER_COLOR
            } else {
                DEFAULT_HEADER_COLOR
            }

            val isQr = BarcodeUtils.isQrCode(result)
            val cardBmp = if (isQr) {
                renderQrCard(companyName, result.text, headerColor)
            } else {
                renderCard(companyName, result.text, result.barcodeFormat, headerColor)
            } ?: return null

            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { out ->
                cardBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            destFile.absolutePath

        } catch (e: Exception) {
            Log.e(TAG, "generateFromSourceImage failed", e)
            null
        }
    }

    // ── Color extraction ───────────────────────────────────────────────────

    fun extractDominantColor(imagePath: String): Int? {
        return try {
            val bmp = BitmapFactory.decodeFile(imagePath) ?: return null
            val small = Bitmap.createScaledBitmap(bmp, 200, 200, false)
            val palette = Palette.from(small).generate()
            palette.vibrantSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: palette.darkMutedSwatch?.rgb
        } catch (e: Exception) {
            Log.e(TAG, "extractDominantColor failed", e)
            null
        }
    }

    fun contrastingTextColor(bgColor: Int): Int {
        val r = Color.red(bgColor)   / 255.0
        val g = Color.green(bgColor) / 255.0
        val b = Color.blue(bgColor)  / 255.0
        fun linearize(c: Double) = if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        val luminance = 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
        return if (luminance < 0.179) Color.WHITE else Color.BLACK
    }

    // ── Render — linear barcode layout ────────────────────────────────────

    private fun renderCard(
        companyName: String,
        barcodeText: String,
        barcodeFormat: BarcodeFormat,
        headerColor: Int
    ): Bitmap? {
        return try {
            val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawBackground(canvas)
            drawHeader(canvas, companyName, headerColor)
            val barcodeBmp = generateBarcodeBitmap(barcodeText, barcodeFormat)
            if (barcodeBmp != null) drawBarcode(canvas, barcodeBmp)
            drawCodeText(canvas, barcodeText, isQr = false)
            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "renderCard failed", e)
            null
        }
    }

    // ── Render — QR code layout ────────────────────────────────────────────

    /**
     * For QR codes the card height is taller to accommodate the square symbol.
     * Layout:
     *   Header (HEADER_H) | padding | QR square (QR_SIZE × QR_SIZE) centred |
     *   padding | value text | padding
     */
    private fun renderQrCard(
        companyName: String,
        qrText: String,
        headerColor: Int
    ): Bitmap? {
        return try {
            val textSize = 36f
            val cardH = HEADER_H + PADDING + QR_SIZE + PADDING + textSize.toInt() + PADDING + 8
            val bitmap = Bitmap.createBitmap(CARD_W, cardH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Background
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; style = Paint.Style.FILL
            }
            canvas.drawRoundRect(RectF(0f, 0f, CARD_W.toFloat(), cardH.toFloat()), RADIUS, RADIUS, bgPaint)

            // Header (same as barcode card)
            val hPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerColor; style = Paint.Style.FILL }
            canvas.drawRoundRect(RectF(0f, 0f, CARD_W.toFloat(), HEADER_H.toFloat()), RADIUS, RADIUS, hPaint)
            canvas.drawRect(0f, HEADER_H / 2f, CARD_W.toFloat(), HEADER_H.toFloat(), hPaint)

            val textColor = contrastingTextColor(headerColor)
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                this.textSize = 52f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(companyName.uppercase(), CARD_W / 2f, HEADER_H / 2f + headerTextPaint.textSize / 3f, headerTextPaint)

            // QR code bitmap
            val qrBmp = generateQrBitmap(qrText)
            if (qrBmp != null) {
                val left = ((CARD_W - QR_SIZE) / 2).toFloat()
                val top  = (HEADER_H + PADDING).toFloat()
                canvas.drawBitmap(qrBmp, null,
                    RectF(left, top, left + QR_SIZE, top + QR_SIZE), null)
            }

            // Value text below QR
            drawCodeText(canvas, qrText, isQr = true, cardH = cardH, textSizePx = textSize)

            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "renderQrCard failed", e)
            null
        }
    }

    // ── Drawing helpers ────────────────────────────────────────────────────

    private fun drawBackground(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat()), RADIUS, RADIUS, paint)
    }

    private fun drawHeader(canvas: Canvas, companyName: String, headerColor: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headerColor; style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(0f, 0f, CARD_W.toFloat(), HEADER_H.toFloat()), RADIUS, RADIUS, paint)
        canvas.drawRect(0f, HEADER_H / 2f, CARD_W.toFloat(), HEADER_H.toFloat(), paint)

        val textColor = contrastingTextColor(headerColor)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 52f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(companyName.uppercase(), CARD_W / 2f, HEADER_H / 2f + textPaint.textSize / 3f, textPaint)
    }

    private fun generateBarcodeBitmap(text: String, format: BarcodeFormat): Bitmap? {
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
            val matrix: BitMatrix = MultiFormatWriter().encode(text, format, BARCODE_W, BARCODE_H, hints)
            bitmapFromMatrix(matrix, BARCODE_W, BARCODE_H)
        } catch (e: Exception) {
            Log.w(TAG, "Primary encode failed ($format), trying fallback")
            tryFallbackEncode(text)
        }
    }

    private fun generateQrBitmap(text: String): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE, hints)
            bitmapFromMatrix(matrix, QR_SIZE, QR_SIZE)
        } catch (e: Exception) {
            Log.e(TAG, "generateQrBitmap failed", e)
            null
        }
    }

    private fun tryFallbackEncode(text: String): Bitmap? {
        for (fmt in listOf(BarcodeFormat.CODE_128, BarcodeFormat.EAN_13, BarcodeFormat.QR_CODE)) {
            try {
                val matrix = MultiFormatWriter().encode(text, fmt, BARCODE_W, BARCODE_H,
                    mapOf(EncodeHintType.MARGIN to 1))
                return bitmapFromMatrix(matrix, BARCODE_W, BARCODE_H)
            } catch (e: Exception) { /* next */ }
        }
        return null
    }

    private fun bitmapFromMatrix(matrix: BitMatrix, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        for (x in 0 until w)
            for (y in 0 until h)
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        return bmp
    }

    private fun drawBarcode(canvas: Canvas, barcodeBmp: Bitmap) {
        val top  = HEADER_H + PADDING
        val left = ((CARD_W - BARCODE_W) / 2).toFloat()
        canvas.drawBitmap(barcodeBmp, null,
            RectF(left, top.toFloat(), left + BARCODE_W, top + BARCODE_H.toFloat()), null)
    }

    /**
     * Draws the decoded text value below the code symbol.
     * For QR codes the text is placed near the bottom of the (taller) card.
     * Long QR content is truncated with ellipsis to fit on one line.
     */
    private fun drawCodeText(
        canvas: Canvas,
        text: String,
        isQr: Boolean,
        cardH: Int = CARD_H,
        textSizePx: Float = 38f
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = textSizePx
            textAlign = Paint.Align.CENTER
            letterSpacing = if (isQr) 0.05f else 0.15f
        }

        val displayText = if (isQr) {
            // Truncate long QR content to keep it readable
            val maxChars = 30
            if (text.length > maxChars) text.take(maxChars) + "…" else text
        } else {
            text.chunked(3).joinToString(" ")
        }

        val y = if (isQr) {
            (cardH - PADDING / 2).toFloat()
        } else {
            HEADER_H + PADDING + BARCODE_H + PADDING + paint.textSize
        }
        canvas.drawText(displayText, CARD_W / 2f, y, paint)
    }
}

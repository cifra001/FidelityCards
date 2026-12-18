package com.fidelity.cards.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer

object BarcodeUtils {

    /**
     * Returns true if the image at [imagePath] contains a readable barcode or QR code.
     */
    fun isReadable(imagePath: String): Boolean {
        return try {
            val bmp = BitmapFactory.decodeFile(imagePath) ?: return false
            isReadable(bmp)
        } catch (e: Exception) {
            false
        }
    }

    fun isReadable(bmp: Bitmap): Boolean {
        return decode(bmp) != null
    }

    /**
     * Returns true if the detected code is a QR code.
     */
    fun isQrCode(result: Result): Boolean =
        result.barcodeFormat == BarcodeFormat.QR_CODE

    /**
     * Decodes a barcode or QR code from the bitmap.
     * Returns the ZXing [Result] (contains text, format, and result points).
     */
    fun decode(bmp: Bitmap): Result? {
        return try {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            val src = RGBLuminanceSource(bmp.width, bmp.height, px)
            val bin = BinaryBitmap(HybridBinarizer(src))
            val hints = mapOf(DecodeHintType.TRY_HARDER to true)
            MultiFormatReader().decode(bin, hints)
        } catch (e: Exception) {
            null
        }
    }

}

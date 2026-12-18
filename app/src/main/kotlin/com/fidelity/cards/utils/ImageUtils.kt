package com.fidelity.cards.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ImageUtils {
    private const val MAX = 1024
    private const val Q   = 80

    fun createImageFile(context: Context, prefix: String = "IMG"): File {
        val ts  = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val dir = File(context.filesDir, "images").also { it.mkdirs() }
        return File(dir, "${prefix}_$ts.jpg")
    }

    fun saveUriToFile(context: Context, uri: Uri, dest: File): Boolean {
        return try {
            val ins = context.contentResolver.openInputStream(uri) ?: return false
            val bmp = BitmapFactory.decodeStream(ins)
            ins.close()
            if (bmp == null) return false
            val rot = fixRotation(context, uri, bmp)
            val sca = scale(rot)
            FileOutputStream(dest).use { out ->
                sca.compress(Bitmap.CompressFormat.JPEG, Q, out)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun saveBitmapToFile(bmp: Bitmap, dest: File): Boolean {
        return try {
            val sca = scale(bmp)
            FileOutputStream(dest).use { out ->
                sca.compress(Bitmap.CompressFormat.JPEG, Q, out)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun scale(bmp: Bitmap): Bitmap {
        val w = bmp.width
        val h = bmp.height
        if (w <= MAX && h <= MAX) return bmp
        val r = w.toFloat() / h
        return if (w > h) {
            Bitmap.createScaledBitmap(bmp, MAX, (MAX / r).toInt(), true)
        } else {
            Bitmap.createScaledBitmap(bmp, (MAX * r).toInt(), MAX, true)
        }
    }

    private fun fixRotation(ctx: Context, uri: Uri, bmp: Bitmap): Bitmap {
        return try {
            val ins  = ctx.contentResolver.openInputStream(uri) ?: return bmp
            val exif = ExifInterface(ins)
            ins.close()
            val deg = when (exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90  -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg == 0f) bmp
            else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height,
                Matrix().also { it.postRotate(deg) }, true)
        } catch (e: Exception) {
            bmp
        }
    }

    fun delete(path: String) {
        try { File(path).delete() } catch (e: Exception) { /* ignore */ }
    }

    /**
     * True if [path] is a logo stored in images/companies/. Those files are shared
     * between the company and every card created from it, so they must never be
     * deleted together with a single card.
     */
    fun isCompanyImage(context: Context, path: String): Boolean = try {
        val dir = File(context.filesDir, "images/companies").canonicalPath + File.separator
        File(path).canonicalPath.startsWith(dir)
    } catch (e: Exception) {
        false
    }
}

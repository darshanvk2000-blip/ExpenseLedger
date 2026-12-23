package com.graduation.expenseledger.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Manages bill/receipt camera photo files in app-private storage via FileProvider.
 */
object BillStorage {

    private const val BILLS_DIR = "bills"
    private const val MAX_SAVED_DIMENSION = 1600

    data class CaptureTarget(
        val file: File,
        val contentUri: Uri
    )

    fun createCaptureTarget(context: Context): CaptureTarget {
        val dir = File(context.filesDir, BILLS_DIR).apply { mkdirs() }
        val file = File(dir, "bill_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return CaptureTarget(file = file, contentUri = uri)
    }

    /**
     * Downscales overly large camera photos in place so saved bills stay sharp for reading
     * while consuming minimal device storage.
     */
    fun optimizeCapturedBill(file: File): String {
        if (!file.exists() || file.length() == 0L) return ""
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return file.absolutePath

            if (bounds.outWidth > MAX_SAVED_DIMENSION || bounds.outHeight > MAX_SAVED_DIMENSION) {
                var sample = 1
                while (
                    bounds.outWidth / sample > MAX_SAVED_DIMENSION ||
                    bounds.outHeight / sample > MAX_SAVED_DIMENSION
                ) {
                    sample *= 2
                }
                val decoded = BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )
                if (decoded != null) {
                    FileOutputStream(file).use { fos ->
                        decoded.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    decoded.recycle()
                }
            }
        } catch (_: Exception) {
            // Keep original captured file if downscaling fails
        }
        return file.absolutePath
    }

    fun loadScaledBitmap(path: String?, maxDimensionPx: Int): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (
                bounds.outWidth / sample > maxDimensionPx * 2 ||
                bounds.outHeight / sample > maxDimensionPx * 2
            ) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } catch (_: Exception) {
            null
        }
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            File(path).delete()
        } catch (_: Exception) {
            // Ignore cleanup errors
        }
    }
}

package com.graduation.expenseledger.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Safely copies and downsamples a user-selected image from local storage into app-private storage,
 * and renders circular bitmaps for the profile dialog and top toolbar.
 */
object AvatarStorage {

    private const val MAX_AVATAR_DIMENSION = 512

    fun saveAvatarFromUri(context: Context, uri: Uri, userId: Long): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > MAX_AVATAR_DIMENSION * 2 ||
                bounds.outHeight / sampleSize > MAX_AVATAR_DIMENSION * 2
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val cropped = centerCropSquare(decoded)
            if (cropped !== decoded) decoded.recycle()

            val scaled = if (cropped.width > MAX_AVATAR_DIMENSION) {
                Bitmap.createScaledBitmap(cropped, MAX_AVATAR_DIMENSION, MAX_AVATAR_DIMENSION, true)
                    .also { if (it !== cropped) cropped.recycle() }
            } else {
                cropped
            }

            val outFile = File(context.filesDir, "profile_avatar_$userId.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            scaled.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun loadCircularBitmap(avatarPath: String?, targetSizePx: Int): Bitmap? {
        if (avatarPath.isNullOrBlank()) return null
        val file = File(avatarPath)
        if (!file.exists()) return null

        return try {
            val raw = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            return cropToCircularBitmap(raw, targetSizePx)
        } catch (_: Exception) {
            null
        }
    }

    fun loadCircularBitmapFromUri(context: Context, uri: Uri, targetSizePx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > targetSizePx * 2 ||
                bounds.outHeight / sampleSize > targetSizePx * 2
            ) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            cropToCircularBitmap(raw, targetSizePx)
        } catch (_: Exception) {
            null
        }
    }

    private fun cropToCircularBitmap(raw: Bitmap, targetSizePx: Int): Bitmap {
        val square = centerCropSquare(raw)
        if (square !== raw) raw.recycle()

        val scaled = Bitmap.createScaledBitmap(square, targetSizePx, targetSizePx, true)
        if (scaled !== square) square.recycle()

        val output = Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, targetSizePx, targetSizePx)
        val radius = targetSizePx / 2f

        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawCircle(radius, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, rect, rect, paint)
        scaled.recycle()
        return output
    }

    fun deleteAvatar(avatarPath: String?) {
        if (avatarPath.isNullOrBlank()) return
        try {
            File(avatarPath).delete()
        } catch (_: Exception) {
            // Ignore cleanup errors
        }
    }

    private fun centerCropSquare(source: Bitmap): Bitmap {
        val size = min(source.width, source.height)
        val xOffset = (source.width - size) / 2
        val yOffset = (source.height - size) / 2
        return Bitmap.createBitmap(source, xOffset, yOffset, size, size)
    }
}

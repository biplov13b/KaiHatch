package com.biplov.kaihatch.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A photo scaled for the screen and turned the right way up. [width] and [height] are the photo's own. */
class DecodedPhoto(val bitmap: Bitmap, val width: Int, val height: Int)

/**
 * Decodes [bytes] no larger than [maxWidth] x [maxHeight], so big photos stay cheap to show.
 * Returns null when the photo is damaged or this phone does not support its format.
 */
fun decodePhoto(bytes: ByteArray, maxWidth: Int, maxHeight: Int): DecodedPhoto? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        decodeWithImageDecoder(bytes, maxWidth, maxHeight)
    } else {
        decodeWithBitmapFactory(bytes, maxWidth, maxHeight)
    }
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

private fun fitScale(width: Int, height: Int, maxWidth: Int, maxHeight: Int): Float =
    min(1f, min(maxWidth.toFloat() / width, maxHeight.toFloat() / height))

/** ImageDecoder applies the photo's own rotation. */
@RequiresApi(Build.VERSION_CODES.P)
private fun decodeWithImageDecoder(bytes: ByteArray, maxWidth: Int, maxHeight: Int): DecodedPhoto {
    var width = 0
    var height = 0
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        width = info.size.width
        height = info.size.height
        val scale = fitScale(width, height, maxWidth, maxHeight)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSize(
            max(1, (width * scale).roundToInt()),
            max(1, (height * scale).roundToInt())
        )
    }
    return DecodedPhoto(bitmap, width, height)
}

/** Android 7 and 8: scale while decoding, then apply the rotation the camera saved. */
internal fun decodeWithBitmapFactory(bytes: ByteArray, maxWidth: Int, maxHeight: Int): DecodedPhoto? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val orientation = try {
        ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
    }
    val isSideways = orientation in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270
    val width = if (isSideways) bounds.outHeight else bounds.outWidth
    val height = if (isSideways) bounds.outWidth else bounds.outHeight

    val scale = fitScale(width, height, maxWidth, maxHeight)
    var sample = 1
    while (scale * sample * 2 <= 1f) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: return null

    val rest = fitScale(
        if (isSideways) decoded.height else decoded.width,
        if (isSideways) decoded.width else decoded.height,
        maxWidth,
        maxHeight
    )
    matrix.postScale(rest, rest)
    val bitmap = if (matrix.isIdentity) {
        decoded
    } else {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }
    return DecodedPhoto(bitmap, width, height)
}

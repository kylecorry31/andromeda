package com.kylecorry.andromeda.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import androidx.core.graphics.createBitmap

object QR {
    fun encode(
        text: String,
        width: Int,
        height: Int,
        errorCorrection: QRErrorCorrection = QRErrorCorrection.M
    ): Bitmap {
        val hints = buildMap {
            put(EncodeHintType.ERROR_CORRECTION, mapErrorCorrectionLevel(errorCorrection))
            // WHY: Specifying the character set makes the QR code larger, so only do it when the default can't be used
            if (!Charsets.ISO_8859_1.newEncoder().canEncode(text)) {
                put(EncodeHintType.CHARACTER_SET, Charsets.UTF_8.name())
            }
        }
        val qr = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, width, height, hints)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (qr.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        val bitmap = createBitmap(width, height)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    fun decode(image: Bitmap, highAccuracy: Boolean = false): String? {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val binaryBitmap =
            BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels)))
        return try {
            val hints = if (highAccuracy) {
                mapOf(DecodeHintType.TRY_HARDER to true)
            } else {
                null
            }
            val result = QRCodeReader().decode(binaryBitmap, hints)
            result.text
        } catch (e: Exception) {
            null
        }
    }

    private fun mapErrorCorrectionLevel(errorCorrection: QRErrorCorrection): String {
        return when (errorCorrection) {
            QRErrorCorrection.L -> ErrorCorrectionLevel.L
            QRErrorCorrection.M -> ErrorCorrectionLevel.M
            QRErrorCorrection.Q -> ErrorCorrectionLevel.Q
            QRErrorCorrection.H -> ErrorCorrectionLevel.H
        }.toString()
    }
}
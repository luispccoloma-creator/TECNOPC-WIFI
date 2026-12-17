package com.tecnopc.wifi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

data class WifiCreds(val ssid: String, val password: String?, val security: String)

/**
 * Android no deja que una app lea las claves guardadas. Lo que sí se puede hacer:
 * en Ajustes → WiFi → tu red → Compartir, el teléfono muestra un código QR con la clave.
 * Esta clase lee ese QR desde una captura de pantalla y extrae la clave.
 */
object WifiQr {

    /** Convierte el texto del QR ("WIFI:T:WPA;S:red;P:clave;;") en datos legibles. */
    fun parse(text: String): WifiCreds? {
        if (!text.startsWith("WIFI:", ignoreCase = true)) return null
        val body = text.substring(5)
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (c == '\\' && i + 1 < body.length) {
                sb.append(body[i + 1])
                i += 2
                continue
            }
            if (c == ';') {
                parts += sb.toString()
                sb.setLength(0)
            } else {
                sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty()) parts += sb.toString()

        val fields = HashMap<String, String>()
        for (p in parts) {
            if (!p.contains(':')) continue
            fields[p.substringBefore(':').uppercase()] = p.substringAfter(':')
        }
        val ssid = fields["S"] ?: return null
        val security = when (fields["T"]?.uppercase()) {
            "WPA", "WPA2", "WPA3", "SAE" -> "WPA/WPA2/WPA3"
            "WEP" -> "WEP"
            "NOPASS", null, "" -> "Abierta (sin clave)"
            else -> fields["T"] ?: ""
        }
        return WifiCreds(ssid, fields["P"]?.takeIf { it.isNotEmpty() }, security)
    }

    /** Busca un QR de WiFi dentro de una imagen (por ejemplo, una captura de pantalla). */
    fun readFromImage(ctx: Context, uri: Uri): WifiCreds? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2600) sample *= 2
            val bmp = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null
            val text = decode(bmp) ?: return null
            parse(text)
        } catch (e: Throwable) {
            null
        }
    }

    private fun decode(bmp: Bitmap): String? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val src = RGBLuminanceSource(w, h, px)
        val hints = mapOf<DecodeHintType, Any>(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        )
        // Se prueba normal y en negativo (algunos teléfonos muestran el QR con colores invertidos).
        for (s in listOf<LuminanceSource>(src, src.invert())) {
            try {
                return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(s)), hints).text
            } catch (e: Exception) {
            }
        }
        return null
    }
}

package com.skullz.pdf.pdf

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * Recolor engine matching desktop Skullz PDF semantics:
 * - lightColor maps white/background pixels (#FFFFFF)
 * - darkColor maps black/ink pixels (#000000)
 * - reverseVideo swaps lightColor and darkColor
 * - keepHue preserves image/diagram hue & saturation while remapping luminance
 */
object RecolorProcessor {

    /**
     * Fast GPU-friendly Compose ColorMatrix for standard recolor (when keepHue is false).
     * Zero pixel-loop overhead.
     */
    fun buildColorMatrixValues(
        lightColor: Int,
        darkColor: Int,
        reverseVideo: Boolean
    ): FloatArray {
        val bg = if (reverseVideo) darkColor else lightColor
        val fg = if (reverseVideo) lightColor else darkColor

        val lr = Color.red(bg) / 255f
        val lg = Color.green(bg) / 255f
        val lb = Color.blue(bg) / 255f

        val dr = Color.red(fg) / 255f
        val dg = Color.green(fg) / 255f
        val db = Color.blue(fg) / 255f

        // Weighted luminance coefficients (Rec. 601)
        val wr = 0.299f
        val wg = 0.587f
        val wb = 0.114f

        val sr = lr - dr
        val sg = lg - dg
        val sb = lb - db

        return floatArrayOf(
            sr * wr, sr * wg, sr * wb, 0f, dr * 255f,
            sg * wr, sg * wg, sg * wb, 0f, dg * 255f,
            sb * wr, sb * wg, sb * wb, 0f, db * 255f,
            0f,      0f,      0f,      1f, 0f
        )
    }

    /**
     * Pixel-level keep-hue recolor that preserves color hues in diagrams and photos
     * while remapping luminance between darkColor and lightColor (Zathura-style).
     */
    fun applyKeepHue(
        source: Bitmap,
        lightColor: Int,
        darkColor: Int,
        reverseVideo: Boolean
    ): Bitmap {
        val bg = if (reverseVideo) darkColor else lightColor
        val fg = if (reverseVideo) lightColor else darkColor

        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val dr = Color.red(fg)
        val dg = Color.green(fg)
        val db = Color.blue(fg)
        val sr = Color.red(bg) - dr
        val sg = Color.green(bg) - dg
        val sb = Color.blue(bg) - db

        val hsv = FloatArray(3)
        val bgLum = (0.299f * Color.red(bg) + 0.587f * Color.green(bg) + 0.114f * Color.blue(bg)) / 255f
        val fgLum = (0.299f * dr + 0.587f * dg + 0.114f * db) / 255f
        val isDarkMode = bgLum < fgLum

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c ushr 24
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC

            if (chroma < 18) {
                // Neutral / grayscale (text, paper background, lines) -> exact recolor ramp
                val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val nr = (dr + sr * luma).toInt().coerceIn(0, 255)
                val ng = (dg + sg * luma).toInt().coerceIn(0, 255)
                val nb = (db + sb * luma).toInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            } else {
                // Chromatic pixel (diagrams, syntax highlights, photos) -> preserve hue
                Color.RGBToHSV(r, g, b, hsv)
                if (isDarkMode) {
                    // Gently adapt brightness so dark diagrams stay legible on dark paper
                    val invV = 1f - hsv[2]
                    val targetV = (bgLum + (1f - invV) * (0.94f - bgLum)).coerceIn(0.18f, 0.96f)
                    hsv[2] = targetV
                    hsv[1] = (hsv[1] * 0.92f).coerceIn(0f, 1f)
                }
                val out = Color.HSVToColor(a, hsv)
                pixels[i] = out
            }
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        return result
    }
}

package com.wavetune.app.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Exact perceptual OKLab + Material You scoring port of ByTune's `src/lib/coverColor.ts`.
 */
data class ArtworkPalette(
    val background: Color = Color(0xFF0D0D0F),
    val wash: Color = Color(0xFF0D0D0F),
    val elevated: Color = Color(0xFF1C1C1E),
    val accent: Color = Color(0xFFFFFFFF),
) {
    companion object {
        val Neutral = ArtworkPalette()
    }
}

private data class Lch(val l: Double, val c: Double, val h: Double)

private data class CoverRead(
    val lightness: Double,
    val colored: Double,
    val main: Lch?,
    val vivid: Lch?,
    val edge: Lch,
)

object CoverColorExtractor {
    private const val PALETTE_PX = 64
    private const val CHROMA_FROM = 0.03
    private const val CHROMA_FULL = 0.06
    private const val DARK = 0.12
    private const val COLORED_MIN = 0.06
    private const val BINS = 36

    private val toLinear = DoubleArray(256) { i ->
        val c = i / 255.0
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private val cache = LruCache<String, ArtworkPalette>(128)

    fun cached(url: String?): ArtworkPalette? = url?.let { cache.get(it) }

    suspend fun extract(
        imageLoader: ImageLoader,
        context: android.content.Context,
        url: String?,
    ): ArtworkPalette {
        if (url.isNullOrBlank()) return ArtworkPalette.Neutral
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.Default) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(PALETTE_PX, PALETTE_PX)
                    .allowHardware(false)
                    .build()
                val result = imageLoader.execute(request)
                if (result !is SuccessResult) return@withContext ArtworkPalette.Neutral
                val bmp = result.image.toBitmap(PALETTE_PX, PALETTE_PX, Bitmap.Config.ARGB_8888)
                val palette = readBitmap(bmp)?.let { toPalette(it) } ?: ArtworkPalette.Neutral
                cache.put(url, palette)
                palette
            } catch (_: Exception) {
                ArtworkPalette.Neutral
            }
        }
    }

    private fun linearToOklab(r: Double, g: Double, b: Double): DoubleArray {
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
        )
    }

    private fun oklabToLinear(L: Double, a: Double, b: Double): DoubleArray {
        val l = (L + 0.3963377774 * a + 0.2158037573 * b).pow(3.0)
        val m = (L - 0.1055613458 * a - 0.0638541728 * b).pow(3.0)
        val s = (L - 0.0894841775 * a - 1.291485548 * b).pow(3.0)
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
        )
    }

    private fun encode(c: Double): Int {
        val v = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1.0 / 2.4) - 0.055
        return (v.coerceIn(0.0, 1.0) * 255.0).roundToInt()
    }

    private fun toLch(L: Double, a: Double, b: Double): Lch =
        Lch(L, hypot(a, b), (atan2(b, a) * 180.0 / PI + 360.0) % 360.0)

    private fun lchToColor(lch: Lch): Color {
        val rad = lch.h * PI / 180.0
        fun at(chroma: Double) = oklabToLinear(lch.l, chroma * cos(rad), chroma * sin(rad))
        fun fits(x: DoubleArray) = x.all { it in -1e-4..(1.0 + 1e-4) }
        var rgb = at(lch.c)
        if (!fits(rgb)) {
            var lo = 0.0
            var hi = lch.c
            repeat(18) {
                val mid = (lo + hi) / 2.0
                if (fits(at(mid))) lo = mid else hi = mid
            }
            rgb = at(lo)
        }
        return Color(encode(rgb[0]), encode(rgb[1]), encode(rgb[2]))
    }

    private fun score(share: Double, chroma: Double): Double {
        val cam = chroma * 370.0
        return 70.0 * share + (cam - 48.0) * if (cam < 48.0) 0.1 else 0.3
    }

    private fun readBitmap(bmp: Bitmap): CoverRead? {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val area = DoubleArray(BINS)
        val sumA = DoubleArray(BINS)
        val sumB = DoubleArray(BINS)
        val sumL = DoubleArray(BINS)
        val sumC = DoubleArray(BINS)
        var counted = 0
        var colored = 0.0
        var allL = 0.0
        val edgeFrom = (h * 0.82).toInt()
        var edgeL = 0.0
        var edgeA = 0.0
        var edgeB = 0.0
        var edgeN = 0

        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = pixels[y * w + x]
                val alpha = (px ushr 24) and 0xFF
                if (alpha < 128) continue
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val lab = linearToOklab(toLinear[r], toLinear[g], toLinear[b])
                val L = lab[0]
                val A = lab[1]
                val B = lab[2]
                counted++
                allL += L
                if (y >= edgeFrom) {
                    edgeL += L
                    edgeA += A
                    edgeB += B
                    edgeN++
                }
                val C = hypot(A, B)
                if (L < DARK || C <= CHROMA_FROM) continue
                val t = ((C - CHROMA_FROM) / (CHROMA_FULL - CHROMA_FROM)).coerceIn(0.0, 1.0)
                val weight = t * t * (3.0 - 2.0 * t)
                colored += weight
                val deg = (atan2(B, A) * 180.0 / PI + 360.0) % 360.0
                val bin = floor(deg / 360.0 * BINS).toInt().coerceIn(0, BINS - 1)
                area[bin] += weight
                sumA[bin] += A * weight
                sumB[bin] += B * weight
                sumL[bin] += L * weight
                sumC[bin] += C * weight
            }
        }
        if (counted == 0) return null
        val edge = if (edgeN > 0) toLch(edgeL / edgeN, edgeA / edgeN, edgeB / edgeN) else Lch(0.2, 0.0, 0.0)
        val share = colored / counted
        val lightness = allL / counted
        if (share < COLORED_MIN) return CoverRead(lightness, share, null, null, edge)

        fun family(b: Int): Lch? {
            var n = 0.0; var a = 0.0; var bb = 0.0; var l = 0.0; var c = 0.0
            for (d in -1..1) {
                val k = (b + d + BINS) % BINS
                n += area[k]; a += sumA[k]; bb += sumB[k]; l += sumL[k]; c += sumC[k]
            }
            if (n <= 0.0) return null
            return Lch(l / n, c / n, (atan2(bb, a) * 180.0 / PI + 360.0) % 360.0)
        }

        var mainLch: Lch? = null
        var mainScore = Double.NEGATIVE_INFINITY
        var vividLch: Lch? = null
        var vividScore = Double.NEGATIVE_INFINITY
        for (b in 0 until BINS) {
            if (area[b] == 0.0) continue
            var n = 0.0
            for (d in -1..1) n += area[(b + d + BINS) % BINS]
            val s = n / counted
            if (s < 0.01) continue
            val fam = family(b) ?: continue
            val ms = score(s, fam.c)
            if (ms > mainScore) {
                mainScore = ms
                mainLch = fam
            }
            val vs = fam.c * (0.5 + s.coerceAtMost(0.25) * 2.0)
            if (vs > vividScore) {
                vividScore = vs
                vividLch = fam
            }
        }
        return CoverRead(lightness, share, mainLch, vividLch, edge)
    }

    private fun toPalette(read: CoverRead): ArtworkPalette {
        val main = read.main ?: return ArtworkPalette.Neutral
        val vivid = read.vivid ?: main
        val isWarmMud = main.h in 35.0..115.0 && main.c < 0.09
        val bgChroma = if (isWarmMud) main.c * 0.25 else (main.c * 0.45).coerceAtMost(0.065)
        val washChroma = if (isWarmMud) read.edge.c * 0.35 else (read.edge.c * 0.85).coerceAtMost(0.11)
        val elevChroma = (main.c * 0.55).coerceAtMost(0.085)
        val accChroma = (vivid.c * 1.1).coerceIn(0.08, 0.22)

        return ArtworkPalette(
            background = lchToColor(Lch(0.16, bgChroma, main.h)),
            wash = lchToColor(Lch(0.30, washChroma, if (read.edge.c > 0.03) read.edge.h else main.h)),
            elevated = lchToColor(Lch(0.24, elevChroma, main.h)),
            accent = lchToColor(Lch(0.72, accChroma, vivid.h)),
        )
    }
}

@Composable
fun rememberArtworkPalette(url: String?): ArtworkPalette {
    val context = androidx.compose.ui.platform.LocalContext.current
    val imageLoader = remember { coil3.SingletonImageLoader.get(context) }
    var palette by remember(url) {
        mutableStateOf(CoverColorExtractor.cached(url) ?: ArtworkPalette.Neutral)
    }
    LaunchedEffect(url) {
        palette = CoverColorExtractor.extract(imageLoader, context, url)
    }
    return palette
}

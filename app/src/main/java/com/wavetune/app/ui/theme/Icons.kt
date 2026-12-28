package com.wavetune.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Minimal crisp SF-inspired monochrome icons (zero material-icons-extended bloat). */
object WaveIcons {
    private fun vec(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.stroke(d: String, width: Float = 2f) {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            parsePath(d)
        }
    }

    private fun ImageVector.Builder.fill(d: String, fillType: PathFillType = PathFillType.NonZero) {
        path(fill = SolidColor(Color.White), pathFillType = fillType) {
            parsePath(d)
        }
    }

    val Home: ImageVector by lazy {
        vec("Home") {
            stroke("M3,10.5L12,3l9,7.5V20a1.5,1.5 0,0 1,-1.5 1.5h-4.5v-6a1,1 0,0 0,-1 -1h-4a1,1 0,0 0,-1 1v6H4.5A1.5,1.5 0,0 1,3 20z", 1.9f)
        }
    }

    val HomeFilled: ImageVector by lazy {
        vec("HomeFilled") {
            fill("M12,2.6L3,10.1V20a2,2 0,0 0,2 2h4.5v-6.5a1,1 0,0 1,1 -1h3a1,1 0,0 1,1 1V22H19a2,2 0,0 0,2 -2v-9.9z")
        }
    }

    val Compass: ImageVector by lazy {
        vec("Compass") {
            stroke("M12,3a9,9 0,1 0,0.01 0z", 1.9f)
            stroke("M15.8,8.2l-2.1,5.5l-5.5,2.1l2.1,-5.5z", 1.9f)
        }
    }

    val Search: ImageVector by lazy {
        vec("Search") {
            stroke("M11,4a7,7 0,1 0,0.01 0z", 2f)
            stroke("M20,20l-4.2,-4.2", 2f)
        }
    }

    val Library: ImageVector by lazy {
        vec("Library") {
            stroke("M4,19.5V5.5a1,1 0,0 1,1 -1h2a1,1 0,0 1,1 1v14a1,1 0,0 1,-1 1H5a1,1 0,0 1,-1 -1z", 1.9f)
            stroke("M10.5,19.5V5.5a1,1 0,0 1,1 -1h2a1,1 0,0 1,1 1v14a1,1 0,0 1,-1 1h-2a1,1 0,0 1,-1 -1z", 1.9f)
            stroke("M16.5,6.2l3.8,12.5a1,1 0,0 1,-0.7 1.2l-1.5,0.5a1,1 0,0 1,-1.2 -0.7L13.1,7.2", 1.9f)
        }
    }

    val Settings: ImageVector by lazy {
        vec("Settings") {
            stroke("M12,9a3,3 0,1 0,0.01 0z", 1.9f)
            stroke("M19.4,15a1.65,1.65 0,0 0,0.33 1.82l0.06,0.06a2,2 0,1 1,-2.83 2.83l-0.06,-0.06a1.65,1.65 0,0 0,-1.82 -0.33 1.65,1.65 0,0 0,-1 1.51V21a2,2 0,1 1,-4 0v-0.09a1.65,1.65 0,0 0,-1 -1.51 1.65,1.65 0,0 0,-1.82 0.33l-0.06,0.06a2,2 0,1 1,-2.83 -2.83l0.06,-0.06a1.65,1.65 0,0 0,0.33 -1.82 1.65,1.65 0,0 0,-1.51 -1H3a2,2 0,1 1,0 -4h0.09a1.65,1.65 0,0 0,1.51 -1 1.65,1.65 0,0 0,-0.33 -1.82l-0.06,-0.06a2,2 0,1 1,2.83 -2.83l0.06,0.06a1.65,1.65 0,0 0,1.82 0.33H9a1.65,1.65 0,0 0,1 -1.51V3a2,2 0,1 1,4 0v0.09a1.65,1.65 0,0 0,1 1.51 1.65,1.65 0,0 0,1.82 -0.33l0.06,-0.06a2,2 0,1 1,2.83 2.83l-0.06,0.06a1.65,1.65 0,0 0,-0.33 1.82V9a1.65,1.65 0,0 0,1.51 1H21a2,2 0,1 1,0 4h-0.09a1.65,1.65 0,0 0,-1.51 1z", 1.7f)
        }
    }

    val Play: ImageVector by lazy {
        vec("Play") { fill("M7,4.8v14.4a0.8,0.8 0,0 0,1.22 0.68l11.6,-7.2a0.8,0.8 0,0 0,0 -1.36L8.22,4.12A0.8,0.8 0,0 0,7 4.8z") }
    }

    val Pause: ImageVector by lazy {
        vec("Pause") {
            fill("M6.5,4.5h3.5a1,1 0,0 1,1 1v13a1,1 0,0 1,-1 1H6.5a1,1 0,0 1,-1 -1v-13a1,1 0,0 1,1 -1z")
            fill("M14,4.5h3.5a1,1 0,0 1,1 1v13a1,1 0,0 1,-1 1H14a1,1 0,0 1,-1 -1v-13a1,1 0,0 1,1 -1z")
        }
    }

    val SkipNext: ImageVector by lazy {
        vec("SkipNext") {
            fill("M5,5.5v13a0.7,0.7 0,0 0,1.08 0.59l9.5,-6.5a0.7,0.7 0,0 0,0 -1.18l-9.5,-6.5A0.7,0.7 0,0 0,5 5.5z")
            fill("M17,5h2a0.5,0.5 0,0 1,0.5 0.5v13a0.5,0.5 0,0 1,-0.5 0.5h-2a0.5,0.5 0,0 1,-0.5 -0.5v-13A0.5,0.5 0,0 1,17 5z")
        }
    }

    val SkipPrev: ImageVector by lazy {
        vec("SkipPrev") {
            fill("M19,5.5v13a0.7,0.7 0,0 1,-1.08 0.59l-9.5,-6.5a0.7,0.7 0,0 1,0 -1.18l9.5,-6.5A0.7,0.7 0,0 1,19 5.5z")
            fill("M5,5h2a0.5,0.5 0,0 1,0.5 0.5v13A0.5,0.5 0,0 1,7 19H5a0.5,0.5 0,0 1,-0.5 -0.5v-13A0.5,0.5 0,0 1,5 5z")
        }
    }

    val Shuffle: ImageVector by lazy {
        vec("Shuffle") {
            stroke("M16,3h5v5", 1.9f)
            stroke("M4,20L21,3", 1.9f)
            stroke("M21,16v5h-5", 1.9f)
            stroke("M15,15l6,6", 1.9f)
            stroke("M4,4l5,5", 1.9f)
        }
    }

    val Repeat: ImageVector by lazy {
        vec("Repeat") {
            stroke("M17,2l4,4l-4,4", 1.9f)
            stroke("M3,11V9a3,3 0,0 1,3 -3h15", 1.9f)
            stroke("M7,22l-4,-4l4,-4", 1.9f)
            stroke("M21,13v2a3,3 0,0 1,-3 3H3", 1.9f)
        }
    }

    val RepeatOne: ImageVector by lazy {
        vec("RepeatOne") {
            stroke("M17,2l4,4l-4,4", 1.9f)
            stroke("M3,11V9a3,3 0,0 1,3 -3h15", 1.9f)
            stroke("M7,22l-4,-4l4,-4", 1.9f)
            stroke("M21,13v2a3,3 0,0 1,-3 3H3", 1.9f)
            stroke("M11,10.5h1.2v4.5", 1.8f)
        }
    }

    val Infinity: ImageVector by lazy {
        vec("Infinity") {
            stroke("M18.178,8c5.096,0 5.096,8 0,8c-5.095,0 -7.133,-8 -12.739,-8c-4.585,0 -4.585,8 0,8c5.606,0 7.644,-8 12.74,-8z", 1.9f)
        }
    }

    val Heart: ImageVector by lazy {
        vec("Heart") {
            stroke("M12,20.4l-1.2,-1.1C5.4,14.5 2,11.4 2,7.6 2,4.5 4.4,2.2 7.5,2.2c1.7,0 3.4,0.8 4.5,2.1 1.1,-1.3 2.8,-2.1 4.5,-2.1 3.1,0 5.5,2.3 5.5,5.4 0,3.8 -3.4,6.9 -8.8,11.7z", 1.9f)
        }
    }

    val HeartFilled: ImageVector by lazy {
        vec("HeartFilled") {
            fill("M12,21l-1.35,-1.22C5.1,14.8 1.5,11.55 1.5,7.6 1.5,4.35 4,2 7.25,2c1.8,0 3.55,0.85 4.75,2.2C13.2,2.85 14.95,2 16.75,2 20,2 22.5,4.35 22.5,7.6c0,3.95 -3.6,7.2 -9.15,12.18z")
        }
    }

    val Queue: ImageVector by lazy {
        vec("Queue") {
            stroke("M4,6h16", 1.9f)
            stroke("M4,12h16", 1.9f)
            stroke("M4,18h10", 1.9f)
            stroke("M17,16l4,2.2l-4,2.2z", 1.7f)
        }
    }

    val Lyrics: ImageVector by lazy {
        vec("Lyrics") {
            stroke("M5,4h14a2,2 0,0 1,2 2v9a2,2 0,0 1,-2 2H9l-4,4V6a2,2 0,0 1,2 -2z", 1.9f)
            stroke("M8,8.5h8", 1.8f)
            stroke("M8,12.5h5", 1.8f)
        }
    }

    val Back: ImageVector by lazy {
        vec("Back") { stroke("M15,5l-7,7l7,7", 2.2f) }
    }

    val ChevronDown: ImageVector by lazy {
        vec("ChevronDown") { stroke("M6,9l6,6l6,-6", 2.2f) }
    }

    val ChevronRight: ImageVector by lazy {
        vec("ChevronRight") { stroke("M9,6l6,6l-6,6", 2f) }
    }

    val More: ImageVector by lazy {
        vec("More") {
            fill("M12,5.5a1.6,1.6 0,1 0,0.01 0z")
            fill("M12,11.2a1.6,1.6 0,1 0,0.01 0z")
            fill("M12,16.9a1.6,1.6 0,1 0,0.01 0z")
        }
    }

    val Close: ImageVector by lazy {
        vec("Close") {
            stroke("M6,6l12,12", 2f)
            stroke("M18,6l-12,12", 2f)
        }
    }

    val Plus: ImageVector by lazy {
        vec("Plus") {
            stroke("M12,5v14", 2f)
            stroke("M5,12h14", 2f)
        }
    }

    val Trash: ImageVector by lazy {
        vec("Trash") {
            stroke("M4,7h16", 1.9f)
            stroke("M9,7V4.5a1,1 0,0 1,1 -1h4a1,1 0,0 1,1 1V7", 1.9f)
            stroke("M6,7l1,12.5a1.5,1.5 0,0 0,1.5 1.4h7a1.5,1.5 0,0 0,1.5 -1.4L18,7", 1.9f)
        }
    }

    val ArrowUp: ImageVector by lazy {
        vec("ArrowUp") { stroke("M7,14l5,-5l5,5", 2f) }
    }

    val ArrowDown: ImageVector by lazy {
        vec("ArrowDown") { stroke("M7,10l5,5l5,-5", 2f) }
    }

    val Sliders: ImageVector by lazy {
        vec("Sliders") {
            stroke("M4,21v-7", 1.9f); stroke("M4,10V3", 1.9f)
            stroke("M12,21v-9", 1.9f); stroke("M12,8V3", 1.9f)
            stroke("M20,21v-5", 1.9f); stroke("M20,12V3", 1.9f)
            stroke("M1.5,14h5", 1.9f); stroke("M9.5,8h5", 1.9f); stroke("M17.5,16h5", 1.9f)
        }
    }

    val Timer: ImageVector by lazy {
        vec("Timer") {
            stroke("M12,5a8,8 0,1 0,0.01 0z", 1.9f)
            stroke("M12,9v4l2.5,2", 1.9f)
            stroke("M9.5,2h5", 1.9f)
        }
    }

    val Volume: ImageVector by lazy {
        vec("Volume") {
            stroke("M11,5L6,9H3v6h3l5,4V5z", 1.9f)
            stroke("M15.5,8.5a5,5 0,0 1,0 7", 1.9f)
            stroke("M18.8,5.8a9,9 0,0 1,0 12.4", 1.9f)
        }
    }

    val Sparkles: ImageVector by lazy {
        vec("Sparkles") {
            stroke("M12,3l1.6,4.9L18.5,9.5l-4.9,1.6L12,16l-1.6,-4.9L5.5,9.5l4.9,-1.6z", 1.8f)
            stroke("M19,16l0.8,2.2L22,19l-2.2,0.8L19,22l-0.8,-2.2L16,19l2.2,-0.8z", 1.6f)
        }
    }

    val Speed: ImageVector by lazy {
        vec("Speed") {
            stroke("M4,15a8,8 0,1 1,16 0", 1.9f)
            stroke("M12,15l4,-5", 2f)
        }
    }

    val Check: ImageVector by lazy {
        vec("Check") { stroke("M5,12.5l4.5,4.5L19,7.5", 2.2f) }
    }

    val PlayNext: ImageVector by lazy {
        vec("PlayNext") {
            stroke("M4,6h12", 1.9f)
            stroke("M4,12h8", 1.9f)
            stroke("M4,18h8", 1.9f)
            stroke("M16,14v7", 1.9f)
            stroke("M13,17.5h6", 1.9f)
        }
    }

    /** Crisp two-people icon matching ByTune's Room panel & bottom dock (pure cubics, zero arc skew). */
    val Room: ImageVector by lazy {
        vec("Room") {
            stroke("M5.8,8.5C5.8,6.73 7.23,5.3 9,5.3C10.77,5.3 12.2,6.73 12.2,8.5C12.2,10.27 10.77,11.7 9,11.7C7.23,11.7 5.8,10.27 5.8,8.5", 1.9f)
            stroke("M3.2,19.2C3.2,16.1 5.8,14.2 9,14.2C12.2,14.2 14.8,16.1 14.8,19.2", 1.9f)
            stroke("M14.8,5.6C16.3,5.6 17.5,6.8 17.5,8.3C17.5,9.8 16.3,11.0 14.8,11.0", 1.8f)
            stroke("M16.8,14.6C19.1,15.1 20.6,16.8 20.6,19.2", 1.8f)
        }
    }

    val Share: ImageVector by lazy {
        vec("Share") {
            stroke("M12,3v11", 1.9f)
            stroke("M8,7l4,-4l4,4", 1.9f)
            stroke("M5,14v4a2,2 0,0 0,2 2h10a2,2 0,0 0,2 -2v-4", 1.9f)
        }
    }

    val Copy: ImageVector by lazy {
        vec("Copy") {
            stroke("M9,9h9a2,2 0,0 1,2 2v8a2,2 0,0 1,-2 2H9a2,2 0,0 1,-2 -2v-8a2,2 0,0 1,2 -2z", 1.8f)
            stroke("M5,15H4a2,2 0,0 1,-2 -2V5a2,2 0,0 1,2 -2h8a2,2 0,0 1,2 2v1", 1.8f)
        }
    }
}

/** Tiny SVG path-data parser supporting M/L/H/V/C/A/Z (absolute & relative). */
private fun androidx.compose.ui.graphics.vector.PathBuilder.parsePath(d: String) {
    val tokens = Regex("[a-zA-Z]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
        .findAll(d).map { it.value }.toList()
    var i = 0
    var cmd = ' '
    var cx = 0f; var cy = 0f
    var sx = 0f; var sy = 0f

    fun next(): Float = tokens[i++].toFloat()
    fun hasNum(): Boolean = i < tokens.size && !tokens[i][0].isLetter()

    while (i < tokens.size) {
        if (tokens[i][0].isLetter()) cmd = tokens[i++][0]
        when (cmd) {
            'M' -> {
                cx = next(); cy = next(); sx = cx; sy = cy; moveTo(cx, cy); cmd = 'L'
            }
            'm' -> {
                cx += next(); cy += next(); sx = cx; sy = cy; moveTo(cx, cy); cmd = 'l'
            }
            'L' -> { cx = next(); cy = next(); lineTo(cx, cy) }
            'l' -> { cx += next(); cy += next(); lineTo(cx, cy) }
            'H' -> { cx = next(); lineTo(cx, cy) }
            'h' -> { cx += next(); lineTo(cx, cy) }
            'V' -> { cy = next(); lineTo(cx, cy) }
            'v' -> { cy += next(); lineTo(cx, cy) }
            'C' -> {
                val x1 = next(); val y1 = next(); val x2 = next(); val y2 = next()
                cx = next(); cy = next()
                curveTo(x1, y1, x2, y2, cx, cy)
            }
            'c' -> {
                val x1 = cx + next(); val y1 = cy + next()
                val x2 = cx + next(); val y2 = cy + next()
                cx += next(); cy += next()
                curveTo(x1, y1, x2, y2, cx, cy)
            }
            'A' -> {
                val rx = next(); val ry = next(); val rot = next()
                val large = next() != 0f; val sweep = next() != 0f
                cx = next(); cy = next()
                arcTo(rx, ry, rot, large, sweep, cx, cy)
            }
            'a' -> {
                val rx = next(); val ry = next(); val rot = next()
                val large = next() != 0f; val sweep = next() != 0f
                cx += next(); cy += next()
                arcTo(rx, ry, rot, large, sweep, cx, cy)
            }
            'Z', 'z' -> { close(); cx = sx; cy = sy }
        }
        if (cmd == 'Z' || cmd == 'z' || !hasNum()) continue
    }
}

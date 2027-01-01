package com.beamng.remotecontrol.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line icons on a 24 by 24 grid. [mirrored]: points the other way where text runs from the right. */
enum class GameIcon(private val path: String, private val mirrored: Boolean = false) {
    LINK("M5 12.5a10 10 0 0 1 14 0M8 15.5a5.7 5.7 0 0 1 8 0M12 19h.01M2 9.3a14.5 14.5 0 0 1 20 0"),
    USB("M12 21V4M9 7l3-4 3 4M12 17l-5-3v-3M12 14l5-3V8" + circle(12f, 20f, 1.5f)),
    QR("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2M20 14v6h-6v-2"),
    CODE("M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM7 12h.01M11 12h.01M15 12h3"),
    COMPUTER("M4.5 4h15A1.5 1.5 0 0 1 21 5.5v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 14.5v-9A1.5 1.5 0 0 1 4.5 4zM9 20h6M12 16v4"),
    GUIDE("M4 5c3-1 6-1 8 1 2-2 5-2 8-1v14c-3-1-6-1-8 1-2-2-5-2-8-1zM12 6v14"),
    SETTINGS("M4 7h9M17 7h3M4 17h3M11 17h9" + circle(15f, 7f, 2f) + circle(9f, 17f, 2f)),
    WHEEL("M3.5 11h6.3M14.2 11h6.3M12 14.2V21" + circle(12f, 12f, 9f) + circle(12f, 12f, 2.2f)),
    GAUGE("M4 18a9.5 9.5 0 1 1 16 0M12 14l4-5" + circle(12f, 14.5f, 1.2f)),
    VIBRATE("M9.5 4h5A1.5 1.5 0 0 1 16 5.5v13a1.5 1.5 0 0 1-1.5 1.5h-5A1.5 1.5 0 0 1 8 18.5v-13A1.5 1.5 0 0 1 9.5 4zM4.5 9v6M19.5 9v6"),
    MOD("M9 4h4a2 2 0 1 1 0 4h5v5a2 2 0 1 0 0 4v3H6V8h3a2 2 0 1 1 0-4"),
    WALK("M8 21l3-6-1-6 4 1 3 3M11 15l4 6M10 9l-3 3" + circle(13f, 4.5f, 1.8f)),
    GENERAL(
        "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1" +
            circle(12f, 12f, 3f),
    ),
    DRIFT("M4 20c0-7 3-9 8-9s8-2 8-8M9 20c0-4 2-5 5-5"),
    HELP("M9.5 9.5a2.5 2.5 0 1 1 3.5 2.5c-.7.3-1 .8-1 1.5M12 16.8h.01" + circle(12f, 12f, 9f)),
    BACK("M15 5l-7 7 7 7", mirrored = true),
    FORWARD("M9 5l7 7-7 7", mirrored = true),
    UP("M5 15l7-7 7 7"),
    DOWN("M5 9l7 7 7-7"),
    NEWS("M12 4v10M7.5 10l4.5 4.5 4.5-4.5M4.5 19.5h15"),
    KEYS("M4 5h7v6H4zM13 5h7v6h-7zM4 13h7v6H4zM13 13h7v6h-7z"),
    CAR("M3 16v-4l2.5-5.5h13L21 12v4M3 16h18M3 12h18M6.5 16v2.5M17.5 16v2.5"),
    LOOK("M2.5 12c5-8 14-8 19 0-5 8-14 8-19 0z" + circle(12f, 12f, 2.5f)),
    SPEAKER("M4 9.5v5h3.5L12 19V5L7.5 9.5zM15.5 9a4.5 4.5 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11"),
    CLOSE("M6.5 6.5l11 11M17.5 6.5l-11 11"),
    PHOTO("M4 6h16v13H4zM4 16l5-5 4 4 3-3 4 4" + circle(15.5f, 9.5f, 1.2f));

    val vector: ImageVector by lazy {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirrored).addPath(
            addPathNodes(path), stroke = SolidColor(Color.White), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

/** Decoration beside a word that says the same, so screen readers skip it. */
@Composable
fun GameIcon(icon: GameIcon, tint: Color, size: Dp, modifier: Modifier = Modifier) =
    Image(icon.vector, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))

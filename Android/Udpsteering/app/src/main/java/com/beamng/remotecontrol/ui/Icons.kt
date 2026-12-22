package com.beamng.remotecontrol.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Icons are drawn, not typed: a character like U+2699 comes from whatever font the
// phone has, so it changed shape, size and position from one maker to the next.

/** The settings gear with a round touch target of [target] around it. */
@Composable
fun GearButton(target: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.settings_heading)
    Box(
        modifier.size(target).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(target * 0.5f)) {
            val teeth = 8
            val outer = size.minDimension / 2f
            val root = outer * 0.76f
            val gear = Path()
            for (i in 0 until teeth) {
                // Each tooth: up its left flank, across the top, down the right one.
                for ((offset, radius) in listOf(-0.30f to root, -0.17f to outer, 0.17f to outer, 0.30f to root)) {
                    val a = (i + offset) * 2f * PI.toFloat() / teeth
                    val p = Offset(center.x + radius * sin(a), center.y - radius * cos(a))
                    if (gear.isEmpty) gear.moveTo(p.x, p.y) else gear.lineTo(p.x, p.y)
                }
            }
            gear.close()
            val line = Stroke(outer * 0.17f, join = StrokeJoin.Round)
            drawPath(gear, Graphite.Muted, style = line)
            drawCircle(Graphite.Muted, outer * 0.30f, center, style = line)
        }
    }
}

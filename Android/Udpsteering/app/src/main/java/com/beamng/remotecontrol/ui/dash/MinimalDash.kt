package com.beamng.remotecontrol.ui.dash

import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.beamng.remotecontrol.ui.theme.Graphite

private const val LEFT = 8f
private const val RIGHT = 132f
private const val BAR = 82f

/** "Minimal": the speed, a line for the revs and the gear. Nothing else competes for attention. */
@Composable
fun MinimalDash(state: DashState, modifier: Modifier = Modifier) = Instrument(state, modifier, MinimalFace, MinimalLive)

private val MinimalFace: Sketch = { v, words ->
    line(LEFT, BAR, RIGHT, BAR, 0.9f, Graphite.Track, round = true)
    line(LEFT + (RIGHT - LEFT) * v.redFraction, BAR, RIGHT, BAR, 0.9f, Graphite.Red.copy(alpha = 0.5f), round = true)
    text(words.unitSmall, RIGHT, 92f, 5.4f, Graphite.Muted, align = Paint.Align.RIGHT, room = 60f)
}

private val MinimalLive: Sketch = { v, _ ->
    text(v.speedText, FIELD_W / 2f, 42f, 66f, Graphite.Text, room = 128f)
    val f = v.rpmFraction
    if (f > 0f) line(LEFT, BAR, LEFT + (RIGHT - LEFT) * f, BAR, 2.4f, if (v.overRev) Graphite.Red else Graphite.Text, round = true)
    text(v.gear, LEFT, 92f, 10f, if (v.overRev) Graphite.Red else Graphite.Orange, heavy = true, align = Paint.Align.LEFT)
}

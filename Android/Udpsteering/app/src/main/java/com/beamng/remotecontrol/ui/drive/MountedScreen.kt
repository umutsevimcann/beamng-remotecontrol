package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.settings.MountKeys
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GearButton
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.screenBackground
import kotlinx.coroutines.delay
import kotlin.math.abs

/** What the player wants to see on the screen of a phone that is fixed to a wheel. */
data class MountedLook(
    /** See [MountKeys]. */
    val keys: List<MountKey?> = MountKeys.DEFAULT,
    /** Part of the rev limit where the sides light up; 0 = no light. */
    val lightFrom: Float = 0.95f,
)

/** Slower than this the car stands: only then settings and the straight position can be reached. */
private const val STANDING_MS = 1f

/** The rev limiter lets the revs fall a little again and again; the light stays on over that. */
private const val LIGHT_KEEPS = 0.04f

/**
 * The screen of a phone fixed to a wheel: no pedals, a dial that stays upright, and keys that
 * turn with the phone like those of a real wheel. Holding the dial while the car stands makes
 * this position straight ahead.
 */
@Composable
fun MountedScreen(
    /** How far the wheel is turned. */
    turned: () -> Float,
    /** How far the phone itself is turned from level: the same, plus how crooked it is fixed. */
    phone: () -> Float,
    lockDegrees: Float,
    /** The player has told which position is straight ahead. */
    straightSet: Boolean,
    look: MountedLook,
    telemetry: TelemetryUiState,
    metricUnits: Boolean,
    mod: ModControls?,
    onStraight: () -> Unit,
    onOpenSettings: () -> Unit,
) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    val currentTurned by rememberUpdatedState(turned)
    val currentPhone by rememberUpdatedState(phone)
    val wheelAngle = remember { mutableFloatStateOf(turned()) }
    val phoneAngle = remember { mutableFloatStateOf(phone()) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            wheelAngle.floatValue = currentTurned()
            phoneAngle.floatValue = currentPhone()
        }
    }
    val standing by remember(telemetry) { derivedStateOf { !(abs(telemetry.speedMs) >= STANDING_MS) } }
    var justSet by remember { mutableStateOf(false) }
    if (justSet) LaunchedEffect(Unit) {
        delay(1500)
        justSet = false
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(screenBackground())) {
        // Only the mod knows the rev limit of the car.
        if (mod != null && look.lightFrom > 0f) ShiftLight(telemetry, look.lightFrom)
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
            val u = minOf(maxHeight / 100, maxWidth / 215)
            val upright = Modifier.graphicsLayer { rotationZ = -phoneAngle.floatValue }

            Box(
                Modifier.align(Alignment.Center).size(u * 91.7f).clip(CircleShape).background(Graphite.Bg1).pointerInput(Unit) {
                    detectTapGestures(onLongPress = {
                        if (!(abs(telemetry.speedMs) >= STANDING_MS)) {
                            onStraight()
                            justSet = true
                        }
                    })
                }.then(upright),
                contentAlignment = Alignment.Center,
            ) {
                if (justSet) StraightWords(R.string.mount_done, R.string.mount_done_sub, Graphite.Green, u)
                else if (!straightSet && standing) StraightWords(R.string.mount_hold, R.string.mount_hold_sub, Graphite.Track, u)
                else TurnDial({ wheelAngle.floatValue }, lockDegrees, telemetry, metricUnits, Modifier.fillMaxSize(), u)
            }

            val places = mountPlaces(look.keys)
            val face = upright.size(u * places.size * 0.58f)
            if (mod != null) look.keys.forEachIndexed { i, chosen ->
                if (chosen == null || chosen.drive?.let(mod::carHas) == false) return@forEachIndexed
                val (x, y) = places.at[i]
                // Keyed by what stands there: a key changed in the settings starts afresh.
                key(i, chosen) { MountedKey(chosen, mod, telemetry, u, Modifier.align(Alignment.Center).offset(u * x, u * y).size(u * places.size).clip(CircleShape), face) }
            }
            // Gone while driving: a hand on the wheel must not open it.
            if (standing) {
                // Without the mod there are no keys, and the place beside the dial is free.
                val corner = mod != null && look.keys[MountKeys.RIGHT_MIDDLE] != null
                GearButton(
                    u * if (corner) 11.7f else 14f, onOpenSettings,
                    if (corner) Modifier.align(Alignment.TopEnd).padding(top = u * 3, end = u * 3.6f) else Modifier.align(Alignment.Center).offset(u * 83.5f),
                )
            }
        }
    }
}

/** Where the keys stand, from the middle of the screen in hundredths of its height, and how large they are. */
internal class MountPlaces(val size: Float, val at: List<Pair<Float, Float>>)

private val FourPlaces = MountPlaces(29f, listOf(-83.5f to -23.5f, -83.5f to 0f, -83.5f to 23.5f, 83.5f to -23.5f, 83.5f to 0f, 83.5f to 23.5f))
internal val SixPlaces = MountPlaces(24.4f, listOf(-65.3f to -31.9f, -87.5f to 0f, -65.3f to 31.9f, 65.3f to -31.9f, 87.5f to 0f, 65.3f to 31.9f))

/** Four large keys, until one of the places between them is used. */
internal fun mountPlaces(keys: List<MountKey?>): MountPlaces =
    if (keys[MountKeys.LEFT_MIDDLE] == null && keys[MountKeys.RIGHT_MIDDLE] == null) FourPlaces else SixPlaces

@Composable
private fun MountedKey(key: MountKey, mod: ModControls, telemetry: TelemetryUiState, u: Dp, modifier: Modifier, face: Modifier) {
    val drive = key.drive
    if (drive == null) RoundShift(key == MountKey.SHIFT_UP, mod, u, modifier, face)
    else ModKey(drive, mod, telemetry, u, modifier) { tint -> Canvas(face) { drawGlyph(glyphOf(drive), tint) } }
}

/** Both ends of the phone turn red near the rev limit. Steady, it does not flash. */
@Composable
private fun ShiftLight(telemetry: TelemetryUiState, from: Float) {
    val lit = remember { mutableStateOf(false) }
    LaunchedEffect(telemetry, from) {
        while (true) {
            withFrameNanos { }
            lit.value = shiftLight(telemetry.rpm, telemetry.rpmScale.redline, telemetry.gear, telemetry.isElectric || telemetry.inTopGear, from, lit.value)
        }
    }
    if (!lit.value) return
    val red = keyFill(Graphite.Red)
    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to red, 0.06f to red, 0.26f to Color.Transparent, 0.74f to Color.Transparent, 0.94f to red, 1f to red),
        ),
    )
}

internal fun shiftLight(rpm: Float, limit: Float, gear: String, noShift: Boolean, from: Float, lit: Boolean): Boolean {
    if (noShift || !rpm.isFinite() || !limit.isFinite() || limit <= 0f) return false
    // Nothing to shift up to from neutral, park or reverse.
    if (gear.isEmpty() || gear[0] in "NPR") return false
    return rpm >= limit * if (lit) from - LIGHT_KEEPS else from
}

@Composable
private fun StraightWords(title: Int, line: Int, ring: Color, u: Dp) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
        val unit = size.width / 660f
        drawCircle(ring, 313f * unit, style = Stroke(22f * unit))
        drawLine(Graphite.Text, Offset(center.x, 2f * unit), Offset(center.x, 46f * unit), 9f * unit)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 2)) {
        FitText(stringResource(title), u * 7.5f, Graphite.Text, Modifier.width(u * 66), maxLines = 3, align = TextAlign.Center)
        FitText(stringResource(line), u * 5, Graphite.Muted, Modifier.width(u * 62), maxLines = 3, align = TextAlign.Center)
    }
}

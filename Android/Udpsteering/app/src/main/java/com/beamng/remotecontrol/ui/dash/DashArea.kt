package com.beamng.remotecontrol.ui.dash

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.ui.TelemetryUiState

/** Everything a dash layout may read. Layouts draw gauges only; the frame owns the rest. */
data class DashState(
    val telemetry: TelemetryUiState,
    val metricUnits: Boolean,
    val perfTimerEnabled: Boolean,
    val rpmScale: RpmScale,
)

/** The centre of the drive screen, in the chosen layout. The dashes take their size from the area alone, not from [u], 1% of screen height. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DashArea(layout: DashLayout, state: DashState, u: Dp, modifier: Modifier = Modifier) {
    when (layout) {
        DashLayout.MODERN -> ModernDash(state, modifier)
        DashLayout.CLASSIC -> ClassicDash(state, modifier)
        DashLayout.RACE -> RaceDash(state, modifier)
        DashLayout.MINIMAL -> MinimalDash(state, modifier)
        DashLayout.RETRO -> RetroDash(state, modifier)
        DashLayout.COCKPIT -> CockpitDash(state, modifier)
        DashLayout.DRIFT -> DriftDash(state, modifier)
        DashLayout.TELEMETRY -> TelemetryDash(state, modifier)
        DashLayout.CABIN -> CabinDash(state, modifier)
    }
}

/** A small picture of [layout] for the menu and the settings, [padding] inside a card with [corner]s. */
@Composable
fun DashPreview(layout: DashLayout, state: DashState, padding: Dp, corner: Dp, modifier: Modifier = Modifier) {
    Box(modifier) {
        // Its light print needs the leather under it, most of all on a daylight card.
        if (layout == DashLayout.CABIN) CabinLeather(Modifier.matchParentSize().clip(RoundedCornerShape(corner)))
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            // Without a drive behind it the graph would be a set of flat lines.
            if (layout == DashLayout.TELEMETRY) TelemetryDash(state, Modifier.fillMaxSize(), still = true)
            else DashArea(layout, state, maxHeight / 82, Modifier.fillMaxSize())
        }
    }
}

/** Speed in the unit the user chose. */
internal fun DashState.speed(): Float =
    if (metricUnits) telemetry.speedMs * 3.6f else telemetry.speedMs * 2.23694f

/** RPM that is safe to draw: a garbage packet must never reach a scale or a loop as NaN or as a billion. */
internal fun DashState.safeRpm(): Float =
    if (telemetry.rpm.isFinite()) telemetry.rpm.coerceIn(0f, 99_999f) else 0f

/**
 * Font scale for the gear glyph: trucks reach two-digit gears and multi-reverse
 * gearboxes send "R2", which would wrap or spill at the single-character size.
 */
internal fun gearScale(gear: String): Float = if (gear.length > 1) 0.62f else 1f

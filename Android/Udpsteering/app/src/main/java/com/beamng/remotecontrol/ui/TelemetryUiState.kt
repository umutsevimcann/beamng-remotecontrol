package com.beamng.remotecontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.beamng.remotecontrol.protocol.BrakeHeat
import com.beamng.remotecontrol.protocol.CarLive
import com.beamng.remotecontrol.protocol.CarPlaceOnMap
import com.beamng.remotecontrol.protocol.DamageReport
import com.beamng.remotecontrol.protocol.LapInfo
import com.beamng.remotecontrol.protocol.LapNews
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.protocol.RoadShape
import com.beamng.remotecontrol.protocol.RouteInfo
import com.beamng.remotecontrol.ui.dash.CarView
import com.beamng.remotecontrol.ui.dash.RpmScale

/** Compose-observable snapshot of the game's OutGauge stream (UI-thread only). */
class TelemetryUiState {
    var connected by mutableStateOf(false)
    /** Tachometer range; grows with the highest RPM seen this session. */
    var rpmScale by mutableStateOf(RpmScale(8000f, 6500f))
    var speedMs by mutableFloatStateOf(0f)
    var rpm by mutableFloatStateOf(0f)
    var gear by mutableStateOf("N")
    var fuel by mutableFloatStateOf(0f)       // 0..1
    var engTemp by mutableFloatStateOf(0f)    // °C
    var turbo by mutableFloatStateOf(0f)      // BAR
    var hasTurbo by mutableStateOf(false)
    val lights = mutableStateListOf(*Array(11) { false })

    // What the game actually applies (input echo, useful in dashboard-only mode)
    var throttleEcho by mutableFloatStateOf(0f)
    var brakeEcho by mutableFloatStateOf(0f)
    var clutchEcho by mutableFloatStateOf(0f)

    // 0-100 km/h performance timer (opt-in via settings)
    var timerLiveSec by mutableStateOf<Float?>(null)
    var timerLastSec by mutableStateOf<Float?>(null)
    var timerBestSec by mutableStateOf<Float?>(null)

    // Drift (MotionSim stream; null = not drifting / stream not enabled)
    var driftDeg by mutableStateOf<Float?>(null)
    var driftMaxDeg by mutableStateOf<Float?>(null)

    // G-Force (MotionSim body acceleration in G; lateral X, longitudinal Y)
    var gLat by mutableFloatStateOf(0f)
    var gLong by mutableFloatStateOf(0f)
    var gPeak by mutableFloatStateOf(0f)
    var hasMotion by mutableStateOf(false)

    /** The game's cruise control is holding a speed (mod 2.6+). */
    var cruiseOn by mutableStateOf(false)

    /** For the start/stop button (mod 2.7+). */
    var engine by mutableStateOf(ModProtocol.EngineState.NONE)
    var isElectric by mutableStateOf(false)

    /** Nothing left to shift up to (mod 2.8+). */
    var inTopGear by mutableStateOf(false)

    // The player's own car from above (mod 2.6+, Drift dashboard and damage screen); null = the drawn car.
    var car by mutableStateOf<CarView?>(null)
    var carLive by mutableStateOf<CarLive?>(null)

    /** What is broken on the car (mod 2.7+); null = the mod has not said. */
    var damage by mutableStateOf<DamageReport?>(null)

    /** The way to the target of the game's map (mod 2.9+); null = none, or not wanted. */
    var route by mutableStateOf<RouteInfo?>(null)
    var road by mutableStateOf<RoadShape?>(null)
    var placeOnMap by mutableStateOf<CarPlaceOnMap?>(null)

    /** The race or time trial the car is in (mod 2.10+); null = none, or not wanted. */
    var laps by mutableStateOf<LapInfo?>(null)
    /** The lap finished a moment ago. */
    var lapNews by mutableStateOf<LapNews?>(null)

    /** Each wheel's brake (mod 2.10+); null = not wanted or not known. */
    var brakes by mutableStateOf<List<BrakeHeat>?>(null)
}

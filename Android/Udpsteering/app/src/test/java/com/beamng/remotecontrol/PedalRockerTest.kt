package com.beamng.remotecontrol

import android.view.Surface
import com.beamng.remotecontrol.input.BoardEnds
import com.beamng.remotecontrol.input.BoardLesson
import com.beamng.remotecontrol.input.BoardLesson.Hint
import com.beamng.remotecontrol.input.BoardLesson.Step
import com.beamng.remotecontrol.input.PedalFeel
import com.beamng.remotecontrol.input.PedalRocker
import com.beamng.remotecontrol.input.PedalRocker.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PedalRockerTest {

    private var nanos = 0L

    /** Half a second at [degrees] of tilt along the phone's long side, in device coordinates. */
    private fun PedalRocker.hold(degrees: Float, rotation: Int = Surface.ROTATION_90) {
        val a = Math.toRadians(degrees.toDouble())
        repeat(50) {
            nanos += 10_000_000
            follow(rotation, 0f, (9.81 * sin(a)).toFloat(), (9.81 * cos(a)).toFloat(), nanos)
        }
    }

    private fun rocker(ends: BoardEnds? = BoardEnds(0f, 15f, -10f)) = PedalRocker().also {
        it.ends = ends
        it.reset(2f)
    }

    @Test
    fun eachPedalHasItsOwnWay_andTheMiddlePressesNothing() {
        val r = rocker()
        r.hold(0f)
        assertEquals(State.READY, r.state)
        r.hold(2f)
        assertEquals(0f, r.level, 0f)
        r.hold(8.6f)
        assertEquals(0.33f, r.level, 0.03f)
        r.hold(20f)
        assertEquals(1f, r.level, 0f)
        r.hold(-5.75f)
        assertEquals(-0.33f, r.level, 0.03f)
        r.hold(-12f)
        assertEquals(-1f, r.level, 0f)
    }

    /** The screen of a phone lying flat may come up either way round; the board must not care. */
    @Test
    fun theSameEndStaysGas_whicheverWayTheScreenIs() {
        for (way in listOf(1, -1)) {
            val r = rocker(BoardEnds(0f, way * 15f, way * -15f))
            for (rotation in listOf(Surface.ROTATION_90, Surface.ROTATION_270)) {
                r.hold(0f, rotation)
                r.hold(20f, rotation)
                assertEquals(way.toFloat(), r.level, 0f)
            }
        }
    }

    @Test
    fun anEmptyBoardRestingOnItsEnd_pressesNothing() {
        val r = rocker()
        r.hold(20f)
        assertEquals(State.WAITING, r.state)
        assertEquals(0f, r.level, 0f)
        r.hold(0f)
        r.hold(20f)
        assertEquals(1f, r.level, 0f)
    }

    @Test
    fun aPhoneInTheHand_pressesNothing_untilTheBoardWasLevelAgain() {
        val r = rocker()
        r.hold(0f)
        r.hold(20f)
        r.hold(75f)
        assertEquals(State.LIFTED, r.state)
        assertEquals(0f, r.level, 0f)
        r.hold(20f)
        assertEquals(0f, r.level, 0f)
        assertEquals(State.WAITING, r.state)
    }

    @Test
    fun withoutALesson_orWithAnUselessOne_nothingIsPressed() {
        for (ends in listOf(null, BoardEnds(0f, 15f, 12f), BoardEnds(0f, 15f, -1f), BoardEnds(0f, Float.NaN, -10f))) {
            val r = rocker(ends)
            r.hold(0f)
            r.hold(20f)
            assertEquals(State.NOT_TAUGHT, r.state)
            assertEquals(0f, r.level, 0f)
        }
    }

    @Test
    fun brokenReadings_letGo() {
        val r = rocker()
        r.hold(0f)
        r.hold(20f)
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f)) {
            r.follow(Surface.ROTATION_90, bad, bad, bad, nanos + 1)
            assertEquals(0f, r.level, 0f)
        }
    }

    @Test
    fun everyFeel_startsAtNothingAndEndsFloored() {
        for (feel in PedalFeel.entries) for (rest in listOf(0.05f, 0.3f)) {
            assertEquals(0f, feel.press(rest, rest), 0f)
            assertEquals(1f, feel.press(1f, rest), 0f)
            var last = 0f
            for (i in 0..100) feel.press(i / 100f, rest).let { assertTrue(it >= last); last = it }
        }
        assertTrue(PedalFeel.SOFT.press(0.5f, 0.15f) < PedalFeel.DIRECT.press(0.5f, 0.15f))
    }

    private fun BoardLesson.show(angle: Float?, seconds: Float) = repeat((seconds * 50).toInt()) {
        nanos += 20_000_000
        add(angle, nanos)
    }

    @Test
    fun theLesson_takesOverWhatIsHeld_andFindsTheGasOnEitherSide() {
        for (way in listOf(1, -1)) {
            val lesson = BoardLesson()
            lesson.show(3f, 2f)
            assertEquals(Step.GAS, lesson.step)
            lesson.show(4f, 5f)
            assertEquals(Hint.FURTHER, lesson.hint)
            lesson.show(3f + way * 20f, 2f)
            assertEquals(Step.BRAKE, lesson.step)
            // The foot is still on the gas: it must not become the brake as well.
            lesson.show(3f + way * 20f, 5f)
            assertEquals(Hint.OTHER_SIDE, lesson.hint)
            lesson.show(3f - way * 12f, 2f)
            assertEquals(Step.DONE, lesson.step)
            val ends = lesson.ends!!
            assertTrue(ends.usable)
            assertEquals(3f, ends.middle, 0.01f)
            assertEquals(3f + way * 19f, ends.gas, 0.01f)
            assertEquals(3f - way * 11.4f, ends.brake, 0.01f)
        }
    }

    @Test
    fun theLesson_waitsWhileTheFootMoves_orThePhoneIsLifted() {
        val lesson = BoardLesson()
        repeat(200) { lesson.show(if (it % 2 == 0) 0f else 5f, 0.1f) }
        lesson.show(null, 5f)
        assertEquals(Hint.LIFTED, lesson.hint)
        assertEquals(Step.MIDDLE, lesson.step)
        assertNull(lesson.ends)
    }
}

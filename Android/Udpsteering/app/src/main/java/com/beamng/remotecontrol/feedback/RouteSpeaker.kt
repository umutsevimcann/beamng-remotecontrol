package com.beamng.remotecontrol.feedback

import android.content.Context
import android.content.res.Resources
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.Say
import com.beamng.remotecontrol.protocol.Turn
import com.beamng.remotecontrol.ui.AppLanguage
import com.beamng.remotecontrol.ui.drive.distance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.MissingResourceException
import kotlin.math.roundToInt

/**
 * The phone's own voice for the directions. Music on the phone is turned down while it speaks.
 * UI thread only; [shutdown] when the screen goes away.
 */
class RouteSpeaker(context: Context) {
    enum class State { STARTING, READY, MISSING }

    /** [State.MISSING]: no speech engine, or no voice for the language of the app. */
    var state by mutableStateOf(State.STARTING)
        private set

    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val locale = locale()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    } else {
        null
    }
    private var waiting: String? = null
    private var waitingMs = 0L
    // The speech engine reports from its own thread.
    @Volatile private var lastId = 0

    // Without an engine the listener is called before the constructor returns: launch puts it behind.
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status -> scope.launch { onStarted(status) } }

    private suspend fun onStarted(status: Int) {
        // Asking for the voices can take a slow phone long enough to drop frames.
        val found = status == TextToSpeech.SUCCESS && withContext(Dispatchers.Default) { chooseVoice() }
        state = if (found) State.READY else State.MISSING
        if (!found) return
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) = onEnd(id)
            override fun onStop(id: String, interrupted: Boolean) = onEnd(id)
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) = onEnd(id)
            override fun onError(id: String, errorCode: Int) = onEnd(id)
        })
        waiting?.takeIf { SystemClock.elapsedRealtime() - waitingMs < WAIT_MS }?.let { speak(it, true) }
        waiting = null
    }

    /** A voice that is on the phone goes first: over the network it would come late or not at all. */
    private fun chooseVoice(): Boolean = try {
        if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) false else {
            val given: Voice? = tts.voice
            if (given == null || given.isInstalled && !given.isNetworkConnectionRequired) true else {
                val own = tts.voices.orEmpty()
                    .filter { it.isInstalled && !it.isNetworkConnectionRequired && it.locale.speaks(locale) }
                    .maxWithOrNull(compareBy({ it.locale.country == locale.country }, { it.quality }))
                if (own != null) tts.setVoice(own) == TextToSpeech.SUCCESS else given.isInstalled
            }
        }
    } catch (e: RuntimeException) {
        false // Engines of some makers throw here instead of answering.
    }

    private val Voice.isInstalled get() = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()

    private fun Locale.speaks(other: Locale) = try {
        isO3Language == other.isO3Language
    } catch (e: MissingResourceException) {
        false
    }

    /** [now]: cuts off what is being said; otherwise it waits for its turn. */
    fun speak(sentence: String, now: Boolean) {
        if (state != State.READY) {
            waiting = sentence
            waitingMs = SystemClock.elapsedRealtime()
            return
        }
        // Refused during a phone call.
        if (!takeFocus()) return
        val id = ++lastId
        if (tts.speak(sentence, if (now) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id.toString()) != TextToSpeech.SUCCESS) giveFocus()
    }

    private fun onEnd(id: String) {
        if (id == lastId.toString()) giveFocus()
    }

    @Suppress("DEPRECATION") // The only way below Android 8.
    private fun takeFocus(): Boolean = AudioManager.AUDIOFOCUS_REQUEST_GRANTED ==
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) audio.requestAudioFocus(focus!!)
        else audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)

    @Suppress("DEPRECATION")
    private fun giveFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) audio.abandonAudioFocusRequest(focus!!) else audio.abandonAudioFocus(null)
    }

    fun shutdown() {
        scope.cancel()
        tts.stop()
        tts.shutdown()
        giveFocus()
    }

    companion object {
        private const val WAIT_MS = 4000L

        /** The language the sentences are written in, with the player's own country where it fits (en-US, es-MX). */
        private fun locale(): Locale {
            val app = AppLanguage.current()
            if (app == AppLanguage.PORTUGUESE) return Locale.forLanguageTag("pt-BR")
            val own = Locale.forLanguageTag(app.tag)
            val phone = Resources.getSystem().configuration.let {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) it.locales[0] else it.locale
            }
            return if (own.country.isEmpty() && phone.language == own.language) phone else own
        }

        /** [say] in the language of [res]. */
        fun sentence(res: Resources, say: Say, metric: Boolean): String = when (say) {
            is Say.Target -> res.getString(R.string.say_target, far(res, say.metres, metric))
            is Say.Ahead -> if (metric) {
                res.getString(R.string.say_in_m, step(say.metres.toFloat(), 50), res.getString(action(say.turn)))
            } else {
                res.getString(R.string.say_in_ft, step(say.metres * 3.2808f, 100), res.getString(action(say.turn)))
            }
            is Say.Now -> {
                val now = res.getString(R.string.say_now, res.getString(action(say.turn)))
                when (say.then) {
                    null, Turn.BACK -> now
                    Turn.LEFT, Turn.SLIGHT_LEFT -> res.getString(R.string.say_then_left, now)
                    Turn.RIGHT, Turn.SLIGHT_RIGHT -> res.getString(R.string.say_then_right, now)
                }
            }
            Say.WrongWay -> res.getString(R.string.say_wrong)
            Say.Arrived -> res.getString(R.string.say_arrived)
        }

        private fun action(turn: Turn) = when (turn) {
            Turn.LEFT -> R.string.say_left
            Turn.RIGHT -> R.string.say_right
            Turn.SLIGHT_LEFT -> R.string.say_slight_left
            Turn.SLIGHT_RIGHT -> R.string.say_slight_right
            Turn.BACK -> R.string.say_back
        }

        /** The sentences say "metres" in the form that goes with 50, 100, 150: other numbers need another one in some languages. */
        private fun step(v: Float, step: Int) = ((v / step).roundToInt() * step).coerceAtLeast(step).toString()

        private fun far(res: Resources, metres: Int, metric: Boolean): String {
            val (number, unit) = distance(metres, metric)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) inWords(res, number.toDouble(), unit) else res.getString(unit, number)
        }

        /** "1,8 kilometre": Android knows the right form of the unit for every number. */
        @RequiresApi(Build.VERSION_CODES.N)
        private fun inWords(res: Resources, number: Double, unit: Int): String = MeasureFormat.getInstance(res.configuration.locales[0], MeasureFormat.FormatWidth.WIDE).format(
            Measure(
                if (number % 1 == 0.0) number.toInt() else number,
                when (unit) {
                    R.string.unit_km -> MeasureUnit.KILOMETER
                    R.string.unit_m -> MeasureUnit.METER
                    R.string.unit_mi -> MeasureUnit.MILE
                    else -> MeasureUnit.FOOT
                },
            ),
        )
    }
}

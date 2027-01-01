package com.beamng.remotecontrol

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.feedback.RouteSpeaker
import com.beamng.remotecontrol.protocol.Say
import com.beamng.remotecontrol.protocol.Turn
import com.beamng.remotecontrol.ui.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpokenRouteTest {
    private fun inLanguage(tag: String) = ApplicationProvider.getApplicationContext<Context>().let { app ->
        app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }).resources
    }

    @Test fun sentences() {
        val res = inLanguage("tr")
        fun say(what: Say, metric: Boolean = true) = RouteSpeaker.sentence(res, what, metric)
        assertEquals("Hedef 1,8 kilometre uzakta", say(Say.Target(1812)))
        assertEquals("Hedef 2 kilometre uzakta", say(Say.Target(1990)))
        assertEquals("Hedef 1,1 mil uzakta", say(Say.Target(1812), false))
        assertEquals("200 metre sonra sağa dön", say(Say.Ahead(Turn.RIGHT, 195)))
        assertEquals("600 fit sonra hafif sola dön", say(Say.Ahead(Turn.SLIGHT_LEFT, 195), false))
        assertEquals("Şimdi sağa dön, ardından sola", say(Say.Now(Turn.RIGHT, Turn.LEFT)))
        assertEquals("Şimdi geri dön", say(Say.Now(Turn.BACK)))
    }

    /** Written to build/sentences.txt, to be read through by a human. */
    @Test fun everyLanguageHasItsOwnSentences() {
        val all = Turn.entries.map { Say.Ahead(it, 200) } + Turn.entries.map { Say.Now(it) } +
            listOf(Say.Target(1812), Say.Target(5000), Say.Target(300), Say.Now(Turn.RIGHT, Turn.LEFT), Say.Now(Turn.LEFT, Turn.SLIGHT_RIGHT), Say.WrongWay, Say.Arrived)
        val english = all.map { RouteSpeaker.sentence(inLanguage("en"), it, true) }
        val out = StringBuilder()
        for (language in AppLanguage.entries) for (metric in listOf(true, false)) {
            val said = all.map { RouteSpeaker.sentence(inLanguage(language.tag), it, metric) }
            out.append("${language.tag} $metric\n  ").append(said.joinToString("\n  ")).append("\n")
            assertEquals("$language: two different things sound the same", said.size, said.toSet().size)
            assertFalse("$language", said.any { '%' in it || it.isBlank() })
            if (language != AppLanguage.ENGLISH) assertTrue("$language is not translated", said.none { it in english })
        }
        File("build/sentences.txt").writeText(out.toString())
    }
}

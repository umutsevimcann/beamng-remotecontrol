package com.beamng.remotecontrol

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.network.News
import com.beamng.remotecontrol.ui.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NewsTest {

    private val file = News.bundled(ApplicationProvider.getApplicationContext<Context>())

    /** A version that misses a language, or a line in one, may not be released. */
    @Test fun everyVersionIsWrittenInEveryLanguage() {
        val versions = org.json.JSONObject(file).keys().asSequence().toList()
        assertTrue(versions.isNotEmpty())
        for (version in versions) {
            val english = News.lines(file, version, "en")
            assertTrue(version, english.isNotEmpty())
            for (language in AppLanguage.entries) {
                val lines = News.lines(file, version, language.tag)
                assertEquals("$version ${language.tag}", english.size, lines.size)
                if (language != AppLanguage.ENGLISH) assertNotEquals("$version ${language.tag} is English", english, lines)
                assertFalse("$version ${language.tag}: a long dash", lines.any { '\u2014' in it || '\u2013' in it })
            }
        }
        assertTrue("too large to be read from GitHub", file.toByteArray().size < News.MAX_BYTES)
    }

    @Test fun missingLanguageFallsBackToEnglish() {
        val part = """{"3.0.11": {"en": ["one"], "tr": ["bir"], "de": []}}"""
        assertEquals(listOf("bir"), News.lines(part, "3.0.11", "tr"))
        assertEquals(listOf("one"), News.lines(part, "3.0.11", "de"))
        assertEquals(listOf("one"), News.lines(part, "3.0.11", "ja"))
        assertTrue(News.lines(part, "3.0.12", "en").isEmpty())
    }

    @Test fun anythingElseShowsNothing() {
        for (bad in listOf("", "404: Not Found", "[]", "{}", """{"3.0.11": 5}""", """{"3.0.11": {"en": "text"}}""", """{"3.0.11": {"en": [1, null, {}, " "]}}"""))
            assertTrue(bad, News.lines(bad, "3.0.11", "en").isEmpty())
        val huge = """{"3.0.11": {"en": [${List(500) { "\"" + "x".repeat(5000) + "\\u0000\"" }.joinToString()}]}}"""
        val lines = News.lines(huge, "3.0.11", "en")
        assertTrue(lines.size <= 10 && lines.all { it.length <= 240 && '\u0000' !in it })
    }

    @Test fun newestVersionIsFoundByNumber() {
        assertEquals("3.0.10", News.newest("""{"3.0.9": {}, "3.0.10": {}, "3.0.8": {}}"""))
        assertNull(News.newest("no file"))
    }
}

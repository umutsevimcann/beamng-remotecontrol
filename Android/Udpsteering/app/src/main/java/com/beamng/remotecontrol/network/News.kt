package com.beamng.remotecontrol.network

import android.content.Context
import org.json.JSONObject

/**
 * What each version brought, in every language of the app: docs/news/news.json, as
 * {"3.0.10": {"en": ["...", ...], "tr": [...]}}. The copy inside the app is the one it was
 * built with. The copy on GitHub also knows newer versions and later corrections.
 */
object News {

    /** The largest file accepted from the network. */
    const val MAX_BYTES = 128 * 1024
    private const val MAX_LINES = 10
    private const val MAX_LETTERS = 240

    private var bundled: String? = null

    fun bundled(context: Context): String = bundled
        ?: runCatching { context.assets.open("news.json").bufferedReader().use { it.readText() } }.getOrDefault("").also { bundled = it }

    /** The lines for [version] in the language [tag], else in English; empty = the file has none. */
    fun lines(file: String, version: String, tag: String): List<String> = runCatching {
        val texts = JSONObject(file).optJSONObject(version) ?: return emptyList()
        val list = texts.optJSONArray(tag)?.takeIf { it.length() > 0 } ?: texts.optJSONArray("en") ?: return emptyList()
        (0 until minOf(list.length(), MAX_LINES)).mapNotNull { i ->
            // A string and nothing else: the page would print "null" or a number just as well.
            (list.opt(i) as? String)?.filterNot { it.isISOControl() }?.trim()?.take(MAX_LETTERS)?.takeIf { it.isNotEmpty() }
        }
    }.getOrDefault(emptyList())

    /** The newest version the file tells about. */
    fun newest(file: String): String? = runCatching {
        JSONObject(file).keys().asSequence().toList().reduceOrNull { a, b -> if (UpdateCheck.isNewer(b, a)) b else a }
    }.getOrNull()
}

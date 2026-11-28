package com.jckfr.salah

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Settings and the log index these arrays by position, so a missing item crashes the screen. */
class ResourceArraysTest {
    private fun parse(folder: String): Pair<Set<String>, Map<String, Int>> {
        val xml = File("src/main/res/$folder/strings.xml").readText()
        val keys = Regex("""<(string|plurals|string-array) name="([a-z0-9_]+)"""").findAll(xml).map { it.groupValues[2] }.toSet()
        val arrays = Regex("""<string-array name="([a-z_]+)">(.*?)</string-array>""", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .associate { it.groupValues[1] to Regex("<item>").findAll(it.groupValues[2]).count() }
        return keys to arrays
    }

    @Test fun arraysMatchTheListsTheyLabel() {
        for (folder in listOf("values", "values-ar")) {
            val arrays = parse(folder).second
            assertEquals(folder, Method.entries.size, arrays["methods"])
            assertEquals(folder, SOUNDS.size, arrays["sound_names"])
            assertEquals(folder, RECITERS.size, arrays["reciter_names"])
            assertEquals(folder, LATE_REASON_COUNT, arrays["late_reasons"])
            assertEquals(folder, PRAYERS.size, arrays["prayers"])
            assertEquals(folder, 5, arrays["status"])
            assertEquals(folder, 2, arrays["asr"])
        }
    }

    @Test fun arabicHasEveryKey() {
        assertEquals(parse("values").first, parse("values-ar").first)
    }
}

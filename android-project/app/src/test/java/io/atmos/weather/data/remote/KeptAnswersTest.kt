package io.atmos.weather.data.remote

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KeptAnswersTest {
    @get:Rule val folder = TemporaryFolder()
    private val hour = 3_600_000L; private val now = 1_800_000_000_000L

    @Test fun aForecastIsReadOnceAnHourHoweverOftenTheWeatherIsLookedAt() = runBlocking {
        val kept = KeptAnswers(folder.root); var asked = 0; repeat(12) { i -> assertEquals("answer ${1 + i / 6}", kept.text("town", hour, now + i * 600_000L) { "answer ${++asked}" }) }; assertEquals(2, asked)
        // The look with the app closed starts from nothing every time.
        assertEquals("answer 2", KeptAnswers(folder.root).text("town", hour, now + 11 * 600_000L) { fail(); "" })
        assertEquals("another place has an answer of its own", "x", kept.text("other", hour, now) { "x" })
    }
    @Test fun anOldForecastIsBetterThanNoneButNotForEver() = runBlocking {
        val kept = KeptAnswers(folder.root); kept.text("town", hour, now) { "yes" }; val down: suspend () -> String = { throw java.io.IOException("down") }
        assertEquals("yes", kept.text("town", hour, now + 5 * hour, ask = down)); assertTrue(runCatching { kept.text("town", hour, now + 7 * hour, ask = down) }.isFailure); assertTrue(runCatching { kept.text("never", hour, now, ask = down) }.isFailure)
    }
    @Test fun nothingAboutWhatWasAskedForStandsInTheFileName() = runBlocking {
        KeptAnswers(folder.root).text("cwa F-D0047-061 secret", hour, now) { "a" }; assertTrue(folder.root.list()!!.single().matches(Regex("[0-9a-f]{40}")))
    }
}

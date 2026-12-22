package io.atmos.weather.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** The opening film fits every window shape, moves as it was designed and never delays an alert or a deep link. */
class AppIntroTest {
    /** Phones, a closed and an open foldable, tablets, split windows; both ways up. */
    private val windows=listOf(1080 to 2400,968 to 2376,1220 to 2712,1440 to 3200,1080 to 1920,720 to 1280,948 to 1048,1968 to 2184,2076 to 2152,1536 to 2048,1600 to 2560,
        1080 to 1180,640 to 1600,600 to 2000,1080 to 1080).flatMap{(w,h)->listOf(w to h,h to w)}

    /** Where the finished name and the largest sun stand in each file, as shares of its shorter side (film.py: look()). */
    private fun name(c:AppIntro.Cut):Float=lay(c,.50f,.72f,800f/1080f)
    private fun lay(c:AppIntro.Cut,square:Float,tall:Float,wide:Float):Float {
        val s=min(c.width,c.height).toFloat();val q=((max(c.width,c.height)/s-1f)/(2400f/1080f-1f)).coerceIn(0f,1f)
        return square+((if(c.height>=c.width)tall else wide)-square)*q
    }

    @Test fun theFilmCoversEveryWindowAndKeepsItsNameWhole() {
        assertFalse(AppIntro.Cut.suits(600,2000));assertFalse(AppIntro.Cut.suits(0,0))
        for((w,h) in windows.filter{(w,h)->min(w,h)!=600}) {
            assertTrue("$w x $h",AppIntro.Cut.suits(w,h))
            val c=AppIntro.Cut.of(w,h);val (fw,fh)=c.covering(w,h)
            assertTrue("$w x $h not covered",fw>=w&&fh>=h)
            assertEquals("$w x $h stretched",c.width/c.height.toFloat(),fw/fh.toFloat(),.004f)
            // Nothing is enlarged beyond what still looks sharp, or cut so far that the name touches the edge.
            assertTrue("$w x $h loses too much: $c",fw.toFloat()/w*fh/h<1.34f)
            val width=name(c)*min(c.width,c.height)*fw/c.width
            assertTrue("$w x $h name cut",width<w*.92f)
            assertTrue("$w x $h name tiny",width>min(w,h)*.40f)
        }
        assertEquals(AppIntro.Cut.TALL,AppIntro.Cut.of(1440,3200));assertEquals(AppIntro.Cut.SQUARE,AppIntro.Cut.of(1968,2184));assertEquals(AppIntro.Cut.WIDE,AppIntro.Cut.of(2400,1080))
        // A window without a size yet cannot break it.
        AppIntro.Cut.of(0,0)
    }

    /** 26.1.002 froze here: while the first frame goes out, Android waits on the surface without a time limit. */
    @Test fun theVideoNeverTakesPartInTheFirstFrameOfTheWindow() {
        val player=File("src/main/java/io/atmos/weather/ui/AppIntro.kt").readText()
        val joins=player.substringAfter("override fun onAttachedToWindow()").substringBefore("override fun onSizeChanged")
        assertTrue(joins.contains("postOnAnimation{postOnAnimation{"));assertEquals(1,Regex("addView\\(").findAll(player.substringAfter("private class Film(")).count())
        for(own in listOf("EGL14","GLES","HandlerThread","CountDownLatch","TextureView"))assertFalse(own,Regex("\\b$own").containsMatchIn(player))
        for(c in AppIntro.Cut.entries)assertTrue(c.name,File("src/main/res/raw/thinn_film_${c.name.lowercase()}.mp4").length() in 200_000..3_500_000)
    }

    @Test fun onlyAnOrdinaryLauncherStartPlaysTheFilm() {
        fun wanted(action:String?="android.intent.action.MAIN",launcher:Boolean=true,keys:Set<String> =emptySet(),restored:Boolean=false,
            enabled:Boolean=true,reduced:Boolean=false,warning:Boolean=false)=AppIntro.wanted(action,launcher,keys,restored,enabled,reduced,warning)
        assertTrue(wanted())
        assertTrue(wanted(keys=setOf("profile")))
        assertFalse(wanted(keys=setOf("open_earthquake_center")))
        assertFalse(wanted(keys=setOf("open_weather_alarms")))
        assertFalse(wanted(action=null))
        assertFalse(wanted(action="android.intent.action.VIEW"))
        assertFalse(wanted(launcher=false))
        assertFalse(wanted(restored=true))
        assertFalse(wanted(enabled=false))
        assertFalse(wanted(reduced=true))
        assertFalse(wanted(warning=true))
    }
}

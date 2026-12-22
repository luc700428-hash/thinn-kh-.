package io.atmos.weather.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The opening film fits every window shape, moves as it was designed and never delays an alert or a deep link. */
class AppIntroTest {
    /** Phones, a closed and an open foldable, tablets, split windows; both ways up. */
    private val windows=listOf(1080 to 2400,968 to 2376,1220 to 2712,1440 to 3200,1080 to 1920,720 to 1280,948 to 1048,1968 to 2184,2076 to 2152,1536 to 2048,1600 to 2560,
        1080 to 1180,640 to 1600,600 to 2000,1080 to 1080).flatMap{(w,h)->listOf(w to h,h to w)}

    @Test fun sunAndNameStayWholeInEveryWindow() {
        val score=IntroScore()
        for((w,h) in windows) {
            score.at(1.75,w,h)
            assertTrue("$w x $h sun cut",score.sun[2]+abs(score.sun[0])<w/2f&&score.sun[2]+abs(score.sun[1])<h/2f)
            assertTrue("$w x $h sun lost",score.sun[2]>min(w,h)*.22f)
            // The glass reaches past every corner of the window.
            assertTrue("$w x $h glass",score.pane[1]>kotlin.math.hypot(w.toDouble(),h.toDouble())/2)
            score.at(3.6,w,h)
            assertEquals(IntroScore.SEGMENTS,score.segmentCount);assertEquals(IntroScore.ARCS,score.arcCount)
            val left=score.word[0];val right=score.word[0]+835*score.word[2]
            assertEquals("$w x $h off centre",-left,right,.5f)
            assertTrue("$w x $h name cut",right<w*.45f&&right>min(w,h)*.24f)
            // The sun has become the dot of the first i, the glass the accent of the last.
            assertEquals(score.word[1]-132.5f*score.word[2],score.sun[1],.8f)
            assertTrue(score.sun[2] in 13f*score.word[2]..18f*score.word[2])
            assertEquals(10.5f*score.word[2],(score.pane[2]-score.pane[3])/2,.3f)
        }
    }

    @Test fun foldingThroughASquareWindowChangesNothingAtOnce() {
        for(a in 900..1300 step 4) {
            val one=IntroScore.nameWidth(a,1100)/min(a,1100);val two=IntroScore.nameWidth(a+4,1100)/min(a+4,1100)
            assertTrue("name jumps at $a",abs(one-two)<.004);assertTrue(abs(IntroScore.sunRadius(a,1100)-IntroScore.sunRadius(a+4,1100))<4)
        }
        // Windows without a size yet cannot break it.
        IntroScore().apply{at(1.0,0,0);assertTrue(sun.all{it.isFinite()}&&pane.all{it.isFinite()}&&glass.all{it.isFinite()})}
    }

    /** Every number of the film as the approved design works it out (made with the program the video was drawn with). */
    @Test fun movesAsDesigned() {
        val score=IntroScore();var checked=0
        for(line in File("src/test/resources/intro_score.txt").readLines().filter{it.isNotBlank()}) {
            val v=line.split(' ').map{it.toDouble()};val (w,h)=v;val t=v[2];score.at(t,w.toInt(),h.toInt())
            val mine=score.sun.toList()+score.light.toList()+score.pane.toList()+score.glass.toList()+score.edge.toList()+score.stroke.take(3)+score.word.take(3)+
                listOf(score.segmentCount.toFloat(),score.arcCount.toFloat(),score.segments.take(score.segmentCount*4).sum(),
                    (0 until score.arcCount).sumOf{kotlin.math.asin(score.arcOpenings[it*4].toDouble().coerceIn(-1.0,1.0))*2}.toFloat())
            assertEquals(v.size-3,mine.size)
            for((i,want) in v.drop(3).withIndex())assertEquals("$w x $h at $t s, number $i",want,mine[i].toDouble(),max(abs(want)*.002,.02))
            checked++
        }
        assertTrue(checked>=100)
    }

    @Test fun nothingJumpsFromOneFrameToTheNext() {
        for((w,h) in windows) {
            val score=IntroScore();var x=0f;var y=0f;var r=0f;val small=min(w,h)
            for(i in 0..(3.9*120).toInt()) {
                score.at(i/120.0,w,h)
                if(i>0){assertTrue("$w x $h sun jumps at ${i/120f}",abs(score.sun[0]-x)<small*.02f&&abs(score.sun[1]-y)<small*.02f&&abs(score.sun[2]-r)<small*.025f)}
                x=score.sun[0];y=score.sun[1];r=score.sun[2]
            }
        }
    }

    @Test fun theShaderKnowsEveryNumberThePlayerSends() {
        val shader=File("src/main/assets/intro/opening.frag").readText();val player=File("src/main/java/io/atmos/weather/ui/IntroStage.kt").readText()
        assertTrue(shader.startsWith("#version 300 es"))
        val sent=Regex("= at\\(\"(\\w+)\"\\)").findAll(player).map{it.groupValues[1]}.toList()
        assertEquals(13,sent.size);for(name in sent)assertTrue(name,Regex("uniform \\w+ $name\\b").containsMatchIn(shader))
        assertTrue(shader.contains("segA[${IntroScore.SEGMENTS}]")&&shader.contains("arcA[${IntroScore.ARCS}]"))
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

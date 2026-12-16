package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.time.Duration

/**
 * Every settings and tools screen, in every language written with spaces, on the narrowest phone
 * width (a folded cover screen) and a tablet pane: no text may be squeezed into one or two letters
 * per line, which is what a row looks like when its buttons take all the room.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="xhdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class LanguageLayoutAuditTest {
    private val ctx:Application get()=RuntimeEnvironment.getApplication()
    @After fun back()=I18n.set(ctx,I18n.Lang.ZH_TW)

    private fun nodes(view:View):List<SemanticsNode> {
        fun walk(n:SemanticsNode):List<SemanticsNode> = listOf(n)+n.children.flatMap{walk(it)}
        if(view is RootForTest)return walk(view.semanticsOwner.rootSemanticsNode)
        return if(view is ViewGroup)(0 until view.childCount).flatMap{nodes(view.getChildAt(it))} else emptyList()
    }
    private fun squeezed(n:SemanticsNode):String? {
        if(!n.config.contains(SemanticsActions.GetTextLayoutResult))return null
        val results=mutableListOf<TextLayoutResult>()
        if(n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)!=true)return null
        val r=results.firstOrNull()?:return null
        val text=r.layoutInput.text.text
        if(r.lineCount<3)return null
        val narrow=(0 until r.lineCount).count{line->text.substring(r.getLineStart(line),r.getLineEnd(line)).trim().length<=2}
        return if(narrow*2>=r.lineCount)text else null
    }
    private fun audit(name:String,widthDp:Int,content:@Composable ()->Unit):List<String> {
        val density=2;val w=widthDp*density;val h=2400*density
        val c=Robolectric.buildActivity(ComponentActivity::class.java).setup();val a=c.get();val view=ComposeView(a)
        io.atmos.weather.stillAnimations(a)
        try {
            view.setContent{ThinnAppTheme{AdaptiveWindowProvider{content()}}}
            val parent=FrameLayout(a).apply{addView(view,ViewGroup.LayoutParams(w,h))};a.setContentView(parent)
            var bmp:Bitmap?=null
            repeat(4){shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));parent.layout(0,0,w,h)}
            val bad=nodes(parent).mapNotNull{squeezed(it)}
            if(bad.isNotEmpty()){bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also{parent.draw(Canvas(it))}
                File("build/language-audit").apply{mkdirs()}.let{File(it,"$name.png").outputStream().use{s->bmp.compress(Bitmap.CompressFormat.PNG,60,s)}}}
            return bad.map{"$name: $it"}
        } finally {view.disposeComposition();c.pause().stop().destroy()}
    }
    @Test fun noTextIsSqueezedLetterByLetterInAnyLanguage() {
        val screens:List<Pair<String,@Composable ()->Unit>> = listOf(
            "settings" to {AppGlassSettingsPage(io.atmos.weather.presentation.home.WeatherAppearance(),{},false,{},{},{},{},{})},
            "tools" to {AppGlassToolsPage({},{},{},{})},
            "widgets" to {WidgetSettingsPage{}},
            "island" to {IslandSettingsPage{}},
            "reminders" to {androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())){io.atmos.weather.comfort.ComfortSections{}}},
            "briefings" to {io.atmos.weather.briefing.WeatherBriefingSettingsPage{}},
            "lifestyle" to {io.atmos.weather.lifestyle.LifestyleSettingsPage{}},
            "language" to {LanguagePage{}},
            "appearance" to {IOS27AppearancePage({})},
            "theme" to {ThemeColorPage{}},
            "seismic-settings" to {io.atmos.weather.earthquake.EarthquakeSettingsPage{}},
            "diagnostics" to {io.atmos.weather.presentation.home.SettingsDiagnosticsPage{}},
            "alarms" to {io.atmos.weather.alarm.WeatherAlarmPage{}},
        )
        val problems=mutableListOf<String>()
        for(lang in I18n.Lang.entries.filter{it!=I18n.Lang.SYSTEM&&it!=I18n.Lang.ZH_TW&&it!=I18n.Lang.ZH_HK&&it!=I18n.Lang.ZH_CN&&it!=I18n.Lang.JA}) {
            I18n.set(ctx,lang)
            for((name,screen) in screens)for(width in listOf(320,600))
                problems+=runCatching{audit("$name-${lang.code}-$width",width,screen)}.getOrElse{listOf("$name-${lang.code}: ${it.javaClass.simpleName} ${it.message?.take(120)}")}
        }
        assertTrue(problems.joinToString("\n"),problems.isEmpty())
    }
}


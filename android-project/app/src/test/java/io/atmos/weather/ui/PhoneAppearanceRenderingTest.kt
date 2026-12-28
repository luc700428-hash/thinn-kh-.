package io.atmos.weather.ui
import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.*
import androidx.lifecycle.ViewModelStore
import io.atmos.weather.domain.model.*
import io.atmos.weather.domain.repository.*
import io.atmos.weather.presentation.home.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*

internal fun unmergedTag(view:android.view.View,tag:String):SemanticsNode {
 fun walk(n:SemanticsNode):List<SemanticsNode> =listOf(n)+n.children.flatMap{walk(it)}
 fun collect(v:android.view.View):List<SemanticsNode> =if(v is androidx.compose.ui.node.RootForTest)walk(v.semanticsOwner.unmergedRootSemanticsNode)
  else if(v is android.view.ViewGroup)(0 until v.childCount).flatMap{collect(v.getChildAt(it))} else emptyList()
 return collect(view).single{it.config.contains(SemanticsProperties.TestTag)&&it.config[SemanticsProperties.TestTag]==tag}
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class PhoneAppearanceRenderingTest:IPadFixture() {
 override val reduceTransparency=false
 @Test fun realPhoneShowsSquarePastelsAndReadableWeatherAboveItsDock() {
  // The advice for the day is longer in the morning; the check is made at nine in the evening whenever it runs.
  val zone=java.util.TimeZone.getDefault();java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("GMT%+d:00".format(Math.floorMod(21-java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).hour+11,24)-11)))
  installOfflineWorkspaceNetwork();val context=RuntimeEnvironment.getApplication();initializeWorkspaceWorkers(context)
  val repo=object:WeatherDataRepository{override suspend fun load(city:WeatherCity,forceRefresh:Boolean)=WeatherLoadResult.Success(weather().copy(city=city,condition=WeatherCondition.CLEAR,isDay=true),false,false)}
  val store=ViewModelStore();val vm=WeatherViewModel(repo,context);store.put("weather",vm)
  windowWidth=412;windowHeight=915
  try{for(dark in listOf(false,true))render(dark,1f,"phone-theme",{AdaptiveWindowProvider{WeatherHomeScreen(vm,{})}}){view,_->
   settle(view){nodes(view).any{it.config.contains(SemanticsProperties.Text)&&it.config[SemanticsProperties.Text].any{t->t.text.contains("現在的天氣")}}}
   val dock=nodes(view).single{it.config.contains(SemanticsProperties.Role)&&it.config[SemanticsProperties.Role]==Role.Tab&&text(it,"天氣")}.boundsInRoot
   // On Christmas Eve the card of the sleigh stands above the rest, taller once he flies: what follows then scrolls below the dock.
   // The island's card is one picture with its words at its foot: only its upper edge looks out above the tab bar.
   if(!io.atmos.weather.santa.SantaRoute.visible(java.time.Instant.now(),java.time.ZoneId.systemDefault()))nodes(view).filter{it.config.contains(SemanticsProperties.Text)&&it.boundsInRoot.height>0&&it.boundsInRoot.width>100&&!text(it,"臺灣")}.forEach{assertTrue("Text under the dock: ${it.config[SemanticsProperties.Text]} ${it.boundsInRoot} dock=$dock",it.boundsInRoot.bottom<=dock.top-4)}
   save(view,"phone-weather-pastel-$dark")
   tapVisible(view,"設定");tapVisible(view,"主題顏色")
   // r62: each theme shows a small painted screen (wider than tall) instead of a square swatch.
   val preview=unmergedTag(view,"theme-swatch-${AppThemeColor.entries.first().id}").boundsInRoot
   assertTrue(preview.width>preview.height&&preview.height>0f)
   assertEquals(30,AppThemeColor.entries.size)
   val firstOptions=nodes(view).filter{it.config.contains(SemanticsProperties.ContentDescription)&&it.config[SemanticsProperties.ContentDescription].any{s->s.startsWith("主題顏色：")}}
   assertTrue(firstOptions.isNotEmpty())
   save(view,"phone-theme-gallery-$dark")
   assertTrue(tagged(view,"theme-color-gallery").config[SemanticsActions.ScrollToIndex].action!!.invoke(AppThemeColor.STONE.ordinal))
   pump(view).recycle()
   assertTrue(nodes(view).any{it.config.contains(SemanticsProperties.ContentDescription)&&"主題顏色：霧灰" in it.config[SemanticsProperties.ContentDescription]})
   val back=nodes(view).single{it.config.contains(SemanticsProperties.ContentDescription)&&"返回" in it.config[SemanticsProperties.ContentDescription]&&it.config.contains(SemanticsActions.OnClick)}
   assertTrue(back.config[SemanticsActions.OnClick].action!!.invoke());pump(view).recycle()
   tapVisible(view,"外觀");save(view,"phone-appearance-pastel-$dark")
   // r99: a settings sub-page hides the tab bar (its round buttons covered the page); back brings it back.
   assertTrue(nodes(view).none{it.config.contains(SemanticsProperties.Role)&&it.config[SemanticsProperties.Role]==Role.Tab&&text(it,"天氣")})
   val leave=nodes(view).first{it.config.contains(SemanticsProperties.ContentDescription)&&"返回" in it.config[SemanticsProperties.ContentDescription]&&it.config.contains(SemanticsActions.OnClick)}
   assertTrue(leave.config[SemanticsActions.OnClick].action!!.invoke());pump(view).recycle();pump(view).recycle()
   tapVisible(view,"天氣")
  }}finally{store.clear();java.util.TimeZone.setDefault(zone)}
 }
}

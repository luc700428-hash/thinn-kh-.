package io.atmos.weather.ui

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.location.PlaceNow
import io.atmos.weather.location.PlacePreview
import io.atmos.weather.presentation.home.LocationFeedback
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*

/** The places page: weather cards for saved places, and search results with the weather there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="zh-rTW-mdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class PlacesPageRenderingTest:IPadFixture() {
    override var windowWidth=412
    override var windowHeight=915

    private val taipei=WeatherCity("tw-taipei","台灣 · 臺北市",GeoPoint(25.04,121.56))
    private val tokyo=WeatherCity("om-1","日本 · 東京都 · 東京",GeoPoint(35.68,139.69))
    private val chongqing=WeatherCity("om-2","中国 · 重庆市",GeoPoint(29.56,106.55))
    private val hongKong=WeatherCity("om-3","中國 · 香港特別行政區 · 旺角",GeoPoint(22.32,114.17))
    private val hualien=WeatherCity("tw-hualien","台灣 · 花蓮縣 · 花蓮市",GeoPoint(23.98,121.6))

    private val sapporo=WeatherCity("om-4","日本 · 北海道 · 札幌",GeoPoint(43.06,141.35))
    private val kaohsiung=WeatherCity("tw-kaohsiung","台灣 · 高雄市",GeoPoint(22.63,120.30))
    private fun seed() {
        PlacePreview.seed(sapporo.coordinate,PlaceNow(-3,73,true,0,-6,9*3600))
        PlacePreview.seed(kaohsiung.coordinate,PlaceNow(27,0,true,30,22,8*3600))
        PlacePreview.seed(taipei.coordinate,PlaceNow(24,2,true,27,20,8*3600))
        PlacePreview.seed(tokyo.coordinate,PlaceNow(9,0,false,12,4,9*3600))
        PlacePreview.seed(chongqing.coordinate,PlaceNow(13,61,true,15,11,8*3600))
        PlacePreview.seed(hongKong.coordinate,PlaceNow(21,3,true,23,18,8*3600))
        PlacePreview.seed(hualien.coordinate,PlaceNow(22,95,true,25,19,8*3600))
    }

    @Test fun skiesForEveryKindOfWeather() {
        val ctx=RuntimeEnvironment.getApplication()
        I18n.set(ctx,I18n.Lang.ZH_TW);runCatching{installOfflineWorkspaceNetwork()};seed()
        render(true,1f,"places-skies",{AdaptiveWindowProvider{
            PlacesPage(kaohsiung,listOf(kaohsiung,tokyo,chongqing,hongKong,sapporo),emptyList(),false,null,LocationFeedback(),{},{},{},{},{})
        }}){view,_->repeat(4){pump(view).recycle()};save(view,"places-skies")}
        render(true,1f,"temperature-unit",{AdaptiveWindowProvider{TemperatureUnitPage{}}}){view,_->
            repeat(3){pump(view).recycle()}
            val texts=nodes(view).flatMap{n->if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].map{it.text} else emptyList()}
            assertTrue(texts.toString(),texts.contains("依手機地區自動"))
            save(view,"temperature-unit")
        }
    }

    @Test fun placesListAndSearchResults() {
        val ctx=RuntimeEnvironment.getApplication()
        I18n.set(ctx,I18n.Lang.ZH_TW);runCatching{installOfflineWorkspaceNetwork()};seed()
        val saved=listOf(taipei,tokyo,chongqing,hongKong)
        render(true,1f,"places-list",{AdaptiveWindowProvider{
            PlacesPage(taipei,saved,emptyList(),false,null,LocationFeedback(),{},{},{},{},{})
        }}){view,_->
            repeat(4){pump(view).recycle()}
            val texts=nodes(view).flatMap{n->if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].map{it.text} else emptyList()}
            assertTrue(texts.toString(),texts.contains("地點"))
            assertTrue(texts.toString(),texts.contains("我的地點"))
            assertTrue(texts.toString(),texts.contains("24°"))
            // Simplified names from map services are shown the Traditional way, and Hong Kong by its own name.
            assertTrue(texts.toString(),texts.contains("重慶市"))
            assertFalse(texts.toString(),texts.any{it.contains("中国")||it.contains("重庆")||it.contains("特別行政區")})
            assertTrue(texts.toString(),texts.contains("旺角"))
            save(view,"places-list")
        }
        render(true,1f,"places-search",{AdaptiveWindowProvider{
            PlacesPage(taipei,saved,listOf(hualien,taipei,tokyo),false,null,LocationFeedback(),{},{},{},{},{},initialQuery="花")
        }}){view,_->
            repeat(4){pump(view).recycle()}
            val texts=nodes(view).flatMap{n->if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].map{it.text} else emptyList()}
            assertTrue(texts.toString(),texts.contains("取消"))
            assertTrue(texts.toString(),texts.any{it.contains("22°")})
            save(view,"places-search")
        }
        render(false,1f,"places-list-light",{AdaptiveWindowProvider{
            PlacesPage(taipei,saved,emptyList(),false,null,LocationFeedback(),{},{},{},{},{})
        }}){view,_->repeat(4){pump(view).recycle()};save(view,"places-list-light")}
        I18n.set(ctx,I18n.Lang.EN)
        render(true,1f,"places-list-en",{AdaptiveWindowProvider{
            PlacesPage(taipei,saved,emptyList(),false,null,LocationFeedback(),{},{},{},{},{})
        }}){view,_->
            repeat(4){pump(view).recycle()}
            val texts=nodes(view).flatMap{n->if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].map{it.text} else emptyList()}
            // Place names saved from a Chinese search are data; everything the app writes is English.
            assertFalse(texts.toString(),texts.any{Regex("[\\u4e00-\\u9fff]").containsMatchIn(it)&&listOf("旺角","重慶","東京").none{d->it.contains(d)}})
            assertTrue(texts.toString(),texts.contains("Places"))
            save(view,"places-list-en")
        }
        // Fahrenheit: every temperature on the page follows the setting.
        Temp.set(ctx,true)
        render(true,1f,"places-list-f",{AdaptiveWindowProvider{
            PlacesPage(taipei,saved,emptyList(),false,null,LocationFeedback(),{},{},{},{},{})
        }}){view,_->
            repeat(4){pump(view).recycle()}
            val texts=nodes(view).flatMap{n->if(n.config.contains(SemanticsProperties.Text))n.config[SemanticsProperties.Text].map{it.text} else emptyList()}
            assertTrue(texts.toString(),texts.contains("75°"))
            assertTrue(texts.toString(),texts.any{it.contains("81°")&&it.contains("68°")})
            save(view,"places-list-f")
        }
        Temp.set(ctx,false)
        I18n.set(ctx,I18n.Lang.ZH_TW)
    }
}

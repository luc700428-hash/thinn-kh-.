import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class LifeIndexCardsAreTheSameSize(unittest.TestCase):
 """LUC (2026-12-19): 生活指數 cards were different sizes, and one showed a bare plate under it."""
 def setUp(self):
  s=(SRC/'insights/WeatherInsightsPage.kt').read_text()
  self.life=s.split('Column(Modifier.testTag("insights-life")',1)[1].split('GlassSurface(Modifier.testTag("insights-air"))',1)[0]
 def test_cards_are_not_stretched_to_the_tallest(self):
  code='\n'.join(l for l in self.life.splitlines() if not l.strip().startswith('//'))
  self.assertNotIn('IntrinsicSize.Min',code)
  self.assertNotIn('.fillMaxHeight()',self.life)
 def test_fixed_line_counts(self):
  self.assertIn('Text(item.reason,color=p.onSurfaceVariant,fontSize=14.sp,lineHeight=19.sp,minLines=2,maxLines=2,',self.life)
  self.assertIn('Text(item.title,color=p.onSurfaceVariant,fontSize=14.sp,maxLines=1,',self.life)
  self.assertIn('Text(item.word,color=tint,fontSize=21.sp,fontWeight=FontWeight.Bold,maxLines=1,',self.life)
 def test_glass_card_rim_covers_the_whole_card(self):
  c=(SRC/'ui/AppleComponents.kt').read_text()
  body=c.split('fun AppleGlassCard(',1)[1].split('fun AppleSpringButton(',1)[0]
  self.assertIn('.clip(shape).thinnBackdrop(opaque,radius)\n',body)
  self.assertIn('.border(BorderStroke(.75.dp, rim), shape)) {',body)
  self.assertIn('Column(Modifier.fillMaxWidth().padding(contentPadding), content = content)',body)


class RadarPlaysOnlyWhenEverythingIsLoaded(unittest.TestCase):
 """LUC's video of 26.0.448: the time bar jumped back and forth, the title said 載入中 while
 playing, and some pictures were grey and see-through."""
 def setUp(self):
  self.v=(SRC/'radar/NativeRadarViewer.kt').read_text()
 def test_waits_for_all_pictures(self):
  self.assertIn('if(!ready&&failedRounds<3)return@withFrameNanos',self.v)
  self.assertIn('failedRounds=if(frames.all{complete(it.path)})0 else failedRounds+1',self.v)
  self.assertIn('val cutGate=Semaphore(2);val globalGate=Semaphore(3)',self.v)
 def test_no_loading_title_while_playing(self):
  self.assertIn('if(!playing&&chosen!=null&&chosen.path !in buffered)',self.v)
 def test_short_clean_blend(self):
  r=(SRC/'radar/RadarTemporalRendering.kt').read_text()
  self.assertIn('val blend=RadarPlayback.blend(fraction,scene.motion!=null)',r)
  self.assertIn('paint(scene.lower,scene.motion?.forward,fraction,1f-blend,false)',r)
  p=(SRC/'radar/RadarPlayback.kt').read_text()
  self.assertIn('fun blend(fraction:Float,moving:Boolean):Float',p)


class SatelliteForecastDoesNotFlicker(unittest.TestCase):
 def setUp(self):
  self.s=(SRC/'satellite/SatelliteViewer.kt').read_text()
 def test_morph_is_a_true_mix(self):
  self.assertIn('compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen',self.s)
  self.assertIn('drawForecastImage(v, pick(morphPics[k + 1]), f, androidx.compose.ui.graphics.BlendMode.Plus)',self.s)
  self.assertNotIn('drawForecast(v, morphPics[k], 1f)',self.s)
 def test_observation_fades_out_into_the_forecast(self):
  self.assertIn('Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (crossing) 1f - blend() else 1f })',self.s)
 def test_soft_edges(self):
  self.assertIn('val feather = (maxOf(w, h) * .05f).coerceAtLeast(1f)',self.s)
  self.assertIn('val ramp = edgeFade((rr - .1f) / .4f)',self.s)

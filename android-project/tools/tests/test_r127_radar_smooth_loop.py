import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class RadarLoadsEverythingThenPlaysSmoothly(unittest.TestCase):
 def setUp(self):
  self.v=(SRC/'radar/NativeRadarViewer.kt').read_text()
  self.loop=self.v.split('    LaunchedEffect(playing,frames,lifecycle,reduce) {',1)[1].split('    // The playback position changes every display frame',1)[0]
 def test_playback_waits_for_every_picture(self):
  self.assertIn('if(!ready&&failedRounds<3)return@withFrameNanos',self.loop)
  self.assertIn('failedRounds=if(frames.all{complete(it.path)})0 else failedRounds+1',self.v)
  self.assertIn('bufferedViewport=want;fullPass=false;failedRounds=0}',self.v)
  self.assertIn('"載入全部後開始播放 "',self.v)
  self.assertIn('val cutGate=Semaphore(2);val globalGate=Semaphore(3)',self.v)
 def test_no_picture_by_picture_stepping(self):
  self.assertNotIn('loaded.firstOrNull{it>now}',self.v)
  self.assertIn('RadarPlayback.advanceBridged(position,elapsed,frames.size,loaded)',self.loop)
 def test_loop_restart_fades_from_last_to_first(self):
  self.assertIn('wrap+=(elapsed/1_000_000.0/RadarPlayback.WRAP_MILLIS)',self.loop)
  self.assertIn('return RadarScene(a,b,wrap.coerceIn(0f,1f),la,lb,motions[a.path to b.path])',self.v)
  self.assertIn('sceneAt(position,label=true)',self.v)
 def test_r124_play_button_and_sharp_still_picture_are_kept(self):
  self.assertIn('io.atmos.weather.ui.MapTimelineCard(playing,frames.size>1&&!reduce,',self.v)
  self.assertIn('drawRadarLayers(camera,density,emptyMap(),crisp,opacity,dark,smooth=true)',self.v)
 def test_gap_math_is_unit_tested(self):
  t=(SRC.parents[4]/'test/java/io/atmos/weather/radar/RadarPlaybackTest.kt').read_text()
  self.assertIn('aMissingPictureIsCrossedWithAFadeNotAJump',t)
  p=(SRC/'radar/RadarPlayback.kt').read_text()
  self.assertIn('fun bridge(position:Float,loaded:List<Int>):RadarSample?',p)

def code(text):
 return '\n'.join(l for l in text.splitlines() if not l.strip().startswith(('#','//')))

class StaysOnAgp9AndR8(unittest.TestCase):
 """LUC (2026-12-19): every change must follow R8 and AGP 9.0."""
 def test_build_is_agp_9_with_r8_release(self):
  root=SRC.parents[6]
  b=(root/'build.gradle.kts').read_text()
  self.assertIn('id("com.android.application") version "9.',b)
  a=(root/'app/build.gradle.kts').read_text()
  self.assertIn('isMinifyEnabled = true',a)
  self.assertIn('proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")',a)
 def test_new_classes_survive_r8(self):
  r=(SRC.parents[6]/'app/proguard-rules.pro').read_text()
  # BuddyPetRedrawWorker (r126) is created by WorkManager from its saved class name.
  self.assertIn('-keep class * extends androidx.work.ListenableWorker {\n    public <init>(android.content.Context, androidx.work.WorkerParameters);',r)
  # r129: the app is renamed by R8; the worker keeps its name and constructor through the rule above.
  w=(SRC/'widgets/WeatherBuddyWidget.kt').read_text()
  self.assertIn('class BuddyPetRedrawWorker(context:Context,params:androidx.work.WorkerParameters):androidx.work.CoroutineWorker(context,params)',w)
 def test_agp9_defaults_are_not_opted_out(self):
  root=SRC.parents[6]
  g=code((root/'gradle.properties').read_text())
  for p in ['android.builtInKotlin=false','android.newDsl=false']:
   self.assertNotIn(p,g)
  b=code((root/'build.gradle.kts').read_text())
  self.assertNotIn('org.jetbrains.kotlin.android',b)
  self.assertIn('id("com.android.kotlin.multiplatform.library") version "9.0.1" apply false',b)
  a=code((root/'app/build.gradle.kts').read_text())
  self.assertNotIn('org.jetbrains.kotlin.android',a)
  self.assertNotIn('kotlinOptions',a)
  self.assertIn('compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }',a)
 def test_core_uses_the_android_kmp_library_plugin(self):
  root=SRC.parents[6]
  c=code((root/'core/build.gradle.kts').read_text())
  self.assertIn('id("com.android.kotlin.multiplatform.library")',c)
  self.assertNotIn('id("com.android.library")',c)
  self.assertNotIn('androidTarget',c)
  self.assertNotIn('\nandroid {',c)
  self.assertIn('withHostTest {}',c)
  self.assertTrue((root/'core/src/androidHostTest/kotlin/io/atmos/weather/core/CrcJvmTest.kt').is_file())
  self.assertFalse((root/'core/src/androidUnitTest').exists())
  w=(root.parent/'.github/workflows/build-apk.yml').read_text()
  self.assertIn(':core:testAndroidHostTest',w)
  self.assertNotIn(':core:testDebugUnitTest',w)

class ReleaseNotesLayout(unittest.TestCase):
 """LUC (2026-12-19): in the update notes a line breaks after "，" and an empty line follows "。"."""
 def setUp(self):
  root=SRC.parents[6]
  self.notes=(root/'app/src/main/assets/current_release_notes.md').read_text()
  self.body=self.notes.split('<!-- THINN_INCREMENTAL_CHANGES -->',1)[1].split('<!-- END_THINN_INCREMENTAL_CHANGES -->',1)[0]
 def test_owner_text_is_kept_with_its_breaks(self):
  # r130 (LUC, 2026-12-19): the note goes last, and "。" is followed by an empty line there too.
  self.assertTrue(self.body.lstrip('\n').startswith('我們重新打造了底層架構，\n提升整體效能與回應速度，\n讓日常操作更加流暢、可靠。\n\n### '))
  self.assertTrue(self.body.rstrip('\n').endswith('註：\n首次啟動時，\n系統會在背景為全新架構進行最佳化，\n過程約需 30 分鐘。\n\n期間操作回應可能略有起伏，\n完成後，\n一切將回歸最流暢的表現。'))
 def test_every_full_stop_is_followed_by_an_empty_line(self):
  lines=self.body.strip('\n').splitlines()
  for i,line in enumerate(lines[:-1]):
   if line.rstrip().endswith('。'): self.assertEqual('',lines[i+1].strip(),line)
 def test_every_comma_ends_its_line(self):
  for line in self.body.splitlines():
   self.assertNotIn('，',line.rstrip()[:-1],line)
 def test_app_shows_empty_lines_and_bullet_lines(self):
  p=(SRC/'update/AppUpdatePage.kt').read_text()
  self.assertIn('enum class Kind { LEAD, SECTION, BULLET, GAP }',p)
  self.assertIn('out[out.lastIndex] = Kind.BULLET to out.last().second + "\\n" + line',p)
  u=(SRC/'update/UpdateCenterPage.kt').read_text()
  self.assertIn('InstalledReleaseNotes.Kind.GAP -> Spacer(Modifier.height(5.dp))',u)
  # r135: a paragraph's lines are one text (same line height as bullets); one GAP per empty line.
  self.assertIn('out.lastOrNull()?.first == Kind.LEAD -> out[out.lastIndex] = Kind.LEAD to out.last().second + "\\n" + line',p)
  self.assertIn('out.last().first != Kind.GAP) out += Kind.GAP to ""',p)
  self.assertIn('verticalArrangement = Arrangement.spacedBy(8.dp)',u)
  # r136: the opening paragraph has its own heading and icon.
  self.assertIn('header(Icons.Rounded.NewReleases, IOSColors.blue, "本次重點", true)',u)
  import zlib
  k='%08x'%zlib.crc32('本次重點'.encode())
  for lang in ('en','ja','ko','de','fr','es','pt','id','ms','th','vi'):
   self.assertIn('\n'+k+'\t',(SRC.parents[3]/'assets/i18n'/(lang+'.tsv')).read_text(),lang)
 def test_release_checks_accept_the_layout(self):
  import sys
  sys.path.insert(0,str(SRC.parents[6]/'tools'))
  import create_ota_manifest as m
  m.validate_concise_notes(self.notes)
  with self.assertRaises(ValueError):
   m.validate_concise_notes(self.notes.replace('\n讓日常操作更加流暢、可靠。\n','\n工程細節\n',1))
  w=(SRC.parents[6].parent/'.github/workflows/build-apk.yml').read_text()
  self.assertIn("elif raw[:1].isspace() and out and out[-1].startswith(('• ','  ')): out.append('  '+line)",w)

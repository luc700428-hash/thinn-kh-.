"""r101: the ambience is synthesised from scratch (tools/synth_ambience.c); measured comfort targets and loop
continuity, not a listening certification."""
import array,hashlib,json,math,unittest,wave
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2];ASSETS=ROOT/'app/src/main/assets'

class NaturalAmbience(unittest.TestCase):
 def test_every_scene_has_a_complete_distinct_natural_recording_mix(self):
  m=json.loads((ASSETS/'next_weather/nature_ambience_manifest.json').read_text())
  self.assertFalse(m['human_listening_or_wake_efficacy_verified']);self.assertEqual(17,len(m['assets']))
  self.assertEqual(17,len({a['sha256'] for a in m['assets']}))
  for a in m['assets']:
   p=ASSETS/a['path'];self.assertEqual(a['sha256'],hashlib.sha256(p.read_bytes()).hexdigest())
   # Made here, not recorded: no third-party audio at all.
   self.assertEqual([f"synth:{a['scene']}"],a['sources']);self.assertIn('procedural synthesis',a['authorship'])
   with wave.open(str(p)) as w:
    self.assertEqual((1,2,44100,24*44100),(w.getnchannels(),w.getsampwidth(),w.getframerate(),w.getnframes()))
    data=array.array('h',w.readframes(w.getnframes()))
   rms=math.sqrt(sum(x*x for x in data)/len(data))/32768
   self.assertAlmostEqual(a['rms_dbfs'],20*math.log10(rms),delta=.02)
   # r97: softened after people found it too loud; a quiet background, not a soundtrack.
   self.assertTrue(-40.5<20*math.log10(rms)<-32.9)
   self.assertLess(max(abs(x) for x in data)/32768,.30)
   self.assertLess(abs(sum(data)/len(data)/32768),.0002)
   self.assertEqual(data[0],data[-1]);self.assertEqual(data[1]-data[0],data[-1]-data[-2])
 def test_reproduction_is_local_and_deterministic(self):
  script=(ROOT/'tools/make_weather_ambience.py').read_text();synth=(ROOT/'tools/synth_ambience.c').read_text()
  self.assertNotIn('urlopen(',script);self.assertNotIn('http',synth)
  for scene in json.loads((ASSETS/'next_weather/nature_ambience_manifest.json').read_text())['assets']:
   self.assertIn(f"'{scene['scene']}'",script)
 def test_holiday_music_is_public_domain_or_ours(self):
  m=json.loads((ASSETS/'next_weather/festival/festival_music_manifest.json').read_text())
  self.assertEqual({'christmas','new_year','lunar_new_year','mid_autumn','halloween'},{a['song'] for a in m['assets']})
  for a in m['assets']:
   self.assertIn(a['rights'],('public domain','original'))
   p=ASSETS/a['path'];self.assertEqual(a['sha256'],hashlib.sha256(p.read_bytes()).hexdigest())
   with wave.open(str(p)) as w:self.assertEqual((1,2,22050),(w.getnchannels(),w.getsampwidth(),w.getframerate()))
  synth=(ROOT/'tools/synth_festival_music.c').read_text();self.assertNotIn('http',synth)
  kt=(ROOT/'app/src/main/java/io/atmos/weather/festival/FestivalMusic.kt').read_text()
  for a in m['assets']:self.assertIn('"'+a['song']+'"',kt)
 def test_wake_manifest_tracks_the_remastered_ambience_without_changing_alarm_arrangements(self):
  new=json.loads((ASSETS/'next_weather/nature_ambience_manifest.json').read_text())
  by_path={a['path']:a for a in new['assets']}
  old=json.loads((ASSETS/'next_weather/wake_suite_manifest.json').read_text())
  # r22: alarm music moved to the soft Ogg loops; the suite manifest keeps only ambience.
  self.assertEqual(0,len([a for a in old['assets'] if a['category']=='alarm']))
  for entry in old['assets']:
   if entry['category']=='ambience':self.assertEqual(by_path[entry['path']],entry)

if __name__=='__main__':unittest.main()

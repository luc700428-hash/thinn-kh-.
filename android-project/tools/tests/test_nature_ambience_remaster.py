"""r109: the ambience is made again from credited CC0 field recordings (tools/make_recorded_ambience.py),
gently filtered for phone speakers; measured comfort targets and loop continuity, not a listening
certification. r101/r102's procedural synthesis sounded harsh and fake on phones."""
import array,hashlib,json,math,unittest,wave
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2];ASSETS=ROOT/'app/src/main/assets'

class NaturalAmbience(unittest.TestCase):
 def test_every_scene_has_a_complete_distinct_natural_recording_mix(self):
  m=json.loads((ASSETS/'next_weather/nature_ambience_manifest.json').read_text())
  self.assertFalse(m['human_listening_or_wake_efficacy_verified']);self.assertEqual(17,len(m['assets']))
  self.assertEqual(17,len({a['sha256'] for a in m['assets']}))
  credited={s['id']:s for s in json.loads((ROOT/'tools/audio_sources/SOURCES.json').read_text())}
  for a in m['assets']:
   p=ASSETS/a['path'];self.assertEqual(a['sha256'],hashlib.sha256(p.read_bytes()).hexdigest())
   # Real recordings only, each one credited and CC0, and the committed excerpt is the credited one.
   self.assertTrue(a['sources']);self.assertEqual('CC0-1.0',a['license']);self.assertIn('field recordings',a['authorship'])
   for s in a['sources']:
    self.assertEqual('CC0-1.0',credited[s]['license'],s)
    self.assertEqual(credited[s]['sha256'],hashlib.sha256((ROOT/f'tools/audio_sources/{s}.mp3').read_bytes()).hexdigest(),s)
   self.assertNotIn('synth:',' '.join(a['sources']))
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
 def test_ambience_is_gentle_on_a_phone_speaker(self):
  # What made r101/r102 harsh, measured on whole-loop energy: synthetic rain put ~40% of its energy
  # into a steady 2-6 kHz hiss. Recordings with a soft high shelf stay well below that.
  m=json.loads((ASSETS/'next_weather/nature_ambience_manifest.json').read_text())
  for a in m['assets']:
   with wave.open(str(ASSETS/a['path'])) as w:data=array.array('h',w.readframes(w.getnframes()))
   d=[b-c for b,c in zip(data[1:],data)];dd=[b-c for b,c in zip(d[1:],d)]
   # Ratio of second-difference to signal energy grows with treble: r102's rain was 0.44-0.45.
   ratio=math.sqrt(sum(x*x for x in dd)/len(dd))/math.sqrt(sum(x*x for x in data)/len(data))
   # Bird song (sunny) and insects (clear_night) are high-pitched by nature and play without a bed.
   limit=.30 if 'rain' in a['scene'] or a['scene']=='drizzle' else 1.0 if a['scene'] in ('sunny','clear_night') else .45
   self.assertLess(ratio,limit,a['scene'])
 def test_sunny_birdsong_has_no_background_noise(self):
  # Asked for on 2026-12-18: no hiss or rumble under the birds. Between calls the quietest tenth of
  # the loop sits far below its loud tenth; with r111's unfiltered forest bed the gap was only 6 dB.
  with wave.open(str(ASSETS/'next_weather/ambience/sunny.wav')) as w:data=array.array('h',w.readframes(w.getnframes()))
  frames=[math.sqrt(sum(x*x for x in data[i:i+2048])/2048)+1e-9 for i in range(0,len(data)-2048,2048)]
  frames.sort();low=frames[len(frames)//10];high=frames[len(frames)*9//10]
  self.assertLess(20*math.log10(low/high),-20)
  script=(ROOT/'tools/make_recorded_ambience.py').read_text()
  self.assertIn("'sunny': (-39.5, [('birds_forest', BIRDS, 0)]",script)
  # The song was too sharp at its natural ~7 kHz: it is pitched down and rounded off.
  self.assertIn('rubberband=pitch=0.65',script)
  self.assertIn("'clear_night': (-39.0, [('crickets', INSECTS, 0)]",script)
 def test_reproduction_is_local_and_deterministic(self):
  script=(ROOT/'tools/make_recorded_ambience.py').read_text()
  self.assertNotIn('urlopen(',script);self.assertNotIn('requests',script)
  self.assertIn("'ffmpeg'",script);self.assertNotIn('synth_ambience',script.split('"""')[2])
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

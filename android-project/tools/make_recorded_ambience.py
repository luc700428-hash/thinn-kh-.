#!/usr/bin/env python3
"""r109: the 17 weather ambience loops, made again from real CC0 field recordings.

r101/r102 replaced the recordings with procedural synthesis (tools/synth_ambience.c). On a phone
that sounded harsh and fake: the synthetic rain put almost half its energy into a steady 2-6 kHz
hiss, and the snow and fog scenes were a low rumble that phone speakers barely play. This script
goes back to the credited recordings committed in tools/audio_sources (all CC0-1.0, see
SOURCES.json) and treats them gently:

  * a high-pass at 150 Hz takes out microphone wind rumble that a phone speaker turns into buzz;
  * a soft high-shelf cut tames the hiss of rain and the MP3 previews' top end;
  * each source uses its steadiest stretch (no sudden car, voice or gust), folded into a
    seamless 24 s loop with a 3 s equal-power crossfade, the same length and format as before
    (44.1 kHz, 16-bit mono WAV) so the player and its tests are unchanged;
  * loudness stays in the quiet band chosen in r97 (about -34 to -40 dBFS), peaks below 0.30.

Nothing is downloaded and nothing is synthesised. Requires numpy and ffmpeg only when the assets
are deliberately regenerated:  python3 tools/make_recorded_ambience.py
"""
from pathlib import Path
import hashlib, json, subprocess, wave
import numpy as np

PROJECT = Path(__file__).resolve().parents[1]
DEST = PROJECT / 'app/src/main/assets/next_weather'
SOURCES = Path(__file__).parent / 'audio_sources'
SR = 44100; SECONDS = 24; N = SR * SECONDS; FOLD = 3 * SR

# Gentle, phone-speaker friendly filtering. 'dark' scenes (fog, haze, cloudy) are rounded off more.
BRIGHT = 'highpass=f=150:poles=2,treble=g=-3:f=6000:t=s:w=0.7,lowpass=f=12000'
SOFT = 'highpass=f=150:poles=2,treble=g=-6:f=4500:t=s:w=0.7,lowpass=f=9000'
DARK = 'highpass=f=150:poles=2,treble=g=-9:f=3500:t=s:w=0.7,lowpass=f=6500'
# The breeze-in-leaves recording carries a lot of microphone wind rumble below 250 Hz: cut it
# harder, or a phone speaker plays only the rumble's buzz and the gusts come and go.
LEAVES = 'highpass=f=280:poles=2,highpass=f=280:poles=2,treble=g=-4:f=5500:t=s:w=0.7,lowpass=f=11000'
# Sunny days and clear nights carry no background noise (asked for on 2026-12-18): the bird
# recording's steady forest/mic bed sits below 6 kHz while the song is above it, so a steep
# high-pass at 2.5 kHz plus spectral noise reduction leaves the birds over silence. The song was
# then found too sharp (around 7 kHz), so it is lowered by about seven semitones with its timing
# kept (ffmpeg's rubberband filter; needs an ffmpeg built with librubberband), rounded off above
# 6 kHz and its loudest chirps evened out. The crickets' chorus is steady by nature; only the beach
# surf and wind under it (below 2.5 kHz) are removed.
BIRDS = 'highpass=f=2500:poles=2,highpass=f=2500:poles=2,afftdn=nr=40:nf=-55:tn=1,rubberband=pitch=0.65:transients=smooth,lowpass=f=6200,acompressor=threshold=-42dB:ratio=6:attack=3:release=150:knee=6'
INSECTS = 'highpass=f=2500:poles=2,highpass=f=2500:poles=2,treble=g=-6:f=5500:t=s:w=0.7,lowpass=f=8000'
# Rain hiss sits where the ear is most sensitive (2-6 kHz): a wider, deeper shelf for the city drizzle.
HUSH = 'highpass=f=150:poles=2,treble=g=-9:f=3000:t=s:w=0.7,lowpass=f=8000'

# scene: (target RMS dBFS, [(source, filter, dB relative to the first layer)], description)
SCENES = {
    'drizzle': (-37.5, [('rain_light', HUSH, 0), ('rain_city', HUSH, -9)], 'soft drizzle'),
    'light_rain': (-36.0, [('rain_light', SOFT, 0)], 'light rain on a rural roof and leaves'),
    'moderate_rain': (-35.0, [('rain_light', SOFT, 0), ('rain_heavy', SOFT, -3)], 'steady rain, light and heavy rain blended'),
    'heavy_rain': (-34.0, [('rain_heavy', SOFT, 0)], 'heavy rain on a rural roof'),
    'thunderstorm': (-34.5, [('storm', SOFT, 0)], 'rain with distant thunder'),
    'severe_thunderstorm': (-33.5, [('storm', SOFT, 0), ('rain_heavy', SOFT, -4)], 'storm with heavy rain'),
    # Asked for on 2026-12-18: sunny days are bird song only and clear nights are insects, both with
    # no background noise. AmbientSoundPolicy plays clear_night after dark.
    'sunny': (-39.5, [('birds_forest', BIRDS, 0)], 'soft, lowered birdsong only, no background noise'),
    'cloudy_day': (-38.5, [('gust', SOFT, 0), ('wind_leaves', LEAVES, -6)], 'gentle wind in trees'),
    'clear_night': (-39.0, [('crickets', INSECTS, 0)], 'insects at night only, no wind or surf under them'),
    'cloudy_night': (-39.5, [('snow_wind', DARK, 0), ('crickets', DARK, -12)], 'soft night wind, faint crickets'),
    'fog': (-40.0, [('snow_wind', DARK, 0)], 'still air, faint wind'),
    'dense_fog': (-40.3, [('gust', DARK, 0)], 'very still air, distant wind'),
    'haze': (-40.0, [('snow_wind', DARK, 0), ('wind_leaves', LEAVES, -8)], 'quiet, muffled breeze'),
    'light_snow': (-39.5, [('snow_wind', SOFT, 0)], 'light wind through bare winter trees'),
    'moderate_snow': (-38.5, [('snow_wind', SOFT, 0), ('gust', SOFT, -6)], 'winter wind in trees'),
    'heavy_snow': (-37.0, [('gust', SOFT, 0), ('snow_wind', SOFT, -4)], 'windy winter day'),
    'dust_storm': (-35.5, [('gust', BRIGHT, 0), ('wind_leaves', LEAVES, -6)], 'strong dry wind'),
}
NON_RAIN = ('sunny', 'cloudy_day', 'clear_night', 'cloudy_night')


def decode(name, chain):
    data = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', str(SOURCES / (name + '.mp3')), '-af', chain,
                                    '-ar', str(SR), '-ac', '1', '-f', 'f64le', 'pipe:1'])
    return np.frombuffer(data, dtype='<f8').copy()


def rms(x):
    return float(np.sqrt(np.mean(x ** 2)) + 1e-12)


def steadiest(x, length):
    """The stretch whose loudness (per 0.25 s) changes least and has no sudden peak."""
    hop = SR // 4; best = None
    for a in range(0, len(x) - length + 1, hop):
        seg = x[a:a + length]
        r = np.sqrt((seg[:len(seg) // hop * hop].reshape(-1, hop) ** 2).mean(1)) + 1e-9
        crest = np.max(np.abs(seg)) / rms(seg)
        score = np.std(20 * np.log10(r)) + 0.15 * max(0.0, crest - 6)
        if best is None or score < best[0]:
            best = (score, a)
    return x[best[1]:best[1] + length]


def loop(x, period):
    """Seamless loop of `period` samples: the stretch after the end is folded into the start."""
    seg = steadiest(x, period + FOLD)
    out = seg[:period].copy(); t = np.linspace(0, 1, FOLD, endpoint=False)
    out[:FOLD] = seg[:FOLD] * np.sqrt(t) + seg[period:period + FOLD] * np.sqrt(1 - t)
    return out


def scene(target_db, layers):
    # Period N-1 plus the first sample again: the last sample equals the first, as the player's
    # loop points (and the PCM tests) expect, and the seam is continuous.
    mix = np.zeros(N - 1)
    for i, (name, chain, rel_db) in enumerate(layers):
        part = loop(decode(name, chain), N - 1)
        mix += part / rms(part) * 10 ** (rel_db / 20)
    mix -= mix.mean()
    mix *= 10 ** (target_db / 20) / rms(mix)
    peak = np.max(np.abs(mix))
    if peak > .28:  # soft-limit the rare loud drop instead of turning the whole scene down
        over = np.abs(mix) > .2
        mix[over] = np.sign(mix[over]) * (.2 + .08 * np.tanh((np.abs(mix[over]) - .2) / .08))
    pcm = np.clip(np.round(mix * 32767), -32767, 32767).astype('<i2')
    pcm = np.concatenate([pcm, pcm[:1]])
    # The slope across the seam matches too: one sample nudged by the local curvature.
    pcm[-2] = np.clip(2 * int(pcm[-1]) - int(pcm[1]), -32767, 32767)
    return pcm


def write(path, pcm):
    with wave.open(str(path), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())


def main():
    sources = {s['id']: s for s in json.loads((SOURCES / 'SOURCES.json').read_text())}
    records = []
    for name, (target, layers, about) in SCENES.items():
        pcm = scene(target, layers)
        path = DEST / 'ambience' / f'{name}.wav'; write(path, pcm)
        x = pcm.astype(np.float64) / 32768
        ids = [l[0] for l in layers]
        assert all(sources[i]['license'] == 'CC0-1.0' for i in ids), name
        records.append(dict(
            path=f'next_weather/ambience/{name}.wav', scene=name, category='ambience',
            authorship='CC0 field recordings (tools/audio_sources/SOURCES.json); trimmed, gently filtered and looped '
                       f'by tools/make_recorded_ambience.py; {about}',
            sources=ids, license='CC0-1.0',
            credits=[f"{sources[i]['title']} by {sources[i]['author']} ({sources[i]['source_page']})" for i in ids],
            sha256=hashlib.sha256(path.read_bytes()).hexdigest(), sample_rate=SR, channels=1, frames=len(pcm),
            seconds=SECONDS, rms_dbfs=round(20 * np.log10(rms(x)), 3), peak_dbfs=round(20 * np.log10(np.max(np.abs(x))), 3),
            loop_jump_pcm=int(abs(int(pcm[0]) - int(pcm[-1])))))
    head = dict(schema=4, human_listening_or_wake_efficacy_verified=False)
    (DEST / 'nature_ambience_manifest.json').write_text(json.dumps(dict(
        head, description='r109: real CC0 field recordings again (rain, storm, wind, crickets), gently filtered, 24 s seamless loops; quiet background.',
        assets=records), ensure_ascii=False, indent=2) + '\n')
    (DEST / 'non_rain_ambience_manifest.json').write_text(json.dumps(dict(
        head, description='r109: real CC0 breeze, wind and crickets.',
        assets=[r for r in records if r['scene'] in NON_RAIN]), ensure_ascii=False, indent=2) + '\n')
    suite = DEST / 'wake_suite_manifest.json'; old = json.loads(suite.read_text()); by_path = {r['path']: r for r in records}
    old['assets'] = [by_path.get(a['path'], a) for a in old['assets']]
    suite.write_text(json.dumps(old, ensure_ascii=False, indent=2) + '\n')
    for r in records:
        print(f"{r['scene']:20s} rms {r['rms_dbfs']:7.2f}  peak {r['peak_dbfs']:7.2f}  {'+'.join(r['sources'])}")


if __name__ == '__main__':
    main()

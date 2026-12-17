#!/usr/bin/env python3
"""r101: the 17 weather ambiences, made from scratch by tools/synth_ambience.c (no recordings).

Each scene is synthesised 3 s longer than the loop, the extra folded back over the start as an
equal-power crossfade (a seamless 24 s loop), DC removed, set to a quiet level and written as
16-bit mono 44.1 kHz WAV. The manifests (nature, non-rain and the wake suite's ambience entries)
are rewritten to match. Deterministic: the same seeds give the same files. Nothing is downloaded.
"""
from pathlib import Path
import hashlib, json, subprocess, tempfile, wave
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / 'app/src/main/assets/next_weather'
SR, SECONDS, FADE = 44100, 24, 3
N = SR * SECONDS

# scene: (target RMS dBFS, what it is)
SCENES = {
    'drizzle': (-37.0, 'drizzle on leaves, eaves dripping into a puddle'),
    'light_rain': (-36.0, 'light rain on leaves and ground, a few ringing drops'),
    'moderate_rain': (-35.0, 'steady rain, near drops over a soft wash'),
    'heavy_rain': (-34.0, 'heavy rain, dense drops and a full wash'),
    'thunderstorm': (-34.0, 'heavy rain with two distant thunder rolls'),
    'severe_thunderstorm': (-33.5, 'downpour, gusts and three thunder rolls, one nearer'),
    'sunny': (-38.0, 'soft breeze in leaves, a few distant birds'),
    'cloudy_day': (-38.5, 'gentle wind in leaves, an occasional bird'),
    'clear_night': (-39.0, 'field crickets near and far, a faint breeze'),
    'cloudy_night': (-39.5, 'soft night wind, a few distant crickets'),
    'fog': (-40.0, 'still, damp air; drips from trees'),
    'dense_fog': (-40.0, 'very still air, a rare drip'),
    'haze': (-40.0, 'warm muffled breeze'),
    'light_snow': (-40.0, 'hushed, muffled wind'),
    'moderate_snow': (-39.5, 'cold wind, a faint whistle'),
    'heavy_snow': (-38.5, 'blizzard gusts with whistling'),
    'dust_storm': (-37.0, 'gusting wind carrying hissing sand'),
}
NON_RAIN = ['sunny', 'cloudy_day', 'clear_night', 'cloudy_night']
AUTHOR = 'Original procedural synthesis (tools/synth_ambience.c); no recordings or samples'


def build_synth(tmp):
    exe = Path(tmp) / 'synth_ambience'
    subprocess.run(['gcc', '-O3', '-ffast-math', '-o', str(exe), str(ROOT / 'tools/synth_ambience.c'), '-lm'], check=True)
    return exe


def loop(raw):
    head, tail = raw[:FADE * SR], raw[N:N + FADE * SR]
    u = np.linspace(0, 1, FADE * SR, endpoint=False)
    out = raw[:N].copy()
    out[:FADE * SR] = head * np.sin(u * np.pi / 2) + tail * np.cos(u * np.pi / 2)
    return out


def finish(x, target_db):
    x = x - x.mean()
    x *= 10 ** (target_db / 20) / np.sqrt(np.mean(x ** 2))
    # Soft ceiling well under full scale, then the level again.
    for _ in range(3):
        x = .27 * np.tanh(x / .27)
        x = x - x.mean()
        x *= 10 ** (target_db / 20) / np.sqrt(np.mean(x ** 2))
    pcm = np.round(x * 32767).astype(np.int64)
    pcm -= int(round(pcm.mean()))
    # Exact loop seam for the contract: last sample equals the first, same slope across the join.
    pcm[-1] = pcm[0]; pcm[-2] = pcm[-1] - (pcm[1] - pcm[0])
    return np.clip(pcm, -32768, 32767).astype('<i2')


def main():
    records = []
    with tempfile.TemporaryDirectory() as tmp:
        exe = build_synth(tmp)
        for i, (scene, (db, what)) in enumerate(SCENES.items()):
            raw = subprocess.run([str(exe), scene, str(SECONDS + FADE), str(20261217 + i)], check=True, capture_output=True).stdout
            pcm = finish(loop(np.frombuffer(raw, '<f4').astype(np.float64)), db)
            path = DEST / 'ambience' / f'{scene}.wav'
            with wave.open(str(path), 'wb') as w:
                w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
            f = pcm.astype(np.float64) / 32768
            records.append(dict(path=f'next_weather/ambience/{scene}.wav', scene=scene, category='ambience',
                                authorship=f'{AUTHOR}; {what}', sources=[f'synth:{scene}'],
                                sha256=hashlib.sha256(path.read_bytes()).hexdigest(), sample_rate=SR, channels=1, frames=N,
                                seconds=SECONDS, rms_dbfs=round(float(20 * np.log10(np.sqrt(np.mean(f ** 2)))), 3),
                                peak_dbfs=round(float(20 * np.log10(np.max(np.abs(f)))), 3), loop_jump_pcm=int(pcm[0] - pcm[-1])))
            print(scene, records[-1]['rms_dbfs'], records[-1]['peak_dbfs'])
        # The thunder cue (res/raw/thunder_strike*.ogg): five strikes, nearer and farther.
        for k, (name, near) in enumerate([('thunder_strike', 4), ('thunder_strike_2', 3), ('thunder_strike_3', 2), ('thunder_strike_4', 5), ('thunder_strike_5', 1)]):
            raw = subprocess.run([str(exe), f'strike{near}', '7', str(20261290 + k)], check=True, capture_output=True).stdout
            x = np.frombuffer(raw, '<f4').astype(np.float64); x -= x.mean()
            x = .6 * np.tanh(x / max(1e-9, np.max(np.abs(x))) * 1.2)
            fade = np.ones_like(x); fade[-SR // 2:] = np.linspace(1, 0, SR // 2); x *= fade
            wav = Path(tmp) / f'{name}.wav'
            with wave.open(str(wav), 'wb') as w:
                w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(np.round(x * 32767).astype('<i2').tobytes())
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', str(wav), '-c:a', 'libvorbis', '-q:a', '3', '-ar', '44100',
                            '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact',
                            str(ROOT / 'app/src/main/res/raw' / f'{name}.ogg')], check=True)
    manifest = dict(schema=3, description='r101: original procedural synthesis (rain drops and bubbles, wind, thunder, birds, '
                    'crickets), 24 s seamless loops; quiet background, no recordings.', human_listening_or_wake_efficacy_verified=False,
                    assets=records)
    (DEST / 'nature_ambience_manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n')
    nonrain = dict(manifest, description='r101: synthesised breeze, distant birds and crickets.',
                   assets=[r for r in records if r['scene'] in NON_RAIN])
    (DEST / 'non_rain_ambience_manifest.json').write_text(json.dumps(nonrain, ensure_ascii=False, indent=2) + '\n')
    suite = DEST / 'wake_suite_manifest.json'; old = json.loads(suite.read_text()); by_path = {r['path']: r for r in records}
    old['assets'] = [by_path.get(a['path'], a) if a['category'] == 'ambience' else a for a in old['assets']]
    suite.write_text(json.dumps(old, ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    main()

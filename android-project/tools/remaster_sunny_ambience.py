#!/usr/bin/env python3
"""r71: a quieter sunny day. The forest chorus was too busy for a sunny backdrop; now it is a soft
breeze (wind in leaves, low-passed so the leaf crackle is gone) with only an occasional, distant bird.

Same CC0 field recordings as remaster_nature_ambience.py (tools/audio_sources); only sunny.wav and its
manifest records change. Requires numpy, scipy and ffmpeg.
"""
from pathlib import Path
import hashlib, json, wave
import numpy as np
import remaster_nature_ambience as base

SR, N = base.SR, base.N


def sparse_birds(birds):
    """Birds heard only now and then: short, soft openings (about one call every 7-9 s)."""
    rng = np.random.default_rng(71)
    env = np.zeros(N)
    t = 1.5
    while t < base.SECONDS - 1.0:
        length = rng.uniform(1.2, 2.4)
        a, b = int(t * SR), int(min(base.SECONDS, t + length) * SR)
        ramp = min(int(.45 * SR), (b - a) // 2)
        w = np.ones(b - a); w[:ramp] = np.sin(np.linspace(0, np.pi / 2, ramp)) ** 2; w[-ramp:] = w[:ramp][::-1]
        env[a:b] = np.maximum(env[a:b], w * rng.uniform(.55, 1.0))
        t += length + rng.uniform(5.0, 7.5)
    return birds * env


def main():
    s = {k: base.decode(k) for k in ['birds_forest', 'wind_leaves']}
    birds = base.loop(base.steady(base.filt(base.filt(s['birds_forest'], 'highpass', 900), 'lowpass', 5200)))
    wind = base.loop(base.steady(base.filt(base.filt(s['wind_leaves'], 'highpass', 50), 'lowpass', 1400)))
    # Breeze in front, birds far behind (about 14 dB under it).
    mix = base.at(wind, -20) + base.at(sparse_birds(birds), -34)
    pcm = base.finish(base.filt(mix, 'lowpass', 6000), -31.5)
    dest = base.DEST / 'ambience' / 'sunny.wav'
    with wave.open(str(dest), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
    rms = float(np.sqrt(np.mean((pcm / 32768.0) ** 2)))
    record = dict(path='next_weather/ambience/sunny.wav', scene='sunny', category='ambience',
                  authorship='CC0 field recordings (see tools/audio_sources/SOURCES.json); soft breeze with occasional distant birds',
                  sources=['birds_forest', 'wind_leaves'], sha256=hashlib.sha256(dest.read_bytes()).hexdigest(),
                  sample_rate=SR, channels=1, frames=N, seconds=base.SECONDS, rms_dbfs=round(20 * np.log10(rms), 3),
                  peak_dbfs=round(20 * np.log10(np.max(np.abs(pcm)) / 32768.0), 3), loop_jump_pcm=int(pcm[0] - pcm[-1]))
    for name in ('nature_ambience_manifest.json', 'non_rain_ambience_manifest.json', 'wake_suite_manifest.json'):
        path = base.DEST / name
        if not path.exists():
            continue
        m = json.loads(path.read_text())
        m['assets'] = [record if a.get('path') == record['path'] else a for a in m['assets']]
        path.write_text(json.dumps(m, ensure_ascii=False, indent=2) + '\n')
    print(record['rms_dbfs'], record['peak_dbfs'])


if __name__ == '__main__':
    main()

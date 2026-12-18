#!/usr/bin/env python3
"""r101: holiday music for the weather-ambience player (assets/next_weather/festival/*.wav).

Synthesised by tools/synth_festival_music.c: only public-domain tunes (Jingle Bells, Deck the Halls,
Auld Lang Syne) and melodies written for this app. 16-bit mono 22.05 kHz WAV, quiet like the
ambience. Deterministic; nothing is downloaded.
"""
from pathlib import Path
import hashlib, json, subprocess, tempfile, wave
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / 'app/src/main/assets/next_weather/festival'
SR = 22050
SONGS = {
    'christmas': ('Jingle Bells (J. L. Pierpont, 1857) and Deck the Halls (traditional Welsh)', 'public domain'),
    'new_year': ('Auld Lang Syne (traditional Scottish melody)', 'public domain'),
    'lunar_new_year': ('Original melody written for thinn-khi', 'original'),
    'mid_autumn': ('Original melody written for thinn-khi', 'original'),
    'halloween': ('Original melody written for thinn-khi', 'original'),
}


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    rows = []
    with tempfile.TemporaryDirectory() as tmp:
        exe = Path(tmp) / 'synth_festival_music'
        subprocess.run(['gcc', '-O3', '-ffast-math', '-o', str(exe), str(ROOT / 'tools/synth_festival_music.c'), '-lm'], check=True)
        for song, (tune, rights) in SONGS.items():
            x = np.frombuffer(subprocess.run([str(exe), song], check=True, capture_output=True).stdout, '<f4').astype(np.float64)
            x -= x.mean()
            x *= 10 ** (-33 / 20) / np.sqrt(np.mean(x ** 2))  # as quiet as the weather ambience
            x = .5 * np.tanh(x / .5)
            fade = np.ones_like(x); k = int(.02 * SR); fade[:k] = np.linspace(0, 1, k); fade[-k:] = np.linspace(1, 0, k)
            pcm = np.round(x * fade * 32767).astype('<i2')
            path = DEST / f'{song}.wav'
            with wave.open(str(path), 'wb') as w:
                w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
            rows.append(dict(path=f'next_weather/festival/{song}.wav', song=song, tune=tune, rights=rights,
                             authorship='Synthesised and arranged for thinn-khi (tools/synth_festival_music.c); no recordings',
                             sha256=hashlib.sha256(path.read_bytes()).hexdigest(), sample_rate=SR, seconds=round(len(pcm) / SR, 2)))
            print(song, rows[-1]['seconds'])
    (DEST / 'festival_music_manifest.json').write_text(json.dumps(dict(schema=1, assets=rows), ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    main()

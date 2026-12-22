#!/usr/bin/env python3
"""26.1: the beats of every alarm tune, so the alarm vibrates with its drums and phrases.

Decodes each res/raw/thinn_alarm_* and thinn_ring_* file, finds its onsets (spectral flux, the low
drum and bass band counting double) and how hard each one is, and writes them to
app/src/main/assets/haptics/beats.bin, read by haptics/MusicHaptics.kt:

  'THB1', u16 tunes; per tune: name (u16 length + UTF-8), u32 length ms, u16 beats,
  per beat: u16 ms since the beat before, u8 strength (1-255)            (big-endian)

Run: python3 tools/make_beat_scores.py   (needs ffmpeg, numpy)
"""
import struct
import subprocess
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / 'app/src/main/res/raw'
OUT = ROOT / 'app/src/main/assets/haptics/beats.bin'
RATE, HOP, WIN = 22050, 220, 1024          # one frame every 9.98 ms
MIN_GAP_MS = 95                            # closer beats would melt into a buzz


def onsets(pcm):
    """[(ms, 0..1)] of the clear onsets."""
    n = max(0, (len(pcm) - WIN) // HOP + 1)
    if n < 8:
        return []
    frames = np.lib.stride_tricks.sliding_window_view(pcm, WIN)[::HOP] * np.hanning(WIN).astype(np.float32)
    mag = np.log1p(40 * np.abs(np.fft.rfft(frames, axis=1)))
    rise = np.maximum(0, np.diff(mag, axis=0, prepend=mag[:1]))
    low = int(180 * WIN / RATE)
    flux = 2.0 * rise[:, 1:low].mean(1) + rise[:, low:].mean(1)
    local = np.convolve(flux, np.ones(41) / 41, 'same')
    peak = flux - 1.25 * local
    top = np.percentile(peak[peak > 0], 97) if (peak > 0).any() else 1.0
    picked = []
    for i in np.argsort(-peak):
        if peak[i] < .12 * top:
            break
        if peak[i] < peak[max(0, i - 3):i + 4].max():
            continue
        ms = (i * HOP + WIN / 2) * 1000 / RATE
        if all(abs(ms - q) >= MIN_GAP_MS for q, _ in picked):
            picked.append((ms, float(min(1, max(.12, peak[i] / top)))))
    return sorted(picked)


def main():
    tunes = []
    for f in sorted(p for p in RAW.iterdir() if p.stem.startswith(('thinn_alarm_', 'thinn_ring_'))):
        pcm = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', str(f), '-ac', '1', '-ar', str(RATE), '-f', 'f32le', '-'],
                                           capture_output=True, check=True).stdout, np.float32)
        tunes.append((f.stem, round(len(pcm) * 1000 / RATE), onsets(pcm)))
    b = bytearray(b'THB1') + struct.pack('>H', len(tunes))
    for name, ms, beats in tunes:
        key = name.encode()
        b += struct.pack('>H', len(key)) + key + struct.pack('>IH', ms, len(beats))
        at = 0
        for t, s in beats:
            t = round(t)
            b += struct.pack('>HB', min(65535, t - at), max(1, round(255 * s)))
            at = t
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(b)
    for name, ms, beats in tunes:
        gaps = np.diff([0] + [t for t, _ in beats] + [ms])
        print(f'{name:34s} {ms / 1000:6.1f} s  {len(beats):4d} beats  {60000 * len(beats) / ms:5.0f}/min  longest gap {gaps.max():6.0f} ms')
    print(len(tunes), 'tunes', len(b), 'bytes')


if __name__ == '__main__':
    main()

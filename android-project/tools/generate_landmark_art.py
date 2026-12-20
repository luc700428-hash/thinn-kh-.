#!/usr/bin/env python3
"""Writes the detailed landmark drawings (tools/landmark_art.py) into the app's asset
app/src/main/assets/landmarks/landmarks.bin, which LandmarkDrawings.kt reads."""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import landmark_art as LA  # noqa: E402

OUT = os.path.join(HERE, '..', 'app', 'src', 'main', 'assets', 'landmarks', 'landmarks.bin')


def main():
    data = LA.export_bytes()
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'wb') as f:
        f.write(data)
    print('wrote', os.path.normpath(OUT), len(data), 'bytes,', len(LA.LANDMARKS), 'landmarks')


if __name__ == '__main__':
    main()

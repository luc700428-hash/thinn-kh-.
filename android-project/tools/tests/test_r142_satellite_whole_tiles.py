"""r142: the satellite picture changes its tiles only as a whole, with a fade, and the zoom buttons glide."""
import unittest
from pathlib import Path
V = (Path(__file__).resolve().parents[2] / 'app/src/main/java/io/atmos/weather/satellite/SatelliteViewer.kt').read_text(encoding='utf-8')


class SatelliteWholeTiles(unittest.TestCase):
    def test_tiles_switch_only_when_every_time_has_arrived(self):
        fetch = V.split('suspend fun fetch(time: Instant', 1)[1].split('val allLoaded', 1)[0]
        self.assertIn('if (loaded.get() >= needed) { showTiles(tiles)', fetch)
        self.assertGreater(fetch.rindex('showTiles(tiles)'), fetch.rindex('ticker.cancel(); revision++; progress = 100'))
        self.assertIn('if (shownTiles.isEmpty()) showTiles(tiles)', fetch)

    def test_new_tiles_fade_in_over_the_old_picture(self):
        picture = V.split('fun DrawScope.picture(i: Int)', 1)[1].split('val k = i - frames.size', 1)[0]
        self.assertIn('if (fading) oldTiles else shownTiles', picture)
        self.assertIn('drawSatellite(v, channel, frames, i, shownTiles, emptyList(), f)', picture)
        self.assertNotIn('drawSatellite(v, channel, frames, i, tiles, overview)', V)
        self.assertIn('tileFade.animateTo(1f', V)

    def test_playback_and_motion_use_the_shown_tiles(self):
        self.assertIn('(next < frames.size && !complete(next, shownTiles))', V)
        self.assertIn('listOf<Any>(drawnLon, drawnLat, drawnScale, size, shownTiles)', V)
        self.assertIn('bakeSatellite(v, w, h, channel, frames, a, tilesNow,', V)

    def test_zoom_buttons_glide(self):
        self.assertIn('glide((pxPerKm * 1.5).coerceAtMost(5.0))', V)
        self.assertIn('Math.pow(toScale / fromScale, t.toDouble())', V)
        self.assertIn('zoomJob?.cancel()\n', V.split('detectTransformGestures {', 1)[1][:400])


if __name__ == '__main__':
    unittest.main()

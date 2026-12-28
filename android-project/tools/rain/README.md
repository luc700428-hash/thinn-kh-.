# How the live rain was measured (26.1.006)

`RainNowcast.kt` is `now.c` line by line. These files are what it was tuned and checked with; nothing here runs in the app.

1. `radar.py`, `gauge.py FROM TO`: CWA's public ten-minute radar mosaic (O-A0059-001) and rain gauges (O-A0002-001); about fifteen days back are kept there.
2. `data.py`: 1,300 gauges × every 20 minutes × 8 lead times. A gauge never sees itself.
3. `final.py check`: skill on days left out; `final.py`: the numbers in `RainNets.kt`.
4. `compare.py`: old and new at the same 60 places, 2026-12-13 to 12-23.

| says it rains now | old (26.1.004) | new |
|---|---|---|
| right when it says so | 51 % | 77 % |
| rain it catches | 64 % | 54 % (67 % with 「附近有雨」) |
| said rain, not one drop within 3 h | 2,516 of 62,299 | 713 |

The three rain radars (`FastRadar.kt`, a picture about every two minutes; `rrd.py` reads them, `arrive.py` times them) say
when an echo is overhead. Six hours of 2026-12-23, places without an echo at first:

| said to arrive in | came at all: mosaic → rain radar | of those that came, within 10 min |
|---|---|---|
| 5–15 min | 29 % → 74 % | 90 % |
| 15–30 min | 35 % → 60 % | 83 % |
| 30–45 min | 30 % → 42 % | 73 % |

They do not know better whether an echo wets the ground (`support.py`, not kept: no gain), so the chance stays with the mosaic and the gauges.

Limits, known: only December weather so far, so summer thunderstorms rest on the rule for strong echoes (`storm`), not on
measurements; a gauge needs 0.5 mm to tip, so drizzle counts as dry; when rain will start is right within half an hour in
about 45 % of the cases, therefore the app always gives the chance.

## Two gauges next door (26.1.015)

2026-12-27, 01:47, 三興村 (嘉義縣): it poured, the app wrote 陰. The mosaic showed next to nothing there, the two nearest
gauges (1.5 and 3.5 km) had both tipped once at 01:40, and the chance was 45 %, five short of `SURE`; ten minutes
later both were dry again. (`sanxing-*.gz` among the test resources is that moment.)

Measured on 581 readings of 2026-12-23 to 12-27, 776,985 cases, a gauge never seeing itself:

| says it rains now | right | rain within the hour |
|---|---|---|
| chance ≥ 50 % | 66.6 % | 76.9 % |
| one wet gauge within 3 km | 37 % | |
| added now: chance ≥ 35 %, nearest gauge (≤ 3 km) and another (≤ 5 km) both wet | 54.3 % | 73.8 % |

All together 66.6 % → 66.4 % right and 40.6 % → 41.1 % of the rain caught. So it is a small step: a shower that lasts ten
minutes and shows neither on the radar nor at a gauge still cannot be told of beforehand.

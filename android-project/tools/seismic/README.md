# How the earthquake numbers are made

* `line_up_reports.py` puts the official intensity of every station (reports of the Central Weather Administration, read
  through the public ExpTech report service the app itself uses) beside size, depth and distance. A station that was
  running and is not in a report felt less than grade 1.
* `fit_shaking.py` fits `ShakingModel`: a censored (interval) regression with one term for the ground of every station.
* `county_grades.py`, `try_shaking.py` try it on earthquakes it has not seen (six rounds) and check that it never grows
  weaker with size. `write_model.py` writes the numbers into `ShakingModel.kt`.
* `travel_times.py`, `build_waves.py` make the P and S tables of `TaiwanWaves` from the 1-D model of the Central Weather
  Administration (Chen 1995). `try_waves.py` holds them against S waves picked at stations (ISC Bulletin, isc.ac.uk).

What it can and cannot do is written in `ShakingAndTimingTest`, which runs with every build.

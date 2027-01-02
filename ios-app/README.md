# thinn-khì for iPhone and iPad

The iPhone app is the Android app: `kotlin/port.py` takes the Kotlin sources of `android-project/` as they are and
makes them ready for Apple's compiler, so every change made there arrives here with the next build. Nothing of the
app itself is written twice.

- `kotlin/app/shim` – what Android provides (`android.*`, `androidx.*`, okhttp, …), on Skia, UIKit and Apple's frameworks.
- `kotlin/app/shim/deskgl` – paints the 3D worlds on a desktop, so that they can be looked at without a phone.
- `kotlin/libj` – the parts of `java.*` the app uses, in plain Kotlin. `src/t` compares them with Java itself.
- `kotlin/phone` – the few calls between Swift and Kotlin.
- `kotlin/phone_fix.py`, `kotlin/texts.tsv` – what an iPhone does otherwise: settings only Android has go, and the wording for the rest.
- `kotlin/app/shim/android/g/Isle.kt` – what may stand in the Dynamic Island, and for how long.
- `siri.json`, `App/Siri.swift`, `kotlin/app/shim/more/Ask.kt` – what Siri can be asked and what she answers.
- `App/Drawing.m` – lets frames be drawn on a thread of their own.
- `App/Watch.m`, `kotlin/app/shim/ios/Health.kt` – what the app's own record of stoppages (設定 › 診斷) says: where the main thread stood, and why.
- `App`, `Widget`, `Shared` – the Swift side: window, live activities, alarms, home screen widgets.
- `prepare.py` – ports the sources, lays out the files the app reads, its sounds, and the texts iOS shows (14 languages).
- `.github/workflows/build-ios.yml` – makes the `.ipa` on GitHub's Mac. It is signed for nobody: Sideloadly, AltStore
  or SideStore signs it with the Apple Account of whoever installs it.

On any computer the same sources run in a window without a phone: `kotlin/shot.sh`, `kotlin/tour.sh` and
`kotlin/wshot.sh` photograph pages and widgets (`python3 port.py; python3 bundle.py bundle --link; gradle :app:cp`).
`kotlin/perf.sh HOME 390 844 3 home,tab:quake drag` measures what a frame costs while a page opens, rests and is scrolled.
`kotlin/soak.sh HOME 200 25 home,tab:quake,tab:home widgets` lives with the app for a while and lists everything that held the main thread.

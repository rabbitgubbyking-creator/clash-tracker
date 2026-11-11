# Clash Tracker (Android)

An overlay app that estimates the opponent's elixir and predicts their card
cycle while Clash Royale runs in the foreground.

## Card image credits

Card PNG assets are from [RoyaleAPI/cr-api-assets](https://github.com/RoyaleAPI/cr-api-assets).
RoyaleAPI granted permission to reuse these images provided that proper credit
is given, the images are not claimed as our own, and they are not used for
malicious or harmful purposes. The artwork remains the property of its
respective owners; it was not created by this project.

The build workflow downloads the current PNG collection from RoyaleAPI's
`cards-150` directory and replaces the previous template PNGs. Evolution and
Hero variant files are included when present. The detector still matches only
filenames that map to a base card in `elixir_costs.json`.

## Before you build: things this can't do

- **Elixir count is an estimate, not exact.** The game never displays the
  opponent's elixir anywhere on screen. This app starts at 5, adds regen
  over time, and subtracts detected card costs — it will drift if a play is
  missed or misread. The on-screen "Confidence" value reflects that.
- **Cycle prediction improves as the match goes on.** Until ~5 unique
  opponent cards have been observed, there isn't enough data to guess what's
  "due" to come back around.
- **This is against Clash Royale's Terms of Service.** Supercell prohibits
  third-party tools that read/assist live gameplay. Using this carries real
  account-ban risk, especially in ranked play. This project is provided for
  personal experimentation, not distribution.
- **iOS is not possible.** Apple doesn't allow apps to capture another app's
  screen or draw persistent overlays over other foreground apps.

## Capture region calibration

`OverlayService.CAPTURE_REGION` is a placeholder guess at where the opponent's
"just played" card slot sits on screen. Log a few captured frames as bitmaps on
your device, find the actual pixel rect, and update that constant.

## OpenCV Android setup

This project assumes OpenCV is available via Maven Central
(`org.opencv:opencv`) as declared in `app/build.gradle`. Check Gradle
dependency resolution if that artifact ID has changed.

## Building with no computer at all (GitHub Actions)

This repo includes `.github/workflows/build-apk.yml`, which uses GitHub's
cloud servers to compile the APK. The workflow also downloads the RoyaleAPI
card PNG collection, replaces the previous template PNGs, commits the updated
collection, and then builds the APK.

1. Open the **Actions** tab in the repository.
2. Select **Build APK** and tap **Run workflow**.
3. Wait for the run to finish, then open the run and scroll to **Artifacts**.
4. Download `app-debug`, extract the ZIP, and install `app-debug.apk` on Android.

## Project structure

```
app/src/main/java/com/example/clashtracker/
  MainActivity.kt      – permission requests, launches the service
  OverlayService.kt    – foreground service: capture loop + overlay window
  CardDetector.kt      – OpenCV template matching against card icons
  ElixirTracker.kt     – regen timing + cost subtraction
  CycleTracker.kt      – last-4-played tracking and "likely next" guess
  CardDatabase.kt      – loads elixir_costs.json
app/src/main/assets/
  elixir_costs.json     – card name → elixir cost lookup
  templates/             – RoyaleAPI card PNG templates
```

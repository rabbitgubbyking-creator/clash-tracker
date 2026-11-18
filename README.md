# Clash Tracker for Android

A small Android floating panel for manually logging opponent cards and estimating their elixir and card cycle.

## What it does

- Floating panel that can stay above other apps, including fullscreen apps, after Android overlay access is granted.
- Tap the card the opponent plays to add it to match history.
- Estimate opponent elixir from a starting value of 5, normal regeneration (1 elixir per 2.8 seconds), and manually selected double elixir (1 per 1.4 seconds).
- Track the most recent four plays and identify the card that has returned after four later cards have been played.
- Search the card list, undo the last entry, adjust the estimate by 0.5, pause/resume the clock, and reset a match.
- Mirror cost is estimated from the last known card cost, capped at 6.

## Important limitations

- This build is manual-only. It does not capture the screen, inspect game memory, use accessibility services, inject code, or automate gameplay.
- Elixir is an estimate. It can be wrong if a play is missed, the match starts at a different elixir amount, or the elixir rate is not set correctly. Use the correction buttons when needed.
- The card list and costs are stored locally in app/src/main/assets/elixir_costs.json; check that data against the current game version.

## Supercell rules notice

This is an unofficial third-party tool and is not affiliated with Supercell. Supercell's Terms of Service and Safe and Fair Play policy restrict third-party software that provides unfair advantages. A live overlay may be considered a prohibited gameplay aid and could put a game account at risk. Do not use it in live competitive matches unless Supercell's current rules permit it.

Official policy:
- https://supercell.com/en/terms-of-service/
- https://supercell.com/en/safe-and-fair-play/

## Build

GitHub Actions builds a debug APK on every push to main and uploads it as an Actions artifact. It also creates a private prerelease containing the APK.

1. Open the repository's Actions tab.
2. Open the newest Build APK run.
3. Download app-debug under Artifacts, or open the newest prerelease under Releases and download app-debug.apk.
4. Extract the artifact ZIP if you used the Actions artifact.
5. Install the APK on Android.

Android 8.0 or later is required. On first use, tap Start Floating Menu and allow Display over other apps in Android Settings. No screen-capture or usage-access permission is requested.

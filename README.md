<img src="INPT-288.png" width="76" alt="INPT keyboard icon">

# INPT

An offline English (US) keyboard for Android 8 and newer. Swipe to type, tap a suggestion, or press Backspace to undo an automatic correction. Adjust key height, vibration, swipe typing and autocorrect from the keyboard's gear menu.

## Themes

INPT 1.3.1 includes 20 [KRNL](https://github.com/b14nks/KRNL) themes and a redesigned Frutiger Aero keyboard. Auto follows Android with Paper in light mode and Monochrome in dark mode. Choose **Theme** in the app or keyboard settings to pin a different style. All themes work offline.

| Monochrome | Paper |
| --- | --- |
| ![Monochrome](previews/themes/Monochrome.png) | ![Paper](previews/themes/Paper.png) |
| **Frutiger Aero** | **EVA-UI** |
| ![Frutiger Aero](previews/themes/Frutiger%20Aero.png) | ![EVA-UI](previews/themes/EVA-UI.png) |

[Browse all 20 keyboard screenshots](previews/themes)

## Getting started

Build the test APK using the instructions below. Install `INPT.apk`, open INPT, enable it in Android settings, then choose it from the keyboard picker. Long-press Space to switch keyboards. Double-tap Shift for caps lock.

Try typing teh then a space. Backspace immediately restores the original spelling. Swipe from H through O and M to E. Tap an alternative in the strip to replace the guess. Swipe recognition is based on spatial matching with a fixed vocabulary. Corrections and completions use English word frequencies and common typo rules. Next-word hints use a few canned phrases. No cloud prediction or personal dictionary. Android password fields use plain key entry.

The only requested permission is vibration. The keyboard keeps recent typing in memory while editing and stores only preferences. Android shows a standard warning for third-party keyboards. Use a non-sensitive test field when evaluating the app.

## Build
Run ./build.ps1 in PowerShell on Windows. Pass -Tools with a folder containing jdk17/bin, android-15 (Android SDK Build Tools 35 binaries), and android-35/android.jar (SDK Platform 35). Default is ../.tools. The script runs JVM tests and builds a debug-signed APK. Keep the generated quietkeys-debug.jks for updates. Use a separate private release key before distribution.

English frequencies from https://github.com/wolfgarbe/SymSpell/blob/master/SymSpell/frequency_dictionary_en_82_765.txt with license in assets/LICENSE.txt.

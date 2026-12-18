<img src="INPT-288.png" width="76" alt="INPT keyboard icon">

# INPT

An offline English (US) keyboard for Android 8 and newer. Swipe to type, tap a suggestion, or press Backspace to undo an automatic correction. Adjust key height, vibration, swipe typing and autocorrect from the keyboard's gear menu.

## Version 1.9.1

The clipboard button beside the settings gear appears when Android reports text to paste. Tap to paste plain text at the cursor or replace a selection. Long-press to clear the system clipboard for all apps. On Android 8, INPT replaces the clip with empty text. While the keyboard is open, INPT checks text availability and only retrieves the contents when you tap Paste. It keeps no clipboard history and excludes pasted text from autocorrect and personal learning. The three suggestion slots remain available.

## Version 1.9.0

- In supported text fields, common English phrases like “see you” suggest next words like “soon”. The last one or two words also help rank close swipe matches. This uses a small built-in phrase list and saves no phrase history.
- In **Typing settings → Personal dictionary**, add, search, edit or forget words. Manual entries preserve spelling and capitalization, including INPT and GrapheneOS. Use 2–22 English letters. Enable **Learn new words** to use the encrypted dictionary for typing and swiping. It holds up to 2,000 entries, including words still being learned.
- Drag Space horizontally to move the cursor. Hold it still to switch keyboards. In assisted fields, swipe left from Backspace and release to delete the previous word.
- INPT removes extra spaces after words and before punctuation. Turn on **Double-space for period** to end a sentence with two quick taps of Space.
- **Adaptive taps** is off by default. It uses the average horizontal offset of taps in each orientation to adjust letters near key boundaries. Turning it off clears the offsets. Password fields and fields that opt out of personalization skip this adjustment.
- Swipe matching reuses up to 256 rounded paths from the bundled dictionary. The cache excludes personal entries and user gestures.

## Version 1.8.4

Swipe matching samples each gesture at 36 positions to pick up smaller turns. Autocorrect considers more uncommon words for letter swaps, accidental repeats and two-error typos. It requires a clearer lead before changing a short word.

Run `InputBenchmark holdout extended` with the same benchmark source for both engine versions to compare equal samples of common and less frequent words. The existing `holdout mixed` comparison remains available. Both use simulated input.

## Version 1.8.3

The INPT icon now uses Signal Red (#ED171F) for the arrow. The monochrome mask and keyboard themes are unchanged.

## Version 1.8.2

If the saved theme is missing or invalid, INPT and its theme picker now use **Auto**. Auto follows Android with Monochrome in dark mode and Paper in light mode. A theme you selected stays selected when Android changes modes.

## Version 1.8.1

Swipe matching considers the direction of travel through each turn and gives less weight to incidental loops on long paths. Autocorrect weighs common and less frequent spellings more evenly and leaves close calls in the suggestion bar.

Run `InputBenchmark holdout mixed` against the bundled dictionary to reproduce the synthetic comparison. Use the same benchmark source with both engine versions. It covers 2,500 words across four gesture styles and six typo categories. On this set, first-choice swipe matches rose from 8,711 to 8,865 out of 10,000. Correct automatic replacements rose from 9,529 to 9,547 out of 11,494 typos. Incorrect replacements fell from 210 to 170. Real typing results will vary.

## Version 1.8.0

Tap the clipboard beside the settings gear to paste plain text at the cursor or replace a selection. INPT reads the clipboard only when you tap Paste. It keeps no clipboard history and excludes pasted text from autocorrect and personal learning. The three suggestion slots remain available.

## Version 1.7.0

**Learn new words** is separate from **Learn corrections** and starts off. Type an unfamiliar word and keep it three times, using Space or choosing your spelling in the suggestion bar. Undoing an automatic correction after Space counts as keeping your original spelling. INPT uses the word in completions, autocorrect and swipe matching. It remembers an initial capital when most of the first nine examples have one. Three-letter words are available for completion and swiping, with automatic typo replacement limited to longer words. This English keyboard supports words of 3–22 letters A–Z with an optional initial capital.

INPT encrypts spellings and counts on this device using AES-GCM and an Android Keystore key, including words still below the three-use threshold. Before version 1.9.0 it stored up to 256 entries. Turning learning off pauses both learning and use. Tap **Clear personal dictionary** twice to erase all entries. Passwords, email address and URL fields, editors with suggestions disabled and editors requesting no personalized learning skip this dictionary. Ordinary text fields can contain sensitive words too.

## Version 1.6.0

**Learn corrections** also remembers swipe choices. Select the same alternative twice for swipes with the same top guess and set of alternatives. INPT promotes that word the next time those candidates appear. Picking a different alternative cancels the preference. Swipe learning works with typed autocorrect off. It shares the same opt-in, privacy exclusions, storage limit and clear button as typed corrections. No gesture paths are saved.

Backspacing to the beginning of a sentence restores Shift in supported text fields. Autocorrect recognizes more joined words, distinguishes neighboring keys from more distant taps, and capitalizes standalone `i` before Enter or a swipe. Pass `holdout corrections fresh` to InputBenchmark for an additional synthetic test set.

## Version 1.5.0

Autocorrect checks more candidates for long words with two mistakes and weighs different edits separately. Android 15 and newer get extra space above the navigation controls.

Turn on **Learn corrections** in typing settings to personalize autocorrect. Undo the same correction twice to keep your spelling, or pick the same correction twice to use it automatically. A different choice resets that preference. Turning learning off pauses it. Tap **Clear learned choices** twice to erase the choices.

Learning is off by default. INPT saves up to 256 keyed fingerprints of spellings and candidate lists with a choice and confirmation state. It uses Android Keystore and saves no readable words or messages. Passwords, fields with suggestions disabled and editors requesting no personalized learning skip both recording and applying preferences.

For a separate set of synthetic autocorrect tests, run `InputBenchmark` with `dev corrections` or `holdout corrections`. The latter includes 767 two-error cases (typo 5).

### Swipe and autocorrect improvements included in 1.5.0

Swipe matching compares sharp and rounded turns, allows variation in where you change direction, and considers the total distance traveled. Autocorrect can recover from two mistakes even when one is at the start or end of a long word. Common joined words such as `ofcourse` and `eachother` get spaces. A standalone lowercase `i` becomes `I`. Tap Backspace immediately to undo.

The synthetic comparison in `tests/InputBenchmark.java` runs against the local dictionary. Pass `holdout` for a separate group of 2,000 words. It counts top guesses, suggestions and incorrect replacements. Synthetic results do not measure real-world accuracy.

## Version 1.4.1

Autocorrect considers key distance, accidental double taps, swaps and word frequency. Longer misspellings with two errors can match common words with the same first and last letters. Close calls stay in the suggestion bar. For example, try `theyre`, `wasnt` and `tommorow`. Explicit corrections for familiar contractions and common typos can override dictionary entries. All ranking runs locally.

## Version 1.4.0

- Shift and Caps Lock work independently of suggestions, including in password and email fields.
- The keyboard clears gesture coordinates and suggestion state when input ends. It checks the cursor and word before requesting a replacement. If it cannot verify the text, it skips the correction.
- Words longer than the dictionary limit bypass corrections to avoid changing a suffix. A small swipe loop can signal a repeated letter.
- If the dictionary fails to load, INPT reports the problem and keeps tap typing available.

## Themes

INPT includes 20 [KRNL](https://github.com/b14nks/KRNL) themes and a redesigned Frutiger Aero keyboard. Auto follows Android with Paper in light mode and Monochrome in dark mode. Choose **Theme** in the app or keyboard settings to pin a different style. All themes work offline.

| Monochrome | Paper |
| --- | --- |
| ![Monochrome](previews/themes/Monochrome.png) | ![Paper](previews/themes/Paper.png) |
| **Frutiger Aero** | **EVA-UI** |
| ![Frutiger Aero](previews/themes/Frutiger%20Aero.png) | ![EVA-UI](previews/themes/EVA-UI.png) |

[Browse all 20 keyboard screenshots](previews/themes)

## Getting started

Build the test APK using the instructions below. Install `INPT.apk`, open INPT, enable it in Android settings, then choose it from the keyboard picker. Long-press Space to switch keyboards. Double-tap Shift for caps lock.

Try typing teh then a space. Backspace immediately restores the original spelling. Swipe from H through O and M to E. Tap an alternative in the strip to replace the guess. Swipe recognition matches the gesture against bundled words and any enabled personal dictionary. Corrections and completions use English word frequencies and common typo rules. Next-word hints use a few canned phrases. All predictions run locally. Android password fields use plain key entry.

The only requested permission is vibration. The keyboard keeps recent typing in memory while editing. Optional learning can save correction preferences, encrypted personal words and average tap offsets. Clear each separately in typing settings. Android shows a standard warning for third-party keyboards. Use a non-sensitive test field when evaluating the app.

## Build on Windows

Use PowerShell 7 and a tools directory containing a JDK 17 folder named `jdk17*`, Android SDK Build Tools 35 under `android-15`, and SDK Platform 35 under `android-35/android.jar`. The default tools directory is `../.tools`. Pass `-Tools` to override it.

```powershell
./build.ps1 -VerifyOnly
./build.ps1
```

Both commands compile the app and run the JVM tests. The second produces a locally signed test APK at `INPT.apk`. Android requires matching signing identities for updates. Existing testers need their original signing key and corresponding Windows credential to build compatible updates.

### Release signing

Only initialize a release identity for a **new distribution**. To build updates, use the existing signing identity.

```powershell
./build.ps1 -Release -InitializeReleaseKey
./build.ps1 -Release
```

The release artifact is `INPT-release.apk`. The first command creates a 3072-bit RSA key and a random credential under `%LOCALAPPDATA%/INPT/Signing`. Windows DPAPI protects the credential for the current user. The second command fails if the release key or credential is unavailable. Keep an encrypted backup of the keystore and a separately protected, recoverable password. Copying the DPAPI file alone to a different computer is insufficient. Never commit signing material.

The release key differs from the test key. Switching from the test build to the release build requires a fresh installation, which clears INPT settings. Select another keyboard before removing your current one.

## Emulator tests

Use a dedicated Android 15 emulator with a 720 × 1520 display at 320 dpi, gesture navigation, US English, dark mode and default INPT settings. Enable INPT, select it and leave the screen unlocked. With the Android SDK platform tools installed, run

```powershell
./tests/emulator.ps1 -Serial emulator-5574 -Adb 'C:/Android/platform-tools/adb.exe'
```

Learning tests clear learned choices and the personal dictionary. The script installs a separate test fixture, types synthetic text, checks corrections, undo, protected fields, Shift, gestures and all 20 theme backgrounds, then returns the theme to Auto and removes the fixture. The tests use fixed screen coordinates for swipe gestures and theme samples. They do not assess physical haptics or every Android editor.

English frequencies from https://github.com/wolfgarbe/SymSpell/blob/master/SymSpell/frequency_dictionary_en_82_765.txt with license in assets/LICENSE.txt.

# Mr. Keyboard and Mr. Voice

Mr. Keyboard and Mr. Voice offer a privacy-first alternative to Gboard in one Android app.
Swipe to type, correct a word or dictate a message in English. The FUTO keyboard and speech recognizer run on your phone.
Basic typing works offline from first launch. Android downloads swipe, prediction and dictation models automatically on an unmetered connection.
Allow about 701 MB for downloads and 31 MB for a working prediction model. The keyboard keeps existing personalized predictions.
The installer verifies the [model files](models.txt) before use. Interrupted transfers resume. Saved files survive updates and work offline.
Clearing app storage removes the models. No typed text or recordings go into model requests.
The MR Moqui component supplies build defaults and a service to check the model digest.
The phone does not need a server. Changing server settings does not change an installed APK.

[Android guide](docs/Android.md) · Installation, first use and troubleshooting

## Install

Install the ARM64 APK from [Releases](https://github.com/moqui/mr-keyboard/releases/latest) or add this repository in Obtainium.
Open Mr. Keyboard. Enable it in Android settings, return to the app, then select it in the keyboard picker.
Use the four-square button to open the tools grid. Tap a suggestion to insert it.
Open settings to search, change languages, adjust text correction or try the keyboard.
Choose English. Tap the microphone and grant microphone access.
If setup is incomplete, leave the keyboard open on unmetered Wi-Fi. Tap the progress message to retry.
If Android reports a metered connection, tap the download prompt to allow mobile data for voice once. This can use up to 662 MB.
Earlier installers stored the models in the APK. Updating replaces that APK. The app restores matching saved files first.
It downloads missing files and resumes partial downloads. Keep app data intact.
Tap **Voice ready** to start dictation. Finishing a download does not start the microphone.

Speak, pause as needed, then tap Stop Recording. Cancel discards the draft. Back keeps it.
The microphone feeds one Nemotron Speech stream as you speak. Each change appears above Stop and in compatible editors.
Dictation leaves out filler sounds such as um and uh. Stop drains the microphone and finishes that stream. It never replays the recording.
Imported Whisper models process audio only at Stop. Remove an English override to use live dictation.

The number row starts on. Only suggestions add a space automatically. Auto-capitalization, double-space period, key popups and key sounds start off. Swear words are allowed in suggestions by default. Saved settings take priority.
Autocorrect keeps exact swear words as typed.
Autocorrect keeps a word that you have typed several times.
Press Backspace immediately after a wrong automatic change. Personalization remembers up to 500 rejected pairs by language.

If you turn on actions in the issue report form, the phone also saves corrections and dictated text, up to 200 KB. The app does not send them. The form can share them. Turning the switch off deletes them.

## Field types

The number pad follows Android’s signed and decimal flags. Email fields suppress automatic spaces. URL address bars allow spaces for search queries and avoid adding spaces after periods.
For voice input, say “alex at example dot com”, “minus one point five”, or “twelve colon forty five”.
Speak phone numbers digit by digit. Number, phone and date fields receive the formatted value at Stop.
Password and PIN fields disable dictation. Apps must identify their fields correctly.

## Build and test

Use Java 21, Android SDK 35, NDK 28.2.13676358, CMake 3.22.1, Git LFS, curl, unzip and tar with bzip2.
Set ANDROID_HOME to the SDK directory.
Run `./build.sh` from this directory. The script restores the pinned fork from `android.patch` on a fresh checkout.
The script writes `Mr-Keyboard-1.0.23-arm64.apk`. Keep the local signing key for updates.
After editing the fork, mark new files with `git -C android add -N <path>`.
Refresh the patch with `git -C android diff --binary --ignore-submodules=dirty HEAD > android.patch`. Refresh layout edits with `git -C android/java/assets/layouts diff --binary HEAD > layouts.patch`.
The Gradle build uses the local Android debug key unless release signing is configured.
Run `./moq test mr-keyboard --nobuild --spec Input` from the framework root.
The regression tests check the model archive digest, field types and correction history. See `hemp/test/Compose.xml` for phone review.

## Sign an Android update

Use a trusted copy of the previous release and the matching keystore on any authorized builder.
Set `APK_KEYSTORE`, `APK_KEY_ALIAS` and `APK_STORE_PASSWORD_FILE`. Keep signing files outside the checkout.
Set `APK_KEY_PASSWORD_FILE` only if the key uses a different password.
Run `./sign-update.sh previous.apk candidate.apk update.apk`. The script checks the package, version, alignment and signing certificate.
Run `test/sign-update.sh` with Java, OpenSSL and the Android SDK to test a matching update and three rejected updates.

## FUTO updates

Each build checks FUTO master. Use `CHECK_UPSTREAM=0 ./build.sh` for a local build without this check.
Run `./upstream.sh` to list new commits and check patch compatibility without changing the source.
Review the diff, dependencies, notices and license. Run `./upstream.sh <reviewed-sha>` with the full commit ID.
Git stops for overlapping local edits. Resolve conflicts separately and refresh the patch before advancing the pin.
Run `./build.sh` and repeat the typing and voice checks. The app never installs an upstream APK over this fork.

## Sources

This unofficial, modified FUTO Keyboard fork retains FUTO payment features and notices. Powered by FUTO Swipe. Free for noncommercial use.
See [FUTO's license](FUTO-LICENSE.md), [notices](FUTO-NOTICE) and the [streaming voice runtime and models](https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models).

See [voice attribution](Notice.txt) and the [NVIDIA Open Model License](NVIDIA-License.pdf).

See [typing accuracy](test/typing/README.md) to score autocorrect on real typing.
Run `test/models.sh` with a JDK to check download recovery, checksum rejection and offline reuse.

The keyboard has no crash reporter. Crashes are never mailed or uploaded. Run `test/no-acra.sh` to check that the patched source has no ACRA dependency, build setting or call. `build.sh` runs it before Gradle.

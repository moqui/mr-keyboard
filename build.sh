#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ ! -d android/.git ]]; then
    git clone --no-checkout https://github.com/futo-org/android-keyboard.git android
    git -C android checkout --detach "$(cat upstream.rev)"
    git -C android apply --intent-to-add ../android.patch
fi
[[ $(git -C android rev-parse HEAD) == "$(cat upstream.rev)" ]] || { echo "Unexpected FUTO revision" >&2; exit 1; }
if [[ ${CHECK_UPSTREAM:-1} == 1 ]]; then
    ./upstream.sh || echo "Upstream check failed. Building the pinned revision." >&2
fi
git -C android apply --reverse --check ../android.patch
test/no-acra.sh
git -C android submodule update --init --recursive
layouts=android/java/assets/layouts
if ! git -C "$layouts" apply --reverse --check "$PWD/layouts.patch" 2>/dev/null; then
    git -C "$layouts" apply "$PWD/layouts.patch"
fi
cache=android/build/stream
mkdir -p "$cache/assets/voice" "$cache/assets/licenses"
cp FUTO-LICENSE.md FUTO-NOTICE Notice.txt NVIDIA-License.pdf SHERPA-LICENSE.txt ONNX-RUNTIME-LICENSE.txt "$cache/assets/licenses/"
fetch_verified() {
    if [[ ! -f $1 ]]; then
        curl -fL --retry 2 "$2" -o "$1.part"
        mv "$1.part" "$1"
    fi
    printf '%s  %s\n' "$3" "$1" | sha256sum --check
}
source_url=https://github.com/k2-fsa/sherpa-onnx/releases/download
fetch_verified "$cache/sherpa.aar" "$source_url/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar" 0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087
unzip -p "$cache/sherpa.aar" classes.jar > "$cache/classes.jar"
rm -f "$cache"/assets/voice/*.onnx
cp models.txt "$cache/assets/"
cp voice-tokens.txt "$cache/assets/voice/tokens.txt"
cd android
export VERSION_NAME=1.0.22 VERSION_CODE=25
./gradlew --no-daemon --max-workers=2 :voiceinput-shared:testDebugUnitTest :testStableDebugUnitTest --tests "*CorrectionHistoryTest" --tests "*CorrectionLogTest" --tests "*FieldInputTest" --tests "*TypingCorrectionTest" --tests "*UrlSpacingTest"
./gradlew --no-daemon --max-workers=2 assembleStableRelease

apk=build/outputs/apk/stable/release/android-stable-release.apk
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0"
"$tools/apksigner" verify --print-certs "$apk"
"$tools/zipalign" -c -P 16 4 "$apk"
manifest=$("$tools/aapt" dump xmltree "$apk" AndroidManifest.xml)
if grep -q 'android:testOnly' <<< "$manifest"; then
    echo "Refusing to package a test-only APK" >&2
    exit 1
fi
grep -q 'PaymentCompleteActivity' <<< "$manifest"
assets=$(unzip -Z1 "$apk")
for file in models.txt voice/tokens.txt licenses/{FUTO-LICENSE.md,FUTO-NOTICE,Notice.txt,NVIDIA-License.pdf,SHERPA-LICENSE.txt,ONNX-RUNTIME-LICENSE.txt}; do
    grep -Fxq "assets/$file" <<< "$assets"
done
if grep -qE 'assets/(tiny|small)_en_acft|[.](onnx|pte|gguf)$' <<< "$assets"; then
    echo "Unexpected bundled model" >&2
    exit 1
fi
cp --remove-destination "$apk" ../Mr-Keyboard-1.0.22-arm64.apk

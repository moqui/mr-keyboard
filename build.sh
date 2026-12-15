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
git -C android submodule update --init --recursive
layouts=android/java/assets/layouts
if ! git -C "$layouts" apply --reverse --check "$PWD/layouts.patch" 2>/dev/null; then
    git -C "$layouts" apply "$PWD/layouts.patch"
fi
cache=android/build/stream
name=nemotron-speech-streaming-en-0.6b-560ms-int8-2026-04-25
mkdir -p "$cache/$name" "$cache/assets/voice" "$cache/assets/licenses"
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
digest=$(sed -n 's/.*model-sha256="\([^"]*\)".*/\1/p' MoquiConf.xml)
fetch_verified "$cache/$name/model.tar.bz2" "$source_url/asr-models/sherpa-onnx-$name.tar.bz2" "$digest"
tar -xjf "$cache/$name/model.tar.bz2" -C "$cache/assets/voice" --strip-components=1 \
    sherpa-onnx-"$name"/{encoder.int8.onnx,decoder.int8.onnx,joiner.int8.onnx,tokens.txt}
cd android
export VERSION_NAME=1.0.14 VERSION_CODE=17
./gradlew --max-workers 4 :voiceinput-shared:testDebugUnitTest :testStableDebugUnitTest --tests "*CorrectionHistoryTest" --tests "*FieldInputTest"
./gradlew --max-workers 4 assembleStableRelease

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
for file in voice/{encoder.int8.onnx,decoder.int8.onnx,joiner.int8.onnx,tokens.txt} licenses/{FUTO-LICENSE.md,FUTO-NOTICE,Notice.txt,NVIDIA-License.pdf,SHERPA-LICENSE.txt,ONNX-RUNTIME-LICENSE.txt}; do
    grep -Fxq "assets/$file" <<< "$assets"
done
if grep -qE 'assets/(tiny|small)_en_acft' <<< "$assets"; then
    echo "Unexpected offline voice model" >&2
    exit 1
fi
cp --remove-destination "$apk" ../Mr-Keyboard-1.0.14-arm64.apk

#!/usr/bin/env bash
# Contract cdv0b: the released transcribe() (StreamingVoice.kt) on the fixed corpus in test/contracts/voice.
# Called by test/run-journeys.sh --contracts with the released source folder; see that script for the environment.
set -euo pipefail
src=$1
root=$(cd "$(dirname "$0")/../.." && pwd)
: "${ANDROID_JAR:?}" "${KOTLIN_CP:?}" "${KOTLIN_STDLIB:?}" "${KOTLIN_COROUTINES:?}" "${FAKES_CLASSES:?}"
if [ -z "${VOICE_MODELS:-}" ] || [ ! -f "$VOICE_MODELS/voice/encoder.int8.onnx" ]; then
    if [ "${ALLOW_MISSING_VOICE:-0}" = 1 ]; then echo "SKIPPED DictateContract cdv0b: set VOICE_MODELS"; exit 0; fi
    echo "not ok DictateContract cdv0b: set VOICE_MODELS to a folder with voice/*.onnx (or ALLOW_MISSING_VOICE=1)"; exit 1
fi
# The voice files must be the pinned ones of models.txt.
grep ' voice/' "$root/models.txt" | while read -r sha size path; do
    echo "$sha  $VOICE_MODELS/$path" | sha256sum --check --quiet
done
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
jni=${SHERPA_JNI:-}
if [ -z "$jni" ]; then
    jni="${XDG_CACHE_HOME:-$HOME/.cache}/mr-keyboard-journeys/sherpa-onnx-2.0.4-linux-x64"
    if [ ! -f "$jni/libsherpa-onnx-jni.so" ]; then
        mkdir -p "$jni"
        curl -fsSL https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-native-lib-linux-x64-2.0.4.jar -o "$work/native.jar"
        echo "86cf220f4020e0a921066a6cc0b20b35d706d560f1ef1b6071da0f72f7662fbf  $work/native.jar" | sha256sum --check --quiet
        unzip -qjo "$work/native.jar" 'sherpa-onnx/native/linux-x64/*' -d "$jni"
    fi
fi
# The Java API of the sherpa-onnx AAR that build.sh packages (checked by its SHA-256 there).
sherpa=${SHERPA_CLASSES:-}
if [ -z "$sherpa" ]; then
    curl -fsSL https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar -o "$work/sherpa.aar"
    echo "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087  $work/sherpa.aar" | sha256sum --check --quiet
    unzip -p "$work/sherpa.aar" classes.jar > "$work/sherpa.jar"
    sherpa="$work/sherpa.jar"
fi
contract() { # <StreamingVoice.kt> <build dir>
    mkdir -p "$2"
    java -cp "$KOTLIN_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn \
        -cp "$FAKES_CLASSES:$sherpa:$KOTLIN_STDLIB:$KOTLIN_COROUTINES:$ANDROID_JAR" -d "$2" "$1" "$root/test/contracts/DictateContract.kt"
    LD_LIBRARY_PATH="$jni${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" java -Xmx3g -Djava.library.path="$jni" \
        -cp "$2:$FAKES_CLASSES:$sherpa:$KOTLIN_STDLIB:$KOTLIN_COROUTINES:$ANDROID_JAR" contracts.DictateContractKt \
        "$root/test/contracts/voice" "$VOICE_MODELS" "$root/voice-tokens.txt" "$root/models.txt"
}
voice="$src/voiceinput-shared/src/main/java/org/futo/voiceinput/shared/StreamingVoice.kt"
status=0
contract "$voice" "$work/release" || status=1
if [ "${PLANTED:-0}" = 1 ]; then
    # Planted breaks in StreamingVoice.kt: each one must make the contract fail.
    n=0 caught=0
    while IFS='|' read -r change; do
        case "$change" in ''|\#*) continue ;; esac
        n=$((n + 1))
        mkdir -p "$work/p$n"
        cp "$voice" "$work/p$n/StreamingVoice.kt"
        CHANGE="$change" perl -0pi -e 'eval "\$_ =~ $ENV{CHANGE}" or die "no match\n"' "$work/p$n/StreamingVoice.kt" 2>/dev/null || true
        if cmp -s "$voice" "$work/p$n/StreamingVoice.kt"; then echo "not ok contract planted $n: no match: $change"; status=1; continue; fi
        contract "$work/p$n/StreamingVoice.kt" "$work/p$n/classes" > "$work/p$n.log" 2>&1 || true
        if ! grep -q '^not ok DictateContract' "$work/p$n.log"; then
            echo "not ok contract planted $n: no contract check failed with: $change"; tail -3 "$work/p$n.log" | sed 's/^/    /'; status=1
        else
            caught=$((caught + 1))
            echo "ok contract planted $n: $(grep '^not ok' "$work/p$n.log" | sed 's/^not ok DictateContract //' | paste -sd ';') with: $change"
        fi
    done < "$root/test/contracts/planted-breaks.txt"
    echo "# contract planted breaks: $caught of $n caught"
fi
exit $status

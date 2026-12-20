#!/usr/bin/env bash
# Run the story journeys (test/journeys) and the contracts (test/contracts) on the host JVM.
# No Gradle build, no emulator and no phone: the released sources are compiled with javac and the Kotlin compiler
# against small fakes of the Android classes they touch (test/journeys/support/fakes).
#
#   test/run-journeys.sh                 journeys only
#   test/run-journeys.sh --contracts     journeys and the voice contract (needs VOICE_MODELS)
#   test/run-journeys.sh --existing      also the older host tests (test/models.sh) and the Android unit tests of
#                                        the patch that run on the host (CorrectionHistoryTest, FieldInputTest,
#                                        VoiceFramesTest, voiceinput ModelStoreTest)
#   test/run-journeys.sh --planted       also each planted break of test/journeys/planted-breaks.txt: the named
#                                        steps must fail on a copy of the sources with that change
#   test/run-journeys.sh --step <id>     one scenario step id (repeatable)
#
# Environment:
#   ANDROID_SRC   the FUTO checkout with android.patch applied (default: ./android when it matches the patch;
#                 otherwise the pinned upstream.rev is fetched and the patch applied in a temporary folder)
#   ANDROID_JAR   android.jar of API 35 (default: $ANDROID_HOME/platforms/android-35/android.jar)
#   KOTLIN_JARS   a folder with the pinned Kotlin and JUnit jars listed below (default: a cache folder; missing jars
#                 are downloaded from Maven Central and checked against their SHA-256)
#   VOICE_MODELS  a folder with voice/encoder.int8.onnx, voice/decoder.int8.onnx and voice/joiner.int8.onnx
#                 (the models-v1 files), for --contracts. Without it the voice contract fails, unless
#                 ALLOW_MISSING_VOICE=1 makes it a visible skip.
#   SHERPA_CLASSES  classes.jar of the sherpa-onnx 2.0.4 AAR (default: downloaded and checked)
#   SHERPA_JNI    a folder with libsherpa-onnx-jni.so and libonnxruntime.so for linux-x64 (default: downloaded and
#                 checked, from the sherpa-onnx 2.0.4 release that build.sh uses for Android)
# Exit 1 when any test fails or is skipped.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
contracts=0 existing=0 planted=0
steps=()
while [ $# -gt 0 ]; do
    case "$1" in
        --contracts) contracts=1 ;;
        --existing) existing=1 ;;
        --planted) planted=1 ;;
        --step) steps+=(--step "$2"); shift ;;
        *) echo "Unknown option $1" >&2; exit 2 ;;
    esac
    shift
done
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
android_jar=${ANDROID_JAR:-${ANDROID_HOME:-/nonexistent}/platforms/android-35/android.jar}
[ -f "$android_jar" ] || { echo "No android.jar: set ANDROID_JAR" >&2; exit 2; }

# Pinned tools: Maven Central path and SHA-256.
jars="${KOTLIN_JARS:-${XDG_CACHE_HOME:-$HOME/.cache}/mr-keyboard-journeys}"
mkdir -p "$jars"
fetch() {
    local file="$jars/${1##*/}"
    if [ ! -f "$file" ]; then
        curl -fsSL "https://repo1.maven.org/maven2/$1" -o "$file.part"
        mv "$file.part" "$file"
    fi
    echo "$2  $file" | sha256sum --check --quiet
    printf '%s' "$file"
}
kotlin_cp=$(fetch org/jetbrains/kotlin/kotlin-compiler-embeddable/2.1.0/kotlin-compiler-embeddable-2.1.0.jar c1b139a6f251c3b99e92befa326cb75d93a001d74c3ac601155a8cdb0d253783)
stdlib=$(fetch org/jetbrains/kotlin/kotlin-stdlib/2.1.0/kotlin-stdlib-2.1.0.jar d6f91b7b0f306cca299fec74fb7c34e4874d6f5ec5b925a0b4de21901e119c3f)
coroutines=$(fetch org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.9.0/kotlinx-coroutines-core-jvm-1.9.0.jar ad89c2892235e670f222d819cb3d81188143cb19a05b59df9889ae4269f5c70a)
kotlin_cp="$kotlin_cp:$stdlib:$coroutines"
kotlin_cp="$kotlin_cp:$(fetch org/jetbrains/kotlin/kotlin-script-runtime/2.1.0/kotlin-script-runtime-2.1.0.jar 15a2b82119e9f145ea028029bd31166584648a419157c20948c124fa33d40e50)"
kotlin_cp="$kotlin_cp:$(fetch org/jetbrains/kotlin/kotlin-reflect/2.1.0/kotlin-reflect-2.1.0.jar b5f608edfa98a8cfa2372cc12d18ada974be1c56c1093eff06cc061f4fc088b2)"
kotlin_cp="$kotlin_cp:$(fetch org/jetbrains/kotlin/kotlin-daemon-embeddable/2.1.0/kotlin-daemon-embeddable-2.1.0.jar 6aa581bd53c3500e380e4bb6b2407f6d233910012f425349c2ed5a8ddbe29eac)"
kotlin_cp="$kotlin_cp:$(fetch org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.jar c5fd725bffab51846bf3c77db1383c60aaaebfe1b7fe2f00d23fe1b7df0a439d)"
kotlin_cp="$kotlin_cp:$(fetch org/jetbrains/annotations/13.0/annotations-13.0.jar ace2a10dc8e2d5fd34925ecac03e4988b2c0f851650c94b8cef49ba1bd111478)"
kotlinc() { java -cp "$kotlin_cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn "$@"; }

# The released sources.
src=${ANDROID_SRC:-}
if [ -z "$src" ] && [ -d "$root/android/.git" ] && git -C "$root/android" apply --reverse --check "$root/android.patch" 2>/dev/null; then
    src="$root/android"
fi
if [ -z "$src" ]; then
    src="$work/android"
    git init -q "$src"
    git -C "$src" fetch -q --depth 1 --filter=blob:none https://github.com/futo-org/android-keyboard.git "$(cat "$root/upstream.rev")"
    paths=(java/src/org/futo/inputmethod/latin/InputAttributes.java java/src/org/futo/inputmethod/latin/RichInputConnection.java
        java/src/org/futo/inputmethod/latin/inputlogic/InputLogic.java java/src/org/futo/inputmethod/latin/inputlogic/SpaceState.java
        java/src/org/futo/inputmethod/latin/settings/SettingsValues.java java/src/org/futo/inputmethod/latin/utils/InputTypeUtils.java
        java/src/org/futo/inputmethod/latin/uix/settings/BadWords.kt common/src/org/futo/inputmethod/latin/common/Constants.java
        common/src/org/futo/inputmethod/latin/common/StringUtils.java)
    git -C "$src" checkout -q FETCH_HEAD -- "${paths[@]}"
    includes=()
    for p in "${paths[@]}" java/src/org/futo/inputmethod/latin/inputlogic/CorrectionHistory.java \
        java/src/org/futo/inputmethod/latin/uix/utils/FieldInput.kt voiceinput-shared/src/main/java/org/moqui/models/\* \
        voiceinput-shared/src/main/java/org/futo/voiceinput/shared/VoiceFrames.kt \
        voiceinput-shared/src/main/java/org/futo/voiceinput/shared/StreamingVoice.kt src/test/\* voiceinput-shared/src/test/\*; do
        includes+=(--include="$p")
    done
    git -C "$src" apply "${includes[@]}" "$root/android.patch"
fi
echo "# sources: $src"

# Compile the fakes and the released sources, then the slices and the journeys, into $2. Sources from $1.
released=(java/src/org/futo/inputmethod/latin/InputAttributes.java java/src/org/futo/inputmethod/latin/utils/InputTypeUtils.java
    java/src/org/futo/inputmethod/latin/inputlogic/CorrectionHistory.java java/src/org/futo/inputmethod/latin/inputlogic/SpaceState.java
    common/src/org/futo/inputmethod/latin/common/Constants.java common/src/org/futo/inputmethod/latin/common/StringUtils.java
    voiceinput-shared/src/main/java/org/moqui/models/AttemptEmitter.java voiceinput-shared/src/main/java/org/moqui/models/ModelStore.java voiceinput-shared/src/main/java/org/moqui/models/ModelJob.java)
kotlin_src=(java/src/org/futo/inputmethod/latin/uix/utils/FieldInput.kt java/src/org/futo/inputmethod/latin/uix/settings/BadWords.kt)
sliced=(java/src/org/futo/inputmethod/latin/inputlogic/InputLogic.java java/src/org/futo/inputmethod/latin/RichInputConnection.java
    java/src/org/futo/inputmethod/latin/settings/SettingsValues.java)
support="$root/test/journeys/support"
build() {
    local from=$1 out=$2/classes gen=$2/gen t
    mkdir -p "$out" "$gen"
    for t in InputLogicSlice RichInputConnection; do
        sed "s|\${SRC}|$from|g" "$support/$t.java.in" > "$gen/$t.java.in"
        java "$support/Slice.java" "$gen/$t.java.in" "$gen/$t.java"
    done
    javac -nowarn -encoding UTF-8 -d "$out" -cp "$android_jar" $(find "$support/fakes" -name '*.java') "${released[@]/#/$from/}" \
        2> >(grep -v '^Note:' >&2)
    kotlinc -cp "$out:$stdlib:$android_jar" -d "$out" "${kotlin_src[@]/#/$from/}"
    javac -nowarn -encoding UTF-8 -d "$out" -cp "$out:$stdlib:$android_jar" "$gen/InputLogicSlice.java" "$gen/RichInputConnection.java" \
        "$support/Journey.java" "$support/ModelFixture.java" "$support/Fields.java" "$root"/test/journeys/*.java
}
journeys=()
for f in "$root"/test/journeys/*.java; do journeys+=("journeys.$(basename "$f" .java)"); done
run() { # <sources> <build dir> [--step id]...
    local from=$1 dir=$2
    shift 2
    java -Djourney.src="$from" -cp "$dir/classes:$stdlib:$coroutines:$android_jar" journeys.Journey "${journeys[@]}" "$@"
}

status=0
build "$src" "$work/release"
run "$src" "$work/release" "${steps[@]}" || status=1

if [ "$planted" = 1 ]; then
    echo "# planted breaks"
    n=0 caught=0
    while IFS='|' read -r ids file change; do
        ids=$(echo "$ids" | tr -d ' ') file=$(echo "$file" | tr -d ' ') change=$(echo "$change" | sed 's/^ *//;s/ *$//')
        case "$ids" in ''|\#*) continue ;; esac
        n=$((n + 1))
        copy="$work/planted$n/src"
        for p in "${released[@]}" "${kotlin_src[@]}" "${sliced[@]}"; do
            mkdir -p "$(dirname "$copy/$p")"
            cp "$src/$p" "$copy/$p"
        done
        CHANGE="$change" perl -0pi -e 'eval "\$_ =~ $ENV{CHANGE}" or die "no match\n"' "$copy/$file" 2>/dev/null || true
        if cmp -s "$src/$file" "$copy/$file"; then
            echo "not ok planted $n: the change does not apply to $file: $change"; status=1; continue
        fi
        args=()
        for id in ${ids//,/ }; do args+=(--step "$id"); done
        log="$work/planted$n.log"
        if ! build "$copy" "$work/planted$n" > "$log" 2>&1; then
            echo "not ok planted $n: the copy does not compile with $file: $change"; grep -m 5 error "$log" | sed 's/^/    /' || true; status=1; continue
        fi
        run "$copy" "$work/planted$n" "${args[@]}" >> "$log" 2>&1 || true
        missed=()
        for id in ${ids//,/ }; do grep -q "^not ok [A-Za-z]* $id " "$log" || missed+=("$id"); done
        if [ ${#missed[@]} -eq 0 ]; then
            caught=$((caught + 1))
            echo "ok planted $n ($ids): $(grep -c '^not ok' "$log") step(s) fail with $file: $change"
        else
            echo "not ok planted $n: still passing: ${missed[*]} with $file: $change"; status=1
        fi
    done < "$root/test/journeys/planted-breaks.txt"
    echo "# planted breaks: $caught of $n caught"
fi

if [ "$existing" = 1 ]; then
    echo "# existing host tests: test/models.sh"
    (cd "$root" && javac -d "$work/models" "$src/voiceinput-shared/src/main/java/org/moqui/models/ModelStore.java" test/ModelStoreTest.java \
        && java -cp "$work/models" org.moqui.models.ModelStoreTest) || status=1
    # The Android unit tests of the patch that need no Android runtime. FieldInputTest also parses the number pad
    # layout with the keyboard's YAML parser, so it needs the Gradle build.
    echo "# existing host tests: CorrectionHistoryTest, VoiceFramesTest, voiceinput ModelStoreTest"
    junit=$(fetch junit/junit/4.13.2/junit-4.13.2.jar 8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3)
    junit="$junit:$(fetch org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar 66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9)"
    unit="$work/unit"
    mkdir -p "$unit"
    (kotlinc -cp "$junit:$stdlib:$coroutines" -d "$unit" "$src/voiceinput-shared/src/main/java/org/futo/voiceinput/shared/VoiceFrames.kt" \
        "$src/voiceinput-shared/src/test/java/org/futo/voiceinput/shared/VoiceFramesTest.kt" \
        && javac -nowarn -d "$unit" -cp "$work/release/classes:$junit:$stdlib" \
            "$src/src/test/java/org/futo/inputmethod/latin/inputlogic/CorrectionHistoryTest.java" \
            "$src/voiceinput-shared/src/main/java/org/moqui/models/ModelStore.java" \
            "$src/voiceinput-shared/src/test/java/org/moqui/models/ModelStoreTest.java" \
        && java -cp "$unit:$work/release/classes:$junit:$stdlib:$coroutines" org.junit.runner.JUnitCore \
            org.futo.inputmethod.latin.inputlogic.CorrectionHistoryTest org.futo.voiceinput.shared.VoiceFramesTest \
            org.moqui.models.ModelStoreTest) || status=1
fi

if [ "$contracts" = 1 ]; then
    echo "# contracts"
    ANDROID_JAR="$android_jar" KOTLIN_CP="$kotlin_cp" KOTLIN_STDLIB="$stdlib" KOTLIN_COROUTINES="$coroutines" \
        FAKES_CLASSES="$work/release/classes" PLANTED="$planted" bash "$root/test/contracts/run-voice.sh" "$src" || status=1
fi
exit $status

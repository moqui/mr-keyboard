#!/usr/bin/env bash
# Run Keyboard Phase P10a telemetry unit and replay tests on the host JVM.
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

android_jar=${ANDROID_JAR:-${ANDROID_HOME:-/nonexistent}/platforms/android-35/android.jar}
[ -f "$android_jar" ] || { echo "No android.jar: set ANDROID_JAR" >&2; exit 2; }

jars="${KOTLIN_JARS:-${XDG_CACHE_HOME:-$HOME/.cache}/mr-keyboard-journeys}"
stdlib="$jars/kotlin-stdlib-2.1.0.jar"
kotlin_cp="$jars/kotlin-compiler-embeddable-2.1.0.jar:$stdlib:$jars/kotlinx-coroutines-core-jvm-1.9.0.jar:$jars/kotlin-script-runtime-2.1.0.jar:$jars/kotlin-reflect-2.1.0.jar:$jars/kotlin-daemon-embeddable-2.1.0.jar:$jars/trove4j-1.0.20200330.jar:$jars/annotations-13.0.jar"
kotlinc() { java -cp "$kotlin_cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn "$@"; }

src=${ANDROID_SRC:-}
if [ -z "$src" ] && [ -d "$root/android/.git" ]; then
    src="$root/android"
fi
[ -n "$src" ] && [ -d "$src" ] || { echo "No android sources: set ANDROID_SRC" >&2; exit 2; }

out="$work/classes"
gen="$work/gen"
mkdir -p "$out" "$gen"
support="$root/test/journeys/support"

for t in InputLogicSlice RichInputConnection; do
    sed "s|\${SRC}|$src|g" "$support/$t.java.in" > "$gen/$t.java.in"
    java "$support/Slice.java" "$gen/$t.java.in" "$gen/$t.java"
done

released=(
    java/src/org/futo/inputmethod/latin/InputAttributes.java
    java/src/org/futo/inputmethod/latin/utils/InputTypeUtils.java
    java/src/org/futo/inputmethod/latin/inputlogic/CorrectionHistory.java
    java/src/org/futo/inputmethod/latin/inputlogic/SpaceState.java
    common/src/org/futo/inputmethod/latin/common/Constants.java
    common/src/org/futo/inputmethod/latin/common/StringUtils.java
    voiceinput-shared/src/main/java/org/moqui/models/AttemptEmitter.java
    voiceinput-shared/src/main/java/org/moqui/models/ModelStore.java
    voiceinput-shared/src/main/java/org/moqui/models/ModelJob.java
)
kotlin_src=(
    java/src/org/futo/inputmethod/latin/uix/utils/FieldInput.kt
    java/src/org/futo/inputmethod/latin/uix/settings/BadWords.kt
)

javac -nowarn -encoding UTF-8 -d "$out" -cp "$android_jar" $(find "$support/fakes" -name '*.java') "${released[@]/#/$src/}" \
    2> >(grep -v '^Note:' >&2)
kotlinc -cp "$out:$stdlib:$android_jar" -d "$out" "${kotlin_src[@]/#/$src/}"
javac -nowarn -encoding UTF-8 -d "$out" -cp "$out:$stdlib:$android_jar" \
    "$gen/InputLogicSlice.java" "$gen/RichInputConnection.java" \
    "$support/Journey.java" "$support/ModelFixture.java" "$support/Fields.java" \
    "$root/test/telemetry/AttemptEmitterTest.java"

java -Dtelemetry.src="$src" -cp "$out:$stdlib:$android_jar" telemetry.AttemptEmitterTest

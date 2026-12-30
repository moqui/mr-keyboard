#!/usr/bin/env bash
# Score the released typing correction (TypingCorrection.kt, dictionary and prediction model) on real typing.
#   run.sh dump cases.tsv out.dump       ask the native engine for candidates (slow, once for each engine change)
#   run.sh score cases.dump              GATE=1 fails when the result is worse than upstream; LIST=1 shows broken and missed words
#   run.sh features cases.dump out.tsv   evidence for train.py
# Needs a JDK, cmake, a C++ compiler, ./android with its submodules, and the jars that test/run-journeys.sh fetches.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
src=${ANDROID_SRC:-$here/../../android}; src=$(cd "$src" && pwd)
jars=${KOTLIN_JARS:-${XDG_CACHE_HOME:-$HOME/.cache}/mr-keyboard-journeys}
work=${XDG_CACHE_HOME:-$HOME/.cache}/mr-keyboard-typing
java_home=$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")
mkdir -p "$work"
JAVA_HOME=$java_home cmake -S "$here/native" -B "$work/native" -DJD="$src/native/jni" -DCMAKE_BUILD_TYPE=Release > "$work/cmake.log"
cmake --build "$work/native" -j 4 --target latinime_bench > "$work/make.log" 2>&1 || { tail -20 "$work/make.log" >&2; exit 1; }
cp=$(printf '%s:' "$jars"/kotlin*.jar "$jars"/trove4j*.jar "$jars"/annotations*.jar)
latin=$src/java/src/org/futo/inputmethod/latin
rm -rf "$work/classes"; mkdir "$work/classes"
javac -nowarn -d "$work/classes" $(find "$here/native/org" -name '*.java') "$here/Candidates.java"
java -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -cp "$cp$work/classes" -d "$work/classes" \
    "$latin/uix/settings/BadWords.kt" "$latin/xlm/TypingCorrection.kt" "$here/Typing.kt"
java -cp "$cp$work/classes" TypingKt "$work/native/liblatinime_bench.so" "$src/java/res-large/raw" "$@"

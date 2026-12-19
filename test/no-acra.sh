#!/usr/bin/env bash
# Fails if the patched keyboard source links or starts a crash reporter (ACRA).
# Needs the FUTO checkout (./build.sh makes it). Uses a temporary index; the checkout is not changed.
cd "$(dirname "$0")/.." || exit 1
set -eu
android=${1:-android}
patch=$PWD/android.patch
rev=$(cat upstream.rev)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export GIT_INDEX_FILE=$tmp/index
git -C "$android" read-tree "$rev"
git -C "$android" apply --cached "$patch"
found=0
report() { echo "ACRA found: $1"; found=1; }
if hits=$(git -C "$android" grep --cached -n -i -E 'acra' -- '*.gradle' '*.gradle.kts' '*.toml' '*.pro'); then
    report "build configuration"; echo "$hits"
fi
if hits=$(git -C "$android" grep --cached -n -E 'org\.acra|initAcra|ACRA\.' -- '*.kt' '*.java' '*.xml'); then
    report "source"; echo "$hits"
fi
if hits=$(git -C "$android" grep --cached -n -i -E 'mailTo *=|crashreporting\.properties' -- '*.kt' '*.java' '*.gradle'); then
    report "crash mail target or crash reporting properties"; echo "$hits"
fi
[[ $found == 0 ]] || exit 1
echo "No ACRA in dependencies, build config or source."

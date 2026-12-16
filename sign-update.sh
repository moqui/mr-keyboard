#!/usr/bin/env bash
# Sign an update on any authorized builder with a matching keystore.
set -euo pipefail
umask 077
if [[ $# != 3 ]];then
    echo 'Usage: sign-update.sh previous.apk candidate.apk output.apk' >&2
    exit 2
fi
previous=$1
candidate=$2
output=$3
tools=${ANDROID_BUILD_TOOLS:-${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0}
[[ -f $previous && -f $candidate && ! -e $output ]] || { echo "Check input files and use a new output path." >&2; exit 2; }
cert() {
    "$tools/apksigner" verify --print-certs "$1" | awk '/^Signer #[0-9]+ certificate SHA-256 digest:/ {print $NF}'
}
identity() {
    "$tools/aapt" dump badging "$1" | sed -n "s/^package: name='\([^']*\)' versionCode='\([0-9]*\)'.*/\1 \2/p"
}
expected=$(cert "$previous")
[[ $expected =~ ^[0-9a-f]{64}$ ]] || { echo "Expected one trusted signing certificate." >&2; exit 1; }
read -r old_id old_version <<< "$(identity "$previous")"
read -r new_id new_version <<< "$(identity "$candidate")"
[[ -n $old_id && $new_id == "$old_id" && $old_version =~ ^[0-9]+$ && $new_version =~ ^[0-9]+$ && $new_version -gt $old_version ]] ||
    { echo "Expected the same application ID and a higher version code." >&2; exit 1; }
tmp=$(mktemp -d "$(dirname "$output")/.sign.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
"$tools/zipalign" -c -P 16 4 "$candidate"
password_args=()
if [[ -n ${APK_KEY_PASSWORD_FILE:-} && $APK_KEY_PASSWORD_FILE != "${APK_STORE_PASSWORD_FILE:?}" ]];then
    password_args=(--key-pass "file:$APK_KEY_PASSWORD_FILE")
fi
"$tools/apksigner" sign --ks "${APK_KEYSTORE:?}" --ks-key-alias "${APK_KEY_ALIAS:?}" \
    --ks-pass "file:${APK_STORE_PASSWORD_FILE:?}" "${password_args[@]}" \
    --out "$tmp/update.apk" "$candidate"
actual=$(cert "$tmp/update.apk")
[[ $actual == "$expected" ]] || { echo "Signing certificate differs from the previous APK." >&2; exit 1; }
"$tools/zipalign" -c -P 16 4 "$tmp/update.apk"
ln "$tmp/update.apk" "$output"
echo "Verified $new_id update from $old_version to $new_version"

#!/usr/bin/env bash
set -euo pipefail
umask 077
script=$(cd "$(dirname "$0")/.." && pwd)/sign-update.sh
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
export PATH="${ANDROID_BUILD_TOOLS:-${ANDROID_HOME:?}/build-tools/35.0.0}:$PATH"
export APK_KEYSTORE="$tmp/test.p12" APK_STORE_PASSWORD_FILE="$tmp/password" APK_KEY_ALIAS=first
openssl rand -hex 16 >password
for alias in first other;do
    keytool -genkeypair -alias "$alias" -keyalg RSA -keysize 2048 -validity 2 -dname "CN=$alias" \
        -keystore "$APK_KEYSTORE" -storetype PKCS12 -storepass:file "$APK_STORE_PASSWORD_FILE"
done
for version in 1 2 3;do
    id=org.example.signingtest
    if [[ $version == 3 ]];then id=org.example.different;fi
    cat >AndroidManifest.xml <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$id" android:versionCode="$version" android:versionName="1.$version">
    <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35"/>
    <application android:hasCode="false"/>
</manifest>
XML
    aapt package -M AndroidManifest.xml -I "$ANDROID_HOME/platforms/android-35/android.jar" -F "raw$version.apk"
    zipalign -P 16 4 "raw$version.apk" "$version.apk"
done
apksigner sign --ks "$APK_KEYSTORE" --ks-key-alias first --ks-pass "file:$APK_STORE_PASSWORD_FILE" --out first.apk 1.apk
"$script" first.apk 2.apk next.apk
reject() {
    if "$script" "$1" "$2" rejected.apk;then exit 1;fi
    test ! -e rejected.apk
}
reject next.apk 1.apk
reject first.apk 3.apk
APK_KEY_ALIAS=other reject first.apk 2.apk

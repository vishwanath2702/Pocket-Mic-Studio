#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${POCKETMIC_SDK:-$HOME/.cache/pocketmic-android}"
mkdir -p "$SDK" build/classes build/dex build/test
# Pinned Android SDK and compiler; no Gradle dependency.
fetch() {
    local url="$1" file="$2" hash="$3" algo="$4"
    if ! test -f "$file"; then curl -fL --retry 2 "$url" -o "$file.tmp"; mv "$file.tmp" "$file"; fi
    printf '%s  %s\n' "$hash" "$file" | "$algo" -c -
}
fetch https://dl.google.com/android/repository/platform-35_r02.zip "$SDK/platform.zip" 0bb560a90a7a2cbd0dd8348224d518b638fe7949 sha1sum
fetch https://dl.google.com/android/repository/build-tools_r35_linux.zip "$SDK/buildtools.zip" 2cfaa0bbb2336e9ec18ed3ecea84fa2e2af607bc sha1sum
fetch https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.39.0/ecj-3.39.0.jar "$SDK/ecj.jar" 01f5a92ac19bb2b3bf85e295a68f2c73c264369109158b566ce9b490af982948 sha256sum
[[ -f "$SDK/platform/android-35/android.jar" ]] || unzip -q -o "$SDK/platform.zip" -d "$SDK/platform"
[[ -f "$SDK/buildtools/android-15/aapt2" ]] || unzip -q -o "$SDK/buildtools.zip" -d "$SDK/buildtools"
ANDROID="$SDK/platform/android-35/android.jar"
BT="$SDK/buildtools/android-15"
SRC=app/src/main/java/in/pocketmic/app
java -jar "$SDK/ecj.jar" -source 8 -target 8 -proc:none -bootclasspath "$ANDROID:$BT/core-lambda-stubs.jar" -d build/classes "$SRC/"*.java
java -jar "$SDK/ecj.jar" -source 8 -target 8 -proc:none -d build/test "$SRC/Signal.java" "$SRC/FeedbackGuard.java" tests/SignalTest.java tests/FeedbackGuardTest.java
java -cp build/test in.pocketmic.app.SignalTest
java -cp build/test in.pocketmic.app.FeedbackGuardTest
"$BT/aapt2" compile --dir app/src/main/res -o build/resources.zip
"$BT/aapt2" link -I "$ANDROID" --manifest app/src/main/AndroidManifest.xml --version-code 2 --version-name 1.1.0 -o build/base.apk build/resources.zip
"$BT/d8" --min-api 26 --lib "$ANDROID" --output build/dex $(find build/classes -type f -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -u ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
# User-local signing key: preserve it for future updates to the same app.
KEY="${POCKETMIC_KEYSTORE:-$PWD/build/pocketmic-debug.jks}"
if [[ ! -f "$KEY" ]]; then
    keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias pocketmic -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Pocket Mic Local Build" >/dev/null
fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --ks-key-alias pocketmic --out build/Pocket-Mic-v1.1.apk build/aligned.apk
"$BT/apksigner" verify --verbose --print-certs build/Pocket-Mic-v1.1.apk
"$BT/zipalign" -c 4 build/Pocket-Mic-v1.1.apk
"$BT/aapt" dump badging build/Pocket-Mic-v1.1.apk

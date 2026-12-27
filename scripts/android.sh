#!/usr/bin/env bash
# Build the local test app from the same assets as the web frontend.
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:?Point ANDROID_HOME at your Android SDK}"
tools="${TOOLS:-$sdk/build-tools/35.0.0}"
jar="${ANDROID_JAR:-$sdk/platforms/android-35/android.jar}"
out="$(mktemp -d "$PWD/build/android.XXXXXXXX")"
mkdir -p "$out"/{gen,classes,dex,assets} dist
cp -r build/app/. "$out/assets/"
cp shared/model.json "$out/assets/"
"$tools/aapt2" compile --dir android/res -o "$out/res.zip"
"$tools/aapt2" link -o "$out/base.apk" -I "$jar" --manifest android/AndroidManifest.xml -A "$out/assets" --java "$out/gen" "$out/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -bootclasspath "$jar:$tools/core-lambda-stubs.jar" -d "$out/classes" "$out/gen/app/reelpause/R.java" android/src/app/reelpause/*.java
"$tools/d8" --lib "$jar" --min-api 26 --output "$out/dex" "$out/classes/app/reelpause/"*.class
(cd "$out/dex"; zip -q ../base.apk classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
key="${REELPAUSE_TEST_KEY:-build/test.jks}"
if [[ ! -f "$key" ]]; then
 keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 3650 -dname 'CN=ReelPause local test'
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out dist/ReelPause.apk "$out/aligned.apk"
"$tools/apksigner" verify --verbose dist/ReelPause.apk
"$tools/aapt2" dump permissions dist/ReelPause.apk


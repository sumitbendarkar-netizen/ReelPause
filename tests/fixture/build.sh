#!/usr/bin/env bash
# Isolate the test packages from the deliverable. Never ship these builds.
set -eu
dir="$PWD/build/strict-test"
mkdir -p "$dir"/{scripts,shared}
cp scripts/android.sh "$dir/scripts/"
cp shared/model.json "$dir/shared/"
cp -r android "$dir/"
src="$dir/android/src/app/reelpause"
sed -i 's/com.instagram.android/app.scrollbloom.fixture/g;s/"Instagram"/"Sample feed"/g' "$src/Plan.java"
sed -i '/p = Store.load(this);/a\    if(!p.armed()){p.change("mask",1,now()); p.change("night",-1,now()); p.change("morning",-1,now()); p.change("ask",0,now()); p.change("swipes",5,now()); p.activate(now()); Store.save();}' "$src/Home.java"
bash "$dir/scripts/android.sh"
mkdir -p "$dir"/{feedClass,dex}
tools="${TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
jar="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}"
"$tools/aapt2" link -o "$dir/sample.apk" -I "$jar" --manifest tests/fixture/AndroidManifest.xml
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -bootclasspath "$jar" -d "$dir/feedClass" tests/fixture/Feed.java
"$tools/d8" --lib "$jar" --min-api 26 --output "$dir/dex" "$dir/feedClass/app/scrollbloom/fixture/Feed.class"
(cd "$dir/dex"; zip -q ../sample.apk classes.dex)
"$tools/apksigner" sign --ks "$dir/build/test.jks" --ks-pass pass:android --out "$dir/Feed.apk" "$dir/sample.apk"

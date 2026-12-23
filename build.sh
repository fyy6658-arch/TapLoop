#!/usr/bin/env bash
set -eu
B="$ANDROID_HOME/build-tools/35.0.0"
J="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p out/classes
"$B/aapt2" compile --dir res -o out/res.zip
"$B/aapt2" link -I "$J" --manifest AndroidManifest.xml -o out/base.apk out/res.zip
if [[ -n "${ECJ:-}" ]]; then
  java -jar "$ECJ" -8 -proc:none -classpath "$J" -d out/classes src/*.java
else
  javac --release 8 -encoding UTF-8 -classpath "$J" -d out/classes src/*.java
fi
"$B/d8" --min-api 26 --lib "$J" --output out $(find out/classes -name '*.class')
zip -qj out/base.apk out/classes.dex
"$B/zipalign" -f 4 out/base.apk out/aligned.apk
"$B/apksigner" sign --ks "$KEYSTORE" --ks-pass env:STORE_PASS --out TapLoop.apk out/aligned.apk
"$B/apksigner" verify --verbose TapLoop.apk

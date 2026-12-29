#!/bin/bash
# Builds the APK on Ubuntu 24.04 without Android Studio. Needs:
# apt install openjdk-21-jdk-headless android-sdk-platform-23 aapt dalvik-exchange apksigner zipalign
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/classes
javac -nowarn -source 8 -target 8 -bootclasspath $JAR -d build/classes $(find app/src/main/java -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
sed 's/<manifest /<manifest package="com.nahueltaibo.pianoteacher.poc" /' app/src/main/AndroidManifest.xml > build/AndroidManifest.xml
aapt package -f -M build/AndroidManifest.xml -I $JAR -0 arsc \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "${VERSION:-4}" --version-name "0.${VERSION:-4}" -F build/raw.apk
(cd build && aapt add raw.apk classes.dex >/dev/null)
zipalign -f 4 build/raw.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug" 2>/dev/null
apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out piano-poc.apk build/aligned.apk
apksigner verify --verbose piano-poc.apk | head -4

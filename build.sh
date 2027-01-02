#!/bin/bash
# Builds Material One without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs: a JDK 17+, ANDROID_HOME with platforms/android-37.0 and build-tools/37.0.0.
set -e
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:?set ANDROID_HOME}; BT=$SDK/build-tools/37.0.0; JAR=$SDK/platforms/android-37.0/android.jar
rm -rf build && mkdir -p build/{gen,classes,dex}
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -A assets -0 ttf -o build/base.apk build/res.zip
javac -nowarn -Xlint:none -source 17 -target 17 -encoding UTF-8 -cp "$JAR:libs/api-82.jar" -d build/classes $(find src build/gen -name '*.java')
$BT/d8 --release --min-api 34 --lib "$JAR" --classpath libs/api-82.jar --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk && (cd build/dex && zip -qj ../unsigned.apk classes.dex)
$BT/zipalign -f -P 16 4 build/unsigned.apk build/aligned.apk
[ -f keystore.jks ] || keytool -genkeypair -keystore keystore.jks -storepass materialone -alias mod -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Material One" 2>/dev/null
$BT/apksigner sign --ks keystore.jks --ks-pass pass:materialone --out MaterialOne.apk build/aligned.apk
$BT/apksigner verify MaterialOne.apk && ls -la MaterialOne.apk

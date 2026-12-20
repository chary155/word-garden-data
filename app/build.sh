#!/usr/bin/env bash
# Builds app/release/saebom-word-garden.apk with the Android SDK that GitHub's runner already has.
# It signs with a fresh throwaway key each time, so no signing key is ever kept in the repository.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAR="$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)/android.jar"
echo "build-tools: $BT"; echo "android.jar: $JAR"
rm -rf build && mkdir -p build/classes build/dex build/assets release
cp web/app.html build/assets/app.html
VC="${GITHUB_RUN_NUMBER:-1}"
"$BT/aapt2" compile --dir android/res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest android/AndroidManifest.xml -A build/assets build/res.zip \
  --min-sdk-version 21 --target-sdk-version 29 --version-code "$VC" --version-name "1.$VC"
javac -source 1.8 -target 1.8 -encoding UTF-8 -nowarn -cp "$JAR" -d build/classes $(find android/src -name '*.java')
"$BT/d8" --release --min-api 21 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q -j ../base.apk classes.dex)
"$BT/zipalign" -p -f 4 build/base.apk build/aligned.apk
# A throwaway signing key made inside the build machine and deleted right after; nothing secret is stored anywhere.
KS_PASS="$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 20)"; export KS_PASS
keytool -genkeypair -keystore build/key.p12 -storetype PKCS12 -alias garden -keyalg RSA -keysize 2048 -validity 36500 \
  -storepass "$KS_PASS" -keypass "$KS_PASS" -dname "CN=Saebom Word Garden" >/dev/null 2>&1
"$BT/apksigner" sign --ks build/key.p12 --ks-type PKCS12 --ks-pass env:KS_PASS --key-pass env:KS_PASS --out release/saebom-word-garden.apk build/aligned.apk
rm -f build/key.p12
"$BT/apksigner" verify --print-certs release/saebom-word-garden.apk | head -3
grep -o 'name="app-version" content="[^"]*"' web/app.html | head -1 > release/version.txt
ls -la release

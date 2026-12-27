#!/usr/bin/env bash
# Build out/AsheronTV.apk with the plain Android tools (no Gradle).
set -euo pipefail
cd "$(dirname "$(realpath "$0")")"
sdk=${ANDROID_SDK:-$HOME/.local/lib/android-sdk}; tools=$sdk/build-tools/current; jar=$sdk/platforms/android-31/android.jar
version=$(cat VERSION); code=$(date +%s); code=$((code / 60))
rm -rf work; mkdir -p work/{gen,classes,dex} out keys
"$tools/aapt2" compile --dir res -o work/res.zip
"$tools/aapt2" link -I "$jar" --manifest AndroidManifest.xml --java work/gen --min-sdk-version 28 --target-sdk-version 31 \
    --version-code "$code" --version-name "$version" -o work/base.apk work/res.zip
javac -nowarn --release 11 -cp "$jar" -d work/classes $(find src work/gen -name '*.java')
"$tools/d8" --release --min-api 28 --lib "$jar" --output work/dex $(find work/classes -name '*.class')
(cd work/dex && python3 -c "import zipfile; zipfile.ZipFile('../base.apk','a',zipfile.ZIP_DEFLATED).write('classes.dex')")
"$tools/zipalign" -f 4 work/base.apk work/aligned.apk
# Android only accepts an update signed with the same key: keep keys/ safe.
if [[ ! -f keys/release.p12 ]]; then
    (umask 077; head -c 24 /dev/urandom | base64 | tr -d '/+=\n' > keys/password
    keytool -genkeypair -storetype PKCS12 -keystore keys/release.p12 -alias home -keyalg RSA -keysize 3072 -validity 10950 \
        -dname "CN=AsheronTV" -storepass:file keys/password)
fi
"$tools/apksigner" sign --ks keys/release.p12 --ks-pass file:keys/password --out out/AsheronTV.apk work/aligned.apk
"$tools/apksigner" verify out/AsheronTV.apk
ls -lh out/AsheronTV.apk

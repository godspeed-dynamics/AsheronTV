#!/usr/bin/env bash
# Builds and packs what goes into a GitHub release: out/AsheronTV.apk and out/AsheronTV-<version>-installer.zip
set -euo pipefail
cd "$(dirname "$(realpath "$0")")"; v=$(cat VERSION); name=AsheronTV-$v-installer
./build.sh; rm -rf "work/$name" "out/$name.zip"; mkdir -p "work/$name"
cp installer/on-tv.sh installer/install.sh out/AsheronTV.apk OFL-ChakraPetch.txt "work/$name/"
sed 's/$/\r/' installer/install.bat > "work/$name/install.bat"; sed 's/$/\r/' installer/HOW-TO-INSTALL.txt > "work/$name/HOW-TO-INSTALL.txt"      # Windows line ends
chmod +x "work/$name/install.sh"; (cd work && zip -q -r "../out/$name.zip" "$name"); (cd out && sha256sum AsheronTV.apk "$name.zip" > SHA256SUMS.txt); ls -l "out/$name.zip"

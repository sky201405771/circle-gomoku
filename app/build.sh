#!/bin/bash
set -e
cd "$(dirname "$0")"
ROOT=$(pwd)
A=/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1d4e-471d14996000
BT=$A/tools/android-14
AJAR=/tmp/p33/android-13/android.jar

rm -rf out build
mkdir -p out build/classes build/dex

echo "== javac =="
find src -name "*.java" > build/sources.txt
javac -source 8 -target 8 -classpath "$AJAR" -encoding UTF-8 \
      -Xlint:-options -d build/classes @build/sources.txt

echo "== d8 =="
find build/classes -name "*.class" > build/classlist.txt
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 23 \
     --lib "$AJAR" --output build/dex @build/classlist.txt

echo "== aapt2 =="
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$AJAR" --manifest AndroidManifest.xml \
     -A assets -R build/res.zip --auto-add-overlay --no-version-vectors

echo "== package =="
python3 - <<'PY'
import zipfile, shutil, os
base = "build/base.apk"
out = "build/unsigned.apk"
src = zipfile.ZipFile(base)
dst = zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED)
for it in src.infolist():
    data = src.read(it.filename)
    ct = it.compress_type
    if it.filename == "resources.arsc" or it.filename.endswith(".png"):
        ct = zipfile.ZIP_STORED
    dst.writestr(it.filename, data, compress_type=ct)
dst.write("build/dex/classes.dex", "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
dst.close()
print("unsigned:", os.path.getsize(out))
PY

echo "== zipalign =="
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

echo "== sign =="
"$BT/apksigner" sign --ks "$A/gomoku-release.jks" --ks-key-alias gomoku \
    --ks-pass pass:qiyi2026 --key-pass pass:qiyi2026 \
    --v1-signing-enabled true --v2-signing-enabled true \
    --out "$ROOT/../signed-native.apk" build/aligned.apk

echo "== verify =="
"$BT/aapt" dump badging "$ROOT/../signed-native.apk" | head -8
"$BT/apksigner" verify --print-certs "$ROOT/../signed-native.apk" | head -4
ls -l "$ROOT/../signed-native.apk"

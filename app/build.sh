#!/bin/bash
# 棋弈 · 原生版构建脚本
#
# 环境要求：
#   JDK 8+、Python 3、Android SDK（build-tools 34.x + 任一 platform 的 android.jar）
#
# 环境变量：
#   ANDROID_HOME      Android SDK 根目录（默认 ~/Android/Sdk 或 $ANDROID_SDK_ROOT）
#   ANDROID_JAR       android.jar 全路径（可选，默认在 $ANDROID_HOME/platforms 下自动找）
#   KS_FILE           keystore 路径（可选，不给则只产出未签名 APK）
#   KS_ALIAS          key alias（默认 gomoku）
#   KS_PASS           keystore 密码
#   KEY_PASS          key 密码（不给则同 KS_PASS）
#
# 用法：
#   ./build.sh                       # 产出 build/aligned.apk
#   KS_FILE=~/my.jks KS_PASS=xxx ./build.sh   # 顺带签名，产出 signed.apk

set -e
cd "$(dirname "$0")"
ROOT=$(pwd)

# ---------- 找 Android SDK ----------
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
if [ ! -d "$SDK" ]; then
    echo "找不到 Android SDK，请设置 ANDROID_HOME" >&2
    exit 1
fi

BT=$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)
if [ -z "$BT" ]; then
    echo "找不到 build-tools，请先安装（sdkmanager 'build-tools;34.0.0'）" >&2
    exit 1
fi

if [ -z "$ANDROID_JAR" ]; then
    ANDROID_JAR=$(ls "$SDK"/platforms/*/android.jar 2>/dev/null | sort -V | tail -1)
fi
if [ -z "$ANDROID_JAR" ] || [ ! -f "$ANDROID_JAR" ]; then
    echo "找不到 android.jar，请设置 ANDROID_JAR 或安装任一 platform" >&2
    exit 1
fi

D8=$(ls "$BT"/lib/d8.jar 2>/dev/null | head -1)

echo "SDK     : $SDK"
echo "tools   : $BT"
echo "android : $ANDROID_JAR"

rm -rf out build
mkdir -p out build/classes build/dex

echo "== javac =="
find src -name "*.java" > build/sources.txt
javac -source 8 -target 8 -classpath "$ANDROID_JAR" -encoding UTF-8 \
      -Xlint:-options -d build/classes @build/sources.txt

echo "== d8 =="
find build/classes -name "*.class" > build/classlist.txt
java -cp "$D8" com.android.tools.r8.D8 --release --min-api 23 \
     --lib "$ANDROID_JAR" --output build/dex @build/classlist.txt

echo "== aapt2 =="
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
     -A assets -R build/res.zip --auto-add-overlay --no-version-vectors

echo "== package =="
python3 - <<'PY'
import zipfile, os
src = zipfile.ZipFile("build/base.apk")
dst = zipfile.ZipFile("build/unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for it in src.infolist():
    data = src.read(it.filename)
    ct = it.compress_type
    # resources.arsc 与 png 必须 STORED，否则部分系统解析失败
    if it.filename == "resources.arsc" or it.filename.endswith(".png"):
        ct = zipfile.ZIP_STORED
    dst.writestr(it.filename, data, compress_type=ct)
dst.write("build/dex/classes.dex", "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
dst.close()
print("unsigned:", os.path.getsize("build/unsigned.apk"))
PY

echo "== zipalign =="
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
cp build/aligned.apk ./unsigned.apk
echo "产出: $ROOT/unsigned.apk"

# ---------- 可选签名 ----------
if [ -n "$KS_FILE" ]; then
    ALIAS="${KS_ALIAS:-gomoku}"
    KEY_PASS="${KEY_PASS:-$KS_PASS}"
    # apksigner 的 env: 前缀是从进程环境读，所以必须先 export（避免密码出现在命令行里）
    export KS_PASS KEY_PASS
    echo "== sign =="
    "$BT/apksigner" sign --ks "$KS_FILE" --ks-key-alias "$ALIAS" \
        --ks-pass env:KS_PASS --key-pass env:KEY_PASS \
        --v1-signing-enabled true --v2-signing-enabled true \
        --out ./signed.apk build/aligned.apk
    echo "产出: $ROOT/signed.apk"
    "$BT/apksigner" verify --print-certs ./signed.apk | head -4
else
    echo "== 跳过签名（未设置 KS_FILE）=="
fi

#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd -- "$(dirname -- "$0")" && pwd)"
SDK_JAR="${ANDROID_JAR:-$ROOT/sdk/android.jar}"
BUILD="$ROOT/build"
KEYSTORE="$BUILD/debug.keystore"
OUT_APK="$ROOT/arr3sx_kernel_manager.apk"

if [ ! -f "$SDK_JAR" ]; then
    echo "android.jar not found at $SDK_JAR" >&2
    echo "Set ANDROID_JAR=/path/to/android.jar or download API 33 android.jar into sdk/android.jar" >&2
    exit 1
fi

rm -rf "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" \
       "$BUILD/unaligned.apk" "$BUILD/aligned.apk"
mkdir -p "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "[1/5] Compiling resources with aapt2..."
aapt2 compile --dir "$ROOT/res" -o "$BUILD/res/compiled.zip"
aapt2 link \
    -o "$BUILD/unaligned.apk" \
    -I "$SDK_JAR" \
    --manifest "$ROOT/AndroidManifest.xml" \
    --java "$BUILD/gen" \
    "$BUILD/res/compiled.zip"

echo "[2/5] Compiling Java sources..."
SRC_FILES=()
while IFS= read -r -d '' src; do
    SRC_FILES+=("$src")
done < <(find "$ROOT/src" -name '*.java' -print0)
javac --release 17 \
    -classpath "$SDK_JAR" \
    -d "$BUILD/classes" \
    "$BUILD/gen/com/arr3sx/kernelmanager/R.java" \
    "${SRC_FILES[@]}"

echo "[3/5] Converting bytecode to DEX with d8..."
d8 --min-api 28 \
    --lib "$SDK_JAR" \
    --output "$BUILD/dex" \
    $(find "$BUILD/classes" -name "*.class")

echo "[4/5] Packaging DEX & aligning APK..."
(cd "$BUILD/dex" && zip -q "$BUILD/unaligned.apk" classes.dex)
zipalign -f -p 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"

echo "[5/5] Signing APK..."
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass android -keypass android \
        -alias arr3sx \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=arr3sx,OU=Kernel,O=arr3sx,L=Unknown,S=Unknown,C=US" >/dev/null 2>&1
fi
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias arr3sx \
    --out "$OUT_APK" \
    "$BUILD/aligned.apk"

echo "Built APK: $OUT_APK ($(du -h "$OUT_APK" | cut -f1))"

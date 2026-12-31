#!/usr/bin/env bash
set -euo pipefail

PROJ="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BT="${ANDROID_BUILD_TOOLS:-/opt/android-sdk/build-tools/35.0.0}"
AJAR="${ANDROID_JAR:-/opt/android-sdk/platforms/android-35/android.jar}"
KS="${DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
VER="$(grep -o 'android:versionName="[^"]*"' "$PROJ/AndroidManifest.xml" | cut -d'"' -f2)"
OUT="$PROJ/build"

rm -rf "$OUT"
mkdir -p "$OUT/compiled" "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir "$PROJ/res" -o "$OUT/compiled/res.zip"
"$BT/aapt2" link -I "$AJAR" --manifest "$PROJ/AndroidManifest.xml" \
  --java "$OUT/gen" -A "$PROJ/assets" -o "$OUT/unsigned.apk" \
  "$OUT/compiled/res.zip" --auto-add-overlay

javac --release 17 -cp "$AJAR" -d "$OUT/classes" $(find "$OUT/gen" "$PROJ/src" -name '*.java')
"$BT/d8" --lib "$AJAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

cp "$OUT/unsigned.apk" "$OUT/withdex.apk"
(cd "$OUT/dex" && zip -u "$OUT/withdex.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/withdex.apk" "$OUT/aligned.apk"

"$BT/apksigner" sign \
  --ks "$KS" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out "$PROJ/SuperKeyboard-v${VER}.apk" \
  "$OUT/aligned.apk"

"$BT/apksigner" verify --verbose "$PROJ/SuperKeyboard-v${VER}.apk" | head -n 6
ls -lh "$PROJ/SuperKeyboard-v${VER}.apk"

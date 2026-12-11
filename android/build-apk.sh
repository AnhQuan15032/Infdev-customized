#!/usr/bin/env bash
# Build a signed Android APK for Minecraft Infdev (godmode build).
#   - compiles the LWJGL/AWT/audio shims against android.jar
#   - links the game (linkcheck gate) against android.jar
#   - d8-dexes: runtime dex (shims) + game dex (game jar + glue)
#   - packages assets/game.jar + assets/game-classes.dex, builds, aligns,
#     signs with a debug key
# Output: build/android/infdev-godmode.apk
set -euo pipefail

trap 'rc=$?; echo "::error title=build-apk failed::${BASH_SOURCE[0]}:${LINENO} exit=${rc} cmd=${BASH_COMMAND}"; exit $rc' ERR

run_logged() {
    local log="$1"
    shift
    if ! "$@" >"$log" 2>&1; then
        echo "::error title=$(basename "$1") failed (head)::$(head -c 1200 "$log" | tr '\n' '|')"
        echo "::error title=$(basename "$1") failed (tail)::$(tail -c 1800 "$log" | tr '\n' '|')"
        cat "$log"
        exit 1
    fi
    cat "$log"
}

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p build/android

# ---------------------------------------------------------------------------
# 1. Android SDK bits
# ---------------------------------------------------------------------------
ANDROID_HOME="${ANDROID_HOME:-/usr/local/lib/android/sdk}"
export ANDROID_HOME
if [ ! -d "$ANDROID_HOME" ]; then
    for d in "$HOME/Android/Sdk" "$HOME/android-sdk" /opt/android-sdk; do
        if [ -d "$d" ]; then ANDROID_HOME="$d"; break; fi
    done
fi

find_sdk_tool() {
    find "$ANDROID_HOME" -type f -name "$1" 2>/dev/null | sort | tail -1
}

AJ="$(ls "$ANDROID_HOME"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)"
if [ -z "${AJ:-}" ]; then
    echo "== no android.jar found; installing platform =="
    SDKMANAGER="$(find_sdk_tool sdkmanager || true)"
    if [ -n "$SDKMANAGER" ]; then
        yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --licenses >/dev/null 2>&1 || true
    fi
    if [ -z "$SDKMANAGER" ]; then
        echo "== sdkmanager missing; downloading commandline tools =="
        CLT="$HOME/android-cmdline-tools"
        mkdir -p "$CLT"
        if [ ! -f "$CLT/cmdline-tools/latest/bin/sdkmanager" ]; then
            curl -fsSL -o /tmp/clt.zip \
                https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
            unzip -q -o /tmp/clt.zip -d "$CLT"
            mkdir -p "$CLT/cmdline-tools"
            rm -rf "$CLT/cmdline-tools/latest"
            mv "$CLT/cmdline-tools" "$CLT/latest-tmp" 2>/dev/null || true
            # zip extracts to cmdline-tools/
            if [ -d "$CLT/latest-tmp/cmdline-tools" ]; then
                mv "$CLT/latest-tmp/cmdline-tools" "$CLT/cmdline-tools/latest"
                rm -rf "$CLT/latest-tmp"
            fi
        fi
        SDKMANAGER="$CLT/cmdline-tools/latest/bin/sdkmanager"
    fi
    yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --install "platforms;android-34" \
        || yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --install "platforms;android-33"
    AJ="$(ls "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)"
fi
echo "== android.jar: $AJ"

AAPT2="$(find_sdk_tool aapt2 || true)"
ZIPALIGN="$(find_sdk_tool zipalign || true)"
APKSIGNER="$(find_sdk_tool apksigner || true)"
D8="$(find_sdk_tool d8 || true)"
if [ -z "${AAPT2:-}" ] || [ -z "${ZIPALIGN:-}" ] || [ -z "${APKSIGNER:-}" ]; then
    echo "== build-tools missing; installing =="
    SDKMANAGER="$(find_sdk_tool sdkmanager)"
    yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --licenses >/dev/null 2>&1 || true
    yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --install "build-tools;34.0.0" \
        || yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --install "build-tools;33.0.2"
    AAPT2="$(find_sdk_tool aapt2)"
    ZIPALIGN="$(find_sdk_tool zipalign)"
    APKSIGNER="$(find_sdk_tool apksigner)"
    D8="$(find_sdk_tool d8 || true)"
fi
if [ -z "${D8:-}" ]; then
    D8="d8"
fi
echo "== d8: $D8"
echo "== aapt2: $AAPT2"

GAME_JAR="${GAME_JAR:-$ROOT/inf-20100630-1835.jar}"
[ -f "$GAME_JAR" ] || { echo "game jar missing: $GAME_JAR"; exit 1; }
echo "== game jar: $GAME_JAR"

# ---------------------------------------------------------------------------
# 2. Compile shims
#    - java.*/javax.* live in package space owned by the platform's
#      java.desktop module on the build JDK -> compile with --patch-module
#    - org.lwjgl / infdev.android compile as normal classpath code
# ---------------------------------------------------------------------------
OUT_JDK="$ROOT/build/android/out-jdk"
OUT="$ROOT/build/android/out"
rm -rf "$OUT_JDK" "$OUT"
mkdir -p "$OUT_JDK" "$OUT"

find android/shim-jdk/src -name '*.java' > build/android/jdk-sources.txt
echo "== compiling java.*/javax.* shims ($(wc -l < build/android/jdk-sources.txt) files)"
run_logged build/android/javac-jdk.log \
    javac -g -nowarn \
    --patch-module java.desktop=android/shim-jdk/src \
    --add-reads java.desktop=ALL-UNNAMED \
    -cp "$AJ" \
    -d "$OUT_JDK" @build/android/jdk-sources.txt

find android/shim/src -name '*.java' > build/android/shim-sources.txt
echo "== compiling org.lwjgl/infdev.android shims ($(wc -l < build/android/shim-sources.txt) files)"
run_logged build/android/javac-shim.log \
    javac -g -nowarn -cp "$AJ" -d "$OUT" @build/android/shim-sources.txt

# ---------------------------------------------------------------------------
# 3. Compile Android glue (extends aw from the game jar)
# ---------------------------------------------------------------------------
OUT_GLUE="$ROOT/build/android/glue"
rm -rf "$OUT_GLUE"
mkdir -p "$OUT_GLUE"
echo "== compiling game glue"
run_logged build/android/javac-glue.log \
    javac -g -nowarn -source 8 -target 8 -cp "$GAME_JAR:$OUT:$AJ" \
    -d "$OUT_GLUE" android/game/src/*.java

# ---------------------------------------------------------------------------
# 4. linkcheck gate: game + shims + glue vs real android.jar
# ---------------------------------------------------------------------------
echo "== linkcheck"
run_logged build/android/linkcheck.log \
    python3 android/tools/linkcheck.py \
    --game "$GAME_JAR" \
    --shims "$OUT:$OUT_JDK" \
    --glue "$OUT_GLUE" \
    --android "$AJ" \
    --allow android/allowlist-ci.txt

# ---------------------------------------------------------------------------
# 5. dex
# ---------------------------------------------------------------------------
DEX_APK="$ROOT/build/android/dex-apk"
DEX_GAME="$ROOT/build/android/dex-game"
rm -rf "$DEX_APK" "$DEX_GAME"
mkdir -p "$DEX_APK" "$DEX_GAME"
echo "== d8: runtime dex"
find "$OUT" "$OUT_JDK" -name '*.class' > build/android/apk-classes.txt
run_logged build/android/d8-apk.log \
    "$D8" --release --min-api 21 --lib "$AJ" --output "$DEX_APK" \
    $(cat build/android/apk-classes.txt)
echo "== d8: game dex"
find "$OUT_GLUE" -name '*.class' > build/android/glue-classes.txt
ls -la "$OUT/infdev/android/CrashLog.class"
# CrashLog lives in the runtime dex; include it here too so d8 can
# resolve glue->CrashLog refs (parent-first delegation picks the
# runtime copy at load time)
run_logged build/android/d8-game.log \
    "$D8" --release --min-api 21 --lib "$AJ" \
    --output "$DEX_GAME" \
    "$GAME_JAR" "$OUT"/infdev/android/CrashLog*.class \
    $(cat build/android/glue-classes.txt)

# ---------------------------------------------------------------------------
# 6. package + align + sign
# ---------------------------------------------------------------------------
STAGE="$ROOT/build/android/stage"
rm -rf "$STAGE"
mkdir -p "$STAGE/assets"
cp "$GAME_JAR" "$STAGE/assets/game.jar"
cp "$DEX_GAME/classes.dex" "$STAGE/assets/game-classes.dex"

echo "== aapt2 link"
run_logged build/android/aapt2.log \
    "$AAPT2" link \
    --manifest android/app/AndroidManifest.xml \
    -I "$AJ" \
    -A "$STAGE/assets" \
    -o "$ROOT/build/android/base.apk" \
    --min-sdk-version 21 --target-sdk-version 28 \
    --version-code 1 --version-name 1.0-godmode

echo "== add classes.dex"
(cd "$DEX_APK" && zip -X -q "$ROOT/build/android/base.apk" classes.dex)

echo "== zipalign"
run_logged build/android/zipalign.log \
    "$ZIPALIGN" -f 4 "$ROOT/build/android/base.apk" \
    "$ROOT/build/android/aligned.apk"

KEYSTORE="$ROOT/build/android/debug.jks"
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -keystore "$KEYSTORE" \
        -storepass android -keypass android \
        -alias androiddebugkey \
        -dname "CN=Android Debug,O=Android,C=US" \
        -keyalg RSA -keysize 2048 -validity 10000 >/dev/null 2>&1
fi

echo "== apksigner"
run_logged build/android/apksigner.log \
    "$APKSIGNER" sign \
    --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
    --out "$ROOT/build/android/infdev-godmode.apk" \
    "$ROOT/build/android/aligned.apk"
run_logged build/android/apksigner-verify.log \
    "$APKSIGNER" verify "$ROOT/build/android/infdev-godmode.apk"

echo "== APK built:"
ls -la "$ROOT/build/android/infdev-godmode.apk"

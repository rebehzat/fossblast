#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to the location of your Android SDK}"
bt="$ANDROID_HOME/build-tools/${BUILD_TOOLS:-35.0.1}"
jarfile="$ANDROID_HOME/platforms/android-35/android.jar"
export PATH="$bt:$PATH"
mode="${1:-apk}"
pkg="io/github/rebehzat/fossblast"
if [[ $mode == test ]]; then
    python3 scripts/test_tones.py
    python3 scripts/test_beat.py
    mkdir -p build/unit
    javac --release 8 -encoding UTF-8 -d build/unit "src/$pkg/"{Game,Pieces,HyperDealer,PrideSweep}.java "test/$pkg/"*.java
    java -ea -cp build/unit io.github.rebehzat.fossblast.PiecesTest
    java -ea -cp build/unit io.github.rebehzat.fossblast.GameTest
    java -ea -cp build/unit io.github.rebehzat.fossblast.HyperTest
    java -ea -cp build/unit io.github.rebehzat.fossblast.PrideSweepTest
    exit
fi
[[ $mode == apk || $mode == integration ]] || { echo "Use ./build.sh [apk|test|integration]"; exit 1; }
d=build/$mode
rm -rf "$d"
mkdir -p "$d"/{gen,classes,dex}
if [[ $mode == apk ]]; then
    python3 scripts/tones.py "$d/res/raw"
    python3 scripts/beat.py "$d/res/raw/beat.pcm"
    aapt2 compile --dir res -o "$d/art.zip"
    aapt2 compile --dir "$d/res" -o "$d/audio.zip"
    aapt2 link -I "$jarfile" --manifest AndroidManifest.xml --java "$d/gen" \
      -0 wav -0 pcm -o "$d/base.apk" "$d/art.zip" "$d/audio.zip"
    source_dir=src
    out=build/FOSSBlast.apk
    classpath="$jarfile"
    extra=()
else
    [[ -d build/apk/classes ]] || ./build.sh
    aapt2 link -I "$jarfile" --manifest integration/AndroidManifest.xml -o "$d/base.apk"
    source_dir=integration
    out=build/Tests.apk
    classpath="$jarfile:build/apk/classes"
    extra=(--classpath build/apk/classes)
fi
find "$source_dir" "$d/gen" -name '*.java' -print | sort > "$d/sources"
javac -encoding UTF-8 --release 8 -classpath "$classpath" \
    -d "$d/classes" @"$d/sources"
jar cf "$d/code.jar" -C "$d/classes" .
d8 --min-api 26 --lib "$jarfile" "${extra[@]}" --output "$d/dex" "$d/code.jar"
jar u0f "$d/base.apk" -C "$d/dex" classes.dex
zipalign -f -P 16 4 "$d/base.apk" "$d/aligned.apk"
# New local test identity per workspace. Never include a signing key in a distribution.
key=build/local-test.p12
passfile=build/local-test.pass
if [[ ! -f $key ]]; then
    (umask 077
     python3 -c 'import secrets; print(secrets.token_hex(24))' > "$passfile"
     keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass:file "$passfile" \
       -alias fosstest -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=FOSSBlast Local Test")
fi
apksigner sign --ks "$key" --ks-pass "file:$passfile" --v4-signing-enabled false --out "$out" "$d/aligned.apk"
apksigner verify --verbose "$out"
zipalign -c -P 16 4 "$out"
echo "Built $out"

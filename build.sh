#!/usr/bin/env bash
# Build MuseQ.apk tanpa Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Butuh: JDK 17 (JAVA_HOME) dan Android SDK (ANDROID_HOME / ANDROID_SDK_ROOT)
# dengan platform android-34 dan build-tools 34.x.
set -euo pipefail
cd "$(dirname "$0")"

JAVA_HOME="${JAVA_HOME:-}"
if [ -n "$JAVA_HOME" ]; then
  JAVAC="$JAVA_HOME/bin/javac"; JAVA="$JAVA_HOME/bin/java"; KEYTOOL="$JAVA_HOME/bin/keytool"
  export PATH="$JAVA_HOME/bin:$PATH"  # d8/apksigner adalah skrip yang memanggil `java`
else
  JAVAC="$(command -v javac)"; JAVA="$(command -v java)"; KEYTOOL="$(command -v keytool)"
fi

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then echo "ERROR: set ANDROID_HOME atau ANDROID_SDK_ROOT" >&2; exit 1; fi

# Pilih build-tools terbaru yang tersedia (utamakan 34.0.0)
BT=""
for d in "$SDK/build-tools/34.0.0" $(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -Vr); do
  if [ -x "$d/aapt2" ]; then BT="$d"; break; fi
done
[ -n "$BT" ] || { echo "ERROR: build-tools tidak ditemukan di $SDK" >&2; exit 1; }

PLATFORM=""
for d in "$SDK/platforms/android-34" $(ls -d "$SDK"/platforms/android-* 2>/dev/null | sort -Vr); do
  if [ -f "$d/android.jar" ]; then PLATFORM="$d"; break; fi
done
[ -n "$PLATFORM" ] || { echo "ERROR: platform android tidak ditemukan di $SDK" >&2; exit 1; }
ANDROID_JAR="$PLATFORM/android.jar"
echo "JAVA: $("$JAVA" -version 2>&1 | head -1)"
echo "Build-tools: $BT"
echo "Platform: $PLATFORM"

# 0) Ikon launcher: buat bila belum ada (PNG biner tidak ikut di repo,
#    jadi build dari checkout bersih tetap bisa jalan). Python stdlib saja.
if [ ! -f app/src/main/res/mipmap-xxxhdpi/ic_launcher.png ]; then
  echo "Membuat ikon launcher..."
  python3 - <<'PYEOF'
import math, os, struct, zlib
def png(path, size):
    rows = []
    c = size / 2.0
    for y in range(size):
        row = bytearray()
        for x in range(size):
            dx, dy = x - c, y - c
            d = math.hypot(dx, dy)
            # latar gelap membulat
            r, g, b, a = 10, 14, 26, 255
            if d > c - 1:
                a = 0
            # cincin Q (cyan -> violet menurut sudut)
            if abs(d - size * 0.30) < size * 0.055:
                t = (math.atan2(dy, dx) + math.pi) / (2 * math.pi)
                r = int(34 + (167 - 34) * t); g = int(211 + (139 - 211) * t); b = int(238 + (250 - 238) * t)
            # ekor Q
            if dx > size * 0.08 and dy > size * 0.08 and abs(dx - dy) < size * 0.05 and d < size * 0.42:
                r, g, b = 167, 139, 250
            # titik status hijau
            if math.hypot(x - size * 0.72, y - size * 0.28) < size * 0.07:
                r, g, b = 52, 211, 153
            row += bytes((r, g, b, a))
        rows.append(b"\x00" + bytes(row))
    raw = b"".join(rows)
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)
    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))
for dens, size in [("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)]:
    png(f"app/src/main/res/mipmap-{dens}/ic_launcher.png", size)
print("Ikon dibuat.")
PYEOF
fi

OUT="${BUILD_OUTPUT:-$PWD/MuseQ.apk}"
WORK="$PWD/build"
rm -rf "$WORK"
mkdir -p "$WORK/compiled" "$WORK/classes" "$WORK/dex"

# 1) Kompilasi resource
"$BT/aapt2" compile --dir app/src/main/res -o "$WORK/compiled/res.zip"

# 2) Link manifest + resource -> APK dasar (belum ada dex)
"$BT/aapt2" link \
  -o "$WORK/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  "$WORK/compiled/res.zip"

# 3) Kompilasi Java
find app/src/main/java -name '*.java' > "$WORK/sources.txt"
"$JAVAC" -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$ANDROID_JAR" \
  -d "$WORK/classes" @"$WORK/sources.txt" 2>/dev/null || \
"$JAVAC" --release 8 -encoding UTF-8 \
  -cp "$ANDROID_JAR" \
  -d "$WORK/classes" @"$WORK/sources.txt"

# 4) Dex
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class')

# 5) Masukkan classes.dex ke APK
cp "$WORK/base.apk" "$WORK/unsigned.apk"
(cd "$WORK/dex" && zip -q "$WORK/unsigned.apk" classes.dex)

# 6) Zipalign
"$BT/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"

# 7) Keystore debug (dibuat bila belum ada; JANGAN commit keystore)
KS="${KEYSTORE:-$PWD/debug.keystore}"
KS_PASS="${KEYSTORE_PASSWORD:-android}"
if [ ! -f "$KS" ]; then
  echo "Membuat keystore debug: $KS"
  "$KEYTOOL" -genkeypair -v -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias museq-debug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MuseQ Debug, O=Adek, C=ID" >/dev/null
fi

# 8) Tanda tangan + verifikasi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "$OUT" "$WORK/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT"
echo "APK jadi: $OUT"
ls -lh "$OUT"

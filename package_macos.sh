#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

DEST="build/macos"
ARCH=""
APP_VERSION="1.0.0"
DMG_OUT=""
FORCE=0

while [[ $# -gt 0 ]]; do
    case "$1" in
        --dest)
            DEST="$2"
            shift 2
            ;;
        --arch)
            ARCH="$2"
            shift 2
            ;;
        --version)
            APP_VERSION="$2"
            shift 2
            ;;
        --dmg)
            DMG_OUT="$2"
            shift 2
            ;;
        --force)
            FORCE=1
            shift
            ;;
        *)
            echo "Unknown argument: $1" >&2
            exit 1
            ;;
    esac
done

if [[ -z "$ARCH" ]]; then
    UNAME_ARCH="$(uname -m)"
    case "$UNAME_ARCH" in
        arm64|aarch64) ARCH="arm64" ;;
        x86_64|amd64) ARCH="x64" ;;
        *)
            echo "Unsupported architecture: $UNAME_ARCH" >&2
            exit 1
            ;;
    esac
fi

if [[ "$ARCH" != "arm64" && "$ARCH" != "x64" ]]; then
    echo "Invalid --arch value: $ARCH (expected arm64 or x64)" >&2
    exit 1
fi

if [[ ! "$APP_VERSION" =~ ^[0-9]+(\.[0-9]+){0,2}$ ]]; then
    echo "Invalid --version value: $APP_VERSION (must be numeric X.Y.Z for macOS jpackage)" >&2
    exit 1
fi

MAJOR_VERSION="${APP_VERSION%%.*}"
if [[ "$MAJOR_VERSION" -lt 1 ]]; then
    echo "Note: macOS jpackage requires major version >= 1; mapping $APP_VERSION -> 1.0.0"
    APP_VERSION="1.0.0"
fi

if [[ -z "$DMG_OUT" ]]; then
    DMG_OUT="$DEST/YuggLord-macOS-$ARCH.dmg"
fi

if [[ -e "$DEST/YuggLord.app" ]]; then
    if [[ "$FORCE" -eq 1 ]]; then
        rm -rf "$DEST/YuggLord.app"
    else
        echo "Target already exists: $DEST/YuggLord.app (use --force or a new --dest)" >&2
        exit 1
    fi
fi

mkdir -p "$DEST" "$(dirname "$DMG_OUT")"

if [[ ! -f "build/lib/ready-1.13.1" ]]; then
    mvn -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies -DoutputDirectory=build/lib
    echo ok > build/lib/ready-1.13.1
fi

TMP_BASE="${TMPDIR:-/tmp}"
STAGE="$(mktemp -d "${TMP_BASE%/}/yugglord-mac.XXXXXX")"
trap 'rm -rf "$STAGE"' EXIT

INPUT_DIR="$STAGE/app"
CLASSES_DIR="$STAGE/classes"
DMG_STAGE="$STAGE/dmg"
ICONSET="$STAGE/altar.iconset"
ICNS="$STAGE/altar.icns"
mkdir -p "$INPUT_DIR" "$CLASSES_DIR" "$DMG_STAGE" "$ICONSET"

SOURCES=()
while IFS= read -r -d '' file; do
    SOURCES+=("$file")
done < <(find src/main -name '*.java' -print0)

javac -encoding UTF-8 --release 21 -cp 'build/lib/*' -d "$CLASSES_DIR" "${SOURCES[@]}"

for jar in build/lib/*.jar; do
    name="$(basename "$jar")"
    # Always exclude Linux and Windows LWJGL natives.
    if [[ "$name" == *natives-linux* || "$name" == *natives-windows* ]]; then
        continue
    fi
    if [[ "$ARCH" == "arm64" ]]; then
        # Exclude x64 macOS LWJGL natives on arm64 builds.
        if [[ "$name" == *-natives-macos.jar ]]; then
            continue
        fi
    else
        # Exclude arm64 macOS LWJGL natives on x64 builds.
        if [[ "$name" == *-natives-macos-arm64.jar ]]; then
            continue
        fi
    fi
    cp "$jar" "$INPUT_DIR/"
done

ASSETS=()
while IFS= read -r -d '' file; do
    base="$(basename "$file")"
    if [[ "$base" == *raw* || "$base" == *screenshot* ]]; then
        continue
    fi
    ASSETS+=("assets/textures/$base")
done < <(find assets/textures -maxdepth 1 -name '*.png' -print0)

jar --create --file "$INPUT_DIR/game.jar" -C "$CLASSES_DIR" . "${ASSETS[@]}" assets/sound

ICON_SRC="assets/textures/altar_golden_128.png"
for sz in 16 32 128 256 512; do
    sips -z "$sz" "$sz" "$ICON_SRC" --out "$ICONSET/icon_${sz}x${sz}.png" >/dev/null
    sz2=$((sz * 2))
    sips -z "$sz2" "$sz2" "$ICON_SRC" --out "$ICONSET/icon_${sz}x${sz}@2x.png" >/dev/null
done
iconutil -c icns "$ICONSET" -o "$ICNS"

jpackage \
    --type app-image \
    --name YuggLord \
    --app-version "$APP_VERSION" \
    --input "$INPUT_DIR" \
    --main-jar game.jar \
    --main-class com.yugglord.preview.MapPreviewApp \
    --dest "$DEST" \
    --icon "$ICNS" \
    --mac-package-identifier "com.yugglord.game" \
    --mac-package-name "Yugg Lord" \
    --java-options "-XstartOnFirstThread" \
    --java-options "-Djava.awt.headless=true" \
    --add-modules java.desktop,java.logging,java.management,jdk.unsupported,jdk.charsets

APP_BUNDLE="$DEST/YuggLord.app"

codesign --force --deep --sign - "$APP_BUNDLE"
codesign --verify --deep --strict "$APP_BUNDLE"

ditto "$APP_BUNDLE" "$DMG_STAGE/YuggLord.app"
ln -s /Applications "$DMG_STAGE/Applications"

rm -f "$DMG_OUT"
DMG_CREATED=0
for attempt in 1 2 3; do
    if hdiutil create -volname "Yugg Lord" -srcfolder "$DMG_STAGE" -ov -format UDZO "$DMG_OUT"; then
        DMG_CREATED=1
        break
    fi
    echo "hdiutil create failed on attempt $attempt; retrying in 3s..." >&2
    sleep 3
done
if [[ "$DMG_CREATED" -ne 1 ]]; then
    echo "ERROR: hdiutil create failed after 3 attempts" >&2
    exit 1
fi
hdiutil verify "$DMG_OUT"

echo "Built app: $APP_BUNDLE"
echo "Built DMG: $DMG_OUT"

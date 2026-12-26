#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

DEST="build/macos"
ARCH=""
APP_VERSION="1.0.0"
DMG_OUT=""
ARM64_JDK=""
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
        --arm64-jdk)
            ARM64_JDK="$2"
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

UNAME_ARCH="$(uname -m)"
case "$UNAME_ARCH" in
    arm64|aarch64) HOST_ARCH="arm64" ;;
    x86_64|amd64) HOST_ARCH="x64" ;;
    *)
        echo "Unsupported host architecture: $UNAME_ARCH" >&2
        exit 1
        ;;
esac

if [[ -z "$ARCH" ]]; then
    ARCH="$HOST_ARCH"
fi

if [[ "$ARCH" != "arm64" && "$ARCH" != "x64" ]]; then
    echo "Invalid --arch value: $ARCH (expected arm64 or x64)" >&2
    exit 1
fi
if [[ "$HOST_ARCH" == "arm64" && "$ARCH" == "x64" ]]; then
    echo "An Intel package requires an x64 shell and JDK. Use an Intel Mac or run the x64 JDK and shell under Rosetta." >&2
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

jar --create --file "$INPUT_DIR/game.jar" -C "$CLASSES_DIR" . "${ASSETS[@]}" assets/sound assets/lang assets/fonts

ICON_SRC="assets/textures/altar_golden_128.png"
for sz in 16 32 128 256 512; do
    sips -z "$sz" "$sz" "$ICON_SRC" --out "$ICONSET/icon_${sz}x${sz}.png" >/dev/null
    sz2=$((sz * 2))
    sips -z "$sz2" "$sz2" "$ICON_SRC" --out "$ICONSET/icon_${sz}x${sz}@2x.png" >/dev/null
done
iconutil -c icns "$ICONSET" -o "$ICNS"

APP_BUNDLE="$DEST/YuggLord.app"

if [[ "$HOST_ARCH" == "x64" && "$ARCH" == "arm64" ]]; then
    echo "Cross-packaging native macOS arm64 bundle on x64 host..."
    if [[ -n "$ARM64_JDK" ]]; then
        ARM64_JDK_HOME="$ARM64_JDK"
    else
        ARM64_TAR="$STAGE/temurin-21-mac-arm64.tar.gz"
        ARM64_DIR="$STAGE/arm64-jdk"
        mkdir -p "$ARM64_DIR"
        echo "Downloading Eclipse Adoptium Temurin 21 (macOS aarch64)..."
        curl -fSL --retry 3 --retry-delay 2 \
            -o "$ARM64_TAR" \
            "https://api.adoptium.net/v3/binary/latest/21/ga/mac/aarch64/jdk/hotspot/normal/eclipse"
        tar -xzf "$ARM64_TAR" -C "$ARM64_DIR"
        ARM64_JDK_HOME="$(find "$ARM64_DIR" -maxdepth 4 -type d -name Home | head -n 1)"
    fi

    if [[ -z "$ARM64_JDK_HOME" || ! -d "$ARM64_JDK_HOME/jmods" ]]; then
        echo "ERROR: Valid arm64 JDK Home (with jmods) not found: $ARM64_JDK_HOME" >&2
        exit 1
    fi
    echo "Using arm64 JDK Home: $ARM64_JDK_HOME"

    ARM64_RUNTIME="$STAGE/runtime-arm64"
    jlink \
        --module-path "$ARM64_JDK_HOME/jmods" \
        --add-modules java.base,java.desktop,java.logging,java.management,jdk.unsupported,jdk.charsets,jdk.crypto.ec \
        --strip-debug --no-man-pages --no-header-files --strip-native-commands \
        --output "$ARM64_RUNTIME"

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
        --runtime-image "$ARM64_RUNTIME"

    JMOD_EXT="$STAGE/jmod-ext"
    mkdir -p "$JMOD_EXT"
    jmod extract --dir "$JMOD_EXT" "$ARM64_JDK_HOME/jmods/jdk.jpackage.jmod"
    ARM64_LAUNCHER="$(find "$JMOD_EXT" -type f -name 'jpackageapplauncher' | head -n 1)"
    if [[ -z "$ARM64_LAUNCHER" || ! -f "$ARM64_LAUNCHER" ]]; then
        echo "ERROR: Could not locate arm64 jpackageapplauncher inside jdk.jpackage.jmod" >&2
        exit 1
    fi
    cp "$ARM64_LAUNCHER" "$APP_BUNDLE/Contents/MacOS/YuggLord"
    chmod 755 "$APP_BUNDLE/Contents/MacOS/YuggLord"

    while IFS= read -r -d '' bin; do
        info="$(file "$bin")"
        if [[ "$info" == *Mach-O* && "$info" != *arm64* ]]; then
            echo "ERROR: Non-arm64 Mach-O binary found in arm64 bundle: $bin ($info)" >&2
            exit 1
        fi
    done < <(find "$APP_BUNDLE" -type f \( -name '*.dylib' -o -path '*/Contents/MacOS/*' \) -print0)
    echo "Verified all Mach-O executables and dylibs in bundle include arm64."
else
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
        --add-modules java.desktop,java.logging,java.management,jdk.unsupported,jdk.charsets,jdk.crypto.ec
fi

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

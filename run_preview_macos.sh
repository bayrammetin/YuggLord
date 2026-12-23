#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

if [[ ! -f "build/lib/ready-1.13.1" ]]; then
    echo "LibGDX indiriliyor..."
    mvn -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies -DoutputDirectory=build/lib
    echo ok > build/lib/ready-1.13.1
fi

mkdir -p build/classes
SOURCES=()
while IFS= read -r -d '' file; do
    SOURCES+=("$file")
done < <(find src/main -name '*.java' -print0)

javac -encoding UTF-8 --release 21 -cp "build/lib/*" -d build/classes "${SOURCES[@]}"
exec java -XstartOnFirstThread -Djava.awt.headless=true -cp "build/classes:build/lib/*" com.yugglord.preview.MapPreviewApp "$@"

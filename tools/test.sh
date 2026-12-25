#!/usr/bin/env bash
# Builds the mod, then tests it on a real server and in a real game window (no monitor needed).
# Needs Java 25, xvfb, and Mesa's software OpenGL/EGL drivers.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME_25:-/usr/lib/jvm/java-25-openjdk-amd64}"
export LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1
./gradlew build --console=plain
timeout 180 xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientGameTest --console=plain
echo "Screenshots: build/run/clientGameTest/screenshots"

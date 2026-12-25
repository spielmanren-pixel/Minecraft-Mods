#!/usr/bin/env bash
# Builds the mod, then tests it on a real server and in a real game window (no monitor needed), both at once.
# Needs Java 25, xvfb, and Mesa's software OpenGL/EGL drivers.
set -uo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME_25:-/usr/lib/jvm/java-25-openjdk-amd64}"
export LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1
mkdir -p build
# The two runs keep separate records of what's built, so build for both first or one rebuilds under the other.
./gradlew assemble gametestClasses --console=plain -q || exit 1
./gradlew classes gametestClasses --console=plain -q --project-cache-dir build/client-cache || exit 1
timeout 240 ./gradlew runGameTest --console=plain >build/server.log 2>&1 &
server=$!
timeout 240 xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientGameTest --console=plain --project-cache-dir build/client-cache >build/client.log 2>&1 &
client=$!
wait $server; s=$?
wait $client; c=$?
echo "server tests: $([ $s = 0 ] && echo passed || echo FAILED, see build/server.log)"
echo "game window tests: $([ $c = 0 ] && echo passed || echo FAILED, see build/client.log)"
echo "Screenshots: build/run/clientGameTest/screenshots"
exit $((s + c))

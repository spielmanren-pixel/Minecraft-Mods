#!/usr/bin/env bash
# Builds the mod, then tests it on a real server and in a real game window (no monitor needed), both at once.
# Needs Java 25, xvfb, and Mesa's software OpenGL/EGL drivers.
set -uo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME_25:-/usr/lib/jvm/java-25-openjdk-amd64}"
export LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1
mkdir -p build
# If this gets stopped part way, take the runs down with it.
trap 'kill $(jobs -p) 2>/dev/null' EXIT
trap 'exit 1' INT TERM
# The two runs keep separate records of what's built, so build for both first or one rebuilds under the other.
./gradlew assemble gametestClasses --console=plain -q || exit 1
for cache in build/client-cache build/client-cache-2 build/client-cache-3 build/client-cache-4 build/client-cache-5 build/client-cache-6; do
	./gradlew classes gametestClasses --console=plain -q --project-cache-dir $cache || exit 1
done
date +"built %T"
timeout 420 ./gradlew runGameTest --console=plain >build/server.log 2>&1 &
server=$!
# Drawing is slow without a graphics card, so the window tests go in parts.
window() {
	TEST_PART=$1 timeout 420 xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientGameTest -Ppart="$1" --console=plain --project-cache-dir "$2" >"build/client-$1.log" 2>&1
}
window quiet build/client-cache &
quiet=$!
window everything1 build/client-cache-2 &
everything=$!
window menu build/client-cache-3 &
menu=$!
wait $server; s=$?
wait $quiet; q=$?
# All at once is too much for a small machine, so these wait for the first two.
window loud build/client-cache-4 &
loud=$!
wait $menu; m=$?
window louder build/client-cache-5 &
louder=$!
wait $everything; e=$?
window everything2 build/client-cache-6 &
everything2=$!
wait $loud; l=$?
wait $louder; r=$?
wait $everything2; f=$?
say() { echo "$1: $([ "$2" = 0 ] && echo passed || echo "FAILED, see build/$3.log")"; }
say "server tests" $s server
say "game window tests, menu" $m client-menu
say "game window tests, every prank" $e client-everything1
say "game window tests, every prank, second half" $f client-everything2
say "game window tests, levels 1 to 4" $q client-quiet
say "game window tests, level 5" $l client-loud
say "game window tests, more level 5" $r client-louder
echo "Screenshots: build/run/clientGameTest-*/screenshots"
exit $((s + q + e + f + m + l + r))

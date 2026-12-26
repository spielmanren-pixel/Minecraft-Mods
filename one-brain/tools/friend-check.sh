#!/usr/bin/env bash
# Hosts a world with the mod, joins it with a completely unmodified Minecraft, and presses real keys in that window.
# FRIENDS=2 joins two of them. FRIEND_MOD=1 joins with the mod instead (from a second copy of this folder, $COPY).
# LAG="50 25" adds 50 ms each way plus up to 25 ms of unevenness. SMOOTH=1 measures smoothness and tries every extra.
# Needs Java 25, xvfb, xdotool, ImageMagick, and an unmodified client in $MC: c.jar, cp (its classpath) and assets/.
set -uo pipefail
cd "$(dirname "$0")/.."
: "${MC:?folder with the unmodified client}"
export JAVA_HOME="${JAVA_HOME_25:-/usr/lib/jvm/java-25-openjdk-amd64}"
export LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1 LP_NUM_THREADS=2
D="${DISPLAY_NUMBER:-77}"; export FRIEND_DISPLAY=:$D FRIEND_MOD="${FRIEND_MOD:-0}" SHOTS="$PWD/build/friend-shots"
work="$PWD/build/friend"
mkdir -p "$SHOTS" "$work"
trap 'kill $(jobs -p) 2>/dev/null; pkill -f "localhost:$PORT"' EXIT
cat >"$work/options.txt" <<'O'
renderDistance:3
simulationDistance:5
maxFps:30
graphicsPreset:"fast"
pauseOnLostFocus:false
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
tutorialStep:none
soundCategory_master:0.0
rawMouseInput:false
O
export PORT=$((25500 + D)) HOST_PORT=$((25500 + D)) SMOOTH="${SMOOTH:-0}"
if [ -n "${LAG:-}" ]; then
	HOST_PORT=$((PORT + 1000))
	python3 -I tools/lag.py $PORT $HOST_PORT $LAG &
fi
Xvfb $FRIEND_DISPLAY -screen 0 854x480x24 >/dev/null 2>&1 &
if [ "${FRIENDS:-1}" = 2 ]; then
	export FRIEND_2_DISPLAY=:$((D + 1))
	Xvfb $FRIEND_2_DISPLAY -screen 0 854x480x24 >/dev/null 2>&1 &
fi
timeout 280 xvfb-run -a -s "-screen 0 854x480x24" ./gradlew runClientGameTest --console=plain >build/host.log 2>&1 &
host=$!
until grep -q "waiting for the friend" build/host.log 2>/dev/null; do
	kill -0 $host 2>/dev/null || { tail -40 build/host.log; exit 1; }
	sleep 1
done
join() { # name, display, folder, id
	mkdir -p "$3"; cp "$work/options.txt" "$3/" 2>/dev/null
	if [ "$FRIEND_MOD" = 1 ]; then
		mkdir -p "$COPY/run"; cp "$work/options.txt" "$COPY/run/"
		cd "$COPY" && DISPLAY=$2 exec ./gradlew runClient --console=plain --args="--username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:$PORT"
	fi
	cd "$3" && DISPLAY=$2 exec "$JAVA_HOME/bin/java" -Xmx1500M --enable-native-access=ALL-UNNAMED --add-exports java.base/jdk.internal.misc=ALL-UNNAMED \
		-cp "$(cat "$MC/cp")" net.minecraft.client.main.Main --username "$1" --version 26.4.1 --gameDir "$3" --assetsDir "$MC/assets" --assetIndex "$(basename "$MC"/assets/indexes/*.json .json)" \
		--uuid "$4" --accessToken 0 --width 854 --height 480 --quickPlayMultiplayer "localhost:$PORT"
}
join Friend $FRIEND_DISPLAY "$work" 00000000000000000000000000000001 >build/friend.log 2>&1 &
[ "${FRIENDS:-1}" = 2 ] && { join Friend2 $FRIEND_2_DISPLAY "$work-2" 00000000000000000000000000000002 >build/friend-2.log 2>&1 & }
wait $host
code=$?
grep "\[check\]" build/host.log
exit $code

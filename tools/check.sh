#!/usr/bin/env bash
# Runs the server and client checks side by side in a hidden display (needs kwin_wayland).
# --terrablender adds a second server check with TerraBlender installed.
set -u
cd "$(dirname "$0")/.."
mkdir -p build/clientcheck build/selfcheck
# Free ports, because other projects' test servers may be running.
read -r port tb_port < <(python3 -c 'import socket
a, b = socket.socket(), socket.socket()
a.bind(("127.0.0.1", 0)); b.bind(("127.0.0.1", 0))
print(a.getsockname()[1], b.getsockname()[1])')
# The checks all run in one tick, which a slow computer's watchdog would take for a hang.
[ -f build/selfcheck/server.properties ] && sed -i "s|^level-type=.*|level-type=minecraft\\:normal|; s|^level-seed=.*|level-seed=26|; s|^server-port=.*|server-port=$port|; s|^max-tick-time=.*|max-tick-time=-1|" build/selfcheck/server.properties
# A first launch asks about accessibility before it shows the title screen.
[ -f build/clientcheck/options.txt ] || echo "onboardAccessibility:false" > build/clientcheck/options.txt
extra=""
if [ "${1:-}" = --terrablender ]; then
    extra=runTerraBlenderCheck
    tb=build/terrablendercheck
    mkdir -p $tb/mods
    [ -f $tb/mods/terrablender.jar ] || curl -sSfL -o $tb/mods/terrablender.jar https://cdn.modrinth.com/data/kkmrDlKT/versions/cWLGFrxw/TerraBlender-neoforge-26.1.2-26.1.2.0.3.jar || exit 1
    cp build/selfcheck/eula.txt $tb/
    sed "s/^server-port=.*/server-port=$tb_port/" build/selfcheck/server.properties > $tb/server.properties
    rm -rf $tb/world
fi
rm -rf build/selfcheck/world build/*check/logs/latest.log
cat > build/check-run.sh <<R
#!/usr/bin/env bash
exec ./gradlew runSelfCheck runClientCheck $extra --continue --console=plain --parallel --max-workers=4 --configuration-cache
R
chmod +x build/check-run.sh
./gradlew compileJava -q --console=plain > build/compile.log 2>&1 || { grep -A3 "error:" build/compile.log; echo "does not compile"; exit 1; }
timeout 480 dbus-run-session kwin_wayland --virtual --width 1280 --height 720 --no-lockscreen --xwayland \
    -s "wayland-tmb-$$" --exit-with-session "$PWD/build/check-run.sh" > build/check.log 2>&1 &
run=$!
# A crash can leave the display open, so stop soon after one instead of waiting for the timeout.
while kill -0 $run 2>/dev/null; do
    if grep -q "Game crashed!" build/check.log; then
        echo "crashed: see build/check.log"
        sleep 5
        kill $run 2>/dev/null
        break
    fi
    sleep 1
done
wait $run
status=0
grep -h SELFCHECK build/*check/logs/latest.log | cut -c1-240
grep -q 'SELFCHECK blocks=.* failures=0' build/selfcheck/logs/latest.log || { echo "server check FAILED"; status=1; }
if [ -n "$extra" ]; then
    grep -q 'SELFCHECK blocks=.* failures=0' build/terrablendercheck/logs/latest.log || { echo "TerraBlender check FAILED"; status=1; }
fi
grep -q 'SELFCHECK client FAIL' build/clientcheck/logs/latest.log && status=1
grep -q 'SELFCHECK client reached' build/clientcheck/logs/latest.log || { echo "client check FAILED"; status=1; }
# Match resource ids (toomanybackports:...), not the project folder's path.
if grep -hiE "missing|exception|unable|failed|couldn't|error" build/*check/logs/latest.log | grep 'toomanybackports:' | grep -v SELFCHECK | cut -c1-300 | head -20 | grep .; then
    echo "problems in the logs"; status=1
fi
exit $status

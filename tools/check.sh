#!/usr/bin/env bash
# Runs the server and client checks side by side in a hidden display (needs kwin_wayland).
# --terrablender adds a second server check with TerraBlender installed.
set -u
cd "$(dirname "$0")/.."
mkdir -p build/clientcheck build/selfcheck
[ -f build/selfcheck/server.properties ] && sed -i "s|^level-type=.*|level-type=minecraft\\:normal|; s|^level-seed=.*|level-seed=26|" build/selfcheck/server.properties
extra=""
if [ "${1:-}" = --terrablender ]; then
    extra=runTerraBlenderCheck
    tb=build/terrablendercheck
    mkdir -p $tb/mods
    [ -f $tb/mods/terrablender.jar ] || curl -sSfL -o $tb/mods/terrablender.jar https://cdn.modrinth.com/data/kkmrDlKT/versions/cWLGFrxw/TerraBlender-neoforge-26.1.2-26.1.2.0.3.jar || exit 1
    cp build/selfcheck/eula.txt $tb/
    sed 's/^server-port=.*/server-port=25598/' build/selfcheck/server.properties > $tb/server.properties
    rm -rf $tb/world
fi
rm -rf build/selfcheck/world build/*check/logs/latest.log
cat > build/check-run.sh <<R
#!/usr/bin/env bash
exec ./gradlew runSelfCheck runClientCheck $extra --continue --console=plain --parallel --max-workers=4 --configuration-cache
R
chmod +x build/check-run.sh
./gradlew compileJava -q --console=plain > build/compile.log 2>&1 || { grep -A3 "error:" build/compile.log; echo "does not compile"; exit 1; }
timeout 240 dbus-run-session kwin_wayland --virtual --width 1280 --height 720 --no-lockscreen --xwayland \
    -s "wayland-tmb-$$" --exit-with-session "$PWD/build/check-run.sh" > build/check.log 2>&1
status=0
grep -h SELFCHECK build/*check/logs/latest.log | cut -c1-240
grep -q 'SELFCHECK blocks=.* failures=0' build/selfcheck/logs/latest.log || { echo "server check FAILED"; status=1; }
if [ -n "$extra" ]; then
    grep -q 'SELFCHECK blocks=.* failures=0' build/terrablendercheck/logs/latest.log || { echo "TerraBlender check FAILED"; status=1; }
fi
grep -q 'SELFCHECK client reached' build/clientcheck/logs/latest.log || { echo "client check FAILED"; status=1; }
# Match resource ids (toomanybackports:...), not the project folder's path.
if grep -hiE "missing|exception|unable|failed|couldn't|error" build/*check/logs/latest.log | grep 'toomanybackports:' | grep -v SELFCHECK | cut -c1-300 | head -20 | grep .; then
    echo "problems in the logs"; status=1
fi
exit $status

#!/usr/bin/env bash
# Runs the server and client checks side by side in a hidden display (needs kwin_wayland).
set -u
cd "$(dirname "$0")/.."
mkdir -p build/clientcheck build/selfcheck
rm -rf build/selfcheck/world build/*check/logs/latest.log
cat > build/check-run.sh <<'R'
#!/usr/bin/env bash
exec ./gradlew runSelfCheck runClientCheck --continue --console=plain --parallel --max-workers=4 --configuration-cache
R
chmod +x build/check-run.sh
./gradlew compileJava -q --console=plain > build/compile.log 2>&1 || { grep -A3 "error:" build/compile.log; echo "does not compile"; exit 1; }
timeout 240 dbus-run-session kwin_wayland --virtual --width 1280 --height 720 --no-lockscreen --xwayland \
    -s "wayland-tmb-$$" --exit-with-session "$PWD/build/check-run.sh" > build/check.log 2>&1
status=0
grep -h SELFCHECK build/*check/logs/latest.log | cut -c1-240
grep -q 'SELFCHECK blocks=.* failures=0' build/selfcheck/logs/latest.log || { echo "server check FAILED"; status=1; }
grep -q 'SELFCHECK client reached' build/clientcheck/logs/latest.log || { echo "client check FAILED"; status=1; }
# Match resource ids (toomanybackports:...), not the project folder's path.
if grep -hiE "missing|exception|unable|failed|couldn't|error" build/*check/logs/latest.log | grep 'toomanybackports:' | grep -v SELFCHECK | cut -c1-300 | head -20 | grep .; then
    echo "problems in the logs"; status=1
fi
exit $status

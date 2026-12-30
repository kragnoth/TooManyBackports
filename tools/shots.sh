#!/usr/bin/env bash
# Takes pictures of the mod in game, on a hidden display and without sound (needs kwin_wayland).
# tools/shots.sh [sets] [parts]
#   sets: studio,wild,camps (default: all, side by side)
#   parts: only these, such as items,blocks,ice for studio, forest,sulfur,ice,maps for wild, or biome names for camps
# Pictures go to build/shots/<set>/shots/. They show Mojang's textures: never commit them.
set -u
cd "$(dirname "$0")/.."
sets=${1:-studio,wild,camps}
tasks=""
for set in ${sets//,/ }; do
    mkdir -p "build/shots/$set"
    rm -rf "build/shots/$set/saves"
    [ -n "${2:-}" ] || rm -rf "build/shots/$set/shots"
    [ -f "build/shots/$set/options.txt" ] || printf 'onboardAccessibility:false\ntutorialStep:none\nguiScale:3\nskipMultiplayerWarning:true\n' > "build/shots/$set/options.txt"
    tasks+=" runShots${set^}"
done
printf '#!/usr/bin/env bash\nexec ./gradlew %s -Ponly=%s --continue --console=plain --parallel --max-workers=4 --configuration-cache\n' "$tasks" "${2:-}" > build/shots/run.sh
chmod +x build/shots/run.sh
export ALSOFT_DRIVERS=null
timeout "${SHOTS_TIMEOUT:-900}" dbus-run-session kwin_wayland --virtual --width 1920 --height 1080 --no-lockscreen --xwayland \
    -s "wayland-tmb-shots-$$" --exit-with-session "$PWD/build/shots/run.sh" > build/shots/run.log 2>&1
grep -hE '\[shots\].*(fail|gave up|null)|Game crashed' build/shots/*/logs/latest.log | cut -c1-240
for set in ${sets//,/ }; do
    grep -q '\[shots\] done' "build/shots/$set/logs/latest.log" || echo "$set did not finish: see build/shots/run.log"
done

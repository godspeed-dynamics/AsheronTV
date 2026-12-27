#!/usr/bin/env bash
# ./install.sh        put AsheronTV on the TV and make it the home screen
# ./install.sh undo   Projectivy and the old screensaver settings again (AsheronTV stays installed)
set -euo pipefail
cd "$(dirname "$(realpath "$0")")"
[[ -f tv.conf ]] || { echo "Copy tv.conf.example to tv.conf and put your TV's address in it." >&2; exit 1; }
adb=adb; mac=; ip=; found=; . ./tv.conf
[[ -z $mac ]] || found=$(ip -4 neigh | awk -v m="$mac" '$0 ~ m && !/FAILED/{print $1; exit}')
tv=${found:-$ip}:5555
run() { timeout 60 "$adb" -s "$tv" "$@" </dev/null; }
timeout 8 "$adb" connect "$tv" >/dev/null || true
[[ $(run get-state 2>/dev/null) == device ]] || { echo "The TV does not answer. Is it on?" >&2; exit 1; }
was=$(run shell dumpsys activity activities | grep -m1 ResumedActivity || true)
if [[ ${1:-} == undo ]]; then
    # Projectivy was removed on 2026-12-27; the copy brings it back, without its old settings
    run shell pm path com.spocky.projengmenu >/dev/null || run install-multiple projectivy-backup/*.apk
    home=com.spocky.projengmenu/.ui.home.MainActivity
    if [[ -f tv-before.txt ]]; then while read -r space key value; do run shell settings put "$space" "$key" "$value"; done < tv-before.txt; fi
    run shell appops set tv.rigel.home SYSTEM_ALERT_WINDOW default
    run shell am force-stop tv.rigel.home
else
    run install -r out/AsheronTV.apk
    home=tv.rigel.home/.Home
    if [[ ! -f tv-before.txt ]]; then      # what it was, for undo
        for k in "secure screensaver_components" "secure screensaver_enabled" "secure screensaver_activate_on_sleep" "system screen_off_timeout"; do
            echo "$k $(run shell settings get $k | tr -d '\r')"; done > tv-before.txt
    fi
    run shell appops set tv.rigel.home SYSTEM_ALERT_WINDOW allow      # may go home by itself when the TV is turned off
    run shell settings put secure screensaver_components tv.rigel.home/.Saver
    run shell settings put secure screensaver_enabled 1
    run shell settings put secure screensaver_activate_on_sleep 1
    run shell settings put system screen_off_timeout 300000           # screensaver after 5 minutes without a key; films keep the screen on
fi
run shell cmd package set-home-activity "$home"
# an update stops the app and Android then shows whatever was open last; so go back home if home was open
[[ $was != *tv.rigel.home/* ]] || run shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null
echo "Home screen now: $(run shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"

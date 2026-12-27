#!/system/bin/sh
# Runs on the TV (the installers copy it there). Everything it changes is written down in $B, so that remove can put it back.
#   setup [saver]   permissions and home app; ends with 3 if another launcher stays in front
#   replace         turns that launcher off (it is not deleted) and checks; if AsheronTV is not home then, turns it on again and ends with 4
#   remove          puts everything back
P=tv.rigel.home; H=$P/.Home; B=/data/local/tmp/asherontv-before
home() { cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -n 1; }
ours() { case "$(home)" in $P/*) return 0;; esac; return 1; }
go() { am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; }
back_on() { [ -f $B.off ] || return 0; for p in $(cat $B.off); do pm enable --user 0 $p >/dev/null 2>&1 || pm enable $p >/dev/null 2>&1 || echo "Could not turn $p on again"; done; rm -f $B.off; }

case "$1" in
setup)
    gl=$(getprop ro.opengles.version); if [ "${gl:-0}" -lt 196608 ]; then echo "This TV's graphics are too old for AsheronTV (it needs OpenGL ES 3.0)."; exit 5; fi
    appops set $P SYSTEM_ALERT_WINDOW allow
    if [ "$2" = saver ]; then
        [ -f $B.settings ] || for k in "secure screensaver_components" "secure screensaver_enabled" "secure screensaver_activate_on_sleep" "system screen_off_timeout"; do echo "$k $(settings get $k)"; done > $B.settings
        settings put secure screensaver_components $P/.Saver; settings put secure screensaver_enabled 1; settings put secure screensaver_activate_on_sleep 1; settings put system screen_off_timeout 300000
    fi
    cmd package set-home-activity $H >/dev/null 2>&1
    am start -n $H >/dev/null 2>&1; sleep 5
    if [ -z "$(pidof $P)" ]; then echo "AsheronTV does not run on this TV. Nothing was replaced."; exit 5; fi
    if ours; then go; exit 0; fi
    echo "In front of it: $(home)"; exit 3;;
replace)
    n=0; while ! ours && [ $n -lt 3 ]; do
        n=$((n + 1)); p=$(home); p=${p%%/*}
        case "$p" in ""|android|*settings*|*setup*|"No activity found") break;; esac
        echo "Turning off $p"; echo $p >> $B.off
        pm disable-user --user 0 $p >/dev/null 2>&1 || { echo "This TV does not allow that."; break; }
        cmd package set-home-activity $H >/dev/null 2>&1; sleep 1
    done
    if ours; then go; exit 0; fi
    back_on; go; echo "Your old launcher is back in place."; exit 4;;
remove)
    back_on
    if [ -f $B.settings ]; then
        while read -r space key value; do if [ -z "$value" ] || [ "$value" = null ]; then settings delete $space $key >/dev/null; else settings put $space $key "$value"; fi; done < $B.settings; rm -f $B.settings
    fi
    n=$(cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep / | grep -v -e $P/ -e FallbackHome | wc -l)
    if [ "$n" -eq 0 ]; then echo "There is no other launcher on this TV, so AsheronTV stays. Install another one first."; exit 6; fi
    pm uninstall $P >/dev/null; go; exit 0;;
*) echo "setup, replace or remove"; exit 1;;
esac

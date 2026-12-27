#!/usr/bin/env bash
# Puts AsheronTV on a TV from a Mac or a Linux PC, or takes it off again. See HOW-TO-INSTALL.txt.
cd "$(dirname "$0")" || exit 1
stop() { echo; echo "$1"; exit 1; }
if command -v adb >/dev/null; then adb=adb; else
    adb=./platform-tools/adb
    if [ ! -x $adb ]; then
        case "$(uname)" in Darwin) os=darwin;; *) os=linux;; esac
        echo "Getting Google's Android tools (adb), about 10 MB..."
        curl -fL -o tools.zip "https://dl.google.com/android/repository/platform-tools-latest-$os.zip" && unzip -q -o tools.zip && rm tools.zip || stop "That did not work. Is there an internet connection?"
    fi
fi
echo; echo "1  Install or update AsheronTV"; echo "2  Remove AsheronTV and bring the old launcher back"
read -r -p "Your choice: " what; case "$what" in 1|2) ;; *) stop "Nothing was changed.";; esac
read -r -p "Address of the TV (for example 192.168.1.50): " ip; [ -n "$ip" ] || stop "Nothing was changed."
case "$ip" in *:*) tv=$ip;; *) tv=$ip:5555;; esac
read -r -p "Does the TV show a pairing code? Most do not. (y/N) " pair
if [ "$pair" = y ] || [ "$pair" = Y ]; then
    read -r -p "Address and port beside the code: " at; read -r -p "The code: " code; "$adb" pair "$at" "$code" || stop "Pairing did not work."
fi
"$adb" connect "$tv" </dev/null; echo "If the TV asks to allow debugging: choose Always allow, then OK."
n=0; until [ "$("$adb" -s "$tv" get-state 2>/dev/null </dev/null)" = device ]; do n=$((n + 1)); [ $n -lt 30 ] || stop "The TV does not answer. Is debugging on, and is the address right?"; sleep 2; "$adb" connect "$tv" >/dev/null 2>&1 </dev/null; done
sh=/data/local/tmp/asherontv.sh; run() { "$adb" -s "$tv" shell sh $sh "$@" </dev/null; }
"$adb" -s "$tv" push on-tv.sh $sh >/dev/null || stop "Could not copy to the TV."
if [ "$what" = 2 ]; then run remove || stop "AsheronTV was not removed."; echo; echo "Done. The TV is as it was."; exit 0; fi

read -r -p "Also use its arcade game as the screensaver, after 5 minutes? (y/N) " s; saver=; if [ "$s" = y ] || [ "$s" = Y ]; then saver=saver; fi
"$adb" -s "$tv" install -r AsheronTV.apk </dev/null || stop "The TV did not take the app. It needs Android 9 or newer."
run setup $saver; end=$?
if [ $end = 3 ]; then
    echo; echo "The TV keeps its own launcher in front. AsheronTV can turn that one off."
    echo "It is not deleted: choice 2 of this installer turns it on again."
    read -r -p "Turn it off? (y/N) " yes; if [ "$yes" != y ] && [ "$yes" != Y ]; then echo "Left as it was. You can open AsheronTV from the list of apps."; exit 0; fi
    run replace; end=$?
fi
[ $end = 0 ] || stop "AsheronTV is installed, but it is not the home screen."
echo; echo "Done. AsheronTV is the home screen now."; echo "Before you ever uninstall it: use choice 2 here, so that the old launcher comes back."

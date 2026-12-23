#!/bin/bash
# Real app on an emulator: set the wallpaper, tap the cane through every widget, keep pictures and the log.
mkdir -p shots; P=com.alex.neonplaneta
adb root; sleep 4; adb wait-for-device
adb shell wm size 1080x2316; adb shell wm density 420
adb shell setprop persist.sys.locale es-ES
adb shell settings put system time_12_24 24
adb shell svc power stayon true
adb install app/build/outputs/apk/release/app-release.apk
for p in READ_CALENDAR POST_NOTIFICATIONS ACCESS_COARSE_LOCATION RECORD_AUDIO; do adb shell pm grant $P android.permission.$p; done
adb shell appops set $P GET_USAGE_STATS allow
adb shell cmd notification allow_listener $P/$P.MediaListenerService
NOW=$(date +%s)000
adb shell content insert --uri content://com.android.calendar/calendars?caller_is_syncadapter=true\\\&account_name=t\\\&account_type=LOCAL --bind account_name:s:t --bind account_type:s:LOCAL --bind name:s:t --bind calendar_displayName:s:t --bind calendar_color:i:1 --bind calendar_access_level:i:700 --bind ownerAccount:s:t --bind visible:i:1 --bind sync_events:i:1
ev(){ adb shell "content insert --uri content://com.android.calendar/events --bind calendar_id:i:1 --bind title:s:'$1' --bind dtstart:l:$((NOW+$2*60000)) --bind dtend:l:$((NOW+$2*60000+1800000)) --bind eventTimezone:s:UTC"; }
ev "Reunión de seguimiento del proyecto" 20; ev "Dentista" 60; ev "Comida con Marta" 100; ev "Gimnasio" 130; ev "Entrega de documentación" 1500
D=/data/data/$P/shared_prefs; adb shell mkdir -p $D
seed(){
cat > neon.xml <<X
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="${PX}ambient" value="${AMB:-true}"/><int name="${PX}light" value="${LIGHT:-0}"/>${MORE}<string name="place">Toledo</string><float name="lat" value="39.86"/><float name="lon" value="-4.02"/>
<string name="${PX}order">$1</string>
<string name="reminders">[{"id":1,"text":"Llamar al banco por la hipoteca","due":$((NOW+3600000))},{"id":2,"text":"Comprar leche","due":0},{"id":3,"text":"Renovar el DNI","due":$((NOW+90000000))},{"id":4,"text":"Sacar la basura","due":0}]</string>
</map>
X
adb push neon.xml $D/neon.xml
U=$(adb shell stat -c %u /data/data/$P); adb shell chown -R $U:$U $D; adb shell chmod 771 $D; adb shell chmod 660 $D/neon.xml; adb shell restorecon -R $D
}
PX=tv_ seed weather
adb shell stop; sleep 2; adb shell start; sleep 45; adb wait-for-device
adb shell wm size 1080x2316; adb shell input keyevent 82; adb shell wm dismiss-keyguard
adb logcat -c
shot(){ date +%T; timeout 60 adb exec-out screencap -p > shots/$1.png; }
adb shell appops set $P android:get_usage_stats allow; adb shell appops get $P | head -20
adb shell am start -a android.settings.SETTINGS; sleep 25; adb shell input keyevent HOME; sleep 3
adb shell wm size 1440x3088; adb shell wm density 560; sleep 6
tapid(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml > shots/ui_$2.xml
 python3 - "$1" shots/ui_$2.xml <<'Y'
import re,sys
s=open(sys.argv[2],errors='ignore').read()
for n in re.findall(r'<node [^>]*>',s):
    t=(re.search(r' text="([^"]*)"',n) or [0,''])[1]+' '+(re.search(r'content-desc="([^"]*)"',n) or [0,''])[1]+' '+(re.search(r'resource-id="([^"]*)"',n) or [0,''])[1]
    if re.search(sys.argv[1],t,re.I):
        b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1]))); print((b[0]+b[2])//2,(b[1]+b[3])//2); break
Y
}
one(){ # prefix service widget shot
  adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  [ $3 = music ] && { adb shell am start -n $P/.FakeMusic; sleep 6; }
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${WAIT:-20}
  adb shell input tap 1046 241; sleep 6; shot $4
}
. tools-test/plan.sh
adb logcat -d > shots/log.txt
grep -E "InkRenderer|AndroidRuntime|neonplaneta" shots/log.txt | tail -60
true

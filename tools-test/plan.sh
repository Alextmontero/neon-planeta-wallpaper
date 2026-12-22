WAIT=30 one cat_ .CatWallpaperService agenda c_agenda
WAIT=30 one cat_ .CatWallpaperService remind c_remind
adb shell am start -n $P/.CatSettingsActivity; sleep 22; shot settings
adb shell am start -n $P/.GalleryActivity; sleep 8; adb shell input swipe 700 2500 700 700 300; sleep 5; shot gallery
# the real thing on the home screen: write it as the current wallpaper and restart the system
adb shell input keyevent HOME; sleep 3
live(){ # service name
F=/data/system/users/0/wallpaper_info.xml
adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P
adb shell "abx2xml $F /sdcard/w.xml || cp $F /sdcard/w.xml"; adb shell cat /sdcard/w.xml > w.xml; cat w.xml
python3 - "$P/$P$1" <<'Y'
import re,sys
s=open('w.xml',errors='ignore').read(); c=sys.argv[1]
s=re.sub(r'<wp\b[^>]*',lambda m:re.sub(r'\scomponent="[^"]*"','',m[0].rstrip('/').rstrip())+' component="%s" '%c+('/' if m[0].rstrip().endswith('/') else ''),s,count=1)
open('w.xml','w').write(s); print(s)
Y
adb push w.xml /sdcard/w2.xml; adb shell stop; sleep 3; adb shell "cp /sdcard/w2.xml $F; chown system:system $F; chmod 600 $F; restorecon $F"; adb shell start; sleep 50; adb wait-for-device
adb shell wm size 720x1544; adb shell wm density 280; adb shell input keyevent 82; adb shell wm dismiss-keyguard; adb shell input keyevent HOME; sleep 30; adb shell dumpsys wallpaper | grep -i component | head -5
}
PX=cat_ seed weather
live .CatWallpaperService; shot l0
adb shell input tap 150 1020; for i in 1 2 3 4 5 6 7 8 9; do sleep 4; shot l$i; done; sleep 20; shot l10
PX=tv_ seed weather
live .TvWallpaperService; shot t0
adb shell input tap 577 795; for i in 1 2 3 4; do sleep 2; shot t$i; done; sleep 6; shot t5
adb shell wm size 1440x3088; adb shell wm density 560

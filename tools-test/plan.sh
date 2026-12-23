adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ # prefix service order shot wait
  adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  case $3 in music*) adb shell am start -n $P/.FakeMusic; sleep 5;; esac
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
LIGHT=2; two cat_ .CatWallpaperService weather,agenda d0 14; adb shell input tap 410 730; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do shot d$i; done
sleep 50; shot u0; adb shell input tap 626 867; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18; do shot u$i; done
LIGHT=1; two cat_ .CatWallpaperService agenda,music n0 14; adb shell input tap 410 730; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do shot n$i; done
for w in remind sky screen system; do two cat_ .CatWallpaperService $w w_$w; done
adb shell am start -n $P/.CatSettingsActivity; sleep 6; shot s1; adb shell input swipe 350 1300 350 100 150; sleep 2; adb shell input swipe 350 1300 350 100 150; sleep 2; shot s2
adb shell cat $D/neon.xml > shots/prefs.txt

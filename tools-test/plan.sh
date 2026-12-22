adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ # prefix service order shot wait
  adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  case $3 in music*) adb shell am start -n $P/.FakeMusic; sleep 5;; esac
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
for w in weather agenda music remind sky screen system; do two rain_ .RainWallpaperService $w r_$w; done
for w in weather agenda music remind sky screen system; do two book_ .BookWallpaperService $w b_$w; done
two rain_ .RainWallpaperService weather,agenda rt; adb shell input tap 360 500; for i in 0 1 2 3 4 5 6 7; do shot rt$i; done; adb shell input tap 300 1100; shot rt8
two book_ .BookWallpaperService weather,agenda bt; adb shell input tap 360 420; for i in 0 1 2 3 4 5 6 7 8 9; do shot bt$i; done
for s in Rain Book; do adb shell am start -n $P/.${s}SettingsActivity; sleep 8; shot s_$s; adb shell input swipe 350 1300 350 200 200; sleep 2; shot s2_$s; done
adb shell am start -n $P/.GalleryActivity; sleep 6; adb shell input swipe 350 1300 350 300 200; sleep 3; shot gal
two cat_ .CatWallpaperService weather c0; for i in 1 2 3 4 5 6 7 8; do sleep 2; shot c$i; done
adb shell cat $D/neon.xml > shots/prefs.txt

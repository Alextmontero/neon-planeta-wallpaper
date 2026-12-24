adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  case $3 in music*) adb shell am start -n $P/.FakeMusic; sleep 5;; esac
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
LIGHT=1; two book_ .BookWallpaperService weather,agenda,sky,screen a0 20; for i in 1 2 3; do adb shell input tap 360 600; for j in 1 2 3 4 5; do shot a$i$j; done; sleep 4; shot a${i}z; done
LIGHT=2; two book_ .BookWallpaperService music,remind,system b0 20; for i in 1 2; do adb shell input tap 360 600; for j in 1 2 3; do shot b$i$j; done; sleep 4; shot b${i}z; done
adb shell am start -n $P/.BookSettingsActivity; sleep 8; shot s1
 

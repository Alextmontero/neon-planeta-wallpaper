adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  case $3 in music*) adb shell am start -n $P/.FakeMusic; sleep 5;; esac
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
LIGHT=1; two book_ .BookWallpaperService agenda,sky,screen,system,weather a0 20; for i in 1 2 3 4; do adb shell input tap 360 450; sleep 7; shot a$i; done
LIGHT=2; two book_ .BookWallpaperService music,remind b0 20; adb shell input tap 540 740; sleep 5; shot b1; adb shell input tap 360 450; sleep 7; shot b2; adb shell input tap 70 703; sleep 6; shot b3; adb shell input tap 360 1300; sleep 4; shot b4

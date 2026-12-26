adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
LIGHT=2; two book_ .BookWallpaperService agenda,remind,screen a0 20; adb shell input tap 360 450; sleep 3; shot a1; sleep 9; shot a2
LIGHT=1; two book_ .BookWallpaperService agenda,remind b0 20

adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
LIGHT=2; two rain_ .RainWallpaperService weather,agenda r0; adb shell input tap 360 500; for i in 1 2 3 4; do sleep 8; shot r$i; done
two tv_ .TvWallpaperService weather,agenda t0; adb shell input tap 640 790; for i in 1 2; do sleep 6; shot t$i; done
LIGHT=1; two book_ .BookWallpaperService screen,remind a0; adb shell input tap 480 1130; sleep 8; shot a1

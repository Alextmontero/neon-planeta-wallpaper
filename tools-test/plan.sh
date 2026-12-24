adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
LIGHT=1; two book_ .BookWallpaperService screen,system,weather a0 20; for i in 1 2; do adb shell input tap 360 600; sleep 9; shot a$i; done; sleep 50; shot a3
LIGHT=2; two tv_ .TvWallpaperService weather,agenda t0; adb shell input tap 360 700; sleep 9; shot t1
two cat_ .CatWallpaperService weather,agenda c0; adb shell input tap 410 730; sleep 14; shot c1
two rain_ .RainWallpaperService weather,agenda r0; adb shell input tap 360 500; sleep 9; shot r1

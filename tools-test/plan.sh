adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
MORE="<int name=\"cat_coat\" value=\"4\"/><int name=\"cat_wall\" value=\"8\"/><int name=\"cat_floor\" value=\"1\"/>"
LIGHT=2; two cat_ .CatWallpaperService weather d0 20; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 4; shot d$i; done

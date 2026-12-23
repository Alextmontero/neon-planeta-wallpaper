sed -n '1,7p' /dev/null
adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ # prefix service order shot wait
  adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
c(){ MORE="<int name=\"cat_coat\" value=\"$1\"/><int name=\"cat_wall\" value=\"$2\"/><int name=\"cat_floor\" value=\"$3\"/><boolean name=\"cat_match\" value=\"$4\"/>"; }
c 0 0 0 false; LIGHT=2; two cat_ .CatWallpaperService weather d0 20; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do sleep 5; shot d$i; done
LIGHT=1; two cat_ .CatWallpaperService weather n0 20; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do sleep 5; shot n$i; done
adb shell am start -n $P/.CatSettingsActivity; sleep 8; shot s1
read X Y <<< "$(tapid 'Suelo: A tu gusto' o)"; adb shell input tap $X $Y; sleep 4; shot s4

adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ # prefix service order shot wait
  adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  case $3 in music*) adb shell am start -n $P/.FakeMusic; sleep 5;; esac
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
for w in weather agenda remind screen; do two rain_ .RainWallpaperService $w r_$w; done
two book_ .BookWallpaperService remind b_remind; adb shell input tap 107 731; sleep 4; shot b_tick; adb shell input tap 360 944; sleep 6; shot b_add
for w in music sky weather; do two book_ .BookWallpaperService $w b_$w; done
two book_ .BookWallpaperService music,remind bm; adb shell input tap 360 895; sleep 3; shot bm1
LIGHT=2; two rain_ .RainWallpaperService agenda rd; two book_ .BookWallpaperService agenda,screen bd; adb shell input tap 360 420; for i in 0 1 2 3 4 5 6 7 8; do shot bd$i; done
LIGHT=1; two rain_ .RainWallpaperService sky,system rn; adb shell input tap 360 500; for i in 0 2 3 4 5 6 7 8 9; do shot rn$i; done
LIGHT=0; two cat_ .CatWallpaperService weather,agenda c0 14; adb shell input tap 410 730; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do shot c$i; done
two tv_ .TvWallpaperService weather z_tv; two jp_ .InkWallpaperService weather z_jp; two "" .NeonWallpaperService weather z_neon
adb shell cat $D/neon.xml > shots/prefs.txt

adb shell wm size 720x1544; adb shell wm density 280; sleep 6
prev(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed weather
adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep 25; }
prev cat_ .CatWallpaperService; shot l0
adb shell input tap 330 960; for i in 1 2 3 4 5 6 7 8 9; do sleep 3; shot l$i; done; sleep 15; shot l10
adb shell input tap 340 720; sleep 12; shot l11; sleep 15; shot l12
prev tv_ .TvWallpaperService; shot t0
adb shell input tap 577 795; for i in 1 2 3 4; do sleep 1; shot t$i; done; sleep 6; shot t5
adb shell input tap 454 795; sleep 1; shot t6; sleep 6; shot t7
adb shell input tap 454 795; sleep 8; shot t8
prev jp_ .InkWallpaperService; shot j0
prev "" .NeonWallpaperService; shot n0

for w in agenda remind screen sky; do WAIT=12 one cat_ .CatWallpaperService $w c_$w; done
adb shell am start -n $P/.CatSettingsActivity; sleep 22; shot settings
adb shell input swipe 700 2500 700 700 300; sleep 5; shot settings2
adb shell am start -n $P/.GalleryActivity; sleep 8; adb shell input swipe 700 2500 700 700 300; sleep 5; shot gallery
LIGHT=2 one cat_ .CatWallpaperService weather c_day
adb shell input tap 720 2820; sleep 8; shot dialog
tapid "inicio|home" both > xy; read x y < xy; echo "BOTH $x $y"; [ -n "$x" ] && adb shell input tap $x $y; sleep 14
adb shell input keyevent HOME; sleep 20; shot live1
adb shell input tap 330 2010; sleep 4; shot live2; for i in 3 4 5 6; do sleep 7; shot live$i; done
WAIT=12 one tv_ .TvWallpaperService agenda v_agenda
WAIT=12 one tv_ .TvWallpaperService screen v_screen

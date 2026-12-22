for w in weather agenda remind screen sky system music; do one cat_ .CatWallpaperService $w c_$w; done
adb shell am start -n $P/.CatSettingsActivity; sleep 6; shot settings
adb shell am start -n $P/.GalleryActivity; sleep 6; shot gallery
WAIT=20 one cat_ .CatWallpaperService agenda live0
tapid "set wallpaper|set_wallpaper|establecer" set > xy; read x y < xy; echo "SET $x $y"; adb shell input tap $x $y; sleep 5
tapid "home screen" both > xy; read x y < xy; echo "BOTH $x $y"; [ -n "$x" ] && adb shell input tap $x $y; sleep 10
adb shell input keyevent HOME; sleep 15; shot live1
adb shell input tap 420 2300; sleep 4; shot live2; sleep 4; shot live3; sleep 5; shot live4; sleep 20; shot live5; sleep 30; shot live6
LIGHT=1 one cat_ .CatWallpaperService sky c_day
one tv_ .TvWallpaperService weather v_weather

for w in weather agenda remind screen sky system music; do one tv_ .TvWallpaperService $w v_$w; done
adb shell am start -n $P/.TvSettingsActivity; sleep 5; shot settings
adb shell am start -n $P/.GalleryActivity; sleep 5; shot gallery

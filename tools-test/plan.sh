prev(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P
adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$1; sleep ${2:-40}; }
# as on a phone that has just installed it: no settings at all
adb shell rm -f $D/neon.xml; adb shell input keyevent HOME; adb shell am force-stop $P
prev .CatWallpaperService 60; shot n0; sleep 30; shot n1
adb shell am start -n $P/.CatSettingsActivity; sleep 15; for i in 1 2 3; do adb shell input swipe 700 2700 700 300 200; sleep 2; done; shot n2; adb shell cat $D/neon.xml
brk(){ cat > neon.xml <<X
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><string name="test_break">$1</string></map>
X
adb shell am force-stop $P; adb push neon.xml $D/neon.xml; adb shell chown $U:$U $D/neon.xml; adb shell chmod 660 $D/neon.xml; adb shell restorecon -R $D; }
brk cat.frag; prev .CatWallpaperService; shot b0
brk cat.frag,cat_plain.frag,eye.frag,shadow.frag; prev .CatWallpaperService; shot b1
brk back.frag; prev .CatWallpaperService 20; shot b2
brk ""; prev .TvWallpaperService 20; shot b3

adb shell wm size 720x1544; adb shell wm density 280; sleep 6
prev(){ adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed weather
adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep 25; }
prev tv_ .TvWallpaperService; shot t0
adb shell input tap 454 795; sleep 1; shot t1; sleep 8; shot t2
adb shell input tap 454 795; sleep 8; shot t3
adb shell input tap 577 795; sleep 8; shot t4
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 9
sed -i 's/ambient" value="false"/ambient" value="true"/' tools-test/run.sh
seed(){
cat > neon.xml <<X
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><boolean name="cat_ambient" value="true"/><int name="cat_light" value="2"/><int name="cat_coat" value="1"/><string name="place">Toledo</string><float name="lat" value="39.86"/><float name="lon" value="-4.02"/><string name="cat_order">system</string></map>
X
adb push neon.xml $D/neon.xml; adb shell chown $U:$U $D/neon.xml; adb shell chmod 660 $D/neon.xml; adb shell restorecon -R $D; }
prev cat_ .CatWallpaperService; shot l0; for i in 1 2 3 4 5; do sleep 30; shot l$i; done

adb shell wm size 720x1544; adb shell wm density 280; sleep 5
two(){ # prefix service order shot wait
  adb shell am force-stop com.android.wallpaper.livepicker; adb shell am force-stop $P; PX=$1 seed $3
  case $3 in music*) adb shell am start -n $P/.FakeMusic; sleep 5;; esac
  adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $P/$2; sleep ${5:-16}
  adb shell input tap 523 120; sleep 4; shot $4; }
c(){ MORE="<int name=\"cat_coat\" value=\"$1\"/><int name=\"cat_wall\" value=\"$2\"/><int name=\"cat_floor\" value=\"$3\"/><boolean name=\"cat_match\" value=\"$4\"/>"; }
c 0 0 0 false; LIGHT=2; two cat_ .CatWallpaperService weather,agenda d0 14; adb shell input tap 410 730; for i in 1 2 3 4 5 6 7 8; do shot d$i; done
c 4 8 2 false; two cat_ .CatWallpaperService weather a0; for i in 1 2 3; do sleep 6; shot a$i; done
c 9 6 6 true; two cat_ .CatWallpaperService agenda b0; for i in 1 2 3; do sleep 6; shot b$i; done
LIGHT=1; c 6 3 1 false; two cat_ .CatWallpaperService agenda,sky n0 14; adb shell input tap 410 730; for i in 1 2 3 4 5 6 7 8; do shot n$i; done
c 5 5 5 true; two cat_ .CatWallpaperService screen m0; shot m1
c 0 0 0 false; adb shell am force-stop $P; PX=cat_ seed weather
adb shell am start -n $P/.CatSettingsActivity; sleep 8; shot s1
tapid "Gato: Marrón" g; read X Y <<< "$(tapid 'Gato: Marrón' g)"; adb shell input tap $X $Y; sleep 2
adb shell input swipe 350 1200 350 800 400; sleep 2; shot s2
read X Y <<< "$(tapid 'Pared: Crema|Pared: Terracota' w)"; adb shell input tap $X $Y; sleep 2
read X Y <<< "$(tapid 'Suelo: Miel' f)"; adb shell input tap $X $Y; sleep 2; adb shell input swipe 350 600 350 1000 400; sleep 2; shot s3
read X Y <<< "$(tapid 'Pared: Salvia' v)"; adb shell input swipe 600 $Y 100 $Y 200; sleep 1; adb shell input swipe 600 $Y 100 $Y 200; sleep 2
read X Y <<< "$(tapid 'Pared: A tu gusto' o)"; adb shell input tap $X $Y; sleep 4; shot s4; adb shell input tap 400 1240; sleep 2; shot s5
read X Y <<< "$(tapid 'GUARDAR' k)"; adb shell input tap $X $Y; sleep 3; shot s6
adb shell cat $D/neon.xml > shots/prefs.txt

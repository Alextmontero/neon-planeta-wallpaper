# test only: an activity that owns a playing media session, so the music widget has something to show
import re
open('app/src/main/java/com/alex/neonplaneta/FakeMusic.kt','w').write('''package com.alex.neonplaneta
import android.app.Activity
import android.graphics.*
import android.media.MediaMetadata
import android.media.session.*
import android.os.Bundle
class FakeMusic : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val art = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Canvas(art).apply { drawColor(Color.rgb(40, 60, 120)); drawCircle(200f, 240f, 110f, Paint().apply { color = Color.rgb(250, 170, 60) }) }
        keep = MediaSession(applicationContext, "t").apply {
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "La bicicleta azul de verano")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Grupo de prueba").putLong(MediaMetadata.METADATA_KEY_DURATION, 238000L)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build())
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 60000L, 1f).setActions(PlaybackState.ACTION_PAUSE).build())
            isActive = true
        }
    }
    companion object { var keep: MediaSession? = null }
}
''')
p='app/src/main/AndroidManifest.xml'; s=open(p).read()
open(p,'w').write(s.replace('</application>','<activity android:name=".FakeMusic" android:exported="true"/></application>'))

p='app/src/main/java/com/alex/neonplaneta/ScreenTime.kt'; s=open(p).read(); a='        unlocks = unl\n'; assert a in s
s=s.replace(a,a+'        top = listOf(AppUse("a","WhatsApp",4_500_000L),AppUse("b","Instagram",3_100_000L),AppUse("c","YouTube",2_400_000L),AppUse("d","Microsoft Teams",900_000L)); todayMs = 11_460_000L; unlocks = 63\n')
open(p,'w').write(s)
# the picker's preview forwards touches, not home-screen taps: turn one into the other
p='app/src/main/java/com/alex/neonplaneta/SceneWallpaperService.kt'; s=open(p).read()
a='        private fun tap(x: Float, y: Float) {'; assert a in s
s=s.replace(a,'''        override fun onTouchEvent(e: android.view.MotionEvent) { if (e.action == android.view.MotionEvent.ACTION_UP) { android.util.Log.i("SceneTest", "tap ${e.x} ${e.y}"); onCommand(WallpaperManager.COMMAND_TAP, e.x.toInt(), e.y.toInt(), 0, null, false) } }
'''+a)
i=s.index('            super.onCreate(')
j=s.index('\n',i); s=s[:j]+'\n            setTouchEventsEnabled(true)'+s[j:]
open(p,'w').write(s)

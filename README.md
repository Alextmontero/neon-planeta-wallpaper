# Neon Planeta

Fondo de pantalla animado para Android (Galaxy S23 Ultra, QHD+): el planeta neón en vídeo con un reproductor
de música dibujado dentro del monitor (portada difuminada, título, progreso fluido, botones) y un visualizador real.

## Descargar
En la pestaña **Releases** de este repositorio está siempre la última `NeonPlaneta.apk`, compilada automáticamente
por GitHub Actions en cada cambio.

## Puesta en marcha
1. Instala la APK (Android pedirá permitir instalar apps de esta fuente).
2. Abre **Neon Planeta** y sigue los 3 pasos: acceso a la música, permiso del visualizador y poner como fondo.

## Cómo está hecho
- `NeonWallpaperService`: servicio de fondo animado con OpenGL ES 2; se pausa por completo cuando no se ve.
- `NeonRenderer`: vídeo decodificado por hardware + tarjeta + barra de progreso y visualizador a la tasa del vídeo.
- `MusicTracker`: sesión multimedia activa (Spotify, etc.), posición interpolada y controles.
- `AudioBands`: visualizador de 8 bandas con la API `Visualizer` de Android.
- `CardPainter`: dibuja el diseño "Neon Music" (fuentes Fira Sans, licencia OFL).

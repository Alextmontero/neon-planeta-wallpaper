package com.alex.neonplaneta

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * GL helpers shared by the wallpaper and the settings preview:
 * video / texture / transition programs, all with the colour-theme remap built in.
 * Rectangles are given in normalized device coordinates (left, top, right, bottom).
 */
class GlKit {
    private var progOes = 0
    private var prog2d = 0
    private var progTrans = 0
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private var themeOn = false
    private val colA = FloatArray(3)
    private val colB = FloatArray(3)

    fun init() {
        progOes = build(VS, "#extension GL_OES_EGL_image_external : require\n" + HEADER + FS_OES)
        prog2d = build(VS, HEADER + FS_2D)
        progTrans = build(VS, HEADER + FS_TRANS)
    }

    fun setTheme(on: Boolean, a: Int, b: Int) {
        themeOn = on
        colA[0] = Color.red(a) / 255f; colA[1] = Color.green(a) / 255f; colA[2] = Color.blue(a) / 255f
        colB[0] = Color.red(b) / 255f; colB[1] = Color.green(b) / 255f; colB[2] = Color.blue(b) / 255f
    }

    private fun applyTheme(prog: Int, themed: Boolean) {
        GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uThemeOn"), if (themed && themeOn) 1f else 0f)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(prog, "uColA"), 1, colA, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(prog, "uColB"), 1, colB, 0)
    }

    fun drawVideo(tex: Int, texMatrix: FloatArray, bright: Float) {
        GLES20.glUseProgram(progOes)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(progOes, "uTex"), 1, false, texMatrix, 0)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(progOes, "sTex"), 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(progOes, "uBright"), bright)
        applyTheme(progOes, true)
        // video texture coords have (0,0) at the bottom-left
        put(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)
        bind(progOes, IDENTITY)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    fun drawTex(tex: Int, l: Float, t: Float, r: Float, b: Float, tint: FloatArray, themed: Boolean) {
        GLES20.glUseProgram(prog2d)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog2d, "sTex"), 0)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(prog2d, "uTint"), 1, tint, 0)
        applyTheme(prog2d, themed)
        rect(l, t, r, b)
        bind(prog2d, IDENTITY)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /**
     * Transition between two panel textures.
     * sizeW/sizeH: texture size in design pixels; margin: glow margin around the card (design px).
     */
    fun drawTrans(
        old: Int, new: Int, l: Float, t: Float, r: Float, b: Float,
        style: Int, p: Float, timeSec: Float, sizeW: Float, sizeH: Float, margin: Float, themed: Boolean,
    ) {
        val pr = progTrans
        GLES20.glUseProgram(pr)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, old)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(pr, "uOld"), 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, new)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(pr, "uNew"), 1)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(pr, "uP"), p)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(pr, "uStyle"), style.toFloat())
        GLES20.glUniform1f(GLES20.glGetUniformLocation(pr, "uTime"), timeSec)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(pr, "uSize"), sizeW, sizeH)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(pr, "uMargin"), margin)
        applyTheme(pr, themed)
        rect(l, t, r, b)
        bind(pr, IDENTITY)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun rect(l: Float, t: Float, r: Float, b: Float) = put(l, b, 0f, 1f, r, b, 1f, 1f, l, t, 0f, 0f, r, t, 1f, 0f)

    private fun put(vararg v: Float) {
        quad.clear(); quad.put(v)
    }

    @Suppress("UNUSED_PARAMETER")
    private fun bind(prog: Int, unused: Int) {
        val aPos = GLES20.glGetAttribLocation(prog, "aPos")
        val aUv = GLES20.glGetAttribLocation(prog, "aUv")
        quad.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aPos)
        quad.position(2)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aUv)
        quad.position(0)
    }

    private fun build(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) android.util.Log.e("NeonPlaneta", "shader: " + GLES20.glGetShaderInfoLog(s))
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        private const val IDENTITY = 0
        val WHITE = floatArrayOf(1f, 1f, 1f, 1f)

        fun genTextures(n: Int): IntArray {
            val ids = IntArray(n)
            GLES20.glGenTextures(n, ids, 0)
            return ids
        }

        fun setParams(target: Int) {
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun upload(tex: Int, bmp: Bitmap) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            setParams(GLES20.GL_TEXTURE_2D)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        }

        fun uploadAndRecycle(tex: Int, bmp: Bitmap) {
            upload(tex, bmp); bmp.recycle()
        }

        /** Paints a panel (UI layer, or its photo layer if it has one) at the given scale. */
        fun paintPanel(panel: Panel, index: Int, count: Int, scale: Float, photo: Boolean): Bitmap? {
            if (photo && !panel.hasPhoto) return null
            val bw = max(2, ((Layout.CARD_W + 2 * Layout.CARD_MARGIN) * scale).toInt())
            val bh = max(2, ((Layout.CARD_H + 2 * Layout.CARD_MARGIN) * scale).toInt())
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.scale(scale, scale)
            c.translate(Layout.CARD_MARGIN, Layout.CARD_MARGIN)
            try {
                if (photo) panel.drawPhoto(c) else {
                    panel.draw(c)
                    Neon.dots(c, index, count)
                }
            } catch (_: Exception) { }
            return bmp
        }

        fun emptyBitmap(): Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

        fun barBitmap(): Bitmap {
            val b = Bitmap.createBitmap(60, 200, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(12f, 0f, 0f, 0xBBFFFFFF.toInt()) }
            Canvas(b).drawRoundRect(RectF(21f, 21f, 39f, 179f), 9f, 9f, p)
            return b
        }

        fun dotBitmap(): Bitmap {
            val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(14f, 0f, 0f, 0xCCFFFFFF.toInt()) }
            Canvas(b).drawCircle(32f, 32f, 13f, p)
            return b
        }

        fun gradientBitmap(): Bitmap {
            val b = Bitmap.createBitmap(256, 8, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 256f, 0f, 0xFF7DF9FF.toInt(), 0xFFFF4FD8.toInt(), Shader.TileMode.CLAMP)
            }
            Canvas(b).drawRoundRect(RectF(0f, 0f, 256f, 8f), 4f, 4f, p)
            return b
        }

        fun ringBitmap(): Bitmap {
            val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 5f; color = 0xFF7DF9FF.toInt()
                setShadowLayer(12f, 0f, 0f, 0xDD7DF9FF.toInt())
            }
            Canvas(b).drawCircle(128f, 128f, 108f, p)
            return b
        }

        private const val VS = """
attribute vec4 aPos;
attribute vec2 aUv;
uniform mat4 uTex;
varying vec2 vUv;
void main() {
    gl_Position = aPos;
    vUv = aUv;
}
"""

        private const val HEADER = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform float uThemeOn;
uniform vec3 uColA;
uniform vec3 uColB;
vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}
vec3 recolor(vec3 rgb) {
    vec3 hsv = rgb2hsv(rgb);
    float h = hsv.x * 360.0;
    float t = clamp((h - 185.0) / 115.0, 0.0, 1.0);
    if (h < 120.0) t = 1.0;
    vec3 tgt = mix(uColA, uColB, t);
    vec3 col = tgt / (max(max(tgt.r, tgt.g), tgt.b) + 0.001) * hsv.z;
    vec3 nw = mix(col, rgb, 1.0 - hsv.y);
    return mix(rgb, nw, clamp(hsv.y * 2.5, 0.0, 1.0));
}
vec4 themed(vec4 c) {
    if (uThemeOn < 0.5 || c.a < 0.003) return c;
    return vec4(recolor(c.rgb / c.a) * c.a, c.a);
}
"""

        private const val FS_OES = """
varying vec2 vUv;
uniform samplerExternalOES sTex;
uniform mat4 uTex;
uniform float uBright;
void main() {
    vec2 uv = (uTex * vec4(vUv, 0.0, 1.0)).xy;
    vec4 c = themed(texture2D(sTex, uv));
    gl_FragColor = vec4(c.rgb * uBright, 1.0);
}
"""

        private const val FS_2D = """
varying vec2 vUv;
uniform sampler2D sTex;
uniform vec4 uTint;
void main() {
    gl_FragColor = themed(texture2D(sTex, vUv)) * uTint;
}
"""

        private const val FS_TRANS = """
varying vec2 vUv;
uniform sampler2D uOld;
uniform sampler2D uNew;
uniform float uP;
uniform float uStyle;
uniform float uTime;
uniform vec2 uSize;
uniform float uMargin;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

vec4 smpOld(vec2 uv) {
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec4(0.0);
    return themed(texture2D(uOld, uv));
}
vec4 smpNew(vec2 uv) {
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec4(0.0);
    return themed(texture2D(uNew, uv));
}
float lineGlow(float dpx) { return (1.0 - smoothstep(2.5, 6.0, dpx)) + 0.55 * exp(-dpx / 16.0); }

void main() {
    vec2 uv = vUv;
    float p = uP;
    vec2 px = uv * uSize;
    float inX = step(uMargin, px.x) * step(px.x, uSize.x - uMargin);
    float inY = step(uMargin, px.y) * step(px.y, uSize.y - uMargin);
    vec4 col = vec4(0.0);

    if (uStyle < 0.5) {
        // CRT: squash into a line, then open
        float line = 0.0;
        float lw = 1.0;
        if (p < 0.35) {
            float q = p / 0.35;
            float sy = 1.0 - 0.985 * q * q;
            col = smpOld(vec2(uv.x, (uv.y - 0.5) / sy + 0.5)) * (1.0 + 1.6 * q);
            line = q;
        } else if (p < 0.5) {
            float q = (p - 0.35) / 0.15;
            line = 1.0;
            lw = 1.0 - 0.45 * sin(q * 3.14159);
        } else {
            float q = (p - 0.5) / 0.5;
            float e = 1.0 - (1.0 - q) * (1.0 - q) * (1.0 - q);
            float sy = 0.015 + 0.985 * e;
            col = smpNew(vec2(uv.x, (uv.y - 0.5) / sy + 0.5)) * (2.6 - 1.6 * e);
            line = 1.0 - q;
        }
        float halfW = (uSize.x * 0.5 - uMargin) * lw;
        float lx = 1.0 - smoothstep(halfW - 6.0, halfW, abs(px.x - uSize.x * 0.5));
        float g = lineGlow(abs(px.y - uSize.y * 0.5)) * lx * line;
        col += vec4(vec3(0.85, 0.95, 1.0) * g, g);
    } else if (uStyle < 1.5) {
        // Glitch: shifted bands + RGB split + flicker
        float amp = 1.0 - abs(p - 0.5) * 2.0;
        float tq = floor(uTime * 24.0);
        float band = floor(uv.y * 26.0);
        float r = hash(vec2(band, tq));
        float off = (r - 0.5) * 0.22 * amp * step(0.3, r);
        float split = 0.012 * amp;
        bool useNew = p >= 0.5;
        if (hash(vec2(tq, 7.0)) < amp * 0.35) useNew = !useNew;
        vec2 u2 = vec2(uv.x + off, uv.y);
        vec4 cr;
        vec4 cg;
        vec4 cb;
        if (useNew) {
            cr = smpNew(u2 + vec2(split, 0.0)); cg = smpNew(u2); cb = smpNew(u2 - vec2(split, 0.0));
        } else {
            cr = smpOld(u2 + vec2(split, 0.0)); cg = smpOld(u2); cb = smpOld(u2 - vec2(split, 0.0));
        }
        col = vec4(cr.r, cg.g, cb.b, max(cg.a, max(cr.a, cb.a))) * (1.0 + 0.35 * amp);
    } else if (uStyle < 2.5) {
        // Scanner: a bright line sweeps down revealing the new panel
        float y = p * 1.06 - 0.03;
        col = uv.y < y ? smpNew(uv) : smpOld(uv);
        float g = lineGlow(abs(px.y - y * uSize.y)) * inX * step(0.001, p) * step(p, 0.999);
        col += vec4(vec3(0.67, 0.94, 1.0) * g, g);
    } else if (uStyle < 3.5) {
        // Pixels: random blocks flip to the new panel
        float r = hash(floor(px / 26.0));
        float edge = p * 1.2 - 0.1;
        col = r < edge ? smpNew(uv) : smpOld(uv);
        if (r >= edge && r < edge + 0.12) {
            vec4 m = mix(smpOld(uv), smpNew(uv), 0.5);
            col = m + vec4(0.10, 0.36, 0.44, 0.45) * inX * inY;
        }
    } else {
        // Hyperspace: zoom through with light streaks
        float amp = 1.0 - abs(p - 0.5) * 2.0;
        vec2 c = uv - 0.5;
        if (p < 0.5) {
            float q = p / 0.5;
            col = smpOld(c / (1.0 + 1.2 * q) + 0.5) * (1.0 - 0.85 * q);
        } else {
            float q = (p - 0.5) / 0.5;
            col = smpNew(c / (1.0 + 1.2 * (1.0 - q)) + 0.5) * (0.15 + 0.85 * q);
        }
        vec2 d = c * uSize;
        float ang = atan(d.y, d.x);
        float rad = length(d);
        float sec = ang * 19.0986;
        float h = hash(vec2(floor(sec), 3.0));
        float r0 = 70.0 + h * 260.0 + 320.0 * p;
        float len = 30.0 + 240.0 * amp;
        float on = step(0.55, h) * step(r0, rad) * step(rad, r0 + len);
        float thin = 1.0 - smoothstep(1.0, 2.5, abs(fract(sec) - 0.5) * rad * 0.05236);
        float g = on * thin * amp * inX * inY;
        col += vec4(vec3(0.6, 0.86, 1.0) * g, g);
    }
    gl_FragColor = clamp(col, 0.0, 1.0);
}
"""
    }
}

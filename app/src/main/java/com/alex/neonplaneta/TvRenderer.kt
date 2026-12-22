package com.alex.neonplaneta

import android.content.Context
import android.opengl.GLES30 as G
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** How the set behaves: a tuner knob with detents, static between stations, a tube that warms up. */
class TvSet {
    var t = 0f; private set
    var right = 0f; private set          // tuner, clockwise, radians
    private var rightV = 0f; private var rightTo = 0f
    var left = ON; private set           // on / off
    private var leftV = 0f; private var leftTo = ON
    var on = true; private set
    /** 0 dark .. 1 full picture. */
    var open = 0f; private set
    private var tune = -1f
    val tuning get() = tune >= 0f
    var noise = 0f; private set
    var tear = 0f; private set
    var roll = 0f; private set
    /** How much of the picture already belongs to the new station. */
    var which = 0f; private set
    var knock = 0f
    private var nextGlitch = 22f

    fun turn() { if (tune < 0f) { tune = 0f; rightTo += DETENT } }
    fun stop() { tune = -1f; noise = 0f; tear = 0f; roll = 0f; which = 0f; right = rightTo; rightV = 0f }
    fun power(v: Boolean) { on = v; leftTo = if (v) ON else OFF }
    /** Starts again from a cold tube. */
    fun coldStart() { open = 0f }

    /** True when a change of station has just finished. */
    fun step(dt: Float): Boolean {
        t += dt
        for (i in 0 until 4) {
            val h = dt / 4
            rightV += ((rightTo - right) * 620f - rightV * 30f) * h; right += rightV * h
            leftV += ((leftTo - left) * 620f - leftV * 30f) * h; left += leftV * h
        }
        open = (if (on) open + dt / (if (open < 0.35f) 0.28f else 0.55f) else open - dt / (if (open > 0.45f) 0.16f else 0.34f)).coerceIn(0f, 1f)
        knock *= exp(-dt * 7f)
        if (t > nextGlitch) { nextGlitch = t + 24f + Random.nextFloat() * 50f; knock = max(knock, 0.35f + Random.nextFloat() * 0.3f) }
        if (tune < 0f) return false
        tune += dt
        val u = tune
        val after = max(0f, u - 0.42f)
        val e = min(1f, u / 0.07f) * max(0f, 1f - after / 0.34f)
        noise = e * (0.80f + 0.20f * sin(u * 47f))
        tear = max(e, if (u > 0.42f) 0.9f * exp(-after * 7f) else 0f) * 0.9f
        roll = if (u < 0.42f) (u * 2.6f) % 1f else exp(-after * 9f) * 0.55f * cos(after * 16f)
        which = ((u - 0.24f) / 0.14f).coerceIn(0f, 1f)
        if (u > 1.25f) { stop(); return true }
        return false
    }

    /** The knurling repeats every ten degrees: where in that step an angle is. */
    fun phase(a: Float): Float { val k = -a / (Math.PI.toFloat() / 18f); return k - floor(k) }

    val moving get() = tuning || abs(right - rightTo) > 0.001f || abs(left - leftTo) > 0.001f || (on && open < 1f) || (!on && open > 0f) || knock > 0.01f

    companion object { const val DETENT = (Math.PI / 4).toFloat(); const val ON = -0.6f; const val OFF = -2.2f }
}

/** "Tele de los 80": a room lit by a lamp or by the window, and by whatever the tube is showing. */
class TvRenderer(ctx: Context) : SceneRenderer(ctx, "tv", 1024, 768) {

    private val set = TvSet()
    private val motes = Motes(34)
    private var moteVao = IntArray(2)
    private val barsNow = FloatArray(15)
    @Volatile private var askCold = false
    @Volatile var on = true
    private var dayNow = -1f
    private var life = 1f

    override val lively get() = switching || (!still() && set.moving) || (playing && on && curTag == 1)

    fun coldStart() { askCold = true }

    override fun setup() {
        prog("tv", "quad.vert", "tv.frag")
        prog("mote", "mote.vert", "mote.frag")
        for (n in listOf("night", "day", "glow", "knobs")) texs[n] = tex("$n.webp")
        texs["lut"] = lut("lut.png")
        moteVao = instanced(1 to 4)
    }

    override fun beginSwitch() { set.turn() }
    override fun skipSwitch() { set.stop() }
    override fun still() = !alive && life < 0.004f && !set.moving && abs(dayNow - day) < 0.002f

    /** A pat on the cabinet shakes the picture. */
    override fun touched(x: Float, y: Float) { set.knock = 1f }

    override fun step(dt: Float) {
        if (askCold) { askCold = false; set.coldStart() }
        if (set.on != on) set.power(on)
        life += ((if (alive) 1f else 0f) - life) * min(1f, dt * 1.6f)
        dayNow = if (dayNow < 0f) day else dayNow + (day - dayNow).coerceIn(-dt * 0.4f, dt * 0.4f)
        val b = bands?.takeIf { it.active }
        for (i in barsNow.indices) {
            val to = if (!playing) 0.06f else if (b != null) {
                val f = i / 14f * (AudioBands.BANDS - 1)
                val k = f.toInt().coerceIn(0, AudioBands.BANDS - 2)
                (b.levels[k] * (1 - (f - k)) + b.levels[k + 1] * (f - k)) * (0.90f + 0.20f * sin(time * 9f + i * 2.4f))
            } else 0.22f + 0.62f * abs(sin(time * (2.1f + i * 0.13f) + i * 1.7f) * cos(time * 1.3f + i * 0.6f))
            barsNow[i] += (to - barsNow[i]) * min(1f, dt * (if (to > barsNow[i]) 22f else 7f))
        }
        if (set.step(dt * if (set.tuning) speed else 1f)) endSwitch()
    }

    override fun draw() {
        G.glDisable(G.GL_BLEND)
        val p = use("tv")
        bind(p, "uNight", 0, texs["night"]!!)
        bind(p, "uDay", 1, texs["day"]!!)
        bind(p, "uGlow", 2, texs["glow"]!!)
        bind(p, "uKnobs", 3, texs["knobs"]!!)
        bind(p, "uCur", 4, curTex)
        bind(p, "uNext", 5, nextTex)
        bind(p, "uLut", 6, texs["lut"]!!, G.GL_TEXTURE_3D)
        val t = set.t
        val lamp = (1f - dayNow).pow(1.3f) * (1f - 0.02f * abs(sin(t * 0.9f) * sin(t * 2.3f)).pow(6) * life)
        G.glUniform1f(p["uT"], t)
        G.glUniform4f(p["uLight"], lamp, dayNow, life, 1f)
        G.glUniform4f(p["uTube"], set.open, 0f, set.noise, set.which)
        G.glUniform4f(p["uWob"], set.tear, set.roll, set.knock, life)
        G.glUniform4f(p["uTurn"], set.right, set.left, set.phase(set.right), set.phase(set.left))
        val n = set.noise
        val w = set.which
        val flick = 1f + 0.02f * sin(t * 31f) * sin(t * 17.3f) + n * 0.25f * (Random.nextFloat() - 0.5f)
        val k = 2f * flick * set.open * set.open
        val a = curMean; val b = nextMean
        fun c(i: Int) = ((a[i] * (1 - w) + b[i] * w) * (1 - n) + 0.13f * n) * k
        G.glUniform3f(p["uTint"], c(0), c(1), c(2))
        G.glUniform2f(p["uBarsOn"], if (curTag == 1) 1f else 0f, if (nextTag == 1) 1f else 0f)
        G.glUniform1fv(p["uBars"], 15, barsNow, 0)
        rect(p, 0f, 0f, DW, DH)

        if (life > 0.01f) {
            G.glEnable(G.GL_BLEND)
            G.glBlendFunc(G.GL_ONE, G.GL_ONE)
            val m = use("mote")
            G.glUniform4fv(m["uView"], 1, view, 0)
            G.glUniform3f(m["uCol"], (lamp * 0.30f + dayNow * 0.26f) * life, (lamp * 0.20f + dayNow * 0.24f) * life, (lamp * 0.11f + dayNow * 0.20f) * life)
            fb.clear()
            motes.put(fb, t)
            fb.position(0)
            G.glBindVertexArray(moteVao[0])
            G.glBindBuffer(G.GL_ARRAY_BUFFER, moteVao[1])
            G.glBufferData(G.GL_ARRAY_BUFFER, motes.count * 16, fb, G.GL_STREAM_DRAW)
            G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, motes.count)
        }
    }

    companion object {
        fun onTuner(x: Float, y: Float) = hypot(x - 1154f, y - 1589f) < 135f
        fun onPower(x: Float, y: Float) = hypot(x - 908f, y - 1589f) < 110f
        fun onCabinet(x: Float, y: Float) = x in 105f..1335f && y in 535f..1770f

        /** Position on the glass in widget units, or null. Same projection as tv.frag. */
        fun onGlass(x: Float, y: Float): FloatArray? {
            val n = hypot(7.6f, 0.71f)
            val fy = 7.6f / n; val fz = -0.71f / n
            val f = 127f / 36f
            val u = (x - 720f) / 1440f; val v = (1544f - y) / 1440f
            val dx = u; val dy = fy * f - fz * v; val dz = fz * f + fy * v
            var qx = 0f; var qy = 0f
            repeat(3) {
                val yy = -0.509f - 0.062f * (1f - (qx * qx + qy * qy) / 1.75f)
                val s = (yy + 7.6f) / dy
                qx = dx * s / 0.71f; qy = (1.05f + dz * s - 1.12f) / 0.54f
            }
            if ((abs(qx).pow(5) + abs(qy).pow(5)).pow(0.2f) > 1f) return null
            return floatArrayOf((qx * 0.5f + 0.5f) * 1024f, (0.5f - qy * 0.5f) * 768f)
        }
    }
}

package com.alex.neonplaneta

import android.content.Context
import android.opengl.GLES30 as G
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** "El gato": a room, a woven rug that carries the widget, and a cat that lives in it. The cat is drawn from its skeleton, hair by hair. */
class CatRenderer(ctx: Context) : SceneRenderer(ctx, "cat", 1120, 1000) {

    private class Light(val dir: V3, val key: FloatArray, val sky: FloatArray, val ground: FloatArray, val rim: FloatArray, val dark: Float, val pen: Float)

    companion object {
        private const val SHELLS = 5
        private const val MAP = 768
        private const val HOR = -792f
        private const val FOC = 5760f
        private val HEAD = floatArrayOf(18.7f, 0f, 29.3f)
        private const val HS = 1.30f
        private val RIM_DIR = V3(-0.7f, 0.5f, 0.6f).unit()
        private val LAMP = Light(V3(-1.9f, -2.3f, 2.55f).unit(), floatArrayOf(2.4f, 1.55f, 0.82f), floatArrayOf(0.22f, 0.18f, 0.155f), floatArrayOf(0.14f, 0.08f, 0.045f), floatArrayOf(0.75f, 0.48f, 0.26f), 0.72f, 0.10f)
        private val SUN = Light(V3(-0.80f, -0.45f, 0.75f).unit(), floatArrayOf(2.6f, 2.25f, 1.8f), floatArrayOf(0.46f, 0.51f, 0.60f), floatArrayOf(0.30f, 0.24f, 0.18f), floatArrayOf(0.55f, 0.58f, 0.62f), 0.74f, 0.030f)
        private val SHELF = arrayOf(floatArrayOf(Room.SHELF1, -0.95f, 0.60f), floatArrayOf(Room.SHELF2, -0.60f, 0.95f))

        /** Position on the rug in widget units, or null. Same bend as rug.frag. */
        fun onRug(x: Float, y: Float): FloatArray? {
            if (y < 1650f) return null
            val yy = FOC * Room.EYE / (y - HOR)
            val xx = (x - 720f) * yy / FOC
            if (abs(xx) > Room.RUG_X || yy > Room.RUG_FAR || yy < Room.RUG_NEAR) return null
            val t = (Room.RUG_FAR - yy) / (Room.RUG_FAR - Room.RUG_NEAR)
            val p = (1 / yy - 1 / Room.RUG_FAR) / (1 / Room.RUG_NEAR - 1 / Room.RUG_FAR)
            return floatArrayOf((xx / Room.RUG_X * 0.5f + 0.5f) * 1120f, (t + (p - t) * 0.6f) * 1000f)
        }
    }

    override val needsDepth = true
    override val neverBlack = true
    @Volatile var coat = 0
    /** The paint of the wall, the floor and the shelves, against the one in the picture. */
    @Volatile var wall = floatArrayOf(1f, 1f, 1f)
    @Volatile var floor = floatArrayOf(1f, 1f, 1f)
    @Volatile var wood = floatArrayOf(1f, 1f, 1f)
    fun repainted() { calm = 0f }
    private val brain = CatBrain(System.nanoTime().toInt())
    /** Where the cat is on the design plane: x, y, radius for some of its parts. */
    @Volatile private var outline = FloatArray(0)
    private var life = 1f
    private var dayNow = -1f
    private var calm = 0f

    private var catVao = 0; private var catCount = 0
    private var ballVao = 0; private var ballCount = 0
    private var rugVao = 0; private var rugCount = 0
    private var threadVao = 0; private var threadBuf = 0
    private val threadData = ByteBuffer.allocateDirect(Yarn.POINTS * 40).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var hairVao = 0; private var hairCount = 0
    private var shadeTex = 0; private var shadeFbo = 0
    private var moteVao = IntArray(2)
    private val motes = Motes(26, 3)
    private val sun = FloatArray(16)
    private val edge = 0.55f

    override val lively get() = switching || brain.moving

    fun onCat(x: Float, y: Float): Boolean {
        val o = outline
        for (i in o.indices step 3) if (hypot(x - o[i], y - o[i + 1]) < o[i + 2] + 28f) return true
        return false
    }

    // ================================================================= setup

    override fun setup() {
        inserts["//COAT"] = String(asset("coat.glsl"))
        prog("back", "quad.vert", "back.frag")
        prog("rug", "rug.vert", "rug.frag")
        // the room and the widget come first: whatever else fails, they stay
        tryProg("soft", "quad.vert", "soft.frag")
        tryProg("shadow", "quad.vert", "shadow.frag")
        if (!tryProg("cat", "cat.vert", "cat.frag")) tryProg("cat", "cat.vert", "cat_plain.frag")
        tryProg("eye", "eye.vert", "eye.frag")
        tryProg("hair", "hair.vert", "hair.frag")
        brain.crawls = tryProg("over", "rug_over.vert", "rug.frag")
        tryProg("yarn", "yarn.vert", "yarn.frag")
        tryProg("thread", "thread.vert", "thread.frag")
        tryProg("air", "quad.vert", "air.frag")
        tryProg("mote", "mote.vert", "mote.frag")
        for (n in listOf("night", "day", "lamp", "sun", "mask")) texs[n] = tex("$n.webp")
        texs["lut"] = lut("lut.png")
        moteVao = instanced(1 to 4)
        mesh(); balls(); rug(); thread(); hairs(); shade()
    }

    private fun buffer(target: Int, bytes: ByteBuffer, size: Int) {
        val b = IntArray(1)
        G.glGenBuffers(1, b, 0)
        G.glBindBuffer(target, b[0])
        G.glBufferData(target, size, bytes, G.GL_STATIC_DRAW)
    }
    private fun vao(): Int { val a = IntArray(1); G.glGenVertexArrays(1, a, 0); G.glBindVertexArray(a[0]); return a[0] }
    private fun floats(v: FloatArray): ByteBuffer { val b = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()); b.asFloatBuffer().put(v); return b }
    private fun shorts(v: ShortArray): ByteBuffer { val b = ByteBuffer.allocateDirect(v.size * 2).order(ByteOrder.nativeOrder()); b.asShortBuffer().put(v); return b }

    private fun mesh() {
        val raw = asset("cat.bin")
        val b = ByteBuffer.allocateDirect(raw.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put(raw).position(0)
        val nv = b.getInt(0); catCount = b.getInt(4)
        catVao = vao()
        b.position(12)
        buffer(G.GL_ARRAY_BUFFER, b.slice(), nv * 32)
        fun at(i: Int, n: Int, type: Int, norm: Boolean, o: Int) { G.glEnableVertexAttribArray(i); G.glVertexAttribPointer(i, n, type, norm, 32, o) }
        at(0, 3, G.GL_FLOAT, false, 0); at(1, 4, G.GL_BYTE, true, 12); at(2, 4, G.GL_BYTE, true, 16)
        at(3, 4, G.GL_UNSIGNED_BYTE, false, 20); at(4, 4, G.GL_UNSIGNED_BYTE, true, 24); at(5, 4, G.GL_UNSIGNED_BYTE, true, 28)
        b.position(12 + nv * 32)
        buffer(G.GL_ELEMENT_ARRAY_BUFFER, b.slice(), catCount * 2)
    }

    private fun balls() {
        val n = 20; val m = 28
        val v = ArrayList<Float>(); val ix = ArrayList<Short>()
        for (i in 0..n) for (j in 0..m) {
            val t = PI.toFloat() * i / n; val f = 2 * PI.toFloat() * j / m
            v.add(sin(t) * cos(f)); v.add(sin(t) * sin(f)); v.add(cos(t))
        }
        for (i in 0 until n) for (j in 0 until m) { val q = i * (m + 1) + j; for (k in intArrayOf(q, q + m + 1, q + 1, q + 1, q + m + 1, q + m + 2)) ix.add(k.toShort()) }
        ballVao = vao(); ballCount = ix.size
        buffer(G.GL_ARRAY_BUFFER, floats(v.toFloatArray()), v.size * 4)
        G.glEnableVertexAttribArray(0); G.glVertexAttribPointer(0, 3, G.GL_FLOAT, false, 0, 0)
        buffer(G.GL_ELEMENT_ARRAY_BUFFER, shorts(ix.toShortArray()), ix.size * 2)
    }

    private fun rug() {
        val nx = 24; val ny = 150
        val v = FloatArray((nx + 1) * (ny + 1) * 2); val ix = ShortArray(nx * ny * 6)
        var k = 0
        for (j in 0..ny) for (i in 0..nx) { v[k++] = i / nx.toFloat(); v[k++] = -0.019f + 1.038f * j / ny }
        k = 0
        for (j in 0 until ny) for (i in 0 until nx) { val q = j * (nx + 1) + i; for (z in intArrayOf(q, q + 1, q + nx + 1, q + 1, q + nx + 2, q + nx + 1)) ix[k++] = z.toShort() }
        rugVao = vao(); rugCount = ix.size
        buffer(G.GL_ARRAY_BUFFER, floats(v), v.size * 4)
        G.glEnableVertexAttribArray(0); G.glVertexAttribPointer(0, 2, G.GL_FLOAT, false, 0, 0)
        buffer(G.GL_ELEMENT_ARRAY_BUFFER, shorts(ix), ix.size * 2)
    }

    private fun thread() {
        threadVao = vao()
        val b = IntArray(1); G.glGenBuffers(1, b, 0); threadBuf = b[0]
        G.glBindBuffer(G.GL_ARRAY_BUFFER, threadBuf)
        G.glBufferData(G.GL_ARRAY_BUFFER, Yarn.POINTS * 40, null, G.GL_STREAM_DRAW)
        G.glEnableVertexAttribArray(0); G.glVertexAttribPointer(0, 4, G.GL_FLOAT, false, 20, 0)
        G.glEnableVertexAttribArray(1); G.glVertexAttribPointer(1, 1, G.GL_FLOAT, false, 20, 16)
    }

    private fun hairs() {
        val h = ArrayList<Float>()
        fun one(x: Float, y: Float, z: Float, w: Float, dx: Float, dy: Float, dz: Float) { for (f in floatArrayOf(HEAD[0] + HS * x, HS * y, HEAD[2] + HS * z, w, dx, dy, dz)) h.add(f) }
        for (s in floatArrayOf(1f, -1f)) {
            for (i in 0 until 9) { val r = i % 3; val q = i / 3; one(3.5f - 0.28f * r, s * (0.95f + 0.22f * r), -0.80f - 0.30f * q, 1.6f, (-0.15f + 0.25f * (1 - r)) * 6.2f, s * (5.6f - 0.4f * r), (0.9f - 0.95f * q + 0.15f * r) * 1.3f) }
            for (i in 0 until 3) one(2.3f, s * (1.35f + 0.18f * i), 2.05f, 1.3f, 1f, s * (1f + 0.5f * i), 3f - 0.4f * i)
        }
        hairCount = h.size / 7
        hairVao = vao()
        val strip = FloatArray(36) { val i = it / 4; when (it % 4) { 0 -> 0f; 1 -> i / 8f; 2 -> 1f; else -> i / 8f } }
        buffer(G.GL_ARRAY_BUFFER, floats(strip), 144)
        G.glEnableVertexAttribArray(0); G.glVertexAttribPointer(0, 2, G.GL_FLOAT, false, 0, 0)
        buffer(G.GL_ARRAY_BUFFER, floats(h.toFloatArray()), h.size * 4)
        G.glEnableVertexAttribArray(1); G.glVertexAttribPointer(1, 4, G.GL_FLOAT, false, 28, 0); G.glVertexAttribDivisor(1, 1)
        G.glEnableVertexAttribArray(2); G.glVertexAttribPointer(2, 3, G.GL_FLOAT, false, 28, 16); G.glVertexAttribDivisor(2, 1)
    }

    private fun shade() {
        shadeTex = newTex(mip = false)
        G.glTexStorage2D(G.GL_TEXTURE_2D, 1, G.GL_DEPTH_COMPONENT24, MAP, MAP)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_COMPARE_MODE, G.GL_COMPARE_REF_TO_TEXTURE)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_COMPARE_FUNC, G.GL_LEQUAL)
        val f = IntArray(1)
        G.glGenFramebuffers(1, f, 0); shadeFbo = f[0]
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadeFbo)
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_DEPTH_ATTACHMENT, G.GL_TEXTURE_2D, shadeTex, 0)
        G.glDrawBuffers(1, intArrayOf(G.GL_NONE), 0)
        val st = G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)
        if (st != G.GL_FRAMEBUFFER_COMPLETE) note("mapa de sombras incompleto ($st)")
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
    }

    // ================================================================= life

    override fun beginSwitch() { calm = 0f; brain.changeRug() }
    override fun skipSwitch() { brain.settle() }
    override fun still() = !alive && calm > 6f && !brain.busy && abs(dayNow - day) < 0.002f

    override fun touched(x: Float, y: Float) {
        if (y < 1540f) brain.notice((x - 720f) * Room.WALL / FOC, 5.7f, Room.EYE - (y - HOR) * Room.WALL / FOC)
        else { val yy = FOC * Room.EYE / (y - HOR); brain.notice((x - 720f) * yy / FOC, yy, 0f) }
        calm = 0f
    }

    override fun step(dt: Float) {
        life += ((if (alive) 1f else 0f) - life) * min(1f, dt * 1.6f)
        dayNow = if (dayNow < 0f) day else dayNow + (day - dayNow).coerceIn(-dt * 0.4f, dt * 0.4f)
        if (brain.busy) calm = 0f else calm += dt
        brain.pace = speed
        brain.night = 1f - dayNow
        brain.tired = if (charging) 0f else ((0.30f - battery) / 0.18f).coerceIn(0f, 1f)
        brain.music += ((if (playing) 1f else 0f) - brain.music) * min(1f, dt)
        val b = bands?.takeIf { it.active }
        val beat = if (!playing) 0f else b?.let { ((it.levels[0] + it.levels[1]) * 0.75f - 0.35f).coerceIn(0f, 1f) } ?: (0.5f + 0.5f * sin(time * 2 * PI.toFloat() * 1.8f)).pow(3)
        brain.beat += (beat - brain.beat) * min(1f, dt * 14f)
        if (alive || !still()) brain.step(dt)
        val q = brain.body.balls
        val o = FloatArray(9 * 3)
        // the ball of yarn answers as well
        val yb = brain.yarn.at; o[24] = 720f + FOC * yb.x / yb.y; o[25] = HOR + FOC * (Room.EYE - yb.z) / yb.y; o[26] = FOC * Yarn.R / yb.y + 14f
        for (i in 0 until 8) {
            val k = intArrayOf(0, 1, 2, 3, 4, 5, 10, 11)[i] * 4
            o[i * 3] = 720f + FOC * q[k] / q[k + 1]; o[i * 3 + 1] = HOR + FOC * (Room.EYE - q[k + 2]) / q[k + 1]; o[i * 3 + 2] = FOC * q[k + 3] / q[k + 1]
        }
        outline = o
        if (brain.takeDone() && switching) endSwitch()
    }

    // ================================================================= picture

    private fun lights(p: Prog, l: Light) {
        // under the shelves the lamp and the sun arrive weaker
        val k = when (brain.place) { Place.LOW -> 0.62f; else -> 1f }.let { shadeK += (it - shadeK) * 0.05f; shadeK }
        G.glUniform3f(p["uKeyDir"], l.dir.x, l.dir.y, l.dir.z)
        G.glUniform3f(p["uKey"], l.key[0] * k, l.key[1] * k, l.key[2] * k)
        G.glUniform3f(p["uSky"], l.sky[0], l.sky[1], l.sky[2])
        // the floor lends the cat some of its colour
        val f = floor; G.glUniform3f(p["uGround"], l.ground[0] * f[0].pow(0.5f), l.ground[1] * f[1].pow(0.5f), l.ground[2] * f[2].pow(0.5f))
        G.glUniform3f(p["uRim"], l.rim[0] * k, l.rim[1] * k, l.rim[2] * k)
        G.glUniform3f(p["uRimDir"], RIM_DIR.x, RIM_DIR.y, RIM_DIR.z)
    }
    private var shadeK = 1f
    /** How bright the day is let into the room. */
    private val DAY = 1.38f

    /** Lamp and sun, mixed while the day turns. */
    private fun light(): Light {
        val k = dayNow
        if (k <= 0.001f) return LAMP
        if (k >= 0.999f) return SUN
        fun m(a: FloatArray, b: FloatArray) = FloatArray(3) { a[it] + (b[it] - a[it]) * k }
        return Light(LAMP.dir.mix(SUN.dir, k).unit(), m(LAMP.key, SUN.key), m(LAMP.sky, SUN.sky), m(LAMP.ground, SUN.ground), m(LAMP.rim, SUN.rim), LAMP.dark + (SUN.dark - LAMP.dark) * k, LAMP.pen + (SUN.pen - LAMP.pen) * k)
    }

    private fun aim(l: Light) {
        val c = brain.centre; val f = l.dir
        val x = V3(0f, 0f, 1f).cross(f).unit(); val y = f.cross(x); val s = 1 / edge
        val m = sun
        m[0] = x.x * s; m[1] = y.x * s; m[2] = -f.x * s; m[3] = 0f; m[4] = x.y * s; m[5] = y.y * s; m[6] = -f.y * s; m[7] = 0f
        m[8] = x.z * s; m[9] = y.z * s; m[10] = -f.z * s; m[11] = 0f; m[12] = -x.dot(c) * s; m[13] = -y.dot(c) * s; m[14] = f.dot(c) * s; m[15] = 1f
    }

    override fun draw() {
        val l = light()
        aim(l)
        if (has("cat")) shadowMap()
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
        G.glViewport(0, 0, sw, sh)
        G.glDepthMask(true)
        G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_DEPTH_TEST)
        G.glDisable(G.GL_BLEND)
        val lamp = 1.28f * (1f - dayNow).pow(1.3f)
        var p = use("back")
        bind(p, "uNight", 0, texs["night"]!!); bind(p, "uDay", 1, texs["day"]!!); bind(p, "uLut", 2, texs["lut"]!!, G.GL_TEXTURE_3D); bind(p, "uMask", 3, texs["mask"]!!)
        G.glUniform3fv(p["uWall"], 1, wall, 0); G.glUniform3fv(p["uFloor"], 1, floor, 0); G.glUniform3fv(p["uWood"], 1, wood, 0)
        G.glUniform1f(p["uT"], time)
        G.glUniform4f(p["uLight"], lamp, dayNow * DAY, life, 0f)
        rect(p, 0f, 0f, DW, DH)

        G.glEnable(G.GL_BLEND)
        G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        if (has("soft")) {
            p = use("soft")
            G.glUniform4f(p["uEdge"], Room.RUG_X, Room.RUG_FAR, Room.RUG_NEAR, 0.016f)
            rect(p, 0f, 1650f, DW, 1130f)
        }
        val under = brain.under
        // when it goes under the rug the cat is behind it, and in front once it is coming out on our side
        val ahead = brain.ahead
        if (under && has("shadow")) shadows(l)
        if (under && !ahead) {
            if (has("cat")) cat(l)
        } else if (under) rugDraw(l, lamp, 1)
        G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA); G.glDisable(G.GL_DEPTH_TEST)
        rugDraw(l, lamp, 0)
        val ball = has("yarn") && has("thread")
        if (ball) { threadDraw(l, lamp); ballDraw(l, lamp, true) }
        // what the cat takes from the light: on the wall, on each shelf, on the floor
        if (!under || ahead) {
            if (!under && has("shadow")) shadows(l)
            if (has("cat")) cat(l)
        }
        if (ball) {
            G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
            G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(false)
            ballDraw(l, lamp, false)
            G.glDepthMask(true); G.glDisable(G.GL_DEPTH_TEST)
        }

        // the air of the room, with the light standing in it
        if (has("air")) {
            G.glDisable(G.GL_DEPTH_TEST)
            G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_COLOR)
            p = use("air"); G.glUniform1f(p["uT"], time); G.glUniform4f(p["uLight"], lamp, dayNow, life, 0f)
            rect(p, 0f, 0f, DW, DH)
        }
        if (life > 0.01f && has("mote")) {
            G.glDisable(G.GL_DEPTH_TEST)
            G.glBlendFunc(G.GL_ONE, G.GL_ONE)
            p = use("mote")
            G.glUniform4fv(p["uView"], 1, view, 0)
            G.glUniform3f(p["uCol"], (lamp * 0.22f + dayNow * 0.30f) * life, (lamp * 0.16f + dayNow * 0.27f) * life, (lamp * 0.09f + dayNow * 0.21f) * life)
            fb.clear(); motes.put(fb, time); fb.position(0)
            G.glBindVertexArray(moteVao[0]); G.glBindBuffer(G.GL_ARRAY_BUFFER, moteVao[1])
            G.glBufferData(G.GL_ARRAY_BUFFER, motes.count * 16, fb, G.GL_STREAM_DRAW)
            G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, motes.count)
        }
    }

    private fun lit(p: Prog, l: Light, lamp: Float) {
        G.glUniform4fv(p["uView"], 1, view, 0)
        bind(p, "uLampOn", 2, texs["lamp"]!!); bind(p, "uSunOn", 3, texs["sun"]!!); bind(p, "uLut", 4, texs["lut"]!!, G.GL_TEXTURE_3D)
        G.glUniform4f(p["uLight"], lamp, dayNow * DAY, life, 0f)
        G.glUniform3f(p["uKeyDir"], l.dir.x, l.dir.y, l.dir.z)
    }

    /** [part] 0: the rug; 1: the dark below its near edge when something lifts it. */
    private fun rugDraw(l: Light, lamp: Float, part: Int) {
        val over = brain.under && has("over"); if (part > 0 && !over) return
        val p = use(if (over) "over" else "rug")
        lit(p, l, lamp)
        bind(p, "uCur", 0, curTex); bind(p, "uNext", 1, nextTex)
        G.glUniform1f(p["uWeave"], if (switching) brain.weaving else -1f)
        G.glUniform1f(p["uLag"], brain.weaveLag); G.glUniform1f(p["uYarn"], if (brain.byThread) 1f else 0f)
        G.glUniform1fv(p["uPath[0]"], Yarn.ROWS, brain.weavePath, 0)
        if (over) {
            // paws and the tip of the tail do not lift it
            var k = 0; val q = brain.body.balls
            for (i in 0 until 15) if (i !in 6..9) { val o = i * 4; val top = q[o + 2] + q[o + 3] * 0.70f; lumps[k++] = q[o]; lumps[k++] = q[o + 1]; lumps[k++] = top; lumps[k++] = q[o + 3] * 0.9f + top * 0.80f }
            G.glUniform4fv(p["uLump[0]"], 11, lumps, 0); G.glUniform1f(p["uCurtain"], part.toFloat())
        }
        G.glBindVertexArray(rugVao)
        G.glDrawElements(G.GL_TRIANGLES, rugCount, G.GL_UNSIGNED_SHORT, 0)
    }

    private val lumps = FloatArray(44)

    private fun threadDraw(l: Light, lamp: Float) {
        lit(use("thread"), l, lamp)
        threadData.clear(); threadData.put(brain.yarn.strip); threadData.position(0)
        G.glBindVertexArray(threadVao); G.glBindBuffer(G.GL_ARRAY_BUFFER, threadBuf)
        G.glBufferData(G.GL_ARRAY_BUFFER, Yarn.POINTS * 40, threadData, G.GL_STREAM_DRAW)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, Yarn.POINTS * 2)
    }

    private fun ballDraw(l: Light, lamp: Float, shadow: Boolean) {
        val p = use("yarn"); val a = brain.yarn.at; val q = brain.yarn.rot
        lit(p, l, lamp)
        val x = 720f + FOC * a.x / a.y; val y = HOR + FOC * (Room.EYE - a.z) / a.y; val k = FOC * Yarn.R / a.y
        G.glUniform4f(p["uAt"], a.x, a.y, a.z, Yarn.R); G.glUniform4f(p["uRot"], q.w, q.x, q.y, q.z)
        G.glUniform1f(p["uFloor"], if (abs(a.x) < Room.RUG_X && a.y > Room.RUG_NEAR && a.y < Room.RUG_FAR) 0.0085f else 0.002f)
        G.glUniform1f(p["uShadow"], if (shadow) 1f else 0f)
        G.glUniform1f(p["uDepth"], (a.y - 0.03f - 3.1f) / 3.1f * 2f - 1f)
        if (shadow) rect(p, x - k * 2.4f, y - k * 2f, k * 7f, k * 5f) else rect(p, x - k * 1.3f, y - k * 1.3f, k * 2.6f, k * 2.6f)
    }

    override fun diagnose(): String {
        val s = StringBuilder()
        fun say(n: String) { s.append(n).append(' ').append(brightest()).append(" (gl ").append(G.glGetError()).append("), ") }
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glViewport(0, 0, sw, sh); G.glDisable(G.GL_DEPTH_TEST); G.glDisable(G.GL_BLEND)
        G.glClearColor(1f, 0f, 0f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT); say("borrado")
        val p = use("back")
        bind(p, "uNight", 0, texs["night"]!!); bind(p, "uDay", 1, texs["day"]!!); bind(p, "uLut", 2, texs["lut"]!!, G.GL_TEXTURE_3D); bind(p, "uMask", 3, texs["mask"]!!)
        G.glUniform3fv(p["uWall"], 1, wall, 0); G.glUniform3fv(p["uFloor"], 1, floor, 0); G.glUniform3fv(p["uWood"], 1, wood, 0)
        G.glUniform4f(p["uLight"], 1f, 1f, 0f, 0f); rect(p, 0f, 0f, DW, DH); say("sala")
        G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        val l = light()
        if (has("shadow")) { shadows(l); say("sombras") }
        if (has("cat")) { cat(l); say("gato") }
        return s.toString() + "dia $dayNow"
    }

    private val stops = FloatArray(8)
    private fun shadows(l: Light) {
        val p = use("shadow")
        bind(p, "uShade", 0, shadeTex); bind(p, "uMask", 3, texs["mask"]!!)
        // with the cat on a shelf, whatever of it hangs over the edge would leave a loose shadow on the wall, far below: none then
        for (i in 0..1) {
            val s = SHELF[i]; val on = ((brain.centre.z - 0.15f - s[0] + 0.12f) / 0.12f).coerceIn(0f, 1f)
            stops[i * 4] = s[0]; stops[i * 4 + 1] = s[1] - 0.4f * on; stops[i * 4 + 2] = s[2] + 0.4f * on; stops[i * 4 + 3] = 0.226f + 1.5f * on
        }
        G.glUniform4fv(p["uShelf[0]"], 2, stops, 0)
        G.glUniformMatrix4fv(p["uSun"], 1, false, sun, 0)
        G.glUniform3f(p["uKeyDir"], l.dir.x, l.dir.y, l.dir.z)
        G.glUniform4fv(p["uBall[0]"], 16, brain.body.balls, 0)
        G.glUniform1f(p["uDark"], l.dark); G.glUniform1f(p["uPen"], l.pen)
        fun cast(nx: Float, ny: Float, nz: Float, d: Float, a: FloatArray, y: Float, h: Float) {
            G.glUniform4f(p["uPlane"], nx, ny, nz, d); G.glUniform4f(p["uBox0"], a[0], a[1], a[2], 0f); G.glUniform4f(p["uBox1"], a[3], a[4], a[5], 0f)
            rect(p, 0f, y, DW, h)
        }
        cast(0f, -1f, 0f, -Room.WALL, floatArrayOf(-1f, 5.99f, 0f, 1f, 6.01f, 1.9f), 0f, 1580f)
        for (s in SHELF) cast(0f, 0f, 1f, s[0], floatArrayOf(s[1], 5.776f, s[0] - 0.01f, s[2], 6f, s[0] + 0.01f), HOR + 960f * (Room.EYE - s[0]) - 4f, 48f)
        cast(0f, 0f, 1f, 0.004f, floatArrayOf(-1f, 3.4f, -1f, 1f, 6f, 1f), 1540f, 1548f)
    }

    private fun shadowMap() {
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadeFbo)
        G.glViewport(0, 0, MAP, MAP)
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDisable(G.GL_BLEND)
        G.glClear(G.GL_DEPTH_BUFFER_BIT)
        val p = use("cat")
        // the map cannot be read while it is being drawn
        G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, 0); G.glUniform1i(p["uShade"], 1); G.glUniform1i(p["uLut"], 0)
        G.glUniform4fv(p["uBone[0]"], 96, brain.body.out, 0)
        G.glUniform1f(p["uShells"], 0f); G.glUniform1f(p["uLen"], 1f)
        G.glUniformMatrix4fv(p["uSun"], 1, false, sun, 0)
        G.glUniform1i(p["uDepthOnly"], 1)
        G.glBindVertexArray(catVao)
        G.glDrawElements(G.GL_TRIANGLES, catCount, G.GL_UNSIGNED_SHORT, 0)
    }

    /** Between the two edges of the rug nothing of it is seen while it is under the rug. */
    private fun cat(l: Light) {
        fun cut(p: Prog) { if (brain.under) G.glUniform2f(p["uCut"], Room.RUG_FAR, Room.RUG_NEAR) else G.glUniform2f(p["uCut"], -1f, 99f) }
        val c = CatColours.coats[coat.coerceIn(0, CatColours.coats.size - 1)]
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDisable(G.GL_BLEND)
        var p = use("cat")
        bind(p, "uLut", 0, texs["lut"]!!, G.GL_TEXTURE_3D); bind(p, "uShade", 1, shadeTex)
        G.glUniform4fv(p["uView"], 1, view, 0)
        G.glUniform1i(p["uDepthOnly"], 0); cut(p)
        lights(p, l)
        G.glUniform3fv(p["uCoat[0]"], 4, c.c, 0); G.glUniform4fv(p["uMark"], 1, c.mark, 0)
        G.glUniform3f(p["uGust"], 0f, 0f, 0f); G.glUniform1f(p["uShut"], brain.lidUp)
        G.glBindVertexArray(catVao)
        G.glDrawElements(G.GL_TRIANGLES, catCount, G.GL_UNSIGNED_SHORT, 0)

        if (has("eye")) { cut(use("eye")); eyes(l, c) }

        G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA); G.glDepthMask(false)
        p = use("cat")
        bind(p, "uLut", 0, texs["lut"]!!, G.GL_TEXTURE_3D); bind(p, "uShade", 1, shadeTex)
        G.glUniform1f(p["uShells"], SHELLS.toFloat())
        G.glBindVertexArray(catVao)
        G.glDrawElementsInstanced(G.GL_TRIANGLES, catCount, G.GL_UNSIGNED_SHORT, 0, SHELLS)

        if (has("hair")) {
        val h = use("hair")
        G.glUniform4fv(h["uView"], 1, view, 0)
        G.glUniform4fv(h["uBone[0]"], 96, brain.body.out, 0)
        G.glUniform1f(h["uT"], time); cut(h)
        val w = 0.55f + 0.30f * dayNow
        G.glUniform3f(h["uCol"], w, w * 0.94f, w * 0.84f)
        G.glBindVertexArray(hairVao)
        G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 18, hairCount)
        }
        G.glDepthMask(true); G.glDisable(G.GL_DEPTH_TEST)
    }

    private fun eyes(l: Light, c: CatColours.Coat) {
        val e = use("eye")
        bind(e, "uLut", 0, texs["lut"]!!, G.GL_TEXTURE_3D)
        G.glUniform4fv(e["uView"], 1, view, 0)
        G.glUniform4fv(e["uBone[0]"], 96, brain.body.out, 0)
        lights(e, l)
        G.glUniform3fv(e["uIris"], 1, c.iris, 0)
        val pale = 0.10f * c.mark[0]
        G.glUniform3f(e["uLidCol"], c.c[0] + (c.c[6] - c.c[0]) * pale, c.c[1] + (c.c[7] - c.c[1]) * pale, c.c[2] + (c.c[8] - c.c[2]) * pale)
        G.glUniform4f(e["uGaze"], brain.gaze.x, brain.gaze.y, brain.gaze.z, brain.pupil)
        G.glBindVertexArray(ballVao)
        for (s in floatArrayOf(1f, -1f)) {
            G.glUniform4f(e["uAt"], HEAD[0] + HS * 1.86f, s * HS * 1.64f, HEAD[2] + HS * 0.42f, HS * 1.11f)
            G.glUniform4f(e["uLid"], brain.lidUp, brain.lidLow, s, 0f)
            G.glDrawElements(G.GL_TRIANGLES, ballCount, G.GL_UNSIGNED_SHORT, 0)
        }
    }
}

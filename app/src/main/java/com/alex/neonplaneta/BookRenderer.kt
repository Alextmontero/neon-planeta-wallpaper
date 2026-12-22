package com.alex.neonplaneta

import android.content.Context
import android.opengl.GLES30 as G
import kotlin.math.abs
import kotlin.math.min

/**
 * "El libro desplegable": a pop-up book open on a table. The table and the bare book come from a render; the print,
 * the leaf that is turned and every piece of card are drawn here, in the light of the same lamp.
 */
class BookRenderer(ctx: Context) : SceneRenderer(ctx, "book", Spread.W, Spread.H) {

    companion object {
        private const val MAP = 1024
        private const val CE = 0.76604444f; private const val SE = 0.64278761f; private const val DIST = 7f; private const val FOC = 4250f; private const val SPINE = 1220f
        /** From the picture to the open pages: thousandths across, and towards the reader from the spine. */
        fun onPage(x: Float, y: Float): FloatArray? {
            val rx = (x - 720f) / FOC; val ry = CE + (SPINE - y) / FOC * SE; val rz = -SE + (SPINE - y) / FOC * CE
            if (rz > -0.01f) return null
            val k = DIST * SE / -rz; val px = rx * k; val py = -DIST * CE + ry * k
            return if (abs(px) < 1.02f && abs(py) < 1.63f) floatArrayOf(px * 1000f, -py * 1000f) else null
        }
        private fun mix(a: FloatArray, b: FloatArray, k: Float) = FloatArray(a.size) { a[it] + (b[it] - a[it]) * k }
        private val FLAT = floatArrayOf(0f, 0f, 0f); private val OVER = FloatArray(3) { BookMotion.PIF }
    }

    override val needsDepth = true
    override val neverBlack = true
    private val book = BookMotion(kotlin.random.Random(System.nanoTime()))
    private var on = -1; private var life = 1f; private var dayNow = -1f
    private val levels = FloatArray(2); private var heard = false
    private var shadeTex = 0; private var shadeFbo = 0; private var bare = 0
    @Volatile private var greet = 0f
    private val order = HashMap<Spread, IntArray>()

    override val lively get() = switching || book.turning || book.calm < 2.2f || heard
    /** The scene trembles a little, as when one comes back to it. */
    fun hello() { greet = 1f; wake() }

    override fun setup() {
        inserts["//SHADE"] = String(asset("shade.glsl"))
        prog("plate", "plate.vert", "plate.frag")
        prog("card", "card.vert", "card.frag")
        prog("leaf", "leaf.vert", "leaf.frag")
        tryProg("dark", "card.vert", "dark.frag")
        tryProg("plain", "leaf.vert", "plain.frag")
        for (n in listOf("night", "day", "room")) texs[n] = tex("$n.webp")
        texs["lut"] = lut("lut.png")
        val a = IntArray(1); G.glGenVertexArrays(1, a, 0); bare = a[0]
        shadeTex = newTex(mip = false)
        G.glTexStorage2D(G.GL_TEXTURE_2D, 1, G.GL_DEPTH_COMPONENT24, MAP, MAP)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_NEAREST); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAG_FILTER, G.GL_NEAREST)
        G.glGenFramebuffers(1, a, 0); shadeFbo = a[0]
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadeFbo)
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_DEPTH_ATTACHMENT, G.GL_TEXTURE_2D, shadeTex, 0)
        G.glDrawBuffers(1, intArrayOf(G.GL_NONE), 0)
        val st = G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)
        if (st != G.GL_FRAMEBUFFER_COMPLETE) note("mapa de sombras incompleto ($st)")
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0)
    }

    private fun spread(tag: Int) = BookWidget.SPREADS[tag.coerceIn(0, BookWidget.SPREADS.size - 1)].second

    override fun beginSwitch() { settle(); book.begin(spread(nextTag)) }
    override fun skipSwitch() { book.end(); on = nextTag }
    override fun still() = !alive && !book.turning && book.calm > 3f && !heard && abs(dayNow - day) < 0.002f
    override fun touched(x: Float, y: Float) = book.shiver(0.35f)

    private fun settle() { if (!book.turning && on != curTag) { on = curTag; book.show(spread(on)) } }

    override fun step(dt: Float) {
        life += ((if (alive) 1f else 0f) - life) * min(1f, dt * 1.6f)
        dayNow = if (dayNow < 0f) day else dayNow + (day - dayNow).coerceIn(-dt * 0.4f, dt * 0.4f)
        settle()
        if (greet > 0f) { book.shiver(0.8f * greet); greet = 0f }
        val b = bands?.takeIf { it.active && playing }; heard = b != null
        if (b != null) { levels[0] = (b.levels[0] + b.levels[1]) * 0.6f; levels[1] = (b.levels[2] + b.levels[3] + b.levels[4]) * 0.42f }
        // short steps: the card rings fast
        val n = if (dt > 0.020f) 3 else if (dt > 0.010f) 2 else 1; var over = false
        repeat(n) { over = book.step(dt / n, speed, life, if (heard) levels else null) || over }
        if (over && book.turning) { book.end(); on = nextTag; if (switching) endSwitch() }
    }

    // ================================================================= picture

    private fun light(p: Prog) {
        val k = dayNow.coerceIn(0f, 1f)
        G.glUniform3fv(p["uKey"], 1, mix(floatArrayOf(0.723f, 0.527f, 0.327f), floatArrayOf(0.927f, 0.868f, 0.77f), k), 0)
        G.glUniform3fv(p["uAmb"], 1, mix(floatArrayOf(0.0935f, 0.0832f, 0.096f), floatArrayOf(0.48f, 0.54f, 0.60f), k), 0)
        G.glUniform2f(p["uLight"], k, 2.1f + (1.2f - 2.1f) * k)
        bind(p, "uShade", 0, shadeTex); bind(p, "uLut", 1, texs["lut"]!!, G.GL_TEXTURE_3D)
    }

    private fun cards(p: Prog, s: Spread, st: List<Stand>, tex: Int, far: FloatArray, near: FloatArray, dark: Boolean) {
        if (st.size != s.cuts.size) return
        G.glUniform1f(p["uDark"], if (dark) 1f else 0f); G.glUniform4fv(p["uView"], 1, view, 0); bind(p, "uTex", 2, tex)
        // from the back to the front
        for (i in order.getOrPut(s) { s.cuts.indices.sortedByDescending { val c = s.cuts[it]; if (c.near) -c.d else c.d }.toIntArray() }) {
            val c = s.cuts[i]; val q = st[i]; if (dark && c.glow) continue
            G.glUniform4f(p["uBox"], c.x, c.z, c.w, c.h); G.glUniform4f(p["uMove"], q.dx, q.dz, q.rot, q.size)
            G.glUniform4f(p["uUv"], c.ax / ww, c.ay / wh, c.aw / ww, c.ah / wh)
            G.glUniform3fv(p["uS"], 1, if (c.near) near else far, 0); G.glUniform4f(p["uHow"], c.d, q.ang, q.flex, if (c.near) -1f else 1f)
            G.glUniform2f(p["uPin"], c.x + c.w / 2, when (c.move) { Cut.SWING -> c.z + c.h; Cut.TURN, Cut.BEAT -> c.z + c.h / 2; Cut.BOB -> 0.6f; else -> c.z })
            G.glUniform1f(p["uAir"], if (c.glow) 0.012f else 0f)
            if (!dark) G.glUniform1f(p["uGlow"], if (c.glow) 1.15f - 0.25f * dayNow else 0f)
            G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 18)
        }
    }

    override fun draw() {
        val turning = book.turning; val now = spread(on.coerceAtLeast(0)); val then = spread(nextTag)
        val leaf = book.leaf; val nearNow = if (turning) leaf else FLAT
        // what the lamp sees
        G.glBindVertexArray(bare)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadeFbo); G.glViewport(0, 0, MAP, MAP)
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDepthFunc(G.GL_LEQUAL); G.glDisable(G.GL_BLEND); G.glClearDepthf(1f); G.glClear(G.GL_DEPTH_BUFFER_BIT)
        if (has("dark")) { val p = use("dark"); cards(p, now, book.cur, curTex, OVER, nearNow, true); if (turning) cards(p, then, book.next, nextTex, leaf, FLAT, true) }
        if (turning && has("plain")) { val p = use("plain"); G.glUniform4fv(p["uView"], 1, view, 0); G.glUniform3fv(p["uS"], 1, leaf, 0); G.glUniform1f(p["uDark"], 1f); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 82) }

        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glViewport(0, 0, sw, sh); G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_DEPTH_BUFFER_BIT or G.GL_COLOR_BUFFER_BIT); G.glDisable(G.GL_DEPTH_TEST)
        var p = use("plate"); light(p)
        bind(p, "uNight", 2, texs["night"]!!); bind(p, "uDay", 3, texs["day"]!!); bind(p, "uRoom", 4, texs["room"]!!); bind(p, "uFar", 5, curTex); bind(p, "uNear", 6, if (turning) nextTex else curTex)
        G.glUniform1f(p["uMix"], dayNow); G.glUniform4fv(p["uView"], 1, view, 0)
        G.glBindVertexArray(vao); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)

        G.glBindVertexArray(bare)
        G.glEnable(G.GL_DEPTH_TEST); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        p = use("card"); light(p); cards(p, now, book.cur, curTex, OVER, nearNow, false)
        if (turning) {
            p = use("leaf"); light(p); bind(p, "uNear", 2, curTex); bind(p, "uFar", 3, nextTex)
            G.glUniform1f(p["uDark"], 0f); G.glUniform4fv(p["uView"], 1, view, 0); G.glUniform3fv(p["uS"], 1, leaf, 0); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 82)
            p = use("card"); light(p); cards(p, then, book.next, nextTex, leaf, FLAT, false)
        }
        G.glDisable(G.GL_BLEND); G.glDisable(G.GL_DEPTH_TEST)
    }

    override fun diagnose() = "página $on, ${book.cur.size} piezas, programas " + listOf("plate", "card", "leaf", "dark", "plain").filter { has(it) }
}

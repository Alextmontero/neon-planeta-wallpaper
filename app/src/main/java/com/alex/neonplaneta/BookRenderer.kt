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
        private const val MAP = 1536
        private const val CE = Stage.CE; private const val SE = Stage.SE; private const val DIST = Stage.DIST; private const val FOC = 2990f; private const val MID = 1270f
        /** From the picture to the open pages: thousandths across, and towards the reader from where the scene stands. */
        fun onPage(x: Float, y: Float): FloatArray? {
            val q = (MID - y) / FOC; val ry = CE + q * SE; val rz = -SE + q * CE
            if (rz > -0.01f) return null
            val k = DIST * SE / -rz; val px = (x - 720f) / FOC * k; val py = -DIST * CE + ry * k
            return if (abs(px) < 1.02f && py > Spread.Y0 - 0.02f && py < Spread.Y1 + 0.02f) floatArrayOf(px * 1000f, -py * 1000f) else null
        }
        private val NIGHT = floatArrayOf(0.723f, 0.527f, 0.327f); private val DAY = floatArrayOf(1.203f, 1.062f, 0.834f); private val NIGHT_ROOM = floatArrayOf(0.0935f, 0.0832f, 0.096f); private val DAY_ROOM = floatArrayOf(0.303f, 0.286f, 0.255f)
        private fun mix(a: FloatArray, b: FloatArray, k: Float) = FloatArray(a.size) { a[it] + (b[it] - a[it]) * k }
    }

    override val needsDepth = true
    override val neverBlack = true
    private val book = BookMotion(kotlin.random.Random(System.nanoTime()))
    private var on = -1; private var life = 1f; private var dayNow = -1f
    private val levels = FloatArray(2); private var heard = false
    private var shadeTex = 0; private var shadeFbo = 0; private var bare = 0
    @Volatile private var greet = 0f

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
        G.glUniform3fv(p["uKey"], 1, mix(NIGHT, DAY, k), 0)
        G.glUniform3fv(p["uAmb"], 1, mix(NIGHT_ROOM, DAY_ROOM, k), 0)
        G.glUniform2f(p["uLight"], k, 2.1f + (1.3f - 2.1f) * k)
        bind(p, "uShade", 0, shadeTex); bind(p, "uLut", 1, texs["lut"]!!, G.GL_TEXTURE_3D)
    }

    private fun cards(p: Prog, s: Stage?, tex: Int, dark: Boolean) {
        if (s == null) return
        G.glUniform1f(p["uDark"], if (dark) 1f else 0f); G.glUniform4fv(p["uView"], 1, view, 0); bind(p, "uTex", 2, tex)
        val glow = 1.15f - 0.25f * dayNow.coerceIn(0f, 1f)
        for (i in 0 until s.n) {
            val q = s.quads[s.order[i]]; if (if (dark) q.glow else q.hidden) continue
            G.glUniform3fv(p["uO"], 1, q.o, 0); G.glUniform3fv(p["uD"], 1, q.d, 0); G.glUniform3fv(p["uC"], 1, q.c, 0)
            G.glUniform4fv(p["uBox"], 1, q.box, 0); G.glUniform4fv(p["uUv"], 1, q.uv, 0); G.glUniform4fv(p["uMove"], 1, q.move, 0); G.glUniform2fv(p["uPin"], 1, q.pin, 0)
            G.glUniform1f(p["uFlex"], q.flex); G.glUniform1f(p["uAir"], if (q.glow) 0.012f else 0f)
            if (!dark) { G.glUniform4fv(p["uAll"], 1, q.all, 0); G.glUniform1f(p["uGlow"], if (q.glow) glow else 0f); G.glUniform1f(p["uBoth"], if (q.both) 1f else 0f); G.glUniform1f(p["uThick"], q.thick) }
            G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 18)
        }
    }

    override fun draw() {
        val turning = book.turning; val leaf = book.leaf
        // what the lamp sees
        G.glBindVertexArray(bare)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadeFbo); G.glViewport(0, 0, MAP, MAP)
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDepthFunc(G.GL_LEQUAL); G.glDisable(G.GL_BLEND); G.glClearDepthf(1f); G.glClear(G.GL_DEPTH_BUFFER_BIT)
        if (has("dark")) { val p = use("dark"); cards(p, book.cur, curTex, true); if (turning) cards(p, book.next, nextTex, true) }
        if (turning && has("plain")) { val p = use("plain"); G.glUniform4fv(p["uView"], 1, view, 0); G.glUniform3fv(p["uS"], 1, leaf, 0); G.glUniform1f(p["uDark"], 1f); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 82) }

        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glViewport(0, 0, sw, sh); G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_DEPTH_BUFFER_BIT or G.GL_COLOR_BUFFER_BIT); G.glDisable(G.GL_DEPTH_TEST)
        var p = use("plate"); light(p)
        bind(p, "uNight", 2, texs["night"]!!); bind(p, "uDay", 3, texs["day"]!!); bind(p, "uRoom", 4, texs["room"]!!); bind(p, "uLeft", 5, curTex); bind(p, "uRight", 6, if (turning) nextTex else curTex)
        G.glUniform1f(p["uMix"], dayNow); G.glUniform4fv(p["uView"], 1, view, 0)
        G.glBindVertexArray(vao); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)

        G.glBindVertexArray(bare)
        G.glEnable(G.GL_DEPTH_TEST); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        p = use("card"); light(p); cards(p, book.cur, curTex, false)
        if (turning) {
            p = use("leaf"); light(p); bind(p, "uCur", 2, curTex); bind(p, "uNext", 3, nextTex)
            G.glUniform1f(p["uDark"], 0f); G.glUniform4fv(p["uView"], 1, view, 0); G.glUniform3fv(p["uS"], 1, leaf, 0); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 82)
            p = use("card"); light(p); cards(p, book.next, nextTex, false)
        }
        G.glDisable(G.GL_BLEND); G.glDisable(G.GL_DEPTH_TEST)
    }

    override fun diagnose() = "página $on, ${book.cur?.n ?: 0} piezas, programas " + listOf("plate", "card", "leaf", "dark", "plain").filter { has(it) }
}

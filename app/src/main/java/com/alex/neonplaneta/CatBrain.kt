package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** The places of the room, in metres (see room in assets/cat/common.glsl). */
object Room {
    const val WALL = 6.0f
    const val EYE = 2.45f
    const val SHELF1 = 1.0417f
    const val SHELF2 = 0.573f
    const val SHELF_Y = 5.872f
    const val BED_X = -0.500f
    const val BED_Y = 5.765f
    const val BED_Z = 0.043f
    // the rug: half width, far edge, near edge
    const val RUG_X = 0.46f
    const val RUG_FAR = 5.60f
    const val RUG_NEAR = 4.02f
}

/** Which part of the body starts a change of posture; the rest follows. */
enum class Lead(val lag: FloatArray) {
    //            head  chest  waist  loins  hips   feet   tail
    HEAD(floatArrayOf(0.00f, 0.06f, 0.12f, 0.18f, 0.16f, 0.12f, 0.30f)),
    HIPS(floatArrayOf(0.24f, 0.16f, 0.10f, 0.04f, 0.00f, 0.06f, 0.18f)),
    CHEST(floatArrayOf(0.05f, 0.00f, 0.08f, 0.16f, 0.22f, 0.08f, 0.36f)),
}

enum class Place(val z: Float) { FLOOR(0f), BED(Room.BED_Z), LOW(Room.SHELF2), HIGH(Room.SHELF1) }

/**
 * What the cat does. Its life is a script that runs one frame at a time; walking, stepping, jumping and looking
 * around are worked out from where it wants to be, never played back.
 */
class CatBrain(seed: Int = 1) {
    private val rnd = Random(seed)
    val body = CatBody()
    private val U = 1f / CatBody.SCALE
    private val D = CatBody.D

    // ---- told from outside
    var night = 0f                        // 0 day .. 1 night
    var tired = 0f                        // low battery
    var music = 0f; var beat = 0f
    var pace = 1f

    // ---- read by the renderer
    val yarn = Yarn(rnd)
    /** Under the rug: how far the new one has got (in lengths of the rug) and where the cat crossed each row. Below zero: nothing. */
    private var crawl = -1f
    private val crossed = FloatArray(Yarn.ROWS) { 0.5f }
    /** Whether the rug lies over the cat. */
    var under = false; private set
    /** On its way out, in front of the rug. */
    val ahead get() = at.y < 4.8f * U
    private var done = false
    /** Whether the picture can show it under the rug. */
    var crawls = true
    val weaving get() = max(yarn.weave, crawl)
    /** What decides which rows are done: the thread's way or the cat's, and how much later the sides follow. */
    val weavePath get() = if (crawl >= 0f) crossed else yarn.path
    val weaveLag get() = if (crawl >= 0f) 0.30f else yarn.lag
    val byThread get() = crawl < 0f
    var gaze = V3(1f, 0f, 0f); private set
    var pupil = 0.5f; private set
    var lidUp = 0.1f; private set
    var lidLow = 0.1f; private set
    val busy get() = hurry || under || crawl >= 0f || yarn.rolling || yarn.weave >= 0f
    var moving = false; private set
    var place = Place.FLOOR; private set
    val centre get() = V3(at.x * CatBody.SCALE, at.y * CatBody.SCALE, at.z * CatBody.SCALE + 0.15f)

    // ---- body state (cat centimetres, room axes)
    private var at = V3(0.10f * U, 5.70f * U, 0f)
    private var yaw = (-PI / 2).toFloat()
    private var speed = 0f
    private var want: V3? = null
    private var wantYaw = yaw
    private var fast = false
    private var phase = 0f
    private var target = Postures.SIT
    private var softness = 1.1f
    private var lead = Lead.HEAD
    private val now = Array(Pose.N) { Move(Postures.SIT[it]) }
    private val goal = FloatArray(Pose.N) { Postures.SIT[it] }
    private val due = FloatArray(Pose.N) { -1f }; private val lasts = FloatArray(Pose.N) { 1f }
    private val chase = Array(Pose.N) { Ease(Postures.SIT[it], 1.1f) }; private var chasing = false
    /** Moves the ground point under the body, forwards or back, while it changes posture. */
    private val slide = Move(0f); private var slid = 0f
    private val pose = Pose()
    private val feet = Array(4) { CatBody.HOME[it] }
    private val fyaw = FloatArray(4) { yaw }
    private val fpitch = FloatArray(4)
    private val from = Array(4) { V3(0f, 0f, 0f) }
    private val fromYaw = FloatArray(4); private val fromPitch = FloatArray(4)
    private val swing = FloatArray(4) { -1f }          // time since lift-off, or -1 when planted
    private val swingFor = FloatArray(4) { 0.2f }
    private val planted = FloatArray(4) { 1f }         // time since it came down
    private val stepX = FloatArray(4); private val stepY = FloatArray(4); private val stepH = FloatArray(4) { 1f }   // no two steps are alike
    /** Where the posture wants each foot; it does not change from one moment to the next. */
    private val spot = Array(8) { Ease(Postures.SIT[Pose.foot(it / 2, it % 2)], 2.6f) }
    private var nextStep = 0f
    private var freeFor = 0f
    private var free = false                           // feet follow the body (lying down, in the air)
    private var air = false
    private var time = 0f
    private var sway = 0f
    private var hurry = false
    /** The body thrown by a jump or sinking after a landing, over the point where it stands. */
    private var boost = V3(0f, 0f, 0f); private var boostV = V3(0f, 0f, 0f); private var thrown = false

    // ---- attention
    private var lookAt: V3? = null                     // a point of the room (cat centimetres)
    private var intent: V3? = null                     // where it is about to go
    private val headY = Move(0f); private val headP = Move(0f); private val headR = Move(0f)
    private var turnBy = 0f; private var replan = -1f
    private var lastYaw = yaw / CatBody.D; private var lastHY = 0f; private var lastHP = 0f
    private val share = Ease(0f, 0.8f)
    private var tilt = 0f
    private var shut = 0f                              // eyes closed on purpose
    private var blink = -1f; private var nextBlink = 2f; private var slow = false
    private val lid = Ease(0f, 6f)
    private val earTo = FloatArray(2); private val earE = Array(2) { Move(0f) }; private var nextEar = 1f
    private var licks = 0f; private var lickAt = 0f; private var lickHz = 2.7f; private val lickK = Ease(0f, 2.5f)
    private var paw = -1; private val pawTo = Array(3) { Move(0f) }; private val pawK = Move(0f); private var pawPitch = 0f
    /** The blow: where the paw goes, in the room, and how much of it is the arm's own. */
    private val batTo = Array(3) { Move(0f) }; private val batK = Move(0f)
    private var wiggle = 0f; private val wiggleK = Ease(0f, 3f)
    private var sigh = 0f
    private val nod = Loose(2.3f, 0.32f); private val sag = Loose(2.8f, 0.36f)

    private var life: Iterator<Unit> = iterator { at = V3(0.1f * U, Room.SHELF_Y * U, Room.SHELF1 * U); place = Place.HIGH; yaw = 2.9f; wantYaw = yaw; plant(); rest(0.6f); loafHere(14f); getUp(); reach(Place.LOW); rest(0.5f); loafHere(40f); while (true) yield(Unit) }

    init { plant() }

    private fun plant() { for (i in 0..7) { spot[i].x = target[Pose.foot(i / 2, i % 2)]; spot[i].v = 0f }; for (i in 0..3) { feet[i] = home(i, 0f); fyaw[i] = heading(i); swing[i] = -1f } }

    // ================================================================= asked from outside

    /** Go and turn the rug over. */
    fun changeRug() { if (under || crawl >= 0f) { again = true; hurry = true; return }; hurry = true; if (air || thrown) { landed = true; return }; landed = false; chase_ = false; paw = -1; coil = 0f; licks = 0f; lean = 0f; tilt = 0f; wiggle = 0f; pin = null; side = 0f; life = iterator { turnRug() } }

    /** Asked for in the middle of a jump: first it has to come down. */
    private var landed = false

    /** The scene was hidden in the middle of it: leave everything done. */
    fun settle() {
        hurry = false; crawl = -1f; under = false; again = false; landed = false; done = false; creep = false; chase_ = false; batK.set(0f); yarn.settle(); paw = -1
        place = Place.FLOOR; at = V3(0f, 5.76f * U, 0f); yaw = (-PI / 2).toFloat(); wantYaw = yaw; want = null; speed = 0f; free = false; air = false
        target = Postures.SIT; for (i in 0 until Pose.N) { now[i].set(target[i]); goal[i] = target[i]; due[i] = -1f; pose[i] = target[i] }
        chasing = false; slide.set(0f); slid = 0f; boost = V3(0f, 0f, 0f); boostV = boost; thrown = false; intent = null; licks = 0f; wiggle = 0f; turn = 0f; turnHips = 0f; bow = 0f; pin = null; glance = 0f; coil = 0f; push = 0f; lastYaw = yaw / D; headY.set(0f); headP.set(0f)
        plant(); life = iterator { idle() }
    }

    /** Someone touched the room at this point (metres): the cat looks. */
    fun notice(x: Float, y: Float, z: Float) { if (!hurry) { curious = V3(x * U, y * U, z * U); curiousFor = 2.5f } }
    private var curious: V3? = null
    private var curiousFor = 0f

    /** True once, when the new side of the rug is up for good. */
    fun takeDone(): Boolean { val d = done; done = false; return d }

    // ================================================================= script words

    private suspend fun SequenceScope<Unit>.rest(sec: Float) { val end = time + sec; while (time < end) yield(Unit) }
    private suspend fun SequenceScope<Unit>.hold(p: Pose, soft: Float = 1.1f, sec: Float = 0.8f, first: Lead = Lead.HEAD) { target = p; softness = soft; lead = first; rest(sec / pace) }
    /** A while that is never the same: mostly short, sometimes long. */
    private fun about(sec: Float): Float { val a = rnd.nextFloat() * rnd.nextFloat(); return sec * (0.55f + 1.5f * a) }
    private fun around(k: Float) = (rnd.nextFloat() * 2 - 1) * k
    private fun toward(a: Float, far: Float = 60f, high: Float = 14f) = V3(at.x + cos(a) * far, at.y + sin(a) * far, at.z + high)
    private fun glide(by: Float, sec: Float) { slide.set(0f); slid = 0f; slide.go(by, sec) }

    private suspend fun SequenceScope<Unit>.goTo(x: Float, y: Float, quick: Boolean = false) {
        val g = V3(x * U, y * U, at.z)
        if (hypot(g.x - at.x, g.y - at.y) < 3f) return
        if (sat()) getUp()
        free = false
        // first it looks where it is going, then the body follows
        intent = V3(g.x, g.y, at.z + 6f); side = round(atan2(g.y - at.y, g.x - at.x)) - front
        if (!quick && !hurry) rest(0.12f + rnd.nextFloat() * 0.30f)
        fast = quick; want = g; pin = at
        target = if (quick) Postures.TROT else Postures.WALK; softness = if (quick) 1.8f else 1.25f; lead = Lead.CHEST
        var guard = 0f
        while (want != null && guard < 12f) { yield(Unit); guard += dtNow }
        want = null; intent = null; side = 0f; pin = null
        target = Postures.STAND; softness = 1.1f; lead = Lead.HIPS
    }

    private suspend fun SequenceScope<Unit>.face(a: Float, within: Float = 0.12f) {
        // nobody turns round sitting down
        if (sat() && abs(round(a) - front) > 0.6f) getUp()
        free = false
        val g = round(a); side = g - front
        pin = at
        if (abs(g - front) > 0.5f && lookAt == null) { intent = toward(g); if (!hurry) rest(0.10f + rnd.nextFloat() * 0.18f) }
        wantYaw = g
        var guard = 0f
        // the hips may still be on their way when it goes on to the next thing
        while ((abs(wantYaw - front) > within || abs(bow) > within + 0.12f) && guard < 6f) { yield(Unit); guard += dtNow }
        intent = null; pin = null; side = 0f
    }

    private fun sat() = target === Postures.SIT || target === slouch

    /** Sits down where it stands: the hips go first, the front paws step back to meet them. */
    private suspend fun SequenceScope<Unit>.sit(calm: Float = 0.85f) {
        if (!sat() && place != Place.BED) glide(-9f, 0.95f / calm)
        hold(Postures.SIT, calm, 1.15f / calm, Lead.HIPS)
    }

    private fun ease(k: Float): Float { val x = k.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

    /** Springs to a spot of another surface. [out] bulges the flight towards us, around the edge of a shelf. */
    private suspend fun SequenceScope<Unit>.jump(x: Float, y: Float, to: Place, out: Float = 0f) {
        val goal = V3(x * U, y * U, to.z * U)
        val dir = atan2(goal.y - at.y, goal.x - at.x)
        val far = hypot(goal.x - at.x, goal.y - at.y)
        val hop = to == Place.BED || place == Place.BED
        if (far > 12f) face(dir)
        lookAt = goal
        val up = goal.z - at.z
        if (!hop && !hurry) {
            // it measures the distance: a look, a lower one, and the hips find their footing
            hold(Postures.STAND.with(Pose.NK to -4f, Pose.PZ to 19f, Pose.HP to 8f), 1.3f, 0.30f + rnd.nextFloat() * 0.35f)
            if (rnd.nextFloat() < 0.5f) hold(Postures.STAND.with(Pose.NK to 10f, Pose.PZ to 20f), 1.5f, 0.35f)
        }
        hold(if (hop) Postures.CROUCH.mix(Postures.STAND, 0.55f) else if (up < 0) Postures.CROUCH.with(Pose.PP to -12f, Pose.PZ to 15f, Pose.HP to -34f) else Postures.CROUCH.with(Pose.PP to 14f, Pose.HP to 34f), 2.4f, if (hop) 0.12f else 0.26f)
        if (!hop && !hurry) { wiggle = 1f; rest(0.35f + rnd.nextFloat() * 0.45f); wiggle = 0f; rest(0.10f) }
        val y0 = yaw
        var a = at
        val rise = max(goal.z, a.z) + (if (hop) 7f else if (up > 0) 7f else 5f) - min(a.z, goal.z)
        val peak = (rise + min(a.z, goal.z))
        val T = (if (hop) 0.30f else 0.36f + abs(up) * 0.0022f + far * 0.0016f) / (0.6f + 0.4f * pace)
        // time of the apex: as in free fall
        val h1 = sqrt(max(0.5f, peak - a.z)); val h2 = sqrt(max(0.5f, peak - goal.z)); val ta = h1 / (h1 + h2)
        // the push: the legs throw the body while the paws are still down
        val up0 = 2f * (peak - a.z).coerceAtLeast(0.5f) / (ta * T)
        val go = V3((goal.x - a.x) / T, (goal.y - a.y) / T, up0)
        val throwFor = min(0.10f, 2f * 9f / go.len())
        var q0 = 0f
        target = Postures.STAND.with(Pose.PP to (if (hop) 10f else if (up < 0) -14f else 30f), Pose.HP to 10f); softness = 4.5f; lead = Lead.CHEST
        while (q0 < throwFor) { q0 = min(throwFor, q0 + dtNow); boost = go * (q0 * q0 / (2 * throwFor)); boostV = go * (q0 / throwFor); thrown = true; yield(Unit) }
        thrown = false; at = at + boost; boost = V3(0f, 0f, 0f); boostV = boost; a = at
        free = true; air = true; softness = 5f
        var u = 0f
        while (u < 1f) {
            u = min(1f, u + dtNow / T)
            val z = if (u < ta) { val q = 1 - u / ta; peak - (peak - a.z) * q * q } else { val q = (u - ta) / (1 - ta); peak - (peak - goal.z) * q * q }
            at = V3(a.x + (goal.x - a.x) * u, a.y + (goal.y - a.y) * u - sin(u * PI.toFloat()).let { it * it } * out * U, z)
            yaw = y0
            val vz = if (u < ta) 1 - u / ta else -(u - ta) / (1 - ta)
            val lean = if (hop) 14f else 38f
            val open = sin(min(1f, u * 1.25f) * PI.toFloat())
            target = Postures.STAND.with(Pose.PP to vz * lean, Pose.B1 to 4f * open, Pose.B2 to -4f * (1 - open), Pose.NK to -8f, Pose.HP to vz * 14f, Pose.TP to 10f - vz * 20f, Pose.TC to 0f, Pose.EAR to 5f, Pose.PZ to 19f,
                Pose.foot(0, 0) to 14f + 6f * open - 3f * u, Pose.foot(1, 0) to 13f + 6f * open - 3f * u, Pose.foot(0, 2) to 5f * (1 - u) + 3f * open, Pose.foot(1, 2) to 5f * (1 - u) + 3f * open, Pose.foot(0, 3) to 38f * (1 - u), Pose.foot(1, 3) to 38f * (1 - u),
                Pose.foot(2, 0) to -19f - 9f * open + 7f * u, Pose.foot(3, 0) to -20f - 9f * open + 7f * u, Pose.foot(2, 2) to 5f * open, Pose.foot(3, 2) to 5f * open, Pose.foot(2, 3) to 50f * (1 - u), Pose.foot(3, 3) to 50f * (1 - u))
            yield(Unit)
        }
        // what is left of the fall goes into the legs
        val fall = 2f * (peak - goal.z).coerceAtLeast(0.5f) / ((1 - ta) * T)
        boost = at - goal; boostV = V3((goal.x - a.x) / T * 0.8f, (goal.y - a.y) / T * 0.8f, -fall)
        at = goal; place = to
        air = false; free = false
        // the front paws take the ground first, the hind ones arrive right behind
        for (i in 0..3) { val h = home(i, 0f); val q = feet[i]
            if (i < 2) { if (hypot(h.x - q.x, h.y - q.y) < 1.5f) { feet[i] = V3(q.x, q.y, at.z); swing[i] = -1f } else { lift(i, 0.075f + 0.02f * i); stepH[i] = 0.15f } }
            else { lift(i, if (hop) 0.12f else 0.10f + 0.03f * (i - 2)); stepH[i] = 0.4f } }
        lookAt = null
        // the legs take the weight
        target = Postures.STAND.with(Pose.PZ to if (hop) 18f else 17f, Pose.PP to if (up < 0) -7f else 2f, Pose.B3 to 5f, Pose.HP to -4f); softness = 4.2f
        rest(0.09f)
        target = Postures.STAND; softness = 2.0f
        rest(if (hurry) 0.06f else 0.22f)
    }

    /** Finds its way to a surface, one jump at a time. */
    private suspend fun SequenceScope<Unit>.reach(to: Place) {
        if (place != to) getUp()
        while (place != to) {
            val x = at.x / U
            when (place) {
                Place.BED -> jump(-0.17f, 5.66f, Place.FLOOR)
                Place.FLOOR -> if (to == Place.BED) { goTo(-0.20f, 5.70f, hurry); jump(Room.BED_X, Room.BED_Y, Place.BED) }
                    else { val s = if (x > 0.15f) -1f else 1f; goTo(if (s > 0) -0.14f else 0.34f, 5.52f); jump(if (s > 0) 0.24f else -0.10f, Room.SHELF_Y, Place.LOW) }
                Place.LOW -> if (to == Place.HIGH) { val s = if (x > 0f) -1f else 1f; goTo(if (s > 0) -0.10f else 0.20f, Room.SHELF_Y); jump(if (s > 0) 0.16f else -0.08f, Room.SHELF_Y, Place.HIGH, 0.26f) }
                    else { val s = if (x > 0.12f) -1f else 1f; jump((x + s * 0.24f).coerceIn(-0.12f, 0.34f), 5.60f, Place.FLOOR) }
                Place.HIGH -> { val s = if (x > -0.05f) -1f else 1f; jump((x + s * 0.22f).coerceIn(-0.25f, 0.40f), Room.SHELF_Y, Place.LOW, 0.28f) }
            }
        }
    }

    private suspend fun SequenceScope<Unit>.getUp() {
        shut = 0f; tilt = 0f; paw = -1; licks = 0f; coil = 0f
        val low = target === Postures.CURL || target === Postures.LOAF || target === Postures.LIE
        val sat = sat()
        if (low) {
            // head up, then the front, then the rump
            if (!hurry) hold(target.with(Pose.NK to 8f, Pose.HP to 0f, Pose.HY to 0f, Pose.HR to 0f, Pose.HOLD to 1f, Pose.LID to 0f), 0.9f, 0.55f)
            val wound = target[Pose.PR] > 5f
            free = false; plantNear(wound)
            hold(Postures.CROUCH.with(Pose.PZ to 13f, Pose.PP to 12f), if (hurry) 3.2f else 1.15f, if (hurry) 0.20f else 0.55f, Lead.CHEST)
        }
        if (sat) {
            // the weight goes forwards over the front paws before the rump leaves the floor; the hind ones push from where they are
            glide(10.5f, if (hurry) 0.34f else 0.85f)
            if (!hurry) hold(Postures.SIT.with(Pose.PX to -7.6f, Pose.PZ to 9.6f, Pose.PP to 40f, Pose.NK to -10f), 1.8f, 0.20f, Lead.HEAD)
        }
        target = Postures.STAND; softness = if (hurry) 3f else 1.25f; lead = Lead.CHEST
        if (hurry && sat) { var guard = 0f; while (pose[Pose.PZ] < 15.5f && guard < 0.5f) { yield(Unit); guard += dtNow } } else rest(if (hurry) 0.10f else 0.62f)
    }

    /** After lying down. Unless it was wound up, the hind feet are already under it and only have to push. */
    private fun plantNear(wound: Boolean) { for (i in 0..3) if (i > 1 && !wound) { feet[i] = V3(feet[i].x, feet[i].y, at.z); swing[i] = -1f; planted[i] = 0f } else { lift(i, if (hurry) 0.12f else 0.20f + 0.06f * i); stepH[i] = 0.5f } }

    // ================================================================= scenes

    private var turns = 0; private var treat = 1
    private var chase_ = false; private var again = false; private var creep = false

    private suspend fun SequenceScope<Unit>.turnRug() {
        val awake = shut < 0.5f
        shut = 0f; lookAt = if (awake) yarn.at * U else eye()
        if (!awake) rest(0.18f)
        reach(Place.FLOOR)
        // nearly always the ball; now and then, when nobody expects it, something else
        if (turns++ >= treat && crawls) { treat = turns + 3 + rnd.nextInt(4); crawlUnder() } else batYarn()
        while (again) { again = false; hurry = true; batYarn() }
        idle()
    }

    /** One blow at the ball of yarn: it rolls over the rug and weaves the next one. */
    private suspend fun SequenceScope<Unit>.batYarn() {
        lookAt = yarn.at * U
        while (yarn.rolling) yield(Unit)
        // to within an arm's length of it, coming from the wall
        val a = -0.88f + around(0.06f); val arm = 19.5f * CatBody.SCALE
        goTo(Yarn.HX - cos(a) * arm, Yarn.HY - sin(a) * arm, true)
        face(a, 0.42f)
        lookAt = yarn.at * U
        val ball = yarn.at * U; val left = V3(-sin(a), cos(a), 0f); val on = V3(cos(a), sin(a), 0f)
        // down in front, one paw up and round behind the ball
        target = Postures.STAND.with(Pose.PZ to 18.6f, Pose.PP to -9f, Pose.PX to -13f, Pose.B3 to 2f, Pose.NK to 2f, Pose.PR to 4f, Pose.TP to 30f, Pose.TW_ to 1.8f); softness = 2.6f; lead = Lead.CHEST
        fun paw(p: V3, sec: Float) { batTo[0].go(p.x, sec); batTo[1].go(p.y, sec); batTo[2].go(p.z, sec) }
        batTo[0].set(feet[0].x); batTo[1].set(feet[0].y); batTo[2].set(feet[0].z)
        batK.go(1f, 0.10f); paw(ball + left * 7.5f - on * 1.5f + V3(0f, 0f, 7.5f), 0.19f); rest(0.16f)
        paw(ball - left * 6.5f - on * 1.0f + V3(0f, 0f, 1.5f), 0.17f); rest(0.075f)
        yarn.hit(1.35f / (0.7f + 0.3f * pace)); chase_ = true
        rest(0.12f); batK.go(0f, 0.30f)
        target = Postures.STAND.with(Pose.PZ to 19.4f, Pose.NK to -4f); softness = 1.5f
        rest(0.34f)
        hurry = false
        // and then it sits down to see it go, and come back
        rest(0.25f); if (!again && !hurry) sit(1.05f)
        while (yarn.rolling && !hurry) yield(Unit)
        if (hurry) return
        rest(0.5f + rnd.nextFloat() * 0.6f)
        lookAt = eye(); rest(0.7f + rnd.nextFloat() * 0.6f)
        if (rnd.nextFloat() < 0.6f) { slow = true; blink = 0f }
        rest(1.6f)
    }

    private suspend fun SequenceScope<Unit>.pass(x: Float, y: Float, near: Float = 17f) {
        want = V3(x * U, y * U, at.z); var guard = 0f
        while (want != null && hypot(x * U - at.x, y * U - at.y) > near && guard < 5f) { yield(Unit); guard += dtNow }
    }

    /** In by the edge at the wall and out by ours: whatever it goes under has changed when it has passed. */
    private suspend fun SequenceScope<Unit>.crawlUnder() {
        val s = if (at.x > 0.02f * U) 1f else -1f
        goTo(s * 0.20f, 5.80f, true)
        lookAt = V3(s * 0.10f * U, 5.5f * U, 0f)
        face((-PI / 2).toFloat() - s * 0.30f, 0.22f)
        // nose to the floor, rump down
        target = CREEP; softness = 2.2f; lead = Lead.HEAD; rest(0.30f)
        under = true; crawl = 0f; creep = true; fast = false; free = false; lookAt = null
        pass(s * 0.13f, 5.30f); pass(-s * 0.15f, 4.78f); pass(-s * 0.02f, 4.25f, 9f)
        pass(-s * 0.02f, 4.115f, 2.2f); want = null
        // a head comes out
        lookAt = eye(); target = CREEP.with(Pose.NK to 2f, Pose.PZ to 11.5f, Pose.HP to 4f, Pose.B3 to 0f, Pose.EAR to 4f); softness = 1.5f; lead = Lead.HEAD
        rest(0.55f); earTo[0] = 1.2f; earTo[1] = 1.0f; nextEar = 0.3f; rest(0.8f)
        if (!again) { if (rnd.nextFloat() < 0.6f) { slow = true; blink = 0f }; rest(1.0f) }
        lookAt = null; target = CREEP.with(Pose.NK to 10f, Pose.PZ to 12.5f, Pose.EAR to 0f); softness = 1.4f
        pass(-s * 0.02f, 3.70f, 3f); under = false; creep = false; want = null
        target = Postures.WALK; softness = 1.4f; lead = Lead.CHEST
        // round and back along the side, over the rug
        fast = again; pass(-s * 0.32f, 4.10f, 12f); target = Postures.WALK; pass(-s * 0.36f, 5.2f, 14f); hurry = again
        if (again) return
        goTo(-s * 0.10f, 5.70f); face((-PI / 2).toFloat() + around(0.3f), 0.2f); sit(0.9f); lookAt = eye(); rest(1.8f)
    }
    private val CREEP = Postures.WALK.with(Pose.PZ to 11.6f, Pose.PP to -3f, Pose.B1 to -2f, Pose.B2 to 0f, Pose.B3 to -2f, Pose.NK to 24f, Pose.HP to -12f, Pose.EAR to 45f, Pose.TP to 6f, Pose.TC to 0f, Pose.TW_ to 0.3f,
        Pose.foot(0, 1) to 3f, Pose.foot(1, 1) to -3f, Pose.foot(2, 1) to 3.4f, Pose.foot(3, 1) to -3.4f)

    /** The new side follows the cat, row by row, and runs out to the edges behind it. */
    private fun crawling(dt: Float) {
        if (crawl < 0f) return
        val len = Room.RUG_FAR - Room.RUG_NEAR
        val was = crawl
        // the middle of the back, where the bulge is highest
        val v = (Room.RUG_FAR - (at.y + 2f) / U) / len
        crawl = if (under) max(crawl, v).let { if (v > 0.80f) it + dt * 0.55f else it } else crawl + dt * 0.8f
        val x = (at.x / U / Room.RUG_X * 0.5f + 0.5f).coerceIn(0.05f, 0.95f)
        for (i in crossed.indices) if (i / (Yarn.ROWS - 1f) >= was) crossed[i] = x
        if (crawl > 1.34f) { if (!finished) { finished = true; done = true }; if (!under) { crawl = -1f; finished = false } }
    }
    private var finished = false

    /** Where we are, looking in through the screen. */
    private fun eye() = V3(0f, 3.2f * U, 1.35f * U)

    private suspend fun SequenceScope<Unit>.wake() { target = Postures.SIT; rest(3f); idle() }

    private suspend fun SequenceScope<Unit>.idle() {
        while (true) {
            lookAt = null
            val sleepy = min(1f, 0.25f + night * 0.35f + tired * 0.6f - music * 0.3f)
            val r = rnd.nextFloat()
            when {
                tired > 0.7f -> nap(120f)
                r < 0.30f + sleepy * 0.35f -> if (place == Place.BED || rnd.nextFloat() < 0.75f) nap(40f + rnd.nextFloat() * 60f) else loaf(25f + rnd.nextFloat() * 25f)
                r < 0.62f -> sitAround(10f + rnd.nextFloat() * 14f)
                r < 0.84f -> prowl()
                else -> { if (place != Place.BED) stretch(); sitAround(8f) }
            }
        }
    }

    private suspend fun SequenceScope<Unit>.sitAround(sec: Float) {
        if (place == Place.BED) reach(Place.FLOOR)
        else if (place == Place.FLOOR && rnd.nextFloat() < 0.5f) { getUp(); goTo(-0.12f + rnd.nextFloat() * 0.36f, 5.65f + rnd.nextFloat() * 0.06f) }
        // three quarters towards us, always
        if (place == Place.FLOOR) face((-PI / 2).toFloat() + (rnd.nextFloat() - 0.5f) * 1.5f, 0.15f)
        else { val a = 0.62f + around(0.14f); face(if (cos(yaw) > 0) -a else -PI.toFloat() + a, 0.15f) }      // along the shelf: across it there is no room
        sit(0.80f)
        val end = time + sec
        while (time < end) {
            val r = rnd.nextFloat()
            when {
                r < 0.15f -> groom()
                r < 0.27f && place == Place.FLOOR -> flank()
                r < 0.44f -> { shuffle(); if (rnd.nextFloat() < 0.7f) settleIn() }
                r < 0.64f -> {
                    lookAt = eye(); rest(about(1.6f))
                    if (rnd.nextFloat() < 0.4f) { tilt = (if (rnd.nextBoolean()) 1f else -1f) * (8f + rnd.nextFloat() * 10f); rest(about(1.5f)); tilt = 0f }
                    if (rnd.nextFloat() < 0.45f) { slow = true; blink = 0f; rest(1.9f) }
                    rest(about(1.4f))
                }
                r < 0.72f -> { lookAt = null; rest(about(2.5f)) }
                else -> repeat(1 + rnd.nextInt(3)) {
                    // something over there: a look, and often another one close by
                    val p = V3(around(1.1f) * U, (4.4f + rnd.nextFloat() * 1.4f) * U, rnd.nextFloat() * 0.9f * U)
                    lookAt = p; if (rnd.nextFloat() < 0.5f) { earTo[0] = 0.9f; earTo[1] = 0.8f; nextEar = 0f }
                    rest(about(1.1f))
                    if (rnd.nextFloat() < 0.5f) { lookAt = V3(p.x + around(12f), p.y + around(12f), max(0f, p.z + around(9f))); rest(about(0.9f)) }
                }
            }
        }
        lookAt = null
    }

    /** Gets comfortable: a paw is lifted and put down again, the weight changes side. */
    private suspend fun SequenceScope<Unit>.shuffle() {
        val i = rnd.nextInt(2)
        lift(i, 0.26f + rnd.nextFloat() * 0.10f); stepX[i] = around(1.3f); stepY[i] = around(0.8f); stepH[i] = 0.55f
        lean = around(1f)
        rest(0.35f + rnd.nextFloat() * 0.3f)
        if (rnd.nextBoolean()) { val j = 1 - i; lift(j, 0.26f + rnd.nextFloat() * 0.10f); stepX[j] = around(1.0f); stepY[j] = around(0.6f); stepH[j] = 0.5f; rest(0.5f) }
        rest(about(0.9f))
    }
    /** No two ways of sitting are the same: straighter or rounder, on one hip or the other, the chest to one side. */
    private suspend fun SequenceScope<Unit>.settleIn() {
        val s = if (rnd.nextBoolean()) 1f else -1f; val tall = around(1f); val k = 0.5f + rnd.nextFloat() * 0.5f
        val p = Postures.SIT.with(Pose.PP to 47f + 5f * tall, Pose.PZ to 8.6f + 0.35f * tall, Pose.B1 to -9f - 3f * tall, Pose.B2 to -10f + 1f * tall, Pose.B3 to -10f + 3f * tall, Pose.NK to -6f * tall, Pose.PR to s * 5f * k, Pose.PY to -s * 0.7f * k,
            Pose.S1 to s * 6f * k, Pose.S2 to s * 3f * k, Pose.S3 to -s * 6f * k, Pose.TW to -s * 6f * k, Pose.HR to -s * 3f * k, Pose.TS to if (rnd.nextFloat() < 0.4f) 27f + around(8f) else Postures.SIT[Pose.TS])
        slouch = p; hold(p, 0.62f, 1.3f, Lead.HIPS); rest(about(1.2f))
    }
    private var slouch: Pose? = null

    /** Winds itself round and licks its flank, in long strokes along the coat. */
    private suspend fun SequenceScope<Unit>.flank() {
        lookAt = null
        // side on, so that we see it wind itself round towards us
        if (abs(cos(yaw)) < 0.80f) { getUp(); face(if (rnd.nextBoolean()) -0.25f else -PI.toFloat() + 0.25f, 0.2f); sit(0.85f); rest(0.5f) }
        val s = if (cos(yaw) > 0f) -1f else 1f
        val lick = Postures.SIT.with(Pose.PP to 44f, Pose.PX to -8.8f, Pose.PZ to 8.4f, Pose.B1 to -13f, Pose.B2 to -15f, Pose.B3 to -15f, Pose.S2 to s * 6f, Pose.S3 to s * 14f, Pose.TW to -s * 6f, Pose.HY to s * 84f, Pose.HP to -38f, Pose.HR to -s * 10f, Pose.NK to -8f, Pose.HOLD to 0.9f, Pose.PR to -s * 6f)
        target = lick; softness = 0.80f; lead = Lead.HEAD; rest(0.20f)
        coil = s * 1.10f; rest(0.75f); shut = 0.6f; rest(0.35f)
        repeat(2 + rnd.nextInt(3)) {
            lickHz = 1.7f + rnd.nextFloat() * 0.5f; licks = 1.25f; rest((3 + rnd.nextInt(4)) / lickHz); licks = 0f
            rest(0.15f + rnd.nextFloat() * 0.35f)
            // a little further back, or lower down
            coil = s * (0.95f + rnd.nextFloat() * 0.30f); softness = 1.0f
            target = lick.with(Pose.HP to -42f + around(10f), Pose.HY to s * (81f + around(5f)), Pose.B2 to -15f + around(4f), Pose.S3 to s * (14f + around(5f))); rest(0.35f)
        }
        shut = 0f; target = lick.with(Pose.HP to -6f, Pose.HY to s * 60f, Pose.NK to 0f); rest(0.30f)
        coil = 0f; hold(Postures.SIT, 0.75f, 1.1f, Lead.HEAD)
    }

    /** Its back goes up like a bridge, from the loins to the neck, and comes down slowly. */
    private suspend fun SequenceScope<Unit>.arch() {
        hold(Postures.STAND.with(Pose.PX to -12f, Pose.PZ to 22.4f, Pose.PP to 24f, Pose.B1 to -15f, Pose.B2 to -24f, Pose.B3 to -20f, Pose.NK to 26f, Pose.HP to -34f, Pose.TP to 30f, Pose.TC to -12f, Pose.LID to 0.9f, Pose.EAR to 12f,
            Pose.foot(0, 0) to 7.5f, Pose.foot(1, 0) to 7.5f, Pose.foot(2, 0) to -12.5f, Pose.foot(3, 0) to -12.5f), 0.62f, 1.9f, Lead.HIPS)
        rest(0.35f)
        hold(Postures.STAND, 0.70f, 1.1f, Lead.HIPS)
    }

    private var lean = 0f; private val leanE = Ease(0f, 0.7f)

    private fun pawGo(x: Float, y: Float, z: Float, sec: Float) { if (pawK.x < 0.03f) { pawTo[0].set(x); pawTo[1].set(y); pawTo[2].set(z) } else { pawTo[0].go(x, sec); pawTo[1].go(y, sec); pawTo[2].go(z, sec) } }

    /** Licks a front paw and draws it over the cheek. */
    private suspend fun SequenceScope<Unit>.groom() {
        lookAt = null
        val side = if (rnd.nextBoolean()) 0 else 1
        val s = if (side == 0) 1f else -1f
        // the weight goes to the other paw, then this one comes up while the head comes down to it
        lean = -s * 0.9f; rest(0.25f)
        val lick = Postures.SIT.with(Pose.HP to -26f, Pose.HY to s * 10f, Pose.NK to -8f, Pose.PR to -s * 3f)
        target = lick; softness = 1.15f; lead = Lead.HEAD
        pawPitch = 38f; pawGo(6.6f, s * 0.9f, -4.6f, 0.3f)
        rest(0.12f); paw = side; pawK.go(1f, 0.55f)
        rest(0.30f); shut = 0.55f; rest(0.25f)
        repeat(3 + rnd.nextInt(3)) { k ->
            pawPitch = 38f; pawGo(6.6f + around(0.3f), s * (0.7f + rnd.nextFloat() * 0.6f), -4.6f + around(0.4f), 0.34f)
            if (k > 0) rest(0.22f)
            lickHz = 2.3f + rnd.nextFloat() * 0.8f; licks = 0.8f + rnd.nextFloat() * 0.4f
            rest((2 + rnd.nextInt(4)) / lickHz); licks = 0f
            rest(0.08f + rnd.nextFloat() * 0.25f)
            if (k > 0) repeat(1 + rnd.nextInt(3)) { q ->
                // from behind the ear, over the eye, down to the mouth; the head leans into it
                target = lick.with(Pose.HR to s * (15f + around(4f)), Pose.HP to -17f + around(4f), Pose.HY to -s * 7f, Pose.NK to -4f); softness = 2.0f
                pawPitch = 74f; pawGo(1.2f + around(0.5f), s * (5.2f + around(0.3f)), 1.6f + around(0.6f), if (q == 0) 0.40f else 0.30f); rest(if (q == 0) 0.40f else 0.30f)
                target = lick.with(Pose.HR to s * 5f, Pose.HP to -27f + around(3f), Pose.HY to s * 6f)
                val t = 0.36f + rnd.nextFloat() * 0.16f; pawGo(5.5f, s * 3.4f, -4.1f, t); rest(t * 0.92f)
            }
            target = lick
        }
        shut = 0f; paw = -1; pawK.go(0f, 0.50f); lean = 0f
        rest(0.18f)
        hold(Postures.SIT, 0.95f, 0.9f, Lead.HEAD)
    }

    private suspend fun SequenceScope<Unit>.stretch() {
        getUp()
        face(if (rnd.nextBoolean()) -0.35f else (-PI + 0.35).toFloat())
        if (rnd.nextFloat() < 0.45f) arch()
        // the front paws walk out, the chest sinks between them, and at the end it trembles a little
        hold(Postures.STRETCH.with(Pose.PP to -14f, Pose.PZ to 19.5f, Pose.B3 to 6f), 0.95f, 0.75f, Lead.CHEST)
        hold(Postures.STRETCH, 0.70f, 1.5f, Lead.CHEST)
        hold(Postures.STRETCH.with(Pose.B1 to -2f, Pose.PZ to 21.4f, Pose.PP to -30f, Pose.EAR to 20f, Pose.LID to 1f), 0.75f, 1.1f, Lead.HIPS)
        // then forwards, one hind leg after the other
        hold(Postures.STAND.with(Pose.PX to -10.5f, Pose.PZ to 20.2f, Pose.NK to 12f, Pose.HP to 12f, Pose.B2 to 6f), 0.80f, 1.1f, Lead.HEAD)
        hold(Postures.STAND, 0.9f, 0.7f, Lead.HEAD)
    }

    private suspend fun SequenceScope<Unit>.nap(sec: Float) {
        reach(Place.BED)
        // round and round before lying down
        face(-0.4f, 0.4f); if (!hurry) face(-2.4f, 0.4f)
        face(1.5f, 0.2f)
        lookAt = toward(yaw + 0.6f, 25f, 0f); rest(0.4f + rnd.nextFloat() * 0.5f)
        hold(Postures.CROUCH.with(Pose.PZ to 10f, Pose.HP to -22f), 0.75f, 0.85f, Lead.HIPS)
        // down on one hip, and only then it winds up; the head is the last to settle
        free = true; lookAt = null
        hold(Postures.CROUCH.mix(Postures.CURL, 0.45f).with(Pose.HP to -14f, Pose.HOLD to 0.8f, Pose.LID to 0.3f), 0.70f, 0.9f, Lead.HIPS)
        target = Postures.CURL; softness = 0.48f; lead = Lead.HIPS
        rest(1.6f); shut = 0.7f; rest(1.0f); sigh = 1f; rest(1.4f); shut = 1f
        val end = time + sec
        while (time < end) { rest(6f + rnd.nextFloat() * 14f); if (rnd.nextFloat() < 0.35f) { body.flick = around(16f); body.flickAt = time; body.flickFrom = 4 } else if (rnd.nextFloat() < 0.3f) sigh = 1f }
        // wakes up little by little
        shut = 0.5f; rest(1.4f); shut = 0f
        getUp()
        if (rnd.nextFloat() < 0.8f) { reach(Place.FLOOR); stretch() }
    }

    private suspend fun SequenceScope<Unit>.loaf(sec: Float) {
        if (rnd.nextFloat() < 0.5f && tired < 0.5f) reach(if (rnd.nextBoolean()) Place.LOW else Place.HIGH)
        if (place == Place.BED) reach(Place.FLOOR)
        if (place == Place.FLOOR) goTo(0.02f + rnd.nextFloat() * 0.2f, 5.74f) else goTo(-0.15f + rnd.nextFloat() * 0.35f, Room.SHELF_Y)
        face(if (rnd.nextBoolean()) -0.45f else (-PI + 0.45).toFloat())
        loafHere(sec)
        getUp()
    }

    private suspend fun SequenceScope<Unit>.loafHere(sec: Float) {
        // elbows first, then the rump
        hold(Postures.CROUCH.with(Pose.PZ to 12f, Pose.PP to -8f, Pose.HP to -12f), 0.85f, 0.65f, Lead.CHEST)
        hold(Postures.CROUCH.with(Pose.PZ to 8.5f), 0.95f, 0.55f, Lead.HIPS)
        free = true
        target = if (rnd.nextFloat() < 0.4f) Postures.LIE else Postures.LOAF; softness = 0.62f; lead = Lead.HIPS
        rest(1.4f); sigh = 1f
        val end = time + sec
        while (time < end) {
            rest(2f + rnd.nextFloat() * 5f)
            lookAt = if (rnd.nextFloat() < 0.5f) eye() else V3((rnd.nextFloat() - 0.5f) * 2f * U, 4.6f * U, rnd.nextFloat() * 0.6f * U)
            rest(1.5f + rnd.nextFloat() * 2f)
            if (rnd.nextFloat() < 0.6f) lookAt = null
        }
        lookAt = null
    }

    /** A walk round the house, shelves included. */
    private suspend fun SequenceScope<Unit>.prowl() {
        val to = when (place) {
            Place.BED -> Place.FLOOR
            Place.FLOOR -> if (rnd.nextFloat() < 0.8f) Place.LOW else Place.FLOOR
            Place.LOW -> if (rnd.nextFloat() < 0.5f) Place.HIGH else Place.FLOOR
            Place.HIGH -> Place.LOW
        }
        getUp()
        if (to != place) reach(to)
        repeat(1 + rnd.nextInt(2)) {
            when (place) {
                Place.FLOOR -> goTo(-0.16f + rnd.nextFloat() * 0.50f, 5.60f + rnd.nextFloat() * 0.14f)
                Place.LOW -> goTo(if (at.x > 0.1f * U) -0.30f + rnd.nextFloat() * 0.15f else 0.32f + rnd.nextFloat() * 0.18f, Room.SHELF_Y)
                Place.HIGH -> goTo(if (at.x > -0.1f * U) -0.48f + rnd.nextFloat() * 0.15f else 0.12f + rnd.nextFloat() * 0.18f, Room.SHELF_Y)
                Place.BED -> {}
            }
            lookAt = if (rnd.nextBoolean()) eye() else null
            rest(0.8f + rnd.nextFloat() * 1.8f)
            lookAt = null
        }
        sitAround(6f + rnd.nextFloat() * 8f)
    }

    // ================================================================= every frame

    private var dtNow = 1 / 60f

    fun step(dt0: Float) {
        val dt = dt0.coerceIn(0.001f, 0.05f)
        dtNow = dt; time += dt
        if (landed && !air && !thrown) changeRug()
        if (life.hasNext()) life.next() else life = iterator { idle() }
        // whoever is waiting for the ball sees it come back a little faster
        yarn.step(dt * pace * (if (hurry && yarn.weave < 0f) 2.2f else 1f)); if (yarn.takeWoven()) done = true
        if (chase_) { lookAt = yarn.at * U; if (!yarn.rolling) chase_ = false }
        crawling(dt)
        walk(dt)
        freeFor = if (free) freeFor + dt else 0f
        if (!free) steps(dt)
        posture(dt)
        carry(dt)
        stir(dt)
    }

    /** Anything that the eye would follow asks for the full frame rate. */
    private val before = FloatArray(64); private var stirred = 0f
    private fun stir(dt: Float) {
        val b = body.balls; var top = 0f
        for (i in 0 until 16) { val q = i * 4; top = max(top, abs(b[q] - before[q]) + abs(b[q + 1] - before[q + 1]) + abs(b[q + 2] - before[q + 2])) }
        b.copyInto(before)
        stirred = if (top / dt > 0.016f || abs(headY.v) > 5f || abs(headP.v) > 5f || abs(headR.v) > 5f) 0.35f else stirred - dt
        moving = air || under || crawl >= 0f || yarn.rolling || hurry || stirred > 0f
    }

    private fun group(i: Int) = when (i) {
        Pose.NK, Pose.HP, Pose.HY, Pose.HR, Pose.HOLD, Pose.EAR, Pose.LID -> 0
        Pose.B3, Pose.S3 -> 1
        Pose.B2, Pose.S2, Pose.TW -> 2
        Pose.B1, Pose.S1 -> 3
        in Pose.PX..Pose.PYAW -> 4
        in Pose.TP..Pose.TW_ -> 6
        else -> 5
    }
    private val span = floatArrayOf(0.85f, 1f, 1f, 1f, 1f, 0.9f, 1.5f)

    /** From one posture to the next: each part sets off at its own moment and takes its own time. */
    private fun posture(dt: Float) {
        val soft = softness * (0.6f + 0.4f * pace)
        if (air) {
            // in the air the posture is told frame by frame
            if (!chasing) { chasing = true; for (i in 0 until Pose.N) { chase[i].x = now[i].x; chase[i].v = now[i].v } }
            for (i in 0 until Pose.N) pose[i] = chase[i].to(target[i], dt, soft / 1.1f)
            return
        }
        val base = 0.98f / soft
        val landing = chasing
        if (chasing) { chasing = false; for (i in 0 until Pose.N) { now[i].set(chase[i].x, chase[i].v); goal[i] = target[i]; now[i].go(target[i], base); due[i] = -1f } }
        for (i in 0 until Pose.N) {
            if (!landing && abs(target[i] - goal[i]) > 1e-3f) {
                goal[i] = target[i]; val g = group(i)
                due[i] = time + lead.lag[g] * base; lasts[i] = base * span[g] * (0.88f + rnd.nextFloat() * 0.24f)
            }
            if (due[i] >= 0f && time >= due[i]) { now[i].go(goal[i], lasts[i]); due[i] = -1f }
            pose[i] = now[i].step(dt)
        }
    }

    private var turn = 0f                              // how fast the shoulders are turning
    private var turnHips = 0f                          // and the hips
    /** The bend of the back: how far the shoulders are turned from the hips. [yaw] is the way the hips point. */
    private var bow = 0f
    private val front get() = yaw + bow
    /** Where it means to stay while it turns on the spot. */
    private var pin: V3? = null
    private var glance = 0f
    /** Winds its back round to one side, on purpose. */
    private var coil = 0f
    /** Which way round it is turning, and how much is left of it. */
    private var side = 0f
    /** This direction, counted from where the shoulders look: the short way round, or the one that shows its face to us. */
    private fun round(a: Float): Float {
        var g = a; while (g - front > PI) g -= (2 * PI).toFloat(); while (g - front < -PI) g += (2 * PI).toFloat()
        if (abs(g - front) > 2.4f && sin((front + g) / 2) > 0.2f) g += if (g > front) -(2 * PI).toFloat() else (2 * PI).toFloat()
        return g
    }

    /** A point [x] ahead on the back bone, seen from the standing point, when the back is bent by [b]. */
    private fun along(x: Float, b: Float): V3 {
        // the joints of the back, as they lie over the ground in this posture
        val a0 = pose[Pose.PP] * D; val a1 = a0 + pose[Pose.B1] * D; val a2 = a1 + pose[Pose.B2] * D
        val j1 = pose[Pose.PX] + 5.5f * cos(a0); val j2 = j1 + 6.5f * cos(a1); val j3 = j2 + 6f * cos(a2)
        if (x <= j1) return V3(x, 0f, 0f)
        val h1 = b * CatBody.F1; val h2 = h1 + b * CatBody.F2
        val s1 = min(x, j2) - j1; val s2 = (min(x, j3) - j2).coerceAtLeast(0f); val s3 = (x - j3).coerceAtLeast(0f)
        return V3(j1 + s1 * cos(h1) + s2 * cos(h2) + s3 * cos(b), s1 * sin(h1) + s2 * sin(h2) + s3 * sin(b), 0f)
    }
    private val SHOULDER = 9f
    private fun spun(p: V3, a: Float) = V3(p.x * cos(a) - p.y * sin(a), p.x * sin(a) + p.y * cos(a), 0f)
    /** Turns the hips by [by] around the shoulders, which stay where they are and look where they looked. */
    private fun swingHips(by: Float) {
        val c = spun(along(SHOULDER, bow), yaw); yaw += by; bow -= by
        val d = c - spun(along(SHOULDER, bow), yaw); at = V3(at.x + d.x, at.y + d.y, at.z)
    }
    private var push = 0f                              // forward acceleration

    /** Heading, speed and the clock of the gait. */
    private fun walk(dt: Float) {
        val g = want
        var turnTo = wantYaw
        var v = 0f
        if (g != null) {
            val dx = g.x - at.x; val dy = g.y - at.y; val d = hypot(dx, dy)
            val top = (if (fast) 104f else if (creep) 74f else 45f) * (0.55f + 0.45f * pace)
            if (d < (if (fast) 4f else 1.8f)) { want = null; wantYaw = front; turnTo = front }
            else {
                turnTo = atan2(dy, dx)
                turnTo = round(turnTo)
                // once it has chosen a side it does not change its mind half way
                if (abs(turnTo - front) > 2.6f && abs(turn) > 0.5f && (turnTo - front) * turn < 0) turnTo += if (turn > 0) (2 * PI).toFloat() else -(2 * PI).toFloat()
                // almost there, or just past it: good enough
                if (d < 14f && speed > 6f && abs(turnTo - front) > 1.3f) { want = null; turnTo = front }
                if (d < 9f) turnTo = front + (turnTo - front).coerceIn(-0.25f, 0.25f)
                wantYaw = turnTo; side = turnTo - front
                // it sets off while still turning, and brakes in time
                val e = abs(turnTo - front); val ahead = if (e > 1.3f) 0f else { val c = max(0f, cos(e * 1.15f)); c * c }
                v = min(top, sqrt(2f * (if (fast) 330f else 78f) * d) * 0.92f + 3f) * ahead
            }
        }
        if (air) { speed = 0f; push = 0f; turn = 0f; turnHips = 0f; bow *= 1f - min(1f, dt * 7f); lag(dt); return }
        val most = if (fast || hurry) 520f else 115f
        val a = ((v - speed) * (if (fast || hurry) 9f else 5f)).coerceIn(-most * 1.3f, most)
        push += (a - push) * min(1f, dt * 12f)
        speed = max(0f, speed + push * dt)
        if (g == null && speed < 1.5f) { speed = 0f; push = 0f }
        val brisk = fast || hurry
        // the shoulders set off first: they may turn far from the hips before these have to follow
        val still = g == null && speed < 6f
        val err = turnTo + (if (still && !free) glance else 0f) - front
        val top = if (brisk) 5.6f else if (still) 2.2f else 2.7f
        val room = 1.38f - bow * (if (err > 0) 1f else -1f)          // the back does not bend any further than this
        val to = (err * (if (brisk) 6.5f else 3.0f)).coerceIn(-top, top) * ease((room + 0.10f) / 0.45f)
        turn += (to - turn) * min(1f, dt * (if (brisk) 15f else 6f))
        bow += turn * dt
        // the hips: led along by the body when it walks; on the spot they wait, and then step round behind the shoulders
        val left = turnTo - yaw
        val hipTo = if (free) left.coerceIn(-0.8f, 0.8f) * 1.5f
            else {
                val led = speed * sin(bow * 0.80f) / 17f
                val wait = max(ease((abs(bow) - 0.50f) / 0.55f), 1f - ease((abs(turnTo - front) - 0.10f) / 0.55f))
                val own = (left * (if (brisk) 6f else 3.0f)).coerceIn(-top, top) * wait
                val k = min(1f, speed / 22f); led * k + own * (1f - k)
            }
        // and only over legs that are standing: folded under it they would be left behind
        val upright = if (free) 1f else ease((pose[Pose.PZ] - 11.5f) / 6f) * ease((34f - pose[Pose.PP]) / 16f)
        turnHips += (hipTo * upright - turnHips) * min(1f, dt * (if (brisk) 14f else 6f))
        swingHips(turnHips * dt)
        pin?.let { val k = min(1f, dt * 2.4f) * min(1f, (abs(turn) + abs(turnHips)) / 0.8f); if (speed < 6f) at = V3(at.x + (it.x - at.x) * k, at.y + (it.y - at.y) * k, at.z) }
        if (g != null && speed > 9f) pin = null
        // each stride pushes twice
        val s = speed * (1f + 0.07f * min(1f, speed / 30f) * sin(4 * PI.toFloat() * phase + 0.9f))
        at = V3(at.x + cos(front) * s * dt, at.y + sin(front) * s * dt, at.z)
        lag(dt)
        if (speed > 2f) phase += dt * rhythm()
        phase -= floor(phase)
    }
    private fun lag(dt: Float) { val x = slide.step(dt); val d = x - slid; slid = x; if (d != 0f && !air) at = V3(at.x + cos(yaw) * d, at.y + sin(yaw) * d, at.z) }

    // strides of 0.7 s at 0.6 m/s, as measured in real cats
    private fun rhythm() = if (fast) 1.50f + speed / 70f else 0.72f + speed / 47f
    private fun duty() = if (fast) 0.48f else 0.62f

    private fun heading(i: Int) = if (i < 2) front else yaw
    /** Where foot [i] belongs [later] seconds from now, if the body goes on turning and walking as it does. */
    private fun home(i: Int, later: Float): V3 {
        val df = (turn * later).let { val e = wantYaw + (if (want == null && !free) glance else 0f) - front; if (it * e <= 0f) 0f else if (abs(it) > abs(e)) e else it }
        val dh = (turnHips * later).let { val e = wantYaw - yaw; if (it * e <= 0f) 0f else if (abs(it) > abs(e)) e else it }
        val b1 = (bow + df).coerceIn(-1.4f, 1.4f); val b2 = b1 - dh; val y2 = yaw + dh
        val sh = spun(along(SHOULDER, b1), yaw) - spun(along(SHOULDER, b2), y2)
        val go = speed * later; val dir = front + df * 0.5f
        val fx = spot[i * 2].x + stepX[i]; val fy = spot[i * 2 + 1].x + stepY[i]
        val h = if (i < 2) y2 + b2 else y2
        val q = if (i < 2) spun(along(fx, b2), y2) + spun(V3(0f, fy, 0f), h) else spun(V3(fx, fy, 0f), h)
        var x = at.x + sh.x + cos(dir) * go + q.x; var y = at.y + sh.y + sin(dir) * go + q.y
        if (place == Place.LOW || place == Place.HIGH) y = y.coerceIn(5.795f * U, 5.955f * U)     // the shelf ends there
        if (place == Place.BED) { val bx = x - Room.BED_X * U; val by = y - Room.BED_Y * U; val r = hypot(bx, by); val m = 12.5f; if (r > m) { x = Room.BED_X * U + bx * m / r; y = Room.BED_Y * U + by * m / r } }
        return V3(x, y, at.z)
    }

    private val beatOf = floatArrayOf(0.25f, 0.75f, 0.0f, 0.5f)       // walk: hind left, fore left, hind right, fore right
    private val trotOf = floatArrayOf(0.5f, 0.0f, 0.0f, 0.5f)         // trot: diagonal pairs

    private fun lift(i: Int, sec: Float) {
        from[i] = feet[i]; fromYaw[i] = fyaw[i]; fromPitch[i] = fpitch[i]; swing[i] = 0f; swingFor[i] = sec
        stepX[i] = around(0.5f); stepY[i] = around(0.35f); stepH[i] = 0.82f + rnd.nextFloat() * 0.40f
    }

    /** A leg on its way goes round the one that stands beside it, never through it. */
    private fun apart(i: Int, p: V3): V3 {
        val o = feet[i xor 1]; val h = heading(i); val s = if (i % 2 == 0) 1f else -1f; val c = cos(h); val n = sin(h)
        val dx = c * (p.x - o.x) + n * (p.y - o.y); val dy = s * (-n * (p.x - o.x) + c * (p.y - o.y))
        val room = if (i < 2) 3.2f * (1f - ease((abs(dx) - 2.5f) / 3.5f)) else 4.4f * (1f - ease((abs(dx) - 4.5f) / 5f))
        val by = max(0f, room - dy) * s
        var x = p.x - n * by; var y = p.y + c * by
        // and a front paw does not tread on the hind ones
        if (i < 2) for (j in 2..3) { val ex = x - feet[j].x; val ey = y - feet[j].y; val d = hypot(ex, ey); if (d < 5.2f && d > 0.01f) { val k = 5.2f / d; x = feet[j].x + ex * k; y = feet[j].y + ey * k } }
        return V3(x, y, p.z)
    }

    /** Each foot stays where it is until its turn comes, then swings to where the body is going to need it. */
    private fun steps(dt: Float) {
        for (i in 0..7) spot[i].to(target[Pose.foot(i / 2, i % 2)], dt, if (hurry) 2f else 1f)
        val going = speed > 9f && want != null || speed > 16f
        if (!going) {
            // standing: the foot that is worst off moves first, one at a time, and small differences are left alone
            nextStep -= dt
            val busyFeet = swing.count { it >= 0f }
            val rush = hurry || target[Pose.PZ] < 8f && pose[Pose.PZ] > 7f || max(abs(turn), abs(turnHips)) > 0.7f || !slide.done
            if (nextStep <= 0f && (busyFeet == 0 || busyFeet == 1 && rush)) {
                var worst = -1; var most = 1f
                // (a hind leg folded under the rump does not leave the floor until the rump is up)
                val down = !sat() && (pose[Pose.PP] > 26f || target[Pose.PZ] > 12.5f) && pose[Pose.PZ] < 14.5f
                // on the way down the hind feet come under the belly before it gets there
                val lying = target[Pose.PZ] < 8f && pose[Pose.PZ] > 7f
                for (i in 0..3) if (swing[i] < 0f && !(down && i > 1) && (busyFeet == 0 || swing[i xor 1] < 0f)) {
                    val h = home(i, 0f); val d = hypot(h.x - feet[i].x, h.y - feet[i].y)
                    val bad = max(d / (if (target === Postures.STAND) 4.6f else 2.3f), abs(heading(i) - fyaw[i]) / 0.42f) * (if (lying && i > 1) 2.5f else 1f)
                    if (bad > most) { most = bad; worst = i }
                }
                if (worst >= 0) { lift(worst, if (hurry) 0.13f else (if (rush) 0.19f else 0.22f) + rnd.nextFloat() * 0.06f); nextStep = if (rush) 0.05f else 0.24f + rnd.nextFloat() * 0.16f }
            }
        }
        for (i in 0..3) {
            if (swing[i] < 0f && going) {
                val u = (phase - (if (fast) trotOf[i] else beatOf[i]) + 1f) % 1f
                if (u > duty() && u < duty() + 0.30f && planted[i] > 0.10f) lift(i, (1 - duty()) / rhythm())
                else if (planted[i] > 0.12f && swing[i xor 1] < 0f) {
                    // the body has gone somewhere else: this one does not wait for its turn
                    val m = home(i, 0f); val hh = heading(i); val ex = feet[i].x - m.x; val ey = feet[i].y - m.y
                    if (abs(-sin(hh) * ex + cos(hh) * ey) > 6.5f || cos(hh) * ex + sin(hh) * ey < -14.5f) lift(i, if (fast) 0.15f else 0.21f)
                }
            }
            val out = if (i % 2 == 0) 1f else -1f
            planted[i] = if (swing[i] < 0f) planted[i] + dt else 0f
            if (swing[i] >= 0f) {
                swing[i] += dt
                val k = min(1f, swing[i] / swingFor[i])
                // quick through the middle, slow to leave and to arrive
                val e = k * k * k * (k * (k * 6 - 15) + 10)
                // it lands where the body will be when the foot is half way through its turn on the ground
                val h = home(i, (swingFor[i] - swing[i]).coerceAtLeast(0f) + (if (going) duty() * 0.5f / rhythm() * min(1f, speed / 16f) else 0.13f)); val hd = heading(i)
                val d = hypot(h.x - from[i].x, h.y - from[i].y)
                val high = min(1f, 0.30f + d / 15f) * (if (i < 2) 4.0f else 3.1f) * (if (fast) 1.25f else 1f) * stepH[i]
                // it goes round the standing leg, hind paws more than the front ones
                val round = out * (if (i < 2) 0.7f else 1.5f) * min(1f, d / 20f) * sin(k * PI.toFloat())
                val rise = sin(PI.toFloat() * Math.pow(k.toDouble(), 0.80).toFloat()) * ease(k / 0.34f)
                feet[i] = apart(i, V3(from[i].x + (h.x - from[i].x) * e - sin(hd) * round, from[i].y + (h.y - from[i].y) * e + cos(hd) * round, max(at.z, from[i].z + (at.z - from[i].z) * e) + high * rise * (1f - 0.25f * k)))
                fyaw[i] = fromYaw[i] + (hd - fromYaw[i]) * e
                val bent = sin(min(1f, k * 1.18f) * PI.toFloat()).let { it * it * (3 - 2 * it) }
                if (i > 1) {
                    // the paw is picked up trailing, heel first, and reaches out flat
                    val q = min(1f, k / 0.66f); val up = sin(q * PI.toFloat()).let { it * it } * 11f - 5f * ease((k - 0.55f) / 0.3f) * (1f - ease((k - 0.85f) / 0.15f))
                    fpitch[i] = fromPitch[i] * (1 - ease(k / 0.4f)) + up * min(1f, high / 2.6f)
                } else fpitch[i] = fromPitch[i] * (1 - ease(k / 0.7f)) + max(0f, (if (i < 2) 62f else 42f) * high / 3.9f - fromPitch[i] * 0.3f) * bent + pose[Pose.foot(i, 3)] * ease((k - 0.3f) / 0.7f)
                if (k >= 1f) { swing[i] = -1f; feet[i] = V3(feet[i].x, feet[i].y, at.z); fyaw[i] = hd }
            } else {
                // the heel comes up as the body leaves the foot behind
                val hm = home(i, 0f); val hd = heading(i); val back = cos(hd) * (hm.x - feet[i].x) + sin(hd) * (hm.y - feet[i].y)
                val p = if (i > 1) 0f else pose[Pose.foot(i, 3)] + max(0f, back - 2f) * 4.6f * min(1f, speed / 14f)
                fpitch[i] += (min(p, 85f) - fpitch[i]) * min(1f, dt * 14f)
                feet[i] = V3(feet[i].x, feet[i].y, at.z)
            }
        }
    }

    private val tmpFeet = Array(4) { V3(0f, 0f, 0f) }
    private val tmpPitch = FloatArray(4)
    private val bladeE = Array(4) { Ease(0f, 5f) }

    private fun carry(dt: Float) {
        val p = pose
        val live = pose.copy()
        val w = 2 * PI.toFloat()
        // the body rides on the gait: the chest rises over each front leg, the hips over each hind one
        val g = min(1f, speed / (if (fast) 80f else 38f))
        if (g > 0.02f) {
            if (fast) { live[Pose.PZ] += g * 1.1f * sin(w * phase * 2f); live[Pose.PP] += g * 2.2f * sin(w * phase * 2f + 1f); live[Pose.B2] += g * 2.5f * sin(w * phase * 2f + 2f) }
            else {
                val hind = 0.50f * cos(2 * w * (phase - 0.31f)); val fore = 0.62f * cos(2 * w * (phase - 0.06f))
                live[Pose.PZ] += g * hind; live[Pose.PP] += g * (fore - hind) * 2.4f
                live[Pose.PR] += g * 5.0f * sin(w * phase + 0.4f); live[Pose.PYAW] += g * 6.5f * sin(w * phase + 1.6f)
                live[Pose.S1] -= g * 4.6f * sin(w * phase + 1.4f); live[Pose.S2] -= g * 4.8f * sin(w * phase + 1.0f); live[Pose.S3] += g * 3.0f * sin(w * phase + 0.4f)
                live[Pose.TW] += g * 6f * sin(w * phase + 2.6f); live[Pose.PY] += g * 0.3f * sin(w * phase + 0.4f)
                live[Pose.HP] += g * 1.5f * sin(2 * w * (phase - 0.06f) - 1.4f); live[Pose.NK] += g * 1.6f * sin(2 * w * (phase - 0.06f) - 0.6f)
            }
        }
        // a bent back also twists a little, leans into the turn and sinks between the legs
        val bd = bow / D; val flatly = cos((live[Pose.PP] * D).coerceIn(-1.4f, 1.4f))
        val bank = (speed * turn * 0.035f).coerceIn(-9f, 9f)
        live[Pose.TW] -= (bd * 0.20f + bank * 0.5f) * flatly; live[Pose.PR] -= (bd * 0.05f + bank * 0.5f) * flatly
        live[Pose.PZ] -= 1.5f * min(1f, bow * bow / 1.3f) * flatly; live[Pose.B2] -= abs(bd) * 0.05f * flatly
        live[Pose.TS] -= bd * 0.10f + turnHips * 4f

        // shoulder blades: up and back under the weight, down and forwards with the paw in the air
        val crouched = ((17f - live[Pose.PZ]) / 7f).coerceIn(0f, 1f) * (if (live[Pose.PP] < 25f && !free) 1f else 0f)
        for (i in 0..1) {
            var bx = 0f; var bz = 0f
            if (g > 0.02f || swing[i] >= 0f) {
                if (swing[i] >= 0f) { val k = (swing[i] / swingFor[i]).coerceIn(0f, 1f); val m = max(g, 0.4f); bx = m * (-1.7f + 3.4f * ease(k)); bz = -0.9f * m * sin(k * PI.toFloat()) }
                else { val u = (phase - (if (fast) trotOf[i] else beatOf[i]) + 1f) % 1f; val k = (u / duty()).coerceIn(0f, 1f); bx = g * (1.7f - 3.4f * k); bz = 1.35f * g * sin(k * PI.toFloat()) }
            }
            body.blade[i] = V3(bladeE[i * 2].to(bx, dt), 0f, bladeE[i * 2 + 1].to(bz + crouched * 1.5f, dt))
        }

        // never quite still: the weight wanders from paw to paw
        val asleep = shut > 0.8f && live[Pose.HOLD] < 0.3f
        val alive = (if (asleep) 0.12f else if (free) 0.35f else 1f) * (1f - g) * (if (air) 0f else 1f)
        val ln = leanE.to(lean, dt)
        live[Pose.PY] += alive * (0.45f * Drift.two(time * 0.21f, 11) + 0.7f * ln); live[Pose.PX] += alive * 0.45f * Drift.two(time * 0.17f, 12)
        live[Pose.PR] += alive * (1.5f * Drift.two(time * 0.19f, 13) + 1.5f * ln); live[Pose.PYAW] += alive * 1.3f * Drift.two(time * 0.15f, 14)
        live[Pose.B2] += alive * 2.6f * Drift.two(time * 0.16f, 15); live[Pose.B1] += alive * 1.6f * Drift.two(time * 0.13f, 18); live[Pose.S1] += alive * 3.4f * Drift.two(time * 0.14f, 16); live[Pose.S3] -= alive * 3.0f * Drift.two(time * 0.12f, 19)
        live[Pose.NK] += alive * 2.2f * Drift.two(time * 0.27f, 17)
        val wg = wiggleK.to(wiggle, dt)
        if (wg > 0.01f) { val q = time * w * 2.6f; live[Pose.PYAW] += wg * 5f * sin(q); live[Pose.PY] += wg * 0.8f * sin(q); live[Pose.PR] += wg * 4f * sin(q + 0.5f); live[Pose.S1] -= wg * 4f * sin(q) }

        attention(dt, live)

        // licking: slow along the paw, quick back
        val lk = lickK.to(licks, dt)
        if (lk > 0.01f) {
            lickAt += dt * lickHz; val u = lickAt - floor(lickAt); val m = if (u < 0.62f) ease(u / 0.62f) else 1f - ease((u - 0.62f) / 0.38f)
            live[Pose.HP] += lk * (-4.5f + 9f * m); live[Pose.NK] += lk * (2.5f - 5f * m)
        } else lickAt = 0f

        // the head hangs from the body and answers late to its starts, stops and landings
        val vz = (at.z + pose[Pose.PZ] - lastZ) / dt; lastZ = at.z + pose[Pose.PZ]
        val az = ((vz - lastVz) / dt).coerceIn(-1400f, 1400f); lastVz = vz
        smoothZ += (az - smoothZ) * min(1f, dt * 25f)
        live[Pose.HP] += nod.push(push * 1.6f, dt) * 1.0f; live[Pose.NK] += sag.push(smoothZ, dt) * 1.1f

        sway += ((music * (0.6f + beat * 1.2f)) - sway) * min(1f, dt * 4f)
        if (music > 0.3f && !busy && shut < 0.5f) { live[Pose.HP] -= beat * 5f * music; live[Pose.HR] += sin(time * 3.4f) * 3.5f * music }

        // breathing: in, out and a pause; slow and deep asleep, and now and then a sigh
        val rate = if (asleep) 0.27f else if (moving) 0.62f else 0.42f
        pant += (rate - pant) * min(1f, dt * 0.6f)
        breath += dt * pant
        if (breath >= 1f) { breath -= 1f; deep = if (sigh > 0f) 2.4f else 0.85f + rnd.nextFloat() * 0.3f; sigh = 0f }
        val lung = if (breath < 0.40f) ease(breath / 0.40f) else if (breath < 0.86f) 1f - ease((breath - 0.40f) / 0.46f) else 0f
        val br = (lung * 2f - 0.7f) * deep * (if (asleep) 2.2f else 1.2f)
        live[Pose.PZ] += (lung - 0.4f) * deep * (if (free) 0.22f else 0.10f)

        // feet
        if (free) for (i in 0..3) {
            val q = Quat.yaw(yaw) * (if (air) Quat.pitch(live[Pose.PP] * D * 0.9f) else Quat.ONE)
            val fa = if (i < 2) along(p[Pose.foot(i, 0)], bow) + spun(V3(0f, p[Pose.foot(i, 1)], 0f), bow) else V3(p[Pose.foot(i, 0)], p[Pose.foot(i, 1)], 0f)
            val f = at + q.turn(V3(fa.x, fa.y, p[Pose.foot(i, 2)]))
            val k = if (air) min(1f, dt * (12f + freeFor * 160f)) else min(1f, dt * 8f * ease(freeFor / 0.7f))
            feet[i] = V3(feet[i].x + (f.x - feet[i].x) * k, feet[i].y + (f.y - feet[i].y) * k, (feet[i].z + (f.z - feet[i].z) * k).let { if (air) it else max(at.z, it) })
            fyaw[i] += (heading(i) - fyaw[i]) * k; fpitch[i] += ((if (i > 1) 0f else p[Pose.foot(i, 3)]) - fpitch[i]) * min(1f, dt * 10f * (if (air) 1f else ease(freeFor / 0.5f))); swing[i] = -1f
        }
        for (i in 0..3) { tmpFeet[i] = feet[i]; tmpPitch[i] = fpitch[i] }
        if (paw < 0 && pawK.goal > 0f) pawK.go(0f, 0.35f)         // whatever interrupted it, the paw goes back down
        val pk = pawK.step(dt)
        if (paw >= 0) lastPaw = paw
        val hx = pawTo[0].step(dt); val hy = pawTo[1].step(dt); val hz = pawTo[2].step(dt)
        if (pk > 0.005f) {
            // the paw goes to a place on the face, and the face licks it
            val q = body.headPos + body.headRot.turn(V3(hx, hy, hz))
            pawAt = if (pk < 0.03f) q else pawAt.mix(q, min(1f, dt * 11f)); pawTilt += (pawPitch - pawTilt) * min(1f, dt * 8f)
            tmpFeet[lastPaw] = feet[lastPaw].mix(pawAt, pk); tmpPitch[lastPaw] = fpitch[lastPaw] + (pawTilt - fpitch[lastPaw]) * pk
        }
        val bk = batK.step(dt); val bx = batTo[0].step(dt); val by = batTo[1].step(dt); val bz = batTo[2].step(dt)
        if (bk > 0.004f) { tmpFeet[0] = tmpFeet[0].mix(V3(bx, by, max(bz, at.z)), bk); tmpPitch[0] = fpitch[0] + (30f - fpitch[0]) * bk * min(1f, (bz - at.z).coerceAtLeast(0f) / 4f) }

        if (!thrown && boost.len() + boostV.len() > 1e-3f) {
            val h = 2 * PI.toFloat() * 3.4f; val e = kotlin.math.exp(-h * dt)
            val c = boostV + boost * h; val n = (boost + c * dt) * e
            boostV = (boostV - c * (h * dt)) * e; boost = n
        }
        tailLife()
        ears(dt); eyes(dt)
        body.groundZ = at.z; body.bow = bow
        body.solve(live, at + boost, yaw, tmpFeet, fyaw, tmpPitch, br, dt, time, sway, if (air || place == Place.LOW || place == Place.HIGH) at.z - (if (air) 60f else 24f) else if (place == Place.BED) 3.2f else at.z)
    }
    private var breath = 0f; private var pant = 0.42f; private var deep = 1f
    private var lastZ = 8.6f; private var lastVz = 0f; private var smoothZ = 0f
    private var lastPaw = 0
    private var pawAt = V3(0f, 0f, 0f); private var pawTilt = 40f
    private var looking: V3? = null

    /**
     * Where the head points. It turns quickly, the more the quicker, and then keeps still in the room even if the
     * body moves under it; a wide look takes the shoulders along, and often needs a second, smaller correction.
     */
    private fun attention(dt: Float, live: Pose) {
        if (curiousFor > 0f) { curiousFor -= dt; if (curiousFor <= 0f) curious = null }
        val base = front / D
        val going = want
        // on the move it watches the floor some way ahead
        val path = if (going != null) { val d = hypot(going.x - at.x, going.y - at.y); val far = if (d < 40f) d + 26f else 66f; val a = atan2(going.y - at.y, going.x - at.x); V3(at.x + cos(a) * far, at.y + sin(a) * far, at.z + (if (fast) 6f else 2f)) } else null
        looking = if (shut < 0.9f && live[Pose.HOLD] > 0.6f && target !== Postures.CURL) curious ?: lookAt ?: path ?: intent else null
        val l = looking
        var oy = 0f; var op = 0f
        if (l != null) {
            val d = l - body.headPos
            var a = atan2(d.y, d.x) - front
            while (a > PI) a -= (2 * PI).toFloat(); while (a < -PI) a += (2 * PI).toFloat()
            // the head goes round by the side the body is going to take
            if (abs(a) > 1.6f && abs(side) > 1f && a * side < 0) a += (if (side > 0) 2 else -2) * PI.toFloat()
            oy = (a / D).coerceIn(-86f, 86f) - pose[Pose.HY]; op = (asin((d.z / max(1f, d.len())).coerceIn(-1f, 1f)) / D).coerceIn(-46f, 46f) - pose[Pose.HP]
            // what the body does underneath does not reach the head
            headY.shift(-(base - lastYaw) - (pose[Pose.HY] - lastHY)); headP.shift(-(pose[Pose.HP] - lastHP))
        }
        lastYaw = base; lastHY = pose[Pose.HY]; lastHP = pose[Pose.HP]
        val dy = oy - headY.goal; val dp = op - headP.goal; val off = hypot(dy, dp)
        if (off > 4.5f) {
            if (replan < 0f) replan = time + (if (hurry) 0.02f else 0.03f + rnd.nextFloat() * 0.13f)
            if (time >= replan) {
                replan = -1f
                val all = hypot(oy - headY.x, op - headP.x)
                val mood = if (hurry) 0.85f else if (curious != null) 0.9f else 1.15f + rnd.nextFloat() * 0.55f + tired * 0.6f
                val sec = (0.19f + 0.0043f * all) * mood
                val k = if (all > 18f && rnd.nextFloat() < 0.4f) 0.84f + rnd.nextFloat() * 0.08f else 1f
                turnBy = oy * k - headY.x
                headY.go(oy + (headY.x - oy) * (1 - k), sec); headP.go(op, sec * (0.9f + rnd.nextFloat() * 0.25f))
            }
        } else { replan = -1f; val k = min(1f, dt * 3.5f); headY.shift(dy * k); headP.shift(dp * k) }
        if (abs(tilt - headR.goal) > 0.5f) headR.go(tilt, 0.42f + rnd.nextFloat() * 0.25f)
        live[Pose.HY] += headY.step(dt); live[Pose.HP] += headP.step(dt); live[Pose.HR] += headR.step(dt)
        // the turn is an arc, not a swivel
        val m = headY.part; val arc = if (headY.done) 0f else 4f * m * (1 - m)
        arcE += (arc * turnBy - arcE) * min(1f, dt * 22f)
        live[Pose.HP] -= abs(arcE) * 0.07f; live[Pose.HR] += arcE * 0.10f + (if (l != null) live[Pose.HY] * 0.05f else 0f)
        // the shoulders help with whatever is far to one side
        // (a look over the shoulder takes the front paws along, and the back bends)
        if (coil != 0f && !free && want == null) glance = coil
        else if (l != null && !free && want == null && speed < 6f && !hurry && lookAt != null) {
            var w = atan2(l.y - at.y, l.x - at.x) - wantYaw; while (w > PI) w -= (2 * PI).toFloat(); while (w < -PI) w += (2 * PI).toFloat()
            val far = (abs(w) - 0.55f).coerceAtLeast(0f) * 0.75f; glance = far.coerceAtMost(if (target === Postures.STAND) 0.85f else 0.60f) * (if (w > 0) 1f else -1f) * (if (place == Place.FLOOR) 1f else 0.6f)
        } else glance = 0f
        val rel = live[Pose.HY]; val help = if (free || l == null) 0f else ((abs(rel) - 16f).coerceAtLeast(0f) * 0.42f).coerceAtMost(22f) * (if (rel > 0) 1f else -1f)
        val sh = share.to(help, dt); val up = sin((live[Pose.PP] * 0.7f).coerceIn(0f, 80f) * D); val flat = 1f - 0.8f * up
        live[Pose.S3] += sh * 0.45f * flat; live[Pose.S2] += sh * 0.35f * flat; live[Pose.S1] += sh * 0.2f * flat; live[Pose.TW] += sh * up
    }
    private var arcE = 0f

    private var nextFlick = 4f
    /** The tail lies quiet and then flicks, once or a few times. */
    private fun tailLife() {
        if (time < nextFlick || shut > 0.8f) return
        val lively = target === Postures.CROUCH || hurry
        body.flickAt = time; body.flick = around(1f).let { (if (it > 0) 1f else -1f) * (14f + abs(it) * 22f) } * (if (lively) 1.2f else 1f)
        body.flickFrom = if (target === Postures.STAND || speed > 5f) 1 + rnd.nextInt(2) else 3 + rnd.nextInt(2)
        nextFlick = time + if (rnd.nextFloat() < 0.45f) 0.45f + rnd.nextFloat() * 0.6f else 3f + rnd.nextFloat() * 9f
    }

    private fun ears(dt: Float) {
        nextEar -= dt
        if (nextEar < 0f) {
            val e = rnd.nextInt(2)
            // most of the time a small change of direction; sometimes a flick
            if (rnd.nextFloat() < 0.3f && abs(earTo[e]) < 0.3f) { earTo[e] = 1.5f; nextEar = 0.09f + rnd.nextFloat() * 0.05f } else { earTo[e] = if (abs(earTo[e]) > 1f) 0f else rnd.nextFloat() * 1.2f - 0.45f; nextEar = 0.7f + rnd.nextFloat() * 4.5f }
        }
        for (e in 0..1) { if (abs(earE[e].goal - earTo[e]) > 0.02f) earE[e].go(earTo[e], if (abs(earTo[e]) > 1f) 0.09f else 0.16f + rnd.nextFloat() * 0.14f); body.ear[e] = earE[e].step(dt) }
    }

    private fun eyes(dt: Float) {
        nextBlink -= dt
        // a wide turn of the head goes with a blink
        if (abs(headY.v) > 190f && blink < 0f && rnd.nextFloat() < 0.04f) nextBlink = 0f
        if (nextBlink < 0f && blink < 0f) { blink = 0f; nextBlink = 2.5f + rnd.nextFloat() * 7f }
        var b = 0f
        if (blink >= 0f) {
            blink += dt
            val T = if (slow) 1.7f else 0.24f
            val u = blink / T
            // down quicker than up
            b = if (u >= 1f) { blink = -1f; slow = false; 0f } else sin(Math.pow(u.toDouble(), 0.7).toFloat() * PI.toFloat()).let { if (slow) min(1f, it * 1.35f) else min(1f, it * 1.15f) }
        }
        val c = max(max(lid.to(max(shut, pose[Pose.LID].coerceIn(0f, 1f)), dt, if (shut > 0.5f) 0.18f else 0.5f), b), 0f)
        lidUp = 0.03f + c * 0.97f; lidLow = 0.05f + c * 0.80f
        // the eyes arrive before the head does
        var g = V3(1f, 0f, 0f); val look = looking
        if (look != null) { val d = body.headRot.inv().turn((look - body.headPos).unit()); g = V3(max(0.6f, d.x), d.y.coerceIn(-0.55f, 0.55f), d.z.coerceIn(-0.40f, 0.40f)).unit() }
        gaze = gaze.mix(g, min(1f, dt * 20f)).unit()
        val open = (0.38f + 0.50f * night + (if (busy) 0.25f else 0f)).coerceIn(0.1f, 1f)
        pupil += (open - pupil) * min(1f, dt * 2.2f)
    }
}

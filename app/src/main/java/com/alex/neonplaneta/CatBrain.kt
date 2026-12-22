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
    /** Wave travelling along the rug, 0..1, or below zero when it lies still. */
    var wave = -1f; private set
    private var waveDone = false
    var gaze = V3(1f, 0f, 0f); private set
    var pupil = 0.5f; private set
    var lidUp = 0.1f; private set
    var lidLow = 0.1f; private set
    val busy get() = hurry || wave >= 0f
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
    private val now = Array(Pose.N) { Ease(Postures.SIT[it], 1.1f) }
    private val pose = Pose()
    private val feet = Array(4) { CatBody.HOME[it] }
    private val fyaw = FloatArray(4) { yaw }
    private val fpitch = FloatArray(4)
    private val from = Array(4) { V3(0f, 0f, 0f) }
    private val fromYaw = FloatArray(4)
    private val swing = FloatArray(4) { -1f }          // time since lift-off, or -1 when planted
    private val swingFor = FloatArray(4) { 0.2f }
    private var free = false                           // feet follow the body (lying down, in the air)
    private var air = false
    private var time = 0f
    private var sway = 0f
    private var hurry = false

    // ---- attention
    private var lookAt: V3? = null                     // a point of the room (cat centimetres)
    private val headY = Ease(0f, 1.5f); private val headP = Ease(0f, 1.5f); private val headR = Ease(0f, 1.0f)
    private var tilt = 0f
    private var shut = 0f                              // eyes closed on purpose
    private var blink = -1f; private var nextBlink = 2f; private var slow = false
    private val lid = Ease(0f, 6f)
    private val earTo = FloatArray(2); private val earE = Array(2) { Ease(0f, 5f) }; private var nextEar = 1f
    private var bob = 0f
    private var paw = -1; private val pawTo = FloatArray(3); private val pawK = Ease(0f, 3.2f); private var pawPitch = 0f
    private var dig = 0f

    private var life: Iterator<Unit> = iterator { wake() }

    init { plant() }

    private fun plant() { for (i in 0..3) { feet[i] = home(i, 0f); fyaw[i] = yaw; swing[i] = -1f } }

    // ================================================================= asked from outside

    /** Go and turn the rug over. */
    fun changeRug() { hurry = true; life = iterator { turnRug() } }

    /** The scene was hidden in the middle of it: leave everything done. */
    fun settle() {
        hurry = false; wave = -1f; waveDone = false; dig = 0f; paw = -1
        place = Place.FLOOR; at = V3(0f, 5.76f * U, 0f); yaw = (-PI / 2).toFloat(); wantYaw = yaw; want = null; speed = 0f; free = false; air = false
        target = Postures.SIT; for (i in 0 until Pose.N) { now[i].x = target[i]; now[i].v = 0f; pose[i] = target[i] }
        plant(); life = iterator { idle() }
    }

    /** Someone touched the room at this point (metres): the cat looks. */
    fun notice(x: Float, y: Float, z: Float) { if (!hurry) { curious = V3(x * U, y * U, z * U); curiousFor = 2.5f } }
    private var curious: V3? = null
    private var curiousFor = 0f

    /** True once, when the new side of the rug is up for good. */
    fun takeDone(): Boolean { val d = waveDone; waveDone = false; return d }

    // ================================================================= script words

    private suspend fun SequenceScope<Unit>.rest(sec: Float) { val end = time + sec; while (time < end) yield(Unit) }
    private suspend fun SequenceScope<Unit>.hold(p: Pose, soft: Float = 1.1f, sec: Float = 0.8f) { target = p; softness = soft; rest(sec / pace) }

    private suspend fun SequenceScope<Unit>.goTo(x: Float, y: Float, quick: Boolean = false) {
        val g = V3(x * U, y * U, at.z)
        if (hypot(g.x - at.x, g.y - at.y) < 3f) return
        free = false; fast = quick; want = g
        target = if (quick) Postures.TROT else Postures.WALK; softness = 1.6f
        var guard = 0f
        while (want != null && guard < 12f) { yield(Unit); guard += 1 / 60f }
        want = null
        target = Postures.STAND
    }

    private suspend fun SequenceScope<Unit>.face(a: Float, within: Float = 0.12f) {
        free = false
        // turn by the side that shows its face to us
        var g = a; while (g - yaw > PI) g -= (2 * PI).toFloat(); while (g - yaw < -PI) g += (2 * PI).toFloat()
        if (abs(g - yaw) > 2.4f) { val mid = (yaw + g) / 2; if (sin(mid) > 0.2f) g += if (g > yaw) -(2 * PI).toFloat() else (2 * PI).toFloat() }
        wantYaw = g
        while (abs(wantYaw - yaw) > within) yield(Unit)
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
        hold(if (hop) Postures.CROUCH.mix(Postures.STAND, 0.55f) else if (up < 0) Postures.CROUCH.with(Pose.PP to -12f, Pose.PZ to 15f, Pose.HP to -34f) else Postures.CROUCH.with(Pose.PP to 14f, Pose.HP to 34f), 2.4f, if (hop) 0.12f else 0.26f)
        if (!hop && !hurry) rest(0.12f)
        val a = at; val y0 = yaw
        val rise = max(goal.z, a.z) + (if (hop) 7f else if (up > 0) 7f else 5f) - min(a.z, goal.z)
        val peak = (rise + min(a.z, goal.z))
        val T = (if (hop) 0.30f else 0.36f + abs(up) * 0.0022f + far * 0.0016f) / (0.6f + 0.4f * pace)
        // time of the apex: as in free fall
        val h1 = sqrt(max(0.5f, peak - a.z)); val h2 = sqrt(max(0.5f, peak - goal.z)); val ta = h1 / (h1 + h2)
        free = true; air = true; softness = 5f
        var u = 0f
        while (u < 1f) {
            u = min(1f, u + dtNow / T)
            val z = if (u < ta) { val q = 1 - u / ta; peak - (peak - a.z) * q * q } else { val q = (u - ta) / (1 - ta); peak - (peak - goal.z) * q * q }
            at = V3(a.x + (goal.x - a.x) * u, a.y + (goal.y - a.y) * u - sin(u * PI.toFloat()) * out * U, z)
            yaw = y0
            val vz = if (u < ta) 1 - u / ta else -(u - ta) / (1 - ta)
            val lean = if (hop) 14f else 38f
            val open = sin(min(1f, u * 1.25f) * PI.toFloat())
            target = Postures.STAND.with(Pose.PP to vz * lean, Pose.B1 to 4f * open, Pose.B2 to -4f * (1 - open), Pose.NK to -8f, Pose.HP to vz * 14f, Pose.TP to 10f - vz * 20f, Pose.TC to 0f, Pose.EAR to 5f, Pose.PZ to 19f,
                Pose.foot(0, 0) to 14f + 6f * open - 3f * u, Pose.foot(1, 0) to 13f + 6f * open - 3f * u, Pose.foot(0, 2) to 5f * (1 - u) + 3f * open, Pose.foot(1, 2) to 5f * (1 - u) + 3f * open, Pose.foot(0, 3) to 38f * (1 - u), Pose.foot(1, 3) to 38f * (1 - u),
                Pose.foot(2, 0) to -19f - 9f * open + 7f * u, Pose.foot(3, 0) to -20f - 9f * open + 7f * u, Pose.foot(2, 2) to 5f * open, Pose.foot(3, 2) to 5f * open, Pose.foot(2, 3) to 50f * (1 - u), Pose.foot(3, 3) to 50f * (1 - u))
            yield(Unit)
        }
        at = goal; place = to
        air = false; free = false
        plant()
        lookAt = null
        // the legs take the weight
        target = Postures.STAND.with(Pose.PZ to if (hop) 16f else 13.5f, Pose.PP to if (up < 0) -7f else 2f, Pose.B3 to 5f, Pose.HP to -4f); softness = 4.2f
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
        shut = 0f; tilt = 0f; paw = -1
        if (target === Postures.CURL || target === Postures.LOAF || target === Postures.LIE) { hold(Postures.CROUCH.with(Pose.PZ to 14f), if (hurry) 3.2f else 1.3f, if (hurry) 0.22f else 0.7f); free = false; plantNear() }
        target = Postures.STAND; softness = if (hurry) 3f else 1.5f
        rest(if (hurry) 0.10f else 0.5f)
    }

    private fun plantNear() { for (i in 0..3) { feet[i] = V3(feet[i].x, feet[i].y, at.z); swing[i] = -1f } }

    // ================================================================= scenes

    private suspend fun SequenceScope<Unit>.turnRug() {
        val awake = shut < 0.5f
        shut = 0f; lookAt = eye()
        if (!awake) rest(0.18f)
        reach(Place.FLOOR)
        lookAt = V3(0f, 5.2f * U, 0f)
        val gx = (rnd.nextFloat() - 0.5f) * 0.16f
        goTo(gx, 5.745f, true)
        face((-PI / 2).toFloat(), 0.25f)
        hold(Postures.CROUCH.with(Pose.HP to -30f, Pose.PZ to 15.5f, Pose.PP to -10f, Pose.TP to 35f, Pose.TW_ to 2f), 2.6f, 0.20f)
        dig = 0.001f
        rest(0.24f)
        wave = 0f
        rest(0.42f)
        dig = 0f
        target = Postures.STAND.with(Pose.PZ to 18f, Pose.HP to -22f); softness = 2.2f
        while (wave >= 0f) yield(Unit)
        hurry = false
        hold(Postures.SIT, 1.3f, 1.0f)
        lookAt = V3(0f, 4.9f * U, 0f); rest(1.1f)
        lookAt = eye(); rest(0.9f)
        if (rnd.nextFloat() < 0.6f) { slow = true; blink = 0f }
        rest(1.6f)
        idle()
    }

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
        else if (place == Place.FLOOR && rnd.nextFloat() < 0.5f) { getUp(); goTo(-0.12f + rnd.nextFloat() * 0.36f, 5.70f + rnd.nextFloat() * 0.06f) }
        // three quarters towards us, always
        face((-PI / 2).toFloat() + (rnd.nextFloat() - 0.5f) * (if (place == Place.FLOOR) 1.5f else 1.1f), 0.15f)
        hold(Postures.SIT, 0.9f, 1.4f)
        val end = time + sec
        while (time < end) {
            val r = rnd.nextFloat()
            when {
                r < 0.22f -> groom()
                r < 0.50f -> { lookAt = eye(); tilt = if (rnd.nextFloat() < 0.4f) (rnd.nextFloat() - 0.5f) * 30f else 0f; if (rnd.nextFloat() < 0.4f) { slow = true; blink = 0f }; rest(1.5f + rnd.nextFloat() * 3f); tilt = 0f }
                else -> { lookAt = V3((rnd.nextFloat() - 0.5f) * 2.2f * U, (4.4f + rnd.nextFloat() * 1.4f) * U, rnd.nextFloat() * 0.9f * U); rest(1.2f + rnd.nextFloat() * 2.6f) }
            }
        }
        lookAt = null
    }

    /** Licks a front paw and draws it over the cheek. */
    private suspend fun SequenceScope<Unit>.groom() {
        lookAt = null
        val side = if (rnd.nextBoolean()) 0 else 1
        val s = if (side == 0) 1f else -1f
        paw = side; pawPitch = 62f
        shut = 0.55f
        target = Postures.SIT.with(Pose.HP to -26f, Pose.HY to s * 10f, Pose.NK to -8f, Pose.PR to -s * 3f); softness = 1.4f
        val n = 3 + rnd.nextInt(3)
        repeat(n) { k ->
            pawTo[0] = 6.6f; pawTo[1] = s * 0.9f; pawTo[2] = -4.6f; pawPitch = 38f
            repeat(3) { bob = 1f; rest(0.17f); bob = 0f; rest(0.19f) }
            if (k > 0) {
                target = target.with(Pose.HR to s * 16f, Pose.HP to -20f, Pose.HY to -s * 6f)
                pawPitch = 72f
                repeat(2) { pawTo[0] = 1.6f; pawTo[1] = s * 5.0f; pawTo[2] = 0.6f; rest(0.34f); pawTo[0] = 5.4f; pawTo[1] = s * 3.6f; pawTo[2] = -4.0f; rest(0.32f) }
                target = target.with(Pose.HR to 0f, Pose.HP to -26f, Pose.HY to s * 10f)
            }
        }
        paw = -1; shut = 0f
        hold(Postures.SIT, 1.1f, 0.9f)
    }

    private suspend fun SequenceScope<Unit>.stretch() {
        getUp()
        face(if (rnd.nextBoolean()) -0.35f else (-PI + 0.35).toFloat())
        hold(Postures.STRETCH, 0.75f, 1.9f)
        hold(Postures.STRETCH.with(Pose.B1 to -2f, Pose.PZ to 21f, Pose.EAR to 20f, Pose.LID to 1f), 0.8f, 0.8f)
        hold(Postures.STAND.with(Pose.PX to -11f), 0.9f, 0.9f)
    }

    private suspend fun SequenceScope<Unit>.nap(sec: Float) {
        reach(Place.BED)
        // round and round before lying down
        face(-0.4f, 0.4f); if (!hurry) face(-2.4f, 0.4f)
        face(1.5f, 0.2f)
        hold(Postures.CROUCH.with(Pose.PZ to 10f), 0.9f, 0.7f)
        if (rnd.nextFloat() < 0.25f) { loafHere(sec * 0.5f); return }
        free = true; lookAt = null
        target = Postures.CURL; softness = 0.55f
        rest(1.2f); shut = 1f
        rest(sec)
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
        hold(Postures.CROUCH.with(Pose.PZ to 9f), 0.9f, 0.7f)
        free = true
        target = if (rnd.nextFloat() < 0.4f) Postures.LIE else Postures.LOAF; softness = 0.7f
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
        if (life.hasNext()) life.next() else life = iterator { idle() }
        if (wave >= 0f) { wave += dt / 1.05f * pace; if (wave >= 1f) { wave = -1f; waveDone = true } }
        walk(dt)
        if (!free) steps(dt)
        carry(dt)
        moving = air || speed > 1f || swing.any { it >= 0f } || wave >= 0f || hurry
    }

    /** Heading, speed and the clock of the gait. */
    private fun walk(dt: Float) {
        val g = want
        var turnTo = wantYaw
        var v = 0f
        if (g != null) {
            val dx = g.x - at.x; val dy = g.y - at.y; val d = hypot(dx, dy)
            val top = (if (fast) 104f else 44f) * (0.55f + 0.45f * pace)
            if (d < (if (fast) 5f else 2.5f)) { want = null; wantYaw = yaw }
            else {
                turnTo = atan2(dy, dx)
                while (turnTo - yaw > PI) turnTo -= (2 * PI).toFloat(); while (turnTo - yaw < -PI) turnTo += (2 * PI).toFloat()
                if (abs(turnTo - yaw) > 2.4f && sin((yaw + turnTo) / 2) > 0.2f) turnTo += if (turnTo > yaw) -(2 * PI).toFloat() else (2 * PI).toFloat()
                wantYaw = turnTo
                val ahead = max(0f, cos(turnTo - yaw))
                v = min(top, d * 2.6f + 8f) * (if (abs(turnTo - yaw) > 1.0f) 0.04f else ahead)
            }
        }
        if (air) { speed = 0f; return }
        speed += (v - speed) * min(1f, dt * (if (v > speed) 5f else 8f))
        val err = turnTo - yaw
        val rate = (err * 5.5f).coerceIn(-1f, 1f) * (if (fast || hurry) 6.2f else 2.7f)
        yaw += rate * dt * min(1f, abs(err) * 6f + 0.15f)
        bend += ((err.coerceIn(-0.9f, 0.9f) / D * 0.30f) - bend) * min(1f, dt * 6f)
        at = V3(at.x + cos(yaw) * speed * dt, at.y + sin(yaw) * speed * dt, at.z)
        if (speed > 2f) phase += dt * rhythm()
        phase -= floor(phase)
    }
    private var bend = 0f

    private fun rhythm() = if (fast) 1.35f + speed / 78f else 0.62f + speed / 52f
    private fun duty() = if (fast) 0.50f else 0.66f

    private fun home(i: Int, ahead: Float): V3 {
        val p = target
        val q = Quat.yaw(yaw).turn(V3(p[Pose.foot(i, 0)], p[Pose.foot(i, 1)], 0f))
        var x = at.x + q.x + cos(yaw) * ahead; var y = at.y + q.y + sin(yaw) * ahead
        if (place == Place.LOW || place == Place.HIGH) y = y.coerceIn(5.795f * U, 5.955f * U)     // the shelf ends there
        if (place == Place.BED) { val bx = x - Room.BED_X * U; val by = y - Room.BED_Y * U; val r = hypot(bx, by); val m = 12.5f; if (r > m) { x = Room.BED_X * U + bx * m / r; y = Room.BED_Y * U + by * m / r } }
        return V3(x, y, at.z)
    }

    private val beatOf = floatArrayOf(0.25f, 0.75f, 0.0f, 0.5f)       // walk: hind left, fore left, hind right, fore right
    private val trotOf = floatArrayOf(0.5f, 0.0f, 0.0f, 0.5f)         // trot: diagonal pairs

    private fun lift(i: Int, sec: Float) { from[i] = feet[i]; fromYaw[i] = fyaw[i]; swing[i] = 0f; swingFor[i] = sec }

    /** Each foot stays where it is until its turn comes, then swings to where the body is going to need it. */
    private fun steps(dt: Float) {
        val going = speed > 7f
        val stride = speed / rhythm()
        for (i in 0..3) {
            if (swing[i] < 0f) {
                if (going) {
                    val u = (phase - (if (fast) trotOf[i] else beatOf[i]) + 1f) % 1f
                    if (u > duty() && u < duty() + 0.30f) lift(i, (1 - duty()) / rhythm())
                } else {
                    val h = home(i, 0f); val d = hypot(h.x - feet[i].x, h.y - feet[i].y)
                    val busyFeet = swing.count { it >= 0f }
                    val mate = swing[3 - i] >= 0f
                    if ((d > 2.0f || abs(yaw - fyaw[i]) > 0.38f) && (busyFeet == 0 || (busyFeet == 1 && mate && (hurry || d > 7f)))) lift(i, if (hurry) 0.13f else 0.21f)
                }
            }
            if (swing[i] >= 0f) {
                swing[i] += dt
                val k = min(1f, swing[i] / swingFor[i])
                val e = ease(k)
                val h = home(i, if (going) speed * (swingFor[i] - swing[i]).coerceAtLeast(0f) + stride * duty() * 0.5f else 0f)
                val d = hypot(h.x - from[i].x, h.y - from[i].y)
                val high = min(1f, 0.35f + d / 14f) * (if (i < 2) 3.9f else 3.0f) * (if (fast) 1.25f else 1f)
                feet[i] = V3(from[i].x + (h.x - from[i].x) * e, from[i].y + (h.y - from[i].y) * e, at.z + high * sin(k * PI.toFloat()) * (1.15f - 0.3f * k))
                fyaw[i] = fromYaw[i] + (yaw - fromYaw[i]) * e
                fpitch[i] += ((if (i < 2) 58f else 40f) * sin(min(1f, k * 1.25f) * PI.toFloat()) * high / 3.9f - (if (k > 0.8f) 8f else 0f) - fpitch[i]) * min(1f, dt * 30f)
                if (k >= 1f) { swing[i] = -1f; feet[i] = V3(h.x, h.y, at.z); fyaw[i] = yaw }
            } else {
                // the heel comes up as the body leaves the foot behind
                val back = -(cos(yaw) * (feet[i].x - at.x) + sin(yaw) * (feet[i].y - at.y)) + target[Pose.foot(i, 0)]
                val p = target[Pose.foot(i, 3)] + (if (going) max(0f, back - 1f) * (if (i < 2) 5.2f else 4.0f) else 0f)
                fpitch[i] += (min(p, 85f) - fpitch[i]) * min(1f, dt * 16f)
                feet[i] = V3(feet[i].x, feet[i].y, at.z)
            }
        }
    }

    private val tmpFeet = Array(4) { V3(0f, 0f, 0f) }
    private val tmpPitch = FloatArray(4)

    private fun carry(dt: Float) {
        val soft = softness * (0.6f + 0.4f * pace)
        for (i in 0 until Pose.N) pose[i] = now[i].to(target[i], dt, soft / 1.1f)
        val p = pose
        val live = pose.copy()
        // the body rides on the gait
        val g = min(1f, speed / (if (fast) 80f else 34f)); val w = 2 * PI.toFloat()
        if (g > 0.02f) {
            if (fast) { live[Pose.PZ] += g * 1.1f * sin(w * phase * 2f); live[Pose.PP] += g * 2.2f * sin(w * phase * 2f + 1f) }
            else {
                live[Pose.PZ] += g * 0.40f * sin(w * phase * 2f + 0.6f); live[Pose.PR] += g * 3.0f * sin(w * phase + 0.4f); live[Pose.PYAW] += g * 4.5f * sin(w * phase + 1.6f)
                live[Pose.S1] -= g * 2.6f * sin(w * phase + 1.4f); live[Pose.S2] -= g * 2.6f * sin(w * phase + 1.0f); live[Pose.S3] += g * 1.5f * sin(w * phase + 0.4f)
                live[Pose.TW] += g * 5f * sin(w * phase + 2.6f); live[Pose.PY] += g * 0.5f * sin(w * phase + 0.4f)
            }
        }
        live[Pose.S1] += bend * 0.55f; live[Pose.S2] += bend; live[Pose.S3] += bend * 0.9f; live[Pose.PYAW] -= bend * 0.9f

        // attention
        if (curiousFor > 0f) { curiousFor -= dt; if (curiousFor <= 0f) curious = null }
        val lookNow = curious ?: lookAt
        var hy = 0f; var hp = 0f; var held = false
        val hold = if (lookNow != null && shut < 0.9f && target !== Postures.CURL) lookNow else null
        if (hold != null) {
            val d = hold - body.headPos
            var a = atan2(d.y, d.x) - yaw
            while (a > PI) a -= (2 * PI).toFloat(); while (a < -PI) a += (2 * PI).toFloat()
            hy = (a / D).coerceIn(-84f, 84f) - live[Pose.HY]; hp = (asin((d.z / max(1f, d.len())).coerceIn(-1f, 1f)) / D).coerceIn(-48f, 48f) - live[Pose.HP]
            held = true
        }
        val quick = if (hurry || curious != null) 1.9f else 1f
        live[Pose.HY] += headY.to(hy, dt, quick); live[Pose.HP] += headP.to(hp, dt, quick); live[Pose.HR] += headR.to(tilt, dt)
        if (bob > 0f) live[Pose.HP] += 7f
        sway += ((music * (0.6f + beat * 1.2f)) - sway) * min(1f, dt * 4f)
        if (music > 0.3f && !busy && shut < 0.5f) { live[Pose.HP] -= beat * 5f * music; live[Pose.HR] += sin(time * 3.4f) * 3.5f * music }

        // breathing: slow and deep asleep
        val asleep = target === Postures.CURL && shut > 0.8f
        breath += dt * (if (asleep) 0.23f else if (moving) 0.75f else 0.42f)
        val br = sin(breath * w) * (if (asleep) 2.4f else 1.2f)

        // feet
        if (free) for (i in 0..3) {
            val q = Quat.yaw(yaw) * (if (air) Quat.pitch(live[Pose.PP] * D * 0.9f) else Quat.ONE)
            val f = at + q.turn(V3(p[Pose.foot(i, 0)], p[Pose.foot(i, 1)], p[Pose.foot(i, 2)]))
            val k = if (air) 1f else min(1f, dt * 7f)
            feet[i] = V3(feet[i].x + (f.x - feet[i].x) * k, feet[i].y + (f.y - feet[i].y) * k, max(at.z, feet[i].z + (f.z - feet[i].z) * k).let { if (air) f.z else it })
            fyaw[i] += (yaw - fyaw[i]) * k; fpitch[i] += (p[Pose.foot(i, 3)] - fpitch[i]) * min(1f, dt * 12f); swing[i] = -1f
        }
        for (i in 0..3) { tmpFeet[i] = feet[i]; tmpPitch[i] = fpitch[i] }
        val pk = pawK.to(if (paw >= 0) 1f else 0f, dt)
        if (paw >= 0) lastPaw = paw
        if (pk > 0.01f) {
            // the paw goes to a place on the face, and the face licks it
            val g = body.headPos + body.headRot.turn(V3(pawTo[0], pawTo[1], pawTo[2]))
            pawAt = if (pk < 0.04f) g else pawAt.mix(g, min(1f, dt * 10f)); pawTilt += (pawPitch - pawTilt) * min(1f, dt * 10f)
            val f = pawAt
            tmpFeet[lastPaw] = feet[lastPaw].mix(f, ease(pk)); tmpPitch[lastPaw] = fpitch[lastPaw] + (pawTilt - fpitch[lastPaw]) * ease(pk)
        }
        if (dig > 0f) {
            dig += dt * 4.6f * pace
            for (i in 0..1) {
                val u = (dig + i * 0.5f) % 1f
                val x = if (u < 0.35f) -6f + 15f * ease(u / 0.35f) else 9f - 15f * ease((u - 0.35f) / 0.65f)
                val z = if (u < 0.35f) 5.5f * sin(u / 0.35f * PI.toFloat()) else 0.2f
                tmpFeet[i] = feet[i] + Quat.yaw(yaw).turn(V3(x * 0.6f, 0f, z)); tmpPitch[i] = if (u < 0.35f) 40f else 12f
            }
            live[Pose.PZ] += 0.7f * sin(dig * w * 2f); live[Pose.TW] += 6f * sin(dig * w)
        }
        ears(dt); eyes(dt, lookNow, held)
        body.groundZ = at.z
        body.solve(live, at, yaw, tmpFeet, fyaw, tmpPitch, br, dt, time, sway, if (air || place == Place.LOW || place == Place.HIGH) at.z - (if (air) 60f else 24f) else if (place == Place.BED) 3.2f else at.z)
    }
    private var breath = 0f
    private var lastPaw = 0
    private var pawAt = V3(0f, 0f, 0f); private var pawTilt = 40f

    private fun ears(dt: Float) {
        nextEar -= dt
        if (nextEar < 0f) { val e = rnd.nextInt(2); earTo[e] = if (abs(earTo[e]) > 0.1f) 0f else rnd.nextFloat() * 1.6f - 0.5f; nextEar = if (earTo[e] == 0f) 1f + rnd.nextFloat() * 5f else 0.12f + rnd.nextFloat() * 0.5f }
        for (e in 0..1) body.ear[e] = earE[e].to(earTo[e], dt)
    }

    private fun eyes(dt: Float, look: V3?, held: Boolean) {
        nextBlink -= dt
        if (nextBlink < 0f && blink < 0f) { blink = 0f; nextBlink = 2.5f + rnd.nextFloat() * 5f }
        var b = 0f
        if (blink >= 0f) {
            blink += dt
            val T = if (slow) 1.7f else 0.20f
            val u = blink / T
            b = if (u >= 1f) { blink = -1f; slow = false; 0f } else sin(u * PI.toFloat()).let { if (slow) min(1f, it * 1.4f) else it }
        }
        val c = max(max(lid.to(max(shut, pose[Pose.LID].coerceIn(0f, 1f)), dt, if (shut > 0.5f) 0.25f else 0.7f), b), 0f)
        lidUp = 0.03f + c * 0.97f; lidLow = 0.05f + c * 0.80f
        // the eyes arrive before the head does
        var g = V3(1f, 0f, 0f)
        if (look != null && held) { val d = body.headRot.inv().turn((look - body.headPos).unit()); g = V3(max(0.6f, d.x), d.y.coerceIn(-0.55f, 0.55f), d.z.coerceIn(-0.40f, 0.40f)).unit() }
        gaze = gaze.mix(g, min(1f, dt * 14f)).unit()
        val open = (0.38f + 0.50f * night + (if (busy) 0.25f else 0f)).coerceIn(0.1f, 1f)
        pupil += (open - pupil) * min(1f, dt * 2.2f)
    }
}

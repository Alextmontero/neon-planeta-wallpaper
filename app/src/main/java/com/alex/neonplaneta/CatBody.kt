package com.alex.neonplaneta

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Everything here is plain arithmetic, with no Android in it, so the cat can be rehearsed on any computer.

class V3(@JvmField val x: Float, @JvmField val y: Float, @JvmField val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun len() = sqrt(x * x + y * y + z * z)
    fun unit(): V3 { val l = len(); return if (l < 1e-6f) V3(1f, 0f, 0f) else this * (1f / l) }
    fun mix(o: V3, k: Float) = V3(x + (o.x - x) * k, y + (o.y - y) * k, z + (o.z - z) * k)
}

/** Rotation as a unit quaternion. */
class Quat(@JvmField val w: Float, @JvmField val x: Float, @JvmField val y: Float, @JvmField val z: Float) {
    operator fun times(o: Quat) = Quat(w * o.w - x * o.x - y * o.y - z * o.z, w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x, w * o.z + x * o.y - y * o.x + z * o.w)
    fun inv() = Quat(w, -x, -y, -z)
    fun turn(v: V3): V3 {
        val tx = 2 * (y * v.z - z * v.y); val ty = 2 * (z * v.x - x * v.z); val tz = 2 * (x * v.y - y * v.x)
        return V3(v.x + w * tx + y * tz - z * ty, v.y + w * ty + z * tx - x * tz, v.z + w * tz + x * ty - y * tx)
    }
    /** From no rotation to this one. */
    fun part(k: Float): Quat {
        val s = if (w < 0) -1f else 1f
        val c = min(1f, w * s); val a = acos(c)
        if (a < 1e-4f) return ONE
        val q = sin(a * k) / sin(a) * s
        return Quat(cos(a * k), x * q, y * q, z * q)
    }
    companion object {
        val ONE = Quat(1f, 0f, 0f, 0f)
        fun yaw(a: Float) = Quat(cos(a / 2), 0f, 0f, sin(a / 2))
        /** Positive lifts the nose. */
        fun pitch(a: Float) = Quat(cos(a / 2), 0f, -sin(a / 2), 0f)
        fun roll(a: Float) = Quat(cos(a / 2), sin(a / 2), 0f, 0f)
        fun of(yaw: Float, pitch: Float, roll: Float) = yaw(yaw) * pitch(pitch) * roll(roll)
        /** The rotation that carries one pair of perpendicular directions onto another. */
        fun frame(a0: V3, b0: V3, a1: V3, b1: V3): Quat {
            val c0 = a0.cross(b0); val c1 = a1.cross(b1)
            val m00 = a1.x * a0.x + b1.x * b0.x + c1.x * c0.x; val m01 = a1.x * a0.y + b1.x * b0.y + c1.x * c0.y; val m02 = a1.x * a0.z + b1.x * b0.z + c1.x * c0.z
            val m10 = a1.y * a0.x + b1.y * b0.x + c1.y * c0.x; val m11 = a1.y * a0.y + b1.y * b0.y + c1.y * c0.y; val m12 = a1.y * a0.z + b1.y * b0.z + c1.y * c0.z
            val m20 = a1.z * a0.x + b1.z * b0.x + c1.z * c0.x; val m21 = a1.z * a0.y + b1.z * b0.y + c1.z * c0.y; val m22 = a1.z * a0.z + b1.z * b0.z + c1.z * c0.z
            val t = m00 + m11 + m22
            val q = if (t > 0) { val s = sqrt(t + 1) * 2; Quat(s / 4, (m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s) }
            else if (m00 > m11 && m00 > m22) { val s = sqrt(1 + m00 - m11 - m22) * 2; Quat((m21 - m12) / s, s / 4, (m01 + m10) / s, (m02 + m20) / s) }
            else if (m11 > m22) { val s = sqrt(1 + m11 - m00 - m22) * 2; Quat((m02 - m20) / s, (m01 + m10) / s, s / 4, (m12 + m21) / s) }
            else { val s = sqrt(1 + m22 - m00 - m11) * 2; Quat((m10 - m01) / s, (m02 + m20) / s, (m12 + m21) / s, s / 4) }
            val n = 1 / sqrt(q.w * q.w + q.x * q.x + q.y * q.y + q.z * q.z)
            return Quat(q.w * n, q.x * n, q.y * n, q.z * n)
        }
    }
}

/**
 * How the cat holds itself, as plain numbers so that one posture can melt into another. Lengths in cat
 * centimetres, angles in degrees, in the cat's own axes (x forward, y left, z up) around the point it stands on.
 */
class Pose(vararg v: Pair<Int, Float>) {
    @JvmField val a = FloatArray(N)
    init { for ((i, x) in v) a[i] = x }
    operator fun get(i: Int) = a[i]
    operator fun set(i: Int, x: Float) { a[i] = x }
    fun copy() = Pose().also { a.copyInto(it.a) }
    fun with(vararg v: Pair<Int, Float>) = copy().also { for ((i, x) in v) it.a[i] = x }
    fun mix(o: Pose, k: Float) = Pose().also { for (i in 0 until N) it.a[i] = a[i] + (o.a[i] - a[i]) * k }

    companion object {
        // pelvis: forward, side, height, pitch, roll, yaw
        const val PX = 0; const val PY = 1; const val PZ = 2; const val PP = 3; const val PR = 4; const val PYAW = 5
        // spine, from the loins to the chest: bend up/down, sideways, twist
        const val B1 = 6; const val B2 = 7; const val B3 = 8; const val S1 = 9; const val S2 = 10; const val S3 = 11; const val TW = 12
        // neck lowered by, and the head: pitch over the horizon, yaw over the heading, tilt
        const val NK = 13; const val HP = 14; const val HY = 15; const val HR = 16
        // feet (left fore, right fore, left hind, right hind): x, y, z, pitch
        const val F = 17
        // tail: base pitch, curl up/down along it, sideways curl, how much it plays
        const val TP = 33; const val TC = 34; const val TS = 35; const val TW_ = 36
        // ears laid back, eyelids
        const val EAR = 37; const val LID = 38
        /** How strictly the head keeps to its own direction instead of following the chest. */
        const val HOLD = 39
        const val N = 40
        fun foot(i: Int, k: Int) = F + i * 4 + k
    }
}

/** Skeleton: turns a pose, four planted feet and a look into 32 bone matrices. */
class CatBody {
    companion object {
        const val SCALE = 0.0112f            // metres per cat centimetre: a cat slightly larger than life
        const val BONES = 32
        const val D = (PI / 180).toFloat()
        // how the bend of the back is shared out between loins, waist and chest
        const val F1 = 0.30f; const val F2 = 0.38f; const val F3 = 0.32f
        private fun v(x: Float, y: Float, z: Float) = V3(x, y, z)
        // joints in the standing pose, in the order of cat.bin
        val J = arrayOf(v(-13.5f, 0f, 20.5f), v(-8f, 0f, 20.8f), v(-1.5f, 0f, 20.8f), v(4.5f, 0f, 20.6f), v(9.8f, 0f, 22.6f), v(13.6f, 0f, 25.6f), v(16.6f, 0f, 28f),
            v(17.5f, 2.8f, 32.6f), v(17.5f, -2.8f, 32.6f), v(-19.5f, 0f, 21.4f), v(-23.6f, 0f, 21.34f), v(-27.7f, 0f, 21.28f), v(-31.8f, 0f, 21.22f), v(-35.9f, 0f, 21.16f), v(-40f, 0f, 21.1f), v(-44.1f, 0f, 21.04f),
            v(9.6f, 3.2f, 18.2f), v(7.6f, 3.9f, 12.7f), v(9f, 3.8f, 4.6f), v(10.2f, 3.8f, 1.5f), v(9.6f, -3.2f, 18.2f), v(7.6f, -3.9f, 12.7f), v(9f, -3.8f, 4.6f), v(10.2f, -3.8f, 1.5f),
            v(-14f, 3f, 19.2f), v(-11.1f, 4f, 12.1f), v(-18.2f, 3.8f, 7.5f), v(-16.9f, 3.8f, 1.6f), v(-14f, -3f, 19.2f), v(-11.1f, -4f, 12.1f), v(-18.2f, -3.8f, 7.5f), v(-16.9f, -3.8f, 1.6f))
        /** Where each foot touches the ground when standing. */
        val HOME = arrayOf(v(10.4f, 3.8f, 0f), v(10.4f, -3.8f, 0f), v(-16f, 3.8f, 0f), v(-16f, -3.8f, 0f))
        private val LAT = v(0f, 1f, 0f)
        // of the hind leg: shin; foot from the toes to the hock; and thigh and foot together
        private const val SHIN = 8.53f; private const val FOOT = 6.04f; private const val THIGH_FOOT = 7.73f + FOOT
        private fun perp(d: V3, n: V3) = (n - d * d.dot(n)).unit()
    }

    /** Three rows (x, y, z, offset) per bone: standing pose in cat centimetres -> room in metres. */
    val out = FloatArray(BONES * 12)
    private val R = Array(BONES) { Quat.ONE }
    private val T = Array(BONES) { V3(0f, 0f, 0f) }
    /** Of the tail, segment by segment: bend up and sideways, with their speeds. */
    private val tb = FloatArray(7); private val ts = FloatArray(7); private val tbv = FloatArray(7); private val tsv = FloatArray(7)
    private var lastBase = V3(0f, 0f, 0f); private var lastV = V3(0f, 0f, 0f); private var first = true
    var headPos = V3(0f, 0f, 0f); private set
    var headRot = Quat.ONE; private set
    var chestPos = V3(0f, 0f, 0f); private set
    var hipPos = V3(0f, 0f, 0f); private set

    private fun set(b: Int, q: Quat, joint: V3) { R[b] = q; T[b] = joint }
    /** Where a point of the standing pose goes when it follows bone [b]. */
    private fun on(b: Int, p: V3) = T[b] + R[b].turn(p - J[b])

    /**
     * [at] is the ground point under the cat and [yaw] its heading, in cat centimetres and radians; [feet] where
     * each foot is now, [fyaw] and [fpitch] how it is turned; [look] the direction of the head, or null to keep the pose's.
     */
    fun solve(p: Pose, at: V3, yaw: Float, feet: Array<V3>, fyaw: FloatArray, fpitch: FloatArray, breath: Float, dt: Float, t: Float, sway: Float, floorZ: Float) {
        hNow = dt
        val base = Quat.yaw(yaw); val front = yaw + bow; yaw0 = front; yawH = yaw; p0roll = p[Pose.PR] * D
        val pel = at + base.turn(V3(p[Pose.PX], p[Pose.PY], p[Pose.PZ]))
        val rp = Quat.yaw(yaw + p[Pose.PYAW] * D) * Quat.pitch(p[Pose.PP] * D) * Quat.roll(p[Pose.PR] * D)
        set(0, rp, pel)
        // the back bends towards where the shoulders look, whatever its slope: each joint takes its share
        val r1 = Quat.yaw(bow * F1) * rp * Quat.of(p[Pose.S1] * D, p[Pose.B1] * D, p[Pose.TW] * D / 3)
        set(1, r1, on(0, J[1]))
        val r2 = Quat.yaw(bow * F2) * r1 * Quat.of(p[Pose.S2] * D, (p[Pose.B2] + breath * 0.6f) * D, p[Pose.TW] * D / 3)
        set(2, r2, on(1, J[2]))
        val r3 = Quat.yaw(bow * F3) * r2 * Quat.of(p[Pose.S3] * D, (p[Pose.B3] - breath * 0.9f) * D, p[Pose.TW] * D / 3)
        set(3, r3, on(2, J[3]))
        // the head keeps its own direction and the neck shares out the difference
        val free = r3 * Quat.of(p[Pose.HY] * D, p[Pose.HP] * D, p[Pose.HR] * D)
        val held = Quat.yaw(front + p[Pose.HY] * D) * Quat.pitch(p[Pose.HP] * D) * Quat.roll(p[Pose.HR] * D)
        val rel0 = free.inv() * held
        val want = free * rel0.part(p[Pose.HOLD])
        val rel = r3.inv() * want
        val nk = Quat.pitch(p[Pose.NK] * D)
        set(4, r3 * rel.part(0.30f) * nk, on(3, J[4]))
        set(5, r3 * rel.part(0.62f) * nk, on(4, J[5]))
        set(6, want, on(5, J[6]))
        for (e in 0..1) {
            val s = if (e == 0) 1f else -1f
            val back = p[Pose.EAR] + 5f * ear[e]
            set(7 + e, want * Quat.of(s * (back * 0.9f) * D, back * 0.55f * D, -s * (back * 0.35f + 7f * ear[e]) * D), on(6, J[7 + e]))
        }
        tail(p, yaw, dt, t, sway, floorZ)
        for (i in 0..1) leg(16 + i * 4, 3, feet[i], fyaw[i], fpitch[i], true)
        // asleep on one hip the legs are just folded away
        curled = ((abs(p[Pose.PR]) - 12f) / 20f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; folded = p[Pose.foot(2, 3)]
        spread = ((10f - p[Pose.PZ]) / 3.5f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } * ((30f - p[Pose.PP]) / 12f).coerceIn(0f, 1f) * (1f - curled)
        for (i in 2..3) leg(24 + (i - 2) * 4, 0, feet[i], fyaw[i], fpitch[i], false)
        headPos = on(6, V3(20f, 0f, 29f)); headRot = want
        chestPos = on(3, V3(6f, 0f, 19f)); hipPos = on(0, V3(-13f, 0f, 19f))
        fillBalls()
        for (b in 0 until BONES) {
            val q = R[b]; val j = J[b]; val o = b * 12
            // breathing swells the ribs a little
            val k = SCALE * if (b == 2 || b == 3) 1f + breath * 0.012f else 1f
            // lying down, all that is soft spreads over the ground
            val wide = 1f + spread * (if (b == 1 || b == 2) 0.16f else if (b == 3 || b == 0) 0.07f else 0f)
            val ax = q.turn(V3(1f, 0f, 0f)); val ay = q.turn(V3(0f, 1f, 0f)); val az = q.turn(V3(0f, 0f, 1f)); val tr = T[b]
            row(o, ax.x, ay.x * wide, az.x * wide, tr.x, j, k); row(o + 4, ax.y, ay.y * wide, az.y * wide, tr.y, j, k); row(o + 8, ax.z, ay.z * wide, az.z * wide, tr.z, j, k)
        }
    }

    /** The body as sixteen balls (room metres, radius), for soft contact shadows. */
    val balls = FloatArray(64)
    private fun ball(i: Int, b: Int, p: V3, r: Float) { val q = on(b, p); balls[i * 4] = q.x * SCALE; balls[i * 4 + 1] = q.y * SCALE; balls[i * 4 + 2] = q.z * SCALE; balls[i * 4 + 3] = r * SCALE }
    private fun fillBalls() {
        ball(0, 0, V3(-14f, 0f, 19.5f), 5.6f); ball(1, 1, V3(-7f, 0f, 19.6f), 5.2f); ball(2, 2, V3(0f, 0f, 19.4f), 5.4f); ball(3, 3, V3(7f, 0f, 19.2f), 5.8f)
        ball(4, 4, V3(12f, 0f, 24f), 4.4f); ball(5, 6, V3(19f, 0f, 29f), 4.4f)
        for (i in 0..1) { ball(6 + i, 18 + i * 4, V3(10f, if (i == 0) 3.8f else -3.8f, 1.6f), 1.9f); ball(8 + i, 26 + i * 4, V3(-16.4f, if (i == 0) 3.8f else -3.8f, 1.6f), 2.0f) }
        for (i in 0..1) ball(10 + i, 24 + i * 4, V3(-12.6f, if (i == 0) 3.6f else -3.6f, 15f), 3.6f)
        for (i in 0..3) ball(12 + i, 9 + i * 2, J[9 + i * 2] - V3(2f, 0f, 0f), 1.8f)
    }

    /** Twitches of each ear, -1..1. */
    val ear = FloatArray(2)

    private fun row(o: Int, a: Float, b: Float, c: Float, t: Float, j: V3, k: Float) {
        out[o] = a * k; out[o + 1] = b * k; out[o + 2] = c * k; out[o + 3] = t * SCALE - (a * j.x + b * j.y + c * j.z) * k
    }

    private fun leg(b: Int, parent: Int, foot: V3, yaw: Float, pitch: Float, fore: Boolean) {
        val s = if (J[b].y > 0) 1f else -1f
        // the shoulder blades slide over the ribs with each step
        var top = on(parent, J[b]) + (if (fore) Quat.yaw(yaw0).turn(blade[if (s > 0) 0 else 1]) else V3(0f, 0f, 0f))
        // a hind foot is no part of its own: its slant follows from where the hip is, and [pitch] only adds to it
        val under = Quat.yaw(yaw).turn(J[b + 3] - HOME[(if (fore) 0 else 2) + (if (s > 0) 0 else 1)])
        val tilt = if (fore) pitch else heel(top - foot - under, yaw, foot.z + under.z, pitch).let { it + (folded - it) * curled }
        val rf = Quat.yaw(yaw) * Quat.pitch(-tilt * D)
        // wrist or hock, above the ball of the foot; heel up turns it forward over the toes
        val ball = HOME[(if (fore) 0 else 2) + (if (s > 0) 0 else 1)]
        // (the hind one turns on the joint of the toes, which stay flat)
        val ankle = if (fore) foot + rf.turn(J[b + 2] - ball) else foot + under + rf.turn(J[b + 2] - J[b + 3])
        val l1 = (J[b + 1] - J[b]).len(); val l2 = (J[b + 2] - J[b + 1]).len()
        var d = ankle - top
        var L = d.len()
        val far = (l1 + l2) * 0.992f
        // a leg never snaps straight: it slows down as it stretches, and the shoulder blade (or the hip) gives the rest
        val soft = 1.5f; val near = far - soft
        if (L > near) {
            val l = near + soft * (1 - exp(-(L - near) / soft))
            val give = L - l; val most = if (fore) 5.2f else 2.6f
            val slip = most * (1 - exp(-give / most))
            top += d * (slip / L); d = ankle - top; L = min(d.len(), far)
        }
        val u = d.unit()
        val l = min(L, far).coerceAtLeast(abs(l1 - l2) + 0.6f)
        val c = ((l1 * l1 + l * l - l2 * l2) / (2 * l1 * l)).coerceIn(-1f, 1f)
        // elbows point backwards, knees forwards, both slightly outwards
        val pr = R[parent]
        // an arm that reaches up keeps its elbow down
        val up = if (fore) ((u.z + 0.75f) / 0.9f).coerceIn(0f, 1f) * ((foot.z - groundZ - 5f) / 6f).coerceIn(0f, 1f) else 0f
        // the bend is square to the leg, so it never turns over whatever way the leg points
        // (lying on one hip the legs fold flat on the floor)
        val side = (if (fore) pr else pr * Quat.roll(p0roll * 1.15f)).turn(LAT)
        val fwd = (if (fore) side.cross(u) else u.cross(side)).unit() + side * (s * (if (fore) 0.10f + 0.25f * up else 0.17f))
        // and it never flips from one side to the other: a knee takes its time to come round
        // (kept as seen from the body, so that it comes along when the cat turns round)
        val k = (if (fore) 0 else 2) + (if (s > 0) 0 else 1); val aim = perp(u, fwd); val own = Quat.yaw(if (fore) yaw0 else yawH); val was = knee[k]?.let { own.turn(it) }
        var n = if (was == null) aim else { val o = perp(u, was); val q = min(1f, hNow * 13f); val m = o.mix(aim, q); if (m.len() < 0.2f) perp(u, o + side * (0.4f * s)) else perp(u, m) }
        knee[k] = own.inv().turn(n)
        val bend = l1 * sqrt(max(0f, 1 - c * c))
        if (!fore) {
            // there is a belly between the knees: the more a knee comes up, the further out it has to go
            val o = u.cross(n).let { if (it.dot(side) * s < 0) it * -1f else it }
            val m0 = top + u * (l1 * c)
            fun at(f: Float) = m0 + n * (bend * cos(f)) + o * (bend * sin(f))
            var lo = 0f; var hi = if (curled < 0.5f && m0.z + n.z * bend < groundZ + 1.9f) 2.2f else 1.15f
            if (inside(at(0f), s) > 0f) { for (q in 0 until 7) { val f = (lo + hi) / 2; if (inside(at(f), s) > 0f) lo = f else hi = f } } else hi = 0f
            val i = k - 2; open[i] += (hi - open[i]) * min(1f, hNow * (if (hi > open[i]) 30f else 9f))
            n = n * cos(open[i]) + o * sin(open[i])
        }
        val mid = top + u * (l1 * c) + n * bend
        val end = top + u * l
        bone(b, top, mid, J[b], J[b + 1], n, u, fore)
        bone(b + 1, mid, end, J[b + 1], J[b + 2], n, u, fore)
        set(b + 2, rf, end)
        // toes stay flat on the ground while the heel lifts
        val flat = Quat.yaw(yaw) * Quat.pitch(-(if (fore) min(pitch, 0f) * 0.25f else 0f) * D)
        // (and in the air they do not stick up when the foot reaches out)
        val air = max(max(0f, 1 - max(0f, foot.z - groundZ) * 0.8f), if (fore) 0f else (-tilt / 25f).coerceIn(0f, 0.65f))
        val rel = rf.inv() * flat
        set(b + 3, rf * rel.part(air), on(b + 2, J[b + 3]))
    }
    /**
     * How far the heel is up (degrees, from standing) in a hind leg that reaches from the foot to the hip by [d].
     * Thigh, shin and foot make a Z whose first and last strokes stay parallel, so that knee and hock always open and
     * close together, as they do in the animal; what is left is a triangle, and the leg's length decides its angles.
     */
    private fun heel(d: V3, yaw: Float, z: Float, more: Float): Float {
        val f = d.x * cos(yaw) + d.y * sin(yaw); val l = d.len().coerceIn(THIGH_FOOT - SHIN + 0.4f, THIGH_FOOT + SHIN - 0.3f)
        val beta = acos(((THIGH_FOOT * THIGH_FOOT + l * l - SHIN * SHIN) / (2 * THIGH_FOOT * l)).coerceIn(-1f, 1f))
        val slant = (atan2(f, max(d.z, 0.5f)) - beta) / D + 5.9f + more
        // no lower than flat on the ground, sitting on it
        val low = ((1.5f - (z - groundZ)) / FOOT).coerceIn(-0.6f, 0.98f)
        // and as the rump comes down the heel goes down with it
        val high = max(low, 0.42f * d.z / FOOT)
        val top = if (high < 1f) -(90f - kotlin.math.asin(high) / D) else 85f
        return slant.coerceIn(-(90f - kotlin.math.asin(low) / D), max(top, if (high < 1f) -90f else 85f)) .let { if (high in 1f..1.25f) min(it, 85f * (high - 1f) / 0.25f) else it } + 12.4f
    }

    /** How far a knee on side [s] still is from being clear of the trunk, or below zero when it is. */
    private fun inside(p: V3, s: Float): Float {
        var most = if (curled < 0.5f) groundZ + 1.9f - p.z else -9f
        for (b in 0..1) {
            val q = R[b].inv().turn(p - T[b]) + J[b]
            // behind the loins the hips carry the thigh; ahead of them, the flank does
            val here = if (b == 0) 1f - ((q.x + 9f) / 3f).coerceIn(0f, 1f) else ((q.x + 12f) / 3f).coerceIn(0f, 1f)
            val h = ((q.z - 9.5f) / 6.5f).coerceIn(0f, 1f); val need = 2.4f + 4.0f * h * h * (3 - 2 * h)
            most = max(most, need * here - q.y * s - 9f * (1f - here))
        }
        return most
    }
    private val open = FloatArray(2)
    private var spread = 0f; private var curled = 0f; private var folded = 0f
    var groundZ = 0f
    private val knee = arrayOfNulls<V3>(4); private var hNow = 0.016f
    /** How far the shoulders are turned from the hips (radians, positive to the left). */
    var bow = 0f
    private var yaw0 = 0f; private var yawH = 0f; private var p0roll = 0f
    /** Where each shoulder blade is, from its resting place (forward, side, up). */
    val blade = Array(2) { V3(0f, 0f, 0f) }
    /** Flicks of the tail: when each one began, how strong, and from which segment on. */
    var flickAt = -9f; var flick = 0f; var flickFrom = 0

    private fun bone(b: Int, a: V3, e: V3, a0: V3, e0: V3, n: V3, u: V3, fore: Boolean) {
        val d0 = (e0 - a0).unit(); val d1 = (e - a).unit()
        val lat = n.cross(u) * (if (fore) 1f else -1f)       // sideways axis of the bent leg
        val side = if (lat.dot(R[0].turn(LAT)) < 0) lat * -1f else lat
        set(b, Quat.frame(d0, perp(d0, LAT), d1, perp(d1, side)), a)
    }

    private fun tail(p: Pose, yaw: Float, dt: Float, t: Float, sway: Float, floorZ: Float) {
        val root = on(0, J[9])
        if (first) { lastBase = root; first = false }
        val h = max(dt, 1e-3f)
        val vel = (root - lastBase) * (1 / h)
        val acc = (vel - lastV) * (1 / h)
        lastBase = root; lastV = lastV + (vel - lastV) * min(1f, dt * 18f)
        val inv = R[0].inv(); val la = inv.turn(acc); val lv = inv.turn(vel)
        val lift = -(p[Pose.TP] + p[Pose.PP]) * D           // over the horizon, whatever the rump does
        var q = Quat.yaw(yaw + p[Pose.PYAW] * D) * Quat.pitch(p[Pose.PP] * D) * Quat.roll(p[Pose.PR] * D * 0.15f) * Quat.pitch(lift * 0.45f)
        var pos = root
        for (i in 0 until 7) {
            val k = i / 6f
            val play = p[Pose.TW_]
            // it wanders without a rhythm, the tip following the root; now and then a flick runs down to the tip
            val fl = if (i >= flickFrom) flick * pulse((t - flickAt - (i - flickFrom) * 0.055f) / 0.42f) * (0.35f + k) else 0f
            val beat = sin(t * 5.6f - i * 0.75f) * (0.2f + k) * 9f * sway
            val w1 = Drift.two(t * 0.42f - i * 0.17f, 3) * (0.3f + k) * 12f * play + fl + beat * play.coerceAtLeast(0.35f)
            val w2 = Drift.two(t * 0.31f - i * 0.15f + 40f, 5) * (0.2f + k) * 8f * play
            val toB = -p[Pose.TC] * (0.55f + 0.9f * k) + w2
            val toS = p[Pose.TS] * (0.7f + 0.6f * k) + w1
            val st = 90f - 45f * k; val da = 11f - 4f * k
            val kick = 0.010f * (0.3f + k)
            tbv[i] += ((toB - tb[i]) * st - tbv[i] * da + (la.z * 0.9f).coerceIn(-900f, 900f) * kick * 6f) * dt
            tsv[i] += ((toS - ts[i]) * st - tsv[i] * da + (la.y * 0.9f + lv.y * 2f).coerceIn(-900f, 900f) * kick * 7f) * dt
            tb[i] = (tb[i] + tbv[i] * dt).coerceIn(-55f, 55f); ts[i] = (ts[i] + tsv[i] * dt).coerceIn(-60f, 60f)
            q = q * Quat.yaw(ts[i] * D) * Quat.pitch(tb[i] * D + lift * (if (i == 0) 0.25f else if (i == 1) 0.20f else if (i == 2) 0.10f else 0f))
            // it rests on whatever is under it instead of going through
            val dir = q.turn(V3(-1f, 0f, 0f))
            val tip = pos.z + dir.z * 4.1f
            val low = floorZ + 1.7f
            if (tip < low) {
                val need = ((low - pos.z) / 4.1f).coerceIn(-0.98f, 0.98f)
                val flat = sqrt(dir.x * dir.x + dir.y * dir.y).coerceAtLeast(1e-3f)
                val g = sqrt(1 - need * need) / flat
                val nd = V3(dir.x * g, dir.y * g, need)
                val ax = dir.cross(nd); val s = ax.len()
                if (s > 1e-4f) { val a = atan2(s, dir.dot(nd)); val m = sin(a / 2) / s; q = Quat(cos(a / 2), ax.x * m, ax.y * m, ax.z * m) * q }
            }
            set(9 + i, q, pos)
            pos = on(9 + i, if (i < 6) J[10 + i] else V3(-48.2f, 0f, 21f))
        }
    }
}

/** A number that chases another like a weight on a damped spring. */
class Ease(var x: Float, private val hz: Float) {
    var v = 0f
    fun to(g: Float, dt: Float, k: Float = 1f): Float {
        val w = 2 * PI.toFloat() * hz * k
        val e = exp(-w * dt); val d = x - g; val c = v + w * d
        x = g + (d + c * dt) * e; v = (v - w * c * dt) * e
        return x
    }
}

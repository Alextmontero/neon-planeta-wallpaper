package com.alex.neonplaneta

import com.alex.neonplaneta.Pose.Companion.B1
import com.alex.neonplaneta.Pose.Companion.B2
import com.alex.neonplaneta.Pose.Companion.B3
import com.alex.neonplaneta.Pose.Companion.EAR
import com.alex.neonplaneta.Pose.Companion.HOLD
import com.alex.neonplaneta.Pose.Companion.HP
import com.alex.neonplaneta.Pose.Companion.HR
import com.alex.neonplaneta.Pose.Companion.HY
import com.alex.neonplaneta.Pose.Companion.LID
import com.alex.neonplaneta.Pose.Companion.NK
import com.alex.neonplaneta.Pose.Companion.PP
import com.alex.neonplaneta.Pose.Companion.PR
import com.alex.neonplaneta.Pose.Companion.PX
import com.alex.neonplaneta.Pose.Companion.PY
import com.alex.neonplaneta.Pose.Companion.PZ
import com.alex.neonplaneta.Pose.Companion.S1
import com.alex.neonplaneta.Pose.Companion.S2
import com.alex.neonplaneta.Pose.Companion.S3
import com.alex.neonplaneta.Pose.Companion.TC
import com.alex.neonplaneta.Pose.Companion.TP
import com.alex.neonplaneta.Pose.Companion.TS
import com.alex.neonplaneta.Pose.Companion.TW
import com.alex.neonplaneta.Pose.Companion.TW_

/** The ways this cat can be. */
object Postures {
    private fun feet(vararg f: Float): Array<Pair<Int, Float>> = Array(16) { (Pose.F + it) to f[it] }

    val STAND = Pose(PX to -13.5f, PZ to 20.6f, B1 to 4f, B2 to 1f, B3 to -3f, HP to -4f, HOLD to 1f, TP to -38f, TC to 9f, TW_ to 1f,
        *feet(10.4f, 3.5f, 0f, 0f, 10.4f, -3.5f, 0f, 0f, -16f, 3.7f, 0f, 0f, -16f, -3.7f, 0f, 0f))

    val WALK = STAND.with(PZ to 19.8f, B1 to 3f, B3 to -4f, NK to -10f, HP to -3f, TP to -18f, TC to 10f, TW_ to 0.7f,
        // almost on a line, as they do
        Pose.foot(0, 1) to 1.5f, Pose.foot(1, 1) to -1.5f, Pose.foot(2, 1) to 1.4f, Pose.foot(3, 1) to -1.4f, Pose.foot(2, 0) to -14.4f, Pose.foot(3, 0) to -14.4f)
    /** Brisk, tail up. */
    val TROT = STAND.with(PZ to 20.0f, B1 to 2f, B3 to -4f, NK to -12f, HP to -2f, TP to 48f, TC to -7f, TW_ to 0.6f,
        Pose.foot(0, 1) to 1.7f, Pose.foot(1, 1) to -1.7f, Pose.foot(2, 1) to 1.6f, Pose.foot(3, 1) to -1.6f, Pose.foot(2, 0) to -14.4f, Pose.foot(3, 0) to -14.4f)

    val SIT = Pose(PX to -9.4f, PZ to 8.6f, PP to 47f, B1 to -9f, B2 to -10f, B3 to -10f, HP to -4f, HOLD to 1f, TP to -10f, TC to 1f, TS to 27f, TW_ to 0.45f,
        *feet(10.6f, 2.6f, 0f, 0f, 10.6f, -2.6f, 0f, 0f, 1.8f, 5.4f, 0f, 0f, 1.8f, -5.4f, 0f, 0f))

    /** Lying like a sphinx, paws in front. */
    val LIE = Pose(PX to -10.5f, PZ to 5.2f, PP to 8f, B1 to -4f, B2 to -8f, B3 to -4f, NK to 4f, HP to -3f, HOLD to 1f, TP to -20f, TC to 1f, TS to 24f, TW_ to 0.35f,
        *feet(20.6f, 3.4f, 0f, -64f, 19.6f, -3.6f, 0f, -64f, -3.6f, 5.6f, 0f, 0f, -3.6f, -5.6f, 0f, 0f))

    /** Settled for good: rounder, forearms together, eyes half shut. */
    val LOAF = LIE.with(PX to -9.6f, PZ to 5.2f, PP to 9f, B1 to -5f, B2 to -11f, B3 to -7f, NK to 12f, HP to -6f, LID to 0.62f, EAR to 3f, TS to 27f, TW_ to 0.12f,
        *feet(18.8f, 2.7f, 0f, -64f, 18.2f, -2.9f, 0f, -64f, -3.4f, 5.2f, 0f, 0f, -3.4f, -5.2f, 0f, 0f))

    /** Asleep, wound up like a snail. */
    val CURL = Pose(PX to -4.6f, PY to -7f, PZ to 4.6f, PP to 0f, PR to 39.7f, B1 to -13.7f, B2 to -39.4f, B3 to -45f, S1 to 33.5f, S2 to 38.9f, S3 to 39.7f, TW to 20.8f,
        NK to -35.2f, HP to -53.8f, HY to 85f, HR to -29.1f, HOLD to 0.0f, TP to -4f, TC to 0f, TS to -29f, TW_ to 0.04f, LID to 1f, EAR to 6f,
        *feet(0.5f, 2.6f, 2.6f, 40f, 0.5f, 1.0f, 1.2f, 40f, -1.5f, 0.5f, 3.4f, 60f, -2.0f, 0.5f, 1.4f, 60f))

    /** The long stretch after a nap: chest down, rump up. */
    val STRETCH = Pose(PX to -13f, PZ to 20.2f, PP to -27f, B1 to 3f, B2 to 9f, B3 to 13f, NK to 6f, HP to 6f, HOLD to 1f, LID to 0.85f, EAR to 14f, TP to 62f, TC to -9f, TW_ to 0.5f,
        *feet(19.5f, 3.4f, 0f, -38f, 19.5f, -3.4f, 0f, -38f, -15.5f, 3.9f, 0f, 0f, -15.5f, -3.9f, 0f, 0f))

    /** Low and wound up, about to spring. */
    val CROUCH = Pose(PX to -10.5f, PZ to 11.8f, PP to 4f, B1 to -7f, B2 to -4f, B3 to 5f, NK to -6f, HP to 6f, HOLD to 1f, EAR to -2f, TP to -20f, TC to 3f, TW_ to 1.2f,
        *feet(10.8f, 3.4f, 0f, 8f, 10.8f, -3.4f, 0f, 8f, -8.5f, 4.4f, 0f, 26f, -8.5f, -4.4f, 0f, 26f))

    val ALL = listOf("stand" to STAND, "sit" to SIT, "lie" to LIE, "loaf" to LOAF, "curl" to CURL, "stretch" to STRETCH, "crouch" to CROUCH)
}

package com.teamposhan.biomed.ui.stimulus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** How a character looks. */
data class Kid(val skin: Color, val top: Color, val trim: Color, val hair: Hair, val grownUp: Boolean = false) {
    enum class Hair { SHORT, BOB, PLAITS, BUN }

    companion object {
        val Asha = Kid(Color(0xFFC68A5C), Color(0xFFF7B924), Color(0xFFD6336C), Hair.PLAITS)
        val Ravi = Kid(Color(0xFFA96C45), Color(0xFF2F74DE), Color(0xFFF7B924), Hair.SHORT)
        val Meena = Kid(Color(0xFFB87A4E), Color(0xFF0FA08E), Color(0xFFF26B4E), Hair.BOB)
        val Didi = Kid(Color(0xFFBE8155), Color(0xFFC92A6B), Color(0xFFF7B924), Hair.BUN, grownUp = true)
    }
}

/**
 * What a character is doing at one instant. Every value is a plain function of time in the
 * scene, so a frame can be drawn again exactly and nothing depends on the phone's speed.
 * Lengths are in head radii.
 */
data class Pose(
    /** Which way the face points: -1 is fully to the left of the screen, 1 to the right. */
    val turn: Float = 0f,
    val tilt: Float = 0f,
    val lift: Float = 0f,
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val shut: Float = 0f,
    val mouth: Float = 0f,
    val smile: Float = 0.7f,
    val brow: Float = 0f,
    val sway: Float = 0f,
    val leftHand: Offset = Offset(-1.15f, 1.55f),
    val rightHand: Offset = Offset(1.15f, 1.55f),
    val handsInFront: Boolean = true,
)

private val HairColor = Color(0xFF231815)
private val Line = Color(0xFF3A2418)
private val Cheek = Color(0xFFE2603F)

/** Draws a character with the base of the neck at [neck]; [u] is the radius of the head. */
fun DrawScope.drawKid(kid: Kid, pose: Pose, neck: Offset, u: Float) {
    val base = neck + Offset(pose.sway * u, 0f)
    val head = base + Offset(pose.sway * u * 0.5f, (-1.22f - pose.lift) * u)

    if (kid.hair == Kid.Hair.PLAITS) drawPlaits(kid, pose, head, u)
    if (kid.hair == Kid.Hair.BOB || kid.hair == Kid.Hair.BUN) {
        drawOval(HairColor, head + Offset(-1.12f * u, -1.05f * u), Size(2.24f * u, if (kid.hair == Kid.Hair.BOB) 2.35f * u else 2.0f * u))
    }
    if (kid.hair == Kid.Hair.SHORT) {
        drawOval(HairColor, head + Offset(-1.1f * u, -1.2f * u), Size(2.2f * u, 1.55f * u))
        for (i in -2..2) drawCircle(HairColor, 0.26f * u, head + Offset((i * 0.36f + pose.turn * 0.15f) * u, (-1.08f + 0.05f * i * i) * u))
    }
    if (kid.hair == Kid.Hair.BUN) drawCircle(HairColor, 0.42f * u, head + Offset(-pose.turn * 0.45f * u, -1.2f * u))

    if (!pose.handsInFront) drawArms(kid, pose, base, u)
    // Neck, then a rounded kurta that runs off the bottom of the picture.
    drawLine(shade(kid.skin, 0.88f), base + Offset(0f, -0.45f * u), base + Offset(0f, 0.12f * u), 0.55f * u, StrokeCap.Round)
    val body = Path().apply {
        moveTo(base.x - 0.42f * u, base.y - 0.08f * u)
        cubicTo(base.x - 1.0f * u, base.y + 0.02f * u, base.x - 1.02f * u, base.y + 0.35f * u, base.x - 1.0f * u, base.y + 1.0f * u)
        lineTo(neck.x - 1.12f * u, neck.y + 2.7f * u)
        lineTo(neck.x + 1.12f * u, neck.y + 2.7f * u)
        lineTo(base.x + 1.0f * u, base.y + 1.0f * u)
        cubicTo(base.x + 1.02f * u, base.y + 0.35f * u, base.x + 1.0f * u, base.y + 0.02f * u, base.x + 0.42f * u, base.y - 0.08f * u)
        quadraticTo(base.x, base.y + 0.3f * u, base.x - 0.42f * u, base.y - 0.08f * u)
        close()
    }
    drawPath(body, kid.top)
    drawPath(body, shade(kid.top, 0.8f), style = Stroke(0.05f * u))
    if (kid.grownUp) {
        // The end of a sari over one shoulder.
        val drape = Path().apply {
            moveTo(base.x + 0.3f * u, base.y - 0.05f * u); lineTo(base.x + 0.95f * u, base.y + 0.2f * u)
            lineTo(neck.x + 0.1f * u, neck.y + 2.7f * u); lineTo(neck.x - 0.95f * u, neck.y + 2.7f * u); close()
        }
        clipPath(body) { drawPath(drape, kid.trim) }
    } else {
        drawLine(kid.trim, base + Offset(0f, 0.2f * u), base + Offset(0f, 0.95f * u), 0.12f * u, StrokeCap.Round)
        for (i in 0..2) drawCircle(Color.White, 0.045f * u, base + Offset(0f, (0.3f + i * 0.26f) * u))
    }
    drawHead(kid, pose, head, u)
    if (pose.handsInFront) drawArms(kid, pose, base, u)
}

private fun DrawScope.drawHead(kid: Kid, pose: Pose, head: Offset, u: Float) = rotate(pose.tilt, head + Offset(0f, u)) {
    val turn = pose.turn.coerceIn(-1f, 1f) * 0.95f
    // A point on the front of a ball, turned: this is what makes a flat face seem to turn.
    fun on(x: Float, y: Float): Offset {
        val a = x * 1.05f + turn
        return head + Offset(sin(a) * 0.98f * u, y * u)
    }
    fun squeeze(x: Float) = cos((x * 1.05f + turn).coerceIn(-1.5f, 1.5f)).coerceAtLeast(0.12f)

    for (side in intArrayOf(-1, 1)) {
        val e = head + Offset(side * u * (0.98f - 0.16f * side * turn.let { if (side > 0) it else it }), 0.1f * u)
        if (side * turn < 0.55f) drawCircle(shade(kid.skin, 0.9f), 0.2f * u, e)
    }
    drawOval(kid.skin, head + Offset(-u, -1.02f * u), Size(2 * u, 2.1f * u))

    // cheeks
    for (side in intArrayOf(-1, 1)) drawOval(
        Cheek.copy(alpha = 0.28f), Rect(on(side * 0.58f, 0.36f), 0.2f * u).let { it.topLeft + Offset(it.width * (1 - squeeze(side * 0.58f)) / 2, 0f) },
        Size(0.4f * u * squeeze(side * 0.58f), 0.32f * u),
    )
    // eyes
    for (side in intArrayOf(-1, 1)) {
        val c = on(side * 0.4f, 0.02f)
        val k = squeeze(side * 0.4f)
        val rx = 0.215f * u * k
        val ry = 0.27f * u
        if (pose.shut > 0.85f) {
            val lid = Path().apply { moveTo(c.x - rx, c.y); quadraticTo(c.x, c.y + ry * 0.75f, c.x + rx, c.y) }
            drawPath(lid, Line, style = Stroke(0.065f * u, cap = StrokeCap.Round))
        } else {
            val eye = Path().apply { addOval(Rect(c.x - rx, c.y - ry, c.x + rx, c.y + ry)) }
            drawPath(eye, Color.White)
            clipPath(eye) {
                val iris = c + Offset((pose.lookX * 0.1f) * u * k + turn * 0.03f * u, pose.lookY * 0.1f * u)
                drawOval(Color(0xFF4A2A17), iris - Offset(0.155f * u * k, 0.17f * u), Size(0.31f * u * k, 0.34f * u))
                drawOval(Color(0xFF120A06), iris - Offset(0.085f * u * k, 0.095f * u), Size(0.17f * u * k, 0.19f * u))
                drawCircle(Color.White, 0.05f * u, iris + Offset(-0.05f * u * k, -0.07f * u))
                if (pose.shut > 0f) drawRect(kid.skin, Offset(c.x - rx, c.y - ry), Size(2 * rx, 2 * ry * pose.shut))
            }
            drawArc(Line, 190f, 160f, false, Offset(c.x - rx, c.y - ry * (1 - 2 * pose.shut * 0.9f).coerceAtLeast(-0.6f)), Size(2 * rx, 2 * ry), style = Stroke(0.06f * u, cap = StrokeCap.Round))
        }
        val b = on(side * 0.4f, -0.42f - pose.brow * 0.12f)
        val bw = 0.2f * u * k
        val arch = Path().apply { moveTo(b.x - bw, b.y + 0.04f * u); quadraticTo(b.x, b.y - 0.07f * u, b.x + bw, b.y + 0.04f * u) }
        drawPath(arch, HairColor, style = Stroke(0.065f * u, cap = StrokeCap.Round))
    }
    if (kid.grownUp) drawCircle(Color(0xFFC1121F), 0.07f * u, on(0f, -0.36f))
    // nose
    val n = on(0f, 0.27f)
    drawArc(shade(kid.skin, 0.72f), 20f, 140f, false, n - Offset(0.09f * u, 0.07f * u), Size(0.18f * u, 0.13f * u), style = Stroke(0.05f * u, cap = StrokeCap.Round))
    // mouth
    val m = on(0f, 0.55f)
    val w = (0.24f + 0.1f * pose.smile) * u * squeeze(0f).coerceAtLeast(0.45f)
    val curve = pose.smile * 0.16f * u
    if (pose.mouth < 0.08f) {
        val lips = Path().apply { moveTo(m.x - w, m.y - curve * 0.4f); quadraticTo(m.x, m.y + curve * 1.7f, m.x + w, m.y - curve * 0.4f) }
        drawPath(lips, Color(0xFF7A2E20), style = Stroke(0.07f * u, cap = StrokeCap.Round))
    } else {
        val open = pose.mouth * 0.36f * u
        val hole = Path().apply {
            moveTo(m.x - w, m.y - curve * 0.4f); quadraticTo(m.x, m.y + curve * 0.4f, m.x + w, m.y - curve * 0.4f)
            cubicTo(m.x + w * 0.9f, m.y + open * 1.25f, m.x - w * 0.9f, m.y + open * 1.25f, m.x - w, m.y - curve * 0.4f); close()
        }
        drawPath(hole, Color(0xFF6B1F1A))
        clipPath(hole) {
            drawRect(Color.White, Offset(m.x - w, m.y - curve), Size(2 * w, curve + 0.05f * u))
            drawOval(Color(0xFFE8706B), Offset(m.x - w * 0.6f, m.y + open * 0.5f), Size(w * 1.2f, open))
        }
    }
    drawHair(kid, turn, head, u)
}

private fun DrawScope.drawHair(kid: Kid, turn: Float, head: Offset, u: Float) {
    val skull = Path().apply { addOval(Rect(head.x - 1.07f * u, head.y - 1.12f * u, head.x + 1.07f * u, head.y + 1.1f * u)) }
    clipPath(skull) {
        val part = head.x + turn * 0.62f * u + (if (kid.hair == Kid.Hair.SHORT) 0.25f * u else 0f)
        val line = head.y - 0.62f * u
        val cap = Path().apply {
            moveTo(head.x - 1.2f * u, head.y - 1.2f * u); lineTo(head.x + 1.2f * u, head.y - 1.2f * u)
            lineTo(head.x + 1.2f * u, head.y + 0.05f * u)
            cubicTo(head.x + 0.95f * u, line + 0.35f * u, part + 0.35f * u, line + 0.1f * u, part, line - 0.12f * u)
            cubicTo(part - 0.35f * u, line + 0.1f * u, head.x - 0.95f * u, line + 0.35f * u, head.x - 1.2f * u, head.y + 0.05f * u); close()
        }
        drawPath(cap, HairColor)
        drawArc(Color.White.copy(alpha = 0.16f), 215f, 60f, false, head + Offset(-0.85f * u, -0.98f * u), Size(1.7f * u, 1.6f * u), style = Stroke(0.12f * u, cap = StrokeCap.Round))
        if (kid.hair == Kid.Hair.BOB) for (side in intArrayOf(-1, 1)) {
            drawOval(HairColor, head + Offset((side * 1.0f - 0.2f) * u, -0.5f * u), Size(0.4f * u, 1.6f * u))
        }
    }
    if (kid.hair == Kid.Hair.BOB) drawOval(kid.trim, head + Offset((0.45f + turn * 0.4f) * u, -0.95f * u), Size(0.42f * u, 0.24f * u))
}

private fun DrawScope.drawPlaits(kid: Kid, pose: Pose, head: Offset, u: Float) {
    for (side in intArrayOf(-1, 1)) {
        val swing = -pose.sway * 0.8f - pose.tilt * 0.012f
        for (i in 0..4) {
            val y = 0.35f + i * 0.33f
            drawCircle(HairColor, (0.27f - i * 0.022f) * u, head + Offset((side * (1.0f + 0.05f * i) + swing * i * 0.3f - pose.turn * 0.12f) * u, y * u))
        }
        val bow = head + Offset((side * 1.24f + swing * 1.4f - pose.turn * 0.12f) * u, 1.95f * u)
        drawOval(kid.trim, bow - Offset(0.34f * u, 0.13f * u), Size(0.32f * u, 0.26f * u))
        drawOval(kid.trim, bow + Offset(0.02f * u, -0.13f * u), Size(0.32f * u, 0.26f * u))
    }
}

private fun DrawScope.drawArms(kid: Kid, pose: Pose, base: Offset, u: Float) {
    for (side in intArrayOf(-1, 1)) {
        val shoulder = base + Offset(side * 0.78f * u, 0.32f * u)
        val hand = base + (if (side < 0) pose.leftHand else pose.rightHand) * u
        val elbow = elbow(shoulder, hand, 1.02f * u, side)
        drawLine(shade(kid.top, 0.9f), shoulder, elbow, 0.46f * u, StrokeCap.Round)
        drawLine(kid.skin, elbow, hand, 0.33f * u, StrokeCap.Round)
        drawLine(kid.trim, elbow + (hand - elbow) * 0.06f, elbow + (hand - elbow) * 0.16f, 0.44f * u, StrokeCap.Butt)
        // Palms are lighter than faces, which is also what keeps them visible in front of one.
        val palm = mix(kid.skin, Color(0xFFF6C6A2), 0.5f)
        val edge = shade(kid.skin, 0.62f)
        // fingers, so an open hand reads as one
        val d = (hand - elbow).let { it / hypot(it.x, it.y).coerceAtLeast(1f) }
        for (k in -1..1) {
            val f = Offset(d.x * cos(k * 0.5f) - d.y * sin(k * 0.5f), d.x * sin(k * 0.5f) + d.y * cos(k * 0.5f))
            drawLine(edge, hand, hand + f * (0.4f * u), 0.17f * u, StrokeCap.Round)
        }
        drawCircle(edge, 0.275f * u, hand)
        for (k in -1..1) {
            val f = Offset(d.x * cos(k * 0.5f) - d.y * sin(k * 0.5f), d.x * sin(k * 0.5f) + d.y * cos(k * 0.5f))
            drawLine(palm, hand, hand + f * (0.4f * u), 0.115f * u, StrokeCap.Round)
        }
        drawCircle(palm, 0.24f * u, hand)
    }
}

/** Where the elbow must be for an arm of two equal parts to reach [hand]; it bends outwards. */
private fun elbow(shoulder: Offset, hand: Offset, part: Float, side: Int): Offset {
    val d = hand - shoulder
    val reach = hypot(d.x, d.y).coerceIn(0.01f, part * 1.98f)
    val out = sqrt((part * part - reach * reach / 4).coerceAtLeast(0f))
    val across = Offset(-d.y, d.x) / hypot(d.x, d.y).coerceAtLeast(0.01f)
    val a = shoulder + d / 2f + across * out
    val b = shoulder + d / 2f - across * out
    // Of the two solutions, the lower and more outward one is how an arm hangs.
    fun cost(p: Offset) = -p.y - side * p.x * 0.8f
    return if (cost(a) < cost(b)) a else b
}

internal fun mix(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k)

internal fun shade(c: Color, k: Float) = Color(c.red * k, c.green * k, c.blue * k, c.alpha)

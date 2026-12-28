package com.teamposhan.biomed.ui.stimulus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.ScreenPoint
import com.teamposhan.biomed.gaze.Side
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** One colour behind both halves of a choice, so neither is brighter by its background. */
private val PanelColor = Color(0xFF8ED1C6)
private val Plain = Color(0xFFFFF3D9)
private val Ink = Color(0xFF1B1210)

/** Draws [scene] as it is [tMs] after it began. */
fun DrawScope.drawScene(scene: Scene?, tMs: Long) {
    val t = tMs / 1000f
    when (scene) {
        null -> drawRect(Plain)
        is Scene.Point -> { drawRect(Plain); drawGetter(scene.id, t, place(scene.at), size.height * 0.2f) }
        is Scene.Getter -> { drawRect(Plain); drawGetter(scene.look + 2, t, center, size.height * 0.25f) }
        is Scene.Glide -> { drawRect(Plain); drawButterfly(place(scene.at(tMs)), size.height * 0.17f, t) }
        is Scene.Choice -> drawChoice(scene, t)
        is Scene.Talk -> drawTalk(scene, tMs)
        is Scene.Cue -> drawCue(scene, t)
        is Scene.Shift -> drawShift(scene, t)
        is Scene.NameCall -> drawMeadow(t)
        is Scene.Dance -> drawDance(t)
        is Scene.Bubbles -> drawRect(Brush.verticalGradient(listOf(Color(0xFFBDE6F7), Color(0xFFE9F8FF))))
    }
}

private fun DrawScope.place(p: ScreenPoint) = Offset(p.x.toFloat() * size.width, p.y.toFloat() * size.height)

// ---------------------------------------------------------------------------
// Attention-getters: lively, then closing on one small dot. The dot has the strongest
// contrast in the picture, because that is what gave infants' most exact looks
// (Schlegelmilch & Wertz, Infancy 2019). They differ, since a repeat stops working.
// ---------------------------------------------------------------------------

internal fun DrawScope.drawGetter(which: Int, t: Float, at: Offset, r: Float) {
    val size = r * (0.35f + 0.65f * spring(t, 0f, 0.5f)) * (1f - 0.42f * ease(t, 0.7f, 1.9f)) * (1f + 0.07f * wave(t, 2.2f))
    val spin = t * 150f
    when (which.mod(6)) {
        0 -> { // beach ball
            val colours = listOf(Color(0xFFE63946), Color(0xFFFFB703), Color(0xFF2A9D8F), Color(0xFF3A6EE8), Color(0xFFF4F1EA), Color(0xFF9B3FC9))
            colours.forEachIndexed { i, c -> drawArc(c, spin + i * 60f, 60.5f, true, at - Offset(size, size), Size(2 * size, 2 * size)) }
        }
        1 -> for (i in 0 until 8) rotate(spin * 1.4f + i * 45f, at) { // pinwheel
            val blade = Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + size * 0.1f, at.y - size * 0.9f, at.x + size * 0.62f, at.y - size * 0.95f); quadraticTo(at.x + size * 0.5f, at.y - size * 0.3f, at.x, at.y); close() }
            drawPath(blade, listOf(Color(0xFFE63946), Color(0xFFFFB703), Color(0xFF2A9D8F), Color(0xFF3A6EE8))[i % 4])
        }
        2 -> { // sun
            for (i in 0 until 12) rotate(spin * 0.4f + i * 30f, at) {
                val ray = Path().apply { moveTo(at.x - size * 0.16f, at.y - size * 0.66f); lineTo(at.x, at.y - size * (1.02f + 0.1f * wave(t, 3f, i / 2f))); lineTo(at.x + size * 0.16f, at.y - size * 0.66f); close() }
                drawPath(ray, Color(0xFFF77F00))
            }
            drawCircle(Color(0xFFFFC300), size * 0.7f, at)
        }
        3 -> { // flower
            for (i in 0 until 7) rotate(-spin * 0.5f + i * 360f / 7, at) { drawOval(Color(0xFFE64980), at + Offset(-size * 0.27f, -size), Size(size * 0.54f, size * 0.9f)) }
            drawCircle(Color(0xFFFFD43B), size * 0.42f, at)
        }
        4 -> { // rings, travelling inwards
            val colours = listOf(Color(0xFF3A6EE8), Color(0xFFFFFFFF), Color(0xFFE63946), Color(0xFFFFFFFF), Color(0xFF2A9D8F), Color(0xFFFFFFFF))
            for (i in 0 until 6) drawCircle(colours[(i + (t * 2).toInt()) % 6], size * (1 - (i + frac(t * 2)) / 6f).coerceAtLeast(0.05f), at)
        }
        else -> { // star
            val star = Path()
            for (i in 0 until 10) {
                val a = (spin * 0.35f + i * 36f - 90f) * TAU / 360f
                val q = if (i % 2 == 0) size else size * 0.5f
                if (i == 0) star.moveTo(at.x + q * cos(a), at.y + q * sin(a)) else star.lineTo(at.x + q * cos(a), at.y + q * sin(a))
            }
            star.close(); drawPath(star, Color(0xFFFF922B)); drawPath(star, Color(0xFFB35400), style = Stroke(size * 0.06f))
        }
    }
    dot(at, r * 0.13f)
}

private fun DrawScope.dot(at: Offset, r: Float) {
    drawCircle(Color.White, r * 1.7f, at)
    drawCircle(Color.Black, r, at)
    drawCircle(Color.White, r * 0.32f, at)
}

private fun DrawScope.drawButterfly(at: Offset, r: Float, t: Float) {
    val flap = 0.35f + 0.65f * abs(wave(t, 2.4f))
    for (side in intArrayOf(-1, 1)) {
        drawOval(Color(0xFF7048E8), at + Offset(if (side < 0) -r * 1.15f * flap else 0f, -r * 1.05f), Size(r * 1.15f * flap, r * 1.2f))
        drawOval(Color(0xFFF76707), at + Offset(if (side < 0) -r * 0.85f * flap else 0f, 0f), Size(r * 0.85f * flap, r * 0.9f))
        drawCircle(Color(0xFFFFE066), r * 0.2f * flap, at + Offset(side * r * 0.65f * flap, -r * 0.5f))
        val feeler = Path().apply { moveTo(at.x, at.y - r * 0.55f); quadraticTo(at.x + side * r * 0.15f, at.y - r * 1.05f, at.x + side * r * 0.42f, at.y - r * 1.12f) }
        drawPath(feeler, Ink, style = Stroke(r * 0.06f, cap = StrokeCap.Round))
    }
    drawLine(Ink, at - Offset(0f, r * 0.55f), at + Offset(0f, r * 0.6f), r * 0.2f, StrokeCap.Round)
    dot(at, r * 0.16f)
}

// ---------------------------------------------------------------------------
// Children or patterns
// ---------------------------------------------------------------------------

private fun DrawScope.drawChoice(scene: Scene.Choice, t: Float) {
    drawRect(Color(0xFF66827D))
    // The halves sit at the outer edges with a dark gap between, to keep looks apart.
    val w = size.width * 0.42f
    for (side in Side.entries) {
        val left = if (side == Side.LEFT) 0f else size.width - w
        clipRect(left, 0f, left + w, size.height) {
            drawRect(PanelColor, Offset(left, 0f), Size(w, size.height))
            val middle = Offset(left + w / 2, size.height / 2)
            if (side == scene.peopleOn) drawPeople(scene.company, middle, w, t) else drawPatterns(scene.company, middle, w, t)
        }
    }
}

/** What the single child does: peek-a-boo, clapping, then waving, for ten seconds. */
private fun playing(t: Float): Pose {
    val hidden = ease(t, 0.5f, 0.85f) * (1 - ease(t, 1.75f, 1.95f)) + ease(t, 2.5f, 2.8f) * (1 - ease(t, 3.5f, 3.7f))
    val clapping = ease(t, 4.0f, 4.3f) * (1 - ease(t, 6.8f, 7.1f))
    val waving = ease(t, 7.0f, 7.4f)
    val clap = 0.5f + 0.5f * wave(t, 2.1f)
    val rest = Offset(1.05f, 1.35f)
    val cover = Offset(0.4f, -1.2f)
    val clapAt = Offset(0.18f + 0.55f * clap, 0.55f - 0.12f * clap)
    val waveAt = Offset(1.45f + 0.32f * wave(t, 1.9f), -0.75f)
    val right = lerp(lerp(lerp(rest, cover, hidden), clapAt, clapping), waveAt, waving)
    val joy = ease(t, 1.75f, 1.95f) * (1 - ease(t, 2.4f, 2.6f)) + ease(t, 3.5f, 3.7f)
    return Pose(
        turn = 0.22f * wave(t, 0.31f), tilt = 7f * wave(t, 0.8f) * (1 - hidden), lift = 0.1f * abs(wave(t, 1.05f)) * joy.coerceAtMost(1f),
        shut = maxOf(blink(t, 1), hidden), mouth = (0.75f * joy + 0.25f * abs(wave(t, 1.6f)) * joy).coerceIn(0f, 1f), smile = 1f, brow = joy,
        sway = 0.1f * wave(t, 0.8f), leftHand = Offset(-right.x, right.y), rightHand = right,
    )
}

/** The ball's flight between two children: position 0..1 from left to right, and height. */
private fun toss(t: Float): Pair<Float, Float> {
    val x = t / 1.35f
    val going = x.toInt() % 2 == 0
    val f = ((frac(x) - 0.16f) / 0.68f).coerceIn(0f, 1f)
    return (if (going) f else 1 - f) to arc(f)
}

private fun DrawScope.drawPeople(company: Scene.Company, c: Offset, w: Float, t: Float) {
    if (company == Scene.Company.ONE_CHILD) {
        drawKid(Kid.Asha, playing(t), c + Offset(0f, size.height * 0.16f), min(w * 0.25f, size.height * 0.25f))
        return
    }
    val u = min(w * 0.165f, size.height * 0.2f)
    val (x, h) = toss(t)
    val ball = c + Offset(lerp(-0.13f, 0.13f, x) * w, size.height * (0.33f - 0.62f * h))
    listOf(Kid.Ravi to -1, Kid.Meena to 1).forEachIndexed { i, (kid, side) ->
        val near = if (side < 0) 1 - x else x
        val reach = ease(near, 0.55f, 0.98f)
        val hands = Offset(-side * (0.35f + 0.35f * reach), 0.95f - 0.35f * h * (1 - reach))
        drawKid(
            kid,
            Pose(
                turn = -side * 0.42f, tilt = side * 3f * wave(t, 0.74f, i * 0.5f), lift = 0.08f * h, lookX = -side * lerp(0.8f, 0.1f, reach), lookY = 0.8f - 1.4f * h,
                shut = blink(t, i + 2), mouth = 0.35f + 0.55f * abs(wave(t, 0.37f, i * 0.4f)), smile = 1f, brow = h, sway = -side * 0.12f * reach,
                leftHand = hands + Offset(-0.32f, 0f), rightHand = hands + Offset(0.32f, 0f),
            ),
            c + Offset(side * w * 0.27f, size.height * 0.2f), u,
        )
    }
    drawBall(ball, u * 0.42f, t * 160f)
}

private fun DrawScope.drawBall(at: Offset, r: Float, spin: Float) {
    val c = listOf(Color(0xFFE63946), Color(0xFFFFF3D9), Color(0xFFF7B924), Color(0xFFFFF3D9))
    for (i in 0 until 4) drawArc(c[i], spin + i * 90f, 90.5f, true, at - Offset(r, r), Size(2 * r, 2 * r))
    drawCircle(Ink.copy(alpha = 0.35f), r, at, style = Stroke(r * 0.08f))
}

/**
 * The partner to [drawPeople]: the same colours in like amounts, moving as far and as fast at
 * the same moments, and nothing that could be taken for a face or a body. The movements are
 * the children's own, turned on their side.
 */
private fun DrawScope.drawPatterns(company: Scene.Company, c: Offset, w: Float, t: Float) {
    if (company == Scene.Company.ONE_CHILD) {
        val u = min(w * 0.25f, size.height * 0.25f)
        val p = playing(t)
        val at = c + Offset(p.sway * u * 1.5f, -p.lift * u)
        rosette(Kid.Asha, at, u * 1.78f, t * 42f + p.tilt * 3, p.mouth)
        for (side in intArrayOf(-1, 1)) {
            val s = c + Offset(side * p.rightHand.y * 0.55f * u + side * 0.72f * u, side * (p.rightHand.x * 0.95f - 0.15f) * u)
            polygon(s, u * 0.4f, 3 + side, t * 120f * side, Kid.Asha.skin); polygon(s, u * 0.2f, 3 + side, -t * 120f * side, Kid.Asha.trim)
        }
        return
    }
    val u = min(w * 0.165f, size.height * 0.2f)
    val (x, h) = toss(t)
    listOf(Kid.Ravi to -1, Kid.Meena to 1).forEach { (kid, side) ->
        val near = if (side < 0) 1 - x else x
        rosette(kid, c + Offset(0.04f * side * w, side * size.height * (0.25f - 0.02f * ease(near, 0.55f, 0.98f))), u * 1.76f, side * t * 19f, 0.35f + 0.55f * abs(wave(t, 0.37f, side * 0.4f)), dark = 0.8f, white = 0.72f)
    }
    drawBall(c + Offset(w * (0.3f * (2 * h - 1)), size.height * lerp(-0.2f, 0.2f, x)), u * 0.42f, t * 160f)
}

private fun DrawScope.rosette(kid: Kid, at: Offset, r: Float, spin: Float, open: Float, dark: Float = 0.76f, white: Float = 1f) {
    for (i in 0 until 8) rotate(spin + i * 45f, at) { drawOval(if (i % 2 == 0) kid.top else shade(kid.top, 0.86f), at + Offset(-r * 0.2f, -r), Size(r * 0.4f, r * 0.75f)) }
    polygon(at, r * dark, 5, -spin * 1.4f, Color(0xFF231815))
    polygon(at, r * 0.6f, 4, spin * 1.7f, kid.skin)
    polygon(at, r * (0.3f + 0.14f * open) * white, 4, -spin * 2f, Color.White)
    polygon(at, r * (0.2f + 0.1f * open), 4, spin * 2f, kid.trim)
}

private fun DrawScope.polygon(at: Offset, r: Float, sides: Int, degrees: Float, colour: Color) {
    val p = Path()
    for (i in 0 until sides) {
        val a = (degrees + i * 360f / sides) * TAU / 360f
        if (i == 0) p.moveTo(at.x + r * cos(a), at.y + r * sin(a)) else p.lineTo(at.x + r * cos(a), at.y + r * sin(a))
    }
    p.close(); drawPath(p, colour)
}

// ---------------------------------------------------------------------------
// Two friends talking in turn
// ---------------------------------------------------------------------------

private fun DrawScope.drawTalk(scene: Scene.Talk, tMs: Long) {
    val t = tMs / 1000f
    drawRect(Brush.verticalGradient(listOf(Color(0xFFCDEBFA), Color(0xFFFDF3DC))))
    drawRect(Color(0xFFBFD98B), Offset(0f, size.height * 0.8f), Size(size.width, size.height * 0.2f))
    val u = size.height * 0.225f
    val speaker = scene.speakerAt(tMs)
    val turn = ((tMs - Scene.Talk.LEAD_MS).coerceAtLeast(0) % Scene.Talk.TURN_MS) / 1000f
    for (side in Side.entries) {
        val s = if (side == Side.LEFT) -1 else 1
        val talking = if (speaker == side) ease(turn, 0f, 0.2f) * (1 - ease(turn, 2.65f, 2.85f)) else 0f
        val open = chatter(turn + if (s < 0) 0f else 0.31f) * talking
        val hello = ease(t, 0.1f, 0.4f) * (1 - ease(t, 0.8f, 1.1f))
        // Only the outer hand gestures, so the middle of the screen stays empty.
        val busy = Offset(s * (1.15f + 0.3f * wave(t, 1.1f)), 0.35f + 0.3f * wave(t, 1.7f))
        val quiet = Offset(s * 1.0f, 1.5f)
        val outer = lerp(lerp(quiet, busy, talking), Offset(s * 1.4f, -0.5f + 0.15f * wave(t, 2f)), hello)
        val inner = Offset(-s * 0.95f, 1.5f)
        drawKid(
            if (s < 0) Kid.Meena else Kid.Ravi,
            Pose(
                turn = -s * (0.14f + 0.16f * (1 - talking)), tilt = 5f * wave(t, 0.9f, s * 0.2f) * (0.25f + 0.75f * talking), lift = 0.07f * abs(wave(t, 1.2f)) * talking,
                lookX = -s * 0.5f * (1 - talking), shut = blink(t, s + 3), mouth = open, smile = 0.75f, brow = talking * (0.5f + 0.5f * wave(t, 0.7f)),
                sway = 0.05f * wave(t, 0.5f) * talking, leftHand = if (s < 0) outer else inner, rightHand = if (s < 0) inner else outer,
            ),
            Offset(size.width * if (s < 0) 0.19f else 0.81f, size.height * 0.62f), u,
        )
    }
}

// ---------------------------------------------------------------------------
// Following a look
// ---------------------------------------------------------------------------

private fun DrawScope.drawCue(scene: Scene.Cue, t: Float) {
    drawRect(Color(0xFFFBE9D0))
    drawRect(Color(0xFFE2B98A), Offset(0f, size.height * 0.84f), Size(size.width, size.height * 0.16f))
    val s = if (scene.towards == Side.LEFT) -1f else 1f
    val turned = ease(t, Scene.Cue.TURN_AT_MS / 1000f, (Scene.Cue.TURN_AT_MS + Scene.Cue.TURN_TAKES_MS) / 1000f)
    val reward = t - Scene.Cue.REWARD_AT_MS / 1000f
    for (side in Side.entries) {
        // The two toys are the same and still, so only her look says which one matters.
        val alive = if (side == scene.towards && reward > 0) reward else 0f
        drawToy(scene.toy, Offset(size.width * if (side == Side.LEFT) 0.11f else 0.89f, size.height * 0.7f), size.height * 0.15f, alive)
    }
    val hello = ease(t, 0.2f, 0.5f) * (1 - ease(t, 1.3f, 1.6f))
    drawKid(
        Kid.Didi,
        Pose(
            turn = s * turned * 0.95f, tilt = 4f * wave(t, 0.6f) * (1 - turned), lookX = s * turned, lookY = 0.35f * turned, shut = if (turned > 0.02f && turned < 0.98f) 0f else blink(t, 4),
            mouth = 0.55f * ease(t, 1.7f, 1.9f) * (1 - ease(t, 2.2f, 2.4f)) + 0.45f * ease(t, 2.5f, 2.7f) * (1 - ease(t, 3.4f, 3.7f)), smile = 0.9f,
            brow = ease(t, 1.6f, 1.8f), lift = 0.06f * ease(t, 1.6f, 1.8f), rightHand = lerp(Offset(1.0f, 1.5f), Offset(1.35f + 0.25f * wave(t, 2.2f), -0.55f), hello),
            leftHand = Offset(-1.0f, 1.5f),
        ),
        Offset(size.width / 2, size.height * 0.66f), size.height * 0.225f,
    )
}

private fun DrawScope.drawToy(which: Int, at: Offset, r: Float, alive: Float) {
    val hop = Offset(0f, -r * 0.7f * abs(wave(alive, 1.3f)))
    rotate(if (alive > 0) 14f * wave(alive, 2.6f) else 0f, at) {
        val c = at + hop
        when (which.mod(4)) {
            0 -> { // spinning top
                val body = Path().apply { moveTo(c.x - r, c.y - r * 0.15f); quadraticTo(c.x, c.y - r * 0.75f, c.x + r, c.y - r * 0.15f); lineTo(c.x, c.y + r * 0.95f); close() }
                drawPath(body, Color(0xFFE63946)); drawLine(Color(0xFFF7B924), c - Offset(r * 0.8f, -r * 0.08f), c + Offset(r * 0.8f, r * 0.08f), r * 0.26f, StrokeCap.Round)
                drawLine(Color(0xFF7A4A21), c - Offset(0f, r * 0.45f), c - Offset(0f, r), r * 0.18f, StrokeCap.Round)
            }
            1 -> { // duck
                drawOval(Color(0xFFFFC92E), c + Offset(-r, -r * 0.1f), Size(r * 1.9f, r * 1.05f)); drawCircle(Color(0xFFFFC92E), r * 0.5f, c + Offset(r * 0.45f, -r * 0.45f))
                drawOval(Color(0xFFF77F00), c + Offset(r * 0.85f, -r * 0.5f), Size(r * 0.45f, r * 0.24f)); drawOval(Color(0xFFE8A800), c + Offset(-r * 0.65f, r * 0.15f), Size(r * 0.9f, r * 0.5f))
                drawCircle(Ink, r * 0.075f, c + Offset(r * 0.55f, -r * 0.55f))
            }
            2 -> { // auto-rickshaw
                drawRoundRect(Color(0xFFF7B924), c + Offset(-r, -r * 0.05f), Size(r * 2f, r * 0.7f), androidx.compose.ui.geometry.CornerRadius(r * 0.2f))
                val roof = Path().apply { moveTo(c.x - r * 0.95f, c.y); lineTo(c.x - r * 0.75f, c.y - r * 0.8f); lineTo(c.x + r * 0.45f, c.y - r * 0.8f); lineTo(c.x + r * 0.85f, c.y); close() }
                drawPath(roof, Color(0xFF2B8A3E)); drawRect(Color(0xFFD9F2FF), c + Offset(-r * 0.6f, -r * 0.62f), Size(r * 0.95f, r * 0.55f))
                for (x in floatArrayOf(-0.6f, 0.6f)) { drawCircle(Ink, r * 0.28f, c + Offset(x * r, r * 0.72f)); drawCircle(Color(0xFFBBBBBB), r * 0.12f, c + Offset(x * r, r * 0.72f)) }
            }
            else -> { // drum
                drawRect(Color(0xFF2F74DE), c + Offset(-r * 0.85f, -r * 0.3f), Size(r * 1.7f, r)); drawOval(Color(0xFF2F74DE), c + Offset(-r * 0.85f, r * 0.45f), Size(r * 1.7f, r * 0.5f))
                for (i in 0..4) drawLine(Color(0xFFF7B924), c + Offset((-0.8f + i * 0.4f) * r, -r * 0.2f), c + Offset((-0.6f + i * 0.33f) * r, r * 0.8f), r * 0.07f)
                drawOval(Color(0xFFFFF3D9), c + Offset(-r * 0.85f, -r * 0.6f), Size(r * 1.7f, r * 0.6f)); drawOval(Color(0xFFE63946), c + Offset(-r * 0.85f, -r * 0.6f), Size(r * 1.7f, r * 0.6f), style = Stroke(r * 0.09f))
            }
        }
    }
    if (alive > 0) for (i in 0 until 7) {
        val a = i * TAU / 7
        val d = r * (1.1f + 0.9f * frac(alive * 0.9f + i * 0.13f))
        drawCircle(listOf(Color(0xFFE64980), Color(0xFFF7B924), Color(0xFF3A6EE8))[i % 3], r * 0.1f, at + Offset(cos(a) * d, sin(a) * d - r * 0.2f))
    }
}

// ---------------------------------------------------------------------------
// Moving on to something new, a quiet picture, and a dance
// ---------------------------------------------------------------------------

private fun DrawScope.drawShift(scene: Scene.Shift, t: Float) {
    drawRect(Color(0xFFE6F1FB))
    drawGetter(1, 0.9f + 0.35f * wave(t, 0.8f).coerceAtLeast(0f), center, size.height * 0.3f)
    val since = t - Scene.Shift.APPEARS_AT_MS / 1000f
    if (since < 0) return
    val x = if (scene.to == Side.LEFT) 0.1f else 0.9f
    val r = size.height * 0.17f * spring(since, 0f, 0.35f)
    drawButterfly(Offset(size.width * x, size.height * (0.5f + 0.09f * wave(since, 0.9f))), r, since)
}

/** Deliberately dull: anything interesting here would compete with the child's name. */
private fun DrawScope.drawMeadow(t: Float) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFD9ECF5), Color(0xFFF1F4E6))))
    for (i in 0..2) {
        val c = Offset(size.width * frac(0.15f + i * 0.36f + t * 0.006f) * 1.2f - size.width * 0.1f, size.height * (0.2f + 0.09f * (i % 2)))
        for (k in -1..1) drawOval(Color.White.copy(alpha = 0.75f), c + Offset(k * size.height * 0.09f - size.height * 0.09f, -size.height * if (k == 0) 0.075f else 0.045f), Size(size.height * 0.18f, size.height * 0.12f))
    }
    for (i in 0..1) {
        val hill = Path().apply {
            moveTo(0f, size.height); lineTo(0f, size.height * (0.68f + i * 0.1f))
            cubicTo(size.width * 0.3f, size.height * (0.5f + i * 0.2f), size.width * 0.6f, size.height * (0.92f - i * 0.12f), size.width, size.height * (0.62f + i * 0.14f)); lineTo(size.width, size.height); close()
        }
        drawPath(hill, if (i == 0) Color(0xFFCFE0B8) else Color(0xFFBCD3A0))
    }
}

private fun DrawScope.drawDance(t: Float) {
    drawRect(Color(0xFFFFE3A3))
    for (i in 0 until 26) {
        val x = frac(i * 0.381f + 0.02f * wave(t, 0.4f, i * 0.2f))
        val y = frac(i * 0.27f + t * (0.13f + 0.05f * (i % 4)))
        rotate(t * 160f + i * 40f, Offset(x * size.width, y * size.height)) {
            drawRect(listOf(Color(0xFFE64980), Color(0xFF3A6EE8), Color(0xFF2A9D8F), Color(0xFFF77F00))[i % 4], Offset(x * size.width, y * size.height), Size(size.height * 0.035f, size.height * 0.022f))
        }
    }
    listOf(Kid.Ravi, Kid.Didi, Kid.Asha).forEachIndexed { i, kid ->
        val beat = wave(t, 1f, i * 0.33f)
        val up = 0.5f + 0.5f * wave(t, 1f, i * 0.33f + 0.25f)
        drawKid(
            kid,
            Pose(
                turn = 0.35f * beat, tilt = 11f * beat, lift = 0.14f * abs(beat), shut = blink(t, i), mouth = 0.5f + 0.4f * abs(beat), smile = 1f, brow = 1f, sway = 0.28f * beat,
                leftHand = Offset(-1.25f, lerp(0.7f, -1.5f, up)), rightHand = Offset(1.25f, lerp(-1.5f, 0.7f, up)),
            ),
            Offset(size.width * (0.2f + i * 0.3f), size.height * (0.66f - 0.03f * abs(beat))), size.height * if (kid.grownUp) 0.21f else 0.19f,
        )
    }
}

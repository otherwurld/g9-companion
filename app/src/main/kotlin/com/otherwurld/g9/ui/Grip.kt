package com.otherwurld.g9.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.otherwurld.g9.protocol.G9Config
import com.otherwurld.g9.protocol.RingEffect

/**
 * Where everything sits on one grip. Built once per size; [x] and [y] are fractions of the
 * grip's body measured from its OUTER edge, so the two sides share one set of numbers.
 */
class GripShape(val left: Boolean, val body: Rect) {
    private val w = body.width
    private val h = body.height
    fun at(x: Float, y: Float) = Offset(if (left) body.left + w * x else body.right - w * x, body.top + h * y)

    val stickR = w * 0.165f
    val capR = w * 0.068f
    val faceR = w * 0.082f
    val stick = if (left) at(0.44f, 0.20f) else at(0.50f, 0.475f)
    val cluster = if (left) at(0.50f, 0.475f) else at(0.44f, 0.20f)
    val upperSmall = at(0.85f, 0.085f)
    val lowerSmall = at(0.84f, 0.665f)
    val paddleSize = Size(w * 0.34f, h * 0.072f)
    val paddleHi = at(0.52f, 0.755f)
    val paddleLo = at(0.56f, 0.865f)

    val outline = Path().apply {
        val out = CornerRadius(w * 0.56f, w * 0.50f)
        val outLow = CornerRadius(w * 0.60f, w * 0.66f)
        val inner = CornerRadius(w * 0.05f)
        addRoundRect(
            if (left) RoundRect(body, out, inner, inner, outLow) else RoundRect(body, inner, out, outLow, inner),
        )
    }
    val bumper = shoulder(0.20f, 0.96f, -0.052f, 0.040f, 0.10f)
    val trigger = shoulder(0.30f, 0.86f, -0.150f, -0.064f, 0.16f)
    val light = Path().apply {
        val a = at(0.062f, 0.60f); val b = at(0.105f, 0.775f); val c = at(0.30f, 0.925f)
        moveTo(a.x, a.y); quadraticBezierTo(b.x, b.y, c.x, c.y)
    }

    private fun shoulder(x0: Float, x1: Float, y0: Float, y1: Float, slope: Float) = Path().apply {
        val p = listOf(at(x0 + slope, y0), at(x1, y0), at(x1, y1), at(x0, y1))
        val r = w * 0.035f
        // rounded corners by cutting each one with a quadratic
        for (i in p.indices) {
            val prev = p[(i + 3) % 4]; val cur = p[i]; val next = p[(i + 1) % 4]
            val a = cur + (prev - cur) * (r / (prev - cur).getDistance()).coerceAtMost(0.5f)
            val b = cur + (next - cur) * (r / (next - cur).getDistance()).coerceAtMost(0.5f)
            if (i == 0) moveTo(a.x, a.y) else lineTo(a.x, a.y)
            quadraticBezierTo(cur.x, cur.y, b.x, b.y)
        }
        close()
    }

    fun face(c: Ctl): Offset = cluster + (w * 0.158f).let { d ->
        when (c) { Ctl.Y -> Offset(0f, -d); Ctl.A -> Offset(0f, d); Ctl.X -> Offset(-d, 0f); else -> Offset(d, 0f) }
    }

    /** The point a label's line starts from. */
    fun anchor(c: Ctl): Offset = when (c) {
        Ctl.LT, Ctl.RT -> at(0.86f, -0.107f)
        Ctl.LB, Ctl.RB -> at(0.96f, -0.026f)
        Ctl.VIEW, Ctl.MENU -> upperSmall
        Ctl.LS, Ctl.RS -> stick
        Ctl.DPAD -> cluster
        Ctl.A, Ctl.B, Ctl.X, Ctl.Y -> face(c)
        Ctl.M, Ctl.HOME -> lowerSmall
        Ctl.L4, Ctl.R4 -> paddleHi
        Ctl.L5, Ctl.R5 -> paddleLo
    }

    /**
     * The line from a control to the inner edge of the grip. B sits behind X, so its line
     * goes through the gap between X and Y.
     */
    fun lead(c: Ctl): List<Offset> {
        val dir = if (left) 1f else -1f
        val a = anchor(c)
        val start = Offset(a.x + dir * rim(c), a.y)
        if (c != Ctl.B) return listOf(start)
        val d = w * 0.158f
        return listOf(start, cluster + Offset(-d * 0.02f, 0f), cluster + Offset(-d * 0.70f, -d * 0.74f))
    }

    /** How far from the anchor the control's edge is, so lines start at the rim and not the centre. */
    fun rim(c: Ctl): Float = when (c) {
        Ctl.LS, Ctl.RS -> stickR * 1.16f
        Ctl.DPAD -> w * 0.215f
        Ctl.A, Ctl.B, Ctl.X, Ctl.Y -> faceR
        Ctl.VIEW, Ctl.MENU, Ctl.M, Ctl.HOME -> capR
        Ctl.L4, Ctl.R4, Ctl.L5, Ctl.R5 -> paddleSize.width / 2
        else -> 0f
    }

    fun hit(p: Offset): Ctl? {
        val mine = Ctl.entries.filter { it.left == left }
        if (trigger.getBounds().inflate(w * 0.02f).contains(p)) return if (left) Ctl.LT else Ctl.RT
        if (bumper.getBounds().contains(p)) return if (left) Ctl.LB else Ctl.RB
        return mine.filter { it != Ctl.LT && it != Ctl.RT && it != Ctl.LB && it != Ctl.RB }
            .map { it to (anchor(it) - p).getDistance() / (rim(it) + w * 0.05f) }
            .filter { it.second <= 1f }.minByOrNull { it.second }?.first
    }
}

private val bodyTop = Color(0xFF2B3139)
private val bodyLow = Color(0xFF161A1F)
private val capTop = Color(0xFF3A424C)
private val capLow = Color(0xFF20262D)

/** [glow] gives how lit a control is, 0 to 1 (selected or pressed). */
fun DrawScope.drawGrip(
    g: GripShape, cfg: G9Config, live: LivePad, text: TextMeasurer, font: TextStyle, glow: (Ctl) -> Float,
) {
    val w = g.body.width
    val thin = Stroke(w * 0.006f)
    val ring = if (g.left) cfg.leftRing else cfg.rightRing
    val lit = ring.effect != RingEffect.OFF
    val lightCol = lightColor(ring.color)

    fun mix(c: Color, k: Float) = androidx.compose.ui.graphics.lerp(c, Ink.hot, k)
    fun fill(k: Float, top: Float, bottom: Float) =
        Brush.verticalGradient(listOf(mix(capTop, k), mix(capLow, k * 0.92f)), top, bottom)
    fun caption(s: String, at: Offset, size: Float, k: Float, base: Color = Ink.soft) {
        val t = text.measure(s, font.copy(fontSize = (size / density / fontScale).sp, color = androidx.compose.ui.graphics.lerp(base, Ink.onHot, k)))
        drawText(t, topLeft = at - Offset(t.size.width / 2f, t.size.height / 2f))
    }

    // light spilling from behind the grip, in the colour the controller is really showing
    if (lit) {
        val c = g.at(0.06f, 0.80f)
        drawCircle(Brush.radialGradient(listOf(lightCol.copy(alpha = 0.30f), Color.Transparent), c, w * 1.25f), w * 1.25f, c)
    }

    // trigger (sinks as it is pulled) and bumper sit behind the body
    val pull = if (g.left) live.lt else live.rt
    val trig = if (g.left) Ctl.LT else Ctl.RT
    val bump = if (g.left) Ctl.LB else Ctl.RB
    translate(top = pull * w * 0.05f) {
        val b = g.trigger.getBounds(); val k = maxOf(glow(trig), pull)
        drawPath(g.trigger, fill(k, b.top, b.bottom)); drawPath(g.trigger, Color.White.copy(alpha = 0.10f), style = thin)
        caption(trig.cap, b.center, w * 0.068f, k)
    }
    run {
        val b = g.bumper.getBounds(); val k = glow(bump)
        drawPath(g.bumper, fill(k, b.top, b.bottom)); drawPath(g.bumper, Color.White.copy(alpha = 0.10f), style = thin)
        caption(bump.cap, Offset(b.center.x, b.top + b.height * 0.30f), w * 0.068f, k)
    }

    // body
    drawPath(g.outline, Brush.verticalGradient(listOf(bodyTop, bodyLow), g.body.top, g.body.bottom))
    drawPath(g.outline, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)), g.body.top, g.body.bottom), style = thin)

    // light strip
    if (lit) {
        for ((width, a) in listOf(0.085f to 0.10f, 0.055f to 0.18f, 0.033f to 0.35f))
            drawPath(g.light, lightCol.copy(alpha = a), style = Stroke(w * width, cap = StrokeCap.Round))
    }
    drawPath(g.light, if (lit) lightCol else Color(0xFF0E1114), style = Stroke(w * 0.018f, cap = StrokeCap.Round))

    fun round(c: Ctl, o: Offset, r: Float) {
        val k = glow(c)
        drawCircle(Color.Black.copy(alpha = 0.45f), r * 1.14f, o)
        drawCircle(fill(k, o.y - r, o.y + r), r, o)
        drawCircle(Color.White.copy(alpha = 0.12f), r, o, style = thin)
    }

    // stick
    run {
        val c = if (g.left) Ctl.LS else Ctl.RS
        val k = glow(c); val r = g.stickR
        val push = Offset(if (g.left) live.lx else live.rx, if (g.left) live.ly else live.ry) * (r * 0.30f)
        drawCircle(Color(0xFF0A0C0F), r * 1.16f, g.stick)
        drawCircle(Color.White.copy(alpha = 0.10f), r * 1.16f, g.stick, style = thin)
        if (k > 0f) drawCircle(Ink.hot.copy(alpha = k), r * 1.16f, g.stick, style = Stroke(w * 0.014f))
        val o = g.stick + push
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF4A545F), Color(0xFF1B2026)), o.y - r, o.y + r), r * 0.90f, o)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF14181C), Color(0xFF2E363F)), o + Offset(0f, r * 0.25f), r * 0.95f), r * 0.68f, o)
        if (k > 0f) drawCircle(Ink.hot.copy(alpha = k * 0.35f), r * 0.68f, o)
    }

    if (g.left) {
        // D-pad
        val o = g.cluster; val arm = w * 0.165f; val half = w * 0.056f; val cr = CornerRadius(w * 0.022f)
        val k = glow(Ctl.DPAD)
        drawCircle(Color(0xFF0F1216), arm * 1.28f, o)
        drawCircle(Color.White.copy(alpha = 0.07f), arm * 1.28f, o, style = thin)
        val cross = Path().apply {
            op(
                Path().apply { addRoundRect(RoundRect(Rect(o.x - arm, o.y - half, o.x + arm, o.y + half), cr)) },
                Path().apply { addRoundRect(RoundRect(Rect(o.x - half, o.y - arm, o.x + half, o.y + arm), cr)) },
                androidx.compose.ui.graphics.PathOperation.Union,
            )
        }
        drawPath(cross, fill(k, o.y - arm, o.y + arm)); drawPath(cross, Color.White.copy(alpha = 0.12f), style = thin)
        fun arrow(dx: Float, dy: Float, on: Boolean) {
            val tip = o + Offset(dx, dy) * (arm * 0.80f); val s = w * 0.022f
            val base = o + Offset(dx, dy) * (arm * 0.80f - s * 1.3f); val n = Offset(-dy, dx) * s
            val p = Path().apply { moveTo(tip.x, tip.y); lineTo((base + n).x, (base + n).y); lineTo((base - n).x, (base - n).y); close() }
            drawPath(p, if (on) Ink.hot else androidx.compose.ui.graphics.lerp(Ink.faint, Ink.onHot, k))
        }
        arrow(0f, -1f, live.dy < -0.5f); arrow(0f, 1f, live.dy > 0.5f); arrow(-1f, 0f, live.dx < -0.5f); arrow(1f, 0f, live.dx > 0.5f)
    } else {
        for (c in listOf(Ctl.Y, Ctl.X, Ctl.B, Ctl.A)) {
            val o = g.face(c); round(c, o, g.faceR); caption(c.cap, o, w * 0.088f, glow(c), Ink.text)
        }
    }

    // small buttons: View or Menu, and M or Home
    run {
        val c = if (g.left) Ctl.VIEW else Ctl.MENU; val o = g.upperSmall; val k = glow(c); round(c, o, g.capR)
        val ink = androidx.compose.ui.graphics.lerp(Ink.soft, Ink.onHot, k); val s = g.capR * 0.42f; val st = Stroke(w * 0.011f, join = StrokeJoin.Round)
        if (g.left) {
            drawRect(ink, o + Offset(-s, -s), Size(s * 1.35f, s * 1.35f), style = st)
            drawRect(ink, o + Offset(-s * 0.35f, -s * 0.35f), Size(s * 1.35f, s * 1.35f), style = st)
        } else for (i in -1..1) drawLine(ink, o + Offset(-s, i * s * 0.75f), o + Offset(s, i * s * 0.75f), w * 0.011f, StrokeCap.Round)
    }
    run {
        val c = if (g.left) Ctl.M else Ctl.HOME; val o = g.lowerSmall; val k = glow(c); round(c, o, g.capR)
        if (g.left) caption("M", o, w * 0.070f, k) else {
            val home = lightColor(cfg.homeLight)
            drawCircle(androidx.compose.ui.graphics.lerp(home, Ink.onHot, k), g.capR * 0.42f, o, style = Stroke(w * 0.013f))
        }
    }

    // back buttons, seen through the grip
    for ((c, o) in listOf((if (g.left) Ctl.L4 else Ctl.R4) to g.paddleHi, (if (g.left) Ctl.L5 else Ctl.R5) to g.paddleLo)) {
        val k = glow(c); val tl = o - Offset(g.paddleSize.width / 2, g.paddleSize.height / 2); val cr = CornerRadius(g.paddleSize.height * 0.42f)
        drawRoundRect(mix(Color(0xFF0F1317), k).copy(alpha = 0.55f + 0.45f * k), tl, g.paddleSize, cr)
        drawRoundRect(
            mix(Ink.soft, k), tl, g.paddleSize, cr,
            style = Stroke(w * 0.008f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.026f, w * 0.020f))),
        )
        caption(c.cap, o, w * 0.072f, k, Ink.text)
    }
}

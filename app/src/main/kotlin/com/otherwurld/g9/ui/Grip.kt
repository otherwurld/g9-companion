package com.otherwurld.g9.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.otherwurld.g9.protocol.G9Config
import com.otherwurld.g9.protocol.RingEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The grip's height for a width of 1, measured from a photo of the controller. */
const val GRIP_RATIO = 1.90f
/** How far the shoulder buttons stand above the body, as a share of its height. */
const val SHOULDER = 0.16f

/** A closed path through [p] with each corner rounded by [r]. */
private fun rounded(p: List<Offset>, r: Float) = Path().apply {
    for (i in p.indices) {
        val prev = p[(i + p.size - 1) % p.size]; val cur = p[i]; val next = p[(i + 1) % p.size]
        val a = cur + (prev - cur) * (r / (prev - cur).getDistance()).coerceAtMost(0.5f)
        val b = cur + (next - cur) * (r / (next - cur).getDistance()).coerceAtMost(0.5f)
        if (i == 0) moveTo(a.x, a.y) else lineTo(a.x, a.y)
        quadraticBezierTo(cur.x, cur.y, b.x, b.y)
    }
    close()
}

/**
 * Where everything sits on one grip, measured from photos of the front and the back of the G9.
 * Positions are shares of the grip's box counted from its OUTER edge. The back is drawn as if you
 * could see through the controller, so what your left hand holds stays on the left.
 */
class GripShape(val left: Boolean, val body: Rect, val back: Boolean) {
    val w = body.width
    val h = body.height
    fun at(x: Float, y: Float) = Offset(if (left) body.left + w * x else body.right - w * x, body.top + h * y)
    private fun all(vararg v: Float) = v.toList().chunked(2).map { (x, y) -> at(x, y) }

    val inner = if (left) body.right else body.left
    val dir = if (left) 1f else -1f

    val stickR = w * 0.178f
    val capR = w * 0.054f
    val homeR = w * 0.060f
    val faceR = w * 0.076f
    val faceD = w * 0.148f
    val stick = if (left) at(0.332f, 0.206f) else at(0.618f, 0.381f)
    val cluster = if (left) at(0.589f, 0.385f) else at(0.382f, 0.218f)
    val upperSmall = at(0.682f, 0.105f)
    val lowerSmall = if (left) at(0.682f, 0.593f) else at(0.664f, 0.580f)
    val paddleHi = rounded(all(0.50f, 0.325f, 0.70f, 0.405f, 0.70f, 0.520f, 0.50f, 0.435f), w * 0.03f)
    val paddleLo = rounded(all(0.50f, 0.485f, 0.70f, 0.570f, 0.70f, 0.685f, 0.50f, 0.595f), w * 0.03f)
    val backBumper = rounded(all(0.13f, 0.130f, 0.19f, 0.072f, 0.34f, 0.036f, 0.69f, 0.006f, 0.69f, 0.052f, 0.31f, 0.090f), w * 0.02f)
    val backTrigger = rounded(all(0.125f, 0.142f, 0.31f, 0.100f, 0.69f, 0.062f, 0.69f, 0.105f, 0.61f, 0.128f, 0.28f, 0.184f), w * 0.02f)
    val seam = at(0.826f, 0f).x

    /** The front plate, inside the darker moulded grip. */
    val plate = rounded(all(1.20f, 0f, 0.80f, 0f, 0.20f, 0.066f, 0.125f, 0.14f, 0.175f, 0.47f, 0.285f, 0.70f, 0.53f, 0.872f, 0.80f, 0.938f, 1.20f, 0.938f), w * 0.06f)
    val bumper = rounded(all(0.055f, 0.14f, 0.12f, 0.010f, 0.25f, -0.048f, 0.86f, -0.078f, 0.86f, 0.03f, 0.25f, 0.12f), w * 0.045f)
    val trigger = rounded(all(0.16f, -0.060f, 0.30f, -0.130f, 0.78f, -0.158f, 0.78f, -0.090f, 0.30f, -0.064f), w * 0.045f)
    val slot = RoundRect(Rect(at(0.818f, 0.212f), 0f).let { Rect(it.left - w * 0.019f, it.top - h * 0.072f, it.left + w * 0.019f, it.top + h * 0.072f) }, CornerRadius(w * 0.019f))
    val rail = rounded(all(1f, 0.395f, 0.86f, 0.475f, 0.86f, 0.690f, 1f, 0.775f), w * 0.01f)
    val light = Path().apply {
        val a = at(0.250f, 0.469f); val b = at(0.350f, 0.686f); val c = at(0.606f, 0.846f)
        val p = b + (a - b) * 0.10f; val q = b + (c - b) * 0.10f
        moveTo(a.x, a.y); lineTo(p.x, p.y); quadraticBezierTo(b.x, b.y, q.x, q.y); lineTo(c.x, c.y)
    }

    fun face(c: Ctl): Offset = cluster + when (c) {
        Ctl.Y -> Offset(0f, -faceD); Ctl.A -> Offset(0f, faceD); Ctl.X -> Offset(-faceD, 0f); else -> Offset(faceD, 0f)
    }

    /** The point a label's line starts from. */
    fun anchor(c: Ctl): Offset = if (back) when (c) {
        Ctl.LB, Ctl.RB -> at(0.69f, 0.029f)
        Ctl.LT, Ctl.RT -> at(0.69f, 0.083f)
        Ctl.L4, Ctl.R4 -> at(0.70f, 0.462f)
        else -> at(0.70f, 0.628f)
    } else when (c) {
        Ctl.LT, Ctl.RT -> at(0.78f, -0.124f)
        Ctl.LB, Ctl.RB -> at(0.86f, -0.040f)
        Ctl.VIEW, Ctl.MENU -> upperSmall
        Ctl.LS, Ctl.RS -> stick
        Ctl.DPAD -> cluster
        Ctl.A, Ctl.B, Ctl.X, Ctl.Y -> face(c)
        else -> lowerSmall
    }

    /** B sits behind X, so its line goes through the gap between X and Y. */
    fun lead(c: Ctl): List<Offset> {
        val start = anchor(c) + Offset(dir * rim(c), 0f)
        return if (c != Ctl.B) listOf(start)
        else listOf(start, cluster, cluster + Offset(-faceD * 0.72f, -faceD * 0.74f))
    }

    /** How far from the anchor the control's edge is, so lines start at the rim and not the centre. */
    fun rim(c: Ctl): Float = when (c) {
        Ctl.LS, Ctl.RS -> stickR
        Ctl.DPAD -> w * 0.190f
        Ctl.A, Ctl.B, Ctl.X, Ctl.Y -> faceR
        Ctl.VIEW, Ctl.MENU, Ctl.M -> capR
        Ctl.HOME -> homeR * 1.15f
        else -> 0f
    }

    fun hit(p: Offset): Ctl? {
        if (back) return listOf(
            backBumper to (if (left) Ctl.LB else Ctl.RB), backTrigger to (if (left) Ctl.LT else Ctl.RT),
            paddleHi to (if (left) Ctl.L4 else Ctl.R4), paddleLo to (if (left) Ctl.L5 else Ctl.R5),
        ).map { (path, c) -> c to path.getBounds() }.filter { it.second.inflate(w * 0.03f).contains(p) }
            .minByOrNull { (it.second.center - p).getDistance() }?.first
        if (p.y < at(0f, 0.055f).y) {
            if (trigger.getBounds().inflate(w * 0.03f).contains(p) && p.y < at(0f, -0.080f).y) return if (left) Ctl.LT else Ctl.RT
            if (bumper.getBounds().contains(p)) return if (left) Ctl.LB else Ctl.RB
        }
        return Ctl.entries.filter { it.left == left && it.back == null && it !in shoulders }
            .map { it to (anchor(it) - p).getDistance() / (rim(it) + w * 0.06f) }
            .filter { it.second <= 1f }.minByOrNull { it.second }?.first
    }
}

val shoulders = setOf(Ctl.LT, Ctl.LB, Ctl.RT, Ctl.RB)

/** The colours of one finish of the controller. */
class Skin(val plateHi: Color, val plate: Color, val plateLow: Color, val grip: Color, val gripLow: Color, val line: Color, val edge: Float, val dish: List<Color>, val rail: Color)

fun skinOf(f: Finish) = when (f) {
    Finish.SILVER -> Skin(Color(0xFFDCDDE1), Color(0xFFC3C5CB), Color(0xFFB0B3BC), Color(0xFF9A9DAB), Color(0xFF6E7180), Color(0xFF3B3F48), 0.10f, listOf(Color(0xFF8F929B), Color(0xFFECEDEF)), Color(0xFF55585F))
    Finish.DARK_SILVER -> Skin(Color(0xFF9DA1A9), Color(0xFF858992), Color(0xFF737781), Color(0xFF666A75), Color(0xFF444853), Color(0xFF15171B), 0.14f, listOf(Color(0xFF555962), Color(0xFFB4B7BD)), Color(0xFF3A3D44))
    Finish.BLACK -> Skin(Color(0xFF454950), Color(0xFF33363C), Color(0xFF26292E), Color(0xFF2A2D32), Color(0xFF191B1F), Color(0xFF9AA2AD), 0.20f, listOf(Color(0xFF1B1D21), Color(0xFF5A5F67)), Color(0xFF1C1E22))
}

private val black = Color(0xFF15171A)
private val blackHi = Color(0xFF34383D)
private val print = Color(0xFFB9BDC4)

private fun outline(l: GripShape, r: GripShape): Path {
    fun side(g: GripShape, pts: List<Pair<Float, Float>>) = pts.map { (x, y) -> g.at(x, y) }
    val down = listOf(0.80f to 0f, 0.20f to 0.066f, 0.115f to 0.125f, 0.07f to 0.40f, 0.0f to 0.70f, 0.012f to 0.845f, 0.155f to 0.968f, 0.42f to 0.996f, 0.82f to 1f)
    return rounded(side(l, down) + side(r, down.reversed()), l.w * 0.13f)
}

/** The one-piece frame: both grips, and the lips above and below the tablet that join them. */
fun DrawScope.drawFrame(l: GripShape, r: GripShape, screen: Rect, skin: Skin) {
    val w = l.w; val b = Rect(l.body.left, l.body.top, r.body.right, r.body.bottom)
    val outline = outline(l, r)
    drawPath(outline, Brush.verticalGradient(0f to skin.grip, 0.55f to skin.grip, 1f to skin.gripLow, startY = b.top, endY = b.bottom))
    drawPath(outline, Brush.horizontalGradient(0f to Color.White.copy(alpha = 0.16f), 0.05f to Color.Transparent, 0.95f to Color.Transparent, 1f to Color.White.copy(alpha = 0.16f), startX = b.left, endX = b.right))
    drawPath(outline, Color.White.copy(alpha = skin.edge), style = Stroke(w * 0.006f))
    val face = Brush.verticalGradient(0f to skin.plateHi, 0.10f to skin.plate, 1f to skin.plateLow, startY = b.top, endY = b.bottom)
    for (g in listOf(l, r)) {
        val c = g.at(0.10f, 0.66f)
        clipRect(left = if (g.left) b.left else g.inner, right = if (g.left) g.inner else b.right) {
            drawPath(outline, Brush.radialGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), c, w * 0.34f))
            drawPath(g.plate, Color.Black.copy(alpha = 0.10f), style = Stroke(w * 0.050f))
            drawPath(g.plate, Color.Black.copy(alpha = 0.16f), style = Stroke(w * 0.022f))
        }
    }
    drawPath(l.plate, face); drawPath(r.plate, face)
    for (g in listOf(l, r)) clipRect(left = if (g.left) b.left else g.inner, right = if (g.left) g.inner else b.right) {
        drawPath(g.plate, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.50f), Color.White.copy(alpha = 0.10f)), b.top, b.bottom), style = Stroke(w * 0.007f))
    }
    drawRect(face, Offset(l.inner, b.top), Size(r.inner - l.inner, b.height * 0.938f))
    // the same lit and shaded edges, carried across the lips above and below the tablet
    val span = r.inner - l.inner; val low = b.top + b.height * 0.938f
    drawRect(Color.White.copy(alpha = 0.50f), Offset(l.inner, b.top), Size(span, w * 0.0035f))
    drawRect(Color.White.copy(alpha = 0.12f), Offset(l.inner, low - w * 0.0035f), Size(span, w * 0.007f))
    drawRect(Color.Black.copy(alpha = 0.10f), Offset(l.inner, low), Size(span, w * 0.025f))
    drawRect(Color.Black.copy(alpha = 0.16f), Offset(l.inner, low), Size(span, w * 0.011f))
    drawPath(l.rail, skin.rail); drawPath(r.rail, skin.line.copy(alpha = 0.30f), style = Stroke(w * 0.004f))
    for (g in listOf(l, r)) drawRoundRect(Color(0xFF17191C), g.slot.let { Offset(it.left, it.top) }, Size(g.slot.width, g.slot.height), CornerRadius(w * 0.019f))
    // USB port and headphone jack in the bottom lip
    drawRoundRect(black, Offset(b.center.x - w * 0.09f, b.top + b.height * 0.963f), Size(w * 0.18f, b.height * 0.022f), CornerRadius(w * 0.03f))
    drawOval(black, r.at(0.73f, 0.962f) - Offset(w * 0.03f, 0f), Size(w * 0.06f, b.height * 0.018f))
    // the tablet
    val cr = CornerRadius(w * 0.035f)
    drawRoundRect(Color(0xFF3F4249), screen.topLeft - Offset(w * 0.012f, w * 0.012f), Size(screen.width + w * 0.024f, screen.height + w * 0.024f), cr)
    drawRoundRect(Ink.page, screen.topLeft, screen.size, cr)
}

/** The back: moulded grips with the shoulder and back buttons, either side of the tablet's cover. */
fun DrawScope.drawBack(l: GripShape, r: GripShape, live: LivePad, skin: Skin, text: TextMeasurer, font: TextStyle, glow: (Ctl) -> Float) {
    val w = l.w; val b = Rect(l.body.left, l.body.top, r.body.right, r.body.bottom)
    val outline = outline(l, r)
    drawPath(outline, Brush.verticalGradient(0f to skin.plate, 0.5f to skin.grip, 1f to skin.gripLow, startY = b.top, endY = b.bottom))
    for (g in listOf(l, r)) {
        // the swell of the palm grip, lit from above
        val c = g.at(0.24f, 0.60f)
        // Each side is clipped to itself: past its end a gradient keeps its last colour.
        clipRect(left = if (g.left) b.left else g.seam, right = if (g.left) g.seam else b.right) {
            drawPath(outline, Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), c, w * 0.42f))
            val near = g.at(0.45f, 0f).x
            val shade = listOf(Color.Transparent, Color.Black.copy(alpha = 0.36f))
            drawPath(outline, Brush.horizontalGradient(if (g.left) shade else shade.reversed(), startX = minOf(near, g.seam), endX = maxOf(near, g.seam)))
        }
    }
    drawRect(Color(0xFF14171B), Offset(l.seam, b.top), Size(r.seam - l.seam, b.height))
    drawRect(Color.White.copy(alpha = 0.10f), Offset(l.seam, b.top), Size(r.seam - l.seam, b.height), style = Stroke(w * 0.005f))
    drawPath(outline, Color.White.copy(alpha = skin.edge), style = Stroke(w * 0.006f))
    for (g in listOf(l, r)) {
        for ((x, y) in listOf(0.16f to 0.256f, 0.105f to 0.560f, 0.235f to 0.865f, 0.765f to 0.160f, 0.765f to 0.866f)) drawCircle(Color(0xFF0B0C0E), w * 0.024f, g.at(x, y))
        fun part(c: Ctl, path: Path, k: Float, label: Offset, size: Float) {
            val q = path.getBounds()
            drawPath(path, Color.Black.copy(alpha = 0.55f), style = Stroke(w * 0.020f, join = StrokeJoin.Round))
            drawPath(path, Brush.verticalGradient(listOf(lerp(Color(0xFF454A52), Ink.hot, k), lerp(Color(0xFF202328), Ink.hot, k)), q.top, q.bottom))
            drawPath(path, Color.White.copy(alpha = 0.16f), style = Stroke(w * 0.005f))
            caption(text, font, c.cap, label, size, lerp(Color(0xFFE2E5E9), Ink.onHot, k))
        }
        val lt = if (g.left) Ctl.LT else Ctl.RT; val lb = if (g.left) Ctl.LB else Ctl.RB
        part(lt, g.backTrigger, maxOf(glow(lt), if (g.left) live.lt else live.rt), g.at(0.47f, 0.115f), w * 0.052f)
        part(lb, g.backBumper, glow(lb), g.at(0.47f, 0.048f), w * 0.052f)
        val hi = if (g.left) Ctl.L4 else Ctl.R4; val lo = if (g.left) Ctl.L5 else Ctl.R5
        part(hi, g.paddleHi, glow(hi), g.at(0.60f, 0.421f), w * 0.078f)
        part(lo, g.paddleLo, glow(lo), g.at(0.60f, 0.584f), w * 0.078f)
    }
}

/** The shoulder buttons stand behind the frame, so they are drawn before it. */
fun DrawScope.drawShoulders(g: GripShape, live: LivePad, text: TextMeasurer, font: TextStyle, glow: (Ctl) -> Float) {
    val w = g.w; val pull = if (g.left) live.lt else live.rt
    fun one(c: Ctl, path: Path, label: Offset, k: Float) {
        val b = path.getBounds()
        drawPath(path, Brush.verticalGradient(listOf(lerp(Color(0xFF454A55), Ink.hot, k), lerp(Color(0xFF1C1F25), Ink.hot, k * 0.92f)), b.top, b.bottom))
        drawPath(path, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.20f), 0.35f to Color.Transparent, 0.8f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f), startY = b.top, endY = b.bottom))
        drawPath(path, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f)), b.top, b.bottom), style = Stroke(w * 0.007f))
        caption(text, font, c.cap, label, w * 0.062f, lerp(print, Ink.onHot, k))
    }
    translate(top = pull * w * 0.05f) { one(if (g.left) Ctl.LT else Ctl.RT, g.trigger, g.at(0.55f, -0.106f), maxOf(glow(if (g.left) Ctl.LT else Ctl.RT), pull)) }
    one(if (g.left) Ctl.LB else Ctl.RB, g.bumper, g.at(0.56f, -0.016f), glow(if (g.left) Ctl.LB else Ctl.RB))
}

private fun DrawScope.caption(m: TextMeasurer, font: TextStyle, s: String, at: Offset, size: Float, color: Color) {
    val t = m.measure(s, font.copy(fontSize = (size / density / fontScale).sp, color = color))
    drawText(t, topLeft = at - Offset(t.size.width / 2f, t.size.height / 2f))
}

/** [glow] gives how lit a control is, 0 to 1 (selected or pressed). */
fun DrawScope.drawControls(g: GripShape, skin: Skin, cfg: G9Config, live: LivePad, text: TextMeasurer, font: TextStyle, glow: (Ctl) -> Float) {
    val w = g.w
    val ring = if (g.left) cfg.leftRing else cfg.rightRing
    fun fill(k: Float, top: Float, bottom: Float) = Brush.verticalGradient(listOf(lerp(blackHi, Ink.hot, k), lerp(black, Ink.hot, k)), top, bottom)
    fun shadow(r: Float, o: Offset) = drawCircle(
        Brush.radialGradient(0f to Color.Black.copy(alpha = 0.42f), 0.72f to Color.Black.copy(alpha = 0.34f), 1f to Color.Transparent, center = o + Offset(0f, r * 0.16f), radius = r * 1.32f), r * 1.32f, o + Offset(0f, r * 0.16f),
    )
    /** A button with a side wall and a domed top. Returns the middle of the top, which sinks when pressed. */
    fun round(c: Ctl, o: Offset, r: Float): Offset {
        val k = glow(c); val lift = if (live.down[c] == true) r * 0.02f else r * 0.13f
        shadow(r, o + Offset(0f, r * 0.08f))
        drawCircle(lerp(Color(0xFF08090A), Color(0xFF8A3A12), k), r, o + Offset(0f, r * 0.06f))
        val top = o - Offset(0f, lift - r * 0.06f); val rt = r * 0.95f
        drawCircle(fill(k, top.y - rt, top.y + rt), rt, top)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.20f), Color.Transparent), top - Offset(rt * 0.25f, rt * 0.55f), rt * 1.05f), rt, top)
        drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.Transparent), top.y - rt, top.y), rt * 0.97f, top, style = Stroke(w * 0.006f))
        return top
    }

    // light strip, set into a dark groove
    run {
        drawPath(g.light, Color(0xFF2A2D33), style = Stroke(w * 0.027f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (ring.effect != RingEffect.OFF) {
            val b = g.light.getBounds()
            val brush = if (ring.effect.usesLevel) Brush.verticalGradient(listOf(Color(0xFFFFE23D), Color(0xFF86F59A), Color(0xFF35DDF5)), b.top, b.bottom)
            else SolidColor(lightColor(ring.color))
            drawPath(g.light, brush, alpha = 0.22f, style = Stroke(w * 0.060f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(g.light, brush, style = Stroke(w * 0.016f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    // stick
    run {
        val c = if (g.left) Ctl.LS else Ctl.RS
        val k = glow(c); val r = g.stickR
        val o = g.stick
        val push = Offset(if (g.left) live.lx else live.rx, if (g.left) live.ly else live.ry)
        val tilt = push / push.getDistance().coerceAtLeast(1f)
        // the metal collar, standing proud of the plate
        drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.45f), 0.75f to Color.Black.copy(alpha = 0.34f), 1f to Color.Transparent, center = o + Offset(0f, r * 0.22f), radius = r * 1.28f), r * 1.28f, o + Offset(0f, r * 0.22f))
        drawCircle(Brush.verticalGradient(skin.dish.reversed(), o.y - r, o.y + r), r, o)
        drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent, Color.White.copy(alpha = 0.18f)), o.y - r, o.y + r), r * 0.975f, o, style = Stroke(r * 0.035f))
        drawCircle(Brush.verticalGradient(skin.dish, o.y - r, o.y + r), r * 0.88f, o)
        if (k > 0f) drawCircle(Ink.hot.copy(alpha = k), r * 0.94f, o, style = Stroke(r * 0.12f))
        // the well
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF020203), Color(0xFF1B1E23)), o.y - r * 0.8f, o.y + r * 0.8f), r * 0.80f, o)
        // the stem: a dome that leans half as far as the cap above it
        val stem = o + Offset(0f, -r * 0.06f) + tilt * (r * 0.14f)
        drawCircle(Color.Black.copy(alpha = 0.5f), r * 0.66f, stem + Offset(0f, r * 0.08f))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF1A1C20), Color(0xFF7B7F87)), stem.y - r * 0.2f, stem.y + r * 0.62f), r * 0.60f, stem)
        // the cap, high above the plate: a thick knurled tyre around a hollow top
        val cap = o + Offset(0f, -r * 0.27f) + tilt * (r * 0.30f)
        drawCircle(Brush.radialGradient(0.70f to Color.Black.copy(alpha = 0.65f), 1f to Color.Transparent, center = cap + Offset(0f, r * 0.14f), radius = r * 0.80f), r * 0.80f, cap + Offset(0f, r * 0.14f))
        drawCircle(Color(0xFF060708), r * 0.69f, cap + Offset(0f, r * 0.05f))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF3B3F45), Color(0xFF121417)), cap.y - r * 0.69f, cap.y + r * 0.69f), r * 0.69f, cap)
        for (i in 0 until 56) {
            val a = i * 2 * PI.toFloat() / 56; val d = Offset(cos(a), sin(a))
            val lit = 0.10f + 0.24f * ((1f - d.y) / 2)
            drawLine(Color.Black.copy(alpha = 0.75f), cap + d * (r * 0.52f), cap + d * (r * 0.68f), r * 0.030f)
            val e = Offset(-d.y, d.x) * (r * 0.026f)
            drawLine(Color.White.copy(alpha = lit), cap + d * (r * 0.54f) + e, cap + d * (r * 0.67f) + e, r * 0.014f)
        }
        drawCircle(Color(0xFF08090A), r * 0.51f, cap)
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF0E1013), Color(0xFF363A41)), cap.y - r * 0.48f, cap.y + r * 0.48f), r * 0.48f, cap)
        drawCircle(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.26f)), cap.y, cap.y + r * 0.48f), r * 0.47f, cap, style = Stroke(r * 0.02f))
        if (k > 0f) drawCircle(Ink.hot.copy(alpha = k * 0.35f), r * 0.48f, cap)
    }

    if (g.left) {
        // D-pad
        val o = g.cluster; val arm = w * 0.184f; val half = w * 0.066f; val cr = CornerRadius(w * 0.022f)
        val k = glow(Ctl.DPAD)
        fun cross(at: Offset, a: Float, hf: Float) = Path().apply {
            op(
                Path().apply { addRoundRect(RoundRect(Rect(at.x - a, at.y - hf, at.x + a, at.y + hf), cr)) },
                Path().apply { addRoundRect(RoundRect(Rect(at.x - hf, at.y - a, at.x + hf, at.y + a), cr)) },
                PathOperation.Union,
            )
        }
        // a raised cross: shadow on the plate, side wall, then the top, hollowed in the middle
        drawPath(cross(o + Offset(0f, w * 0.040f), arm * 1.03f, half * 1.06f), Color.Black.copy(alpha = 0.16f))
        drawPath(cross(o + Offset(0f, w * 0.026f), arm * 1.02f, half * 1.04f), Color.Black.copy(alpha = 0.28f))
        drawPath(cross(o + Offset(0f, w * 0.010f), arm, half), lerp(Color(0xFF060708), Color(0xFF8A3A12), k))
        // leans towards the pressed direction
        val t = o + Offset(live.dx, live.dy) * (w * 0.008f) - Offset(0f, w * 0.006f)
        val face = cross(t, arm * 0.955f, half * 0.89f)
        drawPath(face, fill(k, t.y - arm, t.y + arm))
        drawPath(face, Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent), t, arm * 0.62f))
        drawPath(face, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.06f)), t.y - arm, t.y + arm), style = Stroke(w * 0.005f))
        for ((dx, dy, on) in listOf(Triple(0f, -1f, live.dy < -0.5f), Triple(0f, 1f, live.dy > 0.5f), Triple(-1f, 0f, live.dx < -0.5f), Triple(1f, 0f, live.dx > 0.5f))) {
            if (on) drawCircle(Ink.hot, half * 0.55f, o + Offset(dx, dy) * (arm * 0.68f))
        }
    } else for (c in listOf(Ctl.Y, Ctl.X, Ctl.B, Ctl.A)) {
        val o = round(c, g.face(c), g.faceR); caption(text, font, c.cap, o, w * 0.092f, lerp(print, Ink.onHot, glow(c)))
    }

    // small buttons: View or Menu, and M or Home
    run {
        val c = if (g.left) Ctl.VIEW else Ctl.MENU; val o = round(c, g.upperSmall, g.capR)
        val ink = lerp(print, Ink.onHot, glow(c)); val s = g.capR * 0.42f; val line = w * 0.008f
        if (g.left) {
            drawRect(ink, o + Offset(-s, -s), Size(s * 1.35f, s * 1.35f), style = Stroke(line, join = StrokeJoin.Round))
            drawRect(ink, o + Offset(-s * 0.35f, -s * 0.35f), Size(s * 1.35f, s * 1.35f), style = Stroke(line, join = StrokeJoin.Round))
        } else for (i in -1..1) drawLine(ink, o + Offset(-s, i * s * 0.75f), o + Offset(s, i * s * 0.75f), line, StrokeCap.Round)
    }
    if (g.left) { val o = round(Ctl.M, g.lowerSmall, g.capR); caption(text, font, "M", o, w * 0.058f, lerp(print, Ink.onHot, glow(Ctl.M))) }
    else {
        val o = g.lowerSmall; val r = g.homeR; val k = glow(Ctl.HOME); val lit = lightColor(cfg.homeLight)
        drawCircle(lit.copy(alpha = 0.35f), r * 1.35f, o)
        drawCircle(lit, r * 1.15f, o)
        drawCircle(lerp(black, Ink.hot, k), r * 0.92f, o)
        // three arcs, like the mark on the real button
        for (i in 0..2) drawArc(lerp(print, Ink.onHot, k), -75f + i * 120f, 90f, false, o - Offset(r * 0.5f, r * 0.5f), Size(r, r), style = Stroke(r * 0.16f))
    }
}

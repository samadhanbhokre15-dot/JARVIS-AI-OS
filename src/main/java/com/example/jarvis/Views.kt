package com.example.jarvis

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

const val CYAN = 0xFF4FD8FF.toInt()

class GridBg(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F3A4F.toInt() }
    override fun onDraw(c: Canvas) {
        val step = 24f * resources.displayMetrics.density
        var y = step / 2
        while (y < height) {
            var x = step / 2
            while (x < width) {
                c.drawCircle(x, y, 1.6f, p)
                x += step
            }
            y += step
        }
    }
}

class CoreView(ctx: Context) : View(ctx) {
    var listening = false
        set(v) { field = v; invalidate() }
    private var phase = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val oval = RectF()
    private val dotted = DashPathEffect(floatArrayOf(2f, 9f), 0f)
    private val orbits = arrayOf(
        floatArrayOf(1.55f, 0.46f, -18f, 1f),
        floatArrayOf(1.40f, 0.66f, 22f, -1f),
        floatArrayOf(1.50f, 0.20f, 0f, 2f)
    )
    private val dots = java.util.Random(7).let { rnd ->
        List(18) { floatArrayOf((rnd.nextFloat() - 0.5f) * 2.4f, rnd.nextFloat() * 6.2832f) }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 24000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun node(c: Canvas, x: Float, y: Float, big: Boolean) {
        fillP.color = 0xFFEAFBFF.toInt()
        fillP.setShadowLayer(16f, 0f, 0f, CYAN)
        c.drawCircle(x, y, if (big) 6f else 4f, fillP)
        fillP.clearShadowLayer()
    }

    private fun drawNodes(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, front: Boolean) {
        for (i in orbits.indices) {
            val o = orbits[i]
            c.save()
            c.rotate(o[2], cx, cy)
            for (j in 0..1) {
                val a = t * o[3] + j * 3.1415927f + i
                if ((sin(a) > 0f) == front) {
                    node(c, cx + r * o[0] * cos(a), cy + r * o[1] * sin(a), j == 0)
                }
            }
            c.restore()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.46f
        val r = minOf(w, h * 0.9f) * 0.30f
        val t = phase * 6.2831855f
        val pulse = if (listening) 0.5f + 0.5f * sin(t * 24f) else 0f

        line.pathEffect = dotted
        line.strokeCap = Paint.Cap.ROUND
        line.strokeWidth = 3f
        line.color = 0x994FD8FF.toInt()
        line.clearShadowLayer()
        for (i in 0..2) {
            val rx = r * (1.3f - i * 0.25f)
            val cyp = cy + r * 0.98f
            oval.set(cx - rx, cyp - rx * 0.12f, cx + rx, cyp + rx * 0.12f)
            c.drawOval(oval, line)
        }
        line.pathEffect = null

        for (o in orbits) {
            c.save()
            c.rotate(o[2], cx, cy)
            line.color = 0x8035A0C8.toInt()
            line.strokeWidth = 1.5f
            oval.set(cx - r * o[0], cy - r * o[1], cx + r * o[0], cy + r * o[1])
            c.drawOval(oval, line)
            c.restore()
        }
        drawNodes(c, cx, cy, r, t, false)

        fillP.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.3f, r * 1.4f,
            intArrayOf(if (listening) 0xFF11607D.toInt() else 0xFF0B3A52.toInt(), 0xFF04121C.toInt()),
            null, Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, fillP)
        fillP.shader = null

        line.strokeWidth = 1.2f
        for (k in -2..2) {
            val off = k * r * 0.36f
            val rx = sqrt(r * r - off * off)
            line.color = 0x594FD8FF.toInt()
            oval.set(cx - rx, cy + off - rx * 0.22f, cx + rx, cy + off + rx * 0.22f)
            c.drawOval(oval, line)
        }
        for (k in 0..5) {
            val a = t + k * 0.5235988f
            val cs = abs(cos(a))
            line.color = CYAN
            line.alpha = (50 + 90 * cs).toInt()
            oval.set(cx - r * cs, cy - r, cx + r * cs, cy + r)
            c.drawOval(oval, line)
        }

        fillP.color = 0xFFBFF6FF.toInt()
        for (d in dots) {
            val lat = d[0]
            val lon = d[1] + t
            val z = cos(lon) * cos(lat)
            if (z > 0f) {
                c.drawCircle(cx + r * cos(lat) * sin(lon), cy + r * sin(lat), 1.5f + 2f * z, fillP)
            }
        }

        line.color = CYAN
        line.strokeWidth = 3f
        line.setShadowLayer(20f + 14f * pulse, 0f, 0f, CYAN)
        c.drawCircle(cx, cy, r, line)
        line.clearShadowLayer()
        if (listening) {
            line.color = 0x884FD8FF.toInt()
            line.strokeWidth = 2f
            c.drawCircle(cx, cy, r * (1.06f + 0.08f * pulse), line)
        }

        txt.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        txt.textSize = r * 0.34f
        txt.letterSpacing = 0.22f
        txt.color = 0xFF4FE8FF.toInt()
        txt.setShadowLayer(18f, 0f, 0f, CYAN)
        c.drawText("JARVIS", cx + txt.textSize * 0.11f, cy + txt.textSize * 0.12f, txt)
        txt.clearShadowLayer()
        txt.typeface = Typeface.DEFAULT
        txt.textSize = r * 0.12f
        txt.letterSpacing = 0.5f
        txt.color = 0xFF9DEBFF.toInt()
        c.drawText("AI CORE", cx + txt.textSize * 0.25f, cy + r * 0.3f, txt)

        drawNodes(c, cx, cy, r, t, true)
    }
}

class MicView(ctx: Context) : View(ctx) {
    var listening = false
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 5f; color = CYAN
    }
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 14f
        val pulse = if (listening) 0.5f + 0.5f * sin(System.currentTimeMillis() / 200.0).toFloat() else 0f
        f.color = if (listening) 0xFF0E6F8C.toInt() else 0xFF062A38.toInt()
        c.drawCircle(cx, cy, r, f)
        p.setShadowLayer(14f + 12f * pulse, 0f, 0f, CYAN)
        c.drawCircle(cx, cy, r, p)
        val s = r * 0.5f
        rect.set(cx - s * 0.34f, cy - s * 1.0f, cx + s * 0.34f, cy + s * 0.25f)
        c.drawRoundRect(rect, s * 0.34f, s * 0.34f, p)
        rect.set(cx - s * 0.7f, cy - s * 0.6f, cx + s * 0.7f, cy + s * 0.75f)
        c.drawArc(rect, 0f, 180f, false, p)
        c.drawLine(cx, cy + s * 0.75f, cx, cy + s * 1.1f, p)
        c.drawLine(cx - s * 0.35f, cy + s * 1.1f, cx + s * 0.35f, cy + s * 1.1f, p)
        if (listening) postInvalidateOnAnimation()
    }
}

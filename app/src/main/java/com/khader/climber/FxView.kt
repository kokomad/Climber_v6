package com.khader.climber

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*
import kotlin.random.Random

// مؤثرات مرسومة فوق الشاشة: الأيقونات الحقيقية لا تتأثر
class FxView(c: Context, private val from: PointF, private val to: PointF,
             private val fire: Boolean, private val u: Float) : View(c) {
    private var t = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val seeds = List(50) { Triple(Random.nextFloat(), Random.nextFloat() * 6.28f, Random.nextFloat()) }

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, col: Int, a: Float) {
        if (r <= 0) return
        val k = (a.coerceIn(0f, 1f) * 255).toInt()
        p.shader = RadialGradient(x, y, r, (col and 0xFFFFFF) or (k shl 24), col and 0xFFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p); p.shader = null
    }

    override fun onDraw(c: Canvas) {
        t += 0.016f
        val fade = ((3f - t) * 2).coerceIn(0f, 1f)
        if (t > .25f) glow(c, to.x, to.y, u * .7f, Color.BLACK, .8f * fade) // أثر الحرق
        if (t < .35f) { // الطلقة
            val k = min(1f, t / .25f)
            val x = from.x + (to.x - from.x) * k; val y = from.y + (to.y - from.y) * k
            p.strokeWidth = u * .12f; p.color = if (fire) Color.rgb(255, 140, 0) else Color.CYAN
            c.drawLine(from.x + (x - from.x) * .5f, from.y + (y - from.y) * .5f, x, y, p)
            glow(c, x, y, u * .3f, Color.WHITE, 1f)
        } else if (fire) {
            for ((a, b, d) in seeds) {
                val life = (t * (1 + d) + a) % 1f
                val x = to.x + (a - .5f) * u * .9f + sin(t * 9 + b) * u * .08f
                val y = to.y + u * .35f - life * u * 1.3f
                val col = if (life < .3f) Color.YELLOW else if (life < .65f) Color.rgb(255, 90, 0) else Color.DKGRAY
                glow(c, x, y, u * (.28f - life * .12f), col, (1 - life) * fade)
            }
        } else {
            val e = t - .25f
            glow(c, to.x, to.y, u * (.3f + e * 2), Color.rgb(255, 180, 40), 1 - e * 1.8f)
            for ((a, b, d) in seeds) {
                val r = u * (.5f + a * 1.6f) * min(1f, e * 1.8f)
                val x = to.x + cos(b) * r; val y = to.y + sin(b) * r + e * e * u * d
                glow(c, x, y, u * .12f * (1 - e / 2), if (d > .5f) Color.YELLOW else Color.RED, 1 - e * .7f)
            }
        }
        if (t < 1.6f) {
            p.color = Color.WHITE; p.textSize = u * .4f; p.textAlign = Paint.Align.CENTER
            p.setShadowLayer(8f, 0f, 0f, Color.BLACK)
            c.drawText(if (fire) "حريقة! 🔥" else "بوووم! 💥", to.x, to.y - u * .8f, p)
            p.clearShadowLayer()
        }
        if (t < 3f) postInvalidateOnAnimation()
    }
}

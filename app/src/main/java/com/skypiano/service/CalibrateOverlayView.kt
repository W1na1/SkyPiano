package com.skypiano.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.skypiano.data.PianoCoords
import kotlin.math.abs

/**
 * 全屏透明校准层：叠加在光遇之上，直接点真实琴键来取坐标。
 * 自绘说明、按钮和网格预览，不依赖任何 Android 布局。
 */
class CalibrateOverlayView(
    context: Context,
    private val onSave: (PianoCoords) -> Unit,
    private val onCancel: () -> Unit
) : View(context) {

    private var first: PointF? = null
    private var second: PointF? = null
    private val d = resources.displayMetrics.density

    private val panelPaint = Paint().apply { color = 0xD914202C.toInt() }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 15f * d
    }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFD54F.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f * d
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF4FD1FF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * d
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x554FD1FF
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * d
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        setShadowLayer(3f * d, 0f, 0f, Color.BLACK)
    }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F6FB5.toInt() }
    private val btnDisabledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66304050 }
    private val btnCancelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7A2E2E.toInt() }
    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * d
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private data class Btn(val label: String, val rect: RectF, val kind: Int)

    private fun buttons(): List<Btn> {
        val w = 88f * d
        val h = 40f * d
        val gap = 10f * d
        val margin = 16f * d
        val top = 16f * d
        val labels = listOf("重选", "保存", "取消")
        val total = w * 3 + gap * 2
        var x = width - margin - total
        return labels.mapIndexed { i, label ->
            val rect = RectF(x, top, x + w, top + h)
            x += w + gap
            Btn(label, rect, i)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val lines = when {
            first == null -> listOf(
                "第 1 步：打开光遇并横屏进入钢琴界面（保持横屏）",
                "点击 1 号键（最低音）的中心 —— 先试左上角的键"
            )
            second == null -> listOf(
                "第 2 步：点击 15 号键（最高音）的中心 —— 通常与 1 号键对角",
                "若试弹时音阶由高到低，请点『重选』并把两个键对调"
            )
            else -> listOf(
                "已生成 15 键坐标，核对蓝色圆点是否对准琴键",
                "对准了点右上角『保存』，不准点『重选』"
            )
        }
        val pad = 12f * d
        val lineH = 22f * d
        var maxW = 0f
        lines.forEach { maxW = maxOf(maxW, hintPaint.measureText(it)) }
        val panelBottom = pad + lines.size * lineH + pad
        canvas.drawRoundRect(
            RectF(pad, pad, pad + maxW + pad * 2, panelBottom),
            10f * d, 10f * d, panelPaint
        )
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, pad * 2, pad * 2 + (i + 1) * lineH - 6f * d, hintPaint)
        }

        buttons().forEach { b ->
            val paint = when {
                b.kind == 2 -> btnCancelPaint
                b.kind == 1 && (first == null || second == null) -> btnDisabledPaint
                else -> btnPaint
            }
            canvas.drawRoundRect(b.rect, 10f * d, 10f * d, paint)
            drawCentered(canvas, b.label, b.rect.centerX(), b.rect.centerY(), btnTextPaint)
        }

        first?.let { drawMarker(canvas, it, "1") }
        second?.let { drawMarker(canvas, it, "15") }

        val a = first
        val b = second
        if (a != null && b != null) {
            val coords = PianoCoords(a.x, a.y, b.x, b.y)
            for (r in 0..2) {
                val p1 = coords.keyCenter(r * 5 + 1)
                val p2 = coords.keyCenter(r * 5 + 5)
                canvas.drawLine(p1.x, p1.y, p2.x, p2.y, gridPaint)
            }
            for (c in 0..4) {
                val p1 = coords.keyCenter(c + 1)
                val p2 = coords.keyCenter(c + 11)
                canvas.drawLine(p1.x, p1.y, p2.x, p2.y, gridPaint)
            }
            val dx = abs(b.x - a.x) / 4f
            val dy = abs(b.y - a.y) / 2f
            val radius = (minOf(dx, dy) * 0.34f).coerceIn(10f * d, 56f * d)
            for (k in 1..15) {
                val p = coords.keyCenter(k)
                canvas.drawCircle(p.x, p.y, radius, dotPaint)
                canvas.drawCircle(p.x, p.y, radius, gridPaint)
                drawCentered(canvas, k.toString(), p.x, p.y, labelPaint)
            }
        }
    }

    private fun drawMarker(canvas: Canvas, p: PointF, label: String) {
        val r = 14f * d
        canvas.drawCircle(p.x, p.y, r, markPaint)
        canvas.drawLine(p.x - r * 1.6f, p.y, p.x + r * 1.6f, p.y, markPaint)
        canvas.drawLine(p.x, p.y - r * 1.6f, p.x, p.y + r * 1.6f, markPaint)
        drawCentered(canvas, label, p.x, p.y - r * 2.2f, labelPaint)
    }

    private fun drawCentered(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val baseline = cy - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, cx, baseline, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            val btn = buttons().firstOrNull { it.rect.contains(x, y) }
            if (btn != null) {
                when (btn.kind) {
                    0 -> {
                        first = null
                        second = null
                        invalidate()
                    }
                    1 -> {
                        val a = first
                        val b = second
                        if (a != null && b != null) onSave(PianoCoords(a.x, a.y, b.x, b.y))
                    }
                    2 -> onCancel()
                }
                return true
            }
            if (first == null) {
                first = PointF(x, y)
            } else if (second == null) {
                second = PointF(x, y)
            }
            invalidate()
        }
        return true
    }
}

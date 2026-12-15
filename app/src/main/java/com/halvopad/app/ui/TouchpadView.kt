package com.halvopad.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import com.halvopad.app.R
import com.halvopad.app.core.Buttons
import com.halvopad.app.core.FingerAt
import com.halvopad.app.core.GestureEngine
import com.halvopad.app.core.Layout
import com.halvopad.app.core.Settings

/**
 * The touchpad: the move area split by the centre line, and the click strip with the left and
 * right click areas. Passes every touch to the [GestureEngine]; draws what the engine reports.
 */
class TouchpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var engine: GestureEngine? = null
        set(value) {
            field = value
            value?.layout = padLayout
        }

    /** Click strip height, percent of the pad. */
    var stripPercent: Int = Settings.DEFAULT_STRIP_PERCENT
        set(value) {
            if (field == value) return
            field = value
            updateLayout()
        }

    /** Lights the click areas. */
    var heldButtons: Int = Buttons.NONE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var scrolling: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** A short line in the middle of the move area, such as "Not connected". */
    var hint: String? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var padLayout: Layout? = null
        private set

    private val density = resources.displayMetrics.density
    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private val leftLabel = context.getString(R.string.pad_left)
    private val rightLabel = context.getString(R.string.pad_right)
    private val scrollLabel = context.getString(R.string.pad_scroll_hint)

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x33FFFFFF
        strokeWidth = 2f * density
    }
    private val idleArea = Paint().apply { color = 0xFF0E2A2E.toInt() }
    private val litArea = Paint().apply { color = 0xFF26C6DA.toInt() }
    private val scrollTint = Paint().apply { color = 0x1426C6DA }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = sp(18f)
        isFakeBoldText = true
    }
    private val litLabelPaint = Paint(labelPaint).apply { color = 0xFF002A30.toInt() }
    private val faintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55FFFFFF
        textAlign = Paint.Align.CENTER
        textSize = sp(13f)
    }
    private val hintPaint = Paint(faintPaint).apply {
        color = 0x88FFFFFF.toInt()
        textSize = sp(16f)
    }
    private val hintBacking = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val area = RectF()

    init {
        setBackgroundColor(Color.BLACK)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateLayout()
    }

    private fun updateLayout() {
        if (width == 0 || height == 0) return
        val l = Layout.of(width.toFloat(), height.toFloat(), density, stripPercent)
        padLayout = l
        engine?.layout = l
        updateGestureExclusion(l)
        invalidate()
    }

    /**
     * Keeps Android's back swipe from the left and right edges from stealing touches.
     * Android honours at most 200dp per edge, so the band sits in the middle of the move area.
     */
    private fun updateGestureExclusion(l: Layout) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val band = minOf(EXCLUSION_DP * density, l.stripTop)
        val top = ((l.stripTop - band) / 2f).toInt()
        val bottom = (top + band).toInt()
        val edge = (EDGE_DP * density).toInt()
        systemGestureExclusionRects = listOf(
            Rect(0, top, edge, bottom),
            Rect(width - edge, top, width, bottom),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val l = padLayout ?: return
        val w = l.width
        val stripTop = l.stripTop

        if (scrolling) canvas.drawRect(l.centreX, 0f, w, stripTop, scrollTint)

        // Click areas, with a gap on the centre line.
        val gap = 3f * density
        val leftHeld = heldButtons and Buttons.LEFT != 0
        val rightHeld = heldButtons and Buttons.RIGHT != 0
        area.set(0f, stripTop + gap, l.centreX - gap, l.height)
        canvas.drawRect(area, if (leftHeld) litArea else idleArea)
        drawLabel(canvas, leftLabel, area, leftHeld)
        area.set(l.centreX + gap, stripTop + gap, w, l.height)
        canvas.drawRect(area, if (rightHeld) litArea else idleArea)
        drawLabel(canvas, rightLabel, area, rightHeld)

        // Centre line and the top of the strip.
        canvas.drawLine(l.centreX, 0f, l.centreX, stripTop, linePaint)
        canvas.drawLine(0f, stripTop, w, stripTop, linePaint)

        canvas.drawText(scrollLabel, l.centreX + l.centreX / 2f, 32f * density, faintPaint)
        hint?.let { drawHint(canvas, it, w / 2f, stripTop / 2f) }
    }

    /** The hint sits on a black backing so the centre line does not run through the words. */
    private fun drawHint(canvas: Canvas, text: String, x: Float, y: Float) {
        val half = hintPaint.measureText(text) / 2f + 12f * density
        val top = y + hintPaint.ascent() - 8f * density
        val bottom = y + hintPaint.descent() + 8f * density
        area.set(x - half, top, x + half, bottom)
        canvas.drawRoundRect(area, 8f * density, 8f * density, hintBacking)
        canvas.drawText(text, x, y, hintPaint)
    }

    private fun drawLabel(canvas: Canvas, text: String, r: RectF, lit: Boolean) {
        val paint = if (lit) litLabelPaint else labelPaint
        val y = r.centerY() - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, r.centerX(), y, paint)
    }

    @SuppressLint("ClickableViewAccessibility") // a touchpad, not a button: no click to perform
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val e = engine ?: return true
        val time = event.eventTime
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                e.down(event.getPointerId(i), event.getX(i), event.getY(i), time)
            }
            MotionEvent.ACTION_MOVE -> e.move(positions(event), time)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                e.move(positions(event), time)
                e.up(event.getPointerId(event.actionIndex), time)
            }
            MotionEvent.ACTION_CANCEL -> e.cancel()
        }
        return true
    }

    private fun positions(event: MotionEvent): List<FingerAt> =
        List(event.pointerCount) { FingerAt(event.getPointerId(it), event.getX(it), event.getY(it)) }

    private companion object {
        const val EXCLUSION_DP = 200f
        const val EDGE_DP = 48f
    }
}

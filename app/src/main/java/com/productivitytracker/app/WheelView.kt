package com.productivitytracker.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class WheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private enum class State { SETTING, RUNNING, PAUSED }

    private var state = State.SETTING
    var setMinutes = 10
        private set
    private var progress = 0f
    private var roundNumber = 1
    private var animator: ValueAnimator? = null

    var greenMinutes = 0
    var redMinutes = 0
    var greenRounds = 0
    var redRounds = 0

    var onTimerFinished: (() -> Unit)? = null

    // Callbacks for two-finger gestures — MainActivity provides the data
    var onRequestTodayStats: (() -> StatsData)? = null
    var onRequestReports: (() -> ReportsData)? = null

    // Overlay state
    private var overlayText: List<String> = emptyList()
    private var overlayVisible = false
    private val overlayHandler = Handler(Looper.getMainLooper())
    private val hideOverlayRunnable = Runnable {
        overlayVisible = false
        overlayText = emptyList()
        invalidate()
    }

    // Two-finger tracking
    private var twoFingerStartY = 0f
    private var twoFingerActive = false

    // ── Paints ──

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111128")
        style = Paint.Style.FILL
    }

    private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A2A50")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D32F2F") // solid red
        style = Paint.Style.FILL
    }

    private val fillGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(50, 244, 67, 54)
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.OUTER)
    }

    private val majorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAAADD")
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }

    private val minorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#555577")
        strokeWidth = 1.5f
        strokeCap = Paint.Cap.ROUND
    }

    private val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        setShadowLayer(10f, 0f, 0f, Color.parseColor("#AAFF5555"))
    }

    private val handTailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FFFFFF")
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(12f, 0f, 0f, Color.parseColor("#AAFF5555"))
    }

    private val centerInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111128")
        style = Paint.Style.FILL
    }

    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }

    private val overlayBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 17, 17, 40)
        style = Paint.Style.FILL
    }

    private val overlayTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private val overlayGreenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4CAF50")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private val overlayRedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F44336")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private val fillRect = RectF()

    // Gesture detector for single tap, double tap, scroll
    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            handleTap()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            resetTimer()
            return true
        }

        override fun onScroll(
            e1: MotionEvent?,
            e2: MotionEvent,
            distanceX: Float,
            distanceY: Float
        ): Boolean {
            if (state == State.SETTING && !twoFingerActive) {
                if (distanceY > 12f) {
                    setMinutes = (setMinutes + 1).coerceIn(1, 120)
                    invalidate()
                } else if (distanceY < -12f) {
                    setMinutes = (setMinutes - 1).coerceIn(1, 120)
                    invalidate()
                }
            }
            return true
        }

        override fun onDown(e: MotionEvent): Boolean = true
    })

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    private fun handleTap() {
        when (state) {
            State.SETTING -> startTimer()
            State.RUNNING -> pauseTimer()
            State.PAUSED -> resumeTimer()
        }
    }

    private fun startTimer() {
        state = State.RUNNING
        progress = 0f
        val durationMs = setMinutes * 60_000L

        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = LinearInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (progress >= 0.99f) {
                        onTimerFinished?.invoke()
                    }
                }
            })
            start()
        }
        invalidate()
    }

    private fun pauseTimer() {
        state = State.PAUSED
        animator?.pause()
        invalidate()
    }

    private fun resumeTimer() {
        state = State.RUNNING
        animator?.resume()
        invalidate()
    }

    private fun resetTimer() {
        animator?.cancel()
        state = State.SETTING
        progress = 0f
        invalidate()
    }

    fun advanceRound() {
        roundNumber++
        progress = 0f
        startTimer()
    }

    private fun showOverlay(lines: List<String>) {
        overlayText = lines
        overlayVisible = true
        overlayHandler.removeCallbacks(hideOverlayRunnable)
        overlayHandler.postDelayed(hideOverlayRunnable, 3000)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pointerCount = event.pointerCount

        // Two-finger gesture handling
        if (pointerCount >= 2) {
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    twoFingerActive = true
                    twoFingerStartY = (event.getY(0) + event.getY(1)) / 2f
                }
                MotionEvent.ACTION_MOVE -> {
                    if (twoFingerActive) {
                        val currentY = (event.getY(0) + event.getY(1)) / 2f
                        val deltaY = currentY - twoFingerStartY
                        if (abs(deltaY) > 100f) {
                            twoFingerActive = false // consumed
                            if (deltaY > 0) {
                                // Two-finger swipe DOWN → today's stats
                                val stats = onRequestTodayStats?.invoke()
                                if (stats != null) {
                                    showOverlay(listOf(
                                        "TODAY — Round $roundNumber",
                                        "",
                                        "Productive: ${stats.greenMinutes}m (${stats.greenRounds} rounds)",
                                        "Unproductive: ${stats.redMinutes}m (${stats.redRounds} rounds)"
                                    ))
                                }
                            } else {
                                // Two-finger swipe UP → weekly/monthly
                                val reports = onRequestReports?.invoke()
                                if (reports != null) {
                                    showOverlay(listOf(
                                        "THIS WEEK",
                                        "Productive: ${reports.weekGreenMin}m  Unproductive: ${reports.weekRedMin}m",
                                        "",
                                        "THIS MONTH",
                                        "Productive: ${reports.monthGreenMin}m  Unproductive: ${reports.monthRedMin}m"
                                    ))
                                }
                            }
                        }
                    }
                }
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                    twoFingerActive = false
                }
            }
            return true
        }

        // Single-finger: delegate to gesture detector
        if (!twoFingerActive) {
            gestureDetector.onTouchEvent(event)
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            twoFingerActive = false
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = min(cx, cy)
        val radius = maxRadius - 6f

        timePaint.textSize = radius * 0.18f

        // 1. Background
        canvas.drawCircle(cx, cy, radius, bgPaint)

        // 2. Red filled progress
        if (state != State.SETTING && progress > 0.001f) {
            val sweepAngle = progress * 360f
            fillRect.set(cx - radius + 4f, cy - radius + 4f, cx + radius - 4f, cy + radius - 4f)

            // Glow
            canvas.drawArc(fillRect, -90f, sweepAngle, true, fillGlowPaint)
            // Solid red fill
            canvas.drawArc(fillRect, -90f, sweepAngle, true, fillPaint)
        }

        // 3. Outer rim
        canvas.drawCircle(cx, cy, radius - 2f, outerRimPaint)

        // 4. Tick marks
        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6).toDouble())
            val isMajor = i % 5 == 0
            val paint = if (isMajor) majorTickPaint else minorTickPaint
            val innerR = radius - if (isMajor) 40f else 30f
            val outerR = radius - 8f

            canvas.drawLine(
                cx + innerR * sin(angle).toFloat(),
                cy - innerR * cos(angle).toFloat(),
                cx + outerR * sin(angle).toFloat(),
                cy - outerR * cos(angle).toFloat(),
                paint
            )
        }

        // 5. Hand
        if (state != State.SETTING) {
            val handAngle = Math.toRadians((progress * 360).toDouble())
            val handLength = radius - 44f
            val tailLength = 28f

            canvas.drawLine(
                cx, cy,
                cx - tailLength * sin(handAngle).toFloat(),
                cy + tailLength * cos(handAngle).toFloat(),
                handTailPaint
            )
            canvas.drawLine(
                cx, cy,
                cx + handLength * sin(handAngle).toFloat(),
                cy - handLength * cos(handAngle).toFloat(),
                handPaint
            )
        }

        // 6. Center dot
        canvas.drawCircle(cx, cy, 14f, centerDotPaint)
        canvas.drawCircle(cx, cy, 6f, centerInnerPaint)

        // 7. Overlay (if visible)
        if (overlayVisible && overlayText.isNotEmpty()) {
            drawOverlay(canvas, cx, cy, radius)
        }
    }

    private fun drawOverlay(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        // Semi-transparent dark background
        canvas.drawCircle(cx, cy, radius - 10f, overlayBgPaint)

        overlayTextPaint.textSize = radius * 0.065f
        overlayGreenPaint.textSize = radius * 0.065f
        overlayRedPaint.textSize = radius * 0.065f

        val lineHeight = radius * 0.09f
        val totalHeight = overlayText.size * lineHeight
        var y = cy - totalHeight / 2f + lineHeight

        for (line in overlayText) {
            val paint = when {
                line.startsWith("Productive") -> overlayGreenPaint
                line.startsWith("Unproductive") -> overlayRedPaint
                else -> overlayTextPaint
            }
            canvas.drawText(line, cx, y, paint)
            y += lineHeight
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
        overlayHandler.removeCallbacks(hideOverlayRunnable)
    }

    data class StatsData(
        val greenMinutes: Int,
        val redMinutes: Int,
        val greenRounds: Int,
        val redRounds: Int
    )

    data class ReportsData(
        val weekGreenMin: Int,
        val weekRedMin: Int,
        val monthGreenMin: Int,
        val monthRedMin: Int
    )
}

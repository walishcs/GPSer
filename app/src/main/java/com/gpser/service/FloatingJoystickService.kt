package com.gpser.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.gpser.R
import com.gpser.domain.MockControllerStore
import com.gpser.model.MockState
import com.gpser.model.TravelMode
import com.gpser.ui.haptics.GpserHapticEffect
import com.gpser.ui.haptics.performGpserHaptic
import com.gpser.util.AppLocaleManager
import com.gpser.util.MockEnvironmentChecker
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class FloatingJoystickService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var collapsed = false
    private var currentTravelMode = MockControllerStore.instance.travelMode.value

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_LOCALE -> {
                if (rootView != null) {
                    rebuildOverlayView()
                }
            }
            ACTION_START, null -> {
                if (!MockEnvironmentChecker.canDrawOverlays(this)) {
                    JoystickInputBridge.setOverlayRunning(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (rootView == null) {
                    attachOverlay()
                }
                JoystickInputBridge.setOverlayRunning(true)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        removeOverlay()
        JoystickInputBridge.setOverlayRunning(false)
        super.onDestroy()
    }

    private fun attachOverlay() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(18)
            y = dp(320)
        }
        layoutParams = params

        val view = buildOverlayView()
        rootView = view
        runCatching { wm.addView(view, params) }
            .onFailure {
                rootView = null
                JoystickInputBridge.setOverlayRunning(false)
                stopSelf()
            }
    }

    private fun removeOverlay() {
        val view = rootView ?: return
        runCatching { windowManager?.removeView(view) }
        rootView = null
    }

    private fun rebuildOverlayView() {
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val old = rootView
        val next = buildOverlayView()
        rootView = next
        if (old != null) {
            runCatching { wm.removeView(old) }
        }
        runCatching { wm.addView(next, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOverlayView(): View {
        return if (collapsed) {
            buildCollapsedPuck()
        } else {
            buildExpandedPanel()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildCollapsedPuck(): View {
        val size = dp(46)
        return TextView(this).apply {
            text = "◎"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E61C1C1E"))
                setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
            }
            elevation = dp(8).toFloat()
            layoutParams = FrameLayout.LayoutParams(size, size)
            width = size
            height = size
            attachDragOrClickListener(
                view = this,
                onClick = {
                    performGpserHaptic(GpserHapticEffect.BUTTON_TAP)
                    collapsed = false
                    rebuildOverlayView()
                },
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildExpandedPanel(): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#EBFFFFFF"))
                setStroke(dp(1), Color.parseColor("#D1D1D6"))
            }
            elevation = dp(10).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val speedChip = TextView(this).apply {
            text = travelModeShortLabel(currentTravelMode)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#1C1C1E"))
            }
            setOnClickListener {
                performGpserHaptic(GpserHapticEffect.SLIDER_STEP)
                currentTravelMode = nextTravelMode(currentTravelMode)
                text = travelModeShortLabel(currentTravelMode)
                JoystickInputBridge.updateTravelMode(currentTravelMode)
            }
        }

        val dragSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(28), 1f)
        }
        attachDragOrClickListener(dragSpacer, onClick = null)

        val collapseButton = buildHeaderIconButton("−") {
            collapsed = true
            JoystickInputBridge.release()
            rebuildOverlayView()
        }

        val closeButton = buildHeaderIconButton("×") {
            JoystickInputBridge.release()
            stopSelf()
        }

        header.addView(speedChip)
        header.addView(dragSpacer)
        header.addView(collapseButton)
        header.addView(closeButton)
        attachDragOrClickListener(header, onClick = null)

        val padSize = dp(126)
        val padView = JoystickPadView(
            context = this,
            onVectorChanged = { bearing, magnitude ->
                if (magnitude > JoystickVector.ACTIVE_THRESHOLD) {
                    ensureMockServiceRunning()
                }
                JoystickInputBridge.updateVector(bearing, magnitude, currentTravelMode)
            },
            onReleased = {
                JoystickInputBridge.release()
            },
        ).apply {
            layoutParams = LinearLayout.LayoutParams(padSize, padSize).apply {
                topMargin = dp(6)
            }
        }

        container.addView(header)
        container.addView(padView)
        return container
    }

    private fun buildHeaderIconButton(symbol: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            setTextColor(Color.parseColor("#3A3A3C"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            val size = dp(26)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginStart = dp(4)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#F2F2F7"))
            }
            setOnClickListener {
                performGpserHaptic(GpserHapticEffect.BUTTON_TAP)
                onClick()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragOrClickListener(view: View, onClick: (() -> Unit)?) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        val slop = dp(6)

        view.setOnTouchListener { _, event ->
            val params = layoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (hypot(dx.toDouble(), dy.toDouble()) > slop) {
                        moved = true
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    rootView?.let { runCatching { windowManager?.updateViewLayout(it, params) } }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onClick?.invoke()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun ensureMockServiceRunning() {
        val state = MockControllerStore.instance.state.value
        if (state == MockState.Running || state == MockState.Paused) {
            return
        }
        val ready = MockEnvironmentChecker.missingLocationPermissions(this).isEmpty() &&
            MockEnvironmentChecker.isSystemLocationEnabled(this) &&
            MockEnvironmentChecker.isMockLocationAppSelected(this)
        if (ready) {
            ContextCompat.startForegroundService(this, MockLocationService.startIntent(this))
        }
    }

    private fun nextTravelMode(current: TravelMode): TravelMode {
        return when (current) {
            TravelMode.WALK -> TravelMode.BIKE
            TravelMode.BIKE -> TravelMode.SCOOTER
            TravelMode.SCOOTER -> TravelMode.CAR
            TravelMode.CAR -> TravelMode.TURBO
            TravelMode.TURBO -> TravelMode.WALK
            TravelMode.HYPER_200 -> TravelMode.HYPER_300
            TravelMode.HYPER_300 -> TravelMode.HYPER_500
            TravelMode.HYPER_500 -> TravelMode.HYPER_800
            TravelMode.HYPER_800 -> TravelMode.HYPER_1000
            TravelMode.HYPER_1000 -> TravelMode.HYPER_200
        }
    }

    private fun travelModeShortLabel(mode: TravelMode): String {
        val ctx = AppLocaleManager.wrapContext(this)
        return when (mode) {
            TravelMode.WALK -> ctx.getString(R.string.mode_walk)
            TravelMode.BIKE -> ctx.getString(R.string.mode_bike)
            TravelMode.SCOOTER -> ctx.getString(R.string.mode_scooter)
            TravelMode.CAR -> ctx.getString(R.string.mode_car)
            TravelMode.TURBO -> ctx.getString(R.string.mode_turbo)
            TravelMode.HYPER_200,
            TravelMode.HYPER_300,
            TravelMode.HYPER_500,
            TravelMode.HYPER_800,
            TravelMode.HYPER_1000 -> "${mode.approxKmh}"
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()
    }

    companion object {
        private const val ACTION_PREFIX = "com.gpser.joystick"
        const val ACTION_START = "$ACTION_PREFIX.START"
        const val ACTION_STOP = "$ACTION_PREFIX.STOP"
        const val ACTION_REFRESH_LOCALE = "$ACTION_PREFIX.REFRESH_LOCALE"

        fun startIntent(context: Context): Intent {
            return Intent(context, FloatingJoystickService::class.java).setAction(ACTION_START)
        }

        fun stopIntent(context: Context): Intent {
            return Intent(context, FloatingJoystickService::class.java).setAction(ACTION_STOP)
        }

        fun refreshLocaleIntent(context: Context): Intent {
            return Intent(context, FloatingJoystickService::class.java).setAction(ACTION_REFRESH_LOCALE)
        }
    }
}

private class JoystickPadView(
    context: Context,
    private val onVectorChanged: (bearingDegrees: Double, magnitude: Float) -> Unit,
    private val onReleased: () -> Unit,
) : View(context) {

    private var knobOffsetX = 0f
    private var knobOffsetY = 0f
    private var isEngaged = false
    private var isAtRim = false

    private val trackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F2F2F7")
        style = Paint.Style.FILL
    }
    private val trackStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D1D1D6")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AEAEB2")
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1C1C1E")
        style = Paint.Style.FILL
    }
    private val knobCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#80FFFFFF")
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerRadius = min(cx, cy) - 6f
        val knobRadius = outerRadius * 0.36f

        canvas.drawCircle(cx, cy, outerRadius, trackFillPaint)
        canvas.drawCircle(cx, cy, outerRadius, trackStrokePaint)

        // Subtle cardinal ticks (N / E / S / W)
        val tickInner = outerRadius - 14f
        val tickOuter = outerRadius - 5f
        canvas.drawLine(cx, cy - tickOuter, cx, cy - tickInner, tickPaint)
        canvas.drawLine(cx, cy + tickInner, cx, cy + tickOuter, tickPaint)
        canvas.drawLine(cx - tickOuter, cy, cx - tickInner, cy, tickPaint)
        canvas.drawLine(cx + tickInner, cy, cx + tickOuter, cy, tickPaint)

        val kx = cx + knobOffsetX
        val ky = cy + knobOffsetY
        canvas.drawCircle(kx, ky, knobRadius, knobPaint)
        canvas.drawCircle(kx, ky, knobRadius * 0.22f, knobCenterPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        val outerRadius = min(cx, cy) - 6f
        val maxTravel = (outerRadius * 0.60f).coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_MOVE,
            -> {
                val dx = event.x - cx
                val dy = event.y - cy
                val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val clamped = distance.coerceAtMost(maxTravel)
                val angleRad = atan2(dy.toDouble(), dx.toDouble())
                knobOffsetX = (cos(angleRad) * clamped).toFloat()
                knobOffsetY = (sin(angleRad) * clamped).toFloat()

                // Convert screen coordinates (right=+x, down=+y) to geographic bearing (North=0°, East=90°)
                val bearing = (Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())) + 360.0) % 360.0
                val magnitude = (clamped / maxTravel).coerceIn(0f, 1f)
                val nowEngaged = magnitude > JoystickVector.ACTIVE_THRESHOLD
                val nowAtRim = magnitude >= 0.98f
                if (nowEngaged && !isEngaged) {
                    performGpserHaptic(GpserHapticEffect.GESTURE_START)
                } else if (nowAtRim && !isAtRim) {
                    performGpserHaptic(GpserHapticEffect.GESTURE_THRESHOLD)
                }
                isEngaged = nowEngaged
                isAtRim = nowAtRim
                onVectorChanged(bearing, magnitude)
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            -> {
                if (isEngaged) {
                    performGpserHaptic(GpserHapticEffect.GESTURE_END)
                }
                isEngaged = false
                isAtRim = false
                knobOffsetX = 0f
                knobOffsetY = 0f
                onReleased()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

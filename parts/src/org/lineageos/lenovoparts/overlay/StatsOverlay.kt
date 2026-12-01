/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.overlay

import android.app.ActivityManager
import android.app.ActivityTaskManager
import android.app.TaskStackListener
import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.window.TaskFpsCallback
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt
import org.lineageos.lenovoparts.charging.PowerStats
import org.lineageos.lenovoparts.perf.PerfStats

/**
 * A small always-on-top panel with what the device is doing right now: the
 * frame rate the focused app really gets on screen (SurfaceFlinger counts it
 * per task), and CPU, GPU and memory load. Each row is optional and can show
 * a graph of the last [WINDOW_S] seconds.
 */
object StatsOverlay {
    private const val TAG = "StatsOverlay"

    const val SETTING_ENABLED = "lenovo_show_fps"
    const val SETTING_ROWS = "lenovo_overlay_rows"
    const val SETTING_COMPACT = "lenovo_overlay_compact"
    const val SETTING_RATE = "lenovo_overlay_rate_hz"
    const val SETTING_CORNER = "lenovo_overlay_corner"

    const val CORNER_TOP_END = 0
    const val CORNER_TOP_START = 1
    const val CORNER_BOTTOM_END = 2
    const val CORNER_BOTTOM_START = 3
    val CORNERS = intArrayOf(CORNER_TOP_END, CORNER_TOP_START, CORNER_BOTTOM_END,
        CORNER_BOTTOM_START)

    const val ROW_FPS = 1
    const val ROW_CPU = 2
    const val ROW_GPU = 4
    const val ROW_RAM = 8
    /** Power from the charger, including what runs the system. */
    const val ROW_INPUT = 16
    /** Battery power, signed: + charging, - discharging. */
    const val ROW_BATTERY = 32
    val ROWS = intArrayOf(ROW_FPS, ROW_CPU, ROW_GPU, ROW_RAM, ROW_INPUT, ROW_BATTERY)

    private val GREEN = Color.rgb(102, 220, 120)
    private val RED = Color.rgb(240, 80, 70)

    /** Per row: 0 for the default coloring, or a fixed ARGB color. */
    private const val SETTING_COLOR_PREFIX = "lenovo_overlay_color_"

    val RATES = intArrayOf(10, 4, 2, 1)
    private const val DEFAULT_RATE = 10
    private const val WINDOW_S = 15
    /** Smoothing time constants: the numbers, and the graph. */
    private const val SHOWN_TAU_S = 0.6f
    private const val GRAPH_TAU_S = 0.15f

    private val mMain = Handler(Looper.getMainLooper())
    private var mThread: HandlerThread? = null
    private var mWorker: Handler? = null

    private var mContext: Context? = null
    private var mView: StatsView? = null
    private var mSampler: PerfStats.Sampler? = null
    private var mObserver: ContentObserver? = null

    private var mRows = ROW_FPS
    private var mCompact = false
    private var mRateHz = DEFAULT_RATE
    private var mCorner = CORNER_TOP_END
    private var mColors = IntArray(ROWS.size)

    private var mTaskId = -1
    @Volatile private var mLastFps = 0f
    @Volatile private var mLastFpsTime = 0L

    /**
     * A new callback per task: a report SurfaceFlinger queued for the previous
     * task before it was unregistered must not land on the new one's graph.
     */
    @Volatile private var mFpsCallback: TaskFpsCallback? = null

    private fun fpsCallback() = object : TaskFpsCallback() {
        override fun onFpsReported(fps: Float) {
            if (mFpsCallback !== this) return
            mLastFps = fps
            mLastFpsTime = SystemClock.elapsedRealtime()
        }
    }

    private val mTaskListener = object : TaskStackListener() {
        override fun onTaskMovedToFront(taskInfo: ActivityManager.RunningTaskInfo) {
            mMain.post { follow(taskInfo.taskId) }
        }
    }

    private val mTick = object : Runnable {
        override fun run() {
            val worker = mWorker ?: return
            val start = SystemClock.uptimeMillis()
            sample()
            val period = 1000L / mRateHz
            worker.postAtTime(this, start + period)
        }
    }

    // Settings --------------------------------------------------------------

    fun isEnabled(context: Context) = get(context, SETTING_ENABLED, 0) == 1
    fun rows(context: Context) = get(context, SETTING_ROWS, ROW_FPS).takeIf { it != 0 } ?: ROW_FPS
    fun compact(context: Context) = get(context, SETTING_COMPACT, 0) == 1
    fun rateHz(context: Context) =
        get(context, SETTING_RATE, DEFAULT_RATE).takeIf { it in RATES } ?: DEFAULT_RATE

    fun setEnabled(context: Context, show: Boolean) {
        put(context, SETTING_ENABLED, if (show) 1 else 0)
        mMain.post { if (show) start(context.applicationContext) else stop() }
    }

    fun setRow(context: Context, row: Int, on: Boolean) {
        val rows = if (on) rows(context) or row else rows(context) and row.inv()
        put(context, SETTING_ROWS, if (rows == 0) ROW_FPS else rows)
    }

    fun setCompact(context: Context, on: Boolean) = put(context, SETTING_COMPACT, if (on) 1 else 0)
    fun setRateHz(context: Context, hz: Int) = put(context, SETTING_RATE, hz)
    fun corner(context: Context) =
        get(context, SETTING_CORNER, CORNER_TOP_END).takeIf { it in CORNERS } ?: CORNER_TOP_END
    fun setCorner(context: Context, corner: Int) = put(context, SETTING_CORNER, corner)
    fun colorKey(row: Int) = SETTING_COLOR_PREFIX + row
    fun color(context: Context, row: Int) = get(context, colorKey(row), 0)
    fun setColor(context: Context, row: Int, argb: Int) = put(context, colorKey(row), argb)

    fun restore(context: Context) {
        if (isEnabled(context)) mMain.post { start(context.applicationContext) }
    }

    private fun get(context: Context, key: String, def: Int) =
        Settings.System.getInt(context.contentResolver, key, def)

    private fun put(context: Context, key: String, value: Int) =
        Settings.System.putInt(context.contentResolver, key, value)

    // Lifecycle -------------------------------------------------------------

    private fun start(context: Context) {
        if (mView != null) return
        mContext = context
        readSettings(context)

        val view = StatsView(context)
        mView = view
        view.configure(mRows, mCompact, mRateHz, mColors)
        try {
            context.getSystemService(WindowManager::class.java).addView(view, layoutParams(view))
        } catch (e: Exception) {
            Log.e(TAG, "Cannot add the overlay", e)
            mView = null
            return
        }

        mObserver = object : ContentObserver(mMain) {
            override fun onChange(selfChange: Boolean) = reconfigure()
        }.also { observer ->
            for (key in listOf(SETTING_ROWS, SETTING_COMPACT, SETTING_RATE, SETTING_CORNER) +
                    ROWS.map { colorKey(it) }) {
                context.contentResolver.registerContentObserver(
                    Settings.System.getUriFor(key), false, observer)
            }
        }

        try {
            ActivityTaskManager.getService().registerTaskStackListener(mTaskListener)
        } catch (e: Exception) {
            Log.w(TAG, "No task stack listener", e)
        }
        @Suppress("DEPRECATION")
        follow(context.getSystemService(ActivityManager::class.java)
            .getRunningTasks(1).firstOrNull()?.taskId ?: -1)

        mSampler = PerfStats.Sampler(context)
        val thread = HandlerThread(TAG, Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        mThread = thread
        mWorker = Handler(thread.looper).also { it.post(mTick) }
    }

    private fun stop() {
        val context = mContext ?: return
        mWorker?.removeCallbacksAndMessages(null)
        mThread?.quitSafely()
        mWorker = null
        mThread = null
        mObserver?.let { context.contentResolver.unregisterContentObserver(it) }
        mObserver = null
        try {
            ActivityTaskManager.getService().unregisterTaskStackListener(mTaskListener)
        } catch (e: Exception) {
            Log.w(TAG, "unregisterTaskStackListener failed", e)
        }
        follow(-1)
        mView?.let { context.getSystemService(WindowManager::class.java).removeViewImmediate(it) }
        mView = null
        mSampler = null
        mContext = null
    }

    private fun readSettings(context: Context) {
        mRows = rows(context)
        mCompact = compact(context)
        mRateHz = rateHz(context)
        mCorner = corner(context)
        mColors = IntArray(ROWS.size) { color(context, ROWS[it]) }
    }

    private fun reconfigure() {
        val context = mContext ?: return
        val view = mView ?: return
        readSettings(context)
        view.configure(mRows, mCompact, mRateHz, mColors)
        context.getSystemService(WindowManager::class.java)
            .updateViewLayout(view, layoutParams(view))
    }

    private fun layoutParams(view: StatsView) = WindowManager.LayoutParams(
        view.panelWidth(), view.panelHeight(),
        WindowManager.LayoutParams.TYPE_SECURE_SYSTEM_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        val top = mCorner == CORNER_TOP_END || mCorner == CORNER_TOP_START
        val end = mCorner == CORNER_TOP_END || mCorner == CORNER_BOTTOM_END
        gravity = (if (top) Gravity.TOP else Gravity.BOTTOM) or
            (if (end) Gravity.END else Gravity.START)
        val density = view.resources.displayMetrics.density
        x = (12 * density).roundToInt()
        // Clear of the status bar at the top and of the taskbar at the bottom.
        y = ((if (top) 48 else 80) * density).roundToInt()
        title = TAG
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    /** Main thread: listen to the frame rate of [taskId] (-1 = none). */
    private fun follow(taskId: Int) {
        val context = mContext ?: return
        if (taskId == mTaskId) return
        val wm = context.getSystemService(WindowManager::class.java)
        mFpsCallback?.let { wm.unregisterTaskFpsCallback(it) }
        mFpsCallback = null
        mTaskId = -1
        mLastFpsTime = 0L
        if (taskId < 0 || mView == null) return
        val callback = fpsCallback()
        try {
            wm.registerTaskFpsCallback(taskId, { it.run() }, callback)
            mFpsCallback = callback
            mTaskId = taskId
        } catch (e: IllegalArgumentException) {
            // The task is already gone; the next move to front picks another.
        }
    }

    // Sampling (worker thread) ---------------------------------------------

    private fun sample() {
        val context = mContext ?: return
        val view = mView ?: return
        val now = SystemClock.elapsedRealtime()
        // SurfaceFlinger reports at most every 100 ms and only while the task
        // presents frames: no report for a while means the app draws nothing.
        val fps = if (now - mLastFpsTime > 300) 0f else mLastFps
        val refresh = context.getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f

        var cpu = Float.NaN
        var gpu = Float.NaN
        var ram = Float.NaN
        if (mRows and (ROW_CPU or ROW_GPU or ROW_RAM) != 0) {
            val s = mSampler?.read(false)
            if (s != null) {
                var cores = 0
                var total = 0f
                for (i in s.clusters.indices) {
                    val load = s.clusters[i].loadPercent
                    if (load >= 0) {
                        val n = PerfStats.CLUSTERS[i].size
                        total += load * n
                        cores += n
                    }
                }
                if (cores > 0) cpu = total / cores
                if (s.gpuBusy >= 0) gpu = s.gpuBusy.toFloat()
                if (s.memTotalKb > 0) {
                    ram = 100f * (s.memTotalKb - s.memAvailKb) / s.memTotalKb
                }
            }
        }
        val input = if (mRows and ROW_INPUT != 0) PowerStats.readInputWatts().toFloat()
            else Float.NaN
        val battery = if (mRows and ROW_BATTERY != 0) PowerStats.readBatteryWatts().toFloat()
            else Float.NaN
        val values = floatArrayOf(fps, cpu, gpu, ram, input, battery)
        view.post { view.add(refresh, values) }
    }

    // Drawing ---------------------------------------------------------------

    private class StatsView(context: Context) : View(context) {
        private val d = resources.displayMetrics.density

        private var mRows = ROW_FPS
        private var mCompact = false
        private var mPoints = DEFAULT_RATE * WINDOW_S
        private var mRateHz = DEFAULT_RATE

        /** One history ring per row, in [ROWS] order. */
        private var mHistory = Array(ROWS.size) { FloatArray(mPoints) }
        private var mCount = 0
        private var mHead = 0
        private val mCurrent = FloatArray(ROWS.size)
        /** Smoothed values: for the number, and for the graph point. */
        private val mEma = FloatArray(ROWS.size) { Float.NaN }
        private val mGraph = FloatArray(ROWS.size) { Float.NaN }
        /** The number on screen; moves only when [mEma] is 3/4 of a step away. */
        private val mShown = FloatArray(ROWS.size)
        private var mRefresh = 60f

        private val mBackground = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 0, 0, 0)
        }
        private val mValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 17 * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            // Tabular figures: every digit is as wide as any other.
            fontFeatureSettings = "tnum"
        }
        private val mLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 11 * d
        }
        private val mLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * d
            strokeJoin = Paint.Join.ROUND
        }
        private val mTarget = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = Color.argb(100, 255, 255, 255)
            pathEffect = DashPathEffect(floatArrayOf(4 * d, 3 * d), 0f)
        }
        private val mPath = Path()
        private val mRect = RectF()

        private val pad get() = 8 * d
        private val rowHeight get() = if (mCompact) 22 * d else 52 * d
        private val panelW get() = if (mCompact) 0f else 170 * d

        private var mColors = IntArray(ROWS.size)

        fun configure(rows: Int, compact: Boolean, rateHz: Int, colors: IntArray) {
            mRows = rows
            mCompact = compact
            mColors = colors
            mRateHz = rateHz
            val points = rateHz * WINDOW_S
            if (points != mPoints) {
                mPoints = points
                mHistory = Array(ROWS.size) { FloatArray(points) }
                mCount = 0
                mHead = 0
            }
            invalidate()
        }

        private fun shown() = ROWS.indices.filter { mRows and ROWS[it] != 0 }

        fun panelWidth(): Int {
            if (!mCompact) return panelW.roundToInt()
            return (layoutCompact(null) + 4 * d).roundToInt()
        }

        fun panelHeight(): Int {
            val rows = if (mCompact) 1 else shown().size
            return (pad * 2 + rows * rowHeight).roundToInt()
        }

        fun add(refresh: Float, values: FloatArray) {
            mRefresh = refresh
            // Exponential smoothing by time, so it behaves the same at any
            // update rate: the number settles in ~0.6 s, the graph in ~0.15 s.
            val dt = 1f / mRateHz
            val aShown = 1f - exp(-dt / SHOWN_TAU_S)
            val aGraph = 1f - exp(-dt / GRAPH_TAU_S)
            for (i in ROWS.indices) {
                val v = if (values[i].isNaN()) mCurrent[i] else values[i]
                mCurrent[i] = v
                val first = mEma[i].isNaN()
                mGraph[i] = if (first) v else mGraph[i] + aGraph * (v - mGraph[i])
                mEma[i] = if (first) v else mEma[i] + aShown * (v - mEma[i])
                // Hysteresis keeps 119/120 from flickering.
                val step = if (isWatts(i)) 0.1f else 1f
                if (first || abs(mEma[i] - mShown[i]) >= 0.75f * step) {
                    mShown[i] = (mEma[i] / step).roundToInt() * step
                }
                mHistory[i][mHead] = mGraph[i]
            }
            mHead = (mHead + 1) % mPoints
            if (mCount < mPoints) mCount++
            invalidate()
        }

        private fun isWatts(i: Int) = ROWS[i] == ROW_INPUT || ROWS[i] == ROW_BATTERY
        private fun signed(i: Int) = ROWS[i] == ROW_BATTERY

        /**
         * Graph scale: the refresh rate, 100 %, or the window's peak in 5 W
         * steps. The battery graph is symmetric around 0: charging above.
         */
        private fun max(i: Int): Float = when {
            ROWS[i] == ROW_FPS -> maxOf(mRefresh, 1f)
            isWatts(i) -> {
                var peak = 0f
                for (v in mHistory[i]) peak = maxOf(peak, abs(v))
                maxOf(10f, ceil(peak / 5f) * 5f)
            }
            else -> 100f
        }

        /** Green when the load is light or the frame rate keeps up, red when not. */
        private fun color(i: Int, value: Float): Int {
            if (mColors[i] != 0) return mColors[i]
            val good = when {
                ROWS[i] == ROW_FPS -> value / maxOf(mRefresh, 1f)
                ROWS[i] == ROW_INPUT -> return GREEN
                ROWS[i] == ROW_BATTERY -> return if (value >= 0f) GREEN else RED
                else -> 1f - value / 100f
            }
            return when {
                good >= 0.9f -> GREEN
                good >= 0.6f -> Color.rgb(250, 200, 70)
                good >= 0.35f -> Color.rgb(250, 140, 60)
                else -> RED
            }
        }

        private fun name(i: Int) = when (ROWS[i]) {
            ROW_FPS -> "FPS"
            ROW_CPU -> "CPU"
            ROW_GPU -> "GPU"
            ROW_RAM -> "RAM"
            ROW_INPUT -> "IN"
            else -> "BAT"
        }

        /** The number as shown: frame rate and percentages whole, watts with a decimal. */
        private fun valueText(i: Int, value: Float) = when {
            ROWS[i] == ROW_FPS -> "${value.roundToInt()}"
            isWatts(i) -> String.format(java.util.Locale.ROOT, "%.1f W", abs(value))
            else -> "${value.roundToInt()}%"
        }

        /** The battery sign, always green for + and red for -, whatever the row color. */
        private fun drawSign(canvas: Canvas, i: Int, value: Float, x: Float, y: Float): Float {
            if (!signed(i) || abs(value) < 0.05f) return x
            mValue.color = if (value > 0f) GREEN else RED
            val sign = if (value > 0f) "+" else "\u2212"
            canvas.drawText(sign, x, y, mValue)
            return x + mValue.measureText(sign)
        }

        override fun onDraw(canvas: Canvas) {
            mRect.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(mRect, 10 * d, 10 * d, mBackground)
            if (mCompact) drawCompact(canvas) else drawRows(canvas)
        }

        /** Compact item: label, sign slot, number in a fixed-width field, unit. */
        private fun prefix(i: Int) = if (ROWS[i] == ROW_FPS) "" else "${name(i)} "
        private fun suffix(i: Int) = when {
            ROWS[i] == ROW_FPS -> " FPS"
            isWatts(i) -> " W"
            else -> "%"
        }
        private fun number(i: Int, value: Float) = when {
            isWatts(i) -> String.format(java.util.Locale.ROOT, "%.1f", abs(value))
            else -> "${value.roundToInt()}"
        }
        /** The widest number a row can show, so the field never changes size. */
        private fun widest(i: Int) = if (isWatts(i)) "88.8" else "888"
        private fun signWidth() = maxOf(mValue.measureText("+"), mValue.measureText("\u2212"))

        /**
         * Lays the compact line out, drawing it when [canvas] is given, and
         * returns its width. Every item keeps the same width whatever its
         * value, so nothing shifts sideways when the numbers change.
         */
        private fun layoutCompact(canvas: Canvas?): Float {
            var x = pad
            val baseline = pad - mValue.ascent()
            val gap = mValue.measureText("   ")
            for (i in shown()) {
                val value = mShown[i]
                mValue.color = color(i, value)
                val label = prefix(i)
                canvas?.drawText(label, x, baseline, mValue)
                x += mValue.measureText(label)
                if (signed(i)) {
                    if (canvas != null) drawSign(canvas, i, value, x, baseline)
                    x += signWidth()
                }
                val field = mValue.measureText(widest(i))
                val text = number(i, value)
                mValue.color = color(i, value)
                canvas?.drawText(text, x + field - mValue.measureText(text), baseline, mValue)
                x += field
                val unit = suffix(i)
                canvas?.drawText(unit, x, baseline, mValue)
                x += mValue.measureText(unit) + gap
            }
            return x - gap + pad
        }

        private fun drawCompact(canvas: Canvas) {
            layoutCompact(canvas)
        }

        private fun drawRows(canvas: Canvas) {
            var top = pad
            val left = pad
            val right = width - pad
            for (i in shown()) {
                val baseline = top - mValue.ascent()
                val value = mShown[i]
                val x = drawSign(canvas, i, value, left, baseline)
                mValue.color = color(i, value)
                val text = valueText(i, value)
                canvas.drawText(text, x, baseline, mValue)
                val label = if (ROWS[i] == ROW_FPS) "FPS / ${mRefresh.roundToInt()} Hz"
                    else name(i)
                canvas.drawText(label, x + mValue.measureText(text) + 4 * d, baseline, mLabel)

                val gTop = baseline + mValue.descent() + 2 * d
                val gBottom = top + rowHeight - 4 * d
                val max = max(i) * 1.05f
                // Battery: 0 in the middle, charging above it.
                val lo = if (signed(i)) -max else 0f
                fun yOf(v: Float) = gBottom - (gBottom - gTop) * ((v - lo) / (max - lo))
                if (ROWS[i] == ROW_FPS) {
                    val y = yOf(mRefresh)
                    canvas.drawLine(left, y, right, y, mTarget)
                } else if (signed(i)) {
                    val y = yOf(0f)
                    canvas.drawLine(left, y, right, y, mTarget)
                }
                if (mCount >= 2) {
                    val step = (right - left) / (mPoints - 1)
                    val first = (mHead - mCount + mPoints) % mPoints
                    val ring = mHistory[i]
                    mPath.reset()
                    for (k in 0 until mCount) {
                        val v = ring[(first + k) % mPoints].coerceIn(lo, max)
                        val px = right - (mCount - 1 - k) * step
                        val py = yOf(v)
                        if (k == 0) mPath.moveTo(px, py) else mPath.lineTo(px, py)
                    }
                    mLine.color = color(i, value)
                    canvas.drawPath(mPath, mLine)
                }
                top += rowHeight
            }
        }
    }
}

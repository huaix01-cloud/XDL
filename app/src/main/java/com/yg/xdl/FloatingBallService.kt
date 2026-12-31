package com.yg.xdl

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.yg.xdl.ui.FanOverlayView
import com.yg.xdl.ui.FloatingBallView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 悬浮球的 UI 状态（Compose state，由 Service 持有并直接驱动窗口） */
class BallState {
    /** 逻辑上菜单是否展开（动画目标 / 自动收起计时依据） */
    var expanded by mutableStateOf(false)
    /** 窗口当前是否全屏；收起动画期间保持 true，播完再缩回小球窗口 */
    var windowFull by mutableStateOf(false)
    var dragging by mutableStateOf(false)
    var sideRight by mutableStateOf(true)
    /** 球心在整块屏幕坐标里的位置（px） */
    var ballCx by mutableFloatStateOf(0f)
    var ballCy by mutableFloatStateOf(0f)
    var screenW by mutableFloatStateOf(0f)
    var screenH by mutableFloatStateOf(0f)
    var insetTop by mutableFloatStateOf(0f)
    var insetBottom by mutableFloatStateOf(0f)
    /** 每次交互 +1，展开状态下用它重置自动收起计时 */
    var touchTick by mutableIntStateOf(0)

    // ---------- 悬浮窗内「粘贴解析」面板（不跳转 App，直接在悬浮窗里解析并下载）
    /** 面板是否显示（显示时窗口为全屏且可获焦，以便读取剪贴板和响应返回键） */
    var panelVisible by mutableStateOf(false)
    /** 0=读取剪贴板/解析中 1=解析成功 2=失败 */
    var panelStage by mutableIntStateOf(0)
    /** 进入面板后可重试的原始文本（来自剪贴板） */
    var panelQuery by mutableStateOf("")
    /** 解析结果；解析失败或解析中为 null */
    var panelResult by mutableStateOf<TweetResult?>(null)
    /** 失败提示 */
    var panelError by mutableStateOf("")

    // ---------- 扇形菜单的局部窗口（按 PR59 思路：窗口 = 所有快捷项 + 球的紧包围盒）
    var fanWinX by mutableFloatStateOf(0f)
    var fanWinY by mutableFloatStateOf(0f)
    var fanWinW by mutableFloatStateOf(0f)
    var fanWinH by mutableFloatStateOf(0f)
    /** 扇形各快捷项圆心（屏幕坐标 px）：由 Service 按弦长/屏内可行性统一算出，Compose 只负责画 */
    var fanCenters by mutableStateOf<List<Pair<Float, Float>>>(emptyList())
}

/**
 * 悬浮球常驻服务：
 *  - 前台服务（specialUse）+ TYPE_APPLICATION_OVERLAY 窗口 = 置顶显示在所有应用上层
 *  - 收起时窗口只有 68dp 大小（不挡下面 App 的触摸）
 *  - 展开时窗口变成全屏透明层：菜单外任意处点击都会收起（"点击外部收起"）
 *  - 拖动实时改窗口坐标，松手吸附到最近一侧边缘（"拖拽吸附"）
 */
class FloatingBallService : Service(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    val state = BallState()

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private lateinit var wm: WindowManager
    private var composeView: ComposeView? = null
    private var fanView: ComposeView? = null
    private var fanAttached = false
    private var fanParams: WindowManager.LayoutParams? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false
    private var snapJob: Job? = null
    private var panelJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val density: Float get() = resources.displayMetrics.density
    private val ballSizePx: Float get() = BALL_SIZE_DP * density
    private val windowSizePx: Float get() = WINDOW_SIZE_DP * density
    private val verticalPadPx: Float get() = VERTICAL_PAD_DP * density
    private val edgeMarginPx: Float get() = EDGE_MARGIN_DP * density

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        ensureChannel()
        readMetrics()
        restorePosition()

        // 扇形覆盖层窗口：始终垫在小球窗口下方；收起时缩成 1×1 且不可触摸。
        // 这样展开/收起只改扇形窗口，小球窗口尺寸与坐标完全不动，点击不会再上下抽动。
        val fv = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingBallService)
            setViewTreeSavedStateRegistryOwner(this@FloatingBallService)
            setViewTreeViewModelStoreOwner(this@FloatingBallService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(this@FloatingBallService))
            setContent {
                val dark = effectiveDark(androidx.compose.foundation.isSystemInDarkTheme())
                XdlTheme(dark = dark, dynamic = Settings.dynamicColor) {
                    FanOverlayView(service = this@FloatingBallService)
                }
            }
        }
        fv.setOnTouchListener { _, ev ->
            if (ev.action == android.view.MotionEvent.ACTION_OUTSIDE) {
                if (state.expanded) {
                    collapse()
                    true
                } else false
            } else false
        }
        fanView = fv
        val flp = buildFanParams(false)
        fanParams = flp
        runCatching { wm.addView(fv, flp) }
            .onSuccess { fanAttached = true }
            .onFailure { Log.w("BALL", "添加扇形窗口失败: ${'$'}{it.message}") }

        val cv = ComposeView(this).apply {            setViewTreeLifecycleOwner(this@FloatingBallService)
            setViewTreeSavedStateRegistryOwner(this@FloatingBallService)
            setViewTreeViewModelStoreOwner(this@FloatingBallService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(this@FloatingBallService))
            setContent {
                val dark = effectiveDark(androidx.compose.foundation.isSystemInDarkTheme())
                XdlTheme(dark = dark, dynamic = Settings.dynamicColor) {
                    FloatingBallView(service = this@FloatingBallService)
                }
            }
        }
        // 面板窗口可获焦时拦截返回键：返回=关闭面板
        cv.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP && state.panelVisible) {
                closePanel()
                true
            } else false
        }
        // 局部窗口外的触摸（FLAG_WATCH_OUTSIDE_TOUCH）→ 收起扇形 / 关闭解析面板
        cv.setOnTouchListener { _, ev ->
            if (ev.action == android.view.MotionEvent.ACTION_OUTSIDE) {
                if (state.panelVisible) {
                    closePanel()
                    true
                } else if (state.expanded) {
                    collapse()
                    true
                } else false
            } else false
        }
        composeView = cv
        params = buildParams(WinMode.BALL)
        runCatching { wm.addView(cv, params) }
            .onSuccess {
                attached = true
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
                Log.i("BALL", "悬浮球已显示 位置=(${state.ballCx.toInt()},${state.ballCy.toInt()}) 屏=${state.screenW.toInt()}x${state.screenH.toInt()} 侧=${if (state.sideRight) "R" else "L"}")
            }
            .onFailure {
                Log.e("BALL", "添加悬浮窗失败", it)
                stopSelf()
            }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.ballEnabled || !FloatingBall.canDraw(this)) {
            Log.w("BALL", "未启用或无悬浮窗权限，服务退出")
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        runCatching {
            ServiceCompat.startForeground(this, NOTI_ID, buildNotification(), type)
        }.onFailure { Log.w("BALL", "startForeground 失败: ${it.message}") }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 旋转 / 分屏变化：收起菜单、重新按新屏幕尺寸贴边
        val wasExpanded = state.expanded
        state.expanded = false
        panelJob?.cancel()
        state.panelVisible = false
        state.panelStage = 0
        state.panelResult = null
        state.panelError = ""
        state.panelQuery = ""
        state.windowFull = false
        applyFanWindow(false)
        applyWindow(WinMode.BALL)
        snapJob?.cancel()
        readMetrics()
        restorePosition()
        Log.i("BALL", "屏幕变化 重新贴边=(${state.ballCx.toInt()},${state.ballCy.toInt()}) 原展开=$wasExpanded")
    }

    override fun onDestroy() {
        running = false
        snapJob?.cancel()
        scope.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        runCatching { if (fanAttached && fanView != null) wm.removeView(fanView) }
        fanView = null
        fanAttached = false
        runCatching { if (attached && composeView != null) wm.removeView(composeView) }
        composeView = null
        attached = false
        store.clear()
        Log.i("BALL", "悬浮球服务已停止")
        super.onDestroy()
    }

    // ------------------------------------------------------------------ 屏幕度量 / 位置

    private fun readMetrics() {
        val dm = resources.displayMetrics
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val m = wm.currentWindowMetrics
            val b = m.bounds
            val ins = m.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            state.screenW = b.width().toFloat()
            state.screenH = b.height().toFloat()
            state.insetTop = ins.top.toFloat()
            state.insetBottom = ins.bottom.toFloat()
        } else {
            val real = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(real)
            state.screenW = real.widthPixels.toFloat()
            state.screenH = real.heightPixels.toFloat()
            val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
            state.insetTop = (if (resId > 0) resources.getDimensionPixelSize(resId) else (24 * dm.density).toInt()).toFloat()
            state.insetBottom = 0f
        }
    }

    private val restX: Float
        get() = if (state.sideRight) state.screenW - (ballSizePx / 2f + edgeMarginPx)
        else (ballSizePx / 2f + edgeMarginPx)

    private val minCy: Float get() = state.insetTop + ballSizePx / 2f + verticalPadPx
    private val maxCy: Float get() = (state.screenH - state.insetBottom - ballSizePx / 2f - verticalPadPx).coerceAtLeast(minCy)

    private fun restorePosition() {
        val right = Settings.ballSide != "L"
        val y = minCy + (maxCy - minCy) * Settings.ballYFraction
        state.sideRight = right
        state.ballCx = if (right) state.screenW - (ballSizePx / 2f + edgeMarginPx) else (ballSizePx / 2f + edgeMarginPx)
        state.ballCy = y.coerceIn(minCy, maxCy)
    }

    private fun savePosition() {
        val right = state.ballCx >= state.screenW / 2f
        val span = maxCy - minCy
        val frac = if (span > 0f) ((state.ballCy - minCy) / span).coerceIn(0f, 1f) else 0.5f
        Settings.updateBallSide(if (right) "R" else "L")
        Settings.updateBallYFraction(frac)
    }

    // ------------------------------------------------------------------ 窗口

    private enum class WinMode { BALL, PANEL }

    /** 仅测量并返回窗口参数（BALL 模式也用于初始 addView） */
    private fun buildParams(mode: WinMode): WindowManager.LayoutParams {
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val lp = when (mode) {
            WinMode.BALL -> {
                val size = windowSizePx.roundToInt()
                WindowManager.LayoutParams(
                    size, size,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or base or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    x = (state.ballCx - size / 2f).roundToInt()
                    y = (state.ballCy - size / 2f).roundToInt()
                }
            }
            WinMode.PANEL -> {
                // 紧凑卡片窗口：宽度最多 320dp、高度包裹内容；可获焦以读取剪贴板
                val w = minOf(320f * density, state.screenW - 16f * density).roundToInt()
                val topY = (state.ballCy - 150f * density)
                    .coerceIn(state.insetTop + 16f * density, (state.screenH - 380f * density).coerceAtLeast(state.insetTop + 16f * density))
                WindowManager.LayoutParams(
                    w, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    base or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    x = ((state.screenW - w) / 2f).roundToInt()
                    y = topY.roundToInt()
                }
            }
        }
        lp.gravity = Gravity.TOP or Gravity.START
        lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        lp.setTitle("XDL FloatingBall")
        return lp
    }

    /**
     * 计算扇形快捷项的圆心（屏幕坐标 px），复刻 PR59 的几何思路：
     *  - 张角从 44°×(n-1) 往下退，退到「每项都完整落在屏内」为止；
     *  - 半径按相邻弦长定：2R·sin(step/2) ≥ 项直径 + 间隙，且不小于设计半径 96dp；
     *  - 以 0.5° 粒度扫一周，取离「朝屏幕中心方向」最近的可行角度；
     *  - 极端情况（角落+项很多）保持最小张角逐项夹进屏内，宁可略叠也不错位到屏外。
     */
    private fun computeFanCenters(): List<Pair<Float, Float>> {
        val n = 3
        val screenW = state.screenW
        val screenH = state.screenH
        val itemPx = FAN_ITEM_DP * density
        val gapPx = FAN_GAP_DP * density
        val half = itemPx / 2f
        val designR = FAN_DESIGN_RADIUS_DP * density
        val cx = state.ballCx
        val cy = state.ballCy
        val topBound = half + state.insetTop
        val bottomBound = screenH - half - state.insetBottom
        val dirDeg = Math.toDegrees(
            kotlin.math.atan2((screenH / 2f - cy).toDouble(), (screenW / 2f - cx).toDouble())
        ).toFloat()
        val out = ArrayList<Pair<Float, Float>>(n)

        fun radiusFor(step: Float): Float = maxOf(
            designR,
            (itemPx + gapPx) / (2f * kotlin.math.sin(Math.toRadians((step / 2f).toDouble())).toFloat())
        )

        var span = minOf(180f, FAN_STEP_DEG * (n - 1))
        var found = false
        while (span >= FAN_SPAN_MIN && !found) {
            val step = span / (n - 1)
            val r = radiusFor(step)
            var best: List<Pair<Float, Float>>? = null
            var bestDev = Float.MAX_VALUE
            var k = 0
            while (k < 720) {
                val c = dirDeg - 180f + k * 0.5f
                val pts = ArrayList<Pair<Float, Float>>(n)
                var ok = true
                for (i in 0 until n) {
                    val a = Math.toRadians((c - span / 2f + step * i).toDouble())
                    val x = cx + r * kotlin.math.cos(a).toFloat()
                    val y = cy + r * kotlin.math.sin(a).toFloat()
                    if (x < half || x > screenW - half || y < topBound || y > bottomBound) {
                        ok = false
                        break
                    }
                    pts.add(x to y)
                }
                if (ok) {
                    var dev = ((c - dirDeg) % 360f + 360f) % 360f
                    if (dev > 180f) dev = 360f - dev
                    if (dev < bestDev) {
                        bestDev = dev
                        best = pts
                    }
                }
                k++
            }
            if (best != null) {
                out.addAll(best)
                found = true
            } else {
                span -= FAN_SPAN_STEP
            }
        }
        if (!found) {
            val step = 24f / (n - 1)
            val r = radiusFor(step)
            for (i in 0 until n) {
                val a = Math.toRadians((dirDeg - 12f + step * i).toDouble())
                val x = (cx + r * kotlin.math.cos(a).toFloat()).coerceIn(half, screenW - half)
                val y = (cy + r * kotlin.math.sin(a).toFloat()).coerceIn(topBound, bottomBound.coerceAtLeast(topBound))
                out.add(x to y)
            }
        }
        return out
    }

    /** 扇形覆盖层窗口参数：紧包围 3 个快捷项 + 球心滑出起点；收起时缩成 1×1 且不可触摸 */
    private fun buildFanParams(active: Boolean): WindowManager.LayoutParams {
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!active) {
            return WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or base or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }
        }
        val centers = computeFanCenters()
        state.fanCenters = centers
        val half = FAN_ITEM_DP * density / 2f
        val gap = FAN_GAP_DP * density
        val pad = half + gap
        val ballHalf = ballSizePx / 2f + gap * 0.5f
        var minX = state.ballCx - ballHalf
        var minY = state.ballCy - ballHalf
        var maxX = state.ballCx + ballHalf
        var maxY = state.ballCy + ballHalf
        for ((x, y) in centers) {
            minX = minOf(minX, x - pad)
            minY = minOf(minY, y - pad)
            maxX = maxOf(maxX, x + pad)
            maxY = maxOf(maxY, y + pad)
        }
        val x0 = minX.coerceAtLeast(0f)
        val y0 = minY.coerceAtLeast(0f)
        val x1 = maxX.coerceAtMost(state.screenW)
        val y1 = maxY.coerceAtMost(state.screenH)
        val w = (x1 - x0).coerceAtLeast(windowSizePx).roundToInt()
        val h = (y1 - y0).coerceAtLeast(windowSizePx).roundToInt()
        state.fanWinX = x0
        state.fanWinY = y0
        state.fanWinW = w.toFloat()
        state.fanWinH = h.toFloat()
        return WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or base or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = x0.roundToInt()
            y = y0.roundToInt()
        }
    }

    /** 显示/隐藏扇形覆盖层；小球窗口从不改动，所以主球不会因窗口重排而抽动 */
    private fun applyFanWindow(active: Boolean) {
        val v = fanView ?: return
        val lp = buildFanParams(active)
        fanParams = lp
        if (fanAttached) {
            runCatching { wm.updateViewLayout(v, lp) }
                .onFailure { Log.w("BALL", "更新扇形窗口失败: ${'$'}{it.message}") }
        }
    }
    private fun applyWindow(mode: WinMode) {        val v = composeView ?: return
        state.windowFull = mode != WinMode.BALL
        val lp = buildParams(mode)
        params = lp
        if (attached) runCatching { wm.updateViewLayout(v, lp) }.onFailure { Log.w("BALL", "更新窗口失败: ${it.message}") }
    }
    /** 拖动时实时把收起态的小窗口挪到球心位置 */
    fun moveCollapsedWindow() {
        if (state.windowFull) return
        val v = composeView ?: return
        val lp = params ?: return
        val size = windowSizePx
        lp.x = (state.ballCx - size / 2f).roundToInt()
        lp.y = (state.ballCy - size / 2f).roundToInt()
        if (attached) runCatching { wm.updateViewLayout(v, lp) }
    }

    // ------------------------------------------------------------------ 交互

    fun expand() {
        if (state.expanded || state.panelVisible) return
        snapJob?.cancel()
        state.sideRight = state.ballCx >= state.screenW / 2f
        state.expanded = true
        state.windowFull = true
        state.touchTick++
        applyFanWindow(true)
        Log.i("BALL", "展开扇形菜单 侧=${if (state.sideRight) "R" else "L"} 球心=(${state.ballCx.toInt()},${state.ballCy.toInt()})")
    }

    fun collapse() {
        if (!state.expanded) return
        state.expanded = false
        Log.i("BALL", "收起扇形菜单")
        scope.launch {
            delay(COLLAPSE_ANIM_MS)
            if (!state.expanded && !state.panelVisible) {
                state.windowFull = false
                applyFanWindow(false)
            }
        }
    }

    fun onDragStart() {
        snapJob?.cancel()
        state.dragging = true
    }

    fun onDrag(dx: Float, dy: Float) {
        val half = ballSizePx / 2f
        val minX = half + 1f
        val maxX = state.screenW - half - 1f
        state.ballCx = (state.ballCx + dx).coerceIn(minX, maxX)
        state.ballCy = (state.ballCy + dy).coerceIn(minCy, maxCy)
        moveCollapsedWindow()
    }

    fun onDragEnd() {
        state.dragging = false
        snapToEdge()
    }

    /** 松手吸附：水平方向弹到最近一侧边缘，纵向保持不动 */
    private fun snapToEdge() {
        val right = state.ballCx >= state.screenW / 2f
        state.sideRight = right
        val targetX = restX
        val targetY = state.ballCy.coerceIn(minCy, maxCy)
        savePosition()
        snapJob?.cancel()
        snapJob = scope.launch {
            // 服务协程没有 Compose 的 MonotonicFrameClock，这里用时间插值做吸附动画（带轻微回弹）
            val sx = state.ballCx
            val sy = state.ballCy
            val durMs = 200L
            val begin = android.os.SystemClock.uptimeMillis()
            while (true) {
                val t = ((android.os.SystemClock.uptimeMillis() - begin) / durMs.toFloat()).coerceIn(0f, 1f)
                // HyperOS 风格的平滑减速吸附：不冲过头、不回弹
                val ease = 1f - (1f - t) * (1f - t) * (1f - t)
                state.ballCx = sx + (targetX - sx) * ease
                state.ballCy = sy + (targetY - sy) * ease
                moveCollapsedWindow()
                if (t >= 1f) break
                delay(16)
            }
            state.ballCx = targetX
            state.ballCy = targetY
            moveCollapsedWindow()
            Log.i("BALL", "吸附 ${if (right) "右" else "左"}缘 y=${targetY.toInt()} 比例=${Settings.ballYFraction}")
        }
    }

    /** 扇形菜单动作；由 Compose 按钮点击后回调 */
    fun performAction(action: String) {
        state.touchTick++
        Log.i("BALL", "快捷动作 $action")
        when (action) {
            FloatingBall.ACTION_PASTE_PARSE -> openParsePanel()
            FloatingBall.ACTION_TASKS -> {
                collapse()
                FloatingBall.openApp(this, tab = FloatingBall.TAB_TASKS)
            }
            FloatingBall.ACTION_PAUSE_TOGGLE -> {
                if (DownloadCenter.paused) {
                    DownloadCenter.resumeAll()
                    toast("已继续下载")
                } else {
                    DownloadCenter.pauseAll()
                    toast("已暂停排队中的任务")
                }
            }
        }
    }

    // ------------------------------------------------------------------ 悬浮窗内解析面板

    /**
     * 打开悬浮窗解析面板：不跳转 XDL 主界面。
     * 面板窗口设为可获焦（去掉 FLAG_NOT_FOCUSABLE），Android 10+ 才能读到剪贴板；先读剪贴板再在 IO 线程解析。
     */
    fun openParsePanel() {
        snapJob?.cancel()
        panelJob?.cancel()
        state.expanded = false
        state.panelVisible = true
        state.panelStage = 0
        state.panelQuery = ""
        state.panelResult = null
        state.panelError = ""
        state.windowFull = true
        state.touchTick++
        applyFanWindow(false)
        applyWindow(WinMode.PANEL)
        Log.i("BALL", "打开解析面板")
        panelJob = scope.launch {
            // 等悬浮窗拿到窗口焦点，否则系统会拒绝读剪贴板
            delay(220)
            val raw = readClipboardText()
            if (raw.isNullOrBlank()) {
                state.panelStage = 2
                state.panelError = "剪贴板里没有文字，请先复制链接后再试"
                Log.w("BALL", "面板读取剪贴板为空/被拒")
                return@launch
            }
            startPanelParse(raw.trim())
        }
    }

    /** 面板内「重新读取剪贴板」 */
    fun rereadClipboardForPanel() {
        if (!state.panelVisible) return
        panelJob?.cancel()
        state.panelStage = 0
        state.panelResult = null
        state.panelError = ""
        state.panelQuery = ""
        panelJob = scope.launch {
            delay(120)
            val raw = readClipboardText()
            if (raw.isNullOrBlank()) {
                state.panelStage = 2
                state.panelError = "剪贴板里没有文字，请先复制链接后再试"
                return@launch
            }
            startPanelParse(raw.trim())
        }
    }

    /** 面板内重试上次解析的文本 */
    fun retryPanelParse() {
        val q = state.panelQuery
        if (q.isNotBlank()) startPanelParse(q)
        else rereadClipboardForPanel()
    }

    private fun startPanelParse(text: String) {
        panelJob?.cancel()
        state.panelQuery = text
        state.panelStage = 0
        state.panelError = ""
        state.panelResult = null
        Log.i("BALL", "面板开始解析 文本=${text.take(60).replace("\n", " ")}")
        panelJob = scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) { Parser.parse(text, Settings.effectiveQuality) }
            }
            res.onSuccess { r ->
                NetWatch.noteReachable()
                state.panelResult = r
                if (r.media.isEmpty()) {
                    state.panelStage = 2
                    state.panelError = "这条链接没有可下载的媒体"
                } else {
                    state.panelStage = 1
                    Settings.addRecent(text)
                }
                Log.i("BALL", "面板解析成功 @${r.handle} 媒体=${r.media.size}")
            }.onFailure { e ->
                state.panelStage = 2
                state.panelError = e.message ?: "解析失败"
                Log.w("BALL", "面板解析失败: ${e.message}")
            }
        }
    }

    private fun readClipboardText(): String? = runCatching {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip ?: return@runCatching null
        (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).coerceToText(this)?.toString() }
            .firstOrNull { it.isNotBlank() }
    }.onFailure { Log.w("BALL", "读取剪贴板异常: ${it.message}") }.getOrNull()

    /** 面板内点「下载」：把解析出的全部媒体入队，随后收起面板回到小球 */
    fun panelDownloadAll() {
        val r = state.panelResult ?: return
        if (r.media.isEmpty()) return
        val label = Settings.effectiveQuality.label
        r.media.forEachIndexed { i, m ->
            DownloadCenter.enqueue(
                platform = r.platform,
                handle = r.handle,
                tweetId = r.id,
                media = m,
                index = i,
                qualityLabel = label
            )
        }
        Log.i("BALL", "面板下载全部 @${r.handle} x${r.media.size}")
        toast("已加入队列 ${r.media.size} 个，点悬浮球「下载列表」查看")
        closePanel()
    }

    /** 关闭解析面板并恢复成贴边小球 */
    fun closePanel() {
        if (!state.panelVisible) return
        panelJob?.cancel()
        state.panelVisible = false
        state.windowFull = false
        Log.i("BALL", "关闭解析面板")
        applyWindow(WinMode.BALL)
    }

    private fun toast(msg: String) {
        runCatching { Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    // ------------------------------------------------------------------ 通知

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, "悬浮球", NotificationManager.IMPORTANCE_LOW).apply {
            description = "悬浮球常驻时的低优先级通知"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_arrow_downward)
        .setContentTitle("XDL 悬浮球运行中")
        .setContentText("点按悬浮球展开快捷菜单")
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        .build()

    companion object {
        const val CHANNEL_ID = "xdl_floating_ball"
        const val NOTI_ID = 1002

        /** 球直径 48dp：参考 apx-android PR59 的 HyperOS 快捷球 */
        private const val BALL_SIZE_DP = 48f
        private const val WINDOW_SIZE_DP = 56f
        /** 扇形快捷项直径 52dp（只给图标、不给文字，同 HyperOS 快捷球） */
        const val FAN_ITEM_DP = 52f
        /** 扇形设计半径 96dp；相邻太挤时按弦长公式自动放大 */
        private const val FAN_DESIGN_RADIUS_DP = 96f
        /** 快捷项之间至少留 10dp 间隙 */
        private const val FAN_GAP_DP = 10f
        /** 相邻两项的设计圆心角 44°（3 项总张角 88°） */
        private const val FAN_STEP_DEG = 44f
        private const val FAN_SPAN_MIN = 10f
        private const val FAN_SPAN_STEP = 2.5f
        private const val EDGE_MARGIN_DP = 2f
        private const val VERTICAL_PAD_DP = 8f
        /** 收起动画 120ms，窗口晚 10ms 缩回，避免动画被裁掉 */
        private const val COLLAPSE_ANIM_MS = 130L

        @Volatile
        var running: Boolean = false
            private set

        fun start(ctx: Context) {
            val app = ctx.applicationContext
            if (!FloatingBall.canDraw(app)) {
                Log.w("BALL", "没有悬浮窗权限，未启动")
                return
            }
            runCatching {
                ContextCompat.startForegroundService(app, Intent(app, FloatingBallService::class.java))
            }.onFailure { Log.w("BALL", "启动悬浮球服务失败: ${it.message}") }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.applicationContext.stopService(Intent(ctx.applicationContext, FloatingBallService::class.java)) }
        }
    }
}

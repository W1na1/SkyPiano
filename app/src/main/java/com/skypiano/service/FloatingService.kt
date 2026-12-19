package com.skypiano.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.IBinder
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.skypiano.data.CoordsStore
import com.skypiano.data.PianoCoords
import com.skypiano.playback.PlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 悬浮控制服务：
 *  - 可拖动控制条（⏮ ▶/⏸ ⏭ ■ / 测试 校准 最小化 ✕），盖在光遇上方控制播放
 *  - 可最小化为悬浮球，单击球恢复控制条，拖动球只移动
 *  - 收到 ACTION_CALIBRATE 时显示全屏透明校准层，直接在光遇琴键上取坐标
 */
class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var coordsStore: CoordsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var coords: PianoCoords? = null

    private var barView: DraggableBar? = null
    private lateinit var barParams: WindowManager.LayoutParams
    private var titleView: TextView? = null
    private var progressView: TextView? = null
    private var playBtn: TextView? = null

    private var ballView: TextView? = null
    private lateinit var ballParams: WindowManager.LayoutParams
    private var ballPlaying: Boolean? = null

    private var calibView: CalibrateOverlayView? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        coordsStore = CoordsStore(applicationContext)
        createChannel()

        scope.launch {
            coordsStore.coords.collect { c ->
                coords = c
                if (c != null) PlayerEngine.updateCoords(c)
                updateBar()
            }
        }
        scope.launch { PlayerEngine.state.collect { updateBar() } }
        scope.launch { PlayerEngine.progress.collect { updateBar() } }
        scope.launch { PlayerEngine.title.collect { updateBar() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        enterForeground()
        if (intent?.action == ACTION_CALIBRATE) {
            showCalibrate()
        } else {
            showBar()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** 横竖屏切换后把悬浮条/悬浮球重新夹回屏幕范围内，避免跑到屏幕外拖不回来 */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val screen = screenSize()
        barView?.let { bar ->
            val maxX = (screen.x - bar.width).coerceAtLeast(0)
            val maxY = (screen.y - bar.height).coerceAtLeast(0)
            val nx = barParams.x.coerceIn(0, maxX)
            val ny = barParams.y.coerceIn(0, maxY)
            if (nx != barParams.x || ny != barParams.y) {
                barParams.x = nx
                barParams.y = ny
                runCatching { windowManager.updateViewLayout(bar, barParams) }
            }
        }
        ballView?.let { ball ->
            val size = dp(BALL_DP)
            val maxX = (screen.x - size).coerceAtLeast(0)
            val maxY = (screen.y - size).coerceAtLeast(0)
            val nx = ballParams.x.coerceIn(0, maxX)
            val ny = ballParams.y.coerceIn(0, maxY)
            if (nx != ballParams.x || ny != ballParams.y) {
                ballParams.x = nx
                ballParams.y = ny
                runCatching { windowManager.updateViewLayout(ball, ballParams) }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        closeCalibrate()
        barView?.let { runCatching { windowManager.removeView(it) } }
        barView = null
        titleView = null
        progressView = null
        playBtn = null
        ballView?.let { runCatching { windowManager.removeView(it) } }
        ballView = null
        super.onDestroy()
    }

    // ---------------- 前台通知 ----------------

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "自动弹琴控制",
            NotificationManager.IMPORTANCE_LOW
        )
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }

    private fun enterForeground() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("光遇自动弹琴")
            .setContentText("悬浮窗控制运行中")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    // ---------------- 控制条 ----------------

    private fun showBar() {
        if (barView != null) return
        // 若当前是悬浮球状态，先移除球再展开控制条
        ballView?.let { runCatching { windowManager.removeView(it) } }
        ballView = null

        val bar = DraggableBar(this) { dx, dy -> dragBarBy(dx, dy) }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(6))
            elevation = dp(6).toFloat()
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xF21B3350.toInt(), 0xF22A4A73.toInt())
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), 0x80F2B84B.toInt())
            }
        }

        // 第一行：曲名（含序号）+ 进度百分比（仅显示）
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "未加载乐谱"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(150)
            setPadding(dp(6), dp(4), dp(4), dp(4))
        }
        titleView = title
        val progress = TextView(this).apply {
            text = ""
            setTextColor(0xFFF2B84B.toInt())
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        progressView = progress
        row1.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        row1.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // 第二行：控制按钮
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val play = makeBtn("▶", accent = true) { togglePlay() }
        playBtn = play
        val prev = makeBtn("⏮") { skip(-1) }
        val next = makeBtn("⏭") { skip(+1) }
        val stop = makeBtn("■") { PlayerEngine.stop() }
        val test = makeBtn("测试") { testLayout() }
        val calibrate = makeBtn("校准") { showCalibrate() }
        val minimize = makeBtn("最小化") { minimize() }
        val close = makeBtn("✕") { closeAll() }
        listOf(prev, play, next, stop, test, calibrate, minimize, close).forEach { v ->
            row2.addView(
                v,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = dp(2) }
            )
        }

        bar.addView(row1)
        bar.addView(row2)

        barParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(72)
        }

        windowManager.addView(bar, barParams)
        barView = bar
        updateBar()
    }

    private fun makeBtn(label: String, accent: Boolean = false, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(dp(9), dp(6), dp(9), dp(6))
        if (accent) {
            // 播放键：暖金渐变圆形高亮
            setTextColor(0xFF1F2D3D.toInt())
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFF8CC74.toInt(), 0xFFE39B2F.toInt())
            ).apply { cornerRadius = dp(12).toFloat() }
        } else {
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0x26FFFFFF)
                setStroke(dp(1), 0x33FFFFFF)
            }
        }
        setOnClickListener { onClick() }
    }

    /** 拖动控制条，并限制在屏幕范围内 */
    private fun dragBarBy(dx: Int, dy: Int) {
        val bar = barView ?: return
        val size = screenSize()
        barParams.x = (barParams.x + dx).coerceIn(0, (size.x - bar.width).coerceAtLeast(0))
        barParams.y = (barParams.y + dy).coerceIn(0, (size.y - bar.height).coerceAtLeast(0))
        windowManager.updateViewLayout(bar, barParams)
    }

    private fun updateBar() {
        val t = PlayerEngine.title.value
        val p = (PlayerEngine.progress.value * 100).toInt().coerceIn(0, 100)
        val index = PlayerEngine.trackIndex
        val count = PlayerEngine.trackCount
        titleView?.text = when {
            t.isEmpty() -> "未加载乐谱"
            count > 1 -> "${index + 1}/$count  $t"
            else -> t
        }
        progressView?.text = if (t.isEmpty()) "" else "$p%"
        playBtn?.text = if (PlayerEngine.state.value == PlayerEngine.State.PLAYING) "⏸" else "▶"
        updateBall()
    }

    /** 悬浮球随播放状态换色：播放中暖金，空闲/暂停天蓝 */
    private fun updateBall() {
        val ball = ballView ?: return
        val playing = PlayerEngine.state.value == PlayerEngine.State.PLAYING
        if (ballPlaying == playing) return
        ballPlaying = playing
        ball.background = ballBackground(playing)
    }

    private fun ballBackground(playing: Boolean): Drawable {
        val colors = if (playing) {
            intArrayOf(0xFFFFD98A.toInt(), 0xFFE39B2F.toInt())
        } else {
            intArrayOf(0xFF9CC8FF.toInt(), 0xFF3E7BD6.toInt())
        }
        val outer = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), 0xCCFFFFFF.toInt())
        }
        val inner = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x33FFFFFF)
        }
        return LayerDrawable(arrayOf(outer, InsetDrawable(inner, dp(5))))
    }

    private fun togglePlay() {
        if (PlayerEngine.title.value.isEmpty()) {
            toast("请先在 App 中选择乐谱")
            return
        }
        if (PianoAccessibilityService.instance == null) {
            toast("请先开启无障碍服务")
            return
        }
        if (PlayerEngine.state.value != PlayerEngine.State.PLAYING && coords == null) {
            toast("请先完成键位校准")
            return
        }
        PlayerEngine.togglePlayPause()
    }

    private fun skip(delta: Int) {
        if (PlayerEngine.trackCount == 0) {
            toast("请先在 App 中选择乐谱")
            return
        }
        if (PianoAccessibilityService.instance == null) {
            toast("请先开启无障碍服务")
            return
        }
        if (coords == null) {
            toast("请先完成键位校准")
            return
        }
        if (delta > 0) PlayerEngine.next() else PlayerEngine.prev()
        val index = PlayerEngine.trackIndex
        val count = PlayerEngine.trackCount
        val playing = PlayerEngine.state.value == PlayerEngine.State.PLAYING
        toast("${index + 1}/$count ${PlayerEngine.title.value}" + if (playing) " · 播放中" else "")
        updateBar()
    }

    private fun testLayout() {
        val c = coords
        when {
            c == null -> toast("请先完成键位校准")
            PianoAccessibilityService.instance == null -> toast("请先开启无障碍服务")
            else -> PlayerEngine.testLayout(c)
        }
    }

    private fun closeAll() {
        PlayerEngine.clear()
        closeCalibrate()
        stopSelf()
    }

    // ---------------- 最小化为悬浮球 ----------------

    private fun minimize() {
        val bar = barView ?: return
        val posX = barParams.x
        val posY = barParams.y
        runCatching { windowManager.removeView(bar) }
        barView = null
        titleView = null
        progressView = null
        playBtn = null
        if (ballView != null) return

        val size = dp(BALL_DP)
        val screen = screenSize()
        val playing = PlayerEngine.state.value == PlayerEngine.State.PLAYING
        ballPlaying = playing
        val ball = TextView(this).apply {
            text = "♪"
            setTextColor(Color.WHITE)
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), 0x66000000)
            background = ballBackground(playing)
            elevation = dp(6).toFloat()
        }
        ballParams = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = posX.coerceIn(0, (screen.x - size).coerceAtLeast(0))
            y = posY.coerceIn(0, (screen.y - size).coerceAtLeast(0))
        }
        attachBallTouch(ball)
        windowManager.addView(ball, ballParams)
        ballView = ball
    }

    private fun expand() {
        val ball = ballView ?: return
        val posX = ballParams.x
        val posY = ballParams.y
        runCatching { windowManager.removeView(ball) }
        ballView = null
        showBar()
        val bar = barView ?: return
        val screen = screenSize()
        barParams.x = posX.coerceIn(0, (screen.x - bar.width).coerceAtLeast(0))
        barParams.y = posY.coerceIn(0, (screen.y - bar.height).coerceAtLeast(0))
        windowManager.updateViewLayout(bar, barParams)
    }

    /** 悬浮球：单击恢复控制条，拖动则只移动位置 */
    private fun attachBallTouch(ball: View) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var lastRawX = 0f
        var lastRawY = 0f
        var moved = false
        ball.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && (abs(ev.rawX - downRawX) > touchSlop || abs(ev.rawY - downRawY) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        val screen = screenSize()
                        val size = ball.width.coerceAtLeast(dp(BALL_DP))
                        ballParams.x = (ballParams.x + (ev.rawX - lastRawX).toInt())
                            .coerceIn(0, (screen.x - size).coerceAtLeast(0))
                        ballParams.y = (ballParams.y + (ev.rawY - lastRawY).toInt())
                            .coerceIn(0, (screen.y - size).coerceAtLeast(0))
                        windowManager.updateViewLayout(ball, ballParams)
                    }
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) expand()
                    true
                }
                else -> true
            }
        }
    }

    // ---------------- 校准层 ----------------

    private fun showCalibrate() {
        if (calibView != null) return
        barView?.let {
            runCatching { windowManager.removeView(it) }
            barView = null
            titleView = null
            progressView = null
            playBtn = null
        }
        ballView?.let {
            runCatching { windowManager.removeView(it) }
            ballView = null
        }
        val view = CalibrateOverlayView(
            this,
            onSave = { c ->
                scope.launch {
                    coordsStore.save(c)
                    toast("校准已保存，可在悬浮窗点『测试』核对音阶")
                    closeCalibrate()
                    showBar()
                }
            },
            onCancel = {
                closeCalibrate()
                showBar()
            }
        )
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        windowManager.addView(view, params)
        calibView = view
    }

    private fun closeCalibrate() {
        calibView?.let { runCatching { windowManager.removeView(it) } }
        calibView = null
    }

    // ---------------- 工具 ----------------

    private fun screenSize(): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            val point = Point()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealSize(point)
            point
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_CALIBRATE = "com.skypiano.action.CALIBRATE"
        private const val CHANNEL_ID = "piano_overlay"
        private const val NOTIF_ID = 1001
        private const val BALL_DP = 58

        fun startCalibrate(context: Context) {
            val intent = Intent(context, FloatingService::class.java).setAction(ACTION_CALIBRATE)
            context.startForegroundService(intent)
        }

        fun startControl(context: Context) {
            context.startForegroundService(Intent(context, FloatingService::class.java))
        }
    }
}

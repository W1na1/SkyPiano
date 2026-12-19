package com.skypiano.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.geometry.Offset
import com.skypiano.playback.PlayerEngine

/**
 * 执行层：接收播放引擎的点击请求，通过 dispatchGesture 向屏幕注入触摸手势。
 * 同一手势内的多个 Stroke 即多指同时按下（和弦）。
 */
class PianoAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        PlayerEngine.executor = PlayerEngine.Executor { points, durationMs -> tapPoints(points, durationMs) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        release()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun release() {
        if (instance === this) instance = null
        PlayerEngine.executor = null
        PlayerEngine.pause()
    }

    private fun tapPoints(points: List<Offset>, durationMs: Long): Boolean {
        if (points.isEmpty()) return false
        val builder = GestureDescription.Builder()
        val duration = durationMs.coerceAtLeast(1L)
        points.take(GestureDescription.getMaxStrokeCount()).forEach { p ->
            // 零长度路径 + 持续时间 = 在 (x, y) 按下并停留 duration 毫秒
            val path = Path().apply { moveTo(p.x, p.y) }
            builder.addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
        }
        return dispatchGesture(builder.build(), null, null)
    }

    companion object {
        @Volatile
        var instance: PianoAccessibilityService? = null
            private set

        /** 检查本应用的无障碍服务是否已在系统设置中开启 */
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, PianoAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                if (ComponentName.unflattenFromString(splitter.next()) == expected) return true
            }
            return false
        }
    }
}

package com.skypiano.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skypiano.data.RemoteSheetApi
import com.skypiano.model.Song
import java.util.Locale

/** 曲谱来源标签样式：内置（灰蓝）/ 导入（绿）/ 在线（金） */
internal data class SourceStyle(val label: String, val color: Color)

internal fun isOnlineSong(song: Song): Boolean = song.id.startsWith(RemoteSheetApi.ID_PREFIX)

internal fun sourceStyle(song: Song): SourceStyle = when {
    isOnlineSong(song) -> SourceStyle("在线", SkyGoldDeep)
    song.id.startsWith("user_") -> SourceStyle("导入", SkyGreen)
    else -> SourceStyle("内置", Color(0xFF6C8BB5))
}

internal fun songSource(song: Song): String = when {
    isOnlineSong(song) -> "在线共享谱库（SkyAutoPlayerScript）"
    song.id.startsWith("user_") -> "用户导入"
    else -> "内置谱库"
}

internal fun formatDurationMs(ms: Long): String {
    val totalSec = ms / 1000
    return "${totalSec / 60}:${String.format(Locale.US, "%02d", totalSec % 60)}"
}

/** 小胶囊标签（状态、来源等） */
@Composable
internal fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 顶部渐变区里的半透明胶囊按钮 */
@Composable
internal fun HeaderChip(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Text(
        text = text,
        color = Color.White.copy(alpha = if (enabled) 1f else 0.5f),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = if (enabled) 0.2f else 0.1f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

/** 子页面通用渐变头部：返回按钮 + 标题 + 副标题 + 右侧可选操作 */
@Composable
internal fun PageHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onAction: (() -> Unit)? = null
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(skyHeroBrush())
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                HeaderChip("← 返回", onBack)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (actionLabel != null && onAction != null) {
                HeaderChip(actionLabel, onAction, enabled = actionEnabled)
            }
        }
    }
}

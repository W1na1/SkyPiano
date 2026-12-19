package com.skypiano.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.skypiano.data.CoordsStore
import com.skypiano.data.PianoCoords
import com.skypiano.data.SongRepository
import com.skypiano.model.Song
import com.skypiano.playback.PlayerEngine
import com.skypiano.playback.TimelineBuilder
import com.skypiano.service.FloatingService
import com.skypiano.service.PianoAccessibilityService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repo: SongRepository,
    coordStore: CoordsStore,
    onOnline: () -> Unit,
    onImport: () -> Unit,
    onCalibrate: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var selected by remember { mutableStateOf<Song?>(null) }
    var accessibilityOn by remember { mutableStateOf(false) }
    var overlayOn by remember { mutableStateOf(false) }
    val coords by coordStore.coords.collectAsState(initial = null)

    // 每次回到本页面（包括从系统设置返回）都刷新权限状态和谱库
    LifecycleResumeEffect(Unit) {
        accessibilityOn = PianoAccessibilityService.isEnabled(context)
        overlayOn = Settings.canDrawOverlays(context)
        songs = repo.allSongs()
        onPauseOrDispose { }
    }

    val keyword = query.trim()
    val filtered = remember(songs, keyword) {
        if (keyword.isEmpty()) songs
        else songs.filter { s ->
            s.title.contains(keyword, ignoreCase = true) ||
                s.tags.any { it.contains(keyword, ignoreCase = true) }
        }
    }

    Box(Modifier.fillMaxSize().background(skyBackgroundBrush())) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                HomeHeader(onOnline = onOnline, onImport = onImport, onCalibrate = onCalibrate)
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    StatusCard(
                        accessibilityOn = accessibilityOn,
                        overlayOn = overlayOn,
                        calibrated = coords != null,
                        onGoAccessibility = {
                            toast(context, "请在『已下载的应用/已安装的服务』中找到 光遇自动弹琴 并开启")
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        onGoOverlay = { openOverlaySettings(context) },
                        onCalibrate = onCalibrate
                    )
                }
                item {
                    SearchField(query = query, onQueryChange = { query = it })
                }
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            Modifier
                                .fillParentMaxWidth()
                                .padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("没有找到匹配的乐谱", color = MaterialTheme.colorScheme.outline)
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { song ->
                        SongCard(song = song, onClick = { selected = song })
                    }
                }
            }
        }
    }

    selected?.let { song ->
        SongDialog(
            song = song,
            onDismiss = { selected = null },
            onDelete = {
                repo.deleteUserSong(song)
                songs = repo.allSongs()
                selected = null
                toast(context, "已删除")
            },
            onPlay = {
                val ok = startPlay(context, songs, song, coords, onCalibrate)
                if (ok) selected = null
            }
        )
    }
}

@Composable
private fun HomeHeader(onOnline: () -> Unit, onImport: () -> Unit, onCalibrate: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(skyHeroBrush())
            .statusBarsPadding()
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 22.dp)
    ) {
        Column {
            Text(
                text = "光遇自动弹琴",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "选好乐谱，剩下的交给悬浮窗",
                color = Color.White.copy(alpha = 0.82f),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderChip("在线谱库", onOnline)
                HeaderChip("导入曲谱", onImport)
                HeaderChip("键位校准", onCalibrate)
            }
        }
        Text(
            text = "♪",
            color = Color.White.copy(alpha = 0.22f),
            fontSize = 72.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp, top = 8.dp)
        )
    }
}

@Composable
private fun StatusCard(
    accessibilityOn: Boolean,
    overlayOn: Boolean,
    calibrated: Boolean,
    onGoAccessibility: () -> Unit,
    onGoOverlay: () -> Unit,
    onCalibrate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            StatusRow("无障碍服务", accessibilityOn, "去开启", onGoAccessibility)
            RowDivider()
            StatusRow("悬浮窗权限", overlayOn, "去授权", onGoOverlay)
            RowDivider()
            StatusRow("键位校准", calibrated, if (calibrated) "重新校准" else "去校准", onCalibrate)
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun StatusRow(name: String, ok: Boolean, action: String, onClick: () -> Unit) {
    val color = if (ok) SkyGreen else SkyWarn
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Pill(text = if (ok) "已就绪" else "未设置", color = color)
        Spacer(Modifier.width(6.dp))
        TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Text(action, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        placeholder = { Text("搜索乐谱：标题或标签，如 儿歌") },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
private fun SongCard(song: Song, onClick: () -> Unit) {
    val style = sourceStyle(song)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(style.color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text("♪", color = style.color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val tags = if (song.tags.isNotEmpty()) " · ${song.tags.joinToString(" ")}" else ""
                Text(
                    text = "${song.notes.size} 音符 · ${formatDurationMs(TimelineBuilder.totalDurationMs(song))}$tags",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Pill(text = style.label, color = style.color)
        }
    }
}

@Composable
private fun SongDialog(
    song: Song,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit
) {
    val style = sourceStyle(song)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(style.color.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("♪", color = style.color, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(song.title, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoLine("来源", songSource(song))
                InfoLine("时长", formatDurationMs(TimelineBuilder.totalDurationMs(song)))
                InfoLine("音符数", song.notes.size.toString())
                if (song.tags.isNotEmpty()) InfoLine("标签", song.tags.joinToString("、"))
                if (song.id.startsWith("user_")) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        Text("删除此谱", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onPlay, shape = RoundedCornerShape(14.dp)) {
                Text("准备演奏")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.outline,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .width(56.dp)
                .padding(top = 2.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun openOverlaySettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

/** 检查必备条件，把全部曲谱作为播放列表并定位到所选曲目，启动悬浮控制条。返回 true 表示已就绪。 */
private fun startPlay(
    context: Context,
    allSongs: List<Song>,
    song: Song,
    coords: PianoCoords?,
    onCalibrate: () -> Unit
): Boolean {
    if (coords == null) {
        toast(context, "请先完成键位校准")
        onCalibrate()
        return false
    }
    if (!PianoAccessibilityService.isEnabled(context)) {
        toast(context, "请先开启无障碍服务")
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
    }
    if (!Settings.canDrawOverlays(context)) {
        toast(context, "请先授予悬浮窗权限")
        openOverlaySettings(context)
        return false
    }
    val list = if (allSongs.any { it.id == song.id }) allSongs else listOf(song)
    val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
    PlayerEngine.setPlaylist(list, index, coords)
    FloatingService.startControl(context)
    toast(context, "已就绪（可切歌 ${index + 1}/${list.size}）：切到光遇，点悬浮窗 ▶ 开始")
    return true
}

private fun toast(context: Context, msg: String) {
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}

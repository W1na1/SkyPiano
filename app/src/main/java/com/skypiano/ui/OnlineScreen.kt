package com.skypiano.ui

import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skypiano.data.RemoteSheetApi
import com.skypiano.data.SongRepository
import com.skypiano.model.RemoteSheet
import kotlinx.coroutines.launch

@Composable
fun OnlineScreen(repo: SongRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val api = remember { RemoteSheetApi(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var sheets by remember { mutableStateOf<List<RemoteSheet>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fromCache by remember { mutableStateOf(false) }
    var importedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importingFile by remember { mutableStateOf<String?>(null) }

    fun refreshImported() {
        importedIds = repo.userSongs().map { it.id }.toSet()
    }

    fun loadIndex() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            runCatching { api.fetchIndex() }
                .onSuccess { res ->
                    sheets = res.sheets
                    fromCache = res.fromCache
                    if (res.fromCache) toastShort(context, "网络不可用，已使用上次缓存的索引")
                }
                .onFailure { error = it.message ?: "加载失败" }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshImported()
        loadIndex()
    }

    Box(Modifier.fillMaxSize().background(skyBackgroundBrush())) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                PageHeader(
                    title = "在线谱库",
                    subtitle = "StageGuard/SkyAutoPlayerScript 共享曲库" + if (fromCache) "（本地缓存）" else "",
                    onBack = onBack,
                    actionLabel = if (loading) "加载中" else "刷新",
                    actionEnabled = !loading,
                    onAction = { loadIndex() }
                )
            }
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("搜索在线乐谱：曲名或作者") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(Modifier.height(10.dp))

                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(12.dp))
                            Text("正在获取曲库索引…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }

                    error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = error.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                                Button(onClick = { loadIndex() }, shape = RoundedCornerShape(14.dp)) {
                                    Text("重试")
                                }
                            }
                        }
                    }

                    else -> {
                        val keyword = query.trim()
                        val filtered = remember(sheets, keyword) {
                            if (keyword.isEmpty()) sheets
                            else sheets.filter {
                                it.name.contains(keyword, ignoreCase = true) ||
                                    it.author.contains(keyword, ignoreCase = true)
                            }
                        }
                        if (filtered.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (sheets.isEmpty()) "曲库为空" else "没有找到匹配的乐谱",
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 28.dp)
                            ) {
                                items(filtered, key = { it.file }) { sheet ->
                                    val id = RemoteSheetApi.onlineId(sheet.file)
                                    val isImporting = importingFile == sheet.file
                                    OnlineSheetCard(
                                        sheet = sheet,
                                        imported = id in importedIds,
                                        importing = isImporting,
                                        onClick = {
                                            if (importingFile != null) return@OnlineSheetCard
                                            importingFile = sheet.file
                                            scope.launch {
                                                runCatching { api.fetchSong(sheet, id) }
                                                    .onSuccess { song ->
                                                        repo.saveUserSong(song)
                                                        refreshImported()
                                                        toastShort(context, "已导入：${song.title}，可在首页搜索到")
                                                    }
                                                    .onFailure { toastShort(context, "导入失败：${it.message ?: "未知错误"}") }
                                                importingFile = null
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineSheetCard(
    sheet: RemoteSheet,
    imported: Boolean,
    importing: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = !importing, onClick = onClick)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(SkyGoldDeep.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text("♪", color = SkyGoldDeep, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = sheet.name.ifBlank { sheet.file },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val author = sheet.author.ifBlank { "佚名" }
                val count = if (sheet.noteCount > 0) " · ${sheet.noteCount} 音符" else ""
                Text(
                    text = "作者：$author$count",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                importing -> CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = SkyGoldDeep
                )
                imported -> Pill("已导入", SkyGreen)
                else -> Pill("导入", SkyGoldDeep)
            }
        }
    }
}

private fun toastShort(context: Context, msg: String) {
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}

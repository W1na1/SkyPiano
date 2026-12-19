package com.skypiano.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skypiano.data.SkyStudioParser
import com.skypiano.data.SongRepository

private val SAMPLE = """[{"name":"示例曲","author":"我","bpm":120,"songNotes":[{"time":0,"key":"1Key0"},{"time":500,"key":"1Key2"},{"time":1000,"key":"1Key4"},{"time":1500,"key":"1Key0"},{"time":1500,"key":"1Key2"},{"time":1500,"key":"1Key4"},{"time":2000,"key":"1Key7"},{"time":2500,"key":"1Key9"},{"time":3000,"key":"1Key4"}]}]"""

private const val FORMAT_HELP = """格式说明（与在线共享曲库一致，即 SkyStudio 导出的曲谱内容）：
• 整段是一个 JSON 数组：[{"name":"曲名","author":"作者","songNotes":[...]}]
• songNotes 每项两个字段：time 为按下时间（毫秒，绝对时间轴），key 为琴键名 1Key0 ~ 1Key14
• 1Key0 对应最低音（本应用编号 1），1Key14 对应最高音（编号 15）
• 同一 time 出现多个 key 即同时按下的和弦
• 支持 UTF-8 或 UTF-16 文本；电脑上 SkyStudio 导出的文件可直接复制内容粘贴到这里"""

@Composable
fun ImportScreen(repo: SongRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(SAMPLE) }
    var error by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize().background(skyBackgroundBrush())) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                PageHeader(
                    title = "导入曲谱",
                    subtitle = "粘贴 SkyStudio 格式曲谱内容",
                    onBack = onBack
                )
            }
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = FORMAT_HELP,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("SkyStudio 曲谱内容（JSON）") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        runCatching { SkyStudioParser.parse(text) }
                            .onSuccess { song ->
                                val saved = repo.saveUserSong(song)
                                Toast.makeText(context, "已保存：${saved.title}", Toast.LENGTH_SHORT).show()
                                onBack()
                            }
                            .onFailure { error = it.message ?: "解析失败" }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("解析并保存", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { text = SAMPLE },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("恢复示例内容")
                }
            }
        }
    }
}

package com.skypiano.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skypiano.data.CoordsStore
import com.skypiano.service.FloatingService
import kotlinx.coroutines.launch

private const val GUIDE = """校准方法：
1. 点下方『开始悬浮校准』，屏幕上会出现一个透明校准层。
2. 打开光遇，横屏进入钢琴界面并保持横屏。
3. 按校准层顶部提示，先点 1 号键（最低音）的中心，再点 15 号键（最高音）的中心。
4. 核对蓝色圆点是否对准 15 个琴键，没问题点『保存』。
5. 回到悬浮控制条点『测试』，会从 1 到 15 依次试弹：音阶应由低到高。
   如果听起来是由高到低，说明 1 号键选反了，重新校准并把两个键对调即可。"""

@Composable
fun CalibrateScreen(coordStore: CoordsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coords by coordStore.coords.collectAsState(initial = null)

    Box(Modifier.fillMaxSize().background(skyBackgroundBrush())) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                PageHeader(
                    title = "键位校准",
                    subtitle = "在光遇琴键上直接取坐标",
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
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "当前状态",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Pill(
                            text = if (coords != null) "已校准" else "未校准",
                            color = if (coords != null) SkyGreen else SkyWarn
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = GUIDE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Button(
                    onClick = {
                        if (!Settings.canDrawOverlays(context)) {
                            Toast.makeText(context, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
                            openOverlayPermission(context)
                            return@Button
                        }
                        FloatingService.startCalibrate(context)
                        Toast.makeText(context, "校准层已出现，请切到光遇横屏界面操作", Toast.LENGTH_LONG).show()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("开始悬浮校准", fontWeight = FontWeight.SemiBold)
                }
                if (coords != null) {
                    Spacer(Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = { scope.launch { coordStore.clear() } },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("清除校准数据")
                    }
                }
            }
        }
    }
}

private fun openOverlayPermission(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

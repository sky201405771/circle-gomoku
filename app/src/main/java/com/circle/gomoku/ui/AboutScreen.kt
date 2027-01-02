package com.circle.gomoku.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.MainActivity
import com.circle.gomoku.Sfx
import com.circle.gomoku.Ver
import kotlinx.coroutines.delay

private const val INTRO =
    "棋弈是一个安静的棋类合集：五子棋、围棋、中国象棋、井字棋、2048 和人生重开。" +
        "全部逻辑在本机运行，不联网、不收集任何数据。\n" +
        "界面按 Wear OS 的小屏重做过，按钮避开了圆屏弧边，支持表冠滚动与棋盘缩放。"

private const val QQ = "1129603220"

/** 免责声明正文：段落之间用空行分隔，界面上逐段排版。 */
private const val DISCLAIMER = """
    本应用「棋弈」是个人独立开发的学习与娱乐作品，按现状提供，不对可用性、准确性作任何明示或暗示的保证。使用本应用产生的一切后果由使用者自行承担。

    对局胜负、AI 走子、棋力判定、战绩统计等均由本机程序计算或随机生成，仅供娱乐参考，不代表任何专业水平评定。

    「人生重开」模拟器里的属性、事件与结局全部是虚构内容，纯属娱乐，不构成医疗、投资、职业规划、心理疏导等任何现实建议，请勿据此做现实决策。

    「海龟汤」等文字题库可能包含悬疑、疾病、离别等情节，请自行斟酌阅读。题库由作者整理，如有不适或涉及版权问题，欢迎通过关于页的 QQ 群反馈，我们会尽快调整或删除。

    音乐播放与文件管理只读写你本机授权的音频与文件，不会上传任何内容。应用除「检查更新」时访问 GitHub 获取版本信息外，不连接其他服务器，也不收集、存储或分享任何个人信息。

    请在安全的环境下使用：行走、驾驶或进行需要集中注意力的活动时请勿游玩，注意出行与人身安全，合理安排游戏时间。

    继续使用本应用即表示你已阅读并接受以上说明；如不同意，请停止使用并卸载。
"""

/** 关于页：Compose 版本（官方组件排版，二维码与群号原样保留）。 */
@Composable
fun AboutScreen(activity: MainActivity, onBack: () -> Unit) {
    var showDisc by remember { mutableStateOf(false) }
    BackHandler {
        if (showDisc) showDisc = false else onBack()
    }
    if (showDisc) {
        DisclaimerPage { showDisc = false }
        return
    }
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val qr = remember {
        runCatching {
            ctx.assets.open("qr.png").use { BitmapFactory.decodeStream(it).asImageBitmap() }
        }.getOrNull()
    }
    // 彩蛋：1.2 秒内连点捐款码 5 下
    var qrTaps by remember { mutableIntStateOf(0) }
    var qrTapAt by remember { mutableLongStateOf(0L) }
    var eggAt by remember { mutableLongStateOf(0L) }

    fun tapQr() {
        val now = System.currentTimeMillis()
        if (now - qrTapAt > 1200) qrTaps = 1 else qrTaps++
        qrTapAt = now
        if (qrTaps >= 5) {
            qrTaps = 0
            eggAt = now
            Sfx.win()
        }
    }

    LaunchedEffect(eggAt) {
        if (eggAt <= 0L) return@LaunchedEffect
        delay(3400)
        eggAt = 0L
    }

    val listState = rememberScalingLazyListState()

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 46.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            autoCentering = AutoCenteringParams(itemIndex = 0),
            scalingParams = qiyiScalingParams(),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "棋弈",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = Ver.label(ctx) + " · 原生版",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "作者：sky小羲 + WorkBuddy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                val glassDisc = glassActive()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .glassBackground(glassDisc),
                ) {
                    Button(
                        onClick = { showDisc = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = glassButtonColors(glassDisc),
                    ) {
                        Text("免责声明", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                Text(
                    text = INTRO,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            item {
                val glass = glassActive()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .glassBackground(glass),
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(QQ))
                            Toast.makeText(ctx, "群号已复制", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = glassButtonColors(glass),
                    ) {
                        Text("QQ交流群：$QQ", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                Text(
                    text = "如果喜欢，请作者喝杯咖啡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                if (qr != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Image(
                            bitmap = qr,
                            contentDescription = "捐赠二维码",
                            modifier = Modifier
                                .size(120.dp)
                                .clickable { tapQr() },
                        )
                    }
                } else {
                    Text(
                        text = "二维码缺失",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                Text(
                    text = "扫码请作者喝一杯",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        ScalingScrollBar(listState)
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
        BackPill(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp),
        )
    }

    if (eggAt > 0L) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xC4000000)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.78f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF3A1B2A)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0xFFFF5C7A)),
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "被你发现啦😘",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFFFE9C6),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "别扫啦，这里只有一句谢谢",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB98BA6),
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** 免责声明子页：从关于页点进来，表冠/手势滚动，返回键回到关于页。 */
@Composable
private fun DisclaimerPage(onBack: () -> Unit) {
    val state = rememberScalingLazyListState()
    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        ScalingLazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 46.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            autoCentering = AutoCenteringParams(itemIndex = 0),
            scalingParams = qiyiScalingParams(),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "免责声明",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "更新日期 2027-01-02",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val paras = DISCLAIMER.trimIndent().split("\n\n")
            items(paras.size) { i ->
                Text(
                    text = paras[i],
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        ScalingScrollBar(state)
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
        BackPill(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp),
        )
    }
}

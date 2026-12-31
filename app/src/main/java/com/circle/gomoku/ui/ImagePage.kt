package com.circle.gomoku.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.RootView
import com.circle.gomoku.RouteImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 图片查看：异步解码 + 双指缩放 / 单指拖动 / 双击放大，
 * 绘制换成 Compose 画布，外壳保留时间与底部返回胶囊。
 */
@Composable
fun ImagePage(root: RootView, route: RouteImage) {
    val file = route.file
    val state = produceState<Pair<Bitmap?, String?>>(initialValue = null to null, file) {
        val res = withContext(Dispatchers.IO) {
            try {
                val o = BitmapFactory.Options()
                o.inJustDecodeBounds = true
                BitmapFactory.decodeFile(file.absolutePath, o)
                var sw = o.outWidth
                var sh = o.outHeight
                var sample = 1
                while (sw / sample > 2048 || sh / sample > 2048) sample *= 2
                o.inJustDecodeBounds = false
                o.inSampleSize = sample
                o.inPreferredConfig = Bitmap.Config.ARGB_8888
                val b = BitmapFactory.decodeFile(file.absolutePath, o)
                if (b == null) null to "解不出这张图" else b to null
            } catch (m: OutOfMemoryError) {
                null to "图片太大，内存不够"
            } catch (t: Throwable) {
                null to "读取失败"
            }
        }
        value = res
    }

    var zoom by remember(route) { mutableFloatStateOf(1f) }
    var pan by remember(route) { mutableStateOf(Offset.Zero) }
    var canvas by remember { mutableStateOf(IntSize.Zero) }
    var lastTapAt by remember { mutableLongStateOf(0L) }

    fun clampPan(z: Float, p: Offset, bmp: Bitmap?): Offset {
        if (bmp == null || canvas.width == 0) return Offset.Zero
        val base = min(canvas.width / bmp.width.toFloat(), canvas.height / bmp.height.toFloat())
        val w = bmp.width * base * z
        val h = bmp.height * base * z
        val mx = max(0f, (w - canvas.width) / 2f)
        val my = max(0f, (h - canvas.height) / 2f)
        return Offset(p.x.coerceIn(-mx, mx), p.y.coerceIn(-my, my))
    }

    BackHandler { root.onBack() }

    val pair = state.value
    val bmp = pair?.first
    val err = pair?.second

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (bmp == null) {
            Text(
                text = if (err == null) "正在读取…" else err,
                fontSize = 12.sp,
                color = if (err == null) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            val img: ImageBitmap = remember(bmp) { bmp.asImageBitmap() }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvas = it }
                    .pointerInput(route, bmp) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val start = down.position
                            var active = true
                            var moved = false
                            var z = zoom
                            var p = pan
                            while (active) {
                                val ev = awaitPointerEvent()
                                val pressed = ev.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    val k = ev.calculateZoom()
                                    val c = ev.calculateCentroid(useCurrent = true)
                                    val nz = (z * k).coerceIn(1f, 6f)
                                    val center = Offset(canvas.width / 2f, canvas.height / 2f)
                                    val fx = (c.x - center.x - p.x) / z + center.x
                                    val fy = (c.y - center.y - p.y) / z + center.y
                                    val np = Offset(
                                        c.x - center.x - (fx - center.x) * nz,
                                        c.y - center.y - (fy - center.y) * nz,
                                    )
                                    z = nz
                                    p = clampPan(nz, if (nz <= 1.01f) Offset.Zero else np, bmp)
                                    moved = true
                                    ev.changes.forEach { it.consume() }
                                } else {
                                    val ch = pressed[0]
                                    if (ch.position != start) {
                                        val d = ch.position - start
                                        if (abs(d.x) > 4f || abs(d.y) > 4f) {
                                            if (z > 1.02f) {
                                                p = clampPan(z, p + (ch.position - ch.previousPosition), bmp)
                                                moved = true
                                                ch.consume()
                                            }
                                        }
                                    }
                                    active = ch.pressed
                                }
                                zoom = z
                                pan = p
                                active = active && ev.changes.any { it.pressed }
                            }
                            if (!moved) {
                                val now = System.currentTimeMillis()
                                if (now - lastTapAt < 320) {
                                    lastTapAt = 0
                                    if (zoom > 1.05f) {
                                        zoom = 1f
                                        pan = Offset.Zero
                                    } else {
                                        val center = Offset(canvas.width / 2f, canvas.height / 2f)
                                        val nz = 2.5f
                                        pan = clampPan(
                                            nz,
                                            Offset(
                                                (center.x - start.x) * (nz - 1f),
                                                (center.y - start.y) * (nz - 1f),
                                            ),
                                            bmp,
                                        )
                                        zoom = nz
                                    }
                                } else {
                                    lastTapAt = now
                                }
                            }
                        }
                    },
            ) {
                val base = min(size.width / img.width.toFloat(), size.height / img.height.toFloat())
                val w = (img.width * base * zoom).roundToInt()
                val h = (img.height * base * zoom).roundToInt()
                val x = ((size.width - w) / 2f + pan.x).roundToInt()
                val y = ((size.height - h) / 2f + pan.y).roundToInt()
                drawImage(
                    image = img,
                    dstOffset = IntOffset(x, y),
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }

        PageClock(modifier = Modifier.align(Alignment.TopCenter))
        if (bmp != null) {
            Text(
                text = file.name,
                fontSize = 8.sp,
                color = Color(0xCCFFFFFF),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 21.dp, start = 18.dp, end = 18.dp),
            )
        }
        BackPill(
            onClick = { root.onBack() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp),
        )
    }
}

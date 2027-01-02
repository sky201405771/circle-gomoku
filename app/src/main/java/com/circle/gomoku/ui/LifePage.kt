package com.circle.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.Ev
import com.circle.gomoku.LifeData
import com.circle.gomoku.RootView
import com.circle.gomoku.RouteLife
import com.circle.gomoku.Settings
import com.circle.gomoku.Sfx
import com.circle.gomoku.T
import com.circle.gomoku.Talent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import java.util.Random

private val ATTR = arrayOf("颜值", "智力", "体质", "家境", "快乐")
private const val CHR = 0
private const val INT = 1
private const val STR = 2
private const val MNY = 3
private const val HAP = 4
private const val PH_TALENT = 0
private const val PH_POINT = 1
private const val PH_LIFE = 2
/** 开挂模式的标识色（金色），和正常人生视觉上分开。 */
private val CHEAT_GOLD = Color(0xFFE8B86B)

private class LifeLog(val text: String, val color: Int)

/** 可变状态集中放一处，帧循环/交互改完统一 rev++ 让 Compose 重绘。 */
private class LifeHold {
    val rnd = Random()
    val a = IntArray(5)
    var phase = PH_TALENT
    var age = 0
    var alive = true
    var lifespan = 70
    var points = 20
    var verdict = ""
    var lucky = false
    var dull = false
    var oldLuck = false
    var bitter = false
    val log = ArrayList<LifeLog>()
    val picked = ArrayList<Talent>()
    val cand = ArrayList<Talent>()
    val recent = ArrayList<Ev>()
}

/**
 * 人生重开：天赋池与事件表在 [LifeData]，选词条 / 分点数 / 逐年推进的规则照搬旧版，
 * 三个阶段全部用 Compose 重写，日志列表自动跟随最新一条。
 */
@Composable
fun LifePage(root: RootView, route: RouteLife) {
    val hold = remember(route) { LifeHold() }
    var rev by remember { mutableIntStateOf(0) }
    var auto by remember(route) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val cheat = route.cheat

    fun clamp(v: Int) = max(0, min(30, v))

    fun pickLimit() = 3

    fun rollTalents() {
        hold.phase = PH_TALENT
        hold.cand.clear()
        hold.picked.clear()
        hold.log.clear()
        hold.recent.clear()
        hold.verdict = ""
        hold.age = 0
        hold.alive = true
        if (cheat) {
            // 开挂模式：天赋池全开，不随机抽 6 张
            hold.cand.addAll(LifeData.TALENTS)
        } else {
            val pool = ArrayList<Talent>(LifeData.TALENTS.toList())
            for (i in 0 until 6) {
                if (pool.isEmpty()) break
                hold.cand.add(pool.removeAt(hold.rnd.nextInt(pool.size)))
            }
        }
        for (i in 0 until 5) hold.a[i] = 1
        hold.points = if (cheat) 60 else 20
        rev++
    }

    fun stageName(): String = when {
        hold.age <= 3 -> "幼年"
        hold.age <= 12 -> "童年"
        hold.age <= 18 -> "少年"
        hold.age <= 30 -> "青年"
        hold.age <= 45 -> "壮年"
        hold.age <= 60 -> "中年"
        hold.age <= 75 -> "老年"
        else -> "暮年"
    }

    fun judge(): String {
        val sum = hold.a.sum()
        return when {
            sum >= 90 -> " 这一生波澜壮阔，足以写成一本书。"
            sum >= 65 -> " 你过得不错，有遗憾，也有值得回忆的时刻。"
            sum >= 40 -> " 平凡的一生，也是独一无二的一生。"
            else -> " 这一生有些辛苦，但愿下一世会更好。"
        }
    }

    fun joinTalents(): String = hold.picked.joinToString("、") { it.name }

    fun pickEv(): LifeLog {
        val ok = ArrayList<Ev>()
        for (e in LifeData.EVENTS) {
            if (hold.age >= e.min && hold.age <= e.max) ok.add(e)
        }
        if (ok.isEmpty()) {
            return LifeLog("第 ${hold.age} 年 · ${stageName()}：这一年平平淡淡，日子照常过去。", T.SUB)
        }
        var ev = ok[hold.rnd.nextInt(ok.size)]
        var tries = 0
        while (tries < 8 && hold.recent.contains(ev) && ok.size > 1) {
            ev = ok[hold.rnd.nextInt(ok.size)]
            tries++
        }
        hold.recent.add(ev)
        if (hold.recent.size > 5) hold.recent.removeAt(0)

        if (hold.lucky && ev.kind == LifeData.K_SAD && hold.rnd.nextFloat() < 0.45f) {
            ev = ok[hold.rnd.nextInt(ok.size)]
        }
        var hap = ev.hap
        if (hold.dull && hap < 0) hap /= 2
        if (hold.oldLuck && hold.age >= 60 && ev.kind == LifeData.K_SAD) hap += 1
        if (hold.bitter && hold.age < 30 && ev.kind == LifeData.K_JOY) hap -= 1

        hold.a[CHR] = clamp(hold.a[CHR] + ev.chr)
        hold.a[INT] = clamp(hold.a[INT] + ev.intel)
        hold.a[STR] = clamp(hold.a[STR] + ev.str)
        hold.a[MNY] = clamp(hold.a[MNY] + ev.mny)
        hold.a[HAP] = clamp(hold.a[HAP] + hap)

        val color = when (ev.kind) {
            LifeData.K_JOY -> T.GOOD
            LifeData.K_SAD -> T.BAD
            LifeData.K_TURN -> T.ACCENT
            else -> 0xFFC2C2C8.toInt()
        }
        return LifeLog("第 ${hold.age} 年 · ${stageName()}：${ev.text}", color)
    }

    fun nextYear() {
        if (!hold.alive) return
        hold.age++
        if (hold.age > hold.lifespan) {
            hold.alive = false
            hold.verdict = judge()
            val reason = if (hold.a[STR] <= 1) "身体彻底垮了" else "寿数已尽"
            hold.log.add(LifeLog("第 ${hold.age} 年，你走了。$reason。${hold.verdict}", T.WARN))
            auto = false
            Sfx.lose()
            rev++
            return
        }
        hold.log.add(pickEv())
        if (hold.a[STR] <= 0) {
            hold.a[STR] = 1
            hold.lifespan = max(hold.age + 2, hold.lifespan - 4)
            hold.log.add(LifeLog("第 ${hold.age} 年：你大病一场，在床上躺了半年。", T.BAD))
        }
        if (hold.log.size > 80) hold.log.removeAt(0)
        Sfx.tap()
        rev++
    }

    fun beginLife() {
        for (t in hold.picked) {
            hold.a[CHR] += t.chr
            hold.a[INT] += t.intel
            hold.a[STR] += t.str
            hold.a[MNY] += t.mny
            hold.a[HAP] += t.hap
        }
        for (i in 0 until 5) hold.a[i] = max(1, min(40, hold.a[i]))
        hold.age = 0
        hold.alive = true
        hold.verdict = ""
        auto = false
        hold.log.clear()
        hold.recent.clear()
        var hard = 0
        var luckyN = 0
        var dullN = 0
        var oldN = 0
        var bitterN = 0
        for (t in hold.picked) {
            when (t.flag) {
                1 -> hard++
                2 -> luckyN++
                3 -> dullN++
                4 -> oldN++
                5 -> bitterN++
            }
        }
        hold.lifespan = 58 + hold.a[STR] * 2 + hold.rnd.nextInt(14) + hard * 10
        hold.lucky = luckyN > 0
        hold.dull = dullN > 0
        hold.oldLuck = oldN > 0
        hold.bitter = bitterN > 0
        hold.log.add(LifeLog(
            (if (cheat) "【开挂模式】" else "") + "你出生了。词条：${joinTalents()}。",
            T.ACCENT,
        ))
        hold.phase = PH_LIFE
        nextYear()
    }

    fun saveLive() {
        // 开挂模式不落盘：不覆盖正常人生使用的自动播放设置
        if (!cheat && hold.phase == PH_LIFE && hold.alive) {
            Settings.lifeAuto = auto
            Settings.save()
        }
    }

    // 首次进入随机天赋
    LaunchedEffect(route) {
        if (hold.cand.isEmpty()) rollTalents()
    }

    // 自动推进：每推一年 rev++，本效应重跑；生命结束或手动暂停就停
    LaunchedEffect(route, auto, rev) {
        if (!auto || hold.phase != PH_LIFE || !hold.alive) return@LaunchedEffect
        delay(Settings.lifeDelay().toLong().coerceAtLeast(120L))
        if (auto && hold.alive) nextYear()
    }

    LaunchedEffect(hold.phase) {
        listState.scrollToItem(0)
    }

    // 日志跟随最新一条
    LaunchedEffect(rev) {
        if (hold.phase == PH_LIFE && hold.log.isNotEmpty()) {
            listState.animateScrollToItem(hold.log.size - 1)
        }
    }

    // 表冠：滚动人生日志
    val scope = rememberCoroutineScope()
    DisposableEffect(route) {
        val h = RootView.CrownHandler { n ->
            if (hold.phase == PH_LIFE) scope.launch { listState.scrollBy(-n * 48f) }
        }
        root.crownHandler = h
        onDispose { if (root.crownHandler === h) root.crownHandler = null }
    }

    BackHandler {
        when (hold.phase) {
            PH_POINT -> {
                hold.phase = PH_TALENT
                rev++
            }
            PH_LIFE -> {
                saveLive()
                root.onBack()
            }
            else -> root.onBack()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 22.dp, bottom = 58.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val sub = when (hold.phase) {
                PH_TALENT -> if (cheat) "开挂 · 全天赋任选（已选 ${hold.picked.size}）"
                else "选 ${hold.picked.size}/${pickLimit()} 个词条"
                PH_POINT -> (if (cheat) "开挂 · " else "") + "剩余点数 ${max(0, hold.points - spent(hold))}"
                else -> (if (cheat) "开挂 · " else "") + "第 ${hold.age} 年 · ${stageName()}"
            }
            Text(
                text = if (cheat) "人生重开 · 开挂" else "人生重开",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (cheat) CHEAT_GOLD else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = sub,
                fontSize = 8.5.sp,
                color = if (hold.phase == PH_LIFE && !hold.alive) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )

            when (hold.phase) {
                PH_TALENT -> {
                    val stamp = rev
                    val talentItems = hold.cand.toList()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(bottom = 26.dp),
                    ) {
                        items(talentItems.size, key = { "$it-$stamp" }) { i ->
                            val t = talentItems[i]
                            val on = hold.picked.contains(t)
                            val glass = glassActive(on)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(39.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .glassBackground(glass, pill = false, radius = 14.dp)
                                    .background(
                                        if (glass) Color.Transparent
                                        else if (on) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .clickable {
                                        if (on) {
                                            hold.picked.remove(t)
                                        } else if (cheat || hold.picked.size < pickLimit()) {
                                            hold.picked.add(t)
                                        } else {
                                            root.toast("最多选 ${pickLimit()} 个词条")
                                        }
                                        Sfx.tap()
                                        rev++
                                    }
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        t.name,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                    Text(
                                        t.desc,
                                        fontSize = 8.sp,
                                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (on) {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        LegacyGlyph(
                                            T.Icons.CHECK,
                                            MaterialTheme.colorScheme.onPrimary,
                                            Modifier.size(8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (stamp < 0) return@Column
                }

                PH_POINT -> {
                    val stamp = rev
                    val cap = if (cheat) 30 else 12
                    val remain = hold.points - spent(hold)
                    BoxWithConstraints(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        // 行高按可用高度算：正常表五行整屏放下，小表放不下时可上下滑
                        val rowH = ((maxHeight - 12.dp) / 5).coerceIn(20.dp, 26.dp)
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                        val glassRow = glassActive()
                        for (i in 0 until 5) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(rowH)
                                    .clip(RoundedCornerShape(50))
                                    .glassBackground(glassRow)
                                    .background(
                                        if (glassRow) Color.Transparent
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    ATTR[i],
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(24.dp),
                                )
                                // 进度条
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer),
                                ) {
                                    val p = min(1f, (hold.a[i] - 1).toFloat() / max(1, cap - 1).toFloat())
                                    Box(
                                        Modifier
                                            .fillMaxWidth(p)
                                            .fillMaxHeight()
                                            .background(
                                                if (i == HAP) Color(0xFFE8A87C)
                                                else MaterialTheme.colorScheme.primary,
                                            ),
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    hold.a[i].toString(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(18.dp),
                                )
                                RoundMini("−", enabled = hold.a[i] > 1) {
                                    if (hold.a[i] > 1) {
                                        hold.a[i]--
                                        Sfx.tap()
                                        rev++
                                    }
                                }
                                Spacer(Modifier.width(3.dp))
                                RoundMini("+", enabled = remain > 0 && hold.a[i] < cap, accent = true) {
                                    if (remain > 0 && hold.a[i] < cap) {
                                        hold.a[i]++
                                        Sfx.tap()
                                    } else if (remain <= 0) {
                                        root.toast("点数用完了")
                                    }
                                    rev++
                                }
                            }
                        }
                        }
                    }
                    if (stamp < 0) return@Column
                }

                else -> {
                    val stamp = rev
                    // 属性卡：五列一行
                    val glassAttrs = glassActive()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .glassBackground(glassAttrs, pill = false, radius = 12.dp)
                            .background(
                                if (glassAttrs) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceContainer,
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in 0 until 5) {
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    ATTR[i],
                                    fontSize = 7.5.sp,
                                    lineHeight = 8.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    hold.a[i].toString(),
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    // 日志
                    val logs = hold.log.toList()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 36.dp),
                    ) {
                        items(logs.size, key = { "$it-$stamp" }) { i ->
                            val it = logs[i]
                            Text(
                                text = it.text,
                                fontSize = 9.5.sp,
                                color = Color(it.color),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 3.dp),
                            )
                        }
                    }
                    if (stamp < 0) return@Column
                }
            }
        }

        // 底部控制沿圆弧摆，圆屏边角不裁切（与 2048 / 台球同一套布局）
        val nCtrl = if (hold.phase == PH_LIFE) 4 else 3
        BottomArcBar(
            count = nCtrl,
            modifier = Modifier.fillMaxSize(),
            inset = 26.dp,
            spreadDeg = if (nCtrl == 4) 46f else 36f,
        ) { i ->
            when (hold.phase) {
                PH_TALENT -> when (i) {
                    0 -> ArcBack { root.onBack() }
                    1 -> LifeBtn("重置", false, Modifier.width(40.dp)) { rollTalents(); Sfx.tap() }
                    else -> LifeBtn("下一步", true, Modifier.width(46.dp)) {
                        if (hold.picked.isEmpty()) root.toast("至少选一个词条")
                        else {
                            hold.phase = PH_POINT
                            Sfx.tap()
                            rev++
                        }
                    }
                }
                PH_POINT -> when (i) {
                    0 -> ArcBack { hold.phase = PH_TALENT; rev++ }
                    1 -> LifeBtn("重置", false, Modifier.width(40.dp)) {
                        for (k in 0 until 5) hold.a[k] = 1
                        Sfx.tap()
                        rev++
                    }
                    else -> LifeBtn("开始", true, Modifier.width(44.dp)) { beginLife() }
                }
                else -> when (i) {
                    0 -> ArcBack { saveLive(); root.onBack() }
                    1 -> LifeBtn(if (auto) "暂停" else "自动", auto, Modifier.width(40.dp)) {
                        auto = !auto
                        rev++
                    }
                    2 -> LifeBtn(if (hold.alive) "继续" else "再来", true, Modifier.width(40.dp)) {
                        if (hold.alive) nextYear() else {
                            auto = false
                            rollTalents()
                        }
                    }
                    else -> LifeBtn("重开", false, Modifier.width(40.dp)) {
                        auto = false
                        rollTalents()
                    }
                }
            }
        }

        // 只有列表阶段挂滚动条：点数页没有列表，残留的滚动条会盖住右侧「+」按钮
        if (hold.phase != PH_POINT) {
            LazyScrollBar(listState) { idx ->
                scope.launch { listState.scrollToItem(idx) }
            }
        }
        PageClock(modifier = Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun ArcBack(onClick: () -> Unit) {
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "返回" },
        contentAlignment = Alignment.Center,
    ) {
        LegacyGlyph(T.Icons.BACK, MaterialTheme.colorScheme.onSurface, Modifier.size(12.dp))
    }
}

private fun spent(h: LifeHold): Int {
    var s = 0
    for (i in 0 until 5) s += h.a[i] - 1
    return s
}

@Composable
private fun LifeBtn(text: String, accent: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val glass = glassActive(accent)
    Box(
        modifier = modifier
            .height(27.dp)
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(50))
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else if (accent) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Normal,
            color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun RoundMini(text: String, enabled: Boolean, accent: Boolean = false, onClick: () -> Unit) {
    val glass = glassActive(accent && enabled)
    Box(
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else if (accent && enabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            color = if (enabled) {
                if (accent) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            } else MaterialTheme.colorScheme.outline,
        )
    }
}

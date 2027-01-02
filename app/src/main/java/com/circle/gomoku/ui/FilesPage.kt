package com.circle.gomoku.ui

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.AppIcons
import com.circle.gomoku.FileProviderX
import com.circle.gomoku.FileUtil
import com.circle.gomoku.Music
import com.circle.gomoku.Perm
import com.circle.gomoku.RootView
import com.circle.gomoku.RouteImage
import com.circle.gomoku.RoutePlayer
import com.circle.gomoku.RouteFiles
import com.circle.gomoku.TextScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import kotlin.math.max

/** 输入框弹窗的参数。 */
private class InputSpec(
    val title: String,
    val initial: String,
    val onOk: (String) -> Unit,
)

private var askedPerm = false

/**
 * 文件管理：浏览 / 排序 / 搜索 / 新建 / 重命名 / 复制 / 移动 / 删除 / 详情 / 打开。
 * 目录与文件操作沿用 [FileUtil]，界面全部换成 Compose + Material 3 弹窗。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesPage(root: RootView, route: RouteFiles) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val roots = remember { FileUtil.roots(ctx) }

    fun pickStart(): File {
        try {
            val em = Environment.getExternalStorageDirectory()
            if (em != null && em.canRead()) return em
        } catch (t: Throwable) {
        }
        return roots.firstOrNull() ?: File("/")
    }

    var dir by remember(route) { mutableStateOf<File?>(pickStart()) }
    var permOk by remember(route) { mutableStateOf(Perm.allFiles(ctx)) }
    val files = remember(route) { mutableStateListOf<File>() }
    var title by remember(route) { mutableStateOf("文件") }
    var subtitle by remember(route) { mutableStateOf("") }
    var rev by remember { mutableIntStateOf(0) }

    var sort by remember(route) { mutableIntStateOf(0) }
    var asc by remember(route) { mutableStateOf(true) }
    var showHidden by remember(route) { mutableStateOf(false) }
    var clip by remember(route) { mutableStateOf<File?>(null) }
    var clipCut by remember(route) { mutableStateOf(false) }
    var searchMode by remember(route) { mutableStateOf(false) }
    var query by remember(route) { mutableStateOf("") }
    val searchResults = remember(route) { mutableStateListOf<File>() }
    var busyText by remember(route) { mutableStateOf<String?>(null) }
    var menuFile by remember(route) { mutableStateOf<File?>(null) }
    var menuMore by remember(route) { mutableStateOf(false) }
    var askDelete by remember(route) { mutableStateOf<File?>(null) }
    var input by remember(route) { mutableStateOf<InputSpec?>(null) }
    var detailText by remember(route) { mutableStateOf<String?>(null) }
    var detailTitle by remember(route) { mutableStateOf("") }

    fun isRoot(f: File): Boolean {
        for (r in roots) if (r == f) return true
        try {
            if (f == Environment.getExternalStorageDirectory()) return true
        } catch (t: Throwable) {
        }
        return false
    }

    fun prettyPath(d: File): String {
        val p = d.absolutePath
        try {
            val em = Environment.getExternalStorageDirectory().absolutePath
            if (p == em) return "内部存储"
            if (p.startsWith("$em/")) return "内部存储" + p.substring(em.length)
        } catch (t: Throwable) {
        }
        return p
    }

    fun nameOf(f: File): String {
        try {
            if (f == Environment.getExternalStorageDirectory()) return "内部存储"
        } catch (t: Throwable) {
        }
        val n = f.name
        if (n.isEmpty()) return f.absolutePath
        if (isRoot(f) && f.parentFile?.absolutePath == "/storage") return "存储卡 $n"
        return n
    }

    fun iconOf(f: File): Int = when (FileUtil.kind(f)) {
        FileUtil.DIR -> AppIcons.FOLDER
        FileUtil.AUDIO -> AppIcons.MUSIC
        FileUtil.IMAGE -> AppIcons.IMAGE
        FileUtil.APK -> AppIcons.APK
        FileUtil.VIDEO -> AppIcons.VIDEO
        else -> AppIcons.FILE
    }

    fun childrenOf(d: File?): List<File> {
        val out = ArrayList<File>()
        if (d == null) {
            out.addAll(roots)
            return out
        }
        val arr = try {
            d.listFiles()
        } catch (t: Throwable) {
            null
        } ?: return out
        for (f in arr) {
            if (!showHidden && f.name.startsWith(".")) continue
            out.add(f)
        }
        val so = sort
        val up = asc
        out.sortWith { a, b ->
            val da = a.isDirectory
            val db = b.isDirectory
            if (da != db) return@sortWith if (da) -1 else 1
            var r = when (so) {
                1 -> {
                    val la = if (da) 0L else a.length()
                    val lb = if (db) 0L else b.length()
                    la.compareTo(lb)
                }
                2 -> a.lastModified().compareTo(b.lastModified())
                else -> a.name.compareTo(b.name, ignoreCase = true)
            }
            if (r == 0) r = a.name.compareTo(b.name, ignoreCase = true)
            if (up) r else -r
        }
        return if (out.size > 1000) out.subList(0, 1000).toList() else out
    }

    fun refresh() {
        permOk = Perm.allFiles(ctx)
        files.clear()
        if (!permOk) {
            title = "文件"
            subtitle = "需要「所有文件访问」权限"
            rev++
            return
        }
        if (searchMode) {
            files.addAll(searchResults)
            title = "搜索"
            subtitle = "“$query” · ${files.size} 个结果"
        } else {
            files.addAll(childrenOf(dir))
            title = dir?.let { nameOf(it) } ?: "文件"
            val free = try {
                if (dir != null) " · 可用 " + FileUtil.size(dir!!.usableSpace) else ""
            } catch (t: Throwable) {
                ""
            }
            subtitle = "${files.size} 项$free"
        }
        rev++
    }

    fun enter(d: File) {
        if (!d.isDirectory || !d.canRead()) {
            root.toast("打不开这个文件夹")
            return
        }
        dir = d
        searchMode = false
        query = ""
        refresh()
    }

    fun openExternal(f: File) {
        try {
            val e = FileUtil.ext(f.name)
            val mime = if (e == "apk") "application/vnd.android.package-archive"
            else android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(e)
                ?: "application/octet-stream"
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(FileProviderX.uriFor(f), mime)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (t: Throwable) {
            root.toast("没有能打开这种文件的应用")
        }
    }

    fun install(apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !Perm.install(ctx)) {
            root.toast("先允许「安装未知应用」")
            activity?.let { Perm.askInstall(it) }
            return
        }
        busyText = "正在准备安装…"
        scope.launch {
            var err: String? = null
            withContext(Dispatchers.IO) {
                try {
                    val pi = ctx.packageManager.packageInstaller
                    val sp = PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL
                    )
                    sp.setSize(apk.length())
                    val id = pi.createSession(sp)
                    val s = pi.openSession(id)
                    val inp = FileInputStream(apk)
                    val out: OutputStream = s.openWrite(apk.name, 0, apk.length())
                    try {
                        val buf = ByteArray(64 * 1024)
                        var n: Int
                        while (inp.read(buf).also { n = it } > 0) out.write(buf, 0, n)
                        out.flush()
                    } finally {
                        try {
                            inp.close()
                        } catch (t: Throwable) {
                        }
                        try {
                            out.close()
                        } catch (t: Throwable) {
                        }
                    }
                    val done = Intent("com.circle.gomoku.INSTALL_DONE").setPackage(ctx.packageName)
                    val fl = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
                    val pend = PendingIntent.getBroadcast(
                        ctx, id, done, fl or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    s.commit(pend.intentSender)
                    s.close()
                } catch (t: Throwable) {
                    err = t.message ?: "安装失败"
                }
            }
            busyText = null
            root.toast(err?.let { "安装失败：$it" } ?: "已交给系统安装")
        }
    }

    fun open(f: File) {
        if (f.isDirectory) {
            enter(f)
            return
        }
        when (FileUtil.kind(f)) {
            FileUtil.AUDIO -> {
                val i = Music.adopt(f)
                if (i < 0) {
                    root.toast("这个音频打不开")
                    return
                }
                Music.play(ctx, i)
                root.push(RoutePlayer(root))
            }
            FileUtil.IMAGE -> root.push(RouteImage(root, f))
            FileUtil.TEXT -> {
                val s = FileUtil.readText(f, 256 * 1024)
                if (s == null) {
                    root.toast("读不了这个文件")
                    return
                }
                root.push(TextScreen(root, f.name, s))
            }
            FileUtil.APK -> install(f)
            else -> openExternal(f)
        }
    }

    fun paste() {
        val src = clip
        if (src == null) {
            root.toast("剪贴板是空的")
            return
        }
        val d = dir
        if (d == null) {
            root.toast("先进入一个文件夹")
            return
        }
        if (src.parentFile == d && !clipCut) {
            root.toast("已经在这个文件夹里了")
            return
        }
        if (src.isDirectory && d.absolutePath.startsWith(src.absolutePath + "/")) {
            root.toast("不能把文件夹粘到它自己里面")
            return
        }
        val cut = clipCut
        val target = FileUtil.unique(d, src.name)
        busyText = if (cut) "正在移动…" else "正在复制…"
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                if (cut) FileUtil.moveRec(src, target) else FileUtil.copyRec(src, target)
            }
            busyText = null
            if (ok) {
                clip = null
                clipCut = false
                root.toast(if (cut) "已移动" else "已复制")
            } else {
                root.toast("操作失败，可能没有写入权限")
            }
            refresh()
        }
    }

    fun doSearch(q: String) {
        val text = q.trim()
        if (text.isEmpty()) return
        query = text
        searchMode = true
        busyText = "正在搜索…"
        val start = dir
        scope.launch {
            val res = withContext(Dispatchers.IO) { FileUtil.search(start, text, 300) }
            busyText = null
            searchResults.clear()
            searchResults.addAll(res)
            refresh()
        }
    }

    fun showDetail(f: File) {
        busyText = "正在统计…"
        scope.launch {
            val (size, path, time, rd, wr, dirF) = withContext(Dispatchers.IO) {
                Detail(
                    size = if (f.isDirectory) FileUtil.dirSize(f) else f.length(),
                    path = f.absolutePath,
                    time = FileUtil.time(f.lastModified()),
                    rd = f.canRead(),
                    wr = f.canWrite(),
                    dirF = f.isDirectory,
                )
            }
            busyText = null
            detailTitle = f.name
            detailText = "路径\n$path\n\n类型\n${if (dirF) "文件夹" else FileUtil.ext(f.name).uppercase(Locale.US) + " 文件"}" +
                "\n\n大小\n${FileUtil.size(size)}\n\n修改时间\n$time\n\n权限\n" +
                (if (rd) "可读 " else "不可读 ") + (if (wr) "可写" else "只读")
        }
    }

    fun goUp() {
        if (searchMode) {
            searchMode = false
            query = ""
            refresh()
            return
        }
        val d = dir
        if (d != null) {
            val p = d.parentFile
            var em: File? = null
            try {
                em = Environment.getExternalStorageDirectory()
            } catch (t: Throwable) {
            }
            if (p != null && p.canRead() && !isRoot(d)) {
                enter(p)
                return
            }
            if (em != null && d == em) {
                root.onBack()
                return
            }
        }
        root.onBack()
    }

    LaunchedEffect(route) {
        refresh()
        if (!Perm.allFiles(ctx) && !askedPerm) {
            askedPerm = true
            delay(350)
            activity?.let { Perm.askAllFiles(it) }
        }
    }

    DisposableEffect(route) {
        root.composeRefresh = Runnable {
            if (Perm.allFiles(ctx)) {
                refresh()
            } else {
                permOk = false
                rev++
            }
        }
        onDispose { root.composeRefresh = null }
    }

    // 表冠 / 滚轮滚动文件列表
    DisposableEffect(route) {
        val h = RootView.CrownHandler { n ->
            scope.launch { listState.scrollBy(-n * 56f) }
        }
        root.crownHandler = h
        onDispose { if (root.crownHandler === h) root.crownHandler = null }
    }

    BackHandler {
        when {
            searchMode -> {
                searchMode = false
                query = ""
                refresh()
            }
            else -> goUp()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 23.dp, start = 10.dp, end = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!permOk) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Button(onClick = { activity?.let { Perm.askAllFiles(it) } }) {
                        Text("授予文件访问权限", fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Android 11 起，读取其他应用的文件需要单独打开「所有文件访问」开关。" +
                            "点上面的按钮会跳到系统设置页，找到「棋弈」并允许即可。" +
                            "权限只用于本机文件浏览和音乐扫描，不会上传任何内容。",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // 工具栏：上级 / 新建 / 搜索 / 更多
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolBtn(AppIcons.UP, "上级") { goUp() }
                    ToolBtn(AppIcons.PLUS, "新建") {
                        input = InputSpec("新建文件夹", "新建文件夹") { name ->
                            val d = dir
                            if (d == null) {
                                root.toast("先进入一个文件夹")
                            } else {
                                val f = FileUtil.mkdir(d, name)
                                if (f == null) root.toast("创建失败：重名或名字非法")
                                else {
                                    root.toast("已创建 ${f.name}")
                                    refresh()
                                }
                            }
                        }
                    }
                    ToolBtn(AppIcons.SEARCH, "搜索") {
                        input = InputSpec("搜索当前目录", "") { q -> doSearch(q) }
                    }
                    ToolBtn(AppIcons.MORE, "更多") { menuMore = true }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (files.isEmpty()) {
                        item {
                            Text(
                                text = if (searchMode) "没有匹配的文件" else "这个文件夹是空的",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 16.dp, start = 8.dp),
                            )
                        }
                    }
                    val snapshot = files.toList()
                    items(snapshot, key = { it.absolutePath }) { f ->
                        FileRow(
                            name = nameOf(f),
                            value = if (f.isDirectory) "${f.listFiles()?.size ?: 0} 项"
                            else FileUtil.size(f.length()),
                            icon = iconOf(f),
                            onClick = { open(f) },
                            onLong = { menuFile = f },
                        )
                    }
                    if (clip != null) {
                        item {
                            Text(
                                text = (if (clipCut) "待移动：" else "待复制：") + clip!!.name,
                                fontSize = 8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp, top = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        LazyScrollBar(listState) { idx ->
            scope.launch { listState.scrollToItem(idx) }
        }
        PageClock(modifier = Modifier.align(Alignment.TopCenter))
        BackPill(
            onClick = { goUp() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp),
        )

        if (busyText != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = busyText ?: "",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // 长按文件的操作单
        menuFile?.let { f ->
            ActionDialog(
                title = f.name,
                actions = listOf(
                    (if (f.isDirectory) "打开文件夹" else "打开") to { open(f) },
                    "重命名" to {
                        input = InputSpec("重命名", f.name) { name ->
                            if (name.trim().isNotEmpty() && name != f.name) {
                                val r = FileUtil.rename(f, name)
                                if (r == null) root.toast("改名失败：重名或名字非法")
                                else root.toast("已重命名为 ${r.name}")
                                refresh()
                            }
                        }
                    },
                    "复制" to {
                        clip = f
                        clipCut = false
                        root.toast("已复制到剪贴板")
                        refresh()
                    },
                    "移动" to {
                        clip = f
                        clipCut = true
                        root.toast("已剪切，去目标文件夹粘贴")
                        refresh()
                    },
                    "删除" to { askDelete = f },
                    "详情" to { showDetail(f) },
                ),
                onDismiss = { menuFile = null },
            )
        }

        if (menuMore) {
            val sortName = arrayOf("名称", "大小", "时间")[sort]
            ActionDialog(
                title = "更多",
                actions = listOf(
                    "排序：$sortName" to { sort = (sort + 1) % 3; refresh() },
                    (if (asc) "改为降序" else "改为升序") to { asc = !asc; refresh() },
                    (if (showHidden) "隐藏 dot 文件" else "显示隐藏文件") to {
                        showHidden = !showHidden
                        refresh()
                    },
                    (if (clip == null) "粘贴（剪贴板为空）" else "粘贴 ${clip!!.name}") to { paste() },
                    (if (roots.size > 1) "切换存储位置" else "回到根目录") to {
                        if (roots.size > 1) {
                            val cur = roots.indexOf(dir)
                            enter(roots[(cur + 1).mod(roots.size)])
                        } else {
                            enter(pickStart())
                        }
                    },
                    "刷新" to {
                        root.toast("已刷新")
                        refresh()
                    },
                ),
                onDismiss = { menuMore = false },
            )
        }

        input?.let { spec ->
            InputDialog(
                title = spec.title,
                initial = spec.initial,
                onDismiss = { input = null },
                onOk = { v ->
                    input = null
                    spec.onOk(v)
                },
            )
        }

        detailText?.let { msg ->
            InfoDialog(title = detailTitle, text = msg) { detailText = null }
        }

        askDelete?.let { f ->
            AlertDialog(
                visible = true,
                onDismissRequest = { askDelete = null },
                title = { Text("删除") },
                text = {
                    Text(
                        f.name + (if (f.isDirectory) "\n文件夹里的内容会一起删除。" else "") +
                            "\n删除后无法恢复。",
                        fontSize = 10.sp,
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        askDelete = null
                        busyText = "正在删除…"
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { FileUtil.deleteRec(f) }
                            busyText = null
                            root.toast(if (ok) "已删除" else "删除失败")
                            refresh()
                        }
                    }) { Text("删除", fontSize = 11.sp) }
                },
                dismissButton = {
                    Button(onClick = { askDelete = null }) { Text("取消", fontSize = 11.sp) }
                },
            )
        }
        if (rev < 0) return
    }
}

private data class Detail(
    val size: Long,
    val path: String,
    val time: String,
    val rd: Boolean,
    val wr: Boolean,
    val dirF: Boolean,
)

@Composable
private fun ToolBtn(icon: Int, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        val glass = glassActive()
        Box(
            Modifier
                .size(25.dp)
                .clip(CircleShape)
                .glassBackground(glass)
                .background(
                    if (glass) Color.Transparent
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            contentAlignment = Alignment.Center,
        ) {
            QiyiIcon(icon, MaterialTheme.colorScheme.onSurface, Modifier.size(14.dp))
        }
        Text(
            text = label,
            fontSize = 8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    name: String,
    value: String,
    icon: Int,
    onClick: () -> Unit,
    onLong: () -> Unit,
) {
    val glass = glassActive()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QiyiIcon(icon, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = name,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            fontSize = 8.sp,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ActionDialog(
    title: String,
    actions: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    Dialog(visible = true, onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
        Box(
            Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 176.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    text = title,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 3.dp, start = 4.dp),
                )
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    actions.forEach { (label, run) ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(29.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onDismiss()
                                    run()
                                }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
        }
}

@Composable
private fun InputDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onOk: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    Dialog(visible = true, onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
        Box(
            Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(10.dp)) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    ) { Text("取消", fontSize = 11.sp) }
                    Button(
                        onClick = { onOk(value) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    ) { Text("确定", fontSize = 11.sp) }
                }
            }
        }
    }
        }
}

@Composable
private fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) {
    Dialog(visible = true, onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
        Box(
            Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(10.dp)) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Column(
                    Modifier
                        .heightIn(max = 120.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = text,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Button(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) { Text("知道了", fontSize = 11.sp) }
                }
            }
        }
    }
        }
}

package com.circle.gomoku.ui

import java.io.File

/**
 * 极简 LRC 歌词读取：优先找与音频同目录、同名的 .lrc，再找当前目录第一个 .lrc。
 * 一行可有多个时间戳，按时间升序排列；没有歌词时返回空列表。
 */
internal data class LyricLine(val timeMs: Int, val text: String)

private val cache = HashMap<String, List<LyricLine>>()

internal fun lyricsOf(audioPath: String?): List<LyricLine> {
    if (audioPath.isNullOrEmpty()) return emptyList()
    cache[audioPath]?.let { return it }
    val result = runCatching { loadLrc(audioPath) }.getOrDefault(emptyList())
    cache[audioPath] = result
    return result
}

private val TIME_TAG = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")

private fun loadLrc(audioPath: String): List<LyricLine> {
    val f = File(audioPath)
    var lrc: File? = File(f.parentFile, f.nameWithoutExtension + ".lrc")
    if (lrc == null || !lrc.exists()) {
        lrc = f.parentFile?.listFiles { _, n -> n.endsWith(".lrc", ignoreCase = true) }
            ?.firstOrNull()
    }
    val file = lrc?.takeIf { it.exists() } ?: return emptyList()
    val raw = runCatching { file.readText(Charsets.UTF_8) }
        .getOrElse {
            runCatching { file.readText(java.nio.charset.Charset.forName("GBK")) }.getOrDefault("")
        }
    val out = ArrayList<LyricLine>()
    for (line in raw.lineSequence()) {
        val tags = TIME_TAG.findAll(line).toList()
        if (tags.isEmpty()) continue
        val text = TIME_TAG.replace(line, "").trim()
        if (text.isEmpty()) continue
        for (tag in tags) {
            val min = tag.groupValues[1].toInt()
            val sec = tag.groupValues[2].toInt()
            val frac = tag.groupValues[3]
            val ms = when {
                frac.isEmpty() -> 0
                frac.length == 1 -> frac.toInt() * 100
                frac.length == 2 -> frac.toInt() * 10
                else -> frac.substring(0, 3).toInt()
            }
            out.add(LyricLine(min * 60000 + sec * 1000 + ms, text))
        }
    }
    out.sortBy { it.timeMs }
    return out
}

/** 当前时间对应的歌词行下标（-1 表示还没到第一句）。 */
internal fun lyricIndex(lines: List<LyricLine>, posMs: Int): Int {
    if (lines.isEmpty()) return -1
    var lo = 0
    var hi = lines.size - 1
    var ans = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (lines[mid].timeMs <= posMs) {
            ans = mid
            lo = mid + 1
        } else hi = mid - 1
    }
    return ans
}

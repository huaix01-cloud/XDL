package com.yg.xdl.ui

import com.yg.xdl.DownloadCenter
import com.yg.xdl.DownloadTask
import com.yg.xdl.TaskStatus
import java.util.Locale
import kotlin.math.roundToInt

/** 任务卡片副标题：状态 + 画质 + 类型 + 进度/速度 */
fun taskSupporting(t: DownloadTask): String = when (t.status) {
    TaskStatus.RUNNING -> buildString {
        append(t.qualityLabel)
        append(" · ")
        append(t.kindLabel)
        append(" · ")
        append("${(t.progress * 100).roundToInt()}%")
        if (t.speed > 0) append(" · ${String.format(Locale.US, "%.1f", t.speed / 1024.0 / 1024)} MB/s")
        if (t.total > 0) append(" · ${bytesText(t.total)}")
    }
    TaskStatus.QUEUED -> buildString {
        append(t.qualityLabel)
        append(" · ")
        append(t.kindLabel)
        append(if (DownloadCenter.waitingWifi) " · 等待 Wi-Fi" else " · 排队中")
    }
    TaskStatus.PAUSED -> "${t.qualityLabel} · ${t.kindLabel} · 已暂停"
    TaskStatus.DONE -> "已完成 · ${t.mime.substringAfter('/').uppercase()} · ${bytesText(t.bytes)}"
    TaskStatus.FAILED -> "失败：${(t.error ?: "未知错误").take(90)}"
}

fun bytesText(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", b / 1024.0 / 1024 / 1024)
    b >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", b / 1024.0 / 1024)
    b >= 1024 -> String.format(Locale.US, "%.0f KB", b / 1024.0)
    else -> "$b B"
}

/** 媒体类型角标文案（首页预览用） */
fun mediaBadge(kind: String, isVideo: Boolean, width: Int, height: Int, durationMs: Long): String {
    val badge = when {
        kind == "gif" -> "GIF"
        isVideo -> "视频"
        else -> "图片"
    }
    val extra = if (isVideo && durationMs > 0) {
        val s = durationMs / 1000
        String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    } else if (width > 0) "${width}×${height}" else ""
    return if (extra.isBlank()) badge else "$badge $extra"
}

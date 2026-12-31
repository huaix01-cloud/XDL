package com.yg.xdl

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/** 下载通知 + 前台服务，用来在后台保活[下载队列]；任务完成时发合并通知 */
object DownloadNotifier {

    private const val CHANNEL_ID = "xdl_download"
    private const val DONE_CHANNEL_ID = "xdl_download_done"
    const val NOTIFICATION_ID = 1001
    const val DONE_NOTIFICATION_ID = 1003

    /** 合并通知里最多展示的条目数（旧的自动挤掉，避免通知过长） */
    private const val MAX_DONE_LINES = 8

    /** 自上次查看后完成的任务摘要（新的在前）；多任务完成合并到同一条通知里 */
    private val doneLines = mutableListOf<String>()

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        ensureDoneChannel(ctx, nm)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, "下载", NotificationManager.IMPORTANCE_LOW).apply {
            description = "显示下载进度"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun ensureDoneChannel(ctx: Context, nm: NotificationManager) {
        if (nm.getNotificationChannel(DONE_CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            DONE_CHANNEL_ID,
            "下载完成",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "下载任务完成后的提醒，多个任务会合并为一条"
            setShowBadge(true)
        }
        nm.createNotificationChannel(ch)
    }

    fun build(ctx: Context, title: String, text: String, percent: Int): Notification {
        val pi = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, percent.coerceIn(0, 100), percent <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    fun startService(ctx: Context) {
        if (!Settings.notifyDownload) return
        ensureChannel(ctx)
        runCatching { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) }
            .onFailure { Log.w("NOTI", "启动下载服务失败: ${it.message}") }
    }

    fun tick(ctx: Context, tasks: List<DownloadTask>) {
        if (!Settings.notifyDownload) return
        val done = tasks.count { it.status == TaskStatus.DONE }
        val total = tasks.size
        val pct = if (total > 0) done * 100 / total else 0
        push(ctx, "正在下载 $done/$total", "XDL", pct)
    }

    /**
     * 单个任务下载完成：写入「下载完成」通知。
     * 多个任务（并发或先后）完成时复用同一条通知并合并展示，不重复打扰。
     */
    fun notifyTaskDone(ctx: Context, task: DownloadTask) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        ensureDoneChannel(ctx, nm)

        val name = task.savedName?.takeIf { it.isNotBlank() }
        val line = buildString {
            append(task.title)
            if (name != null) append(" · ").append(name) else append(" · ").append(task.kindLabel)
        }
        doneLines.add(0, line)
        while (doneLines.size > MAX_DONE_LINES) doneLines.removeAt(doneLines.size - 1)

        val count = doneLines.size
        val title = if (count == 1) "下载完成" else "下载完成（$count 个）"
        val text = if (count == 1) {
            doneLines[0]
        } else {
            "$count 个任务已完成：" + doneLines.take(2).joinToString("、") + if (count > 2) " 等" else ""
        }
        val big = doneLines.joinToString("\n")
        val tap = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(FloatingBall.EXTRA_TAB, FloatingBall.TAB_TASKS)
        }
        val pi = PendingIntent.getActivity(
            ctx,
            1,
            tap,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val noti = NotificationCompat.Builder(ctx, DONE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setNumber(count)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(DONE_NOTIFICATION_ID, noti) }
            .onFailure { Log.w("NOTI", "完成通知发送失败: ${it.message}") }
        Log.i("NOTI", "下载完成通知：$title / $line")
    }

    /** 用户查看了完成任务（点通知进入下载页）后清空合并列表并移除通知 */
    fun clearDone(ctx: Context) {
        doneLines.clear()
        runCatching { ctx.getSystemService(NotificationManager::class.java)?.cancel(DONE_NOTIFICATION_ID) }
    }

    /** 队列结束（或仅 Wi-Fi 挂起）：收起进度通知与前台服务；完成提醒已由合并通知承担 */
    fun finish(ctx: Context, tasks: List<DownloadTask>) {
        runCatching {
            ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            ctx.stopService(Intent(ctx, DownloadService::class.java))
        }
    }

    private fun push(ctx: Context, title: String, text: String, percent: Int) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIFICATION_ID, build(ctx, title, text, percent)) }
    }

    fun cancel(ctx: Context) {
        runCatching {
            ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            ctx.stopService(Intent(ctx, DownloadService::class.java))
        }
    }
}

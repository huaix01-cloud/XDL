package com.yg.xdl

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as SysSettings

/**
 * 悬浮球对外的小工具：权限判定、跳系统授权页、把动作转成 MainActivity 的 Intent。
 *
 * 交互设计参考魅族悬浮球：
 *  - 贴边常驻，可拖动，松手吸附到最近一侧边缘
 *  - 单击展开扇形快捷菜单（以球心为圆心、朝屏幕内侧展开的弧）
 *  - 点菜单外任意处收起；展开后一段时间无操作自动收起
 */
object FloatingBall {

    const val EXTRA_TAB = "xdl_tab"
    const val EXTRA_TEXT = "xdl_text"
    const val EXTRA_PASTE = "xdl_paste"
    const val EXTRA_AUTO_DOWNLOAD = "xdl_auto_dl"

    const val TAB_HOME = 0
    const val TAB_TASKS = 1
    const val TAB_SETTINGS = 2

    /** 扇形菜单动作 id */
    const val ACTION_PASTE_PARSE = "paste_parse"
    const val ACTION_TASKS = "tasks"
    const val ACTION_PAUSE_TOGGLE = "pause_toggle"

    fun canDraw(ctx: Context): Boolean = runCatching { SysSettings.canDrawOverlays(ctx) }.getOrDefault(false)

    fun permissionIntent(ctx: Context): Intent =
        Intent(SysSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 打开 XDL 主界面并附带一次性指令（跳页 / 粘贴解析 / 粘贴并下载） */
    fun openApp(ctx: Context, tab: Int? = null, text: String? = null, paste: Boolean = false, autoDownload: Boolean = false) {
        val i = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (tab != null) putExtra(EXTRA_TAB, tab)
            if (text != null) putExtra(EXTRA_TEXT, text)
            if (paste) putExtra(EXTRA_PASTE, true)
            if (autoDownload) putExtra(EXTRA_AUTO_DOWNLOAD, true)
        }
        runCatching { ctx.startActivity(i) }
            .onFailure { Log.w("BALL", "打开主界面失败: ${it.message}") }
    }
}

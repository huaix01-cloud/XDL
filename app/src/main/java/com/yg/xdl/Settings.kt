package com.yg.xdl

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeMode(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

/** 视频画质档位 */
enum class Quality(val label: String, val maxHeight: Int) {
    BEST("最佳画质", Int.MAX_VALUE),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480);
}

/**
 * 全局设置。全部用 Compose 的 mutableStateOf 存，改完 UI 自动重组；
 * 同时落盘到 SharedPreferences。
 */
object Settings {

    private const val PREF = "xdl_settings"

    private var sp: SharedPreferences? = null

    var theme by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var dynamicColor by mutableStateOf(false)
        private set
    var platform by mutableStateOf(Platform.X)
        private set
    var quality by mutableStateOf(Quality.BEST)
        private set
    var keepBest by mutableStateOf(true)
        private set
    var notifyDownload by mutableStateOf(false)
        private set
    var wifiOnly by mutableStateOf(false)
        private set
    var maxConcurrent by mutableStateOf(2)
        private set
    var autoUpdate by mutableStateOf(true)
        private set
    var saveRoot by mutableStateOf("Movies/XDL")
        private set

    // ---- 悬浮球（1.5.0）
    /** 用户是否启用悬浮球（真正常驻系统上层需要 SYSTEM_ALERT_WINDOW） */
    var ballEnabled by mutableStateOf(false)
        private set
    /** 展开后自动收起的秒数；0 = 不自动收起 */
    var ballAutoCollapseSec by mutableStateOf(3)
        private set
    /** 吸附在哪一侧："R" 右 / "L" 左 */
    var ballSide by mutableStateOf("R")
        private set
    /** 吸附位置在安全纵向区间里的比例 0..1 */
    var ballYFraction by mutableStateOf(0.55f)
        private set

    // ---- 最近解析（1.5.0 新增：主流下载器常见的「历史链接」）
    var recent by mutableStateOf<List<String>>(emptyList())
        private set

    val versionName: String = "1.5.0"

    fun init(ctx: Context) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        sp = p
        theme = runCatching { ThemeMode.valueOf(p.getString("theme", "SYSTEM")!!) }
            .getOrDefault(ThemeMode.SYSTEM)
        dynamicColor = p.getBoolean("dynamicColor", false)
        platform = Platform.fromName(p.getString("platform", "X"))
        quality = runCatching { Quality.valueOf(p.getString("quality", "BEST")!!) }
            .getOrDefault(Quality.BEST)
        keepBest = p.getBoolean("keepBest", true)
        notifyDownload = p.getBoolean("notifyDownload", false)
        wifiOnly = p.getBoolean("wifiOnly", false)
        maxConcurrent = p.getInt("maxConcurrent", 2).coerceIn(1, 4)
        autoUpdate = p.getBoolean("autoUpdate", true)
        saveRoot = p.getString("saveRoot", "Movies/XDL") ?: "Movies/XDL"
        ballEnabled = p.getBoolean("ballEnabled", false)
        ballAutoCollapseSec = p.getInt("ballAutoCollapseSec", 3).let { if (it in listOf(0, 2, 3, 5, 8)) it else 3 }
        ballSide = p.getString("ballSide", "R")?.takeIf { it == "L" || it == "R" } ?: "R"
        ballYFraction = p.getFloat("ballYFraction", 0.55f).coerceIn(0f, 1f)
        recent = p.getString("recentLinks", "").orEmpty()
            .split('\n').map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_RECENT)
    }

    private const val MAX_RECENT = 6

    /** 记录一条解析过的链接：去重、最近的排最前、最多保留 6 条 */
    fun addRecent(url: String) {
        val v = url.trim()
        if (v.isEmpty()) return
        val next = (listOf(v) + recent.filter { it != v }).take(MAX_RECENT)
        recent = next
        put { putString("recentLinks", next.joinToString("\n")) }
    }

    fun clearRecent() {
        recent = emptyList()
        put { remove("recentLinks") }
    }

    private fun put(block: SharedPreferences.Editor.() -> Unit) {
        val e = sp?.edit() ?: return
        e.block()
        e.apply()
    }

    fun updateTheme(v: ThemeMode) {
        theme = v
        put { putString("theme", v.name) }
    }

    fun updateDynamicColor(v: Boolean) {
        dynamicColor = v
        put { putBoolean("dynamicColor", v) }
    }

    fun updatePlatform(v: Platform) {
        platform = v
        put { putString("platform", v.name) }
    }

    fun updateQuality(v: Quality) {
        quality = v
        put { putString("quality", v.name) }
    }

    fun updateKeepBest(v: Boolean) {
        keepBest = v
        put { putBoolean("keepBest", v) }
    }

    fun updateNotifyDownload(v: Boolean) {
        notifyDownload = v
        put { putBoolean("notifyDownload", v) }
    }

    fun updateWifiOnly(v: Boolean) {
        wifiOnly = v
        put { putBoolean("wifiOnly", v) }
        // 关掉「仅 Wi-Fi」时把正在等 Wi-Fi 的队列立刻放行
        DownloadCenter.onWifiConstraintChanged()
    }

    fun updateMaxConcurrent(v: Int) {
        maxConcurrent = v.coerceIn(1, 4)
        put { putInt("maxConcurrent", maxConcurrent) }
    }

    fun updateAutoUpdate(v: Boolean) {
        autoUpdate = v
        put { putBoolean("autoUpdate", v) }
    }

    fun updateSaveRoot(v: String) {
        saveRoot = v
        put { putString("saveRoot", v) }
    }

    fun updateBallEnabled(v: Boolean) {
        ballEnabled = v
        put { putBoolean("ballEnabled", v) }
    }

    fun updateBallAutoCollapseSec(v: Int) {
        ballAutoCollapseSec = v
        put { putInt("ballAutoCollapseSec", v) }
    }

    fun updateBallSide(v: String) {
        ballSide = v
        put { putString("ballSide", v) }
    }

    fun updateBallYFraction(v: Float) {
        ballYFraction = v.coerceIn(0f, 1f)
        put { putFloat("ballYFraction", ballYFraction) }
    }

    /** 实际生效的画质（勾了「保持最佳」就强制 BEST） */
    val effectiveQuality: Quality
        get() = if (keepBest) Quality.BEST else quality
}

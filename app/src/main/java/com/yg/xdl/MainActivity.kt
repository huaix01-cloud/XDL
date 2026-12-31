package com.yg.xdl

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import com.yg.xdl.ui.miuix.MiuixTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.yg.xdl.ui.MainScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** 待解析的链接（分享 / 点链接 / 处理文本 / 悬浮球带过来的） */
    private val incoming = mutableStateOf<String?>(null)
    /** 解析成功后是否立刻入队下载（悬浮球「极速下载」） */
    private val incomingAuto = mutableStateOf(false)
    /** 请求切换底部 tab（悬浮球「下载列表」用）；null 表示无请求 */
    private val tabRequest = mutableStateOf<Int?>(null)
    /** 1.5.0：检测到的剪贴板链接（首页顶部提示卡片，一键解析） */
    private val clipHint = mutableStateOf<String?>(null)

    private var pendingPaste = false
    private var pendingAutoDownload = false

    // 独立于 Activity 生命周期的 scope：重建时别把正在跑的探测一起取消
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 悬浮窗授权页返回：授权成功就把悬浮球开起来 */
    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (FloatingBall.canDraw(this)) {
            Settings.updateBallEnabled(true)
            FloatingBallService.start(this)
            Log.i("BALL", "悬浮窗权限已授予，启动悬浮球")
        } else {
            Toast.makeText(this, "未授予悬浮窗权限，悬浮球未开启", Toast.LENGTH_SHORT).show()
            Log.w("BALL", "悬浮窗权限未授予")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySystemBarStyle()
        super.onCreate(savedInstanceState)

        // Settings / Log / DownloadCenter / NetWatch 已由 XdlApp 初始化（悬浮球服务单独拉起进程时也保证就绪）
        requestNotificationPermission()

        Log.i(
            "App",
            "启动 v${Settings.versionName} sdk=${Build.VERSION.SDK_INT} " +
                "画质=${Settings.effectiveQuality.label} 悬浮球=${Settings.ballEnabled}"
        )

        handleIntent(intent)

        setContent {
            val systemDark = isSystemInDarkTheme()
            val dark = effectiveDark(systemDark)
            // 系统栏样式跟随 App 自己的主题（参考 Magisk：applySystemBarStyle）
            LaunchedEffect(dark, Settings.theme) { applySystemBarStyle() }
            XdlTheme(dark = dark, dynamic = Settings.dynamicColor) {
                Box(Modifier.fillMaxSize().background(MiuixTheme.colors.background)) {
                    MainScreen(
                        incoming = incoming,
                        incomingAuto = incomingAuto,
                        tabRequest = tabRequest,
                        clipHint = clipHint
                    )
                }
            }
        }

        appScope.launch {
            delay(400)
            NetWatch.probe()
        }
    }

    override fun onResume() {
        super.onResume()
        appScope.launch { NetWatch.probe() }
        ensureFloatingBall()
        detectClipboardLink()
        // 悬浮球把「粘贴解析 / 极速下载」转成打开本页面后再读剪贴板（此时 XDL 才有输入焦点）
        if (pendingPaste) {
            pendingPaste = false
            val text = readClipboard()
            if (!text.isNullOrBlank()) {
                incomingAuto.value = pendingAutoDownload
                incoming.value = text
                Log.i("BALL", "剪贴板读取成功，长度=${text.length} 自动下载=${pendingAutoDownload}")
            } else {
                Toast.makeText(this, "剪贴板为空或无法读取", Toast.LENGTH_SHORT).show()
                Log.w("BALL", "剪贴板为空或无法读取")
            }
            pendingAutoDownload = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** 设置页开关打开悬浮球但还没有悬浮窗权限时调用 */
    fun requestOverlayPermission() {
        runCatching { overlayPermLauncher.launch(FloatingBall.permissionIntent(this)) }
            .onFailure { Log.w("BALL", "打不开悬浮窗授权页: ${it.message}") }
    }

    /** 剪贴板里出现了能识别的链接就提示（主流下载器的常见做法；不自动弹窗打扰，只在首页显示一条可点卡片） */
    private fun detectClipboardLink() {
        val text = readClipboard()?.trim().orEmpty()
        if (text.isEmpty() || text == incoming.value) {
            clipHint.value = null
            return
        }
        val ok = runCatching { Parser.detect(text) }.isSuccess
        clipHint.value = if (ok) text else null
    }

    private fun ensureFloatingBall() {
        if (Settings.ballEnabled && FloatingBall.canDraw(this) && !FloatingBallService.running) {
            FloatingBallService.start(this)
        }
    }

    private fun readClipboard(): String? = runCatching {
        val cm = getSystemService(ClipboardManager::class.java)
        cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
    }.getOrNull()

    private fun handleIntent(i: Intent?) {
        if (i == null) return

        val tab = i.getIntExtra(FloatingBall.EXTRA_TAB, -1)
        if (tab >= 0) {
            tabRequest.value = tab
            // 从完成通知（或快捷入口）进入下载页：清掉合并通知
            if (tab == FloatingBall.TAB_TASKS) DownloadNotifier.clearDone(this)
        }
        if (i.getBooleanExtra(FloatingBall.EXTRA_PASTE, false)) {
            pendingPaste = true
            pendingAutoDownload = i.getBooleanExtra(FloatingBall.EXTRA_AUTO_DOWNLOAD, false)
        }
        val auto = i.getBooleanExtra(FloatingBall.EXTRA_AUTO_DOWNLOAD, false)
        val text = i.getStringExtra(FloatingBall.EXTRA_TEXT) ?: extract(i)
        if (!text.isNullOrBlank()) {
            incomingAuto.value = auto
            incoming.value = text
        }

        // 一次性指令用完即清，避免 Activity 重建时重复触发
        i.removeExtra(FloatingBall.EXTRA_TAB)
        i.removeExtra(FloatingBall.EXTRA_PASTE)
        i.removeExtra(FloatingBall.EXTRA_TEXT)
        i.removeExtra(FloatingBall.EXTRA_AUTO_DOWNLOAD)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runCatching {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9001)
                }
            }
        }
    }

    /** 从分享 / 点开链接 / 文本处理 里取出链接 */
    private fun extract(i: Intent?): String? {
        if (i == null) return null
        val raw = when (i.action) {
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_PROCESS_TEXT ->
                i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        } ?: return null

        // 平台由 Parser 按链接自动识别：能认出平台就把原文交出去（X / B站都走这条）
        return runCatching {
            Parser.detect(raw)
            raw.trim()
        }.getOrNull()
    }
}

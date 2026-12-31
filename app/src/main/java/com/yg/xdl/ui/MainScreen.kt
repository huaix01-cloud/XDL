package com.yg.xdl.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.yg.xdl.R
import com.yg.xdl.ui.miuix.MiuixNavItem
import com.yg.xdl.ui.miuix.MiuixNavigationBar
import com.yg.xdl.ui.miuix.MiuixTheme
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * 主界面（Miuix / HyperOS 结构）：
 *   页面内容（HorizontalPager 三页可横滑） + 底部 MiuixNavigationBar。
 * 结构参考 KernelSU manager 的 Miuix 版页面（Scaffold 顶栏 + 可折叠大标题 + 列表卡片）。
 */
enum class XdlTab(val label: String) {
    HOME("首页"), TASKS("下载"), SETTINGS("设置")
}

@Composable
private fun tabIcon(tab: XdlTab): ImageVector = when (tab) {
    XdlTab.HOME -> ImageVector.vectorResource(R.drawable.ic_home_miuix)
    XdlTab.TASKS -> ImageVector.vectorResource(R.drawable.ic_download)
    XdlTab.SETTINGS -> Icons.Outlined.Settings
}

@Composable
fun MainScreen(
    incoming: MutableState<String?>,
    incomingAuto: MutableState<Boolean>,
    tabRequest: MutableState<Int?>,
    clipHint: MutableState<String?>,
) {
    val scope = rememberCoroutineScope()
    val tabs = XdlTab.entries
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    // 状态提升到这一层：翻页时 HomeScreen 可能被回收，解析结果不丢（1.2.6 起的老约定继续保留）
    val homeState = remember { HomeState() }

    // 悬浮球「下载列表」等外部请求切页
    LaunchedEffect(tabRequest.value) {
        val t = tabRequest.value ?: return@LaunchedEffect
        // 冷启动首帧 Pager 还没完成测量，等布局就绪再切页；切完再清空请求
        if (t in tabs.indices) {
            while (pagerState.layoutInfo.pageSize <= 0) withFrameNanos { }
            pagerState.scrollToPage(t)
        }
        tabRequest.value = null
    }

    BackHandler(enabled = pagerState.currentPage != 0) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    Column(Modifier.fillMaxSize().background(MiuixTheme.colors.surface)) {
        Box(Modifier.weight(1f).fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 0
            ) { page ->
                when (tabs[page]) {
                    XdlTab.HOME -> HomeScreen(
                        st = homeState,
                        incoming = incoming.value,
                        autoDownload = incomingAuto.value,
                        clipHint = clipHint.value,
                        onConsumeClip = { clipHint.value = null },
                        onConsumedIncoming = {
                            incoming.value = null
                            incomingAuto.value = false
                        }
                    )
                    XdlTab.TASKS -> TasksScreen()
                    XdlTab.SETTINGS -> SettingsScreen()
                }
            }
        }
        MiuixNavigationBar(
            items = tabs.map { MiuixNavItem(label = it.label, icon = tabIcon(it)) },
            selectedIndex = pagerState.currentPage,
            onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } }
        )
    }
}

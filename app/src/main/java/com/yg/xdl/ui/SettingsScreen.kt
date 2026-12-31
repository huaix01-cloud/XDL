package com.yg.xdl.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.yg.xdl.FloatingBall
import com.yg.xdl.FloatingBallService
import com.yg.xdl.FolderOpener
import com.yg.xdl.MainActivity
import com.yg.xdl.Platform
import com.yg.xdl.Quality
import com.yg.xdl.R
import com.yg.xdl.Settings
import com.yg.xdl.ThemeMode
import com.yg.xdl.ui.miuix.MiuixCard
import com.yg.xdl.ui.miuix.MiuixDimens
import com.yg.xdl.ui.miuix.MiuixSettingsDropdownRow
import com.yg.xdl.ui.miuix.MiuixSettingsRow
import com.yg.xdl.ui.miuix.MiuixSettingsSwitchRow
import com.yg.xdl.ui.miuix.MiuixSingleChoiceDialog
import com.yg.xdl.ui.miuix.MiuixSmallTitle
import com.yg.xdl.ui.miuix.MiuixTheme
import com.yg.xdl.ui.miuix.MiuixTopAppBar

private enum class SettingsDialog { MAX_CONCURRENT, AUTO_COLLAPSE, THEME, PLATFORMS, QUALITY }

/**
 * 设置页（HyperOS / Miuix 布局）：
 *  可折叠大标题「设置」+ 分组小标题 + 圆角卡片 + 圆角图标块设置行（开关/下拉/跳转）。
 */
@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val listState = rememberLazyListState()
    val c = MiuixTheme.colors
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }

    val granted = FloatingBall.canDraw(ctx)
    val collapseOptions = remember { listOf(2 to "2 秒", 3 to "3 秒", 5 to "5 秒", 8 to "8 秒", 0 to "不自动收起") }
    val collapseIndex = collapseOptions.indexOfFirst { it.first == Settings.ballAutoCollapseSec }.coerceAtLeast(0)

    Box(Modifier.fillMaxSize().background(c.surface)) {
        Column(Modifier.fillMaxSize()) {
            MiuixTopAppBar(
                title = "设置",
                scroll = { listState.firstVisibleItemIndex * 200 + listState.firstVisibleItemScrollOffset }
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = MiuixDimens.PageHorizontal,
                    end = MiuixDimens.PageHorizontal,
                    top = 2.dp,
                    bottom = 28.dp
                )
            ) {
                // ---------------- 下载与 X 解析
                item {
                    MiuixSmallTitle("下载与 X 解析")
                    MiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        MiuixSettingsSwitchRow(
                            title = "始终选最高画质",
                            summary = "X 视频有更高分辨率就下最高清 MP4（4K/1080p）；关闭后按画质上限选",
                            checked = Settings.keepBest,
                            leading = ImageVector.vectorResource(R.drawable.ic_arrow_downward),
                            onCheckedChange = { Settings.updateKeepBest(it) }
                        )
                        MiuixSettingsDropdownRow(
                            title = "视频画质上限",
                            summary = if (Settings.keepBest) "当前被「始终选最高画质」接管" else "超过上限的清晰度会自动跳过",
                            currentValue = Settings.effectiveQuality.label,
                            leading = ImageVector.vectorResource(R.drawable.ic_download),
                            enabled = !Settings.keepBest,
                            onClick = { dialog = SettingsDialog.QUALITY }
                        )
                        MiuixSettingsSwitchRow(
                            title = "仅 Wi-Fi 下载",
                            summary = "非 Wi-Fi 时队列挂起，连上 Wi-Fi 自动继续",
                            checked = Settings.wifiOnly,
                            leading = ImageVector.vectorResource(R.drawable.ic_wifi),
                            onCheckedChange = { Settings.updateWifiOnly(it) }
                        )
                        MiuixSettingsSwitchRow(
                            title = "下载进度通知",
                            summary = "用前台通知展示后台进度；任务完成时另发「下载完成」合并通知",
                            checked = Settings.notifyDownload,
                            leading = ImageVector.vectorResource(R.drawable.ic_notifications),
                            onCheckedChange = { Settings.updateNotifyDownload(it) }
                        )
                        MiuixSettingsDropdownRow(
                            title = "最大同时下载数",
                            summary = "同时最多下载的任务数（其余排队）",
                            currentValue = "${Settings.maxConcurrent} 个",
                            leading = ImageVector.vectorResource(R.drawable.ic_download),
                            onClick = { dialog = SettingsDialog.MAX_CONCURRENT }
                        )
                        MiuixSettingsRow(
                            title = "文件保存位置",
                            summary = "/storage/emulated/0/${Settings.saveRoot}",
                            leading = ImageVector.vectorResource(R.drawable.ic_folder_open),
                            onClick = { FolderOpener.open(ctx, Settings.saveRoot) }
                        )
                        MiuixSettingsRow(
                            title = "支持的平台",
                            summary = "X（Twitter，主要）· 哔哩哔哩（粘贴链接自动识别）",
                            leading = ImageVector.vectorResource(R.drawable.ic_language),
                            showDivider = false,
                            onClick = { dialog = SettingsDialog.PLATFORMS }
                        )
                    }
                }

                // ---------------- 悬浮球
                item {
                    MiuixSmallTitle("悬浮球（HyperOS 快捷球）")
                    MiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        MiuixSettingsSwitchRow(
                            title = "启用悬浮球",
                            summary = "置顶显示在屏幕边缘：48dp 半透明小球，单击展开 3 个纯图标快捷项；支持拖动吸附、点外部/自动收起",
                            checked = Settings.ballEnabled,
                            leading = ImageVector.vectorResource(R.drawable.ic_arrow_downward),
                            onCheckedChange = { checked ->
                                if (!checked) {
                                    Settings.updateBallEnabled(false)
                                    FloatingBallService.stop(ctx)
                                } else if (FloatingBall.canDraw(ctx)) {
                                    Settings.updateBallEnabled(true)
                                    FloatingBallService.start(ctx)
                                } else {
                                    val act = ctx as? MainActivity
                                    if (act != null) act.requestOverlayPermission()
                                    else Toast.makeText(ctx, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        MiuixSettingsDropdownRow(
                            title = "展开后自动收起",
                            currentValue = collapseOptions[collapseIndex].second,
                            leading = ImageVector.vectorResource(R.drawable.ic_pause),
                            onClick = { dialog = SettingsDialog.AUTO_COLLAPSE }
                        )
                        MiuixSettingsRow(
                            title = "悬浮窗权限",
                            summary = if (granted) "已授权 · 点击可去系统设置关闭" else "未授权 · 点击前往开启",
                            leading = ImageVector.vectorResource(R.drawable.ic_folder_open),
                            onClick = {
                                runCatching { ctx.startActivity(FloatingBall.permissionIntent(ctx)) }
                            }
                        )
                        MiuixSettingsRow(
                            title = "快捷项说明",
                            summary = "粘贴解析（窗内直接解析并下载，不跳 App）· 下载列表 · 暂停/继续全部（只显示图标，符合 HyperOS 快捷球习惯）",
                            leading = ImageVector.vectorResource(R.drawable.ic_article),
                            showDivider = false,
                            showArrow = false,
                            onClick = { }
                        )
                    }
                }

                // ---------------- 外观
                item {
                    MiuixSmallTitle("外观")
                    MiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        MiuixSettingsDropdownRow(
                            title = "主题",
                            currentValue = Settings.theme.label,
                            leading = ImageVector.vectorResource(R.drawable.ic_dark_mode),
                            onClick = { dialog = SettingsDialog.THEME }
                        )
                        MiuixSettingsSwitchRow(
                            title = "动态取色",
                            summary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "按系统壁纸生成主色，其余保持 HyperOS / Miuix 令牌"
                            else "需要 Android 12 及以上",
                            checked = Settings.dynamicColor,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            showDivider = false,
                            leading = ImageVector.vectorResource(R.drawable.ic_light_mode),
                            onCheckedChange = { Settings.updateDynamicColor(it) }
                        )
                    }
                }

                // ---------------- 关于
                item {
                    MiuixSmallTitle("关于")
                    MiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        MiuixSettingsRow(
                            title = "XDL v${Settings.versionName}",
                            summary = "X（Twitter）为主的图片/视频下载器 · HyperOS / Miuix 风格",
                            leading = ImageVector.vectorResource(R.drawable.ic_language),
                            onClick = {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/huaix01-cloud/XDL"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )
                        MiuixSettingsSwitchRow(
                            title = "检查新版本",
                            summary = "仅记录开关，GitHub Releases 自动检查待接入",
                            checked = Settings.autoUpdate,
                            showDivider = false,
                            leading = ImageVector.vectorResource(R.drawable.ic_notifications),
                            onCheckedChange = { Settings.updateAutoUpdate(it) }
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    when (dialog) {
        SettingsDialog.MAX_CONCURRENT -> MiuixSingleChoiceDialog(
            title = "最大同时下载数",
            items = (1..4).map { "$it 个" },
            selectedIndex = (Settings.maxConcurrent - 1).coerceIn(0, 3),
            onSelect = {
                Settings.updateMaxConcurrent(it + 1)
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.AUTO_COLLAPSE -> MiuixSingleChoiceDialog(
            title = "展开后自动收起",
            items = collapseOptions.map { it.second },
            selectedIndex = collapseIndex,
            onSelect = {
                Settings.updateBallAutoCollapseSec(collapseOptions[it].first)
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.THEME -> MiuixSingleChoiceDialog(
            title = "主题",
            items = ThemeMode.entries.map { it.label },
            selectedIndex = Settings.theme.ordinal,
            onSelect = {
                Settings.updateTheme(ThemeMode.entries[it])
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.PLATFORMS -> MiuixSingleChoiceDialog(
            title = "支持的平台",
            items = Platform.entries.map { p -> p.label + " · " + if (p.enabled) "已支持" else "调研中" },
            selectedIndex = -1,
            onSelect = { dialog = null },
            onDismiss = { dialog = null }
        )
        SettingsDialog.QUALITY -> MiuixSingleChoiceDialog(
            title = "视频画质上限",
            items = Quality.entries.map { it.label },
            selectedIndex = Quality.entries.indexOf(Settings.quality),
            onSelect = {
                Settings.updateQuality(Quality.entries[it])
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        null -> Unit
    }
}

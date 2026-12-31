package com.yg.xdl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yg.xdl.DownloadCenter
import com.yg.xdl.DownloadTask
import com.yg.xdl.R
import com.yg.xdl.TaskStatus
import com.yg.xdl.ui.miuix.MiuixBadge
import com.yg.xdl.ui.miuix.MiuixCard
import com.yg.xdl.ui.miuix.MiuixCircularProgress
import com.yg.xdl.ui.miuix.MiuixDimens
import com.yg.xdl.ui.miuix.MiuixIconButton
import com.yg.xdl.ui.miuix.MiuixLinearProgress
import com.yg.xdl.ui.miuix.MiuixMiniButton
import com.yg.xdl.ui.miuix.MiuixSegmentedTabs
import com.yg.xdl.ui.miuix.MiuixShapes
import com.yg.xdl.ui.miuix.MiuixSnackbarHost
import com.yg.xdl.ui.miuix.MiuixText
import com.yg.xdl.ui.miuix.MiuixTheme
import com.yg.xdl.ui.miuix.MiuixTopAppBar
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 下载页（HyperOS / Miuix 布局）：
 *  大标题「下载」→ 概览卡片（统计 / 总进度 / 批量操作）→ 圆角分段筛选（全部/进行中/已完成/失败）
 *  → 任务卡片列表（环形进度 / 圆角图标块 / 胶囊进度条 / 可展开详情）
 */
@Composable
fun TasksScreen() {
    val ctx = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableIntStateOf(0) }
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles

    val all = DownloadCenter.tasks
    val running = all.filter {
        it.status == TaskStatus.QUEUED || it.status == TaskStatus.RUNNING || it.status == TaskStatus.PAUSED
    }
    val done = all.filter { it.status == TaskStatus.DONE }
    val failed = all.filter { it.status == TaskStatus.FAILED }
    val ordered = when (filter) {
        1 -> running
        2 -> done
        3 -> failed
        else -> running + failed + done
    }

    fun toast(msg: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    Box(Modifier.fillMaxSize().background(c.surface)) {
        Column(Modifier.fillMaxSize()) {
            MiuixTopAppBar(
                title = "下载",
                scroll = { listState.firstVisibleItemIndex * 240 + listState.firstVisibleItemScrollOffset },
                actions = {
                    MiuixBadge("共 ${all.size} 个")
                    Spacer(Modifier.width(12.dp))
                }
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = MiuixDimens.PageHorizontal,
                    end = MiuixDimens.PageHorizontal,
                    top = 2.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "overview") {
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            StatCell("全部", all.size, Modifier.weight(1f))
                            StatDivider()
                            StatCell("进行中", running.size, Modifier.weight(1f), accent = true)
                            StatDivider()
                            StatCell("已完成", done.size, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(14.dp))
                        MiuixLinearProgress(
                            progress = if (all.isEmpty()) 0f else done.size.toFloat() / all.size,
                            modifier = Modifier.fillMaxWidth(),
                            height = 6.dp
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiuixMiniButton(
                                text = if (DownloadCenter.paused) "继续全部" else "暂停全部",
                                onClick = {
                                    if (DownloadCenter.paused) DownloadCenter.resumeAll() else DownloadCenter.pauseAll()
                                    toast(if (DownloadCenter.paused) "已暂停排队中的任务" else "已继续下载")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            MiuixMiniButton(
                                text = "重试失败",
                                onClick = {
                                    DownloadCenter.retryAllFailed()
                                    toast("已重试失败任务")
                                },
                                modifier = Modifier.weight(1f),
                                enabled = failed.isNotEmpty()
                            )
                            MiuixMiniButton(
                                text = "清空记录",
                                onClick = {
                                    DownloadCenter.clearFailed()
                                    DownloadCenter.clearDone()
                                    expandedKey = null
                                    toast("已清空记录（已保存的文件保留）")
                                },
                                modifier = Modifier.weight(1f),
                                enabled = failed.isNotEmpty() || done.isNotEmpty()
                            )
                        }
                        if (DownloadCenter.waitingWifi) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.tertiaryContainer)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    ImageVector.vectorResource(R.drawable.ic_wifi),
                                    contentDescription = null,
                                    tint = c.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                MiuixText(
                                    "已开启仅 Wi-Fi 下载 · 当前非 Wi-Fi，队列已挂起，连上后自动继续",
                                    style = ts.footnote1,
                                    color = c.onTertiaryContainer,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                item(key = "filter") {
                    MiuixSegmentedTabs(
                        options = listOf("全部", "进行中", "已完成", "失败"),
                        selectedIndex = filter,
                        onSelect = { filter = it }
                    )
                }

                if (ordered.isEmpty()) {
                    item(key = "empty") {
                        MiuixCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 22.dp,
                            insideMargin = PaddingValues(horizontal = 24.dp, vertical = 34.dp)
                        ) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(c.secondaryContainerVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_download),
                                        contentDescription = null,
                                        tint = c.onSurfaceVariantSummary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                MiuixText(
                                    if (all.isEmpty()) "还没有下载任务" else "这个分类下没有任务",
                                    style = ts.headline1,
                                    color = c.onSurfaceContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                MiuixText(
                                    if (all.isEmpty()) "去首页粘贴 X 链接，或在任意界面点悬浮球「粘贴解析」直接下载"
                                    else "切换上方分类看看其它任务",
                                    style = ts.footnote1,
                                    color = c.onBackgroundVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(ordered, key = { it.key }) { task ->
                        TaskCard(
                            task = task,
                            expanded = expandedKey == task.key,
                            onToggleExpand = { expandedKey = if (expandedKey == task.key) null else task.key },
                            onRetry = {
                                DownloadCenter.retry(task)
                                toast("已重试")
                            },
                            onDelete = {
                                DownloadCenter.remove(task)
                                if (expandedKey == task.key) expandedKey = null
                            },
                            onOpen = { DownloadCenter.openFile(ctx, task) }
                        )
                    }
                }
            }
        }
        MiuixSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(0.6.dp).height(32.dp).background(MiuixTheme.colors.dividerLine))
}

@Composable
private fun StatCell(label: String, value: Int, modifier: Modifier = Modifier, accent: Boolean = false) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "$value",
            style = ts.title2.copy(fontWeight = FontWeight.SemiBold),
            color = if (accent && value > 0) c.primary else c.onSurfaceContainer
        )
        Spacer(Modifier.height(1.dp))
        Text(label, style = ts.footnote2.copy(fontSize = 12.sp), color = c.onBackgroundVariant)
    }
}

@Composable
private fun TaskCard(
    task: DownloadTask,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val isRunning = task.status == TaskStatus.RUNNING
    val isDone = task.status == TaskStatus.DONE
    val isFailed = task.status == TaskStatus.FAILED

    MiuixCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 前缀：下载中显示环形进度，其余显示圆角图标块（HyperOS 风格）
            when {
                isRunning -> MiuixCircularProgress(
                    progress = task.progress,
                    size = 44.dp,
                    strokeWidth = 4.dp,
                    centerText = "${(task.progress * 100).roundToInt()}%"
                )
                else -> Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isFailed -> c.errorContainer
                                isDone -> c.tertiaryContainer
                                else -> c.secondaryContainerVariant
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isFailed -> Text(
                            "!",
                            style = ts.headline1.copy(fontWeight = FontWeight.Bold),
                            color = c.error
                        )
                        isDone -> Icon(
                            ImageVector.vectorResource(R.drawable.ic_download),
                            contentDescription = "已完成",
                            tint = c.onTertiaryContainer,
                            modifier = Modifier.size(21.dp)
                        )
                        else -> Icon(
                            ImageVector.vectorResource(R.drawable.ic_pause),
                            contentDescription = "已暂停",
                            tint = c.onSurfaceContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    task.savedName ?: "${task.title} · ${task.kindLabel}",
                    style = ts.headline2.copy(fontWeight = FontWeight.Medium),
                    color = c.onSurfaceContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                MiuixText(
                    taskSupporting(task),
                    style = ts.footnote1,
                    color = if (isFailed) c.error else c.onBackgroundVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(4.dp))

            when {
                isFailed -> MiuixIconButton(onClick = onRetry) {
                    Icon(
                        ImageVector.vectorResource(R.drawable.ic_arrow_downward),
                        contentDescription = "重试",
                        tint = c.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                isDone -> MiuixIconButton(onClick = onToggleExpand) {
                    Icon(
                        if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = if (expanded) "收起" else "展开",
                        tint = c.onSurfaceVariantActions
                    )
                }
                else -> MiuixIconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = if (isRunning) "取消" else "删除",
                        tint = c.onSurfaceVariantActions,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (isRunning) {
            Spacer(Modifier.height(10.dp))
            MiuixLinearProgress(progress = task.progress, modifier = Modifier.fillMaxWidth(), height = 6.dp)
        }

        if (expanded && isDone) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(0.6.dp).background(c.dividerLine))
            Spacer(Modifier.height(10.dp))
            val detail = buildString {
                append("画质 ")
                append(task.qualityLabel)
                append(" · ")
                append(task.mime)
                if (task.bytes > 0) append(" · ${bytesText(task.bytes)}")
            }
            MiuixText(detail, style = ts.footnote1, color = c.onBackgroundVariant)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixMiniButton(text = "打开文件", onClick = onOpen, modifier = Modifier.weight(1f))
                MiuixMiniButton(text = "删除记录", onClick = onDelete, modifier = Modifier.weight(1f), danger = true)
            }
        }
    }
}

package com.yg.xdl.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yg.xdl.DownloadCenter
import com.yg.xdl.ImageCache
import com.yg.xdl.MediaItem
import com.yg.xdl.NetWatch
import com.yg.xdl.Parser
import com.yg.xdl.Platform
import com.yg.xdl.R
import com.yg.xdl.Settings
import com.yg.xdl.ThemeMode
import com.yg.xdl.TweetResult
import com.yg.xdl.ui.miuix.MiuixBadge
import com.yg.xdl.ui.miuix.MiuixButton
import com.yg.xdl.ui.miuix.MiuixCard
import com.yg.xdl.ui.miuix.MiuixDimens
import com.yg.xdl.ui.miuix.MiuixIconButton
import com.yg.xdl.ui.miuix.MiuixLinearProgress
import com.yg.xdl.ui.miuix.MiuixMiniButton
import com.yg.xdl.ui.miuix.MiuixShapes
import com.yg.xdl.ui.miuix.MiuixSnackbarHost
import com.yg.xdl.ui.miuix.MiuixText
import com.yg.xdl.ui.miuix.MiuixTextField
import com.yg.xdl.ui.miuix.MiuixTheme
import com.yg.xdl.ui.miuix.MiuixTopAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主页状态提升到 App 层：切到「下载」「设置」再回来，解析结果还在。
 */
class HomeState {
    var url by mutableStateOf("")
    var loading by mutableStateOf(false)
    var parseProgress by mutableStateOf(0f)
    var tweet by mutableStateOf<TweetResult?>(null)
    var selected by mutableStateOf<Set<Int>>(emptySet())
    var error by mutableStateOf("")
    var status by mutableStateOf("")
}

/**
 * 首页（HyperOS / Miuix 布局，以 X（Twitter）下载为主）：
 *  大标题 XDL + 网络状态胶囊 → 「解析链接」超级卡片（输入框 + 粘贴/清空 + 主按钮）
 *  → 剪贴板建议条 → 解析结果卡片（作者头像/正文/两列媒体网格 + 勾选 + 下载所选）
 *  → 最近解析分组列表 / 空态说明卡
 */
@Composable
fun HomeScreen(
    st: HomeState,
    incoming: String?,
    autoDownload: Boolean,
    clipHint: String?,
    onConsumeClip: () -> Unit,
    onConsumedIncoming: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val dark = when (Settings.theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    fun toast(msg: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    fun enqueueSelected(): Int {
        val t = st.tweet ?: return 0
        val picks = st.selected.sorted()
        if (picks.isEmpty()) return 0
        picks.forEach { i ->
            DownloadCenter.enqueue(
                platform = t.platform,
                handle = t.handle,
                tweetId = t.id,
                media = t.media[i],
                index = i,
                qualityLabel = Settings.effectiveQuality.label
            )
        }
        st.status = "已加入下载队列 ${picks.size} 个 · 可在「下载」页查看进度"
        return picks.size
    }

    fun analyze(raw: String, thenDownload: Boolean = false) {
        val text = raw.trim()
        if (text.isEmpty()) {
            st.error = "先粘贴一条 X 推文链接"
            return
        }
        if (st.loading) return
        st.loading = true
        st.error = ""
        st.status = ""
        st.tweet = null
        st.selected = emptySet()
        st.parseProgress = 0f
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) { Parser.parse(text, Settings.effectiveQuality) }
            }
            res.onSuccess { r ->
                NetWatch.noteReachable()
                st.tweet = r
                st.selected = r.media.indices.toSet()
                st.parseProgress = 1f
                Settings.addRecent(text)
                if (r.media.isEmpty()) {
                    st.error = "这条推文里没有可下载的图片或视频（纯文字 / 已被删除）"
                } else {
                    st.status = "已解析 @${r.handle} · ${r.media.size} 个媒体 · ${Settings.effectiveQuality.label}"
                    if (thenDownload) {
                        val n = enqueueSelected()
                        if (n > 0) toast("开始下载 $n 个")
                    }
                }
            }.onFailure { e ->
                st.error = e.message ?: "解析失败"
            }
            st.loading = false
        }
    }

    // 解析进度（视觉上平滑逼近 92%，完成跳 100%）
    LaunchedEffect(st.loading) {
        if (st.loading) {
            st.parseProgress = 0f
            while (st.loading && st.parseProgress < 0.92f) {
                delay(90)
                st.parseProgress += (0.92f - st.parseProgress) * 0.2f
            }
        }
    }

    // 外部送入的链接（分享 / 点链接 / 悬浮球窗内解析不跳 App，只有系统分享进来才走这里）
    LaunchedEffect(incoming) {
        val v = incoming ?: return@LaunchedEffect
        st.url = v
        analyze(v, thenDownload = autoDownload)
        onConsumedIncoming()
    }

    Box(Modifier.fillMaxSize().background(c.surface)) {
        Column(Modifier.fillMaxSize()) {
            MiuixTopAppBar(
                title = "XDL",
                scroll = { scrollState.value },
                actions = {
                    NetPill()
                    Spacer(Modifier.width(2.dp))
                    MiuixIconButton(onClick = {
                        val target = if (dark) ThemeMode.LIGHT else ThemeMode.DARK
                        Settings.updateTheme(target)
                    }) {
                        Icon(
                            ImageVector.vectorResource(if (dark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode),
                            contentDescription = "切换深浅色",
                            tint = c.onSurfaceContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = MiuixDimens.PageHorizontal)
            ) {
                // ---------------- 解析输入：HyperOS 超级卡片
                MiuixCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "解析链接",
                            style = ts.title3.copy(fontWeight = FontWeight.SemiBold),
                            color = c.onSurfaceContainer
                        )
                        Spacer(Modifier.weight(1f))
                        MiuixBadge("X 为主 · 也支持 B 站")
                    }
                    Spacer(Modifier.height(12.dp))
                    MiuixTextField(
                        value = st.url,
                        onValueChange = { st.url = it },
                        placeholder = "粘贴 x.com / twitter.com 推文链接",
                        leadingIcon = ImageVector.vectorResource(R.drawable.ic_language),
                        minLines = 1,
                        maxLines = 3,
                        trailingIcon = if (st.url.isNotEmpty()) {
                            {
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(c.surfaceContainer)
                                        .clickable(role = Role.Button) {
                                            st.url = ""
                                            st.tweet = null
                                            st.error = ""
                                            st.status = ""
                                            st.parseProgress = 0f
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "清空链接",
                                        tint = c.onSurfaceVariantSummary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            {
                                MiuixMiniButton(
                                    text = "粘贴",
                                    onClick = {
                                        val t = clipboard.getText()?.text
                                        if (!t.isNullOrBlank()) {
                                            st.url = t.trim()
                                            st.error = ""
                                        } else {
                                            toast("剪贴板是空的")
                                        }
                                    }
                                )
                            }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    MiuixButton(
                        text = when {
                            st.loading -> "正在解析…"
                            st.tweet != null -> "重新解析"
                            else -> "解析链接"
                        },
                        onClick = { analyze(st.url) },
                        enabled = !st.loading && st.url.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = ImageVector.vectorResource(if (st.tweet != null) R.drawable.ic_article else R.drawable.ic_arrow_downward)
                    )
                    if (st.loading) {
                        Spacer(Modifier.height(12.dp))
                        MiuixLinearProgress(progress = st.parseProgress, modifier = Modifier.fillMaxWidth())
                    }
                    if (st.error.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.errorContainer)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            MiuixText(st.error, style = ts.footnote1, color = c.error)
                        }
                    }
                    if (st.status.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        MiuixText(st.status, style = ts.footnote1, color = c.onBackgroundVariant)
                    }
                }

                // ---------------- 剪贴板检测到链接：HyperOS 建议条
                val hint = clipHint
                if (hint != null && hint != st.url && st.tweet == null && !st.loading) {
                    Spacer(Modifier.height(12.dp))
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        onClick = {
                            st.url = hint
                            onConsumeClip()
                            analyze(hint)
                        },
                        color = c.tertiaryContainer,
                        contentColor = c.onTertiaryContainer,
                        insideMargin = PaddingValues(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                ImageVector.vectorResource(R.drawable.ic_article),
                                contentDescription = null,
                                tint = c.onTertiaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                MiuixText("剪贴板里有链接", style = ts.headline2, color = c.onTertiaryContainer, maxLines = 1)
                                MiuixText(
                                    hint,
                                    style = ts.footnote1,
                                    color = c.onTertiaryContainer.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            MiuixBadge("一键解析")
                            Spacer(Modifier.width(2.dp))
                            MiuixIconButton(onClick = { onConsumeClip() }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "忽略",
                                    tint = c.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // ---------------- 解析结果：作者 / 正文 / 两列媒体网格 / 下载所选
                val t = st.tweet
                if (t != null) {
                    Spacer(Modifier.height(12.dp))
                    val media = t.media
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TweetAvatar(t)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        t.authorName.ifBlank { "@${t.handle}" },
                                        style = ts.headline2.copy(fontWeight = FontWeight.SemiBold),
                                        color = c.onSurfaceContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    MiuixBadge(t.platform.short)
                                }
                                Spacer(Modifier.height(1.dp))
                                MiuixText(
                                    "@${t.handle}${if (t.date.isNotBlank()) " · ${t.date.take(16)}" else ""}",
                                    style = ts.footnote1,
                                    color = c.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (t.text.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            MiuixText(
                                t.text.trim(),
                                style = ts.body2.copy(fontSize = 15.sp),
                                color = c.onSurfaceSecondary,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (media.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "媒体 ${media.size} 个",
                                    style = ts.subtitle,
                                    color = c.onBackgroundVariant
                                )
                                Spacer(Modifier.weight(1f))
                                val allSelected = st.selected.size == media.size
                                MiuixMiniButton(
                                    text = if (allSelected) "取消全选" else "全选",
                                    onClick = {
                                        st.selected = if (allSelected) emptySet() else media.indices.toSet()
                                    }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            media.chunked(2).forEach { rowItems ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        val idx = media.indexOf(item)
                                        MediaTile(
                                            item = item,
                                            selected = idx in st.selected,
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(
                                                    if (media.size == 1) Modifier.aspectRatio(16f / 10f)
                                                    else Modifier.height(132.dp)
                                                ),
                                            onToggle = {
                                                st.selected = if (idx in st.selected) st.selected - idx else st.selected + idx
                                            }
                                        )
                                    }
                                    if (rowItems.size == 1 && media.size > 1) {
                                        Spacer(Modifier.weight(1f).height(132.dp))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MiuixBadge("画质 ${Settings.effectiveQuality.label}")
                                Spacer(Modifier.width(6.dp))
                                MiuixBadge(if (media.any { it.isVideo }) "含视频" else "纯图片")
                                Spacer(Modifier.weight(1f))
                                MiuixText(
                                    if (media.any { it.isVideo }) "视频自动选最高清 MP4" else "图片取 name=orig 原图",
                                    style = ts.footnote2,
                                    color = c.onBackgroundVariant
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            MiuixButton(
                                text = if (st.selected.isEmpty()) "请选择要下载的媒体" else "下载所选（${st.selected.size}）",
                                onClick = {
                                    val n = enqueueSelected()
                                    if (n > 0) toast("已加入下载队列 · $n 个")
                                },
                                enabled = st.selected.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = ImageVector.vectorResource(R.drawable.ic_arrow_downward)
                            )
                        }
                    }
                }

                // ---------------- 最近解析
                if (Settings.recent.isNotEmpty() && st.tweet == null) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "最近解析",
                            style = ts.subtitle,
                            color = c.onBackgroundVariant,
                            modifier = Modifier.padding(start = 16.dp).weight(1f)
                        )
                        MiuixMiniButton(text = "清空", onClick = { Settings.clearRecent() })
                    }
                    Spacer(Modifier.height(6.dp))
                    MiuixCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, insideMargin = PaddingValues(vertical = 4.dp)) {
                        val list = Settings.recent
                        list.forEachIndexed { index, link ->
                            RecentLinkRow(
                                link = link,
                                showDivider = index != list.lastIndex,
                                onClick = {
                                    st.url = link
                                    analyze(link)
                                }
                            )
                        }
                    }
                }

                // ---------------- 空态引导（HyperOS 卡片）
                if (st.tweet == null && !st.loading && Settings.recent.isEmpty() &&
                    (clipHint == null || clipHint == st.url)
                ) {
                    Spacer(Modifier.height(12.dp))
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        insideMargin = PaddingValues(22.dp)
                    ) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(c.tertiaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "X",
                                    style = ts.title2.copy(fontWeight = FontWeight.Bold),
                                    color = c.onTertiaryContainer
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "粘贴 X 链接开始下载",
                                style = ts.title4.copy(fontWeight = FontWeight.SemiBold),
                                color = c.onSurfaceContainer
                            )
                            Spacer(Modifier.height(6.dp))
                            MiuixText(
                                "主要支持 X（Twitter）帖子：单图、多图、视频、GIF；可直接粘贴分享文案、x.com/i/web/status/… 链接或 t.co 短链，自动取原图与最高画质 MP4。",
                                style = ts.footnote1,
                                color = c.onBackgroundVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiuixBadge("原图")
                                MiuixBadge("最高画质 MP4")
                                MiuixBadge("悬浮窗内解析")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))
            }
        }
        MiuixSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** 顶栏网络状态胶囊：X 解析接口是否可达 + 延迟 */
@Composable
private fun NetPill(modifier: Modifier = Modifier) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val status = NetWatch.status
    val (dot, label) = when (status) {
        NetWatch.Status.OK -> c.primary to
            if (NetWatch.apiMillis > 0) "X ${NetWatch.apiMillis}ms" else "X 可用"
        NetWatch.Status.UNREACHABLE -> c.error to "X 不可达"
        NetWatch.Status.CHECKING -> c.onTertiaryContainer to "检测中"
        NetWatch.Status.OFFLINE -> c.error to "无网络"
        else -> c.disabledOnSurface to "X"
    }
    Row(
        modifier = modifier
            .clip(MiuixShapes.Capsule)
            .background(c.secondaryContainerVariant)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(5.dp))
        Text(label, style = ts.footnote2.copy(fontSize = 11.sp), color = c.onSurfaceSecondary, maxLines = 1)
    }
}

private fun shortLink(link: String): String {
    val id = Regex("""/status(?:es)?/(\d+)""").find(link)?.groupValues?.get(1)
    if (id != null) return "推文 · …${id.takeLast(6)}"
    return link.substringAfter("://").substringBefore("/").ifBlank { link }.take(28)
}

@Composable
private fun TweetAvatar(t: TweetResult) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val url = t.avatar
    val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = url) {
        value = if (url.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching { ImageCache.load(url, null) }.getOrNull()
        }
    }
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(c.secondaryContainerVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bmp!!,
                contentDescription = "@${t.handle} 头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                t.handle.take(1).uppercase().ifBlank { "X" },
                style = ts.headline1.copy(fontWeight = FontWeight.SemiBold),
                color = c.onSurfaceSecondary
            )
        }
    }
}

/** 两列媒体网格里的单个格子：圆角缩略图 + 视频播放标记 + 左上勾选圆点 + 底部类型角标 */
@Composable
private fun MediaTile(
    item: MediaItem,
    selected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val thumbUrl = item.thumb ?: if (!item.isVideo) item.url else null
    val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = thumbUrl) {
        value = if (thumbUrl.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching { ImageCache.load(thumbUrl, item.referer) }.getOrNull()
        }
    }
    val ring by animateColorAsState(if (selected) c.primary else Color.Transparent, tween(140), label = "tileRing")
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceContainerHigh)
            .border(2.dp, ring, RoundedCornerShape(16.dp))
            .clickable(role = Role.Checkbox, onClick = onToggle)
    ) {
        if (bmp != null) {
            Image(
                bmp!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    ImageVector.vectorResource(if (item.isVideo) R.drawable.ic_download else R.drawable.ic_article),
                    contentDescription = null,
                    tint = c.onSurfaceVariantSummary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        // 底部渐变让角标更清晰
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))))
        )
        if (item.isVideo) {
            Box(
                Modifier.align(Alignment.Center).size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "视频", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        // 左上勾选状态
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) c.primary else Color.Black.copy(alpha = 0.32f))
                .border(1.5.dp, if (selected) c.primary else Color.White.copy(alpha = 0.9f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = "已选择", tint = c.onPrimary, modifier = Modifier.size(15.dp))
            }
        }
        // 底部类型/时长角标
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(7.dp)
                .clip(MiuixShapes.Capsule)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                mediaBadge(item.kind, item.isVideo, item.width, item.height, item.durationMs),
                style = ts.footnote2.copy(fontSize = 10.sp),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RecentLinkRow(link: String, showDivider: Boolean, onClick: () -> Unit) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.secondaryContainerVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_language),
                    contentDescription = null,
                    tint = c.onSurfaceContainer,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    shortLink(link),
                    style = ts.headline2,
                    color = c.onSurfaceContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    link,
                    style = ts.footnote1,
                    color = c.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                ImageVector.vectorResource(R.drawable.ic_arrow_downward),
                contentDescription = "解析",
                tint = c.onSurfaceVariantActions,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 62.dp)
                    .height(0.6.dp)
                    .background(c.dividerLine)
            )
        }
    }
}

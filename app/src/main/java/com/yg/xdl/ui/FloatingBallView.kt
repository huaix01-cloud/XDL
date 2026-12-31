package com.yg.xdl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yg.xdl.DownloadCenter
import com.yg.xdl.FloatingBall
import com.yg.xdl.FloatingBallService
import com.yg.xdl.R
import com.yg.xdl.Settings
import com.yg.xdl.ui.miuix.MiuixBadge
import com.yg.xdl.ui.miuix.MiuixButton
import com.yg.xdl.ui.miuix.MiuixCircularProgress
import com.yg.xdl.ui.miuix.MiuixIconButton
import com.yg.xdl.ui.miuix.MiuixMiniButton
import com.yg.xdl.ui.miuix.MiuixShapes
import com.yg.xdl.ui.miuix.MiuixText
import com.yg.xdl.ui.miuix.MiuixTheme
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private class BallAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
private fun rememberBallActions(): List<BallAction> = listOf(
    BallAction(FloatingBall.ACTION_PASTE_PARSE, "粘贴解析", ImageVector.vectorResource(R.drawable.ic_article)),
    BallAction(FloatingBall.ACTION_TASKS, "下载列表", ImageVector.vectorResource(R.drawable.ic_download)),
    if (DownloadCenter.paused) {
        BallAction(FloatingBall.ACTION_PAUSE_TOGGLE, "继续全部", Icons.Filled.PlayArrow)
    } else {
        BallAction(FloatingBall.ACTION_PAUSE_TOGGLE, "暂停全部", ImageVector.vectorResource(R.drawable.ic_pause))
    },
)

/**
 * 悬浮球 / 扇形菜单 / 窗内解析面板（HyperOS 快捷球风格，参考 apx-android PR #59）。
 * 三种形态各自用紧贴内容的小窗口，减少对屏幕的占用：
 *  - 收起态：56dp 窗口里画 48dp 半透明球（淡环绕光 + 单色图标），贴屏幕边缘
 *  - 扇形态：只框住球 + 3 个 52dp 纯图标快捷项的最小矩形；点击项外空白/窗口外收起
 *  - 面板态：宽 320dp 的紧凑解析卡片，窗内解析剪贴板链接并直接下载，不跳转 App
 */
@Composable
fun FloatingBallView(service: FloatingBallService) {
    val state = service.state

    if (state.panelVisible) {
        ParsePanel(service)
        return
    }
    // 常驻小球窗口：永远 56dp、位置不变。点击只驱动独立的扇形覆盖层，
    // 小球本身不换图标、不缩放、不重排窗口，避免点击时上下抽动。
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BallFace(
            expanded = state.expanded,
            dragging = state.dragging,
            modifier = Modifier
                .size(48.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        if (service.state.expanded) service.collapse() else service.expand()
                    })
                }
                .pointerInput(state.expanded) {
                    if (!state.expanded) {
                        detectDragGestures(
                            onDragStart = { service.onDragStart() },
                            onDrag = { change, drag ->
                                change.consume()
                                service.onDrag(drag.x, drag.y)
                            },
                            onDragEnd = { service.onDragEnd() },
                            onDragCancel = { service.onDragEnd() },
                        )
                    }
                }
        )
    }
}

/**
 * 扇形快捷菜单覆盖层（独立于小球窗口）：
 *  - 只画 3 个 52dp 纯图标圆片（粘贴解析 / 下载列表 / 暂停·继续全部），不显示文字
 *  - 位置由 Service 按 PR59 几何算好（半径 96dp、44° 步进、屏内可行角度搜索）
 *  - 动效只作用于三个子项：同一 160ms 内从球心径向滑出 + 淡入，收起 120ms 原路收回；
 *    主球在另一层窗口里完全静止，不参与任何点击动画
 */
@Composable
fun FanOverlayView(service: FloatingBallService) {
    val state = service.state
    val prog = remember { Animatable(0f) }

    LaunchedEffect(state.expanded) {
        if (state.expanded) {
            prog.snapTo(0f)
            prog.animateTo(1f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
        } else {
            prog.animateTo(0f, tween(durationMillis = 120, easing = LinearOutSlowInEasing))
        }
    }

    LaunchedEffect(state.expanded, state.touchTick) {
        if (state.expanded) {
            val sec = Settings.ballAutoCollapseSec
            if (sec > 0) {
                delay(sec * 1000L)
                service.collapse()
            }
        }
    }

    val p = prog.value.coerceIn(0f, 1f)
    if (!state.expanded && p <= 0.001f) return

    val actions = rememberBallActions()
    val density = LocalDensity.current
    val itemHalf = with(density) { (FloatingBallService.FAN_ITEM_DP / 2f).dp.toPx() }
    val localBallX = state.ballCx - state.fanWinX
    val localBallY = state.ballCy - state.fanWinY

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { if (state.expanded) service.collapse() }
            }
    ) {
        // 只绘制三个子悬浮球：从球心沿各自方向一并滑出
        actions.forEachIndexed { i, a ->
            val target = state.fanCenters.getOrNull(i) ?: return@forEachIndexed
            val tx = target.first - state.fanWinX
            val ty = target.second - state.fanWinY
            val x = localBallX + (tx - localBallX) * p
            val y = localBallY + (ty - localBallY) * p
            if (p > 0.001f) {
                FanItem(
                    action = a,
                    modifier = Modifier
                        .offset { IntOffset((x - itemHalf).roundToInt(), (y - itemHalf).roundToInt()) }
                        .graphicsLayer {
                            alpha = (p * 1.6f).coerceIn(0f, 1f)
                            val s = 0.86f + 0.14f * p
                            scaleX = s
                            scaleY = s
                        },
                    onClick = { service.performAction(a.id) }
                )
            }
        }
    }
}

/** HyperOS 快捷球里的单个快捷项：52dp 圆片，白/深色卡片底 + 细描边 + 轻阴影，只放图标 */
@Composable
private fun FanItem(action: BallAction, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MiuixTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "fanItemPress"
    )
    Box(
        modifier = modifier
            .size((FloatingBallService.FAN_ITEM_DP).dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .shadow(4.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(c.surfaceContainer)
            .border(1.dp, c.outline.copy(alpha = 0.55f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = action.label },
        contentAlignment = Alignment.Center
    ) {
        Icon(action.icon, contentDescription = null, tint = c.onSurfaceContainer, modifier = Modifier.size(23.dp))
    }
}

/**
 * 悬浮窗内解析面板（紧凑 HyperOS 卡片，不铺满屏幕、不打开 XDL）：
 *  stage 0 读取剪贴板并解析（转圈 + 提示）→ stage 1 显示作者/正文摘要/媒体数量，点「全部下载」直接入队
 *  → stage 2 失败提示 + 重新读取/重试；右上角 ×、点卡片外部或返回键都会关闭面板回到小球
 */
@Composable
private fun ParsePanel(service: FloatingBallService) {
    val st = service.state
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles

    val spin = rememberInfiniteTransition(label = "panelSpin")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900)),
        label = "panelSpinAngle"
    )

    // 外层留 10dp 给阴影，避免窗口边界把阴影裁成硬边
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(26.dp), clip = false)
                .clip(RoundedCornerShape(26.dp))
                .background(c.surfaceContainer)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(c.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            ImageVector.vectorResource(R.drawable.ic_article),
                            contentDescription = null,
                            tint = c.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        MiuixText("悬浮解析", style = ts.headline1, color = c.onSurfaceContainer)
                        MiuixText(
                            when (st.panelStage) {
                                0 -> "读取剪贴板并解析中…"
                                1 -> "解析完成，可直接下载"
                                else -> "没有拿到可下载的内容"
                            },
                            style = ts.footnote1,
                            color = c.onBackgroundVariant,
                            maxLines = 1
                        )
                    }
                    MiuixIconButton(onClick = { service.closePanel() }) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "关闭解析面板",
                            tint = c.onSurfaceContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                when (st.panelStage) {
                    0 -> {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiuixCircularProgress(
                                progress = 0.78f,
                                size = 34.dp,
                                strokeWidth = 3.dp,
                                modifier = Modifier.graphicsLayer { rotationZ = angle }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                MiuixText("正在解析", style = ts.headline1, color = c.onSurfaceContainer)
                                Spacer(Modifier.height(2.dp))
                                MiuixText(
                                    "解析完成后点「全部下载」，无需打开 XDL",
                                    style = ts.footnote1,
                                    color = c.onBackgroundVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                    1 -> {
                        val r = st.panelResult
                        if (r != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape).background(c.secondaryContainerVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_language),
                                        contentDescription = null,
                                        tint = c.onSurfaceContainer,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                MiuixText(
                                    "@${r.handle}",
                                    style = ts.headline1,
                                    color = c.onSurfaceContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (r.platform.label.contains("X")) MiuixBadge("X")
                            }
                            if (r.text.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                MiuixText(
                                    r.text,
                                    style = ts.body2,
                                    color = c.onBackgroundVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MiuixBadge("共 ${r.media.size} 个")
                                MiuixBadge("画质 ${Settings.effectiveQuality.label}")
                                MiuixBadge(if (r.media.any { it.isVideo }) "含视频" else "纯图片")
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MiuixMiniButton(
                                    "重新读取",
                                    onClick = { service.rereadClipboardForPanel() },
                                    modifier = Modifier.weight(1f)
                                )
                                MiuixButton(
                                    "全部下载",
                                    onClick = { service.panelDownloadAll() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    else -> {
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            MiuixText(
                                st.panelError.ifBlank { "解析失败" },
                                style = ts.body2,
                                color = c.error,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MiuixMiniButton(
                                    "重新读取",
                                    onClick = { service.rereadClipboardForPanel() },
                                    modifier = Modifier.weight(1f)
                                )
                                if (st.panelQuery.isNotBlank()) {
                                    MiuixMiniButton(
                                        "重试",
                                        onClick = { service.retryPanelParse() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                MiuixButton(
                                    "关闭",
                                    onClick = { service.closePanel() },
                                    primary = false,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * HyperOS 快捷球本体（48dp）：半透明卡片底 + 细描边 + 淡主色环绕光 + 居中单色图标。
 * 不做弹入/脉冲/旋转/变色等任何夸张动画，拖拽时只轻微降低不透明度。
 */
@Composable
private fun BallFace(expanded: Boolean, dragging: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colors
    val halo = c.primary.copy(alpha = 0.14f)
    val density = LocalDensity.current
    val haloWidth = with(density) { 2.dp.toPx() }
    val haloGap = with(density) { 2.dp.toPx() }

    Box(
        modifier = modifier
            .drawBehind {
                // 淡淡的环绕光（HyperOS 快捷球观感）：只画一圈半透明主色描边，不闪不呼吸
                drawCircle(
                    color = halo,
                    radius = size.minDimension / 2f + haloGap,
                    style = Stroke(width = haloWidth)
                )
            }
            .shadow(3.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(c.surfaceContainer.copy(alpha = if (dragging) 0.82f else 0.94f))
            .border(1.dp, c.outline.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            ImageVector.vectorResource(R.drawable.ic_arrow_downward),
            contentDescription = if (expanded) "收起快捷菜单" else "XDL 悬浮球",
            tint = c.onSurfaceContainer,
            modifier = Modifier.size(22.dp)
        )
    }
}

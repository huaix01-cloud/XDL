package com.yg.xdl.ui.miuix

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// =====================================================================================
// Miuix（HyperOS）风格组件层：圆润卡片、胶囊按钮、49x28 开关、大标题折叠顶栏、底部导航
// 视觉全部取 MiuixTheme 令牌，不依赖 Material 3 组件外观
// =====================================================================================

/** 占位容器：动效已回退，不再做卡片错峰入场（保持调用点不变） */
@Composable
fun MiuixEnter(
    modifier: Modifier = Modifier,
    index: Int = 0,
    content: @Composable () -> Unit,
) {
    Box(modifier) { content() }
}

/** 圆润卡片：16dp 圆角 + surfaceContainer 底色；可点击时带轻量按压缩放/压暗反馈 */
@Composable
fun MiuixCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MiuixTheme.colors.surfaceContainer,
    contentColor: Color = MiuixTheme.colors.onSurfaceContainer,
    cornerRadius: Dp = MiuixDimens.CardCorner,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "cardScale"
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) lerp(color, contentColor, 0.06f) else color,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
        label = "cardBg"
    )
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = onClick
        )
    } else Modifier

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius))
            .background(bg)
            .then(clickModifier)
            .padding(insideMargin),
        content = content,
    )
}

/** 主/次按钮：HyperOS 胶囊形，主按钮 primary，次按钮 tertiaryContainer（浅蓝底蓝字） */
@Composable
fun MiuixButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.96f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "btnScale")
    val targetBg = when {
        primary -> if (enabled) c.primary else c.disabledPrimaryButton
        else -> if (enabled) c.tertiaryContainer else c.disabledSecondaryVariant
    }
    val fg = when {
        primary -> if (enabled) c.onPrimary else c.disabledOnPrimaryButton
        else -> if (enabled) c.onTertiaryContainer else c.disabledOnSecondaryVariant
    }
    val bg = targetBg
    Box(
        modifier = modifier
            .height(MiuixDimens.ButtonHeight)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(MiuixShapes.Capsule)
            .background(bg)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = ts.button, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 小号胶囊按钮：卡片内操作（打开文件 / 删除 / 暂停全部 等） */
@Composable
fun MiuixMiniButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.95f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "miniBtnScale")
    val targetBg = when {
        !enabled -> c.secondaryContainerVariant
        danger -> c.errorContainer
        else -> c.secondaryContainerVariant
    }
    val fg = when {
        !enabled -> c.disabledOnSurface
        danger -> c.error
        else -> c.onSurfaceContainer
    }
    val bg = targetBg
    Box(
        modifier = modifier
            .height(MiuixDimens.MiniButtonHeight)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(MiuixShapes.Capsule)
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ts.footnote1, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Miuix Switch：49x28dp 胶囊轨道、20dp 白色圆钮、起点 4dp、行程 21dp（照 Switch.kt 常量）。
 * 轨道色：选中 primary / 未选 secondary；颜色和位置都用弹簧过渡。
 */
@Composable
fun MiuixSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = MiuixTheme.colors
    val track by animateColorAsState(
        targetValue = when {
            !enabled -> if (checked) c.disabledPrimary else c.disabledSecondary
            checked -> c.primary
            else -> c.secondary
        },
        animationSpec = spring(dampingRatio = 0.99f, stiffness = 438.6f),
        label = "switchTrack"
    )
    val thumbColor = when {
        !enabled -> if (checked) c.disabledOnPrimary else c.disabledOnSecondary
        else -> Color.White
    }
    val pos = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        pos.animateTo(if (checked) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbScale by animateFloatAsState(
        if (pressed || pos.isRunning) 1.12f else 1f,
        spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "switchThumb"
    )
    val density = LocalDensity.current
    val interactive = enabled && onCheckedChange != null
    var boxModifier = modifier
        .size(MiuixDimens.SwitchWidth, MiuixDimens.SwitchHeight)
        .clip(MiuixShapes.Capsule)
        .background(track)
    boxModifier = if (interactive) {
        boxModifier.toggleable(
            value = checked,
            enabled = true,
            role = Role.Switch,
            interactionSource = interaction,
            indication = null,
            onValueChange = { onCheckedChange?.invoke(it) }
        )
    } else {
        boxModifier.semantics { toggleableState = ToggleableState(checked) }
    }
    Box(modifier = boxModifier) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    val px = with(density) {
                        (MiuixDimens.SwitchThumbStart + MiuixDimens.SwitchThumbTravel * pos.value).toPx()
                    }
                    IntOffset(px.roundToInt(), 0)
                }
                .size(MiuixDimens.SwitchThumb)
                .graphicsLayer { scaleX = thumbScale; scaleY = thumbScale }
                .background(thumbColor, MiuixShapes.Capsule)
        )
    }
}

/** 触控面积 ≥48dp 的圆形图标按钮 */
@Composable
fun MiuixIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "iconBtnScale")
    Box(
        modifier = modifier
            .size(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(MiuixShapes.Capsule)
            .clickable(enabled = enabled, role = Role.Button, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Miuix 可折叠大标题顶栏（照 TopAppBar.kt：折叠高 52dp、大标题 32sp、标题左内边距 26dp）。
 * [scroll] 返回当前滚动偏移（px）：0 → 显示 32sp 大标题；滚过 56dp → 收成 20sp 小标题。
 */
@Composable
fun MiuixTopAppBar(
    title: String,
    scroll: () -> Int,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    val density = LocalDensity.current
    val rangePx = with(density) { 56.dp.toPx() }.coerceAtLeast(1f)
    val fraction = (scroll().toFloat() / rangePx).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Box(Modifier.fillMaxWidth().height(MiuixDimens.TopBarCollapsed)) {
            Text(
                text = title,
                style = ts.title3.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = c.onSurface,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = MiuixDimens.TopBarTitlePadding, end = 100.dp)
                    .graphicsLayer { alpha = fraction }
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        if (fraction < 0.999f) {
            val h = (MiuixDimens.TopBarLarge * (1f - fraction)).coerceAtLeast(0.dp)
            Box(Modifier.fillMaxWidth().height(h)) {
                Text(
                    text = title,
                    style = ts.title1.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = c.onSurface,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = MiuixDimens.TopBarTitlePadding, bottom = 4.dp)
                        .graphicsLayer {
                            alpha = 1f - fraction
                            translationY = fraction * with(density) { 18.dp.toPx() }
                        }
                )
            }
        }
    }
}

/** HyperOS 底部导航项 */
class MiuixNavItem(val label: String, val icon: ImageVector)

/**
 * HyperOS / Miuix 底部导航栏：
 *  surface 底 + 顶部 0.6dp 细分隔线；选中项图标落在柔和主色胶囊（tertiaryContainer）里、文字用主色，
 *  未选中项用 60% 中性色；按下仅做 0.94 的轻量反馈，不做回弹。
 */
@Composable
fun MiuixNavigationBar(
    items: List<MiuixNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    Column(modifier.fillMaxWidth().background(c.surface)) {
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(c.dividerLine))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(MiuixDimens.NavBarHeight)
                .selectableGroup()
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val imageColor by animateColorAsState(
                    targetValue = if (selected) c.primary else c.onSurfaceVariantSummary,
                    animationSpec = tween(160),
                    label = "navIconColor"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (selected) c.primary else c.onSurfaceVariantSummary,
                    animationSpec = tween(160),
                    label = "navLabelColor"
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) c.tertiaryContainer else c.surface.copy(alpha = 0f),
                    animationSpec = tween(160),
                    label = "navPillColor"
                )
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.94f else 1f,
                    animationSpec = tween(90),
                    label = "navScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onSelect(index) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .height(28.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(MiuixShapes.Capsule)
                            .background(pillColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(item.icon, contentDescription = item.label, tint = imageColor, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        style = ts.footnote2.copy(fontSize = 11.sp, fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal),
                        color = labelColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** HyperOS 圆角分段选择器（任务筛选 / 画质切换等）：灰色胶囊槽 + 选中项白色浮起胶囊 */
@Composable
fun MiuixSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(MiuixShapes.Capsule)
            .background(c.secondaryContainerVariant)
            .padding(3.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) c.surfaceContainer else Color.Transparent,
                animationSpec = tween(160),
                label = "segBg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) c.onSurfaceContainer else c.onSurfaceVariantSummary,
                animationSpec = tween(160),
                label = "segFg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MiuixShapes.Capsule)
                    .background(bg)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = ts.body2.copy(fontSize = 14.sp, fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}
/** HyperOS 输入框：16dp 圆角，secondaryContainer 底，聚焦时 2dp primary 描边 */
@Composable
fun MiuixTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    minLines: Int = 1,
    maxLines: Int = 4,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(if (focused) c.primary else Color.Transparent, label = "fieldBorder")
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        textStyle = ts.main.copy(color = c.onBackground),
        cursorBrush = SolidColor(c.primary),
        minLines = minLines,
        maxLines = maxLines,
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MiuixShapes.Field)
                    .background(c.secondaryContainer)
                    .border(2.dp, borderColor, MiuixShapes.Field)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, tint = c.onSurfaceVariantSummary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = ts.main, color = c.onSecondaryContainer)
                    }
                    inner()
                }
                if (trailingIcon != null) {
                    Spacer(Modifier.width(6.dp))
                    trailingIcon()
                }
            }
        }
    )
}

/** 0.6dp 细分隔线，左侧缩进（HyperOS 列表分隔线） */
@Composable
fun MiuixDivider(modifier: Modifier = Modifier, startIndent: Dp = 16.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.6.dp)
            .background(MiuixTheme.colors.dividerLine)
    )
}

/** Miuix 分组小标题（subtitle 14sp Bold、onBackgroundVariant） */
@Composable
fun MiuixSmallTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.subtitle,
        color = MiuixTheme.colors.onBackgroundVariant,
        modifier = modifier.padding(
            start = MiuixDimens.SmallTitleStart,
            end = MiuixDimens.SmallTitleStart,
            top = MiuixDimens.SmallTitleTop,
            bottom = MiuixDimens.SmallTitleBottom
        )
    )
}

/** 设置行公共骨架：可选前置图标 + 标题/摘要 + 右侧控件 */
@Composable
private fun MiuixPreferenceRow(
    title: String,
    summary: String?,
    leading: ImageVector?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showDivider: Boolean = true,
    trailing: @Composable () -> Unit,
    rowModifier: Modifier = Modifier,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = rowModifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MiuixDimens.RowMinHeight)
                .padding(horizontal = MiuixDimens.RowHorizontal, vertical = MiuixDimens.RowVertical),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                // HyperOS 设置页风格：图标放在柔和圆角方块里（34dp / 10dp 圆角）
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                        .background(c.secondaryContainerVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        leading,
                        contentDescription = null,
                        tint = if (enabled) c.onSurfaceContainer else c.disabledOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = ts.headline2,
                    color = if (enabled) c.onSurfaceContainer else c.disabledOnSurface
                )
                if (!summary.isNullOrEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        summary,
                        style = ts.footnote1,
                        color = c.onSurfaceVariantSummary,
                        lineHeight = 18.sp
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            trailing()
        }
        if (showDivider) {
            MiuixDivider(startIndent = if (leading != null) 62.dp else MiuixDimens.RowHorizontal)
        }
    }
}

/** 开关设置行：整行可点，角色 Switch */
@Composable
fun MiuixSettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    leading: ImageVector? = null,
    showDivider: Boolean = true,
) {
    MiuixPreferenceRow(
        title = title,
        summary = summary,
        leading = leading,
        enabled = enabled,
        showDivider = showDivider,
        modifier = modifier,
        rowModifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange
        ),
        trailing = { MiuixSwitch(checked = checked, onCheckedChange = null, enabled = enabled) }
    )
}

/** 箭头设置行（点击进入 / 弹出选择） */
@Composable
fun MiuixSettingsRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    leading: ImageVector? = null,
    enabled: Boolean = true,
    showDivider: Boolean = true,
    showArrow: Boolean = true,
) {
    val c = MiuixTheme.colors
    MiuixPreferenceRow(
        title = title,
        summary = summary,
        leading = leading,
        enabled = enabled,
        showDivider = showDivider,
        modifier = modifier,
        rowModifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        trailing = {
            if (showArrow) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.onSurfaceVariantActions,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    )
}

/** 下拉单选设置行：右侧显示当前值 + 箭头，点击弹 Miuix 单选对话框 */
@Composable
fun MiuixSettingsDropdownRow(
    title: String,
    currentValue: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    leading: ImageVector? = null,
    enabled: Boolean = true,
    showDivider: Boolean = true,
) {
    val c = MiuixTheme.colors
    MiuixPreferenceRow(
        title = title,
        summary = summary,
        leading = leading,
        enabled = enabled,
        showDivider = showDivider,
        modifier = modifier,
        rowModifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    currentValue,
                    style = MiuixTheme.textStyles.body2,
                    color = c.onSurfaceVariantSummary,
                    maxLines = 1
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.onSurfaceVariantActions,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    )
}

/** Miuix 单选对话框：windowDimming 遮罩 + 24dp 圆角卡片 + 居中标题 + 选项 + 取消 */
@Composable
fun MiuixSingleChoiceDialog(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MiuixTheme.colors
    val ts = MiuixTheme.textStyles
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.windowDimming)
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 28.dp)
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .clip(MiuixShapes.Dialog)
                    .background(c.surfaceContainer)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    title,
                    style = ts.title4,
                    color = c.onSurfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 10.dp, start = 20.dp, end = 20.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Column(Modifier.selectableGroup()) {
                    items.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(index) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                item,
                                style = if (selected) ts.headline1.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else ts.headline1,
                                fontSize = 17.sp,
                                color = if (selected) c.primary else c.onSurfaceContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                MiuixDivider(startIndent = 0.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text("取消", style = ts.headline1, color = c.onSurfaceVariantSummary)
                }
            }
        }
    }
}
/** 胶囊小徽标（如「3 个媒体」）：tertiaryContainer 底 + onTertiaryContainer 字 */
@Composable
fun MiuixBadge(text: String, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colors
    Box(
        modifier = modifier
            .clip(MiuixShapes.Capsule)
            .background(c.tertiaryContainer)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, style = MiuixTheme.textStyles.footnote1, fontSize = 12.sp, color = c.onTertiaryContainer, maxLines = 1)
    }
}

/** 线性进度条：6dp 胶囊，surfaceContainerHigh 轨道 + primary 前景 */
@Composable
fun MiuixLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    color: Color = MiuixTheme.colors.primary,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 200f), label = "linearProgress")
    Box(
        modifier = modifier
            .height(height)
            .clip(MiuixShapes.Capsule)
            .background(MiuixTheme.colors.surfaceContainerHigh)
    ) {
        if (animated > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(MiuixShapes.Capsule)
                    .background(color)
            )
        }
    }
}

/** 环形进度：圆头描边，轨道 surfaceContainerHigh + primary 前景（照 Miuix CircularProgressIndicator） */
@Composable
fun MiuixCircularProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    strokeWidth: Dp = 4.dp,
    color: Color = MiuixTheme.colors.primary,
    trackColor: Color = MiuixTheme.colors.surfaceContainerHigh,
    centerText: String? = null,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 180f), label = "circleProgress")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val d = this.size.minDimension
            val topLeft = Offset((this.size.width - d) / 2f + sw / 2f, (this.size.height - d) / 2f + sw / 2f)
            val arcSize = Size(d - sw, d - sw)
            drawArc(color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(sw))
            if (animated > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(sw, cap = StrokeCap.Round)
                )
            }
        }
        if (centerText != null) {
            Text(centerText, style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colors.onSurfaceContainer, maxLines = 1)
        }
    }
}

/** Miuix 轻提示：底部居中胶囊，surfaceContainerHighest 底 */
@Composable
fun MiuixSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colors
    SnackbarHost(hostState = state, modifier = modifier) { data ->
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                    .background(c.surfaceContainerHighest)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(data.visuals.message, style = MiuixTheme.textStyles.body2, color = c.onSurfaceContainerHighest)
            }
        }
    }
}

/** 本地文本封装：统一带 Miuix 文字色（避免业务里到处写 color = ...） */
@Composable
fun MiuixText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalMiuixContentColor.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
) {
    Text(text = text, style = style, modifier = modifier, color = color, maxLines = maxLines, overflow = overflow, textAlign = textAlign)
}
package com.yg.xdl.ui.miuix

import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Miuix（小米 HyperOS）风格设计令牌 —— 1.5.0 起替代 Material 3 视觉。
 *
 * 来源核实（2026-12-30 对照 GitHub 仓库）：
 *  - Miuix 官方库 YuKongA/miuix @14a5fe7：
 *      miuix-ui/.../theme/Colors.kt（lightColorScheme / darkColorScheme 默认值，下文逐项照搬）
 *      miuix-ui/.../theme/TextStyles.kt（main/paragraph/body/button/footnote/headline/subtitle/title1-4）
 *      miuix-ui/.../basic/Card.kt（圆角 16dp、surfaceContainer 容器色）
 *      miuix-ui/.../basic/Switch.kt（49x28 胶囊轨道、20dp 圆钮、4dp 起点、21dp 行程）
 *      miuix-ui/.../basic/TopAppBar.kt（折叠 52dp、大标题 32sp、标题内边距 26dp）
 *      miuix-ui/.../basic/SmallTitle.kt（subtitle 14sp Bold、onBackgroundVariant、内边距 28/8）
 *  - KernelSU manager（me.weishu.kernelsu.ui.theme.MiuixTheme / screen.settings.SettingsMiuix）：
 *      Scaffold + 可折叠大标题 TopAppBar + LazyColumn(horizontal 12dp) + Card + Preference 行
 *  - APatch（me.bmax.apatch.ui.page.settings.SettingsMiuix / component.miuix.*）同样走 Miuix 组件
 *
 * 本项目未直接引入 top.yukonga.miuix.kmp 依赖（它要求 Kotlin 2.2+/Compose 2026 与 AGP 9），
 * 因此按官方令牌在本工程内实现同款组件层；颜色/字号/圆角都从这里取，不在业务代码里写散装 hex。
 */
@Immutable
data class MiuixColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryVariant: Color,
    val onPrimaryVariant: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val disabledPrimary: Color,
    val disabledOnPrimary: Color,
    val disabledPrimaryButton: Color,
    val disabledOnPrimaryButton: Color,
    val disabledSecondary: Color,
    val disabledOnSecondary: Color,
    val disabledSecondaryVariant: Color,
    val disabledOnSecondaryVariant: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryVariant: Color,
    val onSecondaryVariant: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val secondaryContainerVariant: Color,
    val onSecondaryContainerVariant: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val background: Color,
    val onBackground: Color,
    val onBackgroundVariant: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceSecondary: Color,
    val onSurfaceVariantSummary: Color,
    val onSurfaceVariantActions: Color,
    val disabledOnSurface: Color,
    val surfaceContainer: Color,
    val onSurfaceContainer: Color,
    val onSurfaceContainerVariant: Color,
    val surfaceContainerHigh: Color,
    val onSurfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurfaceContainerHighest: Color,
    val outline: Color,
    val dividerLine: Color,
    val windowDimming: Color,
)

/** Miuix 默认浅色令牌（Colors.kt lightColorScheme 默认值） */
val LightMiuixColors = MiuixColors(
    primary = Color(0xFF3482FF),
    onPrimary = Color.White,
    primaryVariant = Color(0xFF3482FF),
    onPrimaryVariant = Color(0xFFAECDFF),
    error = Color(0xFFE94634),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDF6F4),
    onErrorContainer = Color(0xFF410002),
    disabledPrimary = Color(0xFFC2D9FF),
    disabledOnPrimary = Color(0xFFF3F8FF),
    disabledPrimaryButton = Color(0xFFC2D9FF),
    disabledOnPrimaryButton = Color(0xFFFFFFFF),
    disabledSecondary = Color(0xFFF0F0F0),
    disabledOnSecondary = Color(0xFFFCFCFC),
    disabledSecondaryVariant = Color(0xFFF2F2F2),
    disabledOnSecondaryVariant = Color(0xFFB2B2B2),
    primaryContainer = Color(0xFF5D9BFF),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFE6E6E6),
    onSecondary = Color.White,
    secondaryVariant = Color(0xFFF0F0F0),
    onSecondaryVariant = Color(0xFF303030),
    secondaryContainer = Color(0xFFF0F0F0),
    onSecondaryContainer = Color(0xFFA9A9A9),
    secondaryContainerVariant = Color(0xFFF0F0F0),
    onSecondaryContainerVariant = Color(0xFFA8A8A8),
    tertiaryContainer = Color(0xFFEAF2FF),
    onTertiaryContainer = Color(0xFF3482FF),
    background = Color.White,
    onBackground = Color.Black,
    onBackgroundVariant = Color(0xFF8C93B0),
    surface = Color(0xFFF7F7F7),
    onSurface = Color.Black,
    surfaceVariant = Color.White,
    onSurfaceSecondary = Color(0xCC000000),
    onSurfaceVariantSummary = Color(0x99000000),
    onSurfaceVariantActions = Color(0x66000000),
    disabledOnSurface = Color(0xFFB2B2B2),
    surfaceContainer = Color.White,
    onSurfaceContainer = Color.Black,
    onSurfaceContainerVariant = Color(0xFF959595),
    surfaceContainerHigh = Color(0xFFF0F0F0),
    onSurfaceContainerHigh = Color(0xFFA2A2A2),
    surfaceContainerHighest = Color(0xFFE8E8E8),
    onSurfaceContainerHighest = Color.Black,
    outline = Color(0xFFD9D9D9),
    dividerLine = Color(0xFFE0E0E0),
    windowDimming = Color.Black.copy(alpha = 0.3F),
)

/** Miuix 默认深色令牌（Colors.kt darkColorScheme 默认值） */
val DarkMiuixColors = MiuixColors(
    primary = Color(0xFF277AF7),
    onPrimary = Color.White,
    primaryVariant = Color(0xFF0073DD),
    onPrimaryVariant = Color(0xFF99C7F1),
    error = Color(0xFFF12522),
    onError = Color.White,
    errorContainer = Color(0xFF2E0603),
    onErrorContainer = Color(0xFFFFDAD6),
    disabledPrimary = Color(0xFF253E64),
    disabledOnPrimary = Color(0xFF677993),
    disabledPrimaryButton = Color(0xFF253E64),
    disabledOnPrimaryButton = Color(0xFF677893),
    disabledSecondary = Color(0xFF3F3F3F),
    disabledOnSecondary = Color(0xFF797979),
    disabledSecondaryVariant = Color(0xFF404040),
    disabledOnSecondaryVariant = Color(0xFF707170),
    primaryContainer = Color(0xFF338FE4),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF505050),
    onSecondary = Color.White,
    secondaryVariant = Color(0xFF434343),
    onSecondaryVariant = Color(0xFFD9D9D9),
    secondaryContainer = Color(0xFF434343),
    onSecondaryContainer = Color(0xFF7C7C7C),
    secondaryContainerVariant = Color(0xFF4F4F4F),
    onSecondaryContainerVariant = Color(0xFF959595),
    tertiaryContainer = Color(0xFF2B3B54),
    onTertiaryContainer = Color(0xFF4788FF),
    background = Color(0xFF242424),
    onBackground = Color(0xE6FFFFFF),
    onBackgroundVariant = Color(0xFF787E96),
    surface = Color.Black,
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF242424),
    onSurfaceSecondary = Color(0xCCFFFFFF),
    onSurfaceVariantSummary = Color(0x80FFFFFF),
    onSurfaceVariantActions = Color(0x66FFFFFF),
    disabledOnSurface = Color(0xFF666666),
    surfaceContainer = Color(0xFF242424),
    onSurfaceContainer = Color(0xE6FFFFFF),
    onSurfaceContainerVariant = Color(0xFF737373),
    surfaceContainerHigh = Color(0xFF292929),
    onSurfaceContainerHigh = Color(0xFF666666),
    surfaceContainerHighest = Color(0xFF2D2D2D),
    onSurfaceContainerHighest = Color(0xFFE9E9E9),
    outline = Color(0xFF404040),
    dividerLine = Color(0xFF393939),
    windowDimming = Color.Black.copy(alpha = 0.6F),
)

/** 只用系统 Monet 取主色系覆盖，其余保持 Miuix 令牌（动态取色开关打开且 Android 12+） */
private fun MiuixColors.withMonet(monet: androidx.compose.material3.ColorScheme): MiuixColors = copy(
    primary = monet.primary,
    onPrimary = monet.onPrimary,
    primaryVariant = monet.primary,
    primaryContainer = monet.primaryContainer,
    onPrimaryContainer = monet.onPrimaryContainer,
    tertiaryContainer = monet.secondaryContainer,
    onTertiaryContainer = monet.onSecondaryContainer,
)

/** Miuix TextStyles（TextStyles.kt 默认值：字号逐项照搬，weight 仅在 subtitle 加 Bold） */
@Immutable
data class MiuixTextStyles(
    val main: TextStyle = TextStyle(fontSize = 17.sp),
    val paragraph: TextStyle = TextStyle(fontSize = 17.sp, lineHeight = 1.2f.em),
    val body1: TextStyle = TextStyle(fontSize = 16.sp),
    val body2: TextStyle = TextStyle(fontSize = 14.sp),
    val button: TextStyle = TextStyle(fontSize = 17.sp),
    val footnote1: TextStyle = TextStyle(fontSize = 13.sp),
    val footnote2: TextStyle = TextStyle(fontSize = 11.sp),
    val headline1: TextStyle = TextStyle(fontSize = 17.sp),
    val headline2: TextStyle = TextStyle(fontSize = 16.sp),
    val subtitle: TextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    val title1: TextStyle = TextStyle(fontSize = 32.sp),
    val title2: TextStyle = TextStyle(fontSize = 24.sp),
    val title3: TextStyle = TextStyle(fontSize = 20.sp),
    val title4: TextStyle = TextStyle(fontSize = 18.sp),
)

val DefaultMiuixTextStyles = MiuixTextStyles()

/** 尺寸令牌（对应 Miuix 各组件的默认 dp，业务侧统一引用这里） */
object MiuixDimens {
    /** 页面左右留白（KernelSU Miuix 设置页 LazyColumn horizontal 12dp） */
    val PageHorizontal = 12.dp
    val CardCorner = 16.dp
    val CardInside = 16.dp
    val DialogCorner = 24.dp
    val RowHorizontal = 16.dp
    val RowVertical = 12.dp
    val RowMinHeight = 56.dp
    val SectionTop = 10.dp
    val SmallTitleStart = 16.dp
    val SmallTitleTop = 14.dp
    val SmallTitleBottom = 8.dp
    val ButtonHeight = 46.dp
    val MiniButtonHeight = 34.dp
    val TopBarCollapsed = 52.dp
    val TopBarLarge = 64.dp
    val TopBarTitlePadding = 26.dp
    val NavBarHeight = 62.dp
    val IconSize = 24.dp
    val SwitchWidth = 49.dp
    val SwitchHeight = 28.dp
    val SwitchThumb = 20.dp
    val SwitchThumbStart = 4.dp
    val SwitchThumbTravel = 21.dp
}

/** 形状令牌：HyperOS 圆润卡片 / 胶囊 */
object MiuixShapes {
    val Card: Shape = RoundedCornerShape(MiuixDimens.CardCorner)
    val Dialog: Shape = RoundedCornerShape(MiuixDimens.DialogCorner)
    val Field: Shape = RoundedCornerShape(16.dp)
    val Capsule: Shape = CircleShape
    val Media: Shape = RoundedCornerShape(12.dp)
}

val LocalMiuixColors = staticCompositionLocalOf { LightMiuixColors }
val LocalMiuixTextStyles = staticCompositionLocalOf { DefaultMiuixTextStyles }
val LocalMiuixContentColor = staticCompositionLocalOf { Color.Black }

object MiuixTheme {
    val colors: MiuixColors
        @Composable @ReadOnlyComposable get() = LocalMiuixColors.current
    val textStyles: MiuixTextStyles
        @Composable @ReadOnlyComposable get() = LocalMiuixTextStyles.current
}

@Composable
fun MiuixTheme(
    dark: Boolean,
    dynamic: Boolean = false,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val colors = remember(dark, dynamic) {
        val base = if (dark) DarkMiuixColors else LightMiuixColors
        if (dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val monet = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            base.withMonet(monet)
        } else {
            base
        }
    }
    CompositionLocalProvider(
        LocalMiuixColors provides colors,
        LocalMiuixTextStyles provides DefaultMiuixTextStyles,
        LocalMiuixContentColor provides colors.onBackground,
        content = content,
    )
}

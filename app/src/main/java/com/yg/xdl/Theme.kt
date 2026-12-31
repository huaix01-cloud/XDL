package com.yg.xdl

import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.yg.xdl.ui.miuix.MiuixTheme

/**
 * 主题入口。1.5.0（Miuix 改版）起视觉由 [MiuixTheme] 提供（小米 HyperOS / Miuix 令牌，见 ui/miuix/MiuixTheme.kt），
 * 不再使用 Material 3 配色/形状/排版。这里只保留：
 *   - effectiveDark：设置里的 浅色/深色/跟随系统 → 实际深浅色
 *   - applySystemBarStyle：系统栏跟随 App 自己的主题，边到边透明
 */
fun effectiveDark(systemDark: Boolean): Boolean = when (Settings.theme) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> systemDark
}

fun ComponentActivity.applySystemBarStyle() {
    val isDark = { _: Resources ->
        when (Settings.theme) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
        }
    }
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, isDark
        ),
        navigationBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, isDark
        ),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
    }
}

@Composable
fun XdlTheme(
    dark: Boolean = isSystemInDarkTheme(),
    dynamic: Boolean = Settings.dynamicColor,
    content: @Composable () -> Unit
) {
    MiuixTheme(dark = dark, dynamic = dynamic, content = content)
}

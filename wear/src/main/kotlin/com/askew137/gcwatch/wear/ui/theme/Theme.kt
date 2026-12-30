package com.askew137.gcwatch.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.wear.compose.material.Colors
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Typography
import com.askew137.gcwatch.core.model.AppConfig
import com.askew137.gcwatch.wear.ui.theme.toComposeColor

/**
 * Line height relative to the font size. The library's fixed heights belong to its own, larger sizes and
 * left wide gaps between the lines of our small texts.
 */
private val CompactTypography = Typography().run {
    fun TextStyle.compact() = copy(lineHeight = 1.2.em)
    copy(
        display1 = display1.compact(), display2 = display2.compact(), display3 = display3.compact(),
        title1 = title1.compact(), title2 = title2.compact(), title3 = title3.compact(),
        body1 = body1.compact(), body2 = body2.compact(), button = button.compact(),
        caption1 = caption1.compact(), caption2 = caption2.compact(), caption3 = caption3.compact(),
    )
}

/**
 * Wear OS MaterialTheme wrapper.
 * - Background & surface = pure [Black] (AMOLED zero-pixel cost).
 * - Primary accent = [AppConfig.accentColor].
 */
@Composable
fun GcWatchTheme(
    config: AppConfig,
    content: @Composable () -> Unit,
) {
    val accentColor = remember(config.accentColor) { config.accentColor.toComposeColor() }

    val colors = Colors(
        primary = accentColor,
        primaryVariant = accentColor.copy(alpha = 0.7f),
        secondary = accentColor,
        secondaryVariant = accentColor.copy(alpha = 0.5f),
        background = Black,
        surface = Black,
        error = NightRed,
        onPrimary = Black,
        onSecondary = Black,
        onBackground = PureWhite,
        onSurface = PureWhite,
        onSurfaceVariant = CoolSilver,
        onError = Black,
    )

    MaterialTheme(
        colors = colors,
        typography = CompactTypography,
        content = content,
    )
}

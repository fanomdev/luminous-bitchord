package com.luminous.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luminous.app.data.settings.AppSettings
import com.luminous.app.ui.glass.GlassSurface

val LocalAppSettings = compositionLocalOf { AppSettings() }

/** Glass surface driven by the user's persisted appearance settings. */
@Composable
fun AppGlass(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    content: @Composable () -> Unit,
) {
    val s = LocalAppSettings.current
    GlassSurface(
        modifier = modifier,
        corner = corner,
        intensity = s.glassIntensity,
        transparency = s.transparency,
        border = s.borderBrightness,
        content = content,
    )
}

package com.example.core.design

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.core.common.AccentPreset
import com.example.core.common.FontPreset
import com.example.core.common.ThemeMode

val SecretVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SecretVaultTheme(
    themeMode: ThemeMode = ThemeMode.AMOLED,
    accentPreset: AccentPreset = AccentPreset.ICE_CYAN,
    fontPreset: FontPreset = FontPreset.SPACE_GROTESK,
    content: @Composable () -> Unit
) {
    val colorScheme = buildColorScheme(themeMode, accentPreset)
    val typography = buildTypography(fontPreset)
    val view = LocalView.current
    val isLight = themeMode == ThemeMode.LIGHT

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = isLight
            insetsController.isAppearanceLightNavigationBars = isLight
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = SecretVaultShapes,
        content = content
    )
}

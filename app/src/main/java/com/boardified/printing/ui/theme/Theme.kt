package com.boardified.printing.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.boardified.printing.domain.MotionPreference
import com.boardified.printing.domain.ThemeMode

/**
 * Motion settings derived from the user preference and the system animation scale.
 * When animations are disabled every duration collapses to zero so transitions are instant.
 */
data class Motion(val scale: Float, val enabled: Boolean) {
    fun millis(base: Int): Int = if (!enabled) 0 else (base * scale).toInt().coerceAtLeast(1)
    fun <T> animated(value: T): T = value
}

val LocalMotion = staticCompositionLocalOf { Motion(1f, true) }
val LocalHaptics = staticCompositionLocalOf { true }

val BoardifiedShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BoardifiedTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    motionPreference: MotionPreference = MotionPreference.SYSTEM,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val systemScale = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }
    val motion = when (motionPreference) {
        MotionPreference.SYSTEM -> Motion(systemScale.coerceIn(0f, 2f), systemScale > 0.01f)
        MotionPreference.FULL -> Motion(1f, true)
        MotionPreference.REDUCED -> Motion(0.35f, true)
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
        }
    }
    CompositionLocalProvider(
        LocalMotion provides motion,
        LocalHaptics provides hapticsEnabled
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = BoardifiedTypography,
            shapes = BoardifiedShapes,
            content = content
        )
    }
}

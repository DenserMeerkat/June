package com.denser.june.presentation.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowCompat
import com.denser.june.core.domain.model.AppTheme
import com.denser.june.core.domain.model.enums.ThemeMode
import com.materialkolor.DynamicMaterialTheme


val LocalAppTheme = staticCompositionLocalOf<AppTheme> {
    error("No AppTheme provided")
}

val LocalInternetAllowed = staticCompositionLocalOf<Boolean> {
    true
}

val LocalSyncEnabled = staticCompositionLocalOf<Boolean> {
    false
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneTheme(
    appTheme: AppTheme,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val isDarkMode = when (appTheme.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as android.app.Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)

            insetsController.isAppearanceLightStatusBars = !isDarkMode
            insetsController.isAppearanceLightNavigationBars = !isDarkMode
        }
    }
    DynamicMaterialTheme(
        seedColor = if (appTheme.materialTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colorResource(android.R.color.system_accent1_200)
        } else {
            Color(appTheme.seedColor)
        },
        isDark = when (appTheme.themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        },
        isAmoled = appTheme.withAmoled,
        style = appTheme.style,
        typography = provideTypography(
            font = appTheme.appFont,
            variation = appTheme.appFontVariation,
            scale = fontScale
        ),
    ) {
        MaterialExpressiveTheme(
            colorScheme = MaterialTheme.colorScheme,
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography,
            motionScheme = MotionScheme.expressive(),
            content = content
        )
    }
}
package com.projectmediapro.app.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Pure policy helper for entering/restoring editor orientation.
 * Supports both landscape directions via [ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE].
 */
object EditorOrientationPolicy {
    const val EDITOR_ORIENTATION: Int = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    const val DEFAULT_RESTORE_ORIENTATION: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    fun resolveRestoreOrientation(capturedOrientation: Int): Int {
        return when (capturedOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE -> DEFAULT_RESTORE_ORIENTATION
            else -> capturedOrientation
        }
    }
}

/**
 * Requests sensor-landscape orientation while the editor screen is composed, and restores the
 * host Activity's previous orientation when leaving the editor.
 *
 * Also switches system bars to transient-on-swipe immersive mode for maximum editing height on
 * landscape phones while keeping display cutouts and safe-area padding respected.
 *
 * Android 16+ (API 36) large-screen devices may ignore `requestedOrientation` requests; all
 * calls are wrapped defensively and the editor layout itself stays responsive at every aspect ratio.
 */
@Composable
fun EditorLandscapeOrientationEffect(
    immersiveSystemBars: Boolean = true,
) {
    val context = LocalContext.current
    val view = LocalView.current

    DisposableEffect(context, view, immersiveSystemBars) {
        val activity = context.findHostActivity()
        val previousOrientation = activity?.requestedOrientation
            ?: EditorOrientationPolicy.DEFAULT_RESTORE_ORIENTATION
        val restoreOrientation = EditorOrientationPolicy.resolveRestoreOrientation(previousOrientation)
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousBehavior = insetsController?.systemBarsBehavior
        val previousLightStatus = insetsController?.isAppearanceLightStatusBars
        val previousLightNav = insetsController?.isAppearanceLightNavigationBars

        if (activity != null) {
            runCatching {
                activity.requestedOrientation = EditorOrientationPolicy.EDITOR_ORIENTATION
            }
        }
        if (insetsController != null) {
            runCatching {
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
                if (immersiveSystemBars) {
                    insetsController.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    insetsController.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        onDispose {
            if (insetsController != null) {
                runCatching {
                    if (immersiveSystemBars) {
                        insetsController.show(WindowInsetsCompat.Type.systemBars())
                    }
                    if (previousBehavior != null) {
                        insetsController.systemBarsBehavior = previousBehavior
                    }
                    if (previousLightStatus != null) {
                        insetsController.isAppearanceLightStatusBars = previousLightStatus
                    }
                    if (previousLightNav != null) {
                        insetsController.isAppearanceLightNavigationBars = previousLightNav
                    }
                }
            }
            if (activity != null) {
                runCatching {
                    activity.requestedOrientation = restoreOrientation
                }
            }
        }
    }
}

internal tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findHostActivity()
    else -> null
}

package com.projectmediapro.app


import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectmediapro.app.navigation.AppNavHost
import com.projectmediapro.app.settings.StudioUiPreferences
import com.projectmediapro.app.settings.ThemePreference
import com.projectmediapro.core.designsystem.theme.MediaProTheme


/**
 * Single-activity edge-to-edge host (API 36 safe). Theme resolution follows the
 * DataStore-backed preference; transient media caches are released through the
 * container's trim registry rather than direct editor coupling.
 */
class MainActivity : ComponentActivity() {

    private val mediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { /* MediaStore browser re-checks permissions automatically when opened. */ }

    private fun requestInitialMediaPermissionsIfNeeded() {
        val prefs = getSharedPreferences("flora_media_perms", MODE_PRIVATE)
        if (prefs.getBoolean("asked_first_run", false)) return
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_AUDIO,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        prefs.edit().putBoolean("asked_first_run", true).apply()
        if (missing.isNotEmpty()) {
            mediaPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StudioUiPreferences.ensureLoaded(this)
        enableEdgeToEdge()
        requestInitialMediaPermissionsIfNeeded()
        val container = (application as MediaProApplication).container
        setContent {
            val themePreference by container.themePreferencesStore.themePreference
                .collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
            val useDarkTheme = themePreference.isDarkOverride ?: isSystemInDarkTheme()
            DisposableEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { useDarkTheme },
                )
                onDispose {}
            }
            MediaProTheme(
                darkTheme = useDarkTheme,
                accentPalette = themePreference.palette,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppNavHost(container = container)
                }
            }
        }
    }


    // Memory trim callbacks are dispatched once by MediaProApplication.onTrimMemory.
}

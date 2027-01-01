package com.projectmediapro.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import com.projectmediapro.app.diagnostics.FloraAppLogger
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.projectmediapro.feature.captions.OnnxModelManager
import com.projectmediapro.feature.captions.OnnxModelState
import com.projectmediapro.feature.captions.OnnxModelVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface SettingsEvent {
    data class SelectThemePreference(val preference: ThemePreference) : SettingsEvent
    data class SelectOnnxVariant(val variant: OnnxModelVariant) : SettingsEvent
    data object DownloadOnnxModel : SettingsEvent
    data object CancelOnnxDownload : SettingsEvent
    data object DeleteOnnxModel : SettingsEvent
    data class SelectPreferredVocalIsolator(val variant: OnnxModelVariant) : SettingsEvent
    data class SetStudioVocalPassEnabled(val enabled: Boolean) : SettingsEvent
    data object ClearExportCache : SettingsEvent
    data object RefreshStorage : SettingsEvent
    data object CheckForUpdates : SettingsEvent
    data class DownloadAndInstallUpdate(val info: AppUpdateInfo, val context: Context) : SettingsEvent
    data object CancelUpdateDownload : SettingsEvent
}

data class SettingsUiState(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val selectedOnnxVariant: OnnxModelVariant = OnnxModelVariant.PARAKEET_TDT_V2_EN,
    val installedOnnxVariants: Set<OnnxModelVariant> = emptySet(),
    val onnxState: OnnxModelState = OnnxModelState.NotInstalled,
    val preferredVocalIsolator: OnnxModelVariant = OnnxModelVariant.SPLEETER_2STEM_FP16,
    val studioVocalPassEnabled: Boolean = false,
    val storage: StorageBreakdown = StorageBreakdown(),
    val privacyPolicyText: String = "",
    val appVersionName: String = "",
    val lastStatusMessage: String? = null,
    val updateCheckState: AppUpdateCheckState = AppUpdateCheckState.Idle,
    val updateDownloadState: AppUpdateDownloadState = AppUpdateDownloadState.Idle,
)

class SettingsViewModel(
    private val themePreferencesStore: ThemePreferencesStore,
    private val privacyPolicyDataSource: PrivacyPolicyDataSource,
    private val appVersionName: String,
    private val storageInspector: AppStorageInspector,
    private val onnxModelManager: OnnxModelManager? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val updateChecker: GitHubUpdateChecker = GitHubUpdateChecker(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState(appVersionName = appVersionName))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var onnxDownloadJob: Job? = null
    private var updateDownloadJob: Job? = null
    private val updateDownloadCancelled = AtomicBoolean(false)

    init {
        onnxModelManager?.refreshStateAsync()
        val activeOnnx = onnxModelManager
        if (activeOnnx != null) {
            viewModelScope.launch {
                combine(
                    activeOnnx.selectedVariant,
                    activeOnnx.installedVariants,
                    activeOnnx.state,
                    activeOnnx.preferredVocalIsolator,
                    activeOnnx.studioVocalPassEnabled,
                ) { variant, installed, oState, prefVocal, studioPass ->
                    listOf(variant, installed, oState, prefVocal, studioPass)
                }.collect { values ->
                    @Suppress("UNCHECKED_CAST")
                    val variant = values[0] as OnnxModelVariant
                    @Suppress("UNCHECKED_CAST")
                    val installed = values[1] as Set<OnnxModelVariant>
                    val oState = values[2] as OnnxModelState
                    val prefVocal = values[3] as OnnxModelVariant
                    val studioPass = values[4] as Boolean
                    _uiState.update { current ->
                        current.copy(
                            selectedOnnxVariant = variant,
                            installedOnnxVariants = installed,
                            onnxState = oState,
                            preferredVocalIsolator = prefVocal,
                            studioVocalPassEnabled = studioPass,
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            themePreferencesStore.themePreference.collect { pref ->
                _uiState.update { current -> current.copy(themePreference = pref) }
            }
        }
        viewModelScope.launch {
            try {
                val policy = withContext(ioDispatcher) { privacyPolicyDataSource.loadPolicyText() }
                val breakdown = withContext(ioDispatcher) { storageInspector.inspect() }
                _uiState.update { it.copy(privacyPolicyText = policy, storage = breakdown) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                _uiState.update { it.copy(lastStatusMessage = "Could not inspect local storage.") }
            }
        }
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SelectThemePreference -> viewModelScope.launch {
                themePreferencesStore.setThemePreference(event.preference)
            }
            is SettingsEvent.SelectOnnxVariant -> {
                onnxModelManager?.selectVariant(event.variant)
            }
            is SettingsEvent.SelectPreferredVocalIsolator -> {
                onnxModelManager?.setPreferredVocalIsolator(event.variant)
            }
            is SettingsEvent.SetStudioVocalPassEnabled -> {
                onnxModelManager?.setStudioVocalPassEnabled(event.enabled)
            }
            SettingsEvent.DownloadOnnxModel -> {
                val manager = onnxModelManager ?: return
                if (onnxDownloadJob?.isActive == true ||
                    manager.state.value is OnnxModelState.Downloading
                ) return
                onnxDownloadJob = viewModelScope.launch {
                    val variant = manager.selectedVariant.value
                    try {
                        withContext(ioDispatcher) { manager.downloadModel(variant) }
                        refreshStorageInternal()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (ignored: Exception) {
                        _uiState.update { it.copy(lastStatusMessage = "AI model download failed.") }
                    }
                }
            }
            SettingsEvent.CancelOnnxDownload -> {
                onnxModelManager?.cancelActiveDownload()
            }
            SettingsEvent.DeleteOnnxModel -> viewModelScope.launch {
                val manager = onnxModelManager ?: return@launch
                val variant = manager.selectedVariant.value
                try {
                    withContext(ioDispatcher) { manager.deleteModelAwait(variant) }
                    refreshStorageInternal()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (ignored: Exception) {
                    _uiState.update { it.copy(lastStatusMessage = "Could not delete Lyrics AI model.") }
                }
            }
            SettingsEvent.ClearExportCache -> viewModelScope.launch {
                try {
                    val freed = withContext(ioDispatcher) { storageInspector.clearExportCache() }
                    refreshStorageInternal()
                    _uiState.update {
                        it.copy(lastStatusMessage = "Cleared ${formatBytes(freed)} from export cache.")
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (ignored: Exception) {
                    _uiState.update { it.copy(lastStatusMessage = "Could not clear export cache.") }
                }
            }
            SettingsEvent.RefreshStorage -> viewModelScope.launch {
                refreshStorageInternal()
            }
            SettingsEvent.CheckForUpdates -> {
                if (_uiState.value.updateCheckState is AppUpdateCheckState.Checking) return
                FloraUpdateInstaller.resetStatus()
                _uiState.update {
                    it.copy(
                        updateCheckState = AppUpdateCheckState.Checking,
                        updateDownloadState = AppUpdateDownloadState.Idle,
                    )
                }
                viewModelScope.launch {
                    try {
                        val info = withContext(ioDispatcher) { updateChecker.checkLatestUpdate() }
                        _uiState.update { it.copy(updateCheckState = AppUpdateCheckState.Result(info)) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (err: Exception) {
                        val msg = err.message?.takeIf { it.isNotBlank() }
                            ?: "Could not reach GitHub. Check your internet connection."
                        _uiState.update { it.copy(updateCheckState = AppUpdateCheckState.Error(msg)) }
                    }
                }
            }
            is SettingsEvent.DownloadAndInstallUpdate -> {
                val apkUrl = event.info.directApkUrl
                if (apkUrl.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            updateDownloadState = AppUpdateDownloadState.Error(
                                "Direct APK download isn't published for this build yet. Use the GitHub link below.",
                            ),
                        )
                    }
                    return
                }
                if (updateDownloadJob?.isActive == true) return
                val appContext = event.context.applicationContext
                if (!FloraUpdateInstaller.canRequestPackageInstalls(appContext)) {
                    runCatching { FloraUpdateInstaller.openInstallPermissionSettings(appContext) }
                    _uiState.update {
                        it.copy(
                            updateDownloadState = AppUpdateDownloadState.Error(
                                "Enable 'Allow from this source' for Flora, then tap Download & Install Update again.",
                            ),
                        )
                    }
                    return
                }
                FloraUpdateInstaller.resetStatus()
                updateDownloadCancelled.set(false)
                _uiState.update {
                    it.copy(
                        updateDownloadState = AppUpdateDownloadState.Downloading(
                            downloadedBytes = 0L,
                            totalBytes = event.info.sizeBytes ?: -1L,
                        ),
                    )
                }
                updateDownloadJob = viewModelScope.launch {
                    try {
                        val targetFile = File(File(appContext.cacheDir, "flora_updates"), "flora.apk")
                        val downloadedApk = withContext(ioDispatcher) {
                            updateChecker.downloadApk(
                                urlString = apkUrl,
                                targetFile = targetFile,
                                isCancelled = { updateDownloadCancelled.get() },
                                onProgress = { done, total ->
                                    _uiState.update {
                                        it.copy(
                                            updateDownloadState = AppUpdateDownloadState.Downloading(
                                                downloadedBytes = done,
                                                totalBytes = total,
                                            ),
                                        )
                                    }
                                },
                            )
                        }
                        _uiState.update {
                            it.copy(updateDownloadState = AppUpdateDownloadState.Installing)
                        }
                        withContext(ioDispatcher) {
                            FloraUpdateInstaller.installApk(appContext, downloadedApk)
                        }
                    } catch (cancelled: CancellationException) {
                        _uiState.update { it.copy(updateDownloadState = AppUpdateDownloadState.Idle) }
                        throw cancelled
                    } catch (err: Exception) {
                        val msg = err.message?.takeIf { it.isNotBlank() }
                            ?: "Could not download or install the update."
                        _uiState.update {
                            it.copy(
                                updateDownloadState = if (updateDownloadCancelled.get()) {
                                    AppUpdateDownloadState.Idle
                                } else {
                                    AppUpdateDownloadState.Error(msg)
                                },
                            )
                        }
                    }
                }
            }
            SettingsEvent.CancelUpdateDownload -> {
                updateDownloadCancelled.set(true)
                updateDownloadJob?.cancel()
                updateDownloadJob = null
                _uiState.update { it.copy(updateDownloadState = AppUpdateDownloadState.Idle) }
            }
        }
    }

    private suspend fun refreshStorageInternal() {
        try {
            val breakdown = withContext(ioDispatcher) { storageInspector.inspect() }
            _uiState.update { it.copy(storage = breakdown) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (ignored: Exception) {
            _uiState.update { it.copy(lastStatusMessage = "Could not refresh storage usage.") }
        }
    }

    companion object {
        fun provideFactory(
            themePreferencesStore: ThemePreferencesStore,
            privacyPolicyDataSource: PrivacyPolicyDataSource,
            appVersionName: String,
            storageInspector: AppStorageInspector,
            onnxModelManager: OnnxModelManager? = null,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SettingsViewModel(
                    themePreferencesStore = themePreferencesStore,
                    privacyPolicyDataSource = privacyPolicyDataSource,
                    appVersionName = appVersionName,
                    storageInspector = storageInspector,
                    onnxModelManager = onnxModelManager,
                    ioDispatcher = ioDispatcher,
                ) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenQaLab: (() -> Unit)? = null,
) {
    var confirmDeleteOnnx by rememberSaveable { mutableStateOf(false) }

    if (confirmDeleteOnnx) {
        AlertDialog(
            onDismissRequest = { confirmDeleteOnnx = false },
            title = { Text("Delete Offline AI Model?") },
            text = {
                Text("Remove ${uiState.selectedOnnxVariant.displayName} from local storage? You can download it again anytime.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteOnnx = false
                        onEvent(SettingsEvent.DeleteOnnxModel)
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteOnnx = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    val uiPrefsContext = LocalContext.current
    var showUiCustomizationDialog by rememberSaveable { mutableStateOf(false) }
    var showLogsDialog by rememberSaveable { mutableStateOf(false) }
    val uiConfig = StudioUiPreferences.config

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Settings & Privacy") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. UI Customization Studio (Button opening full customization options)
            SettingsSectionCard(title = "UI & Appearance") {
                Text(
                    text = "${uiState.themePreference.label} • ${uiConfig.surface.label} • ${uiConfig.accent.label} • ${uiConfig.corners.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { showUiCustomizationDialog = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Customize UI")
                }
            }

            // 2b. Offline Lyrics AI Models (sherpa-onnx)
            SettingsSectionCard(title = "Offline AI Models (sherpa-onnx)") {
                val isOnnxDownloading = uiState.onnxState is OnnxModelState.Downloading
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items = OnnxModelVariant.entries, key = { it.id }) { variant ->
                        val installed = variant in uiState.installedOnnxVariants
                        FilterChip(
                            selected = uiState.selectedOnnxVariant == variant,
                            enabled = !isOnnxDownloading,
                            onClick = { onEvent(SettingsEvent.SelectOnnxVariant(variant)) },
                            label = {
                                Text(if (installed) "${variant.shortLabel} ✓" else variant.shortLabel)
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${uiState.selectedOnnxVariant.displayName} — ${uiState.selectedOnnxVariant.roleLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                when (val os = uiState.onnxState) {
                    OnnxModelState.NotInstalled -> {
                        Button(
                            onClick = { onEvent(SettingsEvent.DownloadOnnxModel) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download ${uiState.selectedOnnxVariant.shortLabel}")
                        }
                    }
                    is OnnxModelState.Downloading -> {
                        Text(
                            text = "${os.stageLabel}... ${os.percent}%",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (os.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onEvent(SettingsEvent.CancelOnnxDownload) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text("Cancel Download")
                        }
                    }
                    is OnnxModelState.Installed -> {
                        val shaLabel = when {
                            os.pinnedShaVerified -> " · SHA-256 verified"
                            os.sha256Prefix.isNotEmpty() -> " · SHA-256 ${os.sha256Prefix}"
                            else -> ""
                        }
                        Text(
                            text = "Installed locally (${formatBytes(os.sizeBytes)})$shaLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { confirmDeleteOnnx = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text("Delete Model")
                        }
                    }
                    is OnnxModelState.Error -> {
                        Text(
                            text = os.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onEvent(SettingsEvent.DownloadOnnxModel) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text("Retry Download")
                        }
                    }
                }

                // Vocal isolation status & controls (runs only on temporary ASR audio; full song untouched)
                val spleeterInstalled = OnnxModelVariant.SPLEETER_2STEM_FP16 in uiState.installedOnnxVariants
                val uvrInstalled = OnnxModelVariant.UVR_MDXNET_9482 in uiState.installedOnnxVariants
                val activeVocalLabel = when {
                    uvrInstalled && (uiState.preferredVocalIsolator == OnnxModelVariant.UVR_MDXNET_9482 || !spleeterInstalled) ->
                        "UVR MDX-Net 9482 (Studio)"
                    spleeterInstalled ->
                        "Spleeter 2-Stem FP16 (Fast)"
                    else ->
                        "Off (optional — download Spleeter or UVR above)"
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Vocal Isolation for Parakeet: $activeVocalLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Isolates vocals only for caption AI. Your full original music stays untouched in editing, playback, and export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (spleeterInstalled && uvrInstalled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = uiState.preferredVocalIsolator == OnnxModelVariant.SPLEETER_2STEM_FP16,
                            onClick = {
                                onEvent(SettingsEvent.SelectPreferredVocalIsolator(OnnxModelVariant.SPLEETER_2STEM_FP16))
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text("Spleeter · Fast") },
                        )
                        FilterChip(
                            selected = uiState.preferredVocalIsolator == OnnxModelVariant.UVR_MDXNET_9482,
                            onClick = {
                                onEvent(SettingsEvent.SelectPreferredVocalIsolator(OnnxModelVariant.UVR_MDXNET_9482))
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text("UVR · Studio") },
                        )
                    }
                }
                if (spleeterInstalled || uvrInstalled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Studio Vocal Pass (2× slower)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Adds UVR polarity denoise and Demucs time-shift averaging for dense/reverb songs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.studioVocalPassEnabled,
                            onCheckedChange = { onEvent(SettingsEvent.SetStudioVocalPassEnabled(it)) },
                        )
                    }
                }
            }

            // 3. Storage
            SettingsSectionCard(title = "Local Storage") {
                Text(
                    text = "Projects & Media: ${formatBytes(uiState.storage.projectsAndMediaBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "Offline Models: ${formatBytes(uiState.storage.offlineModelsBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "Export Cache: ${formatBytes(uiState.storage.exportCacheBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onEvent(SettingsEvent.ClearExportCache) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Export Cache")
                }
                val msg = uiState.lastStatusMessage
                if (msg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            // 4. Offline Privacy Guarantee
            SettingsSectionCard(title = "Offline Privacy") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PrivacyTip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Zero Cloud Uploads · Local-Only Processing", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiState.privacyPolicyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 5. App Updates (GitHub Actions)
            val settingsContext = LocalContext.current
            SettingsSectionCard(title = "App Updates") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Flora Studio v${uiState.appVersionName}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "Checks latest GitHub Actions build",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onEvent(SettingsEvent.CheckForUpdates) },
                        enabled = uiState.updateCheckState !is AppUpdateCheckState.Checking,
                    ) {
                        if (uiState.updateCheckState is AppUpdateCheckState.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Checking…")
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check for Updates")
                        }
                    }
                }

                when (val updateState = uiState.updateCheckState) {
                    AppUpdateCheckState.Idle -> Unit
                    AppUpdateCheckState.Checking -> Unit
                    is AppUpdateCheckState.Error -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    is AppUpdateCheckState.Result -> {
                        val info = updateState.info
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (info.isUpdateAvailable) Icons.Rounded.SystemUpdate else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (info.isUpdateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (info.isUpdateAvailable) {
                                    "Update Available: v${info.latestVersionName}"
                                } else {
                                    "Flora is up to date (v${info.latestVersionName})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (info.isUpdateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val sizeText = info.sizeBytes?.let { formatBytes(it) } ?: "Size unavailable"
                        val buildTag = buildString {
                            if (info.latestRunNumber > 0) append("Build #${info.latestRunNumber}")
                            if (info.commitSha.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(info.commitSha)
                            }
                        }
                        Text(
                            text = "Package: ${info.artifactName} · Size: $sizeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (buildTag.isNotBlank() || info.updatedAt.isNotBlank()) {
                            Text(
                                text = listOf(buildTag, info.updatedAt).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (info.commitSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Changes: ${info.commitSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Installing over Flora preserves all projects, edits, and imported media.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val installStatus by FloraUpdateInstaller.status.collectAsStateWithLifecycle()
                        val dlState = uiState.updateDownloadState

                        if (info.isUpdateAvailable) {
                            Spacer(modifier = Modifier.height(10.dp))
                            when (dlState) {
                                is AppUpdateDownloadState.Downloading -> {
                                    val fraction = if (dlState.totalBytes > 0L) {
                                        (dlState.downloadedBytes.toFloat() / dlState.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        null
                                    }
                                    val progressLabel = if (dlState.totalBytes > 0L) {
                                        val pct = ((fraction ?: 0f) * 100f).toInt()
                                        "Downloading ${info.artifactName} · ${formatBytes(dlState.downloadedBytes)} / ${formatBytes(dlState.totalBytes)} ($pct%)"
                                    } else {
                                        "Downloading ${info.artifactName} · ${formatBytes(dlState.downloadedBytes)}"
                                    }
                                    Text(
                                        text = progressLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (fraction != null) {
                                        LinearProgressIndicator(
                                            progress = { fraction },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { onEvent(SettingsEvent.CancelUpdateDownload) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Cancel Download")
                                    }
                                }
                                AppUpdateDownloadState.Installing -> {
                                    val installMsg = when (val st = installStatus) {
                                        is FloraInstallStatus.Error -> st.message
                                        FloraInstallStatus.Succeeded -> "Update installed! Restarting Flora…"
                                        else -> "Installing update… Flora will restart automatically once finished."
                                    }
                                    Text(
                                        text = installMsg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (installStatus is FloraInstallStatus.Error) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                    )
                                    if (installStatus !is FloraInstallStatus.Error) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    } else {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = {
                                                onEvent(SettingsEvent.DownloadAndInstallUpdate(info, settingsContext))
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Retry Update")
                                        }
                                    }
                                }
                                is AppUpdateDownloadState.Error -> {
                                    Text(
                                        text = dlState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (!info.directApkUrl.isNullOrBlank()) {
                                        Button(
                                            onClick = {
                                                onEvent(SettingsEvent.DownloadAndInstallUpdate(info, settingsContext))
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Download & Install Update")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    settingsContext.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadPageUrl)),
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Open GitHub Download (${info.artifactName})")
                                        }
                                    }
                                }
                                AppUpdateDownloadState.Idle -> {
                                    if (!info.directApkUrl.isNullOrBlank()) {
                                        Button(
                                            onClick = {
                                                onEvent(SettingsEvent.DownloadAndInstallUpdate(info, settingsContext))
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Download & Install Update (${info.artifactName})")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    settingsContext.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadPageUrl)),
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Open GitHub Download (${info.artifactName})")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Diagnostic Logs (always available)
            SettingsSectionCard(title = "Diagnostics & Logs") {
                Text(
                    text = "Automatically captures crashes, UI freezes, and playback errors locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showLogsDialog = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Logs")
                }
            }

            // 7. Debug QA Lab (debug builds only)
            if (onOpenQaLab != null) {
                SettingsSectionCard(title = "Developer Tools") {
                    Button(
                        onClick = onOpenQaLab,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Debug QA Lab")
                    }
                }
            }

            Text(
                text = "Version ${uiState.appVersionName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showUiCustomizationDialog) {
        UiCustomizationDialog(
            themePreference = uiState.themePreference,
            uiConfig = uiConfig,
            onSelectThemePreference = { onEvent(SettingsEvent.SelectThemePreference(it)) },
            onDismiss = { showUiCustomizationDialog = false },
        )
    }

    if (showLogsDialog) {
        DiagnosticLogsDialog(
            context = uiPrefsContext,
            onDismiss = { showLogsDialog = false },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}


@Composable
private fun UiCustomizationDialog(
    themePreference: ThemePreference,
    uiConfig: StudioUiConfig,
    onSelectThemePreference: (ThemePreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = Color(uiConfig.accent.primaryHex),
                    )
                    Text(
                        text = "Studio UI Customization",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                // Live Mini Preview Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(uiConfig.corners.cardRadiusDp))
                        .background(Color(uiConfig.surface.chromeBarHex))
                        .border(
                            width = if (uiConfig.highContrastBorders) 1.5.dp else 1.dp,
                            color = Color(uiConfig.surface.borderHex),
                            shape = RoundedCornerShape(uiConfig.corners.cardRadiusDp),
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(uiConfig.accent.primaryHex)),
                        )
                        Column {
                            Text(
                                text = "${uiConfig.surface.label} • ${uiConfig.accent.label}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            Text(
                                text = "${uiConfig.corners.label} • ${uiConfig.density.label} • ${uiConfig.radialStyle.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB4B4BC),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(24.dp)
                            .clip(CircleShape)
                            .background(Color(uiConfig.playhead.colorHex)),
                    )
                }

                // 1. App Theme Mode
                UiOptionSectionTitle("App Theme Mode")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = ThemePreference.entries, key = { it.name }) { pref ->
                        FilterChip(
                            selected = themePreference == pref,
                            onClick = { onSelectThemePreference(pref) },
                            label = { Text(pref.label) },
                        )
                    }
                }

                // 2. Accent Palette
                UiOptionSectionTitle("Accent Palette")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioAccentPreset.entries, key = { it.name }) { preset ->
                        FilterChip(
                            selected = uiConfig.accent == preset,
                            onClick = { StudioUiPreferences.update(context) { it.copy(accent = preset) } },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.primaryHex)),
                                )
                            },
                            label = { Text(preset.label) },
                        )
                    }
                }

                // 3. Studio Surface & Canvas
                UiOptionSectionTitle("Studio Surface & Canvas")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioSurfacePreset.entries, key = { it.name }) { preset ->
                        FilterChip(
                            selected = uiConfig.surface == preset,
                            onClick = { StudioUiPreferences.update(context) { it.copy(surface = preset) } },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.chromeElevatedHex))
                                        .border(1.dp, Color(preset.borderHex), CircleShape),
                                )
                            },
                            label = { Text(preset.label) },
                        )
                    }
                }

                // 4. Playhead Needle Color
                UiOptionSectionTitle("Playhead Needle")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioPlayheadStyle.entries, key = { it.name }) { style ->
                        FilterChip(
                            selected = uiConfig.playhead == style,
                            onClick = { StudioUiPreferences.update(context) { it.copy(playhead = style) } },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(style.colorHex)),
                                )
                            },
                            label = { Text(style.label) },
                        )
                    }
                }

                // 5. Corner Geometry
                UiOptionSectionTitle("Corner Geometry")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioCornerStyle.entries, key = { it.name }) { style ->
                        FilterChip(
                            selected = uiConfig.corners == style,
                            onClick = { StudioUiPreferences.update(context) { it.copy(corners = style) } },
                            label = { Text(style.label) },
                        )
                    }
                }

                // 6. Control Density
                UiOptionSectionTitle("Control & Trim Handle Density")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioControlDensity.entries, key = { it.name }) { density ->
                        FilterChip(
                            selected = uiConfig.density == density,
                            onClick = { StudioUiPreferences.update(context) { it.copy(density = density) } },
                            label = { Text(density.label) },
                        )
                    }
                }

                // 7. Radial Menu Wheel Style
                UiOptionSectionTitle("Radial Menu Wheel Style")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioRadialStyle.entries, key = { it.name }) { style ->
                        FilterChip(
                            selected = uiConfig.radialStyle == style,
                            onClick = { StudioUiPreferences.update(context) { it.copy(radialStyle = style) } },
                            label = { Text(style.label) },
                        )
                    }
                }

                // 8. Timeline Clip Style
                UiOptionSectionTitle("Timeline Clip Appearance")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items = StudioTimelineStyle.entries, key = { it.name }) { style ->
                        FilterChip(
                            selected = uiConfig.timelineStyle == style,
                            onClick = { StudioUiPreferences.update(context) { it.copy(timelineStyle = style) } },
                            label = { Text(style.label) },
                        )
                    }
                }

                HorizontalDivider()

                // 9. Studio Behavior & Contrast Toggles
                UiSwitchRow(
                    title = "Haptic Feedback",
                    subtitle = "Vibrate on snap points, split, and trim edges",
                    checked = uiConfig.hapticsEnabled,
                    onCheckedChange = { enabled ->
                        StudioUiPreferences.update(context) { it.copy(hapticsEnabled = enabled) }
                    },
                )
                UiSwitchRow(
                    title = "Show Track & Clip Badges",
                    subtitle = "Display speed, loop, and FX tags on timeline clips",
                    checked = uiConfig.showTrackBadges,
                    onCheckedChange = { enabled ->
                        StudioUiPreferences.update(context) { it.copy(showTrackBadges = enabled) }
                    },
                )
                UiSwitchRow(
                    title = "High-Contrast Borders",
                    subtitle = "Sharper panel dividers and timeline outlines",
                    checked = uiConfig.highContrastBorders,
                    onCheckedChange = { enabled ->
                        StudioUiPreferences.update(context) { it.copy(highContrastBorders = enabled) }
                    },
                )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { StudioUiPreferences.reset(context) }) {
                        Text("Reset Defaults")
                    }
                    Button(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun UiOptionSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun UiSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DiagnosticLogsDialog(
    context: Context,
    onDismiss: () -> Unit,
) {
    var logText by remember { mutableStateOf(FloraAppLogger.readLogs(context)) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Diagnostic Logs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = logText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Flora Diagnostic Logs", logText))
                            statusMessage = "Copied logs to clipboard."
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val res = FloraAppLogger.exportLogsToDownloads(context)
                            statusMessage = res.fold(
                                onSuccess = { path -> "Saved to $path" },
                                onFailure = { err -> "Export failed: ${err.message}" },
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save .txt", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            FloraAppLogger.clearLogs(context)
                            logText = FloraAppLogger.readLogs(context)
                            statusMessage = "Logs cleared."
                        },
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

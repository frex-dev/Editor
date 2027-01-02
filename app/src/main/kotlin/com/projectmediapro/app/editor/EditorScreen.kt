package com.projectmediapro.app.editor

import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarResult
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import java.io.InputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.media3.common.util.UnstableApi
import com.projectmediapro.app.R
import com.projectmediapro.core.designsystem.theme.MediaProTransitions
import com.projectmediapro.app.data.media.CustomFontStorage
import com.projectmediapro.app.data.media.MotionLyricPackStorage
import com.projectmediapro.app.data.media.ProjectMediaStorage
import com.projectmediapro.app.data.media.VoiceoverRecorder
import com.projectmediapro.app.data.template.ProjectTemplateSaver
import com.projectmediapro.app.playback.StudioPlaybackEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Primary OLED Dark Studio video editor screen (`package com.projectmediapro.app.editor`).
 *
 * High-frequency 60 Hz `playheadMs` is NEVER collected at this root composable — it is passed
 * as a [kotlinx.coroutines.flow.StateFlow] down to only the narrowest scopes (timecode, preview
 * overlays, and playhead beam) so playback never recomposes the editor root or toolbar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    uiState: EditorUiState,
    onEvent: (EditorEvent) -> Unit,
    mediaStorage: ProjectMediaStorage,
    onNavigateBack: () -> Unit,
    playback: EditorPlaybackCoordinator? = null,
    effects: Flow<EditorEffect> = emptyFlow(),
    attachPlaybackEngine: ((StudioPlaybackEngine, Lifecycle) -> Unit)? = null,
    registerCacheTrimmer: ((() -> Unit) -> () -> Unit)? = null,
    customFontStorage: CustomFontStorage? = null,
    motionLyricPackStorage: MotionLyricPackStorage? = null,
    projectTemplateSaver: ProjectTemplateSaver? = null,
    newVoiceoverRecorder: ((String) -> VoiceoverRecorder)? = null,
    onClearError: () -> Unit = {},
    onGetLiveExportLog: () -> String? = { null },
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Automatically enter sensor-landscape inside the editor and restore previous orientation on exit.
    EditorLandscapeOrientationEffect(immersiveSystemBars = true)

    DisposableEffect(registerCacheTrimmer) {
        val unregister = registerCacheTrimmer?.invoke {
            TimelineMediaCaches.clearAll()
        }
        onDispose {
            unregister?.invoke()
        }
    }

    val engine = remember(context) {
        StudioPlaybackEngine(
            context = context.applicationContext,
            registerCacheTrimmer = registerCacheTrimmer,
        )
    }
    DisposableEffect(engine) {
        onDispose {
            playback?.detachEngine(engine)
            engine.release()
        }
    }
    DisposableEffect(engine, lifecycleOwner) {
        if (attachPlaybackEngine != null) {
            attachPlaybackEngine(engine, lifecycleOwner.lifecycle)
        } else {
            engine.attachLifecycle(lifecycleOwner.lifecycle)
        }
        onDispose { }
    }

    // Key local fallback sync ONLY on structural media/project inputs (never selection/dialog/export).
    val loadedState = uiState as? EditorUiState.Loaded
    LaunchedEffect(
        playback,
        loadedState?.project,
        loadedState?.clipFilePaths,
        loadedState?.overlayFilePaths,
        loadedState?.captionDocument,
    ) {
        if (playback == null && loadedState != null) {
            engine.setHasActiveBeatFx(loadedState.project.beatMarkers.isNotEmpty())
            engine.setBeatFxProvider { ms -> EditorPlaybackMapper.evaluateBeatFx(loadedState.project, ms) }
            engine.submitTimeline(
                EditorPlaybackMapper.buildPlaybackTimeline(
                    project = loadedState.project,
                    clipFilePaths = loadedState.clipFilePaths,
                    overlayFilePaths = loadedState.overlayFilePaths,
                    captionDocument = loadedState.captionDocument,
                    frozenMatteResolver = { uri -> mediaStorage.resolve(uri) },
                ),
            )
        }
    }

    // Always collect flows from the engine instance owned and attached by this composition
    // so config changes or back-stack re-entry never bind to a previously released engine.
    val playheadFlow = engine.playheadMs
    val isPlayingFlow = engine.isPlaying
    val masterMutedFlow = engine.masterMuted
    val diagnosticFlow = engine.diagnostic

    // SAF media pickers
    
    // SAF media pickers. Persist read grants so original media remains accessible after restart.
    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_MULTI_VIDEO_IMPORT),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val retainedUris = uris.filter { persistReadPermission(context, it) }
            if (retainedUris.isNotEmpty()) {
                onEvent(EditorEvent.VideosPicked(retainedUris.map { it.toString() }))
            }
            if (retainedUris.size != uris.size) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        "Some selected videos could not be kept available. Please reselect them.",
                    )
                }
            }
        }
    }

    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null || persistReadPermission(context, uri)) {
            onEvent(EditorEvent.AudioPicked(uri?.toString()))
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Could not keep access to the selected audio. Please select it again.",
                )
            }
        }
    }

    val pickOverlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null || persistReadPermission(context, uri)) {
            onEvent(EditorEvent.OverlayPicked(uri?.toString()))
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Could not keep access to the selected media. Please select it again.",
                )
            }
        }
    }

    val replaceClipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null || persistReadPermission(context, uri)) {
            onEvent(EditorEvent.ReplaceClipPicked(uri?.toString()))
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Could not keep access to the replacement media. Please select it again.",
                )
            }
        }
    }

    val importSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val srtText = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            readBoundedUtf8Text(input)
                        }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Exception) {
                        null
                    }
                }
                if (!srtText.isNullOrBlank()) {
                    onEvent(EditorEvent.ImportSrtCaptions(srtText))
                } else {
                    onEvent(EditorEvent.ReportCaptionError)
                }
            }
        }
    }

    var pendingSnapshotMs by rememberSaveable { mutableLongStateOf(0L) }
    var pendingTemplatePackId by rememberSaveable { mutableStateOf<String?>(null) }
    val createTemplatePackDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        val templateId = pendingTemplatePackId
        pendingTemplatePackId = null
        val saver = projectTemplateSaver
        if (uri != null && templateId != null && saver != null) {
            coroutineScope.launch {
                try {
                    val exported = withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            saver.exportTemplatePackToStream(templateId, out)
                        }
                    }
                    snackbarHostState.showSnackbar(
                        message = if (exported != null) {
                            "Exported template pack \"${exported.name}\""
                        } else {
                            "Could not open destination for template pack."
                        },
                        duration = SnackbarDuration.Short,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar(
                        message = "Could not export template pack.",
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }
    val createExportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4"),
    ) { uri: Uri? ->
        if (uri != null) {
            onEvent(EditorEvent.StartExport(destinationUri = uri.toString()))
        }
    }
    val createSnapshotDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png"),
    ) { uri: Uri? ->
        if (uri != null) {
            onEvent(EditorEvent.SaveFrameSnapshot(pendingSnapshotMs, uri.toString()))
        }
    }
    val importFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val storage = customFontStorage
            if (storage == null) {
                onEvent(EditorEvent.ReportCustomFontError)
            } else {
                coroutineScope.launch {
                    try {
                        val imported = storage.importFontFromUri(context, uri.toString())
                        onEvent(EditorEvent.CustomFontImported(imported.absolutePath))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        onEvent(EditorEvent.ReportCustomFontError)
                    }
                }
            }
        }
    }

    val importMotionPackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val storage = motionLyricPackStorage
            if (storage == null) {
                onEvent(EditorEvent.ReportMotionPackError)
            } else {
                coroutineScope.launch {
                    try {
                        val imported = storage.importPackFromUri(context, uri.toString())
                        onEvent(EditorEvent.MotionPackImported(imported.packJsonPath, imported.displayName))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        onEvent(EditorEvent.ReportMotionPackError)
                    }
                }
            }
        }
    }

    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                is EditorEffect.RequestExportDocument -> createExportDocLauncher.launch(effect.suggestedName)
                is EditorEffect.RequestSnapshotDocument -> {
                    pendingSnapshotMs = effect.timelinePositionMs
                    createSnapshotDocLauncher.launch(effect.suggestedName)
                }
                EditorEffect.RequestCustomFontImport -> importFontLauncher.launch(
                    arrayOf(
                        "font/ttf",
                        "font/otf",
                        "application/x-font-ttf",
                        "application/x-font-opentype",
                        "application/octet-stream",
                    ),
                )
                EditorEffect.RequestMotionPackImport -> importMotionPackLauncher.launch(
                    arrayOf(
                        "application/zip",
                        "application/x-zip-compressed",
                        "application/json",
                        "text/plain",
                        "application/octet-stream",
                    ),
                )
                is EditorEffect.RequestTemplatePackExportDocument -> {
                    pendingTemplatePackId = effect.templateId
                    createTemplatePackDocLauncher.launch(effect.suggestedName)
                }
                is EditorEffect.ShowMessage -> {
                    // Fire-and-forget: showSnackbar suspends until dismissal (4 s Short) and must
                    // never block this sequential collect loop (queued SAF launcher requests
                    // like RequestExportDocument would be delayed behind the snackbar).
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = effect.message,
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            }
        }
    }

    // Keep the screen awake during export, offline caption/lyrics inference, and beat detection so Android Doze/sleep cannot interrupt them.
    val keepScreenAwake = loadedState?.export is ExportUiState.Running ||
        loadedState?.isTranscribingCaptions == true ||
        loadedState?.isDetectingBeats == true
    DisposableEffect(keepScreenAwake, context) {
        val window = if (keepScreenAwake) context.findActivity()?.window else null
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val errorState = loadedState?.error
    val errorDetail = loadedState?.errorDetail
    val isBeatsDialogOpen = loadedState?.activeDialog == EditorDialog.Beats
    LaunchedEffect(errorState, errorDetail, isBeatsDialogOpen) {
        if (errorState != null) {
            // BeatsSheet renders BEATS_DETECT_FAILED inline so the user can read it while the sheet is open.
            if (errorState == EditorError.BEATS_DETECT_FAILED && isBeatsDialogOpen) {
                return@LaunchedEffect
            }
            val duration = if (
                errorState == EditorError.CAPTIONS_NON_ENGLISH_DRIFT ||
                errorState == EditorError.CAPTIONS_FAILED ||
                !errorDetail.isNullOrBlank()
            ) {
                SnackbarDuration.Long
            } else {
                SnackbarDuration.Short
            }
            val fullMsg = if (!errorDetail.isNullOrBlank()) {
                "${editorErrorLabel(errorState)} ($errorDetail)"
            } else {
                editorErrorLabel(errorState)
            }
            snackbarHostState.showSnackbar(message = fullMsg, duration = duration)
            onClearError()
        }
    }

    var previewWindowRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    var isCapturingPreview by remember { mutableStateOf(false) }

    // Route transport directly to the live engine only when no external playback coordinator was supplied.
    val dispatchEvent: (EditorEvent) -> Unit = remember(onEvent, playback, engine, context) {
        { event ->
            val wantsScreenCapture = (event is EditorEvent.SaveFrameSnapshot && event.capturedPngPath == null && event.destinationUri == null) ||
                (event is EditorEvent.CaptureAndAddAsLayer && event.capturedPngPath == null)
            val rect = previewWindowRect
            val act = context.findActivity()
            if (wantsScreenCapture && rect != null && act != null && rect.width() > 4 && rect.height() > 4) {
                coroutineScope.launch {
                    isCapturingPreview = true
                    var capturedPath: String? = null
                    try {
                        // Wait two frames so selection borders & diagnostic chrome are hidden before PixelCopy
                        androidx.compose.runtime.withFrameNanos { }
                        androidx.compose.runtime.withFrameNanos { }
                        capturedPath = capturePreviewRectToPng(act, rect, context.cacheDir)
                    } finally {
                        isCapturingPreview = false
                    }
                    when (event) {
                        is EditorEvent.SaveFrameSnapshot -> onEvent(event.copy(capturedPngPath = capturedPath))
                        is EditorEvent.CaptureAndAddAsLayer -> onEvent(event.copy(capturedPngPath = capturedPath))
                        else -> onEvent(event)
                    }
                }
            } else if (playback == null && handleLocalTransport(engine, event)) {
                Unit
            } else {
                onEvent(event)
            }
        }
    }

    // User-draggable timeline share (default 44% so Video + Audio + Overlay + Text are immediately visible)
    var timelineFraction by rememberSaveable { mutableFloatStateOf(0.32f) }
    var pendingDeletedClipCount by remember { mutableStateOf<Int?>(null) }
    var showSaveTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var activeMediaBrowserMode by rememberSaveable { mutableStateOf<MediaBrowserMode?>(null) }
    var pinnedFolderUris by remember { mutableStateOf(MediaFolderStore.loadTreeUris(context)) }
    val addFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            val persisted = persistReadPermission(context, treeUri)
            if (persisted) {
                MediaFolderStore.addTreeUri(context, treeUri.toString())
                pinnedFolderUris = MediaFolderStore.loadTreeUris(context)
            } else {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        "Could not keep access to that folder. Please choose another folder.",
                    )
                }
            }
        }
    }
    val currentClipCount = loadedState?.project?.tracks?.sumOf { it.clips.size } ?: 0
    val currentProjectSnapshot = loadedState?.project

    // Show Undo snackbar only after clip deletion actually commits; dismiss if a newer project mutation lands.
    LaunchedEffect(currentProjectSnapshot) {
        val prevCount = pendingDeletedClipCount
        if (prevCount != null && currentClipCount < prevCount) {
            pendingDeletedClipCount = null
            val isNowEmpty = currentClipCount == 0
            val dismissJob = coroutineScope.launch {
                delay(2_000L)
                if (snackbarHostState.currentSnackbarData?.visuals?.actionLabel == "Undo") {
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
            }
            val result = try {
                snackbarHostState.showSnackbar(
                    message = if (isNowEmpty) "Last clip removed — timeline is now empty." else "Clip removed.",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Indefinite,
                )
            } finally {
                dismissJob.cancel()
            }
            if (result == SnackbarResult.ActionPerformed) {
                dispatchEvent(EditorEvent.Undo)
            }
        } else {
            if (prevCount != null) {
                // The removal did not commit (rolled back / busy rejection): clear the stale
                // marker so a later unrelated count drop (e.g. undo of an earlier add or a
                // missing-media cleanup) cannot fake a "Clip removed" snackbar with an Undo
                // action that reverts that unrelated edit.
                pendingDeletedClipCount = null
            }
            if (snackbarHostState.currentSnackbarData?.visuals?.actionLabel == "Undo") {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    MaterialTheme(
        colorScheme = EditorStudioColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
    ) {
        Scaffold(
            containerColor = EditorStudioTokens.PreviewVoid,
            contentWindowInsets = WindowInsets.displayCutout,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        containerColor = EditorStudioTokens.ChromeElevated,
                        contentColor = EditorStudioTokens.TextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        action = data.visuals.actionLabel?.let { actionLabel ->
                            {
                                TextButton(onClick = { data.performAction() }) {
                                    Text(actionLabel, color = EditorStudioTokens.SelectionGold)
                                }
                            }
                        },
                    ) {
                        Text(
                            text = data.visuals.message,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(EditorStudioTokens.PreviewVoid),
            ) {
                when (uiState) {
                    EditorUiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = EditorStudioTokens.AccentExport)
                        }
                    }
                    EditorUiState.NotFound, EditorUiState.Error -> {
                        EditorFallbackMessage(
                            title = if (uiState == EditorUiState.NotFound) stringResource(R.string.editor_not_found_title) else stringResource(R.string.editor_error_title),
                            onNavigateBack = onNavigateBack,
                        )
                    }
                    is EditorUiState.Loaded -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            val isLandscape = maxWidth >= maxHeight
                            var lastMissingCount by remember { mutableIntStateOf(uiState.missingMediaCount.coerceAtLeast(1)) }
                            if (uiState.missingMediaCount > 0) {
                                lastMissingCount = uiState.missingMediaCount
                            }
                            val isDockedPanelOpen = uiState.activeDialog != null &&
                                EditorDialogPresentation.isDocked(
                                    dialog = uiState.activeDialog,
                                    hasCaptions = uiState.captionDocument != null,
                                )
                            when {
                                isDockedPanelOpen && isLandscape -> {
                                    EditorStudioDockedWorkspace(
                                        loaded = uiState,
                                        engine = engine,
                                        playheadFlow = playheadFlow,
                                        isPlayingFlow = isPlayingFlow,
                                        masterMutedFlow = masterMutedFlow,
                                        diagnosticFlow = diagnosticFlow,
                                        mediaStorage = mediaStorage,
                                        lastMissingCount = lastMissingCount,
                                        onEvent = dispatchEvent,
                                        onImportSrt = { importSrtLauncher.launch(arrayOf("*/*")) },
                                        newVoiceoverRecorder = newVoiceoverRecorder,
                                    )
                                }
                                isLandscape -> {
                                    EditorLandscapeWorkspace(
                                        loaded = uiState,
                                        engine = engine,
                                        playheadFlow = playheadFlow,
                                        isPlayingFlow = isPlayingFlow,
                                        masterMutedFlow = masterMutedFlow,
                                        diagnosticFlow = diagnosticFlow,
                                        totalHeightPx = totalHeightPx,
                                        maxWidthDp = maxWidth,
                                        timelineFraction = timelineFraction,
                                        onTimelineFractionChange = { timelineFraction = it },
                                        lastMissingCount = lastMissingCount,
                                        onEvent = dispatchEvent,
                                        onPickVideo = {
                                            activeMediaBrowserMode = MediaBrowserMode.MAIN_MEDIA
                                        },
                                        onPickAudio = {
                                            activeMediaBrowserMode = MediaBrowserMode.AUDIO
                                        },
                                        onPickOverlay = {
                                            activeMediaBrowserMode = MediaBrowserMode.LAYER_MEDIA
                                        },
                                        onReplaceClip = { replaceClipLauncher.launch(arrayOf("video/*", "image/*", "image/gif")) },
                                        onSaveAsTemplate = { showSaveTemplateDialog = true },
                                        onNavigateBack = onNavigateBack,
                                        isCapturingPreview = isCapturingPreview,
                                        onStageBoundsChanged = { previewWindowRect = it },
                                    )
                                }
                                else -> {
                                    // Portrait / split-screen fallback (e.g., Android 16+ multi-window)
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        AnimatedVisibility(
                                            visible = uiState.missingMediaCount > 0,
                                            enter = MediaProTransitions.bannerEnter,
                                            exit = MediaProTransitions.bannerExit,
                                        ) {
                                            MissingMediaBanner(
                                                missingCount = lastMissingCount,
                                                onRemoveMissing = { dispatchEvent(EditorEvent.RemoveMissingMediaClips) },
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(
                                                    if (isDockedPanelOpen) 0.55f else (1f - timelineFraction).coerceIn(0.32f, 0.72f),
                                                ),
                                        ) {
                                            EditorPreviewStage(
                                                loaded = uiState,
                                                engine = engine,
                                                playheadFlow = playheadFlow,
                                                isPlayingFlow = isPlayingFlow,
                                                masterMutedFlow = masterMutedFlow,
                                                diagnosticFlow = diagnosticFlow,
                                                onEvent = dispatchEvent,
                                            )
                                        }

                                        if (isDockedPanelOpen) {
                                            EditorDockedPanelHost(
                                                loaded = uiState,
                                                playheadFlow = playheadFlow,
                                                mediaStorage = mediaStorage,
                                                onEvent = dispatchEvent,
                                                onImportSrt = { importSrtLauncher.launch(arrayOf("*/*")) },
                                                newVoiceoverRecorder = newVoiceoverRecorder,
                                                modifier = Modifier.fillMaxWidth().weight(0.45f),
                                            )
                                        } else {
                                            TimelineResizeHandle(
                                                onDragDeltaPx = { dy ->
                                                    val deltaFraction = -dy / totalHeightPx
                                                    timelineFraction = (timelineFraction + deltaFraction).coerceIn(0.28f, 0.66f)
                                                },
                                                onStepFraction = { delta ->
                                                    timelineFraction = (timelineFraction + delta).coerceIn(0.28f, 0.66f)
                                                },
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(timelineFraction.coerceIn(0.28f, 0.66f)),
                                            ) {
                                                EditorMultiTrackTimeline(
                                                    loaded = uiState,
                                                    playheadFlow = playheadFlow,
                                                    onEvent = dispatchEvent,
                                                )
                                            }

                                            EditorBottomToolbar(
                                                loaded = uiState,
                                                playheadProvider = { playheadFlow.value },
                                                onEvent = dispatchEvent,
                                                onPickVideo = {
                                                    activeMediaBrowserMode = MediaBrowserMode.MAIN_MEDIA
                                                },
                                                onPickAudio = {
                                                    activeMediaBrowserMode = MediaBrowserMode.AUDIO
                                                },
                                                onPickOverlay = {
                                                    activeMediaBrowserMode = MediaBrowserMode.LAYER_MEDIA
                                                },
                                                onReplaceClip = { replaceClipLauncher.launch(arrayOf("video/*", "image/*", "image/gif")) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    // Active modal sheet (Chunk 6B EditorDialogHost)
                    if (uiState.activeDialog != null) {
                        EditorDialogHost(
                            loaded = uiState,
                            playheadFlow = playheadFlow,
                            mediaStorage = mediaStorage,
                            onEvent = dispatchEvent,
                            onImportSrt = { importSrtLauncher.launch(arrayOf("*/*")) },
                            newVoiceoverRecorder = newVoiceoverRecorder,
                        )
                    }

                    // Delete confirmation dialog
                    if (uiState.pendingRemoveClipId != null) {
                        val isLastClip = currentClipCount <= 1
                        ConfirmRemoveClipDialog(
                            isLastClip = isLastClip,
                            onConfirm = {
                                pendingDeletedClipCount = currentClipCount
                                dispatchEvent(EditorEvent.ConfirmRemoveClip)
                            },
                            onDismiss = { dispatchEvent(EditorEvent.CancelRemoveClip) },
                        )
                    }

                    // Media Import Progress Overlay
                    val activeImportTrack = if (uiState.isImporting) uiState.importingTrack else null
                    if (activeImportTrack != null) {
                        EditorImportLoadingOverlay(
                            importingTrack = activeImportTrack,
                            progressPercent = uiState.importProgressPercent,
                        )
                    }

                    // Dedicated Cancelable Caption Loading Overlay
                    if (uiState.isTranscribingCaptions) {
                        EditorCaptionLoadingOverlay(
                            stage = uiState.captionProgressStage,
                            progressPercent = uiState.captionProgressPercent,
                            detailMessage = uiState.captionProgressDetail,
                            onCancel = { dispatchEvent(EditorEvent.CancelCaptions) },
                        )
                    }

                    // Full-screen Export Stopwatch / Done overlay
                    if (uiState.export !is ExportUiState.Idle) {
                        EditorExportOverlay(
                            loaded = uiState,
                            onCancel = { dispatchEvent(EditorEvent.CancelExport) },
                            onDismissDone = { dispatchEvent(EditorEvent.DismissExportDone) },
                            onGetLiveExportLog = onGetLiveExportLog,
                        )
                    }

                    // Detailed Export Failure / Freeze Diagnostic Log Popup with Copy Button
                    val exportFailLog = uiState.exportFailureLog
                    if (!exportFailLog.isNullOrBlank()) {
                        val failSummary = uiState.errorDetail
                            ?: uiState.error?.let { editorErrorLabel(it) }
                            ?: "Export stopped or timed out before completing."
                        EditorExportFailureLogDialog(
                            errorSummary = failSummary,
                            diagnosticLog = exportFailLog,
                            onDismiss = { dispatchEvent(EditorEvent.DismissExportFailureLog) },
                        )
                    }

                    if (showSaveTemplateDialog) {
                        SaveProjectAsTemplateDialog(
                            initialName = uiState.project.title,
                            canExportPack = projectTemplateSaver != null,
                            onConfirm = { name, description, replaceOverlays, replaceAudio, exportPack ->
                                showSaveTemplateDialog = false
                                dispatchEvent(
                                    EditorEvent.SaveProjectAsTemplate(
                                        name = name,
                                        description = description,
                                        replaceableOverlayMedia = replaceOverlays,
                                        replaceableAudio = replaceAudio,
                                        exportPackAfterSave = exportPack,
                                    ),
                                )
                            },
                            onDismiss = { showSaveTemplateDialog = false },
                        )
                    }

                    val currentBrowserMode = activeMediaBrowserMode
                    var lastBrowserMode by remember { mutableStateOf(MediaBrowserMode.MAIN_MEDIA) }
                    if (currentBrowserMode != null) {
                        lastBrowserMode = currentBrowserMode
                    }
                    AnimatedVisibility(
                        visible = currentBrowserMode != null,
                        enter = slideInVertically(tween(220)) { it / 10 } + fadeIn(tween(180)),
                        exit = slideOutVertically(tween(170)) { it / 10 } + fadeOut(tween(150)),
                    ) {
                        val mode = lastBrowserMode
                        EditorMediaBrowser(
                            mode = mode,
                            loaded = uiState,
                            pinnedTreeUris = pinnedFolderUris,
                            onAddDeviceFolder = { addFolderLauncher.launch(null) },
                            onRemoveDeviceFolder = { treeUri ->
                                MediaFolderStore.removeTreeUri(context, treeUri)
                                pinnedFolderUris = MediaFolderStore.loadTreeUris(context)
                            },
                            onOpenSystemPicker = {
                                activeMediaBrowserMode = null
                                when (mode) {
                                    MediaBrowserMode.MAIN_MEDIA -> {
                                        pickVideoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    }
                                    MediaBrowserMode.LAYER_MEDIA -> {
                                        pickOverlayLauncher.launch(arrayOf("video/*", "image/*", "image/gif"))
                                    }
                                    MediaBrowserMode.AUDIO -> {
                                        pickAudioLauncher.launch(
                                            arrayOf(
                                                "audio/*",
                                                "audio/wav",
                                                "audio/x-wav",
                                                "audio/wave",
                                                "audio/vnd.wave",
                                                "application/ogg",
                                                "application/x-ogg",
                                            ),
                                        )
                                    }
                                }
                            },
                            onPickDeviceMedia = { uriString ->
                                when (mode) {
                                    MediaBrowserMode.MAIN_MEDIA -> dispatchEvent(EditorEvent.VideosPicked(listOf(uriString)))
                                    MediaBrowserMode.LAYER_MEDIA -> dispatchEvent(EditorEvent.OverlayPicked(uriString))
                                    MediaBrowserMode.AUDIO -> dispatchEvent(EditorEvent.AudioPicked(uriString))
                                }
                            },
                            onEvent = dispatchEvent,
                            onDismiss = { activeMediaBrowserMode = null },
                        )
                    }
                }
            }
        }
    }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun handleLocalTransport(engine: StudioPlaybackEngine, event: EditorEvent): Boolean {
    if (event is EditorEvent.TogglePlayPause) {
        engine.togglePlayPause()
        return true
    }
    if (event is EditorEvent.SeekTimeline) {
        engine.seekTo(event.timelineMs, event.isScrubbing)
        return true
    }
    if (event is EditorEvent.StepFrames) {
        engine.stepFrames(event.frames)
        return true
    }
    if (event is EditorEvent.JumpToStart) {
        engine.jumpToStart()
        return true
    }
    if (event is EditorEvent.JumpToEnd) {
        engine.jumpToEnd()
        return true
    }
    if (event is EditorEvent.ToggleMasterMute) {
        engine.setMasterMuted(!engine.masterMuted.value)
        return true
    }
    if (event is EditorEvent.ClearPlaybackDiagnostic) {
        engine.clearDiagnostic()
        return true
    }
    return false
}

@Composable
private fun TimelineResizeHandle(
    onDragDeltaPx: (Float) -> Unit,
    onStepFraction: (Float) -> Unit,
) {
    val currentOnDragDeltaPx by rememberUpdatedState(onDragDeltaPx)
    val currentOnStepFraction by rememberUpdatedState(onStepFraction)
    val resizeCd = stringResource(R.string.cd_timeline_resize_handle)
    val expandTimelineLabel = stringResource(R.string.cd_timeline_expand_action)
    val expandPreviewLabel = stringResource(R.string.cd_preview_expand_action)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = resizeCd
                customActions = listOf(
                    CustomAccessibilityAction(expandTimelineLabel) {
                        currentOnStepFraction(0.08f)
                        true
                    },
                    CustomAccessibilityAction(expandPreviewLabel) {
                        currentOnStepFraction(-0.08f)
                        true
                    },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    currentOnDragDeltaPx(dragAmount)
                }
            },
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outline),
            )
        }
    }
}

@Composable
private fun EditorFallbackMessage(
    title: String,
    onNavigateBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onNavigateBack) {
            Text(stringResource(R.string.editor_back_to_projects))
        }
    }
}

private fun editorErrorLabel(error: EditorError): String = when (error) {
    EditorError.IMPORT_FAILED -> "Could not import media file."
    EditorError.IMPORT_NOT_A_VIDEO -> "Selected file is not a valid video."
    EditorError.IMPORT_NOT_AUDIO -> "Selected file is not a valid audio clip."
    EditorError.IMPORT_NOT_IMAGE -> "Selected file is not a supported overlay."
    EditorError.IMPORT_NO_SPACE -> "Not enough free storage to import media."
    EditorError.SAVE_FAILED -> "Could not save project changes."
    EditorError.EXPORT_FAILED -> "Export failed. Try lowering resolution or codec."
    EditorError.EXPORT_UNSUPPORTED -> "Export settings unsupported on this device."
    EditorError.EXPORT_NO_SPACE -> "Not enough free storage to export video."
    EditorError.EXPORT_SAVE_FAILED -> "Could not save exported video to gallery."
    EditorError.EXPORT_NOTHING -> "Add at least one video or image clip before exporting."
    EditorError.CAPTIONS_FAILED -> "No captions generated. Download a model in Settings or paste lyrics to align."
    EditorError.CAPTIONS_NON_ENGLISH_DRIFT -> "Omnilingual drifted to non-English on this song. Download Parakeet EN in Settings or paste the lyrics to sync."
    EditorError.FREEZE_FRAME_FAILED -> "Could not extract freeze frame."
    EditorError.EXTRACT_AUDIO_FAILED -> "Could not extract audio from this clip."
    EditorError.BEATS_DETECT_FAILED -> "No clear beats detected in audio."
    EditorError.SNAPSHOT_FAILED -> "Could not save frame snapshot."
    EditorError.CUSTOM_FONT_FAILED -> "Could not import font. Select a valid .ttf or .otf file under 20 MB."
    EditorError.TEMPLATE_SAVE_FAILED -> "Could not save project as a template."
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SaveProjectAsTemplateDialog(
    initialName: String,
    canExportPack: Boolean,
    onConfirm: (
        name: String,
        description: String,
        replaceableOverlayMedia: Boolean,
        replaceableAudio: Boolean,
        exportPackAfterSave: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var nameDraft by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var descriptionDraft by rememberSaveable { mutableStateOf("") }
    var replaceOverlays by rememberSaveable { mutableStateOf(false) }
    var replaceAudio by rememberSaveable { mutableStateOf(false) }
    var exportPack by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as Template") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Video clips become replaceable slots while text, news overlays, and caption styles stay reusable. Use {{variable}} in text or news overlays for editable fields.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Template name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = descriptionDraft,
                    onValueChange = { descriptionDraft = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = replaceOverlays,
                        onClick = { replaceOverlays = !replaceOverlays },
                        label = { Text("Replace Overlays") },
                    )
                    FilterChip(
                        selected = replaceAudio,
                        onClick = { replaceAudio = !replaceAudio },
                        label = { Text("Replace Audio") },
                    )
                    if (canExportPack) {
                        FilterChip(
                            selected = exportPack,
                            onClick = { exportPack = !exportPack },
                            label = { Text("Export .pmptemplate.zip") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        nameDraft,
                        descriptionDraft,
                        replaceOverlays,
                        replaceAudio,
                        canExportPack && exportPack,
                    )
                },
                enabled = nameDraft.isNotBlank(),
            ) {
                Text(if (canExportPack && exportPack) "Save & Export" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun persistReadPermission(context: Context, uri: Uri): Boolean {
    if (!uri.scheme.equals("content", ignoreCase = true)) return true

    val resolver = context.contentResolver
    val alreadyPersisted = resolver.persistedUriPermissions.any {
        it.uri == uri && it.isReadPermission
    }
    if (alreadyPersisted) return true

    return runCatching {
        resolver.takePersistableUriPermission(
            uri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
    }.isSuccess
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

/**
 * Captures the exact on-screen preview rectangle (video, GL filters, FX, shapes, overlays, text,
 * captions, news) using Android `PixelCopy` (API 26+) into a temporary cache PNG file.
 */
private suspend fun capturePreviewRectToPng(
    activity: Activity,
    rect: android.graphics.Rect,
    cacheDir: java.io.File,
): String? {
    val window = activity.window ?: return null
    val decor = window.decorView
    val safeLeft = rect.left.coerceIn(0, (decor.width - 1).coerceAtLeast(0))
    val safeTop = rect.top.coerceIn(0, (decor.height - 1).coerceAtLeast(0))
    val safeRight = rect.right.coerceIn(safeLeft + 1, decor.width.coerceAtLeast(safeLeft + 1))
    val safeBottom = rect.bottom.coerceIn(safeTop + 1, decor.height.coerceAtLeast(safeTop + 1))
    val w = (safeRight - safeLeft).coerceAtLeast(2)
    val h = (safeBottom - safeTop).coerceAtLeast(2)
    val clampedRect = android.graphics.Rect(safeLeft, safeTop, safeRight, safeBottom)
    val bitmap = try {
        android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    } catch (_: OutOfMemoryError) {
        return null
    }
    return try {
        val resultCode = kotlinx.coroutines.suspendCancellableCoroutine<Int> { cont ->
            try {
                android.view.PixelCopy.request(
                    window,
                    clampedRect,
                    bitmap,
                    { code ->
                        if (cont.isActive) cont.resumeWith(Result.success(code))
                    },
                    android.os.Handler(android.os.Looper.getMainLooper()),
                )
            } catch (_: Throwable) {
                if (cont.isActive) cont.resumeWith(Result.success(android.view.PixelCopy.ERROR_UNKNOWN))
            }
        }
        if (resultCode != android.view.PixelCopy.SUCCESS) {
            return null
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val outFile = java.io.File(cacheDir, "screen_cap_${System.currentTimeMillis()}.png")
            outFile.outputStream().use { out ->
                if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)) {
                    outFile.delete()
                    return@withContext null
                }
                out.flush()
                out.fd.sync()
            }
            outFile.absolutePath
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        null
    } finally {
        if (!bitmap.isRecycled) bitmap.recycle()
    }
}

private const val MAX_CAPTION_IMPORT_BYTES = 2 * 1024 * 1024

private fun readBoundedUtf8Text(
    input: InputStream,
    maxBytes: Int = MAX_CAPTION_IMPORT_BYTES,
): String? {
    val buffer = ByteArray(8 * 1024)
    val output = ByteArrayOutputStream()
    var totalRead = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue
        totalRead += read
        if (totalRead > maxBytes) return null
        output.write(buffer, 0, read)
    }
    return String(output.toByteArray(), Charsets.UTF_8)
}

package com.projectmediapro.app.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.projectmediapro.app.R
import com.projectmediapro.app.data.project.ProjectRepository
import com.projectmediapro.core.model.CanvasAspect
import com.projectmediapro.core.model.CanvasBackground
import com.projectmediapro.core.model.ExportFrameRate
import com.projectmediapro.core.model.ExportQuality
import com.projectmediapro.core.model.Project
import com.projectmediapro.core.model.TimeFormat
import com.projectmediapro.core.model.TimelineSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface HomeEffect {
    data class OpenProject(val projectId: String) : HomeEffect
}

sealed interface HomeEvent {
    data class CreateProject(
        val title: String,
        val canvasAspect: CanvasAspect = CanvasAspect.RATIO_16_9,
        val customAspectWidth: Int = 16,
        val customAspectHeight: Int = 9,
        val exportQuality: ExportQuality = ExportQuality.FULL_HD_1080P,
        val exportFrameRate: ExportFrameRate = ExportFrameRate.FPS_30,
        val canvasBackground: CanvasBackground = CanvasBackground.BLACK,
    ) : HomeEvent
    data class RenameProject(val projectId: String, val newTitle: String) : HomeEvent
    data class DuplicateProject(val projectId: String) : HomeEvent
    data class DeleteProject(val projectId: String) : HomeEvent
    data object DismissError : HomeEvent
}

data class HomeUiState(
    val projects: List<Project> = emptyList(),
    val unsupportedSchemaCount: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

class HomeViewModel(
    private val projectRepository: ProjectRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _effects = Channel<HomeEffect>(Channel.BUFFERED)
    val effects: Flow<HomeEffect> = _effects.receiveAsFlow()

    private var refreshJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            refreshInternal()
        }
    }

    private suspend fun refreshInternal() {
        try {
            val (list, unsupportedCount) = withContext(ioDispatcher) {
                val projects = projectRepository.listProjects().sortedByDescending { it.updatedAt }
                val unsupported = projectRepository.listUnsupportedSchemaVersions().size
                projects to unsupported
            }
            _uiState.update {
                it.copy(
                    projects = list,
                    unsupportedSchemaCount = unsupportedCount,
                    isLoading = false,
                    errorMessage = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (ignored: Exception) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Could not load projects.") }
        }
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.CreateProject -> createProject(event)
            is HomeEvent.RenameProject -> renameProject(event.projectId, event.newTitle)
            is HomeEvent.DuplicateProject -> duplicateProject(event.projectId)
            is HomeEvent.DeleteProject -> deleteProject(event.projectId)
            HomeEvent.DismissError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun createProject(event: HomeEvent.CreateProject) {
        viewModelScope.launch {
            val title = event.title.trim().ifBlank { "Untitled Edit" }
            try {
                val created = withContext(ioDispatcher) {
                    val base = projectRepository.createProject(title)
                    val configured = base.copy(
                        canvasAspect = event.canvasAspect,
                        customAspectWidth = event.customAspectWidth.coerceIn(1, 64),
                        customAspectHeight = event.customAspectHeight.coerceIn(1, 64),
                        exportQuality = event.exportQuality,
                        exportFrameRate = event.exportFrameRate,
                        canvasBackground = event.canvasBackground,
                    )
                    if (configured != base) {
                        projectRepository.saveProject(configured)
                    }
                    configured
                }
                refreshInternal()
                _effects.send(HomeEffect.OpenProject(created.id))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                _uiState.update { it.copy(errorMessage = "Could not create project.") }
            }
        }
    }

    private fun renameProject(projectId: String, rawTitle: String) {
        val clean = rawTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            try {
                val renamed = withContext(ioDispatcher) {
                    projectRepository.renameProject(projectId, clean)
                }
                if (renamed == null) {
                    _uiState.update { it.copy(errorMessage = "Project no longer exists.") }
                }
                refreshInternal()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                _uiState.update { it.copy(errorMessage = "Could not rename project.") }
            }
        }
    }

    private fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            try {
                val duplicated = withContext(ioDispatcher) {
                    projectRepository.duplicateProject(projectId)
                }
                if (duplicated == null) {
                    _uiState.update { it.copy(errorMessage = "Could not duplicate project.") }
                }
                refreshInternal()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                _uiState.update { it.copy(errorMessage = "Could not duplicate project.") }
            }
        }
    }

    private fun deleteProject(projectId: String) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    projectRepository.deleteProject(projectId)
                }
                refreshInternal()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                refreshInternal()
                _uiState.update { it.copy(errorMessage = "Could not delete project.") }
            }
        }
    }

    override fun onCleared() {
        refreshJob?.cancel()
        _effects.close()
        super.onCleared()
    }

    companion object {
        fun provideFactory(
            projectRepository: ProjectRepository,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(
                    projectRepository = projectRepository,
                    ioDispatcher = ioDispatcher,
                ) as T
        }
    }
}

private val HomeBg = Color(0xFF07070A)
private val HomeSurface = Color(0xFF111117)
private val HomeSurfaceAlt = Color(0xFF171721)
private val HomeBorder = Color(0xFF232330)
private val HomeViolet = Color(0xFF8B6BFF)
private val HomeVioletGlow = Color(0xFF5B3FA8)
private val HomeTextPrimary = Color(0xFFF6F6FA)
private val HomeTextMuted = Color(0xFF8E8E9E)

private object HomeThumbCache {
    private val cache = LruCache<String, ImageBitmap>(48)
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bmp: ImageBitmap) {
        cache.put(key, bmp)
    }
}

private fun loadFloraLogoFromAssets(context: Context): ImageBitmap? = runCatching {
    val am = context.assets
    val candidates = mutableListOf("brand/flora.png", "flora.png")
    runCatching {
        am.list("")?.forEach { entry ->
            if (!entry.contains('.')) {
                val sub = am.list(entry).orEmpty()
                if (sub.any { it.equals("flora.png", ignoreCase = true) }) {
                    val exact = sub.first { it.equals("flora.png", ignoreCase = true) }
                    candidates.add("$entry/$exact")
                }
            }
        }
    }
    for (path in candidates.distinct()) {
        val decoded = runCatching {
            am.open(path).use { stream -> BitmapFactory.decodeStream(stream)?.asImageBitmap() }
        }.getOrNull()
        if (decoded != null) return@runCatching decoded
    }
    null
}.getOrNull()

private fun estimateProjectSizeLabel(project: Project): String {
    var totalBytes = 0L
    val seen = HashSet<String>()
    for (track in project.tracks) {
        for (clip in track.clips) {
            val uri = clip.mediaUri
            if (uri.isBlank() || uri.startsWith("flora://") || !seen.add(uri)) continue
            if (!uri.startsWith("content://")) {
                val f = File(uri)
                if (f.isFile) totalBytes += f.length()
            }
        }
    }
    if (totalBytes <= 0L) return "0 MB"
    val mb = totalBytes / (1024.0 * 1024.0)
    return if (mb < 1.0) "<1 MB" else "${mb.toInt()} MB"
}

private fun formatProjectDateShort(updatedAtMs: Long): String {
    if (updatedAtMs <= 0L) return "Today"
    return if (DateUtils.isToday(updatedAtMs)) {
        "Today"
    } else {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(updatedAtMs))
    }
}

private fun loadProjectCoverThumb(context: Context, project: Project): ImageBitmap? {
    val firstRef = project.tracks
        .asSequence()
        .flatMap { it.clips.asSequence() }
        .firstOrNull { !it.isFxLayer && it.mediaUri.isNotBlank() && !it.mediaUri.startsWith("flora://") }
        ?: return null
    val key = "${firstRef.mediaUri}|${firstRef.isStillImage}"
    val cachedThumb = HomeThumbCache.get(key)
    if (cachedThumb != null) return cachedThumb
    val raw: Bitmap? = runCatching {
        val ref = firstRef.mediaUri
        if (firstRef.isStillImage) {
            if (ref.startsWith("content://", ignoreCase = true)) {
                val uri = Uri.parse(ref)
                val opts = BitmapFactory.Options().apply { inSampleSize = 4; inPreferredConfig = Bitmap.Config.RGB_565 }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } else {
                val f = File(ref)
                if (f.isFile) {
                    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply {
                        inSampleSize = 4
                        inPreferredConfig = Bitmap.Config.RGB_565
                    })
                } else null
            }
        } else {
            val retriever = MediaMetadataRetriever()
            try {
                if (ref.startsWith("content://", ignoreCase = true)) {
                    retriever.setDataSource(context, Uri.parse(ref))
                } else {
                    retriever.setDataSource(ref)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 420, 240)
                } else {
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } finally {
                runCatching { retriever.release() }
            }
        }
    }.getOrNull()
    val img = raw?.asImageBitmap() ?: return null
    HomeThumbCache.put(key, img)
    return img
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeTab by rememberSaveable { mutableStateOf(0) } // 0 = Home, 1 = Projects
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val floraLogo = remember(context) { loadFloraLogoFromAssets(context) }

    val renameTarget = renameTargetId?.let { id -> uiState.projects.firstOrNull { it.id == id } }
    val deleteTarget = deleteTargetId?.let { id -> uiState.projects.firstOrNull { it.id == id } }

    val filteredProjects = remember(uiState.projects, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) uiState.projects
        else uiState.projects.filter { it.title.contains(q, ignoreCase = true) }
    }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage
        if (msg != null) {
            try {
                snackbarHostState.showSnackbar(msg)
            } finally {
                onEvent(HomeEvent.DismissError)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HomeBg),
    ) {
        // Subtle ambient purple-violet studio waves matching the reference mockup
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(HomeVioletGlow.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.42f, size.height * 0.08f),
                    radius = size.width * 0.78f,
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.42f, size.height * 0.08f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(HomeVioletGlow.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.86f),
                    radius = size.width * 0.62f,
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.85f, size.height * 0.86f),
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top-left brand mark: assets/brand/flora.png (with graceful fallback)
                        if (floraLogo != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Image(
                                    bitmap = floraLogo,
                                    contentDescription = stringResource(R.string.app_name),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.height(26.dp),
                                )
                                Text(
                                    text = "S T U D I O",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = HomeTextMuted,
                                    letterSpacing = 2.6.sp,
                                )
                            }
                        } else {
                            Column {
                                Text(
                                    text = "Flora.",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = HomeTextPrimary,
                                    letterSpacing = (-0.5).sp,
                                )
                                Text(
                                    text = "S T U D I O",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = HomeTextMuted,
                                    letterSpacing = 2.4.sp,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeTopIconButton(
                                icon = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search projects",
                                onClick = {
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                },
                            )
                            HomeTopIconButton(
                                icon = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.cd_open_settings),
                                onClick = onOpenSettings,
                            )
                        }
                    }

                    if (showSearchBar) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search projects...", color = HomeTextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            floatingActionButton = {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF281D42), Color(0xFF141122)),
                            ),
                        )
                        .border(1.25.dp, HomeViolet.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button, onClick = { showCreateDialog = true }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.home_new_project),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            bottomBar = {
                HomeBottomNavBar(
                    activeTab = activeTab,
                    onSelectHome = { activeTab = 0 },
                    onSelectProjects = { activeTab = 1 },
                    onOpenExplore = onOpenTemplates,
                    onOpenSettings = onOpenSettings,
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (!uiState.isLoading && uiState.unsupportedSchemaCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = HomeSurfaceAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.home_unsupported_schema_banner,
                                uiState.unsupportedSchemaCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = HomeTextMuted,
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = HomeViolet,
                        )
                    } else if (filteredProjects.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = HomeViolet,
                                modifier = Modifier.size(54.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) "No matching projects" else stringResource(R.string.home_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = HomeTextPrimary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) "Try a different project name." else stringResource(R.string.home_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = HomeTextMuted,
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { showCreateDialog = true }) {
                                    Text(stringResource(R.string.home_empty_create_cta))
                                }
                                TextButton(onClick = onOpenTemplates) {
                                    Text(stringResource(R.string.home_empty_templates_cta), color = HomeViolet)
                                }
                            }
                        }
                    } else {
                        val recentProject = filteredProjects.first()
                        val gridProjects = if (activeTab == 0 && filteredProjects.size > 1) {
                            filteredProjects.drop(1)
                        } else {
                            filteredProjects
                        }
                        val gridRows = remember(gridProjects) { gridProjects.chunked(2) }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (activeTab == 0) {
                                // Section 1: Recent project featured card
                                item(key = "recent_header") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Recent project",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = HomeTextPrimary,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp)
                                                .height(1.dp)
                                                .background(HomeBorder),
                                        )
                                        Text(
                                            text = String.format(Locale.US, "01 / %02d", filteredProjects.size.coerceAtMost(99)),
                                            fontSize = 12.sp,
                                            color = HomeTextMuted,
                                        )
                                    }
                                }

                                item(key = "recent_card_${recentProject.id}") {
                                    RecentFeaturedProjectCard(
                                        project = recentProject,
                                        onClick = { onOpenProject(recentProject.id) },
                                        onRename = { renameTargetId = recentProject.id },
                                        onDuplicate = { onEvent(HomeEvent.DuplicateProject(recentProject.id)) },
                                        onDelete = { deleteTargetId = recentProject.id },
                                    )
                                }
                            }

                            // Section 2: Projects header
                            item(key = "projects_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = if (activeTab == 0) 4.dp else 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Projects",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HomeTextPrimary,
                                    )
                                    if (activeTab == 0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { activeTab = 1 }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "View all",
                                                fontSize = 13.sp,
                                                color = HomeTextMuted,
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = null,
                                                tint = HomeTextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // 2-column grid rows
                            items(
                                items = gridRows,
                                key = { row -> row.joinToString("_") { it.id } },
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    for (project in rowItems) {
                                        ProjectGridCard(
                                            project = project,
                                            onClick = { onOpenProject(project.id) },
                                            onRename = { renameTargetId = project.id },
                                            onDuplicate = { onEvent(HomeEvent.DuplicateProject(project.id)) },
                                            onDelete = { deleteTargetId = project.id },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var draftTitle by rememberSaveable { mutableStateOf("") }
        var draftAspect by rememberSaveable { mutableStateOf(CanvasAspect.RATIO_16_9) }
        var draftCustomW by rememberSaveable { mutableStateOf("16") }
        var draftCustomH by rememberSaveable { mutableStateOf("9") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(min = 300.dp),
            title = { Text(stringResource(R.string.home_new_project)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text(stringResource(R.string.home_project_title_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (item in CanvasAspect.entries) {
                            FilterChip(
                                selected = draftAspect == item,
                                onClick = { draftAspect = item },
                                label = { Text(item.displayLabel) },
                            )
                        }
                    }
                    if (draftAspect == CanvasAspect.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = draftCustomW,
                                onValueChange = { draftCustomW = it.filter(Char::isDigit).take(2) },
                                label = { Text("Ratio W") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = draftCustomH,
                                onValueChange = { draftCustomH = it.filter(Char::isDigit).take(2) },
                                label = { Text("Ratio H") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateDialog = false
                        val w = draftCustomW.toIntOrNull()?.coerceIn(1, 64) ?: 16
                        val h = draftCustomH.toIntOrNull()?.coerceIn(1, 64) ?: 9
                        onEvent(
                            HomeEvent.CreateProject(
                                title = draftTitle,
                                canvasAspect = draftAspect,
                                customAspectWidth = w,
                                customAspectHeight = h,
                            ),
                        )
                    },
                ) {
                    Text(stringResource(R.string.home_create_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.home_cancel))
                }
            },
        )
    }

    if (renameTarget != null) {
        var nextTitle by rememberSaveable(renameTarget.id) { mutableStateOf(renameTarget.title) }
        AlertDialog(
            onDismissRequest = { renameTargetId = null },
            title = { Text(stringResource(R.string.home_rename_title)) },
            text = {
                OutlinedTextField(
                    value = nextTitle,
                    onValueChange = { nextTitle = it },
                    label = { Text(stringResource(R.string.home_project_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = nextTitle.isNotBlank(),
                    onClick = {
                        onEvent(HomeEvent.RenameProject(renameTarget.id, nextTitle))
                        renameTargetId = null
                    },
                ) {
                    Text(stringResource(R.string.home_rename_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetId = null }) {
                    Text(stringResource(R.string.home_cancel))
                }
            },
        )
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTargetId = null },
            title = { Text(stringResource(R.string.home_delete_title)) },
            text = { Text(stringResource(R.string.home_delete_message, deleteTarget.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(HomeEvent.DeleteProject(deleteTarget.id))
                        deleteTargetId = null
                    },
                ) {
                    Text(stringResource(R.string.home_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetId = null }) {
                    Text(stringResource(R.string.home_cancel))
                }
            },
        )
    }
}


@Composable
private fun HomeTopIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(HomeSurface)
            .border(1.dp, HomeBorder, RoundedCornerShape(11.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = HomeTextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun RecentFeaturedProjectCard(
    project: Project,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, key1 = project.id, key2 = project.updatedAt) {
        value = withContext(Dispatchers.IO) { loadProjectCoverThumb(context, project) }
    }
    val durMs = TimelineSanitizer.latestClipEndMs(project.tracks).coerceAtLeast(project.durationMs)
    val sizeLabel = remember(project) { estimateProjectSizeLabel(project) }
    val dateLabel = remember(project.updatedAt) { formatProjectDateShort(project.updatedAt) }
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9.2f)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF211A3A), Color(0xFF101018), Color(0xFF0A0A10)),
                ),
            )
            .border(1.25.dp, HomeViolet.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        val coverBmp = thumb
        if (coverBmp != null) {
            Image(
                bitmap = coverBmp,
                contentDescription = project.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Dark cinematic gradient scrim for crisp legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x331B1233),
                            Color(0x1A000000),
                            Color(0xD907070B),
                        ),
                    ),
                ),
        )

        // Center circular Play badge
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(54.dp)
                .clip(CircleShape)
                .background(Color(0x99161622))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }

        // Bottom info + 3-dots menu
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = HomeTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HomeMetaChip(Icons.Rounded.Schedule, TimeFormat.standard(durMs))
                    Text("|", color = HomeBorder, fontSize = 11.sp)
                    HomeMetaChip(Icons.Rounded.Storage, sizeLabel)
                    Text("|", color = HomeBorder, fontSize = 11.sp)
                    HomeMetaChip(Icons.Rounded.CalendarToday, dateLabel)
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0x9912121A))
                        .border(1.dp, HomeBorder, CircleShape)
                        .clickable { menuExpanded = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Project options",
                        tint = HomeTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                ProjectOverflowMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onRename = { menuExpanded = false; onRename() },
                    onDuplicate = { menuExpanded = false; onDuplicate() },
                    onDelete = { menuExpanded = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun HomeMetaChip(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = HomeTextMuted,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = text,
            fontSize = 11.sp,
            color = HomeTextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProjectGridCard(
    project: Project,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, key1 = project.id, key2 = project.updatedAt) {
        value = withContext(Dispatchers.IO) { loadProjectCoverThumb(context, project) }
    }
    val durMs = TimelineSanitizer.latestClipEndMs(project.tracks).coerceAtLeast(project.durationMs)
    val sizeLabel = remember(project) { estimateProjectSizeLabel(project) }
    val dateLabel = remember(project.updatedAt) { formatProjectDateShort(project.updatedAt) }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(HomeSurface)
            .border(1.dp, HomeBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF1F1836), Color(0xFF11111A)),
                    ),
                ),
        ) {
            val cardBmp = thumb
            if (cardBmp != null) {
                Image(
                    bitmap = cardBmp,
                    contentDescription = project.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0x9907070B)),
                        ),
                    ),
            )
            // Duration badge bottom-left
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB309090F))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = TimeFormat.standard(durMs),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HomeTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$dateLabel · $sizeLabel",
                    fontSize = 10.5.sp,
                    color = HomeTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Project options",
                        tint = HomeTextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                ProjectOverflowMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onRename = { menuExpanded = false; onRename() },
                    onDuplicate = { menuExpanded = false; onDuplicate() },
                    onDelete = { menuExpanded = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun ProjectOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            onClick = onRename,
        )
        DropdownMenuItem(
            text = { Text("Duplicate") },
            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
            onClick = onDuplicate,
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            onClick = onDelete,
        )
    }
}

@Composable
private fun HomeBottomNavBar(
    activeTab: Int,
    onSelectHome: () -> Unit,
    onSelectProjects: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A0A0F))
            .border(width = 0.5.dp, color = HomeBorder)
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeBottomTabItem(
            label = "Home",
            icon = Icons.Rounded.Home,
            selected = activeTab == 0,
            onClick = onSelectHome,
            modifier = Modifier.weight(1f),
        )
        HomeBottomTabItem(
            label = "Projects",
            icon = Icons.Rounded.FolderCopy,
            selected = activeTab == 1,
            onClick = onSelectProjects,
            modifier = Modifier.weight(1f),
        )
        HomeBottomTabItem(
            label = "Explore",
            icon = Icons.Rounded.AutoAwesome,
            selected = false,
            onClick = onOpenExplore,
            modifier = Modifier.weight(1f),
        )
        HomeBottomTabItem(
            label = "Settings",
            icon = Icons.Rounded.Settings,
            selected = false,
            onClick = onOpenSettings,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HomeBottomTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(if (selected) HomeViolet else Color.Transparent),
        )
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else HomeTextMuted,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else HomeTextMuted,
            maxLines = 1,
        )
    }
}

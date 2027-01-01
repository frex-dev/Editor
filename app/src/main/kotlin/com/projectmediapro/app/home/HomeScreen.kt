package com.projectmediapro.app.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import com.projectmediapro.core.designsystem.theme.MediaProTimecodeStyle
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
        val exportQuality: ExportQuality = ExportQuality.HD_720P,
        val exportFrameRate: ExportFrameRate = ExportFrameRate.FPS_60,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }

    val renameTarget = renameTargetId?.let { id -> uiState.projects.firstOrNull { it.id == id } }
    val deleteTarget = deleteTargetId?.let { id -> uiState.projects.firstOrNull { it.id == id } }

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

    val obsidianBg = Color(0xFF050608)
    val studioSurface = Color(0xFF0D1017)
    val studioBorder = Color(0xFF1E2430)
    val floraEmerald = Color(0xFF10B981)
    val floraCyan = Color(0xFF38BDF8)

    Scaffold(
        containerColor = obsidianBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = obsidianBg,
                    titleContentColor = Color.White,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(floraEmerald, floraCyan),
                                    ),
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF04100C),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "FLORA STUDIO",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp,
                                    color = Color.White,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(floraEmerald.copy(alpha = 0.16f))
                                        .border(0.8.dp, floraEmerald.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = "PRO",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                        color = Color(0xFF34D399),
                                    )
                                }
                            }
                            Text(
                                text = "60 FPS Offline Video Suite",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenTemplates) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(studioSurface)
                                .border(1.dp, studioBorder, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DashboardCustomize,
                                contentDescription = stringResource(R.string.cd_open_templates),
                                tint = Color(0xFFE2E8F0),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(studioSurface)
                                .border(1.dp, studioBorder, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.cd_open_settings),
                                tint = Color(0xFFE2E8F0),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.home_new_project),
                        fontWeight = FontWeight.Bold,
                    )
                },
                containerColor = floraEmerald,
                contentColor = Color(0xFF04100C),
                shape = RoundedCornerShape(16.dp),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(obsidianBg)
                .padding(innerPadding),
        ) {
            if (!uiState.isLoading && uiState.unsupportedSchemaCount > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF171C26),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(1.dp, studioBorder, RoundedCornerShape(12.dp)),
                ) {
                    Text(
                        text = stringResource(
                            R.string.home_unsupported_schema_banner,
                            uiState.unsupportedSchemaCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1),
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
                        color = floraEmerald,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Hero Flora Studio Creation Card + Quick-Start Aspect Presets
                        item(key = "flora_studio_hero") {
                            FloraStudioHeroCard(
                                projectCount = uiState.projects.size,
                                onCreateCustom = { showCreateDialog = true },
                                onOpenTemplates = onOpenTemplates,
                                onQuickStartAspect = { label, aspect ->
                                    onEvent(
                                        HomeEvent.CreateProject(
                                            title = "$label Edit",
                                            canvasAspect = aspect,
                                            exportQuality = ExportQuality.HD_720P,
                                            exportFrameRate = ExportFrameRate.FPS_60,
                                        ),
                                    )
                                },
                            )
                        }

                        if (uiState.projects.isEmpty()) {
                            item(key = "flora_empty_state") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(studioSurface)
                                        .border(1.dp, studioBorder, RoundedCornerShape(18.dp))
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(floraEmerald.copy(alpha = 0.14f))
                                                .border(1.dp, floraEmerald.copy(alpha = 0.4f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Movie,
                                                contentDescription = null,
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(26.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = stringResource(R.string.home_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(R.string.home_empty_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF94A3B8),
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { showCreateDialog = true },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = floraEmerald,
                                                    contentColor = Color(0xFF04100C),
                                                ),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.home_empty_create_cta),
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            TextButton(onClick = onOpenTemplates) {
                                                Text(
                                                    text = stringResource(R.string.home_empty_templates_cta),
                                                    color = floraCyan,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            item(key = "flora_recent_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "RECENT PROJECTS",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = Color(0xFF94A3B8),
                                    )
                                    Text(
                                        text = "${uiState.projects.size} saved",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF64748B),
                                    )
                                }
                            }
                            items(items = uiState.projects, key = { it.id }) { project ->
                                ProjectListCard(
                                    project = project,
                                    onClick = { onOpenProject(project.id) },
                                    onRename = { renameTargetId = project.id },
                                    onDuplicate = { onEvent(HomeEvent.DuplicateProject(project.id)) },
                                    onDelete = { deleteTargetId = project.id },
                                )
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
private fun FloraStudioHeroCard(
    projectCount: Int,
    onCreateCustom: () -> Unit,
    onOpenTemplates: () -> Unit,
    onQuickStartAspect: (label: String, aspect: CanvasAspect) -> Unit,
) {
    val quickPresets = remember {
        listOf(
            Triple("16:9", "YouTube", CanvasAspect.RATIO_16_9),
            Triple("9:16", "Reels", CanvasAspect.RATIO_9_16),
            Triple("1:1", "Square", CanvasAspect.RATIO_1_1),
            Triple("4:5", "Portrait", CanvasAspect.RATIO_4_5),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0E1A18),
                        Color(0xFF0B111A),
                        Color(0xFF0D0F18),
                    ),
                ),
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF10B981).copy(alpha = 0.65f),
                        Color(0xFF38BDF8).copy(alpha = 0.35f),
                        Color(0xFF1E293B),
                    ),
                ),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Create Something Bold",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "720p · 60 FPS · Live GL FX · Multi-track",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF131B26))
                        .border(1.dp, Color(0xFF243042), RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onOpenTemplates)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DashboardCustomize,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Templates",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE2E8F0),
                        )
                    }
                }
            }

            // Primary studio launch CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF10B981),
                                Color(0xFF06B6D4),
                            ),
                        ),
                    )
                    .clickable(role = Role.Button, onClick = onCreateCustom)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color(0xFF04100C),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Start New Project",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF04100C),
                        )
                    }
                    Text(
                        text = if (projectCount == 0) "Studio Ready" else "$projectCount Projects",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF04100C).copy(alpha = 0.78f),
                    )
                }
            }

            // Quick-start aspect ratio chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "QUICK START FORMAT",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = Color(0xFF64748B),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items = quickPresets, key = { it.first }) { (ratio, tag, aspect) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF111622))
                                .border(1.dp, Color(0xFF222B3B), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { onQuickStartAspect(tag, aspect) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = ratio,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF34D399),
                                )
                                Text(
                                    text = tag,
                                    fontSize = 11.sp,
                                    color = Color(0xFFCBD5E1),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectListCard(
    project: Project,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val durMs = TimelineSanitizer.latestClipEndMs(project.tracks).coerceAtLeast(project.durationMs)
    val clipsCount = project.tracks.sumOf { it.clips.size }
    val clipsLabel = when (clipsCount) {
        0 -> stringResource(R.string.home_project_clip_count_zero)
        1 -> stringResource(R.string.home_project_clip_count_one)
        else -> stringResource(R.string.home_project_clip_count_many, clipsCount)
    }
    val fpsTag = when (project.exportFrameRate) {
        ExportFrameRate.FPS_30 -> "30 FPS"
        ExportFrameRate.FPS_60, ExportFrameRate.AUTO -> "60 FPS"
        ExportFrameRate.FPS_90 -> "90 FPS"
        ExportFrameRate.FPS_120 -> "120 FPS"
        ExportFrameRate.FPS_144 -> "144 FPS"
    }
    val openProjectLabel = stringResource(R.string.cd_open_project, project.title)
    Surface(
        color = Color(0xFF0D1017),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF1E2430), RoundedCornerShape(16.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = openProjectLabel,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF122320), Color(0xFF121928)),
                        ),
                    )
                    .border(1.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = TimeFormat.standard(durMs),
                            style = MediaProTimecodeStyle,
                            fontSize = 10.sp,
                            color = Color(0xFF34D399),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF171E2C))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${project.canvasAspect.displayLabel} · $fpsTag",
                            fontSize = 10.sp,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Text(
                        text = clipsLabel,
                        fontSize = 10.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.cd_rename_project),
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDuplicate, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.cd_duplicate_project),
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.cd_delete_project),
                    tint = Color(0xFFF87171),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

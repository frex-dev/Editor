package com.projectmediapro.app.editor

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectmediapro.core.model.MorphEasing
import com.projectmediapro.core.model.MorphMotionMode
import com.projectmediapro.core.model.MorphShapeConfig
import com.projectmediapro.core.model.MorphShapePreset
import com.projectmediapro.core.model.audioClips
import com.projectmediapro.core.model.overlayClips
import com.projectmediapro.core.model.videoClips
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Target track context for the in-app KineMaster-inspired 6x4 Media Browser.
 */
enum class MediaBrowserMode(val title: String, val badge: String) {
    MAIN_MEDIA("Media Browser", "MEDIA"),
    LAYER_MEDIA("Layer Media", "LAYER"),
    AUDIO("Music Browser", "MUSIC"),
}

/**
 * Pure, unit-testable representation of an item inside the built-in `Flora Assets` folder.
 */
sealed class FloraAssetItem(
    val id: String,
    val title: String,
) {
    /** Real transparent rectangular PNG image asset (supported on both main track and layers). */
    data object TransparentImage : FloraAssetItem(
        id = "flora_transparent_image",
        title = "Transparent",
    )

    /** Modifiable transparent rectangular shape layer (color, opacity, shape, and stroke editable). */
    data class EditableShape(
        val assetId: String,
        val label: String,
        val config: MorphShapeConfig,
        val isTransparentPreview: Boolean = false,
    ) : FloraAssetItem(
        id = assetId,
        title = label,
    )

    /** Solid-color rectangular image asset (used when inserting into the main video track). */
    data class SolidColorRect(
        val assetId: String,
        val label: String,
        val colorArgb: Long,
    ) : FloraAssetItem(
        id = assetId,
        title = label,
    )

    /** Shortcut opening the full Shape Studio editor. */
    data object CustomShape : FloraAssetItem(
        id = "flora_custom_shape",
        title = "Custom Shape",
    )
}

/**
 * Built-in first folder (`Flora Assets`) guaranteed to appear at index 0 in both `Media` and
 * `Layer → Media` browsers with zero runtime storage permissions.
 */
object FloraAssetsCatalog {
    const val FOLDER_ID = "__flora_assets__"
    const val FOLDER_NAME = "Flora Assets"
    const val PROJECT_MEDIA_FOLDER_ID = "__project_media__"
    const val PROJECT_MEDIA_FOLDER_NAME = "Project Media"
    const val ALL_AUDIO_FOLDER_ID = "__all_audio__"
    const val ALL_AUDIO_FOLDER_NAME = "All Music"
    const val PROJECT_AUDIO_FOLDER_NAME = "Project Audio"
    const val ADD_FOLDER_ID = "__add_folder__"

    const val GRID_COLUMNS = 6
    const val VISIBLE_ROWS = 4

    data class SwatchSpec(val slug: String, val name: String, val colorArgb: Long)

    val SOLID_COLOR_RECTANGLES: List<SwatchSpec> = listOf(
        SwatchSpec("black", "Black", 0xFF000000L),
        SwatchSpec("white", "White", 0xFFFFFFFFL),
        SwatchSpec("charcoal", "Charcoal", 0xFF111827L),
        SwatchSpec("slate", "Slate", 0xFF334155L),
        SwatchSpec("crimson", "Crimson", 0xFFDC2626L),
        SwatchSpec("rose", "Rose", 0xFFF472B6L),
        SwatchSpec("coral", "Coral", 0xFFFB7185L),
        SwatchSpec("orange", "Orange", 0xFFEA580CL),
        SwatchSpec("amber", "Amber", 0xFFFBBF24L),
        SwatchSpec("gold", "Gold", 0xFFFACC15L),
        SwatchSpec("lime", "Lime", 0xFF84CC16L),
        SwatchSpec("emerald", "Emerald", 0xFF34D399L),
        SwatchSpec("green", "Green", 0xFF16A34AL),
        SwatchSpec("teal", "Teal", 0xFF0D9488L),
        SwatchSpec("cyan", "Cyan", 0xFF38BDF8L),
        SwatchSpec("royal_blue", "Royal Blue", 0xFF2563EBL),
        SwatchSpec("indigo", "Indigo", 0xFF818CF8L),
        SwatchSpec("purple", "Purple", 0xFF9333EAL),
    )

    fun itemsFor(mode: MediaBrowserMode): List<FloraAssetItem> = buildList {
        add(FloraAssetItem.TransparentImage)
        if (mode == MediaBrowserMode.LAYER_MEDIA) {
            add(
                FloraAssetItem.EditableShape(
                    assetId = "flora_shape_transparent_rect",
                    label = "Clear Shape",
                    config = MorphShapeConfig(
                        startShape = MorphShapePreset.RECTANGLE,
                        endShape = MorphShapePreset.RECTANGLE,
                        motionMode = MorphMotionMode.STATIC,
                        easing = MorphEasing.LINEAR,
                        staticProgress = 0f,
                        spinDegreesPerSec = 0f,
                        fillColorArgb = 0xFFFFFFFFL,
                        gradientEndColorArgb = null,
                        strokeColorArgb = 0xFFFFFFFFL,
                        strokeWidthFraction = 0.025f,
                        shadowEnabled = false,
                        fillOpacity = 0f,
                    ).sanitized(),
                    isTransparentPreview = true,
                ),
            )
            for (swatch in SOLID_COLOR_RECTANGLES) {
                add(
                    FloraAssetItem.EditableShape(
                        assetId = "flora_shape_${swatch.slug}",
                        label = swatch.name,
                        config = MorphShapeConfig(
                            startShape = MorphShapePreset.RECTANGLE,
                            endShape = MorphShapePreset.RECTANGLE,
                            motionMode = MorphMotionMode.STATIC,
                            easing = MorphEasing.LINEAR,
                            staticProgress = 0f,
                            spinDegreesPerSec = 0f,
                            fillColorArgb = swatch.colorArgb,
                            gradientEndColorArgb = null,
                            strokeColorArgb = 0xFFFFFFFFL,
                            strokeWidthFraction = 0f,
                            shadowEnabled = false,
                            fillOpacity = 1f,
                        ).sanitized(),
                    ),
                )
            }
            add(FloraAssetItem.CustomShape)
        } else {
            for (swatch in SOLID_COLOR_RECTANGLES) {
                add(
                    FloraAssetItem.SolidColorRect(
                        assetId = "flora_rect_${swatch.slug}",
                        label = swatch.name,
                        colorArgb = swatch.colorArgb,
                    ),
                )
            }
            add(FloraAssetItem.CustomShape)
        }
    }

    /**
     * Pure helper guaranteeing `Flora Assets` is always folder #1 and `Project Media` is #2
     * when present, followed by user-pinned folders sorted by display name.
     */
    fun buildOrderedFolders(
        pinnedFolders: List<MediaFolderEntry>,
        projectMediaCount: Int,
        floraItemCount: Int,
    ): List<MediaFolderEntry> = buildList {
        add(
            MediaFolderEntry(
                id = FOLDER_ID,
                name = FOLDER_NAME,
                itemCount = floraItemCount,
                kind = MediaFolderKind.FLORA_ASSETS,
            ),
        )
        add(
            MediaFolderEntry(
                id = PROJECT_MEDIA_FOLDER_ID,
                name = PROJECT_MEDIA_FOLDER_NAME,
                itemCount = projectMediaCount,
                kind = MediaFolderKind.PROJECT_MEDIA,
            ),
        )
        addAll(pinnedFolders.sortedBy { it.name.lowercase(Locale.US) })
    }

    fun buildOrderedAudioFolders(
        deviceFolders: List<MediaFolderEntry>,
        projectAudioCount: Int,
        totalDeviceAudioCount: Int,
    ): List<MediaFolderEntry> = buildList {
        if (totalDeviceAudioCount > 0) {
            add(
                MediaFolderEntry(
                    id = ALL_AUDIO_FOLDER_ID,
                    name = ALL_AUDIO_FOLDER_NAME,
                    itemCount = totalDeviceAudioCount,
                    kind = MediaFolderKind.ALL_AUDIO,
                    isAudioFolder = true,
                ),
            )
        }
        add(
            MediaFolderEntry(
                id = PROJECT_MEDIA_FOLDER_ID,
                name = PROJECT_AUDIO_FOLDER_NAME,
                itemCount = projectAudioCount,
                kind = MediaFolderKind.PROJECT_MEDIA,
                isAudioFolder = true,
            ),
        )
        addAll(deviceFolders.sortedBy { it.name.lowercase(Locale.US) })
    }
}

enum class MediaFolderKind {
    FLORA_ASSETS,
    ALL_AUDIO,
    PROJECT_MEDIA,
    MEDIASTORE_BUCKET,
    SAF_TREE,
}

data class MediaFolderEntry(
    val id: String,
    val name: String,
    val itemCount: Int,
    val kind: MediaFolderKind,
    val treeUri: String? = null,
    val folderDocumentUri: String? = null,
    val previewUri: String? = null,
    val previewIsVideo: Boolean = false,
    val bucketId: String? = null,
    val isAudioFolder: Boolean = false,
)

data class MediaBrowserItem(
    val id: String,
    val uri: String,
    val previewUri: String = uri,
    val displayName: String,
    val isVideo: Boolean,
    val isGif: Boolean = false,
    val sourceDurationMs: Long = 0L,
    val isProjectMedia: Boolean = false,
    val isAudio: Boolean = false,
    val formatBadge: String = "",
)

/**
 * Local `SharedPreferences` store for user-pinned SAF document tree URIs so device folders
 * appear natively inside the 6x4 in-app browser with zero extra manifest permissions.
 */
object MediaFolderStore {
    private const val PREFS_NAME = "flora_media_folders"
    private const val KEY_TREE_URIS = "pinned_tree_uris"

    fun loadTreeUris(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getStringSet(KEY_TREE_URIS, emptySet()).orEmpty()
        return raw.filter { it.isNotBlank() }.sorted()
    }

    fun addTreeUri(context: Context, treeUri: String) {
        if (treeUri.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_TREE_URIS, emptySet()).orEmpty().toMutableSet()
        updated.add(treeUri)
        prefs.edit().putStringSet(KEY_TREE_URIS, updated).apply()
    }

    fun removeTreeUri(context: Context, treeUri: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_TREE_URIS, emptySet()).orEmpty().toMutableSet()
        updated.remove(treeUri)
        prefs.edit().putStringSet(KEY_TREE_URIS, updated).apply()
    }
}

private object BrowserThumbCache {
    private val cache = LruCache<String, ImageBitmap>(200)
    val decodeSemaphore = Semaphore(permits = 2)

    fun key(mediaRef: String, isVideo: Boolean): String = "$mediaRef|$isVideo"

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }

    fun put(key: String, bitmap: ImageBitmap) {
        synchronized(cache) { cache.put(key, bitmap) }
    }
}

private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "mkv", "webm", "m4v", "3gp", "avi")
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif", "gif")
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "wav", "wave", "m4a", "mp4a", "aac", "ogg", "oga", "opus",
    "flac", "amr", "awb", "wma", "aiff", "aif", "mka", "weba", "mid",
    "midi", "mp2", "3ga", "wv", "caf", "alac",
)
private val AUDIO_ACCENT_PINK = Color(0xFFF9A8D4)

/**
 * Full-screen KineMaster-inspired dark in-app media browser displaying folders in a crisp
 * 6-column x 4-row landscape grid, with `Flora Assets` pinned as folder #1.
 */
@Composable
fun EditorMediaBrowser(
    mode: MediaBrowserMode,
    loaded: EditorUiState.Loaded,
    pinnedTreeUris: List<String>,
    onAddDeviceFolder: () -> Unit,
    onRemoveDeviceFolder: (treeUri: String) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onPickDeviceMedia: (uri: String) -> Unit,
    onEvent: (EditorEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isAudioMode = mode == MediaBrowserMode.AUDIO
    val accent = if (isAudioMode) AUDIO_ACCENT_PINK else MaterialTheme.colorScheme.primary
    var selectedFolder by remember(mode) { mutableStateOf<MediaFolderEntry?>(null) }
    var manageFolders by rememberSaveable { mutableStateOf(false) }

    val floraItems = remember(mode) {
        if (isAudioMode) emptyList() else FloraAssetsCatalog.itemsFor(mode)
    }

    val projectMediaItems = remember(loaded.project, loaded.clipFilePaths, loaded.overlayFilePaths, isAudioMode) {
        if (isAudioMode) buildProjectAudioItems(loaded) else buildProjectMediaItems(loaded)
    }

    val requiredMediaPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_AUDIO,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    var mediaPermGrantCounter by remember { mutableStateOf(0) }
    val hasMediaAccess = remember(context, mediaPermGrantCounter) {
        requiredMediaPerms.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    val mediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        mediaPermGrantCounter++
    }
    LaunchedEffect(Unit) {
        if (!hasMediaAccess) {
            mediaPermLauncher.launch(requiredMediaPerms)
        }
    }

    val deviceFolders by produceState<List<MediaFolderEntry>>(
        initialValue = emptyList(),
        context,
        pinnedTreeUris,
        mediaPermGrantCounter,
        isAudioMode,
    ) {
        value = withContext(Dispatchers.IO) {
            val saf = scanPinnedTreeFolders(context.contentResolver, pinnedTreeUris, audioOnly = isAudioMode)
            val buckets = if (isAudioMode) {
                scanMediaStoreAudioFolders(context.contentResolver)
            } else {
                scanMediaStoreFolders(context.contentResolver)
            }
            val safNames = saf.mapTo(HashSet()) { it.name.lowercase(Locale.US) }
            buildList {
                addAll(saf)
                for (bucket in buckets) {
                    if (bucket.name.lowercase(Locale.US) !in safNames) {
                        add(bucket)
                    }
                }
            }
        }
    }

    val orderedFolders = remember(deviceFolders, projectMediaItems.size, floraItems.size, isAudioMode) {
        if (isAudioMode) {
            val totalDeviceAudio = deviceFolders
                .filter { it.kind == MediaFolderKind.MEDIASTORE_BUCKET }
                .sumOf { it.itemCount }
            FloraAssetsCatalog.buildOrderedAudioFolders(
                deviceFolders = deviceFolders,
                projectAudioCount = projectMediaItems.size,
                totalDeviceAudioCount = totalDeviceAudio,
            )
        } else {
            FloraAssetsCatalog.buildOrderedFolders(
                pinnedFolders = deviceFolders,
                projectMediaCount = projectMediaItems.size,
                floraItemCount = floraItems.size,
            )
        }
    }

    // Keep folder media list updated when a SAF or MediaStore folder is open.
    val openFolderItems by produceState<List<MediaBrowserItem>>(
        initialValue = emptyList(),
        selectedFolder?.id,
        projectMediaItems,
        isAudioMode,
    ) {
        val folder = selectedFolder
        value = when {
            folder == null -> emptyList()
            folder.kind == MediaFolderKind.ALL_AUDIO -> {
                withContext(Dispatchers.IO) {
                    listAllMediaStoreAudio(context.contentResolver)
                }
            }
            folder.kind == MediaFolderKind.PROJECT_MEDIA -> projectMediaItems
            folder.kind == MediaFolderKind.MEDIASTORE_BUCKET && folder.bucketId != null -> {
                withContext(Dispatchers.IO) {
                    if (isAudioMode) {
                        listAudioInBucket(
                            resolver = context.contentResolver,
                            bucketId = folder.bucketId,
                        )
                    } else {
                        listMediaInBucket(
                            resolver = context.contentResolver,
                            bucketId = folder.bucketId,
                        )
                    }
                }
            }
            folder.kind == MediaFolderKind.SAF_TREE && folder.treeUri != null && folder.folderDocumentUri != null -> {
                withContext(Dispatchers.IO) {
                    listMediaInSafFolder(
                        resolver = context.contentResolver,
                        treeUriString = folder.treeUri,
                        documentUriString = folder.folderDocumentUri,
                        audioOnly = isAudioMode,
                    )
                }
            }
            else -> emptyList()
        }
    }

    // Reset selection if a pinned folder was removed.
    LaunchedEffect(orderedFolders, selectedFolder?.id) {
        val currentId = selectedFolder?.id ?: return@LaunchedEffect
        if (orderedFolders.none { it.id == currentId }) {
            selectedFolder = null
        }
    }

    BackHandler(enabled = true) {
        if (selectedFolder != null) {
            selectedFolder = null
        } else {
            onDismiss()
        }
    }

    Surface(
        color = EditorStudioTokens.PreviewVoid,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact landscape header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(EditorStudioTokens.ChromeBar)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (selectedFolder != null) {
                            selectedFolder = null
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (selectedFolder != null) "Back to folders" else "Close media browser",
                        tint = EditorStudioTokens.TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = mode.badge,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = selectedFolder?.name ?: mode.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorStudioTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selectedFolder == null && pinnedTreeUris.isNotEmpty()) {
                    CompactBrowserActionChip(
                        label = if (manageFolders) "Done" else "Manage",
                        icon = if (manageFolders) Icons.Rounded.Close else Icons.Rounded.DeleteOutline,
                        tint = if (manageFolders) EditorStudioTokens.AccentDestructive else EditorStudioTokens.TextSecondary,
                        onClick = { manageFolders = !manageFolders },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                CompactBrowserActionChip(
                    label = "+ Folder",
                    icon = Icons.Rounded.CreateNewFolder,
                    tint = accent,
                    onClick = onAddDeviceFolder,
                )
                Spacer(modifier = Modifier.width(6.dp))
                CompactBrowserActionChip(
                    label = "Device",
                    icon = Icons.Rounded.PermMedia,
                    tint = EditorStudioTokens.TextPrimary,
                    onClick = onOpenSystemPicker,
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EditorStudioTokens.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            HorizontalDivider(color = EditorStudioTokens.Hairline)

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val horizontalPad = 8.dp
                val verticalPad = 6.dp
                val spacing = 6.dp
                val usableHeight = (maxHeight - verticalPad * 2 - spacing * (FloraAssetsCatalog.VISIBLE_ROWS - 1))
                    .coerceAtLeast(160.dp)
                val rowHeight = (usableHeight / FloraAssetsCatalog.VISIBLE_ROWS).coerceIn(58.dp, 120.dp)

                val currentFolder = selectedFolder
                when {
                    currentFolder == null -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (deviceFolders.isEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = horizontalPad, vertical = 4.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EditorStudioTokens.ChromeElevated)
                                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = if (isAudioMode) {
                                            "No music folders visible yet. Grant Audio permission or pick Music / Downloads once to show them here permanently."
                                        } else {
                                            "Android scoped storage hides Gallery folders without storage permission. Pick DCIM / Movies / Pictures once to show them here permanently."
                                        },
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        color = EditorStudioTokens.TextSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    CompactBrowserActionChip(
                                        label = "Grant Folders",
                                        icon = Icons.Rounded.CreateNewFolder,
                                        tint = accent,
                                        onClick = onAddDeviceFolder,
                                    )
                                }
                            }
                            // 6 columns x 4 rows folder grid inside the app interface
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(FloraAssetsCatalog.GRID_COLUMNS),
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = verticalPad),
                                horizontalArrangement = Arrangement.spacedBy(spacing),
                                verticalArrangement = Arrangement.spacedBy(spacing),
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            ) {
                                items(
                                    items = orderedFolders,
                                    key = { it.id },
                                ) { folder ->
                                    val canRemove = manageFolders && folder.kind == MediaFolderKind.SAF_TREE && folder.treeUri != null
                                    BrowserFolderTile(
                                        folder = folder,
                                        rowHeight = rowHeight,
                                        accent = accent,
                                        showRemoveBadge = canRemove,
                                        onClick = {
                                            if (canRemove && folder.treeUri != null) {
                                                onRemoveDeviceFolder(folder.treeUri)
                                            } else {
                                                manageFolders = false
                                                selectedFolder = folder
                                            }
                                        },
                                    )
                                }
                                item(key = FloraAssetsCatalog.ADD_FOLDER_ID) {
                                    AddFolderTile(
                                        rowHeight = rowHeight,
                                        accent = accent,
                                        onClick = onAddDeviceFolder,
                                    )
                                }
                            }
                        }
                    }

                    currentFolder.kind == MediaFolderKind.FLORA_ASSETS -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(FloraAssetsCatalog.GRID_COLUMNS),
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = verticalPad),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            verticalArrangement = Arrangement.spacedBy(spacing),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(
                                items = floraItems,
                                key = { it.id },
                            ) { item ->
                                FloraAssetTile(
                                    item = item,
                                    rowHeight = rowHeight,
                                    accent = accent,
                                    onClick = {
                                        val asOverlay = mode == MediaBrowserMode.LAYER_MEDIA
                                        when (item) {
                                            FloraAssetItem.TransparentImage -> {
                                                onEvent(
                                                    EditorEvent.AddFloraImageAsset(
                                                        displayName = "Transparent Rect",
                                                        fillColorArgb = 0x000000L,
                                                        fillOpacity = 0f,
                                                        asOverlay = asOverlay,
                                                    ),
                                                )
                                                onDismiss()
                                            }
                                            is FloraAssetItem.EditableShape -> {
                                                onEvent(
                                                    EditorEvent.ApplyMorphShape(
                                                        config = item.config,
                                                        clipId = null,
                                                    ),
                                                )
                                                onDismiss()
                                            }
                                            is FloraAssetItem.SolidColorRect -> {
                                                onEvent(
                                                    EditorEvent.AddFloraImageAsset(
                                                        displayName = "${item.label} Rect",
                                                        fillColorArgb = item.colorArgb,
                                                        fillOpacity = 1f,
                                                        asOverlay = asOverlay,
                                                    ),
                                                )
                                                onDismiss()
                                            }
                                            FloraAssetItem.CustomShape -> {
                                                onDismiss()
                                                onEvent(EditorEvent.AddDefaultShapeLayer(0L))
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }

                    else -> {
                        if (openFolderItems.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = EditorStudioTokens.TextMuted,
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = when {
                                            isAudioMode && currentFolder.kind == MediaFolderKind.PROJECT_MEDIA ->
                                                "No audio tracks in this project yet."
                                            isAudioMode ->
                                                "No supported audio files (.mp3, .wav, .m4a, .flac, .ogg, .aac, .opus) in this folder."
                                            currentFolder.kind == MediaFolderKind.PROJECT_MEDIA ->
                                                "No media in this project yet."
                                            else ->
                                                "No supported videos, images, or GIFs in this folder."
                                        },
                                        fontSize = 12.sp,
                                        color = EditorStudioTokens.TextSecondary,
                                    )
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(FloraAssetsCatalog.GRID_COLUMNS),
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = verticalPad),
                                horizontalArrangement = Arrangement.spacedBy(spacing),
                                verticalArrangement = Arrangement.spacedBy(spacing),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(
                                    items = openFolderItems,
                                    key = { it.id },
                                ) { media ->
                                    BrowserMediaItemTile(
                                        item = media,
                                        rowHeight = rowHeight,
                                        accent = accent,
                                        onClick = {
                                            if (media.isAudio) {
                                                onPickDeviceMedia(media.uri)
                                            } else if (media.isProjectMedia) {
                                                onEvent(
                                                    EditorEvent.ReuseProjectMedia(
                                                        mediaUri = media.uri,
                                                        displayName = media.displayName,
                                                        isVideo = media.isVideo,
                                                        sourceDurationMs = media.sourceDurationMs,
                                                        asOverlay = mode == MediaBrowserMode.LAYER_MEDIA,
                                                    ),
                                                )
                                            } else {
                                                onPickDeviceMedia(media.uri)
                                            }
                                            onDismiss()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBrowserActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(EditorStudioTokens.ChromeElevated)
            .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun BrowserFolderTile(
    folder: MediaFolderEntry,
    rowHeight: Dp,
    accent: Color,
    showRemoveBadge: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val cachedPreview = remember(folder.previewUri, folder.previewIsVideo) {
        folder.previewUri?.let { BrowserThumbCache.get(BrowserThumbCache.key(it, folder.previewIsVideo)) }
    }
    val previewBitmap by produceState<ImageBitmap?>(initialValue = cachedPreview, folder.previewUri, folder.previewIsVideo) {
        if (value != null) return@produceState
        val uri = folder.previewUri ?: return@produceState
        value = BrowserThumbCache.decodeSemaphore.withPermit {
            withContext(Dispatchers.IO) {
                loadBrowserThumbnail(context, uri, folder.previewIsVideo)
            }
        }
    }

    val isFlora = folder.kind == MediaFolderKind.FLORA_ASSETS
    val isHighlighted = isFlora || folder.kind == MediaFolderKind.ALL_AUDIO
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(EditorStudioTokens.ChromeElevated)
            .border(
                width = 1.dp,
                color = when {
                    showRemoveBadge -> EditorStudioTokens.AccentDestructive.copy(alpha = 0.7f)
                    isHighlighted -> accent.copy(alpha = 0.6f)
                    else -> EditorStudioTokens.Hairline
                },
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(if (isHighlighted) Color(0xFF14171F) else Color(0xFF101216)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isFlora -> {
                    FloraFolderPreviewCollage(modifier = Modifier.fillMaxSize().padding(4.dp))
                }
                folder.isAudioFolder -> {
                    Icon(
                        imageVector = if (folder.kind == MediaFolderKind.ALL_AUDIO || folder.kind == MediaFolderKind.PROJECT_MEDIA) {
                            Icons.Rounded.LibraryMusic
                        } else {
                            Icons.Rounded.MusicNote
                        },
                        contentDescription = null,
                        tint = if (folder.kind == MediaFolderKind.ALL_AUDIO || folder.kind == MediaFolderKind.PROJECT_MEDIA) {
                            accent
                        } else {
                            accent.copy(alpha = 0.85f)
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
                previewBitmap != null -> {
                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                else -> {
                    Icon(
                        imageVector = if (folder.kind == MediaFolderKind.PROJECT_MEDIA) {
                            Icons.Rounded.PermMedia
                        } else {
                            Icons.Rounded.Folder
                        },
                        contentDescription = null,
                        tint = if (folder.kind == MediaFolderKind.PROJECT_MEDIA) accent else EditorStudioTokens.TextMuted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (folder.itemCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = folder.itemCount.toString(),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
            if (showRemoveBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(EditorStudioTokens.AccentDestructive),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove folder",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Text(
            text = folder.name,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isHighlighted) accent else EditorStudioTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 4.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun FloraFolderPreviewCollage(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .clip(RoundedCornerShape(3.dp)),
        ) {
            CheckerboardCanvas(modifier = Modifier.fillMaxSize())
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFDC2626)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF38BDF8)),
            )
        }
    }
}

@Composable
private fun AddFolderTile(
    rowHeight: Dp,
    accent: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(EditorStudioTokens.ChromePanel)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Add folder",
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Add Folder",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FloraAssetTile(
    item: FloraAssetItem,
    rowHeight: Dp,
    accent: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(EditorStudioTokens.ChromeElevated)
            .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when (item) {
                FloraAssetItem.TransparentImage -> {
                    CheckerboardCanvas(modifier = Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(3.dp)),
                    )
                }
                is FloraAssetItem.EditableShape -> {
                    if (item.isTransparentPreview) {
                        CheckerboardCanvas(modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(7.dp)
                                .border(1.5.dp, Color.White, RoundedCornerShape(3.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(item.config.fillColorArgb.toInt())),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "SHAPE",
                            fontSize = 6.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
                is FloraAssetItem.SolidColorRect -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(item.colorArgb.toInt())),
                    )
                }
                FloraAssetItem.CustomShape -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Category,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = item.title,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Medium,
            color = EditorStudioTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 4.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun BrowserMediaItemTile(
    item: MediaBrowserItem,
    rowHeight: Dp,
    accent: Color,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val cachedThumb = remember(item.previewUri, item.isVideo, item.isAudio) {
        if (item.isAudio) null else BrowserThumbCache.get(BrowserThumbCache.key(item.previewUri, item.isVideo))
    }
    val thumb by produceState<ImageBitmap?>(initialValue = cachedThumb, item.previewUri, item.isVideo, item.isAudio) {
        if (item.isAudio) {
            value = null
            return@produceState
        }
        if (value != null) return@produceState
        value = BrowserThumbCache.decodeSemaphore.withPermit {
            withContext(Dispatchers.IO) {
                loadBrowserThumbnail(context, item.previewUri, item.isVideo)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(EditorStudioTokens.ChromeElevated)
            .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(if (item.isAudio) Color(0xFF17131B) else Color(0xFF101216)),
            contentAlignment = Alignment.Center,
        ) {
            val thumbBmp = thumb
            if (thumbBmp != null) {
                Image(
                    bitmap = thumbBmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = when {
                        item.isAudio -> Icons.Rounded.MusicNote
                        item.isVideo -> Icons.Rounded.Videocam
                        else -> Icons.Rounded.Image
                    },
                    contentDescription = null,
                    tint = if (item.isAudio) accent else EditorStudioTokens.TextMuted,
                    modifier = Modifier.size(if (item.isAudio) 22.dp else 20.dp),
                )
            }
            if (item.isAudio && item.formatBadge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent.copy(alpha = 0.22f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = item.formatBadge,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                    )
                }
            }
            val badgeText = when {
                item.isAudio && item.sourceDurationMs > 0L -> formatShortDuration(item.sourceDurationMs)
                item.isAudio -> item.formatBadge.ifBlank { "AUDIO" }
                item.isVideo && item.sourceDurationMs > 0L -> formatShortDuration(item.sourceDurationMs)
                item.isVideo -> "VID"
                item.isGif -> "GIF"
                else -> "IMG"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = badgeText,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (item.isGif || item.isAudio) accent else Color.White,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = item.displayName,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            color = EditorStudioTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 4.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CheckerboardCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 6.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val light = (r + c) % 2 == 0
                drawRect(
                    color = if (light) Color(0xFF3A3E49) else Color(0xFF1F222A),
                    topLeft = Offset(c * cell, r * cell),
                    size = ComposeSize(cell, cell),
                )
            }
        }
    }
}

private fun formatShortDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

private fun buildProjectMediaItems(loaded: EditorUiState.Loaded): List<MediaBrowserItem> {
    val seen = LinkedHashSet<String>()
    val out = ArrayList<MediaBrowserItem>()
    val allClips = loaded.project.videoClips() + loaded.project.overlayClips()
    for (clip in allClips) {
        if (clip.isMorphShape || clip.isBrushStroke || clip.isFxLayer) continue
        val uri = clip.mediaUri
        if (uri.isBlank() || !seen.add(uri)) continue
        val name = clip.displayName.ifBlank { uri.substringAfterLast('/').ifBlank { "Media" } }
        val isGif = name.endsWith(".gif", ignoreCase = true) || uri.endsWith(".gif", ignoreCase = true)
        val resolvedPreview = loaded.clipFilePaths[clip.id]
            ?: loaded.overlayFilePaths[clip.id]
            ?: uri
        out.add(
            MediaBrowserItem(
                id = "proj_${uri.hashCode()}",
                uri = uri,
                previewUri = resolvedPreview,
                displayName = name,
                isVideo = clip.isVideo,
                isGif = isGif,
                sourceDurationMs = clip.sourceDurationMs.takeIf { it > 0L } ?: clip.durationMs,
                isProjectMedia = true,
            ),
        )
    }
    return out
}

private fun buildProjectAudioItems(loaded: EditorUiState.Loaded): List<MediaBrowserItem> {
    val seen = LinkedHashSet<String>()
    val out = ArrayList<MediaBrowserItem>()
    for (clip in loaded.project.audioClips()) {
        val uri = clip.mediaUri
        if (uri.isBlank() || !seen.add(uri)) continue
        val name = clip.displayName.ifBlank { uri.substringAfterLast('/').ifBlank { "Audio" } }
        out.add(
            MediaBrowserItem(
                id = "proj_aud_${uri.hashCode()}",
                uri = uri,
                previewUri = uri,
                displayName = name,
                isVideo = false,
                isAudio = true,
                formatBadge = audioFormatBadge(name, ""),
                sourceDurationMs = clip.sourceDurationMs.takeIf { it > 0L } ?: clip.durationMs,
                isProjectMedia = true,
            ),
        )
    }
    return out
}

private fun scanPinnedTreeFolders(
    resolver: ContentResolver,
    treeUris: List<String>,
    audioOnly: Boolean = false,
): List<MediaFolderEntry> {
    val result = ArrayList<MediaFolderEntry>()
    val visited = HashSet<String>()
    for (treeUriString in treeUris) {
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: continue
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
        val rootName = queryDocumentName(resolver, treeUri, rootDocId)
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.ifBlank { "Folder" }
            ?: "Folder"
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val queue = ArrayDeque<Triple<String, String, Int>>()
        queue.add(Triple(rootDocId, rootName, 0))
        while (queue.isNotEmpty() && result.size < 96) {
            val (docId, folderName, depth) = queue.removeFirst()
            val visitKey = "$treeUriString|$docId"
            if (!visited.add(visitKey)) continue
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            var mediaCount = 0
            var firstPreviewUri: String? = null
            var firstPreviewIsVideo = false
            try {
                resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    ),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext()) {
                        val childId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                        val childName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val childMime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                        if (childId.isEmpty()) continue
                        if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < 3 && !childName.startsWith(".")) {
                                queue.add(Triple(childId, childName.ifBlank { "Subfolder" }, depth + 1))
                            }
                        } else {
                            if (audioOnly) {
                                if (isAudioMedia(childMime, childName)) {
                                    mediaCount++
                                }
                            } else {
                                val isVid = isVideoMedia(childMime, childName)
                                val isImg = isImageMedia(childMime, childName)
                                if (isVid || isImg) {
                                    mediaCount++
                                    if (firstPreviewUri == null) {
                                        firstPreviewUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                                        firstPreviewIsVideo = isVid
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: RuntimeException) {
                continue
            }
            if (mediaCount > 0 || depth == 0) {
                val docUri = if (depth == 0) rootDocUri else DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                result.add(
                    MediaFolderEntry(
                        id = "saf_${if (audioOnly) "a_" else ""}${visitKey.hashCode()}",
                        name = folderName,
                        itemCount = mediaCount,
                        kind = MediaFolderKind.SAF_TREE,
                        treeUri = treeUriString,
                        folderDocumentUri = docUri.toString(),
                        previewUri = if (audioOnly) null else firstPreviewUri,
                        previewIsVideo = if (audioOnly) false else firstPreviewIsVideo,
                        isAudioFolder = audioOnly,
                    ),
                )
            }
        }
    }
    return result
}

private fun listMediaInSafFolder(
    resolver: ContentResolver,
    treeUriString: String,
    documentUriString: String,
    audioOnly: Boolean = false,
): List<MediaBrowserItem> {
    val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return emptyList()
    val docUri = runCatching { Uri.parse(documentUriString) }.getOrNull() ?: return emptyList()
    val docId = runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull()
        ?: runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        ?: return emptyList()
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
    val items = ArrayList<MediaBrowserItem>()
    try {
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ),
            null,
            null,
            "${DocumentsContract.Document.COLUMN_LAST_MODIFIED} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val childId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                val childName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val childMime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                if (childId.isEmpty() || childMime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                if (audioOnly) {
                    if (!isAudioMedia(childMime, childName)) continue
                    val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                    items.add(
                        MediaBrowserItem(
                            id = "doc_a_${childId.hashCode()}",
                            uri = itemUri,
                            displayName = childName.ifBlank { "Audio" },
                            isVideo = false,
                            isAudio = true,
                            formatBadge = audioFormatBadge(childName, childMime),
                        ),
                    )
                } else {
                    val isVid = isVideoMedia(childMime, childName)
                    val isImg = isImageMedia(childMime, childName)
                    if (!isVid && !isImg) continue
                    val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                    val isGif = childMime.equals("image/gif", ignoreCase = true) ||
                        childName.endsWith(".gif", ignoreCase = true)
                    items.add(
                        MediaBrowserItem(
                            id = "doc_${childId.hashCode()}",
                            uri = itemUri,
                            displayName = childName.ifBlank { if (isVid) "Video" else "Image" },
                            isVideo = isVid,
                            isGif = isGif,
                        ),
                    )
                }
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: RuntimeException) {
        return emptyList()
    }
    return items
}

private fun queryDocumentName(resolver: ContentResolver, treeUri: Uri, docId: String): String? {
    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    return try {
        resolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
        }
    } catch (_: RuntimeException) {
        null
    }
}

private fun isVideoMedia(mime: String, name: String): Boolean {
    if (mime.startsWith("video/", ignoreCase = true)) return true
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return ext in VIDEO_EXTENSIONS
}

private fun isImageMedia(mime: String, name: String): Boolean {
    if (mime.startsWith("image/", ignoreCase = true)) return true
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return ext in IMAGE_EXTENSIONS
}

private fun isAudioMedia(mime: String, name: String): Boolean {
    if (mime.startsWith("audio/", ignoreCase = true)) return true
    if (mime.equals("application/ogg", ignoreCase = true) ||
        mime.equals("application/x-ogg", ignoreCase = true) ||
        mime.equals("application/wav", ignoreCase = true) ||
        mime.equals("application/x-wav", ignoreCase = true) ||
        mime.equals("application/flac", ignoreCase = true)
    ) {
        return true
    }
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return ext in AUDIO_EXTENSIONS
}

private fun audioFormatBadge(name: String, mime: String): String {
    val ext = name.substringAfterLast('.', "").trim().uppercase(Locale.US)
    if (ext.isNotEmpty() && ext.length <= 5 && ext.lowercase(Locale.US) in AUDIO_EXTENSIONS) {
        return ext
    }
    val m = mime.substringBefore(';').trim().lowercase(Locale.US)
    return when {
        m.contains("wav") || m.contains("wave") || m.contains("pcm") -> "WAV"
        m.contains("flac") -> "FLAC"
        m.contains("mpeg") || m.contains("mp3") -> "MP3"
        m.contains("opus") -> "OPUS"
        m.contains("ogg") || m.contains("vorbis") -> "OGG"
        m.contains("aac") -> "AAC"
        m.contains("mp4") || m.contains("m4a") -> "M4A"
        m.contains("amr") -> "AMR"
        m.contains("aiff") -> "AIFF"
        m.contains("wma") -> "WMA"
        m.contains("midi") -> "MID"
        else -> "AUDIO"
    }
}

private fun computeThumbSampleSize(rawW: Int, rawH: Int, targetMaxPx: Int): Int {
    var sample = 1
    if (rawW > targetMaxPx || rawH > targetMaxPx) {
        var halfW = rawW / 2
        var halfH = rawH / 2
        while ((halfW / sample) >= targetMaxPx && (halfH / sample) >= targetMaxPx) {
            sample *= 2
        }
    }
    return sample.coerceAtLeast(1)
}

private fun downscaleThumbBitmapIfNeeded(src: Bitmap?, maxDimPx: Int = 200): Bitmap? {
    if (src == null) return null
    val maxSide = maxOf(src.width, src.height)
    if (maxSide <= maxDimPx) return src
    val scale = maxDimPx.toFloat() / maxSide.toFloat()
    val w = (src.width * scale).toInt().coerceAtLeast(1)
    val h = (src.height * scale).toInt().coerceAtLeast(1)
    return try {
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        scaled
    } catch (_: Throwable) {
        src
    }
}

private fun loadBrowserThumbnail(
    context: Context,
    mediaRef: String,
    isVideo: Boolean,
): ImageBitmap? {
    val cacheKey = "$mediaRef|$isVideo"
    val cached = BrowserThumbCache.get(cacheKey)
    if (cached != null) return cached
    val rawBitmap: Bitmap? = try {
        if (mediaRef.startsWith("content://", ignoreCase = true)) {
            val uri = Uri.parse(mediaRef)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(180, 120), null) }.getOrNull()
            } else {
                null
            } ?: if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 180, 120)
                    } else {
                        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val sample = computeThumbSampleSize(bounds.outWidth, bounds.outHeight, 180)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(
                        stream,
                        null,
                        BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.RGB_565
                        },
                    )
                }
            }
        } else {
            val file = File(mediaRef)
            if (!file.isFile) {
                null
            } else if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 180, 120)
                    } else {
                        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val sample = computeThumbSampleSize(bounds.outWidth, bounds.outHeight, 180)
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    },
                )
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        null
    }
    val bitmap = downscaleThumbBitmapIfNeeded(rawBitmap, 200)
    val imageBitmap = bitmap?.asImageBitmap() ?: return null
    BrowserThumbCache.put(cacheKey, imageBitmap)
    return imageBitmap
}

private data class BucketAccumulator(
    val bucketId: String,
    val name: String,
    var count: Int = 0,
    var previewUri: String? = null,
    var previewIsVideo: Boolean = false,
)

/**
 * Queries Android's MediaStore video and image tables to auto-populate Gallery-style folders
 * (Camera, Screenshots, Movies, DCIM, Pictures, etc.) without adding extra manifest permissions.
 * Returns only buckets accessible to the app under scoped storage; `+ Folder` remains available
 * for pinning any additional SAF directory.
 */
private const val COL_BUCKET_ID = "bucket_id"
private const val COL_BUCKET_DISPLAY_NAME = "bucket_display_name"
private const val COL_DURATION = "duration"

private fun scanMediaStoreFolders(resolver: ContentResolver): List<MediaFolderEntry> {
    val buckets = LinkedHashMap<String, BucketAccumulator>()
    val sources = listOf(
        Pair(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true),
        Pair(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false),
    )
    for ((collection, isVideo) in sources) {
        val idCol = MediaStore.MediaColumns._ID
        val dateCol = MediaStore.MediaColumns.DATE_MODIFIED
        try {
            resolver.query(
                collection,
                arrayOf(idCol, COL_BUCKET_ID, COL_BUCKET_DISPLAY_NAME, dateCol),
                null,
                null,
                "$dateCol DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(idCol)
                val bIdIdx = cursor.getColumnIndex(COL_BUCKET_ID)
                val bNameIdx = cursor.getColumnIndex(COL_BUCKET_DISPLAY_NAME)
                if (idIdx < 0 || bIdIdx < 0 || bNameIdx < 0) return@use
                var scanned = 0
                while (cursor.moveToNext() && scanned < 15_000) {
                    scanned++
                    val itemId = cursor.getLong(idIdx)
                    val bId = cursor.getString(bIdIdx)?.takeIf { it.isNotBlank() } ?: continue
                    val bName = cursor.getString(bNameIdx)?.takeIf { it.isNotBlank() } ?: "Media"
                    val acc = buckets.getOrPut(bId) { BucketAccumulator(bucketId = bId, name = bName) }
                    acc.count++
                    if (acc.previewUri == null) {
                        acc.previewUri = ContentUris.withAppendedId(collection, itemId).toString()
                        acc.previewIsVideo = isVideo
                    }
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: RuntimeException) {
            continue
        }
    }
    return buckets.values.map { acc ->
        MediaFolderEntry(
            id = "ms_${acc.bucketId}",
            name = acc.name,
            itemCount = acc.count,
            kind = MediaFolderKind.MEDIASTORE_BUCKET,
            previewUri = acc.previewUri,
            previewIsVideo = acc.previewIsVideo,
            bucketId = acc.bucketId,
        )
    }
}

private fun listMediaInBucket(
    resolver: ContentResolver,
    bucketId: String,
): List<MediaBrowserItem> {
    val entries = ArrayList<Pair<Long, MediaBrowserItem>>()
    // Query videos in bucket
    try {
        resolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                COL_DURATION,
                MediaStore.Video.Media.DATE_MODIFIED,
            ),
            "$COL_BUCKET_ID = ?",
            arrayOf(bucketId),
            "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Video.Media._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durIdx = cursor.getColumnIndex(COL_DURATION)
            val dateIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            while (cursor.moveToNext() && entries.size < 400) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().ifBlank { "Video" } else "Video"
                val dur = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                val modified = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString()
                entries.add(
                    modified to MediaBrowserItem(
                        id = "msv_$id",
                        uri = uri,
                        displayName = name,
                        isVideo = true,
                        sourceDurationMs = dur,
                    ),
                )
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: RuntimeException) {
        // Ignore scoped-storage denial cleanly.
    }
    // Query images / GIFs in bucket
    try {
        resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_MODIFIED,
            ),
            "$COL_BUCKET_ID = ?",
            arrayOf(bucketId),
            "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            val dateIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
            while (cursor.moveToNext() && entries.size < 600) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().ifBlank { "Image" } else "Image"
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val modified = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id).toString()
                val isGif = mime.equals("image/gif", ignoreCase = true) || name.endsWith(".gif", ignoreCase = true)
                entries.add(
                    modified to MediaBrowserItem(
                        id = "msi_$id",
                        uri = uri,
                        displayName = name,
                        isVideo = false,
                        isGif = isGif,
                    ),
                )
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: RuntimeException) {
        // Ignore scoped-storage denial cleanly.
    }
    return entries.sortedByDescending { it.first }.map { it.second }
}

private fun scanMediaStoreAudioFolders(resolver: ContentResolver): List<MediaFolderEntry> {
    val buckets = LinkedHashMap<String, BucketAccumulator>()
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val idCol = MediaStore.Audio.Media._ID
    val dateCol = MediaStore.Audio.Media.DATE_MODIFIED
    val useBucketCols = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val projection = if (useBucketCols) {
        arrayOf(idCol, COL_BUCKET_ID, COL_BUCKET_DISPLAY_NAME, dateCol)
    } else {
        @Suppress("DEPRECATION")
        arrayOf(idCol, MediaStore.Audio.Media.DATA, dateCol)
    }
    try {
        resolver.query(
            collection,
            projection,
            null,
            null,
            "$dateCol DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(idCol)
            val bIdIdx = if (useBucketCols) cursor.getColumnIndex(COL_BUCKET_ID) else -1
            val bNameIdx = if (useBucketCols) cursor.getColumnIndex(COL_BUCKET_DISPLAY_NAME) else -1
            @Suppress("DEPRECATION")
            val dataIdx = if (!useBucketCols) cursor.getColumnIndex(MediaStore.Audio.Media.DATA) else -1
            if (idIdx < 0) return@use
            var scanned = 0
            while (cursor.moveToNext() && scanned < 15_000) {
                scanned++
                val (bId, bName) = if (useBucketCols && bIdIdx >= 0 && bNameIdx >= 0) {
                    val id = cursor.getString(bIdIdx)?.takeIf { it.isNotBlank() } ?: "__music__"
                    val name = cursor.getString(bNameIdx)?.takeIf { it.isNotBlank() } ?: "Music"
                    id to name
                } else if (dataIdx >= 0) {
                    val path = cursor.getString(dataIdx).orEmpty()
                    val parent = File(path).parentFile
                    val id = parent?.absolutePath?.takeIf { it.isNotBlank() } ?: "__music__"
                    val name = parent?.name?.takeIf { it.isNotBlank() } ?: "Music"
                    id to name
                } else {
                    "__music__" to "Music"
                }
                val acc = buckets.getOrPut(bId) { BucketAccumulator(bucketId = bId, name = bName) }
                acc.count++
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: RuntimeException) {
        return emptyList()
    }
    return buckets.values.map { acc ->
        MediaFolderEntry(
            id = "msa_${acc.bucketId.hashCode()}",
            name = acc.name,
            itemCount = acc.count,
            kind = MediaFolderKind.MEDIASTORE_BUCKET,
            bucketId = acc.bucketId,
            isAudioFolder = true,
        )
    }
}

private fun listAllMediaStoreAudio(resolver: ContentResolver): List<MediaBrowserItem> =
    listAudioInBucket(resolver = resolver, bucketId = null)

private fun listAudioInBucket(
    resolver: ContentResolver,
    bucketId: String?,
): List<MediaBrowserItem> {
    val entries = ArrayList<Pair<Long, MediaBrowserItem>>()
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val useBucketCols = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val projection = buildList {
        add(MediaStore.Audio.Media._ID)
        add(MediaStore.Audio.Media.DISPLAY_NAME)
        add(MediaStore.Audio.Media.MIME_TYPE)
        add(COL_DURATION)
        add(MediaStore.Audio.Media.DATE_MODIFIED)
        if (!useBucketCols && bucketId != null) {
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }
    }.toTypedArray()
    val selection = if (bucketId != null && useBucketCols) "$COL_BUCKET_ID = ?" else null
    val selectionArgs = if (bucketId != null && useBucketCols) arrayOf(bucketId) else null
    try {
        resolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.DATE_MODIFIED} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val durIdx = cursor.getColumnIndex(COL_DURATION)
            val dateIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            @Suppress("DEPRECATION")
            val dataIdx = if (!useBucketCols && bucketId != null) cursor.getColumnIndex(MediaStore.Audio.Media.DATA) else -1
            while (cursor.moveToNext() && entries.size < 600) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                if (!useBucketCols && bucketId != null && dataIdx >= 0) {
                    val path = cursor.getString(dataIdx).orEmpty()
                    val parentPath = File(path).parentFile?.absolutePath ?: "__music__"
                    if (parentPath != bucketId) continue
                }
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().ifBlank { "Audio" } else "Audio"
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val dur = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                val modified = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val uri = ContentUris.withAppendedId(collection, id).toString()
                entries.add(
                    modified to MediaBrowserItem(
                        id = "msa_$id",
                        uri = uri,
                        displayName = name,
                        isVideo = false,
                        isAudio = true,
                        formatBadge = audioFormatBadge(name, mime),
                        sourceDurationMs = dur,
                    ),
                )
            }
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: RuntimeException) {
        // Ignore scoped-storage denial cleanly.
    }
    return entries.sortedByDescending { it.first }.map { it.second }
}

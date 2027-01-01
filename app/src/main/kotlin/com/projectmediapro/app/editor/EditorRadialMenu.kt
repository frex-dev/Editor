package com.projectmediapro.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.projectmediapro.core.designsystem.theme.MediaProMotionEasing
import com.projectmediapro.core.model.audioClips
import com.projectmediapro.core.model.videoClips

/**
 * Navigation state inside the KineMaster-inspired right-side circular editing menu.
 */
enum class RadialMenuPage(val title: String) {
    MAIN("Tools"),
    LAYER("Layer"),
    FX_LAYERS("FX Effects"),
    AUDIO("Audio"),
    PROJECT("Project"),
}

private data class RadialSubmenuItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * KineMaster-inspired circular radial editing wheel positioned on the right side of the
 * landscape workspace.
 *
 * - Top: **Media** (opens video/photo browser)
 * - Left: **Layer** (Media layer, Text, Effects, Shapes/Stickers, Handwriting/Draw, Captions, News)
 * - Right: **Audio** (Import audio/music/SFX, Beat sync, Volume & mix, Silence cut, Extract audio)
 * - Bottom: **Voice** (Voiceover recording & offline dubbing)
 * - Center: **Project Actions** (Captions, News, Canvas/Ratio, Beats, Snapshot, Template, Export)
 *
 * Every visible button is wired to a real existing editor action; items that require an active
 * video or audio clip automatically select the first eligible clip or show a clear disabled state.
 */
@Composable
fun EditorRadialMenu(
    loaded: EditorUiState.Loaded,
    playheadProvider: () -> Long,
    onEvent: (EditorEvent) -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickOverlay: () -> Unit,
    onSaveAsTemplate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activePage by rememberSaveable { mutableStateOf(RadialMenuPage.MAIN) }
    val isBusy = loaded.isBusy
    val firstVideoClipId = remember(loaded.project) { loaded.project.videoClips().firstOrNull()?.id }
    val firstAudioClipId = remember(loaded.project) { loaded.project.audioClips().firstOrNull()?.id }
    val hasVideo = firstVideoClipId != null
    val hasAudioOrVideo = firstAudioClipId != null || hasVideo

    val openEffectsForActiveVideo: () -> Unit = {
        val targetId = firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.OpenClipEffects)
        }
    }
    val openVolumeForActiveClip: () -> Unit = {
        val targetId = firstAudioClipId ?: firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.OpenVolume)
        }
    }
    val openSilenceCutForActiveVideo: () -> Unit = {
        val targetId = firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.OpenSilenceCut)
        }
    }
    val extractAudioForActiveVideo: () -> Unit = {
        val targetId = firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.ExtractAudioFromSelected)
        }
    }

    BackHandler(enabled = activePage != RadialMenuPage.MAIN) {
        activePage = if (activePage == RadialMenuPage.FX_LAYERS) RadialMenuPage.LAYER else RadialMenuPage.MAIN
    }

    Surface(
        color = EditorStudioTokens.ChromePanel,
        modifier = modifier.fillMaxSize(),
    ) {
        AnimatedContent(
            targetState = activePage,
            transitionSpec = {
                val forward = targetState != RadialMenuPage.MAIN
                if (forward) {
                    (slideInHorizontally(tween(220, easing = MediaProMotionEasing.SmoothOut)) { it / 5 } +
                        fadeIn(tween(200, easing = MediaProMotionEasing.SmoothOut)) +
                        scaleIn(initialScale = 0.92f, animationSpec = tween(220, easing = MediaProMotionEasing.SmoothOut))) togetherWith
                        (slideOutHorizontally(tween(160)) { -it / 6 } +
                            fadeOut(tween(140)) +
                            scaleOut(targetScale = 0.94f, animationSpec = tween(160)))
                } else {
                    (slideInHorizontally(tween(200, easing = MediaProMotionEasing.SmoothOut)) { -it / 6 } +
                        fadeIn(tween(180, easing = MediaProMotionEasing.SmoothOut)) +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(200, easing = MediaProMotionEasing.SmoothOut))) togetherWith
                        (slideOutHorizontally(tween(160)) { it / 5 } +
                            fadeOut(tween(140)) +
                            scaleOut(targetScale = 0.92f, animationSpec = tween(160)))
                }
            },
            label = "radial_menu_page",
        ) { page ->
            when (page) {
                RadialMenuPage.MAIN -> {
                    RadialMainWheel(
                        enabled = !isBusy,
                        onMediaClick = onPickVideo,
                        onLayerClick = { activePage = RadialMenuPage.LAYER },
                        onAudioClick = { activePage = RadialMenuPage.AUDIO },
                        onVoiceClick = { onEvent(EditorEvent.OpenVoiceover) },
                        onCenterClick = { activePage = RadialMenuPage.PROJECT },
                    )
                }

                RadialMenuPage.LAYER -> {
                    val items = remember(isBusy, hasVideo, loaded.project) {
                        listOf(
                            RadialSubmenuItem("layer_media", "Media", Icons.Rounded.AddPhotoAlternate, EditorStudioTokens.TrackOverlay, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onPickOverlay()
                            },
                            RadialSubmenuItem("layer_text", "Text", Icons.Rounded.Title, EditorStudioTokens.TrackText, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenAddText)
                            },
                            RadialSubmenuItem("layer_shape", "Shape", Icons.Rounded.CropSquare, EditorStudioTokens.SelectionGold, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.AddDefaultShapeLayer(playheadProvider()))
                            },
                            RadialSubmenuItem("layer_effects", "Effects", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, !isBusy) {
                                activePage = RadialMenuPage.FX_LAYERS
                            },
                            RadialSubmenuItem("layer_sticker", "Stickers", Icons.Rounded.Category, EditorStudioTokens.TrackCaptions, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.AddDefaultShapeLayer(playheadProvider()))
                            },
                            RadialSubmenuItem("layer_draw", "Handwriting", Icons.Rounded.Draw, EditorStudioTokens.TrackVideo, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenAddBrushStroke)
                            },
                            RadialSubmenuItem("layer_captions", "Captions", Icons.Rounded.Subtitles, EditorStudioTokens.TrackCaptions, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenCaptions)
                            },
                            RadialSubmenuItem("layer_news", "News", Icons.Rounded.Newspaper, EditorStudioTokens.TrackNews, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenNewsStudio)
                            },
                        )
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.TrackOverlay,
                        items = items,
                        onBack = { activePage = RadialMenuPage.MAIN },
                    )
                }

                RadialMenuPage.FX_LAYERS -> {
                    val fxItems = remember(isBusy) {
                        FloraFxCatalog.ALL.map { fx ->
                            RadialSubmenuItem(
                                id = fx.id,
                                label = fx.label,
                                icon = Icons.Rounded.AutoFixHigh,
                                tint = Color(fx.accentArgb.toInt()),
                                enabled = !isBusy,
                            ) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.AddFxEffectLayer(fx.id, fx.label, playheadProvider()))
                            }
                        }
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.SelectionGold,
                        items = fxItems,
                        onBack = { activePage = RadialMenuPage.LAYER },
                    )
                }

                RadialMenuPage.AUDIO -> {
                    val items = remember(isBusy, hasVideo, hasAudioOrVideo, loaded.project) {
                        listOf(
                            RadialSubmenuItem("audio_import", "Music / SFX", Icons.Rounded.LibraryMusic, EditorStudioTokens.TrackAudio, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onPickAudio()
                            },
                            RadialSubmenuItem("audio_voice", "Voiceover", Icons.Rounded.Mic, EditorStudioTokens.TrackVoice, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenVoiceover)
                            },
                            RadialSubmenuItem("audio_beats", "Beat Sync", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenBeats)
                            },
                            RadialSubmenuItem("audio_mix", "Volume & EQ", Icons.AutoMirrored.Rounded.VolumeUp, EditorStudioTokens.TrackAudio, !isBusy && hasAudioOrVideo) {
                                activePage = RadialMenuPage.MAIN
                                openVolumeForActiveClip()
                            },
                            RadialSubmenuItem("audio_silence", "Silence Cut", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackVideo, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.MAIN
                                openSilenceCutForActiveVideo()
                            },
                            RadialSubmenuItem("audio_extract", "Extract", Icons.Rounded.AudioFile, EditorStudioTokens.TrackAudio, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.MAIN
                                extractAudioForActiveVideo()
                            },
                        )
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.TrackAudio,
                        items = items,
                        onBack = { activePage = RadialMenuPage.MAIN },
                    )
                }

                RadialMenuPage.PROJECT -> {
                    val items = remember(isBusy, hasVideo) {
                        listOf(
                            RadialSubmenuItem("proj_captions", "Captions", Icons.Rounded.Subtitles, EditorStudioTokens.TrackCaptions, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenCaptions)
                            },
                            RadialSubmenuItem("proj_news", "News", Icons.Rounded.Newspaper, EditorStudioTokens.TrackNews, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenNewsStudio)
                            },
                            RadialSubmenuItem("proj_canvas", "Aspect Ratio", Icons.Rounded.AspectRatio, EditorStudioTokens.TextPrimary, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenCanvas)
                            },
                            RadialSubmenuItem("proj_beats", "Beats", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenBeats)
                            },
                            RadialSubmenuItem("proj_snapshot", "Snapshot", Icons.Rounded.CameraAlt, EditorStudioTokens.TrackVideo, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.SaveFrameSnapshot(playheadProvider()))
                            },
                            RadialSubmenuItem("proj_template", "Template", Icons.Rounded.DashboardCustomize, EditorStudioTokens.TrackOverlay, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onSaveAsTemplate()
                            },
                            RadialSubmenuItem("proj_export", "Export", Icons.Rounded.FileUpload, EditorStudioTokens.AccentExport, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenExportQuality)
                            },
                        )
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.AccentExport,
                        items = items,
                        onBack = { activePage = RadialMenuPage.MAIN },
                    )
                }
            }
        }
    }
}

@Composable
private fun RadialMainWheel(
    enabled: Boolean,
    onMediaClick: () -> Unit,
    onLayerClick: () -> Unit,
    onAudioClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onCenterClick: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val maxCircle = minOf(maxWidth, maxHeight)
        val wheelDiameter = maxCircle.coerceIn(128.dp, 224.dp)
        val centerDiameter = (wheelDiameter * 0.34f).coerceIn(48.dp, 74.dp)
        val quadrantOffset = wheelDiameter * 0.315f
        val quadrantSize = (wheelDiameter * 0.33f).coerceIn(44.dp, 68.dp)
        val compactWheel = wheelDiameter < 168.dp

        val accentRing = MaterialTheme.colorScheme.primary
        Box(
            modifier = Modifier
                .size(wheelDiameter)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentRing.copy(alpha = 0.14f),
                            EditorStudioTokens.WheelSurface,
                            EditorStudioTokens.ChromeBar,
                        ),
                    ),
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            accentRing.copy(alpha = 0.65f),
                            EditorStudioTokens.TrackOverlay.copy(alpha = 0.45f),
                            EditorStudioTokens.TrackAudio.copy(alpha = 0.45f),
                            EditorStudioTokens.TrackVoice.copy(alpha = 0.45f),
                            accentRing.copy(alpha = 0.65f),
                        ),
                    ),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Subtle diagonal divider hairlines matching classic radial NLE wheels
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val d = r * 0.7071f
                val innerRatio = 0.34f
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx - d * innerRatio, cy - d * innerRatio),
                    end = Offset(cx - d, cy - d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx + d * innerRatio, cy - d * innerRatio),
                    end = Offset(cx + d, cy - d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx - d * innerRatio, cy + d * innerRatio),
                    end = Offset(cx - d, cy + d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx + d * innerRatio, cy + d * innerRatio),
                    end = Offset(cx + d, cy + d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawCircle(
                    color = EditorStudioTokens.BorderSubtle,
                    radius = r * 0.39f,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                )
            }

            // Top: Media
            RadialQuadrantButton(
                label = "Media",
                icon = Icons.Rounded.PermMedia,
                iconTint = EditorStudioTokens.TrackVideo,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onMediaClick,
                modifier = Modifier.offset(y = -quadrantOffset),
            )

            // Left: Layer
            RadialQuadrantButton(
                label = "Layer",
                icon = Icons.Rounded.Layers,
                iconTint = EditorStudioTokens.TrackOverlay,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onLayerClick,
                modifier = Modifier.offset(x = -quadrantOffset),
            )

            // Right: Audio
            RadialQuadrantButton(
                label = "Audio",
                icon = Icons.Rounded.MusicNote,
                iconTint = EditorStudioTokens.TrackAudio,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onAudioClick,
                modifier = Modifier.offset(x = quadrantOffset),
            )

            // Bottom: Voice
            RadialQuadrantButton(
                label = "Voice",
                icon = Icons.Rounded.Mic,
                iconTint = EditorStudioTokens.TrackVoice,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onVoiceClick,
                modifier = Modifier.offset(y = quadrantOffset),
            )

            // Center: Premium Studio Hub Menu Button (brushed dark core + luminous sweep ring)
            val centerSpin = remember { Animatable(0f) }
            val spinScope = rememberCoroutineScope()
            val hubRimBrush = remember(enabled, accentRing) {
                if (enabled) {
                    Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFF10B981),
                            Color(0xFF38BDF8),
                            Color(0xFF818CF8),
                            Color(0xFFF59E0B),
                            Color(0xFF10B981),
                        ),
                    )
                } else {
                    Brush.sweepGradient(
                        colors = listOf(
                            EditorStudioTokens.WheelCenterDisabled,
                            EditorStudioTokens.WheelCenterDisabled,
                        ),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(centerDiameter)
                    .clip(CircleShape)
                    .background(Color(0xFF07090E))
                    .border(2.2.dp, hubRimBrush, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (enabled) {
                                listOf(
                                    Color(0xFF1C2434),
                                    Color(0xFF101520),
                                    Color(0xFF080B10),
                                )
                            } else {
                                listOf(
                                    EditorStudioTokens.WheelCenterDisabled,
                                    EditorStudioTokens.WheelCenterDisabled,
                                )
                            },
                        ),
                    )
                    .border(0.8.dp, Color.White.copy(alpha = if (enabled) 0.22f else 0.08f), CircleShape)
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClick = {
                            spinScope.launch {
                                val startDeg = centerSpin.value % 360f
                                centerSpin.snapTo(startDeg)
                                centerSpin.animateTo(
                                    targetValue = startDeg + 360f,
                                    animationSpec = tween(durationMillis = 360),
                                )
                            }
                            onCenterClick()
                        },
                    )
                    .semantics { contentDescription = "Project menu actions" },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = if (enabled) Color(0xFF34D399) else Color.White.copy(alpha = 0.45f),
                        modifier = Modifier
                            .size(if (compactWheel) 20.dp else 23.dp)
                            .rotate(centerSpin.value),
                    )
                    if (!compactWheel) {
                        Text(
                            text = "MENU",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadialQuadrantButton(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    enabled: Boolean,
    compact: Boolean,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(if (compact) 18.dp else 22.dp),
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = label,
            fontSize = if (compact) 9.sp else 10.sp,
            fontWeight = FontWeight.Medium,
            color = EditorStudioTokens.TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun RadialSubmenuSheet(
    title: String,
    accentColor: Color,
    items: List<RadialSubmenuItem>,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to editing wheel",
                    tint = EditorStudioTokens.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = EditorStudioTokens.Hairline)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items(
                items = items,
                key = { it.id },
            ) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(EditorStudioTokens.ChromeElevated)
                        .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
                        .alpha(if (item.enabled) 1f else 0.38f)
                        .clickable(
                            enabled = item.enabled,
                            role = Role.Button,
                            onClick = item.onClick,
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = EditorStudioTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
